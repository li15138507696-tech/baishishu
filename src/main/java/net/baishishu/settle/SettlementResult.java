package net.baishishu.settle;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 结算结果：<b>只从 {@link SettlementSnapshot} 算出来</b>，算完即冻结。
 *
 * <p>恢复时绝不重新读取玩家当前数据、也不重读外部 mod 的实时状态——
 * 那样重放结果会漂移（0.3.2 的缺陷 D6）。
 *
 * <p>本类不引用任何 Minecraft 类型。
 */
public final class SettlementResult {

    private final UUID transactionId;
    /** 功绩明细：条目名 → 分数（保序，界面按此顺序展示）。 */
    private final Map<String, Integer> meritDetail;
    private final int meritTotal;
    private final int permanentPoints;
    /** 其它原有结算奖励（目前只有里程碑解锁 id）。 */
    private final Map<String, Integer> otherRewards;

    /** 预期落盘后的值，供「验证存档一致性」使用。 */
    private final long expectedLifeAfter;
    private final int expectedMeritAfter;
    private final int expectedOwnedPointsAfter;

    private final long computedAt;

    private SettlementResult(Builder b) {
        this.transactionId = Objects.requireNonNull(b.transactionId, "transactionId");
        this.meritDetail = Collections.unmodifiableMap(new LinkedHashMap<>(b.meritDetail));
        this.meritTotal = b.meritTotal;
        this.permanentPoints = b.permanentPoints;
        this.otherRewards = Collections.unmodifiableMap(new LinkedHashMap<>(b.otherRewards));
        this.expectedLifeAfter = b.expectedLifeAfter;
        this.expectedMeritAfter = b.expectedMeritAfter;
        this.expectedOwnedPointsAfter = b.expectedOwnedPointsAfter;
        this.computedAt = b.computedAt;
        requireSelfConsistent();
    }

    public static Builder builder(UUID transactionId) {
        return new Builder(transactionId);
    }

    /** 明细之和必须等于总额；否则视为计算错误，宁可失败也不落一条脏账。 */
    private void requireSelfConsistent() {
        if (transactionId == null) {
            throw new IllegalStateException("结算结果缺少事务 UUID");
        }
        long sum = 0;
        for (int v : meritDetail.values()) {
            sum += v;
        }
        if (sum != meritTotal) {
            throw new IllegalStateException("功绩明细之和 " + sum + " 与总额 " + meritTotal + " 不一致");
        }
        if (meritTotal < 0) {
            throw new IllegalStateException("功绩总额为负：" + meritTotal);
        }
        if (permanentPoints < 0) {
            throw new IllegalStateException("永久属性点奖励为负：" + permanentPoints);
        }
    }

    public UUID transactionId() {
        return transactionId;
    }

    public Map<String, Integer> meritDetail() {
        return meritDetail;
    }

    public int meritTotal() {
        return meritTotal;
    }

    public int permanentPoints() {
        return permanentPoints;
    }

    public Map<String, Integer> otherRewards() {
        return otherRewards;
    }

    public long expectedLifeAfter() {
        return expectedLifeAfter;
    }

    public int expectedMeritAfter() {
        return expectedMeritAfter;
    }

    public int expectedOwnedPointsAfter() {
        return expectedOwnedPointsAfter;
    }

    public long computedAt() {
        return computedAt;
    }

    /** 给玩家看的一行摘要（与原 0.3.2 文案保持同一格式，数值一个不改）。 */
    public String summary(long lifeIndex, String reason) {
        String base = "第 " + lifeIndex + " 世结算 +" + meritTotal + " 功绩（" + reason + "）";
        return permanentPoints > 0 ? base + "，另得 " + permanentPoints + " 永久属性点" : base;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof SettlementResult other)) {
            return false;
        }
        return meritTotal == other.meritTotal
                && permanentPoints == other.permanentPoints
                && expectedLifeAfter == other.expectedLifeAfter
                && expectedMeritAfter == other.expectedMeritAfter
                && expectedOwnedPointsAfter == other.expectedOwnedPointsAfter
                && computedAt == other.computedAt
                && transactionId.equals(other.transactionId)
                && meritDetail.equals(other.meritDetail)
                && otherRewards.equals(other.otherRewards);
    }

    @Override
    public int hashCode() {
        return Objects.hash(transactionId, meritDetail, meritTotal, permanentPoints, otherRewards,
                expectedLifeAfter, expectedMeritAfter, expectedOwnedPointsAfter, computedAt);
    }

    @Override
    public String toString() {
        return "Result[" + transactionId + " total=" + meritTotal + " points=" + permanentPoints
                + " items=" + meritDetail.size() + "]";
    }

    public static final class Builder {
        private final UUID transactionId;
        private final Map<String, Integer> meritDetail = new LinkedHashMap<>();
        private int meritTotal;
        private int permanentPoints;
        private final Map<String, Integer> otherRewards = new LinkedHashMap<>();
        private long expectedLifeAfter;
        private int expectedMeritAfter;
        private int expectedOwnedPointsAfter;
        private long computedAt = System.currentTimeMillis();

        private Builder(UUID transactionId) {
            this.transactionId = transactionId;
        }

        /** 累加一条功绩明细（同一条目重复出现时相加，与原逻辑的 map 语义一致）。 */
        public Builder merit(String key, int value) {
            if (key == null || value == 0) {
                return this;
            }
            meritDetail.merge(key, value, Integer::sum);
            meritTotal += value;
            return this;
        }

        public Builder meritDetail(Map<String, Integer> in) {
            if (in != null) {
                for (Map.Entry<String, Integer> e : in.entrySet()) {
                    merit(e.getKey(), e.getValue() == null ? 0 : e.getValue());
                }
            }
            return this;
        }

        public Builder permanentPoints(int v) {
            this.permanentPoints = v;
            return this;
        }

        public Builder otherReward(String key, int v) {
            if (key != null) {
                otherRewards.put(key, v);
            }
            return this;
        }

        public Builder expectedLifeAfter(long v) {
            this.expectedLifeAfter = v;
            return this;
        }

        public Builder expectedMeritAfter(int v) {
            this.expectedMeritAfter = v;
            return this;
        }

        public Builder expectedOwnedPointsAfter(int v) {
            this.expectedOwnedPointsAfter = v;
            return this;
        }

        public Builder computedAt(long v) {
            this.computedAt = v;
            return this;
        }

        public SettlementResult build() {
            return new SettlementResult(this);
        }
    }
}
