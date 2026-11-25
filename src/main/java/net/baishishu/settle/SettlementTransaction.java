package net.baishishu.settle;

import java.util.Objects;
import java.util.UUID;

/**
 * 一笔转世结算事务。
 *
 * <p>四条硬约束（全部在方法里强制，不靠调用方自觉）：
 * <ol>
 *   <li><b>唯一 UUID</b>：{@link #transactionId()} 由创建方生成，创建后不可改；</li>
 *   <li><b>禁止非法倒退</b>：阶段变更只能走 {@link SettlementPhase#canAdvanceTo}；</li>
 *   <li><b>禁止跨玩家应用</b>：{@link #requireOwner(UUID)} 校验传入玩家与事务属主一致；</li>
 *   <li><b>快照与结果只许写一次</b>：第二次写入直接抛异常，保证「前世快照永久不可修改」。</li>
 * </ol>
 *
 * <p>本类不引用任何 Minecraft 类型。
 */
public final class SettlementTransaction {

    private final UUID transactionId;
    private final UUID playerId;
    /** 被结算的世数（源世）。 */
    private final long sourceLifeIndex;
    /**
     * 转世原因。捕获时只能是通用占位（「死亡重置」），真正的分支
     * （寿元耗尽 / 死亡重置）要等本体重置锚点命中才知道，由 {@link #confirmReason} 落定。
     */
    private String reason;
    private final long createdAt;

    private SettlementPhase phase;
    private SettlementSnapshot snapshot;
    private SettlementResult result;
    private long updatedAt;
    private String error = "";

    public SettlementTransaction(UUID transactionId, UUID playerId, long sourceLifeIndex,
                                 String reason, long createdAt) {
        this.transactionId = Objects.requireNonNull(transactionId, "transactionId");
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        if (sourceLifeIndex < 1) {
            throw new IllegalArgumentException("世数必须 ≥1：" + sourceLifeIndex);
        }
        this.sourceLifeIndex = sourceLifeIndex;
        this.reason = reason == null ? "" : reason;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
        this.phase = SettlementPhase.CAPTURED;
    }

    /** 从 WAL 重建用：允许直接以某个历史阶段恢复。 */
    public static SettlementTransaction restore(UUID transactionId, UUID playerId, long sourceLifeIndex,
                                                String reason, long createdAt, long updatedAt,
                                                SettlementPhase phase, String error) {
        SettlementTransaction tx = new SettlementTransaction(transactionId, playerId, sourceLifeIndex, reason, createdAt);
        tx.phase = Objects.requireNonNull(phase, "phase");
        tx.updatedAt = updatedAt;
        tx.error = error == null ? "" : error;
        return tx;
    }

    public UUID transactionId() {
        return transactionId;
    }

    public UUID playerId() {
        return playerId;
    }

    public long sourceLifeIndex() {
        return sourceLifeIndex;
    }

    public String reason() {
        return reason;
    }

    /**
     * 锚点确认时的权威转世原因（同时会作为 RESET_CONFIRMED 记录的 payload 落盘）。
     *
     * <p>只改事务元数据，不动已经固定的快照——快照里的 {@code reason} 是捕获当时的标注。
     */
    public void confirmReason(String authoritative, long now) {
        if (authoritative != null && !authoritative.isEmpty()) {
            this.reason = authoritative;
            this.updatedAt = now;
        }
    }

    public long createdAt() {
        return createdAt;
    }

    public long updatedAt() {
        return updatedAt;
    }

    public SettlementPhase phase() {
        return phase;
    }

    public SettlementSnapshot snapshot() {
        return snapshot;
    }

    public SettlementResult result() {
        return result;
    }

    public String error() {
        return error;
    }

    public boolean hasSnapshot() {
        return snapshot != null;
    }

    public boolean hasResult() {
        return result != null;
    }

    public void requireOwner(UUID candidatePlayerId) {
        if (!playerId.equals(candidatePlayerId)) {
            throw new IllegalStateException("事务属主不符：事务=" + playerId + "，请求=" + candidatePlayerId);
        }
    }

    /** 快照只许写一次：规则的「一旦成功保存，永久不可修改」。 */
    public void attachSnapshot(SettlementSnapshot s, long now) {
        Objects.requireNonNull(s, "snapshot");
        if (snapshot != null) {
            if (snapshot.equals(s)) {
                return; // 幂等重放：内容一致，视为同一次写入
            }
            throw new IllegalStateException("快照已存在且不可修改：" + transactionId);
        }
        if (!transactionId.equals(s.transactionId()) || !playerId.equals(s.playerId())) {
            throw new IllegalStateException("快照与事务不匹配（txid 或玩家不符）");
        }
        s.requireIntact();
        this.snapshot = s;
        this.updatedAt = now;
    }

    /** 结果只许写一次：恢复时不许重新读当前数据重算。 */
    public void attachResult(SettlementResult r, long now) {
        Objects.requireNonNull(r, "result");
        if (result != null) {
            if (result.equals(r)) {
                return;
            }
            throw new IllegalStateException("结算结果已固定，不可重算：" + transactionId);
        }
        if (!transactionId.equals(r.transactionId())) {
            throw new IllegalStateException("结算结果与事务 UUID 不符");
        }
        this.result = r;
        this.updatedAt = now;
    }

    /**
     * 阶段迁移。同阶段重复写入视为幂等成功（崩溃重放会重复落记录）。
     *
     * @throws IllegalStateException 非法迁移
     */
    public void advanceTo(SettlementPhase target, long now) {
        Objects.requireNonNull(target, "target");
        if (target == phase) {
            this.updatedAt = now;
            return;
        }
        if (!phase.canAdvanceTo(target)) {
            throw new IllegalStateException("非法阶段迁移：" + phase + " → " + target + "（事务 " + transactionId + "）");
        }
        this.phase = target;
        this.updatedAt = now;
    }

    /** 进入人工审核，并留下可读原因。 */
    public void needReview(String why, long now) {
        if (phase == SettlementPhase.CANCELLED) {
            throw new IllegalStateException("已作废的事务不能进入审核：" + transactionId);
        }
        this.error = why == null ? "" : why;
        this.phase = SettlementPhase.NEEDS_REVIEW;
        this.updatedAt = now;
    }

    /** 作废：只允许在还留有证据可判定的阶段调用（由调用方给出证据）。 */
    public void cancel(String why, long now) {
        if (phase != SettlementPhase.CAPTURED && phase != SettlementPhase.NEEDS_REVIEW) {
            throw new IllegalStateException("该阶段不允许作废：" + phase);
        }
        this.error = why == null ? "" : why;
        this.phase = SettlementPhase.CANCELLED;
        this.updatedAt = now;
    }

    /** 给人看的单行摘要（管理员命令用）。 */
    public String describe() {
        StringBuilder sb = new StringBuilder();
        sb.append(transactionId).append(" 世=").append(sourceLifeIndex).append(" 阶段=").append(phase)
                .append(" 原因=").append(reason.isEmpty() ? "-" : reason);
        if (snapshot != null) {
            sb.append(" 快照[rank=").append(snapshot.rank())
                    .append(" zhuan=").append(snapshot.zhuan())
                    .append(" schools=").append(snapshot.schoolGain().size()).append(']');
        }
        if (result != null) {
            sb.append(" 功绩=").append(result.meritTotal())
                    .append(" 永久点=").append(result.permanentPoints());
        }
        if (!error.isEmpty()) {
            sb.append(" 异常=").append(error);
        }
        return sb.toString();
    }

    @Override
    public String toString() {
        return "Tx[" + transactionId + " " + phase + " life=" + sourceLifeIndex + "]";
    }
}
