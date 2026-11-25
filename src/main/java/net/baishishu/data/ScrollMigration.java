package net.baishishu.data;

/**
 * 0.3.2（Schema 3）→ 0.3.3（Schema 4）的存档迁移（B1-01 第十一步）。
 *
 * <p><b>只做判定，不碰 NBT</b>：{@link ScrollStore} 负责读出旧字段，
 * 本类只决定"这些字段在 Schema 4 下应该长什么样"。这样 T21–T23 能在纯 JVM 下真跑。
 *
 * <p>迁移原则（逐条对应需求）：
 * <ul>
 *   <li><b>只增不改</b>：前世记录、功绩、永久属性点、传承、挑战、主修流派、历史统计一律保留
 *       —— 这些字段本来就被 {@link ScrollStore} 原样读出来了，本类不动它们；</li>
 *   <li>旧 {@code PENDING}：0.3.2 没有持久化前世快照，<b>不能伪造</b>，
 *       一律转 {@code NEEDS_REVIEW} 并留下原因；</li>
 *   <li>旧 {@code NEEDS_REVIEW}：保持原状；</li>
 *   <li>旧 {@code SETTLED}：只做对账，<b>不重复结算</b>（它已经是幂等锚点）。</li>
 * </ul>
 */
public final class ScrollMigration {

    public static final String LEGACY_PENDING_NOTE =
            "旧版 PENDING：0.3.2 没有持久化前世快照，无法自动结算，需人工确认";

    private ScrollMigration() {
    }

    /** 迁移结果。 */
    public enum Outcome {
        /** 已经是 Schema 4，无需迁移。 */
        UNCHANGED,
        /** 完成 3 → 4 迁移。 */
        MIGRATED,
        /** 完成迁移，且发现旧 PENDING，需要为它建一条待审核占位事务。 */
        MIGRATED_NEEDS_REVIEW
    }

    /**
     * 就地迁移一个档案。
     *
     * @param s            已由 {@link ScrollStore} 读出旧字段的档案
     * @param storedSchema 存档里写着的 schema（0 表示缺字段的老档）
     */
    public static Outcome migrate(PlayerScroll s, int storedSchema) {
        if (s == null) {
            return Outcome.UNCHANGED;
        }
        if (storedSchema >= PlayerScroll.SCHEMA) {
            s.schema = PlayerScroll.SCHEMA;
            return Outcome.UNCHANGED;
        }

        boolean needsReview = false;
        String status = s.pendingStatus == null ? "" : s.pendingStatus;

        if (PlayerScroll.STATUS_PENDING.equals(status)) {
            // 旧版死亡已捕获、但本体重置结果没有被可靠记录 → 不允许自动结算
            s.pendingStatus = PlayerScroll.STATUS_NEEDS_REVIEW;
            String base = s.pendingReason == null || s.pendingReason.isEmpty() ? "" : s.pendingReason + "；";
            s.pendingReason = base + LEGACY_PENDING_NOTE;
            needsReview = true;
        }
        // NEEDS_REVIEW：原样保留；SETTLED：原样保留（下面只做对账）；空：不动。

        s.schema = PlayerScroll.SCHEMA;
        return needsReview ? Outcome.MIGRATED_NEEDS_REVIEW : Outcome.MIGRATED;
    }

    /**
     * 旧 SETTLED 的对账：该世应当已经在 history 里有记录。
     *
     * @return true 表示对账通过（或无需对账）；false 表示数据可疑，调用方只记录告警，<b>绝不擅自补发</b>
     */
    public static boolean verifySettled(PlayerScroll s) {
        if (s == null || !PlayerScroll.STATUS_SETTLED.equals(s.pendingStatus)) {
            return true;
        }
        if (s.life <= 1) {
            // 第 1 世就 SETTLED，说明数据本身对不上，交给人工看
            return false;
        }
        for (LifeRecord r : s.history) {
            if (r.life == s.life - 1) {
                return true;
            }
        }
        return false;
    }
}
