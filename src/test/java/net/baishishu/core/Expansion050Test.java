package net.baishishu.core;

import net.baishishu.data.LifeRecord;
import net.baishishu.data.PlayerScroll;
import net.baishishu.settle.SettlementCalculator;
import net.baishishu.settle.SettlementEngine;
import net.baishishu.settle.SettlementResult;
import net.baishishu.settle.SettlementSnapshot;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 0.5.0 第二期玩法扩张离线回归验证：
 * - ScrollRules 服务端配置动态生效与默认值恢复
 * - 前世残忆（比例/封顶/确定性并列/点数上限折半）
 * - 孤影散修（未入势力 ×1.25 / 破誓 ×1.0）
 * - 5 项 11.22 五域江湖挑战判定与多版本过滤
 * - 5 款里程碑卷轴材质皮肤（24 列轮廓 + 解锁条件 + 跨世保留）
 * - 真实 11.22 JAR ASM 新增反射方法签名核对
 */
public final class Expansion050Test {
    private static int checks;

    public static void main(String[] args) throws Exception {
        testScrollRulesOverrideAndRestore();
        testCanYiCarryAndPointHalfCap();
        testGuYinChallengeMultiplier();
        testWuyuChallengesAndFiltering();
        testScrollThemesAndNewLifeRetention();
        testNewLibraryLinkSignaturesOn1122Jar();
        System.out.println("Expansion050Test passed (" + checks + " checks)");
    }

    private static void testScrollRulesOverrideAndRestore() {
        try {
            check(ScrollRules.pointPrice() == 10, "默认属性点单价应为 10");
            check(ScrollRules.maxOwnedPoints() == 100, "默认属性点上限应为 100");
            check(ScrollRules.maxPerStat() == 20, "默认单项上限应为 20");
            check(Math.abs(ScrollRules.meritMultiplier() - 1.0) < 1e-9, "默认全局功绩倍率应为 1.0");
            check(ScrollRules.allowReshape(), "默认应允许投胎重塑");

            ScrollRules.apply(25, 120, 30, 1.5, 40, false, 0.25, 8000, 2500, 50);

            PlayerScroll p = new PlayerScroll(UUID.randomUUID());
            p.life = 2;
            p.merit = 50;
            check(PointRules.buy(p, 2, 0) == null && p.merit == 25 && p.ownedPoints == 1,
                    "动态点价 25 应准确扣费加点");
            check(PointRules.buy(p, 2, 1) == null && p.merit == 0 && p.ownedPoints == 2,
                    "再买 1 点后余额应清零");
            check(PointRules.buy(p, 2, 2) != null, "功绩不足 25 应拒绝购买");
            check(PointRules.validate(p, Map.of("health", 31), "") != null,
                    "单项分配超过动态上限 30 应拒绝");

            SettlementSnapshot snap = SettlementSnapshot.builder()
                    .playerId(p.owner).transactionId(UUID.randomUUID())
                    .lifeIndex(2L).reason(SettlementEngine.REASON_LIFESPAN)
                    .zhuan(1).bestZhuan(1)
                    .challenge("school_1000").challengeDone(true)
                    .schemaVersion(PlayerScroll.SCHEMA)
                    .build();
            SettlementResult res = SettlementCalculator.compute(snap, 1_700_000_000_000L);
            check(res.meritDetail().get("第 1 转") == 15, "全局倍率 ×1.5 下第 1 转应为 15");
            check(res.meritDetail().get("挑战：一门千锤") == 30, "全局倍率 ×1.5 下挑战 20 应为 30");
            check(res.meritTotal() == 45, "总额应为 45");
            check(!ScrollRules.allowReshape(), "关闭投胎重塑应立即反映到 ScrollRules");
        } finally {
            ScrollRules.resetDefaults();
        }
        check(ScrollRules.pointPrice() == 10 && Math.abs(ScrollRules.meritMultiplier() - 1.0) < 1e-9,
                "resetDefaults 应完整恢复默认值");
    }

    private static void testCanYiCarryAndPointHalfCap() {
        check(LegacyRules.computeCanYiCarry(List.of()).amount() == 0, "空历史残忆继承量应为 0");

        LifeRecord rec = new LifeRecord();
        rec.life = 1;
        rec.schoolGain.put("jiandao", 10000.0);
        rec.schoolGain.put("yudao", 8000.0);
        LegacyRules.CanYiCarry carry = LegacyRules.computeCanYiCarry(List.of(rec));
        check("jiandao".equals(carry.schoolId()) && Math.abs(carry.amount() - 1500.0) < 1e-9,
                "10000 × 0.15 应继承剑道 1500");

        LifeRecord capped = new LifeRecord();
        capped.life = 2;
        capped.schoolGain.put("yudao", 80000.0);
        capped.schoolGain.put("bingdao", 80000.0); // 并列时字典序 bingdao < yudao
        LegacyRules.CanYiCarry capCarry = LegacyRules.computeCanYiCarry(List.of(rec, capped));
        check("bingdao".equals(capCarry.schoolId()) && Math.abs(capCarry.amount() - 5000.0) < 1e-9,
                "并列高值应按 id 升序且封顶 5000，只看最后一世");

        // 属性点折半上限检查
        PlayerScroll s = new PlayerScroll(UUID.randomUUID());
        s.life = 2;
        s.ownedPoints = 11; // 11 / 2 = 5
        check(PointRules.maxAllocatable(s, Legacies.CANYI) == 5, "11 点下前世残忆最多可配 5 点");
        check(PointRules.validate(s, Map.of("health", 5), Legacies.CANYI) == null, "分配 5 点应合法");
        check(PointRules.validate(s, Map.of("health", 6), Legacies.CANYI) != null, "分配 6 点应被拒绝");
    }

    private static void testGuYinChallengeMultiplier() {
        UUID pid = UUID.randomUUID();
        SettlementSnapshot activeSnap = SettlementSnapshot.builder()
                .playerId(pid).transactionId(UUID.randomUUID())
                .lifeIndex(2L).reason(SettlementEngine.REASON_LIFESPAN)
                .signature(Legacies.GUYIN)
                .challenge("school_1000").challengeDone(true)
                .putLinkProgress(LinkProgressRules.K_GUYIN_ACTIVE, 1)
                .schemaVersion(PlayerScroll.SCHEMA)
                .build();
        SettlementResult activeRes = SettlementCalculator.compute(activeSnap, 1_700_000_000_000L);
        check(activeRes.meritDetail().get("挑战：一门千锤") == 25,
                "孤影散修全程无籍应使 20 功绩挑战 ×1.25 = 25");

        SettlementSnapshot brokenSnap = SettlementSnapshot.builder()
                .playerId(pid).transactionId(UUID.randomUUID())
                .lifeIndex(2L).reason(SettlementEngine.REASON_LIFESPAN)
                .signature(Legacies.GUYIN)
                .challenge("school_1000").challengeDone(true)
                .putLinkProgress(LinkProgressRules.K_GUYIN_ACTIVE, 0)
                .schemaVersion(PlayerScroll.SCHEMA)
                .build();
        SettlementResult brokenRes = SettlementCalculator.compute(brokenSnap, 1_700_000_000_000L);
        check(brokenRes.meritDetail().get("挑战：一门千锤") == 20,
                "孤影散修破誓入宗后挑战功绩应回落 ×1.0 = 20");
    }

    private static void testWuyuChallengesAndFiltering() {
        check(Challenges.available(false).size() == 6, "无 11.22 时仅展示 6 项基础挑战");
        check(Challenges.available(true).size() == 11, "启用 11.22 时应展示 11 项挑战");
        check(Legacies.signatures(false).size() == 5, "无 11.22 时特色传承应为 5 项（含前世残忆）");
        check(Legacies.signatures(true).size() == 8, "启用 11.22 时特色传承应为 8 项");

        PlayerScroll s = new PlayerScroll(UUID.randomUUID());
        // 1) 位极人臣：老长老确认时 baselineFactionTier == 3 不可白嫖；新晋长老可通过
        Challenge elder = Challenges.get("wuyu_faction_elder");
        s.baselineFactionTier = 3;
        check(!LegacyRules.evaluateWuyuChallenge(elder, s, true, false), "确认时已是长老不得白嫖位极人臣");
        s.baselineFactionTier = 2;
        check(LegacyRules.evaluateWuyuChallenge(elder, s, true, false), "从普通成员晋升长老应达成位极人臣");

        // 2) 开宗立派：确认时已是掌门不可白嫖；新创宗门或升掌门可通过
        Challenge leader = Challenges.get("wuyu_faction_leader");
        s.baselineLeaderOrFounder = true;
        check(!LegacyRules.evaluateWuyuChallenge(leader, s, true, true), "确认时已是掌门不得白嫖开宗立派");
        s.baselineLeaderOrFounder = false;
        check(LegacyRules.evaluateWuyuChallenge(leader, s, true, true), "确认后登顶掌门/创宗应达成开宗立派");

        // 3) 纵横五域
        Challenge wuyu = Challenges.get("wuyu_domains_3");
        s.visitedDomains.add("CENTER");
        s.visitedDomains.add("SOUTH");
        check(!LegacyRules.evaluateWuyuChallenge(wuyu, s, false, false), "仅 2 域未满 3 域");
        s.visitedDomains.add("EAST");
        check(LegacyRules.evaluateWuyuChallenge(wuyu, s, false, false), "踏足 3 域应达成纵横五域");

        // 4) 情义江湖
        Challenge social = Challenges.get("wuyu_social_bond");
        s.baselineBonds = 1;
        s.currentBio.swornCount = 1;
        check(!LegacyRules.evaluateWuyuChallenge(social, s, false, false), "原有 1 结义不得白嫖");
        s.currentBio.companionCount = 1;
        check(LegacyRules.evaluateWuyuChallenge(social, s, false, false), "本世新结伴侣 +1 应达成情义江湖");

        // 5) 威震天下
        Challenge standing = Challenges.get("wuyu_standing_50");
        s.baselineStanding = 60;
        s.currentBio.fame = 80;
        check(!LegacyRules.evaluateWuyuChallenge(standing, s, false, false), "初始声望已 ≥50 不得白嫖");
        int[] blockedProg = LegacyRules.challengeProgress(standing, s);
        check(blockedProg[0] == 0 && blockedProg[1] == 50,
                "初始声望已 ≥50 且未达成时进度条应显示 0/50 而非误导满格");
        s.baselineStanding = 20;
        s.currentBio.fame = 10;
        s.currentBio.morality = -55;
        check(LegacyRules.evaluateWuyuChallenge(standing, s, false, false), "|道德|=55 ≥50 应达成威震天下");
        int[] normalProg = LegacyRules.challengeProgress(standing, s);
        check(normalProg[0] == 50 && normalProg[1] == 50,
                "初始 <50 且 |道德|=55 时进度应显示 50/50");
    }

    private static void testScrollThemesAndNewLifeRetention() {
        check(ScrollTheme.values().length == 5, "应有 5 款卷轴皮肤");
        for (ScrollTheme t : ScrollTheme.values()) {
            check(t.rollerProfile().length == 24, t.id() + " 立轴像素轮廓应为 24 列");
        }
        check(ScrollTheme.byId("unknown") == ScrollTheme.GOLD, "未知皮肤 id 应安全回退鎏金古轴");
        check(ScrollTheme.GOLD.isUnlocked(List.of(), 0), "鎏金古轴应默认解锁");
        check(!ScrollTheme.BAMBOO.isUnlocked(List.of(), 0), "0 有效历世不应解锁青竹木轴");
        check(ScrollTheme.BAMBOO.isUnlocked(List.of(), 1), "1 有效历世应解锁青竹木轴");
        check(!ScrollTheme.BRONZE.isUnlocked(List.of(), 2) && ScrollTheme.BRONZE.isUnlocked(List.of(), 3),
                "玄铜古轴应于 3 有效历世解锁");
        check(!ScrollTheme.JADE.isUnlocked(List.of(), 4) && ScrollTheme.JADE.isUnlocked(List.of(), 5),
                "寒玉白轴应于 5 有效历世解锁");
        check(!ScrollTheme.AMETHYST.isUnlocked(List.of(), 9) && ScrollTheme.AMETHYST.isUnlocked(List.of(), 10),
                "紫金仙轴应于 10 有效历世解锁");
        check(ScrollTheme.JADE.isUnlocked(List.of("milestone_lives_5"), 0), "已解锁里程碑凭据亦应解锁寒玉白轴");
        check(ScrollTheme.AMETHYST.isUnlocked(List.of("milestone_lives_10"), 0), "已解锁里程碑凭据亦应解锁紫金仙轴");

        PlayerScroll s = new PlayerScroll(UUID.randomUUID());
        s.scrollTheme = ScrollTheme.AMETHYST.id();
        s.visitedDomains.add("NORTH");
        s.canyiSchool = "jiandao";
        s.canyiBonus = 500;
        s.guyinBroken = true;
        s.mingwangGranted = true;
        s.yucaiGranted = true;
        s.baselineFactionTier = 4;
        s.baselineLeaderOrFounder = true;
        s.baselineBonds = 2;
        s.baselineStanding = 45;

        SettlementEngine.applyNewLife(s);
        check(ScrollTheme.AMETHYST.id().equals(s.scrollTheme), "转世后已选卷轴皮肤必须永久保留");
        check(s.visitedDomains.isEmpty() && s.canyiSchool.isEmpty() && s.canyiBonus == 0
                        && !s.guyinBroken && !s.mingwangGranted && !s.yucaiGranted
                        && s.baselineFactionTier == 0 && !s.baselineLeaderOrFounder
                        && s.baselineBonds == 0 && s.baselineStanding == 0,
                "转世后所有 0.5.0 本世临时字段与基线必须完整清空");
    }

    private static void testNewLibraryLinkSignaturesOn1122Jar() throws IOException {
        Path jar1122 = null;
        for (Path cand : List.of(
                Path.of("D:/daima/mcmod/蛊真人本体/guzhenren蛊真人11.22-宗门家族优化.jar"),
                Path.of("D:/cxdownload/guzhenren蛊真人11.22-宗门家族优化.jar"))) {
            if (Files.isRegularFile(cand)) {
                jar1122 = cand;
                break;
            }
        }
        check(jar1122 != null, "应找到本机 11.22 整包用于核对 0.5.0 新增反射签名");
        try (ZipFile zip = new ZipFile(jar1122.toFile())) {
            assertMethods(zip, "com/guzhenrenlibrary/wuyu/WuyuLayout.class", List.of(
                    "domainAtBent(II)Lcom/guzhenrenlibrary/wuyu/WuyuLayout$Domain;"
            ));
            assertEnumClass(zip, "com/guzhenrenlibrary/wuyu/WuyuLayout$Domain.class",
                    List.of("NORTH", "WEST", "CENTER", "SOUTH", "EAST"),
                    List.of("chineseName()Ljava/lang/String;"));
            assertMethods(zip, "com/guzhenrenlibrary/faction/FactionRank.class", List.of(
                    "isElder()Z",
                    "isLeader()Z"
            ));
            assertMethods(zip, "com/guzhenrenlibrary/economy/YuanShiWallet.class", List.of(
                    "credit(Lnet/minecraft/server/level/ServerPlayer;ILjava/lang/String;)Lcom/guzhenrenlibrary/economy/YuanShiWallet$CreditResult;"
            ));
            assertMethods(zip, "com/guzhenrenlibrary/economy/YuanShiWallet$CreditResult.class", List.of(
                    "credited()I",
                    "pending()I",
                    "duplicate()Z",
                    "message()Ljava/lang/String;"
            ));
        }
    }

    private static void assertEnumClass(ZipFile zip, String entryName,
                                        List<String> constants, List<String> signatures) throws IOException {
        ClassNode cn = readClass(zip, entryName);
        check("java/lang/Enum".equals(cn.superName), entryName + " 应继承 java/lang/Enum（以提供 Enum#name()）");
        for (String c : constants) {
            boolean found = false;
            for (var fn : cn.fields) {
                if (c.equals(fn.name)) {
                    found = true;
                    break;
                }
            }
            check(found, entryName + " 缺少枚举常量: " + c);
        }
        assertMethodsOnNode(cn, entryName, signatures);
    }

    private static ClassNode readClass(ZipFile zip, String entryName) throws IOException {
        ZipEntry entry = zip.getEntry(entryName);
        check(entry != null, "11.22 中应存在类: " + entryName);
        byte[] bytes;
        try (var in = zip.getInputStream(entry)) {
            bytes = in.readAllBytes();
        }
        ClassNode cn = new ClassNode();
        new ClassReader(bytes).accept(cn, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return cn;
    }

    private static void assertMethods(ZipFile zip, String entryName, List<String> signatures) throws IOException {
        assertMethodsOnNode(readClass(zip, entryName), entryName, signatures);
    }

    private static void assertMethodsOnNode(ClassNode cn, String entryName, List<String> signatures) {
        List<String> actual = new ArrayList<>();
        for (MethodNode mn : cn.methods) {
            actual.add(mn.name + mn.desc);
        }
        for (String sig : signatures) {
            check(actual.contains(sig), entryName + " 缺少方法: " + sig);
        }
    }

    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
        checks++;
    }
}
