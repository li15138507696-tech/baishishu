package net.baishishu.settle;

import net.baishishu.data.PlayerScroll;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 结算引擎回归：T01–T05、T11–T20、T24。
 *
 * <p>零依赖 main() 断言，`gradlew settlementEngineTest` 或 `gradlew test` 会真实执行。
 *
 * <p>「崩溃」的模拟方式：每个阶段落盘之后，<b>另建一个引擎实例</b>（同一个 WAL 目录、
 * 同一份 PlayerScroll），再从 WAL 恢复——正是"进程重开、存档还在"的真实场景。
 */
public final class SettlementEngineTest {

    private static int checks;

    public static void main(String[] args) throws Exception {
        t01NormalDeath();
        t02LifespanExhausted();
        t03OrdinaryDeathNoReincarnation();
        t04DuplicateDeathTrigger();
        t05DuplicateResetAnchor();
        t11CapturedCrash();
        t12ResetConfirmedCrash();
        t13RewardsPreparedCrash();
        t14RewardsCommittedCrash();
        t15NewLifeStartedCrash();
        t16CompletedReenter();
        t17DuplicateMerit();
        t18DuplicateHistory();
        t19DuplicateLifeIncrement();
        t20DuplicatePermanentPoints();
        t24TwoPlayersConcurrent();
        System.out.println("SettlementEngineTest passed (" + checks + " checks)");
    }

    // ------------------------------------------------------------------ 基础测试

    /** T01 正常死亡（XIUWEI 关闭：死亡即重置）。 */
    private static void t01NormalDeath() throws Exception {
        FakeHost h = new FakeHost();
        UUID p = UUID.randomUUID();
        PlayerScroll s = prepare(h, p);
        SettlementEngine e = engine(h);

        SettlementTransaction tx = e.captureDeath(p, SettlementEngine.REASON_DEATH_RESET);
        check(tx != null, "T01 捕获应成功");
        check(e.load(p, tx.transactionId()).phase() == SettlementPhase.CAPTURED, "T01 阶段应为 CAPTURED");
        check(tx.transactionId().toString().equals(s.activeTransactionId), "T01 存档应记住活动事务");
        check(PlayerScroll.STATUS_PENDING.equals(s.pendingStatus), "T01 凭据应为 PENDING");
        SettlementSnapshot snap = e.load(p, tx.transactionId()).snapshot();
        check(snap != null, "T01 快照必须落盘");
        check(snap.rank() == 3 && snap.zhuan() == 2, "T01 快照应抓到重置前的境界/转数，实际 "
                + (snap == null ? "null" : snap.rank() + "/" + snap.zhuan()));
        check(!snap.captureRacedReset(), "T01 不该判为捕获竞态");

        h.resetNative(p); // 本体重置完成
        check(e.confirmReset(p, SettlementEngine.REASON_DEATH_RESET), "T01 结算应成功");

        check(s.life == 2, "T01 世数应 +1，实际=" + s.life);
        check(s.merit == 60, "T01 功绩应为 60（转数 30 + 剑道 30），实际=" + s.merit);
        check(s.history.size() == 1, "T01 前世记录应恰好 1 条");
        check(s.history.get(0).life == 1, "T01 前世记录世号应为 1");
        check(s.history.get(0).meritTotal == 60, "T01 前世记录功绩应为 60");
        check(s.history.get(0).rank == 3, "T01 前世记录应保留境界 3");
        check(s.settledTransactions.contains(tx.transactionId().toString()), "T01 应记下幂等锚点");
        check(s.activeTransactionId.isEmpty(), "T01 完成后应清空活动事务");
        check(e.load(p, tx.transactionId()).phase() == SettlementPhase.COMPLETED, "T01 事务应 COMPLETED");
        check(s.lifeGain.isEmpty() && s.meritPaid.isEmpty() && s.bestZhuan == 0,
                "T01 新一世应清空本世进度");
        check(s.unlocked.size() == 1 && s.unlocked.contains("milestone_lives_1"),
                "T01 第 1 个有效历世应仅解锁 1 世里程碑");
        check(h.completed.size() == 1, "T01 完成回调应触发一次");
    }

    /** T02 寿元耗尽：原因必须以锚点确认的为准，而不是捕获时的占位。 */
    private static void t02LifespanExhausted() throws Exception {
        FakeHost h = new FakeHost();
        UUID p = UUID.randomUUID();
        PlayerScroll s = prepare(h, p);
        SettlementEngine e = engine(h);

        SettlementTransaction tx = e.captureDeath(p, SettlementEngine.REASON_DEATH_RESET);
        h.resetNative(p);
        check(e.confirmReset(p, SettlementEngine.REASON_LIFESPAN), "T02 结算应成功");
        check("寿元耗尽".equals(s.history.get(0).reason),
                "T02 前世记录原因应为寿元耗尽，实际=" + s.history.get(0).reason);
        check("寿元耗尽".equals(e.load(p, tx.transactionId()).reason()),
                "T02 事务原因应被锚点改写成寿元耗尽");
    }

    /** T03 普通死亡不触发转世，且不把玩家锁死。 */
    private static void t03OrdinaryDeathNoReincarnation() throws Exception {
        FakeHost h = new FakeHost();
        UUID p = UUID.randomUUID();
        PlayerScroll s = prepare(h, p);
        SettlementEngine e = engine(h);

        SettlementTransaction tx1 = e.captureDeath(p, SettlementEngine.REASON_DEATH_RESET);
        // 普通死亡：本体 pc281 shouyuan>0 直接 return，锚点不会被命中
        check(s.life == 1, "T03 普通死亡不该加世数");
        check(s.history.isEmpty(), "T03 普通死亡不该产生前世记录");
        check(s.merit == 0, "T03 普通死亡不该发功绩");

        // 之后真正的转世：应自动作废那笔空事务并新建
        SettlementTransaction tx2 = e.captureDeath(p, SettlementEngine.REASON_DEATH_RESET);
        check(tx2 != null, "T03 第二次捕获应成功");
        check(!tx2.transactionId().equals(tx1.transactionId()), "T03 应是一笔新事务");
        check(e.load(p, tx1.transactionId()).phase() == SettlementPhase.CANCELLED,
                "T03 普通死亡留下的空事务应被作废");
        check(e.load(p, tx2.transactionId()).phase() == SettlementPhase.CAPTURED, "T03 新事务应为 CAPTURED");
    }

    /** T04 同一死亡事件重复触发：不能重复结算。 */
    private static void t04DuplicateDeathTrigger() throws Exception {
        FakeHost h = new FakeHost();
        UUID p = UUID.randomUUID();
        PlayerScroll s = prepare(h, p);
        SettlementEngine e = engine(h);

        SettlementTransaction tx1 = e.captureDeath(p, SettlementEngine.REASON_DEATH_RESET);
        SettlementTransaction tx2 = e.captureDeath(p, SettlementEngine.REASON_DEATH_RESET);
        check(tx1 != null && tx2 != null, "T04 两次捕获都应返回事务");
        h.resetNative(p);
        check(e.confirmReset(p, SettlementEngine.REASON_DEATH_RESET), "T04 结算应成功");
        check(s.history.size() == 1, "T04 只允许一条前世记录，实际=" + s.history.size());
        check(s.merit == 60, "T04 功绩只发一次，实际=" + s.merit);
        check(s.life == 2, "T04 世数只加一次，实际=" + s.life);
    }

    /** T05 同一重置锚点重复执行：第二次必须无效。 */
    private static void t05DuplicateResetAnchor() throws Exception {
        FakeHost h = new FakeHost();
        UUID p = UUID.randomUUID();
        PlayerScroll s = prepare(h, p);
        SettlementEngine e = engine(h);

        check(!e.confirmReset(p, SettlementEngine.REASON_DEATH_RESET), "T05 没有事务时锚点应无效");
        SettlementTransaction tx = e.captureDeath(p, SettlementEngine.REASON_DEATH_RESET);
        h.resetNative(p);
        check(e.confirmReset(p, SettlementEngine.REASON_DEATH_RESET), "T05 首次锚点应成功");
        int meritAfterFirst = s.merit;
        long lifeAfterFirst = s.life;
        check(!e.confirmReset(p, SettlementEngine.REASON_DEATH_RESET), "T05 第二次锚点必须无效");
        check(s.merit == meritAfterFirst, "T05 功绩不得因重复锚点变化");
        check(s.life == lifeAfterFirst, "T05 世数不得因重复锚点变化");
        check(s.history.size() == 1, "T05 前世记录不得重复");
        check(e.load(p, tx.transactionId()).phase() == SettlementPhase.COMPLETED, "T05 事务保持 COMPLETED");
    }

    // ------------------------------------------------------------------ 崩溃恢复

    /** T11 CAPTURED 后崩溃：能证明未重置 → 作废；证明不了 → 等人工审核。 */
    private static void t11CapturedCrash() throws Exception {
        // 11a：本体没重置（转数还在）
        FakeHost h1 = new FakeHost();
        UUID p1 = UUID.randomUUID();
        PlayerScroll s1 = prepare(h1, p1);
        SettlementEngine e1 = engine(h1);
        SettlementTransaction tx1 = e1.captureDeath(p1, SettlementEngine.REASON_DEATH_RESET);
        SettlementEngine reopened1 = reopen(e1, h1);
        reopened1.recover(p1);
        check(reopened1.load(p1, tx1.transactionId()).phase() == SettlementPhase.CANCELLED,
                "T11a 可证明未重置时应自动作废");
        check(s1.life == 1 && s1.history.isEmpty() && s1.merit == 0, "T11a 不得擅自结算");

        // 11b：本体已重置，但 RESET_CONFIRMED 没落盘（真不可证明）
        FakeHost h2 = new FakeHost();
        UUID p2 = UUID.randomUUID();
        PlayerScroll s2 = prepare(h2, p2);
        SettlementEngine e2 = engine(h2);
        SettlementTransaction tx2 = e2.captureDeath(p2, SettlementEngine.REASON_DEATH_RESET);
        h2.resetNative(p2); // 重置发生了，但进程在写 RESET_CONFIRMED 之前死掉
        SettlementEngine reopened2 = reopen(e2, h2);
        reopened2.recover(p2);
        check(reopened2.load(p2, tx2.transactionId()).phase() == SettlementPhase.CAPTURED,
                "T11b 证明不了时必须停在 CAPTURED 等人工审核");
        check(s2.life == 1 && s2.history.isEmpty() && s2.merit == 0, "T11b 绝不擅自结算");
    }

    /** T12 RESET_CONFIRMED 后崩溃 → 自动续跑到底。 */
    private static void t12ResetConfirmedCrash() throws Exception {
        FakeHost h = new FakeHost();
        UUID p = UUID.randomUUID();
        PlayerScroll s = prepare(h, p);
        SettlementEngine e = engine(h);
        SettlementTransaction tx = e.captureDeath(p, SettlementEngine.REASON_DEATH_RESET);
        h.resetNative(p);
        check(e.stepOneStage(p) == SettlementPhase.RESET_CONFIRMED, "T12 应停在 RESET_CONFIRMED");

        SettlementEngine reopened = reopen(e, h);
        reopened.recover(p);
        check(reopened.load(p, tx.transactionId()).phase() == SettlementPhase.COMPLETED,
                "T12 恢复后应 COMPLETED");
        check(s.merit == 60 && s.history.size() == 1 && s.life == 2, "T12 奖励与新一世都应完成");
    }

    /** T13 REWARDS_PREPARED 后崩溃 → 幂等提交。 */
    private static void t13RewardsPreparedCrash() throws Exception {
        FakeHost h = new FakeHost();
        UUID p = UUID.randomUUID();
        PlayerScroll s = prepare(h, p);
        SettlementEngine e = engine(h);
        SettlementTransaction tx = e.captureDeath(p, SettlementEngine.REASON_DEATH_RESET);
        h.resetNative(p);
        check(e.stepOneStage(p) == SettlementPhase.RESET_CONFIRMED, "T13 第 1 步");
        check(e.stepOneStage(p) == SettlementPhase.REWARDS_PREPARED, "T13 第 2 步");
        check(s.merit == 0, "T13 准备阶段不该发功绩");

        SettlementEngine reopened = reopen(e, h);
        reopened.recover(p);
        check(reopened.load(p, tx.transactionId()).phase() == SettlementPhase.COMPLETED, "T13 应完成");
        check(s.merit == 60 && s.history.size() == 1, "T13 功绩与前世纪录各一次");
    }

    /** T14 REWARDS_COMMITTED 后崩溃 → 不重复发奖，只补新一世。 */
    private static void t14RewardsCommittedCrash() throws Exception {
        FakeHost h = new FakeHost();
        UUID p = UUID.randomUUID();
        PlayerScroll s = prepare(h, p);
        SettlementEngine e = engine(h);
        SettlementTransaction tx = e.captureDeath(p, SettlementEngine.REASON_DEATH_RESET);
        h.resetNative(p);
        e.stepOneStage(p);
        e.stepOneStage(p);
        check(e.stepOneStage(p) == SettlementPhase.REWARDS_COMMITTED, "T14 应停在 REWARDS_COMMITTED");
        check(s.merit == 60, "T14 提交阶段应已发功绩");
        check(s.life == 1, "T14 此时还没进新一世");

        SettlementEngine reopened = reopen(e, h);
        reopened.recover(p);
        check(reopened.load(p, tx.transactionId()).phase() == SettlementPhase.COMPLETED, "T14 应完成");
        check(s.merit == 60, "T14 功绩不得二次发放，实际=" + s.merit);
        check(s.history.size() == 1, "T14 前世记录不得重复");
        check(s.life == 2, "T14 应进入第 2 世");
    }

    /** T15 NEW_LIFE_STARTED 后崩溃 → 只补 COMPLETED。 */
    private static void t15NewLifeStartedCrash() throws Exception {
        FakeHost h = new FakeHost();
        UUID p = UUID.randomUUID();
        PlayerScroll s = prepare(h, p);
        SettlementEngine e = engine(h);
        SettlementTransaction tx = e.captureDeath(p, SettlementEngine.REASON_DEATH_RESET);
        h.resetNative(p);
        e.stepOneStage(p);
        e.stepOneStage(p);
        e.stepOneStage(p);
        check(e.stepOneStage(p) == SettlementPhase.NEW_LIFE_STARTED, "T15 应停在 NEW_LIFE_STARTED");
        check(s.life == 2, "T15 新一世已开始");

        SettlementEngine reopened = reopen(e, h);
        reopened.recover(p);
        check(reopened.load(p, tx.transactionId()).phase() == SettlementPhase.COMPLETED, "T15 应完成");
        check(s.life == 2, "T15 世数不得再加，实际=" + s.life);
        check(s.merit == 60, "T15 功绩不得再发");
    }

    /** T16 COMPLETED 后重新进入服务器：无副作用，WAL 归档。 */
    private static void t16CompletedReenter() throws Exception {
        FakeHost h = new FakeHost();
        UUID p = UUID.randomUUID();
        PlayerScroll s = prepare(h, p);
        SettlementEngine e = engine(h);
        SettlementTransaction tx = e.captureDeath(p, SettlementEngine.REASON_DEATH_RESET);
        h.resetNative(p);
        e.confirmReset(p, SettlementEngine.REASON_DEATH_RESET);

        Path wal = e.journal().fileFor(p, tx.transactionId());
        check(Files.isRegularFile(wal), "T16 完成后 WAL 应仍然存在（未确认落盘前不许删）");

        SettlementEngine reopened = reopen(e, h);
        reopened.recover(p);
        check(!Files.exists(wal), "T16 恢复后应把已确认的 WAL 移入 archive/");
        check(Files.isRegularFile(reopened.journal().archiveDir(p).resolve(wal.getFileName())),
                "T16 archive 目录里应有该事务");
        check(s.life == 2 && s.merit == 60 && s.history.size() == 1, "T16 重进不应有任何副作用");
    }

    // ------------------------------------------------------------------ 幂等

    /** T17 重复发放功绩：WAL 落后于存档时，守卫必须拦住。 */
    private static void t17DuplicateMerit() throws Exception {
        FakeHost h = new FakeHost();
        UUID p = UUID.randomUUID();
        PlayerScroll s = prepare(h, p);
        SettlementEngine e = engine(h);
        SettlementTransaction tx = e.captureDeath(p, SettlementEngine.REASON_DEATH_RESET);
        h.resetNative(p);
        check(e.stepOneStage(p) == SettlementPhase.RESET_CONFIRMED, "T17 第 1 步");
        // 模拟「存档已经提交、但 WAL 的阶段记录丢了」
        s.settledTransactions.add(tx.transactionId().toString());
        check(e.stepOneStage(p) == SettlementPhase.REWARDS_PREPARED, "T17 第 2 步");
        check(e.stepOneStage(p) == SettlementPhase.REWARDS_COMMITTED, "T17 第 3 步");
        check(s.merit == 0, "T17 已应用过的事务不得再发功绩，实际=" + s.merit);
        check(s.history.isEmpty(), "T17 不得重复生成前世记录");
    }

    /** T18 重复生成前世记录。 */
    private static void t18DuplicateHistory() throws Exception {
        FakeHost h = new FakeHost();
        UUID p = UUID.randomUUID();
        PlayerScroll s = prepare(h, p);
        SettlementEngine e = engine(h);
        e.captureDeath(p, SettlementEngine.REASON_DEATH_RESET);
        h.resetNative(p);
        e.confirmReset(p, SettlementEngine.REASON_DEATH_RESET);
        SettlementEngine reopened = reopen(e, h);
        reopened.recover(p);
        reopened.recover(p);
        check(s.history.size() == 1, "T18 前世记录应仍为 1 条，实际=" + s.history.size());
    }

    /** T19 重复增加世数。 */
    private static void t19DuplicateLifeIncrement() throws Exception {
        FakeHost h = new FakeHost();
        UUID p = UUID.randomUUID();
        PlayerScroll s = prepare(h, p);
        SettlementEngine e = engine(h);
        e.captureDeath(p, SettlementEngine.REASON_DEATH_RESET);
        h.resetNative(p);
        e.confirmReset(p, SettlementEngine.REASON_DEATH_RESET);
        SettlementEngine reopened = reopen(e, h);
        reopened.recover(p);
        reopened.recover(p);
        check(s.life == 2, "T19 世数应为 2，实际=" + s.life);
    }

    /** T20 重复发放永久属性点。 */
    private static void t20DuplicatePermanentPoints() throws Exception {
        FakeHost h = new FakeHost();
        UUID p = UUID.randomUUID();
        PlayerScroll s = prepare(h, p);
        s.linkProgress.put("malice_clear", 1); // 百人劫通关 → +1 永久点
        SettlementEngine e = engine(h);
        e.captureDeath(p, SettlementEngine.REASON_DEATH_RESET);
        h.resetNative(p);
        e.confirmReset(p, SettlementEngine.REASON_DEATH_RESET);
        check(s.ownedPoints == 1, "T20 通关应 +1 永久点，实际=" + s.ownedPoints);
        SettlementEngine reopened = reopen(e, h);
        reopened.recover(p);
        reopened.recover(p);
        check(s.ownedPoints == 1, "T20 永久点不得重复发放，实际=" + s.ownedPoints);
    }

    // ------------------------------------------------------------------ 并发

    /** T24 两名玩家同时转世：互不干扰。 */
    private static void t24TwoPlayersConcurrent() throws Exception {
        FakeHost h = new FakeHost();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        PlayerScroll s1 = prepare(h, p1);
        PlayerScroll s2 = prepare(h, p2);
        s2.lifeGain.put("yudao", 500.0); // 第二位玩家多一个流派

        SettlementEngine e = engine(h);
        SettlementTransaction t1 = e.captureDeath(p1, SettlementEngine.REASON_DEATH_RESET);
        SettlementTransaction t2 = e.captureDeath(p2, SettlementEngine.REASON_DEATH_RESET);
        check(t1 != null && t2 != null, "T24 两人都应能捕获");
        check(!e.journal().fileFor(p1, t1.transactionId())
                        .equals(e.journal().fileFor(p2, t2.transactionId())),
                "T24 两人的 WAL 必须隔离");

        h.resetNative(p1);
        h.resetNative(p2);
        check(e.confirmReset(p1, SettlementEngine.REASON_DEATH_RESET), "T24 玩家 1 结算");
        check(e.confirmReset(p2, SettlementEngine.REASON_DEATH_RESET), "T24 玩家 2 结算");

        check(s1.life == 2 && s2.life == 2, "T24 两人都应进入第 2 世");
        check(s1.history.size() == 1 && s2.history.size() == 1, "T24 各有一条前世记录");
        check(s1.merit == 60, "T24 玩家 1 功绩应为 60，实际=" + s1.merit);
        check(s2.merit == 70, "T24 玩家 2 功绩应为 30+30+10=70，实际=" + s2.merit);
        check(!s1.settledTransactions.equals(s2.settledTransactions), "T24 幂等锚点必须各归各的");
    }

    // ------------------------------------------------------------------ 工具

    private static PlayerScroll prepare(FakeHost h, UUID p) {
        PlayerScroll s = h.scroll(p);
        s.life = 1;
        s.configLocked = true;
        s.bestRank = 3;
        s.bestZhuan = 2;
        s.lifeGain.put("jiandao", 6000.0);
        h.setNative(p, 3, 2);
        return s;
    }

    private static SettlementEngine engine(FakeHost host) throws Exception {
        Path root = Files.createTempDirectory("bsengine");
        return new SettlementEngine(new SettlementJournal(root), host);
    }

    /** 模拟进程重开：同一个 WAL 目录、同一份存档，新的引擎实例。 */
    private static SettlementEngine reopen(SettlementEngine old, FakeHost host) {
        return new SettlementEngine(new SettlementJournal(old.journal().root()), host);
    }

    private static void check(boolean condition, String reason) {
        checks++;
        if (!condition) {
            throw new AssertionError(reason);
        }
    }

    private SettlementEngineTest() {
    }

    /** 假宿主：把原生探针与副作用都留在内存里。 */
    static final class FakeHost implements SettlementEngine.Host {
        final Map<UUID, PlayerScroll> scrolls = new LinkedHashMap<>();
        final Map<UUID, int[]> nativeState = new LinkedHashMap<>();
        final List<String> completed = new ArrayList<>();
        final List<String> messages = new ArrayList<>();
        int dirtyCount;

        @Override
        public PlayerScroll scroll(UUID playerId) {
            return scrolls.computeIfAbsent(playerId, PlayerScroll::new);
        }

        void setNative(UUID playerId, int rank, int zhuan) {
            nativeState.put(playerId, new int[]{rank, zhuan});
        }

        void resetNative(UUID playerId) {
            setNative(playerId, 0, 0);
        }

        @Override
        public int nativeRank(UUID playerId) {
            int[] v = nativeState.get(playerId);
            return v == null ? 0 : v[0];
        }

        @Override
        public int nativeZhuan(UUID playerId) {
            int[] v = nativeState.get(playerId);
            return v == null ? 0 : v[1];
        }

        @Override
        public void markDirty(UUID playerId) {
            dirtyCount++;
        }

        @Override
        public void onCompleted(UUID playerId, SettlementResult result, PlayerScroll scroll) {
            completed.add(playerId + ":" + scroll.life);
        }

        @Override
        public void info(String message) {
            messages.add("I " + message);
        }

        @Override
        public void warn(String message) {
            messages.add("W " + message);
        }

        @Override
        public void error(String message) {
            messages.add("E " + message);
        }
    }
}
