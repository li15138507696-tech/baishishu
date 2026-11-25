package net.baishishu.data;

import java.util.UUID;

/**
 * Schema 3 → 4 迁移回归：T21–T23 + 旧 SETTLED 对账。
 *
 * <p>零依赖 main() 断言，`gradlew scrollMigrationTest` 或 `gradlew test` 会真实执行。
 * 只用 {@link PlayerScroll} 与 {@link ScrollMigration}（都不依赖 Minecraft），
 * NBT 层由 {@link ScrollStore} 负责，见交付报告「未覆盖项」。
 */
public final class ScrollMigrationTest {

    private static int checks;

    public static void main(String[] args) {
        t21LegacyNormalSave();
        t22LegacyPending();
        t23LegacyNeedsReview();
        legacySettled();
        alreadySchema4();
        missingSchema();
        System.out.println("ScrollMigrationTest passed (" + checks + " checks)");
    }

    /** T21 0.3.2 正常存档：只升 schema，一个字段都不许动。 */
    private static void t21LegacyNormalSave() {
        PlayerScroll s = legacyScroll();
        int merit = s.merit;
        int points = s.ownedPoints;
        int unlocked = s.unlocked.size();
        int history = s.history.size();
        int schools = s.mainSchools.size();
        String signature = s.signature;
        String challenge = s.challenge;

        ScrollMigration.Outcome out = ScrollMigration.migrate(s, 3);
        check(out == ScrollMigration.Outcome.MIGRATED, "T21 应判为已迁移，实际=" + out);
        check(s.schema == PlayerScroll.SCHEMA, "T21 schema 应升到 4，实际=" + s.schema);
        check(s.merit == merit, "T21 功绩必须保留");
        check(s.ownedPoints == points, "T21 永久属性点必须保留");
        check(s.unlocked.size() == unlocked, "T21 已解锁传承必须保留");
        check(s.history.size() == history, "T21 前世记录必须保留");
        check(s.mainSchools.size() == schools, "T21 主修流派必须保留");
        check(signature.equals(s.signature), "T21 特色传承必须保留");
        check(challenge.equals(s.challenge), "T21 挑战必须保留");
        check(s.pointAllocation.size() == 2, "T21 属性点分配必须保留");
        check(s.biomes.size() == 3 && s.mobTypes.size() == 2, "T21 挑战统计必须保留");
        check(s.linkProgress.size() == 2, "T21 联动进度必须保留");
        check(s.pendingStatus.isEmpty(), "T21 原本没有待结算凭据，迁移后也不该有");
        check(s.settledTransactions.isEmpty(), "T21 不该凭空造出幂等锚点");
    }

    /** T22 0.3.2 PENDING：必须转 NEEDS_REVIEW，且不许伪造快照。 */
    private static void t22LegacyPending() {
        PlayerScroll s = legacyScroll();
        s.pendingStatus = PlayerScroll.STATUS_PENDING;
        s.pendingId = "old-pending-id";
        s.pendingReason = "本体重置";

        ScrollMigration.Outcome out = ScrollMigration.migrate(s, 3);
        check(out == ScrollMigration.Outcome.MIGRATED_NEEDS_REVIEW,
                "T22 PENDING 应判为需要人工审核，实际=" + out);
        check(PlayerScroll.STATUS_NEEDS_REVIEW.equals(s.pendingStatus),
                "T22 必须转成 NEEDS_REVIEW，实际=" + s.pendingStatus);
        check(s.pendingReason.contains("旧版 PENDING"), "T22 应留下可读原因，实际=" + s.pendingReason);
        check(s.history.size() == 4 && s.merit == 340, "T22 历史与功绩仍须完整保留");
        check(s.schema == PlayerScroll.SCHEMA, "T22 schema 应升到 4");
    }

    /** T23 0.3.2 NEEDS_REVIEW：保持审核状态。 */
    private static void t23LegacyNeedsReview() {
        PlayerScroll s = legacyScroll();
        s.pendingStatus = PlayerScroll.STATUS_NEEDS_REVIEW;
        s.pendingReason = "旧版结算异常";

        ScrollMigration.Outcome out = ScrollMigration.migrate(s, 3);
        check(out == ScrollMigration.Outcome.MIGRATED, "T23 应判为普通迁移，实际=" + out);
        check(PlayerScroll.STATUS_NEEDS_REVIEW.equals(s.pendingStatus), "T23 必须继续保留审核状态");
        check("旧版结算异常".equals(s.pendingReason), "T23 原有原因不得被覆盖");
        check(s.history.size() == 4, "T23 历史必须保留");
    }

    /** 额外：旧 SETTLED 只对账，不重复结算。 */
    private static void legacySettled() {
        PlayerScroll s = legacyScroll();
        s.pendingStatus = PlayerScroll.STATUS_SETTLED;
        ScrollMigration.migrate(s, 3);
        check(PlayerScroll.STATUS_SETTLED.equals(s.pendingStatus), "SETTLED 应保持 SETTLED");
        check(s.history.size() == 4, "SETTLED 迁移不得改历史");
        check(s.settledTransactions.isEmpty(), "SETTLED 迁移不得伪造幂等锚点");
        check(ScrollMigration.verifySettled(s), "对账：life-1 有历史记录，应通过");

        PlayerScroll bad = legacyScroll();
        bad.pendingStatus = PlayerScroll.STATUS_SETTLED;
        bad.history.clear();
        check(!ScrollMigration.verifySettled(bad), "对账：没有对应历史时应报告可疑");
    }

    /** 已经是 Schema 4：不动。 */
    private static void alreadySchema4() {
        PlayerScroll s = legacyScroll();
        s.pendingStatus = PlayerScroll.STATUS_PENDING;
        ScrollMigration.Outcome out = ScrollMigration.migrate(s, 4);
        check(out == ScrollMigration.Outcome.UNCHANGED, "Schema 4 不该再迁移，实际=" + out);
        check(PlayerScroll.STATUS_PENDING.equals(s.pendingStatus), "Schema 4 不该改状态");
    }

    /** 缺 schema 字段的老档：按需要迁移处理。 */
    private static void missingSchema() {
        PlayerScroll s = legacyScroll();
        s.pendingStatus = PlayerScroll.STATUS_PENDING;
        ScrollMigration.Outcome out = ScrollMigration.migrate(s, 0);
        check(out == ScrollMigration.Outcome.MIGRATED_NEEDS_REVIEW, "缺 schema 时应按旧档迁移");
        check(s.schema == PlayerScroll.SCHEMA, "缺 schema 时应补齐到 4");
    }

    // ------------------------------------------------------------------ 夹具

    /** 模拟一份 0.3.2 的档案（字段与 0.3.2 的写盘内容一一对应）。 */
    private static PlayerScroll legacyScroll() {
        PlayerScroll s = new PlayerScroll(UUID.randomUUID());
        s.schema = 3;
        s.life = 5;
        s.merit = 340;
        s.ownedPoints = 12;
        s.pointsMigrated = true;
        s.unlocked.add("basic_max_health");
        s.unlocked.add("basic_speed");
        s.unlocked.add("niming_zhi_tu");
        s.signature = "niming_zhi_tu";
        s.basics.add("basic_max_health");
        s.basics.add("basic_speed");
        s.mainSchools.add("jiandao");
        s.challenge = "school_1000";
        s.challengeDone = true;
        s.configLocked = true;
        s.pointAllocation.put("health", 3);
        s.pointAllocation.put("attack", 2);
        s.biomes.add("minecraft:plains");
        s.biomes.add("minecraft:desert");
        s.biomes.add("minecraft:forest");
        s.mobTypes.add("minecraft:zombie");
        s.mobTypes.add("minecraft:skeleton");
        s.linkProgress.put("tianfu_diff", 2);
        s.linkProgress.put("malice_wave", 3);
        s.bestRank = 4;
        s.bestZhuan = 3;
        s.baselineRank = 1;
        for (int i = 1; i <= 4; i++) {
            LifeRecord r = new LifeRecord();
            r.life = i;
            r.reason = "寿元耗尽";
            r.rank = i;
            r.zhuan = Math.min(3, i);
            r.meritTotal = 80 + i;
            r.settledAt = 1_600_000_000_000L + i;
            s.history.add(r);
        }
        return s;
    }

    private static void check(boolean condition, String reason) {
        checks++;
        if (!condition) {
            throw new AssertionError(reason);
        }
    }

    private ScrollMigrationTest() {
    }
}
