package net.baishishu.data;

import net.baishishu.core.ScrollTheme;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 一名玩家的百世书档案（绑定 UUID，随世界存档持久化）。
 * 书物品只是打开界面的钥匙：复制/丢弃/交易书不会复制或转移这里的进度。
 */
public final class PlayerScroll {
    /** 存档 Schema。3 → 4：新增事务幂等锚点（settledTransactions / activeTransactionId）。 */
    public static final int SCHEMA = 4;

    /** 待结算凭据状态（与 0.3.2 的字符串完全一致，旧存档可直读）。 */
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_SETTLED = "SETTLED";
    public static final String STATUS_NEEDS_REVIEW = "NEEDS_REVIEW";

    public int schema = SCHEMA;
    public UUID owner;

    /** 当前世号，第一世为 1。真正转世结算成功才 +1。 */
    public long life = 1;
    /** 功绩余额（只用于解锁传承，不做无限属性叠加）。 */
    public int merit = 0;
    /** 永久购入的属性点；每世仅重置分配，不退还已花的功绩。 */
    public int ownedPoints = 0;
    public boolean pointsMigrated = false;
    /** 当前世分配；旧版 basics 保留给已锁定的旧配置直到转世。 */
    public final Map<String, Integer> pointAllocation = new LinkedHashMap<>();
    /** 本体精力、念头上限的最低值，防止重登后初始化覆盖本世加点。 */
    public double energyFloor;
    public double thoughtFloor;
    /** 已解锁传承 id。 */
    public final Set<String> unlocked = new LinkedHashSet<>();

    /** 本世配置。 */
    public String signature = "";
    public final List<String> basics = new ArrayList<>();
    public String challenge = "";
    /** 专修之誓/三道同修/基础流派选项涉及的主修流派 id（独立保存，不跟随本体最高熟练度）。 */
    public final List<String> mainSchools = new ArrayList<>();
    /** 配置是否已确认（确认后本世锁定）。 */
    public boolean configLocked = false;
    /** 配置确认时快照的倍率表：流派 id → 倍率。本世不被配置热改追溯改变。 */
    public final Map<String, Double> snapshotMult = new LinkedHashMap<>();
    public double snapshotGlobalMult = 1.0;

    /** 本世有效新增熟练度（拦截时按增量累加，未乘倍率）。 */
    public final Map<String, Double> lifeGain = new LinkedHashMap<>();
    /** 已发放的功绩条目（防止重复发放）。 */
    public final Set<String> meritPaid = new LinkedHashSet<>();
    /** 本世已记录的最高转数（阈值奖励用）。 */
    public int bestRank = 0;
    /** 本世已发放的转数阈值。 */
    public int bestZhuan = 0;

    /** 挑战进度。 */
    public final Set<String> biomes = new LinkedHashSet<>();
    public final Set<String> mobTypes = new LinkedHashSet<>();
    public boolean challengeDone = false;

    /**
     * 本世联动成绩（天命 / 恶意 / 道途），键值均为整数：
     * tianfu_diff、malice_diff、malice_wave、malice_final、malice_clear、daotu_trial、daotu_dao。
     * 转世结算时折成功绩，随后由 startNewLife 清空。
     */
    public final Map<String, Integer> linkProgress = new LinkedHashMap<>();

    /** 本世补给是否已领取。 */
    public boolean supplyClaimed = false;
    /** 背包放不下时留在书中的待领物品（"id|count"）。 */
    public final List<String> pendingItems = new ArrayList<>();

    /** 历史（分页）。 */
    public final List<LifeRecord> history = new ArrayList<>();

    /** 老存档首次启用基线：已建立的最高转数（不补算历史）。 */
    public boolean baselineDone = false;
    public int baselineRank = 0;

    /**
     * 待结算凭据。配合 UUID + 世号使用：
     * PENDING 表示死亡已捕获、本体重置尚未确认；SETTLED 表示已结算（幂等锚点）；
     * NEEDS_REVIEW 表示无法确认发放结果，交给管理员查询，绝不盲目重发。
     */
    public String pendingId = "";
    public String pendingStatus = "";
    public long pendingStartedAt = 0;
    public String pendingReason = "";
    public String pendingSummary = "";

    /**
     * 已把结果应用到这个存档的事务 UUID（幂等锚点，Schema 4 起）。
     * 同一 txid 第二次到达时必须直接短路：不再发功绩、不再写前世记录、不再加世数。
     */
    public final List<String> settledTransactions = new ArrayList<>();

    /** 当前未完成事务的 UUID（空串表示没有）。用于「同一玩家不许两笔未完成转世」。 */
    public String activeTransactionId = "";

    /** 当前这一世的五域江湖生平摘要（实时刷新，转世结算时拷贝进前世记录）。 */
    public final LifeBio currentBio = new LifeBio();
    /** 跨世留存的前世旧宗门因果。 */
    public final List<KarmaMemory.FactionKarma> karmaFactions = new ArrayList<>();
    /** 跨世留存的前世故人因果。 */
    public final List<KarmaMemory.NpcKarma> karmaNpcs = new ArrayList<>();
    /** 本世已触发过的前世因果回响键（防止重复刷屏）。 */
    public final Set<String> echoedThisLife = new LinkedHashSet<>();
    /** 本世是否走过「投胎重塑」。 */
    public boolean reshapedThisLife = false;
    /** 投胎重塑后等待玩家完成五域建角再对齐身份元数据的标记。 */
    public boolean pendingReshapeSync = false;

    /** 跨世永久保留：当前选用的卷轴材质皮肤 id。 */
    public String scrollTheme = ScrollTheme.GOLD.id();

    /** 本世已亲身踏足的五域大域名称集合（转世清空）。 */
    public final Set<String> visitedDomains = new LinkedHashSet<>();
    /** 本世「前世残忆」已继承的流派 id 与数值（不计入 lifeGain）。 */
    public String canyiSchool = "";
    public double canyiBonus = 0.0;
    /** 本世「孤影散修」是否已因加入势力而破誓。 */
    public boolean guyinBroken = false;
    /** 本世「宿世名望」是否已发放。 */
    public boolean mingwangGranted = false;
    /** 本世「前世余财」是否已发放。 */
    public boolean yucaiGranted = false;
    /** 本世配置确认时采集的江湖挑战基线（防止老角色白嫖既有职位/关系）。 */
    public int baselineFactionTier = 0;
    public boolean baselineLeaderOrFounder = false;
    public int baselineBonds = 0;
    public int baselineStanding = 0;

    public PlayerScroll(UUID owner) {
        this.owner = owner;
    }

    /** 有效历世：基础功绩 ≥10 的一世。 */
    public int effectiveLives() {
        int n = 0;
        for (LifeRecord r : history) {
            if (r.meritTotal >= 10) {
                n++;
            }
        }
        return n;
    }

    public double gain(String school) {
        return lifeGain.getOrDefault(school, 0.0);
    }

    public void addGain(String school, double delta) {
        if (delta <= 0) {
            return;
        }
        lifeGain.merge(school, delta, Double::sum);
    }
}
