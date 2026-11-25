package net.baishishu.settle;

import net.baishishu.core.BiographyRules;
import net.baishishu.core.PointRules;
import net.baishishu.core.ScrollRules;
import net.baishishu.data.LifeRecord;
import net.baishishu.data.PlayerScroll;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 结算引擎（B1-01 第五～九步的**全部判定逻辑**）。
 *
 * <p>刻意做成零 Minecraft 依赖：它只吃 {@link PlayerScroll}（本身不依赖 MC）、
 * {@link SettlementJournal}、快照与结果。所有需要碰游戏世界的动作
 * （读原生转数/境界、标脏、发消息、移除属性效果）都通过 {@link Host} 回调出去。
 *
 * <p>这样 T01–T05、T11–T24 才能在纯 JVM 下真跑，而不是"只写了测试代码"。
 *
 * <p>幂等靠两条独立证据：
 * <ol>
 *   <li><b>WAL 阶段</b>：走到哪一步；</li>
 *   <li><b>{@link PlayerScroll#settledTransactions}</b>：奖励是否已应用。
 *       即使 WAL 落后，也不会重复发放。</li>
 * </ol>
 */
public final class SettlementEngine {

    public static final String REASON_LIFESPAN = "寿元耗尽";
    public static final String REASON_DEATH_RESET = "死亡重置";

    /** 引擎需要宿主提供的最小能力。 */
    public interface Host {
        PlayerScroll scroll(UUID playerId);

        /** 本体当前境界（jieduan）。 */
        int nativeRank(UUID playerId);

        /** 本体当前转数（zhuanshu）。 */
        int nativeZhuan(UUID playerId);

        void markDirty(UUID playerId);

        /** 一次结算彻底完成后的外部动作（消息、属性效果、界面同步）。 */
        void onCompleted(UUID playerId, SettlementResult result, PlayerScroll scroll);

        void info(String message);

        void warn(String message);

        void error(String message);
    }

    private final SettlementJournal journal;
    private final Host host;

    public SettlementEngine(SettlementJournal journal, Host host) {
        this.journal = journal;
        this.host = host;
    }

    public SettlementJournal journal() {
        return journal;
    }

    // ------------------------------------------------------------------ 一：请求 / 捕获

    /**
     * 判定是否允许为本次转世开一笔事务。
     *
     * <p>已有未完成事务时：仍是 {@code CAPTURED} 且能证明本体没重置 → 先作废再开新的；
     * 否则拒绝（同一玩家不许两笔未完成转世）。
     */
    public SettlementTransaction requestReincarnation(UUID playerId, String reason) {
        PlayerScroll s = host.scroll(playerId);
        List<SettlementJournal.TxSummary> open = journal.openTransactions(playerId);
        if (!open.isEmpty()) {
            SettlementJournal.TxSummary stale = open.get(0);
            SettlementTransaction old = load(playerId, stale.transactionId());
            if (old != null && old.phase() == SettlementPhase.CAPTURED
                    && canProveNoReset(playerId) && s.life == old.sourceLifeIndex()) {
                cancel(playerId, old, "普通死亡未触发本体重置");
                open = journal.openTransactions(playerId);
            }
            if (!open.isEmpty()) {
                host.warn("已有未完成事务 " + open.get(0).transactionId()
                        + "（" + open.get(0).lastPhase() + "），拒绝新建");
                return null;
            }
        }
        return new SettlementTransaction(UUID.randomUUID(), playerId, s.life, reason, System.currentTimeMillis());
    }

    /** 捕获并落盘前世快照；失败返回 null（调用方不得继续转世）。 */
    public SettlementSnapshot captureSnapshot(UUID playerId, SettlementTransaction tx) {
        PlayerScroll s = host.scroll(playerId);
        long now = System.currentTimeMillis();

        int nativeRank = host.nativeRank(playerId);
        int nativeZhuan = Math.min(SettlementCalculator.MAX_ZHUAN, host.nativeZhuan(playerId));
        // 竞态兜底：原生字段已归零但历史上确实有过转数/境界 → 本体重置抢跑了
        boolean raced = nativeZhuan == 0 && nativeRank == 0
                && (s.bestZhuan > 0 || s.bestRank > 0 || !s.lifeGain.isEmpty());
        int rank = raced ? s.bestRank : Math.max(nativeRank, s.bestRank);
        int zhuan = raced ? s.bestZhuan : Math.max(nativeZhuan, s.bestZhuan);

        SettlementSnapshot.Builder b = SettlementSnapshot.builder()
                .playerId(playerId)
                .transactionId(tx.transactionId())
                .lifeIndex(s.life)
                .reason(tx.reason())
                .rank(rank).zhuan(zhuan)
                .bestRank(s.bestRank).bestZhuan(s.bestZhuan)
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
                .capturedAt(now)
                .schemaVersion(PlayerScroll.SCHEMA)
                .captureRacedReset(raced);
        for (Map.Entry<String, Double> e : s.lifeGain.entrySet()) {
            b.putSchoolGain(e.getKey(), e.getValue());
        }
        for (Map.Entry<String, Integer> e : s.pointAllocation.entrySet()) {
            b.putPointAllocation(e.getKey(), e.getValue());
        }
        for (String v : s.biomes) {
            b.putBiome(v);
        }
        for (String v : s.mobTypes) {
            b.putMobType(v);
        }
        for (Map.Entry<String, Integer> e : s.linkProgress.entrySet()) {
            b.putLinkProgress(e.getKey(), e.getValue());
        }
        for (String v : s.meritPaid) {
            b.putMeritPaid(v);
        }

        SettlementSnapshot snapshot;
        try {
            snapshot = b.build();
            snapshot.requireIntact();
        } catch (RuntimeException e) {
            host.error("快照构建失败，拒绝继续转世：" + e);
            return null;
        }

        try {
            SettlementRecord rec = journal.append(playerId, tx.transactionId(), SettlementPhase.CAPTURED,
                    SettlementJournal.FLAG_SNAPSHOT, SettlementCodec.encodeSnapshot(snapshot));
            if (!journal.verifyReadable(playerId, tx.transactionId(), rec.seq())) {
                host.error("快照回读校验失败，拒绝继续转世：" + tx.transactionId());
                return null;
            }
        } catch (Exception e) {
            host.error("快照写入 WAL 失败，拒绝继续转世：" + e);
            return null;
        }

        tx.attachSnapshot(snapshot, now);
        s.activeTransactionId = tx.transactionId().toString();
        s.pendingId = tx.transactionId().toString();
        s.pendingStatus = PlayerScroll.STATUS_PENDING;
        s.pendingStartedAt = now;
        s.pendingReason = tx.reason();
        s.pendingSummary = "";
        host.markDirty(playerId);
        host.info("捕获前世快照 第 " + snapshot.lifeIndex() + " 世（" + tx.reason() + "）"
                + (raced ? "［检测到重置竞态，已用历史峰值兜底］" : ""));
        return snapshot;
    }

    /** 为一次死亡开事务并捕获快照。事务里已有快照时直接复用（幂等，不重复写 WAL）。 */
    public SettlementTransaction captureDeath(UUID playerId, String reason) {
        SettlementTransaction tx = requestReincarnation(playerId, reason);
        if (tx == null) {
            return null;
        }
        if (tx.hasSnapshot()) {
            return tx;
        }
        return captureSnapshot(playerId, tx) == null ? null : tx;
    }

    // ------------------------------------------------------------------ 二：重置确认 + 整条链

    /**
     * 只推进一个阶段并返回推进后的阶段（测试与人工分步恢复用）。
     *
     * <p>存在的意义：模拟"在某一步之后崩溃"——测试可以精确停在任一阶段，
     * 再用新的引擎实例从 WAL 恢复，验证每一步的自动续跑是否正确。
     */
    SettlementPhase stepOneStage(UUID playerId) {
        SettlementTransaction tx = loadOpen(playerId);
        if (tx == null) {
            return null;
        }
        SettlementPhase before = tx.phase();
        try {
            switch (before) {
                case CAPTURED -> doConfirmReset(playerId, tx, tx.reason());
                case RESET_CONFIRMED -> doPrepareRewards(playerId, tx);
                case REWARDS_PREPARED -> doCommitRewards(playerId, tx);
                case REWARDS_COMMITTED -> doStartNewLife(playerId, tx);
                case NEW_LIFE_STARTED -> doComplete(playerId, tx);
                default -> {
                    return before;
                }
            }
        } catch (Throwable t) {
            needReview(playerId, tx, "分步推进失败：" + t);
        }
        return tx.phase();
    }

    /**
     * 锚点命中后调用：确认重置 → 算功绩 → 幂等提交 → 新一世 → 完成。
     *
     * <p>每一步都先落盘再改内存；中途异常进 {@code NEEDS_REVIEW}。
     */
    public boolean confirmReset(UUID playerId, String reason) {
        SettlementTransaction tx = loadOpen(playerId);
        if (tx == null) {
            return false;
        }
        try {
            doConfirmReset(playerId, tx, reason);
            doPrepareRewards(playerId, tx);
            doCommitRewards(playerId, tx);
            doStartNewLife(playerId, tx);
            doComplete(playerId, tx);
            return true;
        } catch (Throwable t) {
            needReview(playerId, tx, "结算链异常：" + t);
            return false;
        }
    }

    private void doConfirmReset(UUID playerId, SettlementTransaction tx, String reason) {
        if (tx.phase() != SettlementPhase.CAPTURED) {
            return;
        }
        PlayerScroll s = host.scroll(playerId);
        if (s.life != tx.sourceLifeIndex()) {
            throw new IllegalStateException("世数不符：事务=" + tx.sourceLifeIndex() + " 存档=" + s.life);
        }
        int rank = host.nativeRank(playerId);
        int zhuan = host.nativeZhuan(playerId);
        if (rank != 0 || zhuan != 0) {
            throw new IllegalStateException("本体重置未完成（jieduan=" + rank + " zhuanshu=" + zhuan + "）");
        }
        tx.confirmReason(reason, System.currentTimeMillis());
        advance(playerId, tx, SettlementPhase.RESET_CONFIRMED, 0, reason.getBytes(StandardCharsets.UTF_8));
        host.info("重置确认 第 " + tx.sourceLifeIndex() + " 世（" + reason + "）");
    }

    private void doPrepareRewards(UUID playerId, SettlementTransaction tx) {
        if (tx.phase() != SettlementPhase.RESET_CONFIRMED) {
            return;
        }
        if (!tx.hasSnapshot()) {
            throw new IllegalStateException("缺少前世快照，无法计算功绩");
        }
        SettlementResult r = SettlementCalculator.compute(tx.snapshot());
        advance(playerId, tx, SettlementPhase.REWARDS_PREPARED, SettlementJournal.FLAG_RESULT,
                SettlementCodec.encodeResult(r));
        tx.attachResult(r, System.currentTimeMillis());
    }

    private void doCommitRewards(UUID playerId, SettlementTransaction tx) {
        if (tx.phase() != SettlementPhase.REWARDS_PREPARED) {
            return;
        }
        PlayerScroll s = host.scroll(playerId);
        String txid = tx.transactionId().toString();
        if (s.settledTransactions.contains(txid)) {
            advance(playerId, tx, SettlementPhase.REWARDS_COMMITTED, 0, null);
            return;
        }
        SettlementResult r = tx.result();
        if (r == null) {
            throw new IllegalStateException("缺少结算结果，拒绝提交");
        }
        if (s.life != tx.sourceLifeIndex()) {
            throw new IllegalStateException("世数已变化（存档 " + s.life + "，事务 " + tx.sourceLifeIndex() + "）");
        }
        applyRewards(s, tx, r, txid);
        host.markDirty(playerId);
        advance(playerId, tx, SettlementPhase.REWARDS_COMMITTED, 0, null);
        host.info("提交结算 第 " + tx.sourceLifeIndex() + " 世 +" + r.meritTotal()
                + " 功绩（txid " + txid + "）");
    }

    /** 一次逻辑数据变更：前世记录 + 功绩 + 永久点 + 里程碑 + 幂等标记。 */
    private void applyRewards(PlayerScroll s, SettlementTransaction tx, SettlementResult r, String txid) {
        SettlementSnapshot snap = tx.snapshot();
        LifeRecord rec = new LifeRecord();
        rec.life = snap.lifeIndex();
        rec.reason = tx.reason();
        rec.rank = snap.rank();
        rec.zhuan = Math.min(SettlementCalculator.MAX_ZHUAN, Math.max(snap.zhuan(), snap.bestZhuan()));
        rec.schoolGain.putAll(snap.schoolGain());
        rec.challenge = snap.challenge();
        rec.challengeDone = snap.challengeDone();
        rec.signature = snap.signature();
        rec.basics = String.join(",", snap.basics());
        rec.pointAllocation.putAll(snap.pointAllocation());
        rec.settledAt = System.currentTimeMillis();
        rec.merit.putAll(r.meritDetail());
        rec.meritTotal = r.meritTotal();
        rec.bio = s.currentBio.copy();
        rec.epitaph = BiographyRules.generateEpitaph(rec);

        s.merit += r.meritTotal();
        s.ownedPoints = Math.min(ScrollRules.maxOwnedPoints(), s.ownedPoints + r.permanentPoints());
        s.history.add(rec);
        for (int i = 1; i <= rec.zhuan; i++) {
            s.meritPaid.add("zhuan_" + i);
        }
        for (String key : r.otherRewards().keySet()) {
            s.unlocked.add(key);
        }
        s.settledTransactions.add(txid);
        s.pendingStatus = PlayerScroll.STATUS_SETTLED;
        s.pendingSummary = r.summary(snap.lifeIndex(), tx.reason());
    }

    private void doStartNewLife(UUID playerId, SettlementTransaction tx) {
        if (tx.phase() != SettlementPhase.REWARDS_COMMITTED) {
            return;
        }
        PlayerScroll s = host.scroll(playerId);
        long target = tx.sourceLifeIndex() + 1;
        if (s.life >= target) {
            advance(playerId, tx, SettlementPhase.NEW_LIFE_STARTED, 0, null);
            return;
        }
        applyNewLife(s);
        host.markDirty(playerId);
        advance(playerId, tx, SettlementPhase.NEW_LIFE_STARTED, 0, null);
    }

    private void doComplete(UUID playerId, SettlementTransaction tx) {
        if (tx.phase() != SettlementPhase.NEW_LIFE_STARTED) {
            return;
        }
        PlayerScroll s = host.scroll(playerId);
        s.activeTransactionId = "";
        host.markDirty(playerId);
        advance(playerId, tx, SettlementPhase.COMPLETED, 0, null);
        host.onCompleted(playerId, tx.result(), s);
    }

    /**
     * 进入新的一世：只清本世状态，功绩/解锁/历史/待领物品/永久点全部保留。
     *
     * <p>与 0.3.2 的 {@code startNewLife} 逐字段等价（里程碑改由结算结果给出，阈值相同）。
     */
    public static void applyNewLife(PlayerScroll s) {
        s.life++;
        s.signature = "";
        s.basics.clear();
        s.pointAllocation.clear();
        s.energyFloor = 0;
        s.thoughtFloor = 0;
        s.mainSchools.clear();
        s.challenge = "";
        s.configLocked = false;
        s.snapshotMult.clear();
        s.snapshotGlobalMult = 1.0;
        s.lifeGain.clear();
        s.meritPaid.clear();
        s.bestRank = 0;
        s.bestZhuan = 0;
        s.challengeDone = false;
        s.supplyClaimed = false;
        s.biomes.clear();
        s.mobTypes.clear();
        s.linkProgress.clear();
        s.currentBio.clear();
        s.echoedThisLife.clear();
        s.reshapedThisLife = false;
        s.pendingReshapeSync = false;
        s.visitedDomains.clear();
        s.canyiSchool = "";
        s.canyiBonus = 0.0;
        s.guyinBroken = false;
        s.mingwangGranted = false;
        s.yucaiGranted = false;
        s.baselineFactionTier = 0;
        s.baselineLeaderOrFounder = false;
        s.baselineBonds = 0;
        s.baselineStanding = 0;
    }

    /**
     * 为「旧版 PENDING」这类历史遗留建一笔 <b>无快照</b> 的 {@code NEEDS_REVIEW} 占位事务。
     *
     * <p>为什么不伪造快照：0.3.2 的 PENDING 根本没有持久化的前世数据，凭空造一份
     * 等于把错误数字发成真功绩。占位事务只做三件事：让管理员看得见、给不出结算路径
     * （{@code forceConfirmReset} 会因为缺快照而拒绝）、可以带理由作废。
     */
    public SettlementTransaction createReviewPlaceholder(UUID playerId, String reason) {
        PlayerScroll s = host.scroll(playerId);
        UUID txid = UUID.randomUUID();
        long now = System.currentTimeMillis();
        SettlementTransaction tx = new SettlementTransaction(txid, playerId, s.life, reason, now);
        try {
            advance(playerId, tx, SettlementPhase.NEEDS_REVIEW, 0, reason.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            host.error("创建待审核占位事务失败：" + e);
            return null;
        }
        s.activeTransactionId = txid.toString();
        s.pendingStatus = PlayerScroll.STATUS_NEEDS_REVIEW;
        host.markDirty(playerId);
        host.warn("已为历史遗留建立待审核占位事务 " + txid + "（无快照，不可自动结算）");
        return tx;
    }

    // ------------------------------------------------------------------ 三：恢复

    /**
     * 管理员「已确认本体重置」：跳过原生探针，但仍然走完<b>真实结算</b>。
     *
     * <p>不是把状态直接改成已结算——它照样算功绩、幂等提交、初始化新一世，
     * 只是"重置是否发生"这一条改由管理员举证（规则 10）。
     *
     * @param evidence 明确证据（写进日志与审计文件）；少于 4 个字符直接拒绝
     */
    public boolean forceConfirmReset(UUID playerId, String reason, String evidence) {
        if (evidence == null || evidence.trim().length() < 4) {
            host.error("拒绝强制确认：必须给出明确证据（≥4 字）");
            return false;
        }
        SettlementTransaction tx = loadOpen(playerId);
        if (tx == null) {
            host.error("拒绝强制确认：没有未完成事务");
            return false;
        }
        if (tx.phase() != SettlementPhase.CAPTURED) {
            host.error("拒绝强制确认：事务处于 " + tx.phase() + "，不在 CAPTURED");
            return false;
        }
        if (!tx.hasSnapshot()) {
            host.error("拒绝强制确认：事务缺少前世快照，无法结算");
            return false;
        }
        try {
            tx.confirmReason(reason, System.currentTimeMillis());
            advance(playerId, tx, SettlementPhase.RESET_CONFIRMED, 0, reason.getBytes(StandardCharsets.UTF_8));
            host.warn("管理员强制确认重置：" + tx.transactionId() + " 证据=" + evidence.trim());
            doPrepareRewards(playerId, tx);
            doCommitRewards(playerId, tx);
            doStartNewLife(playerId, tx);
            doComplete(playerId, tx);
            return true;
        } catch (Throwable t) {
            needReview(playerId, tx, "管理员强制确认后结算失败：" + t);
            return false;
        }
    }

    /** 登录 / 启动时调用：只自动完成能证明一致的事务。 */
    public void recover(UUID playerId) {
        PlayerScroll s = host.scroll(playerId);
        List<SettlementJournal.TxSummary> open = journal.openTransactions(playerId);
        if (open.isEmpty()) {
            archiveSettled(s);
            return;
        }
        SettlementTransaction tx = load(playerId, open.get(0).transactionId());
        if (tx == null) {
            host.warn("有未完成事务但无法读取，保持原状待人工审核");
            return;
        }
        try {
            switch (tx.phase()) {
                case CAPTURED -> {
                    if (canProveNoReset(playerId)) {
                        cancel(playerId, tx, "登录时确认本体未发生重置");
                    } else {
                        host.warn("CAPTURED 事务无法证明重置状态，等待管理员：" + tx.transactionId());
                    }
                }
                case RESET_CONFIRMED -> {
                    doPrepareRewards(playerId, tx);
                    doCommitRewards(playerId, tx);
                    doStartNewLife(playerId, tx);
                    doComplete(playerId, tx);
                }
                case REWARDS_PREPARED -> {
                    doCommitRewards(playerId, tx);
                    doStartNewLife(playerId, tx);
                    doComplete(playerId, tx);
                }
                case REWARDS_COMMITTED -> {
                    doStartNewLife(playerId, tx);
                    doComplete(playerId, tx);
                }
                case NEW_LIFE_STARTED -> doComplete(playerId, tx);
                case COMPLETED -> {
                    archiveSettled(s);
                    return;
                }
                default -> {
                    return;
                }
            }
            host.info("恢复事务 " + tx.transactionId() + " → " + tx.phase());
        } catch (Throwable t) {
            needReview(playerId, tx, "自动恢复失败：" + t);
        }
    }

    /** 能证明「本体没有重置过」：转数或境界还在。 */
    public boolean canProveNoReset(UUID playerId) {
        return host.nativeZhuan(playerId) > 0 || host.nativeRank(playerId) > 0;
    }

    public boolean cancel(UUID playerId, SettlementTransaction tx, String why) {
        if (tx.phase() != SettlementPhase.CAPTURED && tx.phase() != SettlementPhase.NEEDS_REVIEW) {
            return false;
        }
        try {
            advance(playerId, tx, SettlementPhase.CANCELLED, 0, why.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            host.error("作废事务失败：" + e);
            return false;
        }
        PlayerScroll s = host.scroll(playerId);
        if (tx.transactionId().toString().equals(s.activeTransactionId)) {
            s.activeTransactionId = "";
            s.pendingStatus = "";
            host.markDirty(playerId);
        }
        host.info("事务 " + tx.transactionId() + " 已作废（" + why + "）");
        return true;
    }

    /** 只有 SavedData 里明确记着该事务，才允许把 WAL 移进 archive/。 */
    public int archiveSettled(PlayerScroll s) {
        if (s == null || s.settledTransactions.isEmpty()) {
            return 0;
        }
        int moved = 0;
        for (String txid : new ArrayList<>(s.settledTransactions)) {
            UUID id;
            try {
                id = UUID.fromString(txid);
            } catch (IllegalArgumentException e) {
                continue;
            }
            try {
                if (journal.archive(s.owner, id) != null) {
                    moved++;
                }
            } catch (Exception e) {
                host.warn("归档事务 " + txid + " 失败：" + e);
            }
        }
        return moved;
    }

    // ------------------------------------------------------------------ 四：阶段落盘

    private void advance(UUID playerId, SettlementTransaction tx, SettlementPhase target, int flags, byte[] payload) {
        tx.advanceTo(target, System.currentTimeMillis());
        try {
            journal.append(playerId, tx.transactionId(), target, flags, payload);
        } catch (Exception e) {
            throw new IllegalStateException("阶段记录写入失败（" + target + "）：" + e);
        }
    }

    private void needReview(UUID playerId, SettlementTransaction tx, String why) {
        try {
            advance(playerId, tx, SettlementPhase.NEEDS_REVIEW, 0, why.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            host.error("连 NEEDS_REVIEW 都写不进去：" + e);
        }
        host.error("事务 " + tx.transactionId() + " 进入人工审核：" + why);
    }

    /** 找当前玩家未完成的事务（先看存档线索，再回退到扫描）。 */
    public SettlementTransaction loadOpen(UUID playerId) {
        PlayerScroll s = host.scroll(playerId);
        if (s.activeTransactionId != null && !s.activeTransactionId.isEmpty()) {
            try {
                SettlementTransaction tx = load(playerId, UUID.fromString(s.activeTransactionId));
                if (tx != null && !tx.phase().isTerminal()) {
                    return tx;
                }
            } catch (IllegalArgumentException ignored) {
                // 存档里的值坏了：落到下面扫描
            }
        }
        List<SettlementJournal.TxSummary> open = journal.openTransactions(playerId);
        return open.isEmpty() ? null : load(playerId, open.get(0).transactionId());
    }

    /** 从 WAL 重建事务（含快照与结果）。 */
    public SettlementTransaction load(UUID playerId, UUID txid) {
        SettlementJournal.ReadOutcome out = journal.readTransaction(playerId, txid);
        if (out.isFatal()) {
            host.error("事务 " + txid + " 的 WAL 损坏：" + out.message());
            return null;
        }
        List<SettlementRecord> recs = out.records();
        if (recs.isEmpty()) {
            return null;
        }
        SettlementSnapshot snapshot = null;
        SettlementResult result = null;
        String error = "";
        long life = 1;
        String reason = "";
        for (SettlementRecord r : recs) {
            if (r.phase() == SettlementPhase.RESET_CONFIRMED && r.hasPayload()) {
                reason = new String(r.payload(), StandardCharsets.UTF_8);
            }
            if ((r.flags() & SettlementJournal.FLAG_SNAPSHOT) != 0 && r.hasPayload()) {
                try {
                    snapshot = SettlementCodec.decodeSnapshot(r.payload());
                    life = snapshot.lifeIndex();
                } catch (RuntimeException e) {
                    host.error("快照解码失败 " + txid + "：" + e);
                }
            }
            if ((r.flags() & SettlementJournal.FLAG_RESULT) != 0 && r.hasPayload()) {
                try {
                    result = SettlementCodec.decodeResult(r.payload());
                } catch (RuntimeException e) {
                    host.error("结果解码失败 " + txid + "：" + e);
                }
            }
            if (r.phase() == SettlementPhase.NEEDS_REVIEW && r.hasPayload()) {
                error = new String(r.payload(), StandardCharsets.UTF_8);
            }
        }
        if (reason.isEmpty() && snapshot != null) {
            reason = snapshot.reason();
        }
        SettlementRecord last = recs.get(recs.size() - 1);
        SettlementTransaction tx = SettlementTransaction.restore(txid, playerId, Math.max(1, life), reason,
                0L, 0L, last.phase(), error);
        if (snapshot != null) {
            tx.attachSnapshot(snapshot, 0L);
        }
        if (result != null) {
            tx.attachResult(result, 0L);
        }
        return tx;
    }

    /** 管理员用：一行人话摘要。 */
    public List<String> describe(UUID playerId) {
        List<String> out = new ArrayList<>();
        for (SettlementJournal.TxSummary summary : journal.scanPlayer(playerId)) {
            SettlementTransaction tx = load(playerId, summary.transactionId());
            String line = tx != null ? tx.describe() : summary.toString();
            out.add(line + " [WAL=" + summary.read().status() + "]");
        }
        return out;
    }

    public Map<String, Integer> meritDetail(UUID playerId, UUID txid) {
        SettlementTransaction tx = load(playerId, txid);
        if (tx == null || tx.result() == null) {
            return new LinkedHashMap<>();
        }
        return new LinkedHashMap<>(tx.result().meritDetail());
    }

    List<SettlementJournal.TxSummary> openTransactions(UUID playerId) {
        return journal.openTransactions(playerId);
    }
}
