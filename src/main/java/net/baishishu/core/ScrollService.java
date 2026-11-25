package net.baishishu.core;

import net.baishishu.BaishishuMod;
import net.baishishu.compat.BaseMod;
import net.baishishu.compat.LibraryLink;
import net.baishishu.data.LifeRecord;
import net.baishishu.data.PlayerScroll;
import net.baishishu.data.ScrollStore;
import net.baishishu.settle.SettlementCalculator;
import net.baishishu.settle.SettlementEngine;
import net.baishishu.settle.SettlementResult;
import net.baishishu.settle.SettlementSnapshot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 百世书核心服务（服务端权威）：档案读写、配置校验、属性效果、挑战统计、界面同步。
 *
 * <p>0.3.3 起<b>结算不再在这里实现</b>：转世链路整体搬到 {@link SettlementService}，
 * 由 WAL 事务驱动（捕获快照 → 重置确认 → 功绩准备 → 幂等提交 → 新一世 → 完成）。
 * 本类只保留 {@link #captureDeath} / {@link #settleAtReset} 两个转发入口，
 * 避免出现两套结算实现。
 */
public final class ScrollService {
    public static final String PENDING = "PENDING";
    public static final String SETTLED = "SETTLED";
    public static final String NEEDS_REVIEW = "NEEDS_REVIEW";

    private static final String MODID = "baishishu";

    /**
     * 本体最高五转：转数功绩只结算到第 5 转。
     * 满额 10+20+30+40+50 = 150 功绩（分世累积，每档每世只发一次）。
     * 数值唯一来源在 {@link SettlementCalculator}，结算与恢复共用同一份。
     */
    public static final int MAX_ZHUAN = SettlementCalculator.MAX_ZHUAN;

    /** 本体精力上限的硬封顶：加点写值不会超过这个数，超过的部分不生效。 */
    public static final double ENERGY_CAP = 1000.0;

    /** 每点「精力」增加的精力上限（20 点正好铺满 1000）。 */
    public static final double ENERGY_PER_POINT = 50.0;

    private ScrollService() {
    }

    public static PlayerScroll scroll(ServerPlayer player) {
        ScrollStore store = ScrollStore.get(player.server);
        PlayerScroll s = store.getOrCreate(player.getUUID());
        ensureBaseline(player, s);
        if (PointRules.migrate(s)) store.setDirty();
        return s;
    }

    public static PlayerScroll peek(net.minecraft.world.entity.player.Player player) {
        if (!(player instanceof ServerPlayer sp)) {
            return null;
        }
        return ScrollStore.get(sp.server).peek(sp.getUUID());
    }

    /** 老存档首次启用：只建立基线，不补算已有境界/熟练度/未知历史。 */
    private static void ensureBaseline(ServerPlayer player, PlayerScroll s) {
        if (s.baselineDone) {
            return;
        }
        s.baselineDone = true;
        s.baselineRank = BaseMod.rank(player);
        s.bestRank = s.baselineRank;
        s.bestZhuan = Math.min(MAX_ZHUAN, BaseMod.zhuan(player));
        // 老存档首次启用不补算已有境界：把当前已达成的转数阈值预先记为「本世已发」。
        for (int r = 1; r <= s.bestZhuan; r++) {
            s.meritPaid.add("zhuan_" + r);
        }
        ScrollStore.get(player.server).setDirty();
        BaishishuMod.LOG.info("百世书基线建立：{} 世={} 转数={} 境界={}",
                player.getGameProfile().getName(), s.life, s.bestZhuan, s.bestRank);
    }

    // ---------------------------------------------------------------- 配置

    /** 本世配置是否已经锁定（锁定后不能改，下一世才能改）。 */
    public static boolean configLocked(ServerPlayer player) {
        return scroll(player).configLocked;
    }

    /** 第一世只记录：第一次转世完成前不允许选传承。 */
    public static boolean canConfigure(ServerPlayer player) {
        PlayerScroll s = scroll(player);
        return s.life >= 2 && !s.configLocked;
    }

    public static String buyPoint(ServerPlayer player, long expectedLife, int expectedOwned) {
        PlayerScroll s = scroll(player);
        String error = PointRules.buy(s, expectedLife, expectedOwned);
        if (error == null) ScrollStore.get(player.server).setDirty();
        return error;
    }

    /**
     * 校验一份配置。返回 null 表示通过，否则返回中文原因。
     * 服务端权威：客户端提交的每一项都要重新校验。
     */
    public static String validate(ServerPlayer player, long expectedLife, String signature,
                                  String challenge, List<String> schools, Map<String, Integer> points) {
        return validate(player, expectedLife, signature, challenge, schools, points, false);
    }

    public static String validate(ServerPlayer player, long expectedLife, String signature,
                                  String challenge, List<String> schools, Map<String, Integer> points,
                                  boolean reshape) {
        PlayerScroll s = scroll(player);
        if (s.life != expectedLife) return "世数已变化，请重新打开百世书。";
        if (s.life < 2) {
            return "第一世只作记录，第一次转世完成后才开放传承。";
        }
        if (s.configLocked) {
            return "本世配置已锁定，下一世才能更换。";
        }
        if (reshape && !ScrollRules.allowReshape()) {
            return "服务器已关闭「投胎重塑」功能。";
        }
        if (reshape && !LibraryLink.canReshape(player)) {
            return "当前世界未启用五域角色系统，无法进行投胎重塑。";
        }
        String sig = signature == null ? "" : signature;
        if (!sig.isBlank()) {
            Legacy l = Legacies.get(sig);
            if (l == null || l.kind() != Legacy.Kind.SIGNATURE) {
                return "未知的特色传承：" + sig;
            }
            if (l.libraryOnly() && !LibraryLink.available()) {
                return "当前世界未启用五域联动库，无法选择特色传承：" + l.name();
            }
            if (Legacies.GUYIN.equals(sig) && !reshape && LibraryLink.readFactionStatus(player).inAnyFaction()) {
                return "你当前已归属宗门/家族，需选择「投胎重塑」或退出势力后方可选「孤影散修」。";
            }
        }
        String pointError = PointRules.validate(s, points, sig);
        if (pointError != null) return pointError;
        if (challenge != null && !challenge.isBlank()) {
            Challenge c = Challenges.get(challenge);
            if (c == null) {
                return "未知的挑战：" + challenge;
            }
            if (c.libraryOnly() && !LibraryLink.available()) {
                return "当前世界未启用五域联动库，无法选择挑战：" + c.name();
            }
            if (!reshape && LibraryLink.available()) {
                if (c.type() == Challenge.Type.FACTION_ELDER
                        && LibraryLink.readFactionStatus(player).highestTier() >= LegacyRules.ELDER_TIER) {
                    return "你当前已是长老/家老及以上职阶，须选择「投胎重塑」方可接取「" + c.name() + "」。";
                }
                if (c.type() == Challenge.Type.FACTION_FOUND_OR_LEADER
                        && LibraryLink.readFactionStatus(player).leaderOrFounder()) {
                    return "你当前已是宗门/家族掌门或创始人，须选择「投胎重塑」方可接取「" + c.name() + "」。";
                }
                if (c.type() == Challenge.Type.STANDING_PEAK) {
                    KarmaService.refreshBio(player, s);
                    if (Math.max(s.currentBio.fame, Math.abs(s.currentBio.morality)) >= (int) c.target()) {
                        return "你当前名声或道德绝对值已达 " + (int) c.target()
                                + "，须选择「投胎重塑」方可接取「" + c.name() + "」。";
                    }
                }
            }
        }
        int need = sig.isBlank() ? 0 : Legacies.get(sig).schoolPicks();
        List<String> picks = schools == null ? List.of() : schools;
        if (picks.size() != need) {
            return "流派选择数量不符：本配置需要 " + need + " 个，收到 " + picks.size() + " 个。";
        }
        if (new java.util.HashSet<>(picks).size() != picks.size()) {
            return "流派选择不能重复。";
        }
        for (String id : picks) {
            if (Schools.byId(id) == null) {
                return "未知流派：" + id;
            }
        }
        return null;
    }

    /** 确认配置：校验、扣特色传承解锁费、应用本世属性点。 */
    public static String confirm(ServerPlayer player, long expectedLife, String signature,
                                 String challenge, List<String> schools, Map<String, Integer> points) {
        return confirm(player, expectedLife, signature, challenge, schools, points, false);
    }

    public static String confirm(ServerPlayer player, long expectedLife, String signature,
                                 String challenge, List<String> schools, Map<String, Integer> points,
                                 boolean reshape) {
        String err = validate(player, expectedLife, signature, challenge, schools, points, reshape);
        if (err != null) {
            return err;
        }
        PlayerScroll s = scroll(player);
        List<String> picks = schools == null ? new ArrayList<>() : new ArrayList<>(schools);

        // 解锁制：功绩只在首次解锁时扣，之后各世可重复选用、不再付费。
        String sig = signature == null || signature.isBlank() ? "" : signature;
        int cost = 0;
        if (!sig.isEmpty()) {
            cost += unlockCost(s, sig);
        }
        if (cost > s.merit) {
            return "功绩不足：本次需要 " + cost + "，当前 " + s.merit + "。";
        }
        if (!applyNativePoints(player, points)) {
            return "本体属性字段不可用，未确认配置也未扣除功绩。";
        }
        s.merit -= cost;
        if (!sig.isEmpty()) {
            s.unlocked.add(sig);
        }

        s.signature = sig;
        s.basics.clear();
        s.pointAllocation.clear();
        for (PointStat stat : PointStat.all()) {
            int n = PointRules.count(points, stat.id());
            if (n > 0) s.pointAllocation.put(stat.id(), n);
        }
        s.energyFloor = PointRules.count(points, "energy") > 0
                ? BaseMod.read(player, "zuida_jingli") : 0;
        s.thoughtFloor = PointRules.count(points, "thought") > 0
                ? BaseMod.read(player, "niantou_zhida") : 0;
        s.challenge = challenge == null ? "" : challenge;
        s.mainSchools.clear();
        s.mainSchools.addAll(picks);
        s.configLocked = true;

        // 本世起点境界：挑战「从三转以下成长至三转」以此为准（新的一世会重新记录）。
        s.baselineRank = BaseMod.rank(player);

        // 0.5.0 本世基线与机制标记重置
        s.visitedDomains.clear();
        s.canyiSchool = "";
        s.canyiBonus = 0.0;
        s.guyinBroken = false;
        s.mingwangGranted = false;
        s.yucaiGranted = false;
        if (LibraryLink.available() && !reshape) {
            KarmaService.refreshBio(player, s);
            LibraryLink.FactionStatus fs = LibraryLink.readFactionStatus(player);
            s.baselineFactionTier = fs.highestTier();
            s.baselineLeaderOrFounder = fs.leaderOrFounder();
            s.baselineBonds = s.currentBio.swornCount + s.currentBio.companionCount;
            s.baselineStanding = Math.max(s.currentBio.fame, Math.abs(s.currentBio.morality));
        } else {
            s.baselineFactionTier = 0;
            s.baselineLeaderOrFounder = false;
            s.baselineBonds = 0;
            s.baselineStanding = 0;
        }

        if (Legacies.CANYI.equals(sig)) {
            LegacyRules.CanYiCarry carry = LegacyRules.computeCanYiCarry(s.history);
            if (carry.amount() > 0) {
                Schools.School sc = Schools.byId(carry.schoolId());
                if (sc != null && BaseMod.hasNumericField(player, sc.field())) {
                    double cur = BaseMod.read(player, sc.field());
                    if (BaseMod.write(player, sc.field(), cur + carry.amount())) {
                        BaseMod.syncDirty(BaseMod.vars(player));
                        s.canyiSchool = sc.id();
                        s.canyiBonus = carry.amount();
                        reply(player, "前世残忆：承继上世「" + sc.name() + "」+"
                                + Math.round(carry.amount()) + " 点熟练度（不计入本世功绩新增）。");
                    }
                }
            }
        }
        if (Legacies.GUYIN.equals(sig)) {
            s.linkProgress.put(LinkProgressRules.K_GUYIN_ACTIVE, 1);
        }

        snapshot(s, picks);
        applyEffects(player);
        grantSupply(player, s);
        if (!reshape) {
            grantDeferredLibraryLegacies(player, s);
        }
        ScrollStore.get(player.server).setDirty();
        return null;
    }

    /**
     * 发放需要在 11.22 五域角色确立后落地的特色传承奖励（宿世名望 / 前世余财）。
     * 兵解重修在确认时立即发放；投胎重塑则在五域建角完成后由 {@link KarmaService#tick} 调用。
     */
    public static void grantDeferredLibraryLegacies(ServerPlayer player, PlayerScroll s) {
        if (player == null || s == null || !s.configLocked || !LibraryLink.available()) {
            return;
        }
        boolean dirty = false;
        if (Legacies.MINGWANG.equals(s.signature) && !s.mingwangGranted) {
            int bonus = ScrollRules.mingWangFameBonus();
            if (LibraryLink.addFame(player, bonus)) {
                s.mingwangGranted = true;
                dirty = true;
                reply(player, "宿世名望：携前世威名入局五域，初始名声 +" + bonus + "。");
            }
        }
        if (Legacies.YUCAI.equals(s.signature) && !s.yucaiGranted) {
            int amount = ScrollRules.yuCaiYuanShi();
            String txKey = "baishishu:yucai:" + player.getUUID() + ":" + s.life;
            LibraryLink.CreditOutcome out = LibraryLink.creditYuanShi(player, amount, txKey);
            if (out.ok()) {
                s.yucaiGranted = true;
                dirty = true;
                if (!out.duplicate()) {
                    if (out.pending() > 0) {
                        reply(player, "前世余财：已入账 " + out.credited() + " 元石，另有 "
                                + out.pending() + " 暂存于五域元石待领账本。");
                    } else {
                        reply(player, "前世余财：已领取本世启动元石 ×" + out.credited() + "。");
                    }
                }
            }
        }
        if (dirty) {
            ScrollStore.get(player.server).setDirty();
        }
    }

    private static int unlockCost(PlayerScroll s, String id) {
        Legacy l = Legacies.get(id);
        if (l == null || s.unlocked.contains(id)) {
            return 0;
        }
        return l.cost();
    }

    private static boolean applyNativePoints(ServerPlayer player, Map<String, Integer> points) {
        Map<String, Double> bonuses = new LinkedHashMap<>();
        bonuses.put("zuida_jingli", PointRules.count(points, "energy") * ENERGY_PER_POINT);
        bonuses.put("niantou_zhida", PointRules.count(points, "thought") * 100.0);
        bonuses.put("qiyun", PointRules.count(points, "fortune") * 10.0);
        bonuses.put("shouyuan", PointRules.count(points, "lifespan") * 10.0);
        Map<String, Double> originals = new LinkedHashMap<>();
        for (var e : bonuses.entrySet()) {
            if (e.getValue() == 0) continue;
            if (!BaseMod.hasNumericField(player, e.getKey())) return false;
            originals.put(e.getKey(), BaseMod.read(player, e.getKey()));
        }
        for (var e : originals.entrySet()) {
            double target = e.getValue() + bonuses.get(e.getKey());
            // 精力上限封顶 1000：本体这一项撑不到更高，写超也没用，索性不写超。
            if ("zuida_jingli".equals(e.getKey())) {
                target = Math.min(ENERGY_CAP, target);
            }
            if (!BaseMod.write(player, e.getKey(), target)) {
                for (var original : originals.entrySet()) BaseMod.write(player, original.getKey(), original.getValue());
                BaseMod.syncDirty(BaseMod.vars(player));
                return false;
            }
        }
        if (!originals.isEmpty()) BaseMod.syncDirty(BaseMod.vars(player));
        return true;
    }

    /** 本世倍率快照：特色 × 基础相乘。 */
    private static void snapshot(PlayerScroll s, List<String> picks) {
        s.snapshotMult.clear();
        s.snapshotGlobalMult = 1.0;
        double base = 1.0;
        String main = "";
        switch (s.signature) {
            case Legacies.ZHUANXIU -> {
                base = 0.70;
                main = picks.isEmpty() ? "" : picks.get(0);
            }
            case Legacies.SANDAO -> base = 0.80;
            case Legacies.KUXIU -> base = 1.20;
            case Legacies.CANYI -> base = (s.canyiSchool == null || s.canyiSchool.isEmpty()) ? 1.0 : 0.75;
            case Legacies.GUYIN -> base = 1.25;
            case Legacies.MINGWANG, Legacies.YUCAI -> base = 0.90;
            default -> base = 1.0;
        }
        for (Schools.School sc : Schools.all()) {
            double m = base;
            if (Legacies.ZHUANXIU.equals(s.signature) && sc.id().equals(main)) {
                m = 1.30;
            }
            if (Legacies.SANDAO.equals(s.signature) && picks.contains(sc.id())) {
                m = 1.15;
            }
            if (Legacies.CANYI.equals(s.signature)
                    && s.canyiSchool != null && !s.canyiSchool.isEmpty()
                    && sc.id().equals(s.canyiSchool)) {
                m = 1.0;
            }
            s.snapshotMult.put(sc.id(), m);
        }
        if (s.basics.contains(Legacies.BASIC_SCHOOL) && !picks.isEmpty()) {
            // 基础「流派精进 +5%」与特色倍率相乘（基础槽的流派选择排在特色之后）。
            String target = s.basics.contains(Legacies.BASIC_SCHOOL)
                    ? picks.get(picks.size() - 1) : "";
            if (!target.isEmpty()) {
                s.snapshotMult.merge(target, 1.05, (a, b) -> a * b);
            }
        }
        s.snapshotGlobalMult = 1.0;
    }

    /** 本世某流派的最终倍率；未锁定配置或第一世一律 1.0（第一世不携带任何传承）。 */
    public static double multiplier(net.minecraft.world.entity.player.Player player, String schoolId) {
        if (player == null || schoolId == null) {
            return 1.0;
        }
        PlayerScroll s = peek(player);
        if (s == null || !s.configLocked) {
            return 1.0;
        }
        double v = s.snapshotMult.getOrDefault(schoolId, 1.0);
        if (Legacies.GUYIN.equals(s.signature) && s.guyinBroken) {
            v = 1.0;
        }
        // 道途共鸣：主道与本世主修同源时该流派再 +10%（数值叠加在传承倍率之上）。
        String dao = net.baishishu.compat.DaotuLink.cachedDao(player);
        if (!dao.isEmpty() && dao.equalsIgnoreCase(schoolId)
                && (s.mainSchools.contains(dao) || dao.equalsIgnoreCase(s.signature))) {
            v += 0.10;
        }
        return v;
    }

    public static boolean hasLegacy(net.minecraft.world.entity.player.Player player, String id) {
        PlayerScroll s = peek(player);
        return s != null && s.configLocked && (id.equals(s.signature) || s.basics.contains(id));
    }

    // ---------------------------------------------------------------- 属性效果

    /** 用稳定唯一 ID 施加属性修正，重登/重生/重启都不会叠加。 */
    public static void applyEffects(ServerPlayer player) {
        PlayerScroll s = scroll(player);
        removeEffects(player);
        if (!s.configLocked) {
            return;
        }
        if (s.basics.contains("basic_max_health")) {
            addMod(player, Attributes.MAX_HEALTH, "basic_max_health", 2.0, AttributeModifier.Operation.ADD_VALUE);
        }
        if (s.basics.contains("basic_armor")) {
            addMod(player, Attributes.ARMOR, "basic_armor", 1.0, AttributeModifier.Operation.ADD_VALUE);
        }
        if (s.basics.contains("basic_speed")) {
            addMod(player, Attributes.MOVEMENT_SPEED, "basic_speed", 0.05, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        }
        int health = PointRules.count(s.pointAllocation, "health");
        int attack = PointRules.count(s.pointAllocation, "attack");
        int armor = PointRules.count(s.pointAllocation, "armor");
        if (health > 0)
            addMod(player, Attributes.MAX_HEALTH, "point_health", health * 20.0, AttributeModifier.Operation.ADD_VALUE);
        if (attack > 0)
            addMod(player, Attributes.ATTACK_DAMAGE, "point_attack", attack * 5.0, AttributeModifier.Operation.ADD_VALUE);
        if (armor > 0)
            addMod(player, Attributes.ARMOR, "point_armor", armor * 10.0, AttributeModifier.Operation.ADD_VALUE);
        enforceNativeFloors(player, s);
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    private static void addMod(ServerPlayer player, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr,
                               String name, double amount, AttributeModifier.Operation op) {
        AttributeInstance inst = player.getAttribute(attr);
        if (inst == null) {
            return;
        }
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(MODID, name);
        inst.removeModifier(id);
        inst.addOrUpdateTransientModifier(new AttributeModifier(id, amount, op));
    }

    /** 撤销上一世效果：按稳定 ID 移除，不碰别的 mod 的修饰符。 */
    public static void removeEffects(ServerPlayer player) {
        for (var attr : List.of(Attributes.MAX_HEALTH, Attributes.ARMOR,
                Attributes.MOVEMENT_SPEED, Attributes.ATTACK_DAMAGE)) {
            AttributeInstance inst = player.getAttribute(attr);
            if (inst == null) {
                continue;
            }
            for (String name : List.of("basic_max_health", "basic_armor", "basic_speed",
                    "point_health", "point_attack", "point_armor")) {
                inst.removeModifier(ResourceLocation.fromNamespaceAndPath(MODID, name));
            }
        }
    }

    private static void enforceNativeFloors(ServerPlayer player, PlayerScroll s) {
        if (!s.configLocked) return;
        boolean updated = false;
        if (s.energyFloor > 0 && BaseMod.hasNumericField(player, "zuida_jingli")
                && BaseMod.read(player, "zuida_jingli") < s.energyFloor) {
            updated |= BaseMod.write(player, "zuida_jingli", s.energyFloor);
        }
        if (s.thoughtFloor > 0 && BaseMod.hasNumericField(player, "niantou_zhida")
                && BaseMod.read(player, "niantou_zhida") < s.thoughtFloor) {
            updated |= BaseMod.write(player, "niantou_zhida", s.thoughtFloor);
        }
        if (updated) BaseMod.syncDirty(BaseMod.vars(player));
    }

    // ---------------------------------------------------------------- 补给

    private static void grantSupply(ServerPlayer player, PlayerScroll s) {
        if (s.supplyClaimed) {
            return;
        }
        List<String> items = new ArrayList<>();
        for (String id : s.basics) {
            Legacy l = Legacies.get(id);
            if (l != null && !l.items().isEmpty()) {
                items.addAll(l.items());
            }
        }
        if (items.isEmpty()) {
            s.supplyClaimed = true;
            return;
        }
        deliver(player, s, items);
        s.supplyClaimed = true;
    }

    private static void deliver(ServerPlayer player, PlayerScroll s, List<String> items) {
        for (String spec : items) {
            String[] parts = spec.split("\\|");
            int count = parts.length > 1 ? Integer.parseInt(parts[1]) : 1;
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(parts[0]));
            ItemStack stack = new ItemStack(item, count);
            if (!player.getInventory().add(stack)) {
                s.pendingItems.add(spec);
            }
        }
    }

    /** 玩家主动领取留在书中的补给（背包满时用）。 */
    public static int claimPending(ServerPlayer player) {
        PlayerScroll s = scroll(player);
        int moved = 0;
        List<String> left = new ArrayList<>();
        for (String spec : s.pendingItems) {
            String[] parts = spec.split("\\|");
            int count = parts.length > 1 ? Integer.parseInt(parts[1]) : 1;
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(parts[0]));
            ItemStack stack = new ItemStack(item, count);
            if (player.getInventory().add(stack)) {
                moved++;
            } else {
                left.add(spec);
            }
        }
        s.pendingItems.clear();
        s.pendingItems.addAll(left);
        ScrollStore.get(player.server).setDirty();
        return moved;
    }

    // ---------------------------------------------------------------- 死亡与结算

    /**
     * LivingDeathEvent 捕获：只登记事务与前世快照，不结算、不发奖。
     *
     * <p>真正实现在 {@link SettlementService}；保留同签名供 Mixin 与事件层调用。
     */
    public static void captureDeath(ServerPlayer player, String reason) {
        SettlementService.captureDeath(player, reason);
    }

    /**
     * 本体重置完成锚点（putfield shiqiao=false）被命中时调用。
     *
     * <p>锚点只负责「通知」；是否真的重置完成，由 {@link SettlementService} 自己再验一遍
     * （锚点 B 之后本体还会写 yali，所以不能只看命中）。
     */
    public static void settleAtReset(ServerPlayer player, String reason) {
        SettlementService.confirmReset(player, reason);
    }

    // 「进入新的一世」的字段清空逻辑在 SettlementEngine.applyNewLife（零 MC 依赖，可离线验证）。

    // ---------------------------------------------------------------- 每 tick

    public static void tick(ServerPlayer player) {
        PlayerScroll s = peek(player);
        if (s == null) {
            return;
        }
        enforceNativeFloors(player, s);
        int z = Math.min(MAX_ZHUAN, BaseMod.zhuan(player));
        int r = BaseMod.rank(player);
        boolean dirty = false;
        if (z > s.bestZhuan) {
            s.bestZhuan = z;
            dirty = true;
        }
        if (r > s.bestRank) {
            s.bestRank = r;
            dirty = true;
        }
        if (updateChallenge(player, s)) {
            dirty = true;
        }
        if (Integrations.tick(player, s)) {
            dirty = true;
        }
        if (dirty) {
            ScrollStore.get(player.server).setDirty();
        }
    }

    /** 切换已解锁的卷轴材质皮肤（持久化保存在玩家档案）。 */
    public static String selectTheme(ServerPlayer player, String themeId) {
        if (player == null) {
            return "档案不可用。";
        }
        ScrollTheme picked = null;
        if (themeId != null && !themeId.isEmpty()) {
            for (ScrollTheme t : ScrollTheme.values()) {
                if (t.id().equals(themeId)) {
                    picked = t;
                    break;
                }
            }
        }
        if (picked == null) {
            return "未知的卷轴皮肤：" + themeId;
        }
        PlayerScroll s = scroll(player);
        if (!picked.isUnlocked(s.unlocked, s.effectiveLives())) {
            return "尚未解锁「" + picked.displayName() + "」（需有效历世达 " + picked.requiredLives() + " 世）。";
        }
        s.scrollTheme = picked.id();
        ScrollStore.get(player.server).setDirty();
        return null;
    }

    /** 挑战进度：只统计确认配置后的真实游玩。 */
    static boolean updateChallenge(ServerPlayer player, PlayerScroll s) {
        if (s.challengeDone || s.challenge == null || s.challenge.isBlank() || !s.configLocked) {
            return false;
        }
        Challenge c = Challenges.get(s.challenge);
        if (c == null) {
            return false;
        }
        boolean done = switch (c.type()) {
            case SCHOOL_SINGLE -> {
                boolean hit = false;
                for (double v : s.lifeGain.values()) {
                    if (v >= c.target()) {
                        hit = true;
                        break;
                    }
                }
                yield hit;
            }
            case SCHOOL_THREE -> {
                int n = 0;
                for (double v : s.lifeGain.values()) {
                    if (v >= c.target()) {
                        n++;
                    }
                }
                yield n >= 3;
            }
            case RANK_UP -> s.bestRank >= (int) c.target() && s.baselineRank < (int) c.target();
            case BIOMES -> s.biomes.size() >= (int) c.target();
            case KILLS -> s.mobTypes.size() >= (int) c.target();
            case FACTION_ELDER, FACTION_FOUND_OR_LEADER -> {
                LibraryLink.FactionStatus fs = LibraryLink.readFactionStatus(player);
                yield LegacyRules.evaluateWuyuChallenge(c, s, fs.elderOrAbove(), fs.leaderOrFounder());
            }
            case WUYU_DOMAINS, SOCIAL_BOND, STANDING_PEAK ->
                    LegacyRules.evaluateWuyuChallenge(c, s, false, false);
        };
        if (done) {
            s.challengeDone = true;
            s.unlocked.add("title_challenge_" + c.id());
        }
        return done;
    }

    public static void onBiome(ServerPlayer player) {
        PlayerScroll s = peek(player);
        if (s == null || !s.configLocked) {
            return;
        }
        String key = player.level().getBiome(player.blockPosition()).unwrapKey()
                .map(k -> k.location().toString()).orElse("");
        if (!key.isEmpty() && s.biomes.add(key)) {
            updateChallenge(player, s);
            ScrollStore.get(player.server).setDirty();
        }
    }

    public static void onKill(ServerPlayer player, net.minecraft.world.entity.LivingEntity victim) {
        PlayerScroll s = peek(player);
        if (s == null || !s.configLocked) {
            return;
        }
        if (victim instanceof net.minecraft.world.entity.Mob mob && mob.getType().getCategory() == net.minecraft.world.entity.MobCategory.MONSTER) {
            String key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
            if (s.mobTypes.add(key)) {
                updateChallenge(player, s);
                ScrollStore.get(player.server).setDirty();
            }
        }
    }

    /** 管理员查询入口：所有处于待核查状态的玩家。 */
    public static java.util.List<PlayerScroll> reviewList(net.minecraft.server.MinecraftServer server) {
        java.util.List<PlayerScroll> out = new java.util.ArrayList<>();
        for (PlayerScroll s : ScrollStore.get(server).all().values()) {
            if (NEEDS_REVIEW.equals(s.pendingStatus)) {
                out.add(s);
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- 同步给客户端

    public static final int HISTORY_PAGE = 10;

    /** 只同步本世摘要 + 一页历史，不做全量人生同步。 */
    public static net.minecraft.nbt.CompoundTag snapshot(ServerPlayer player, int page) {
        PlayerScroll s = scroll(player);
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt("schema", PlayerScroll.SCHEMA);
        tag.putLong("life", s.life);
        tag.putInt("merit", s.merit);
        tag.putInt("ownedPoints", s.ownedPoints);
        net.minecraft.nbt.CompoundTag allocations = new net.minecraft.nbt.CompoundTag();
        for (var e : s.pointAllocation.entrySet()) allocations.putInt(e.getKey(), e.getValue());
        tag.put("pointAllocation", allocations);
        tag.putString("signature", s.signature);
        tag.putString("challenge", s.challenge);
        Challenge activeChallenge = Challenges.get(s.challenge);
        if (activeChallenge != null) {
            int[] prog = LegacyRules.challengeProgress(activeChallenge, s);
            tag.putInt("challengeProgress", prog[0]);
            tag.putInt("challengeTarget", prog[1]);
            tag.putBoolean("challengeDone", s.challengeDone);
        }
        tag.putBoolean("locked", s.configLocked);
        tag.putInt("bestRank", s.bestRank);
        tag.putInt("bestZhuan", s.bestZhuan);
        tag.putString("pendingStatus", s.pendingStatus);
        tag.putString("pendingSummary", s.pendingSummary);
        tag.putInt("configurable", canConfigure(player) ? 1 : 0);
        tag.putBoolean("tianfuAvailable", net.baishishu.compat.TianfuLink.available());
        tag.putInt("tianfuState", net.baishishu.compat.TianfuLink.state(player));

        // 三界联动：状态行 + 本世联动进度 + 兑换信息
        tag.putBoolean("linkAvailable", Integrations.any());
        tag.putInt("tianfuPoints", net.baishishu.compat.TianfuLink.points(player));
        tag.putInt("tianfuPointCost", ScrollRules.tianfuPointCost());
        net.minecraft.nbt.ListTag linkLines = new net.minecraft.nbt.ListTag();
        for (String line : Integrations.lines(player, s)) {
            linkLines.add(net.minecraft.nbt.StringTag.valueOf(line));
        }
        tag.put("linkLines", linkLines);
        net.minecraft.nbt.CompoundTag linkProgress = new net.minecraft.nbt.CompoundTag();
        for (Map.Entry<String, Integer> e : s.linkProgress.entrySet()) {
            linkProgress.putInt(e.getKey(), e.getValue());
        }
        tag.put("linkProgress", linkProgress);

        net.minecraft.nbt.ListTag basics = new net.minecraft.nbt.ListTag();
        for (String id : s.basics) {
            basics.add(net.minecraft.nbt.StringTag.valueOf(id));
        }
        tag.put("basics", basics);

        net.minecraft.nbt.ListTag picks = new net.minecraft.nbt.ListTag();
        for (String id : s.mainSchools) {
            picks.add(net.minecraft.nbt.StringTag.valueOf(id));
        }
        tag.put("mainSchools", picks);

        net.minecraft.nbt.ListTag unlocked = new net.minecraft.nbt.ListTag();
        for (String id : s.unlocked) {
            unlocked.add(net.minecraft.nbt.StringTag.valueOf(id));
        }
        tag.put("unlocked", unlocked);

        net.minecraft.nbt.CompoundTag gain = new net.minecraft.nbt.CompoundTag();
        for (Map.Entry<String, Double> e : s.lifeGain.entrySet()) {
            gain.putDouble(e.getKey(), e.getValue());
        }
        tag.put("lifeGain", gain);

        net.minecraft.nbt.ListTag pending = new net.minecraft.nbt.ListTag();
        for (String spec : s.pendingItems) {
            pending.add(net.minecraft.nbt.StringTag.valueOf(spec));
        }
        tag.put("pendingItems", pending);

        if (KarmaService.refreshBio(player, s)) {
            ScrollStore.get(player.server).setDirty();
        }
        tag.putBoolean("libAvailable", LibraryLink.available());
        tag.putBoolean("allowReshape", ScrollRules.allowReshape());
        tag.putBoolean("canReshape", ScrollRules.allowReshape() && LibraryLink.canReshape(player));
        tag.putBoolean("reshapedThisLife", s.reshapedThisLife);
        tag.put("currentBio", ScrollStore.writeBio(s.currentBio));
        tag.putInt("karmaFactionCount", s.karmaFactions.size());
        tag.putInt("karmaNpcCount", s.karmaNpcs.size());

        // 0.5.0 皮肤主题、服务端动态配置、机制传承状态
        tag.putString("scrollTheme", ScrollTheme.byId(s.scrollTheme).id());
        tag.putInt("pointPrice", ScrollRules.pointPrice());
        tag.putInt("maxOwnedPoints", ScrollRules.maxOwnedPoints());
        tag.putInt("maxPerStat", ScrollRules.maxPerStat());
        tag.putDouble("meritMultiplier", ScrollRules.meritMultiplier());
        tag.putBoolean("guyinBroken", s.guyinBroken);
        tag.putString("canyiSchool", s.canyiSchool == null ? "" : s.canyiSchool);
        tag.putDouble("canyiBonus", s.canyiBonus);
        LegacyRules.CanYiCarry previewCarry = LegacyRules.computeCanYiCarry(s.history);
        tag.putString("canYiPreviewSchool", previewCarry.schoolId());
        tag.putDouble("canYiPreviewAmount", previewCarry.amount());
        tag.putInt("yuCaiYuanShi", ScrollRules.yuCaiYuanShi());
        tag.putInt("mingWangFameBonus", ScrollRules.mingWangFameBonus());
        tag.putInt("visitedDomainsCount", s.visitedDomains.size());

        try {
            SettlementResult preview = SettlementCalculator.compute(previewSnapshot(player, s));
            tag.putInt("estMeritTotal", preview.meritTotal());
            net.minecraft.nbt.ListTag estDetail = new net.minecraft.nbt.ListTag();
            for (Map.Entry<String, Integer> e : preview.meritDetail().entrySet()) {
                net.minecraft.nbt.CompoundTag row = new net.minecraft.nbt.CompoundTag();
                row.putString("k", e.getKey());
                row.putInt("v", e.getValue());
                estDetail.add(row);
            }
            tag.put("estMeritDetail", estDetail);
        } catch (Throwable t) {
            tag.putInt("estMeritTotal", 0);
        }

        net.minecraft.nbt.CompoundTag lastPoints = new net.minecraft.nbt.CompoundTag();
        for (int i = s.history.size() - 1; i >= 0; i--) {
            LifeRecord prev = s.history.get(i);
            if (prev.pointAllocation != null && !prev.pointAllocation.isEmpty()) {
                for (var e : prev.pointAllocation.entrySet()) {
                    if (e.getValue() > 0) lastPoints.putInt(e.getKey(), e.getValue());
                }
                if (!lastPoints.isEmpty()) break;
            }
        }
        tag.put("lastPointAllocation", lastPoints);

        tag.putInt("historyTotal", s.history.size());
        int from = Math.max(0, s.history.size() - (page + 1) * HISTORY_PAGE);
        int to = Math.max(0, s.history.size() - page * HISTORY_PAGE);
        net.minecraft.nbt.ListTag hist = new net.minecraft.nbt.ListTag();
        for (int i = from; i < to; i++) {
            hist.add(recordToTag(s.history.get(i)));
        }
        tag.put("history", hist);
        tag.putInt("historyPage", page);
        tag.putInt("effectiveLives", s.effectiveLives());
        return tag;
    }

    private static SettlementSnapshot previewSnapshot(ServerPlayer player, PlayerScroll s) {
        int rank = Math.max(0, Math.max(BaseMod.rank(player), s.bestRank));
        int zhuan = Math.min(MAX_ZHUAN, Math.max(0, Math.max(BaseMod.zhuan(player), s.bestZhuan)));
        SettlementSnapshot.Builder b = SettlementSnapshot.builder()
                .playerId(player.getUUID())
                .transactionId(java.util.UUID.randomUUID())
                .lifeIndex(Math.max(1L, s.life))
                .reason(SettlementEngine.REASON_LIFESPAN)
                .rank(rank)
                .zhuan(zhuan)
                .bestRank(Math.max(0, s.bestRank))
                .bestZhuan(Math.min(MAX_ZHUAN, Math.max(0, s.bestZhuan)))
                .mainSchools(s.mainSchools)
                .signature(s.signature)
                .basics(s.basics)
                .challenge(s.challenge)
                .challengeDone(s.challengeDone)
                .ownedPoints(s.ownedPoints)
                .merit(s.merit)
                .effectiveLivesBefore(s.effectiveLives())
                .baselineRank(s.baselineRank)
                .configLocked(s.configLocked)
                .capturedAt(System.currentTimeMillis())
                .schemaVersion(PlayerScroll.SCHEMA)
                .captureRacedReset(false);
        for (Map.Entry<String, Double> e : s.lifeGain.entrySet()) {
            b.putSchoolGain(e.getKey(), e.getValue());
        }
        for (Map.Entry<String, Integer> e : s.linkProgress.entrySet()) {
            b.putLinkProgress(e.getKey(), e.getValue());
        }
        for (String v : s.meritPaid) {
            b.putMeritPaid(v);
        }
        return b.build();
    }

    private static net.minecraft.nbt.CompoundTag recordToTag(LifeRecord r) {
        net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag();
        t.putLong("life", r.life);
        t.putString("reason", r.reason == null ? "" : r.reason);
        t.putInt("rank", r.rank);
        t.putInt("zhuan", r.zhuan);
        t.putInt("meritTotal", r.meritTotal);
        t.putBoolean("challengeDone", r.challengeDone);
        t.putString("challenge", r.challenge == null ? "" : r.challenge);
        t.putString("signature", r.signature == null ? "" : r.signature);
        t.putString("basics", r.basics == null ? "" : r.basics);
        net.minecraft.nbt.CompoundTag pointAllocation = new net.minecraft.nbt.CompoundTag();
        for (var e : r.pointAllocation.entrySet()) pointAllocation.putInt(e.getKey(), e.getValue());
        t.put("pointAllocation", pointAllocation);
        net.minecraft.nbt.CompoundTag merit = new net.minecraft.nbt.CompoundTag();
        net.minecraft.nbt.ListTag meritList = new net.minecraft.nbt.ListTag();
        for (Map.Entry<String, Integer> e : r.merit.entrySet()) {
            merit.putInt(e.getKey(), e.getValue());
            net.minecraft.nbt.CompoundTag row = new net.minecraft.nbt.CompoundTag();
            row.putString("k", e.getKey());
            row.putInt("v", e.getValue());
            meritList.add(row);
        }
        t.put("merit", merit);
        t.put("meritList", meritList);
        net.minecraft.nbt.CompoundTag gain = new net.minecraft.nbt.CompoundTag();
        for (Map.Entry<String, Double> e : r.schoolGain.entrySet()) {
            gain.putDouble(e.getKey(), e.getValue());
        }
        t.put("gain", gain);
        if (r.bio != null && !r.bio.isEmpty()) {
            t.put("bio", ScrollStore.writeBio(r.bio));
        }
        String epi = (r.epitaph != null && !r.epitaph.isEmpty()) ? r.epitaph : BiographyRules.generateEpitaph(r);
        t.putString("epitaph", epi);
        return t;
    }

    /**
     * 以功绩兑换 1 点天命天赋点：先写天命，写入成功才扣功绩（失败绝不扣）。
     *
     * @return null 表示成功；否则是可直接展示给玩家的失败原因
     */
    public static String buyTianfuPoint(ServerPlayer player) {
        if (!net.baishishu.compat.TianfuLink.available()) {
            return "未安装天命模组，无法兑换天赋点。";
        }
        PlayerScroll s = scroll(player);
        int cost = ScrollRules.tianfuPointCost();
        if (s.merit < cost) {
            return "功绩不足：兑换 1 天赋点需要 " + cost
                    + " 功绩，当前 " + s.merit + "。";
        }
        if (!net.baishishu.compat.TianfuLink.grantPoints(player, 1)) {
            return "天赋点写入失败，本次未扣功绩。";
        }
        s.merit -= cost;
        ScrollStore.get(player.server).setDirty();
        return null;
    }

    /** 纯数据同步：界面开着就原地刷新，没开就静默（登录、动作回包、结算后都走这条）。 */
    public static void sendSnapshot(ServerPlayer player) {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                new net.baishishu.network.ScrollSyncPayload(snapshot(player, 0), false));
    }

    /** 明确要求打开界面：书物品、快捷键、/baishishu open。 */
    public static void sendOpen(ServerPlayer player) {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                new net.baishishu.network.ScrollSyncPayload(snapshot(player, 0), true));
    }

    public static void sendHistory(ServerPlayer player, int page) {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                new net.baishishu.network.ScrollSyncPayload(snapshot(player, Math.max(0, page)), false));
    }

    public static void reply(ServerPlayer player, String message) {
        player.displayClientMessage(net.minecraft.network.chat.Component.literal(message), false);
    }
}
