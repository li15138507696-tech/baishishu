package net.baishishu.settle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 前世快照：在<b>本体重置之前</b>抓取、写入 WAL 之后<b>永久不可修改</b>。
 *
 * <p>不可变性由三件事保证：
 * <ol>
 *   <li>全部字段 final，构造时把入参集合复制成新的容器；</li>
 *   <li>对外只暴露 {@code unmodifiable} 视图；</li>
 *   <li>没有 setter、没有 builder 复用入口（{@link Builder#build()} 之后 builder 再改也不影响已产出实例）。</li>
 * </ol>
 *
 * <p>本类<b>不引用任何 Minecraft 类型</b>，可在无游戏运行时的环境里直接构造与断言（见 T01–T24）。
 */
public final class SettlementSnapshot {

    private final UUID playerId;
    private final UUID transactionId;
    /** 被结算的那一世（1 起）。 */
    private final long lifeIndex;
    private final String reason;

    /** 捕获时的境界（本体 jieduan），取自<b>未重置</b>的原生字段。 */
    private final int rank;
    /** 捕获时的转数（本体 zhuanshu），同上。 */
    private final int zhuan;
    private final int bestRank;
    private final int bestZhuan;

    private final Map<String, Double> schoolGain;
    private final List<String> mainSchools;
    private final String signature;
    private final List<String> basics;
    private final Map<String, Integer> pointAllocation;

    private final String challenge;
    private final boolean challengeDone;
    private final Set<String> biomes;
    private final Set<String> mobTypes;

    private final Map<String, Integer> linkProgress;
    /** 本世已发功绩条目；决定转数档位是否还能重发。 */
    private final Set<String> meritPaid;

    /** 捕获时已购永久属性点（结算时的上限判定要用）。 */
    private final int ownedPoints;
    /** 捕获时功绩余额（用于恢复后核对）。 */
    private final int merit;
    /** 捕获时「有效历世」数（功绩 ≥10 的世），里程碑判定用。 */
    private final int effectiveLivesBefore;
    private final int baselineRank;
    private final boolean configLocked;

    private final long capturedAt;
    private final int schemaVersion;
    /** 捕获时发现原生字段已被清零（说明与本体重置发生竞态），以滚动快照兜底。 */
    private final boolean captureRacedReset;

    private SettlementSnapshot(Builder b) {
        this.playerId = Objects.requireNonNull(b.playerId, "playerId");
        this.transactionId = Objects.requireNonNull(b.transactionId, "transactionId");
        this.lifeIndex = b.lifeIndex;
        this.reason = b.reason == null ? "" : b.reason;
        this.rank = b.rank;
        this.zhuan = b.zhuan;
        this.bestRank = b.bestRank;
        this.bestZhuan = b.bestZhuan;
        this.schoolGain = copyMap(b.schoolGain);
        this.mainSchools = List.copyOf(b.mainSchools);
        this.signature = b.signature == null ? "" : b.signature;
        this.basics = List.copyOf(b.basics);
        this.pointAllocation = copyMap(b.pointAllocation);
        this.challenge = b.challenge == null ? "" : b.challenge;
        this.challengeDone = b.challengeDone;
        this.biomes = copySet(b.biomes);
        this.mobTypes = copySet(b.mobTypes);
        this.linkProgress = copyMap(b.linkProgress);
        this.meritPaid = copySet(b.meritPaid);
        this.ownedPoints = b.ownedPoints;
        this.merit = b.merit;
        this.effectiveLivesBefore = b.effectiveLivesBefore;
        this.baselineRank = b.baselineRank;
        this.configLocked = b.configLocked;
        this.capturedAt = b.capturedAt;
        this.schemaVersion = b.schemaVersion;
        this.captureRacedReset = b.captureRacedReset;
    }

    private static <K, V> Map<K, V> copyMap(Map<K, V> in) {
        if (in == null || in.isEmpty()) {
            return Map.of();
        }
        return Collections.unmodifiableMap(new LinkedHashMap<>(in));
    }

    private static <T> Set<T> copySet(Set<T> in) {
        if (in == null || in.isEmpty()) {
            return Set.of();
        }
        return Collections.unmodifiableSet(new LinkedHashSet<>(in));
    }

    public static Builder builder() {
        return new Builder();
    }

    /** 只读拷贝构造：用于「从 WAL 反序列化」后再交给 {@link Builder} 的场景。 */
    public Builder toBuilder() {
        Builder b = new Builder();
        b.playerId = playerId;
        b.transactionId = transactionId;
        b.lifeIndex = lifeIndex;
        b.reason = reason;
        b.rank = rank;
        b.zhuan = zhuan;
        b.bestRank = bestRank;
        b.bestZhuan = bestZhuan;
        b.schoolGain.putAll(schoolGain);
        b.mainSchools.addAll(mainSchools);
        b.signature = signature;
        b.basics.addAll(basics);
        b.pointAllocation.putAll(pointAllocation);
        b.challenge = challenge;
        b.challengeDone = challengeDone;
        b.biomes.addAll(biomes);
        b.mobTypes.addAll(mobTypes);
        b.linkProgress.putAll(linkProgress);
        b.meritPaid.addAll(meritPaid);
        b.ownedPoints = ownedPoints;
        b.merit = merit;
        b.effectiveLivesBefore = effectiveLivesBefore;
        b.baselineRank = baselineRank;
        b.configLocked = configLocked;
        b.capturedAt = capturedAt;
        b.schemaVersion = schemaVersion;
        b.captureRacedReset = captureRacedReset;
        return b;
    }

    public UUID playerId() {
        return playerId;
    }

    public UUID transactionId() {
        return transactionId;
    }

    public long lifeIndex() {
        return lifeIndex;
    }

    public String reason() {
        return reason;
    }

    public int rank() {
        return rank;
    }

    public int zhuan() {
        return zhuan;
    }

    public int bestRank() {
        return bestRank;
    }

    public int bestZhuan() {
        return bestZhuan;
    }

    public Map<String, Double> schoolGain() {
        return schoolGain;
    }

    public List<String> mainSchools() {
        return mainSchools;
    }

    public String signature() {
        return signature;
    }

    public List<String> basics() {
        return basics;
    }

    public Map<String, Integer> pointAllocation() {
        return pointAllocation;
    }

    public String challenge() {
        return challenge;
    }

    public boolean challengeDone() {
        return challengeDone;
    }

    public Set<String> biomes() {
        return biomes;
    }

    public Set<String> mobTypes() {
        return mobTypes;
    }

    public Map<String, Integer> linkProgress() {
        return linkProgress;
    }

    public Set<String> meritPaid() {
        return meritPaid;
    }

    public int ownedPoints() {
        return ownedPoints;
    }

    public int merit() {
        return merit;
    }

    public int effectiveLivesBefore() {
        return effectiveLivesBefore;
    }

    public int baselineRank() {
        return baselineRank;
    }

    public boolean configLocked() {
        return configLocked;
    }

    public long capturedAt() {
        return capturedAt;
    }

    public int schemaVersion() {
        return schemaVersion;
    }

    public boolean captureRacedReset() {
        return captureRacedReset;
    }

    /**
     * 完整性自检：编解码前后、落盘前后都用同一套判据。
     *
     * @throws IllegalStateException 任一项不成立
     */
    public void requireIntact() {
        if (playerId == null || transactionId == null) {
            throw new IllegalStateException("快照缺少 UUID");
        }
        if (lifeIndex < 1) {
            throw new IllegalStateException("快照世数非法：" + lifeIndex);
        }
        if (schemaVersion < 1) {
            throw new IllegalStateException("快照 Schema 版本非法：" + schemaVersion);
        }
        if (rank < 0 || zhuan < 0 || bestRank < 0 || bestZhuan < 0) {
            throw new IllegalStateException("快照境界/转数出现负数");
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof SettlementSnapshot other)) {
            return false;
        }
        return lifeIndex == other.lifeIndex
                && rank == other.rank && zhuan == other.zhuan
                && bestRank == other.bestRank && bestZhuan == other.bestZhuan
                && challengeDone == other.challengeDone
                && ownedPoints == other.ownedPoints && merit == other.merit
                && effectiveLivesBefore == other.effectiveLivesBefore
                && baselineRank == other.baselineRank
                && configLocked == other.configLocked
                && capturedAt == other.capturedAt
                && schemaVersion == other.schemaVersion
                && captureRacedReset == other.captureRacedReset
                && playerId.equals(other.playerId)
                && transactionId.equals(other.transactionId)
                && reason.equals(other.reason)
                && signature.equals(other.signature)
                && challenge.equals(other.challenge)
                && schoolGain.equals(other.schoolGain)
                && mainSchools.equals(other.mainSchools)
                && basics.equals(other.basics)
                && pointAllocation.equals(other.pointAllocation)
                && biomes.equals(other.biomes)
                && mobTypes.equals(other.mobTypes)
                && linkProgress.equals(other.linkProgress)
                && meritPaid.equals(other.meritPaid);
    }

    @Override
    public int hashCode() {
        return Objects.hash(playerId, transactionId, lifeIndex, reason, rank, zhuan, bestRank, bestZhuan,
                schoolGain, mainSchools, signature, basics, pointAllocation, challenge, challengeDone,
                biomes, mobTypes, linkProgress, meritPaid, ownedPoints, merit, effectiveLivesBefore,
                baselineRank, configLocked, capturedAt, schemaVersion, captureRacedReset);
    }

    @Override
    public String toString() {
        return "Snapshot[" + transactionId + " life=" + lifeIndex + " reason=" + reason
                + " rank=" + rank + " zhuan=" + zhuan + " bestRank=" + bestRank + " bestZhuan=" + bestZhuan
                + " schools=" + schoolGain.size() + " meritPaid=" + meritPaid.size() + "]";
    }

    /** 可变构造器；{@link #build()} 之后修改它不会影响已产出的快照。 */
    public static final class Builder {
        private UUID playerId;
        private UUID transactionId;
        private long lifeIndex = 1;
        private String reason = "";
        private int rank;
        private int zhuan;
        private int bestRank;
        private int bestZhuan;
        private final Map<String, Double> schoolGain = new LinkedHashMap<>();
        private final List<String> mainSchools = new ArrayList<>();
        private String signature = "";
        private final List<String> basics = new ArrayList<>();
        private final Map<String, Integer> pointAllocation = new LinkedHashMap<>();
        private String challenge = "";
        private boolean challengeDone;
        private final Set<String> biomes = new LinkedHashSet<>();
        private final Set<String> mobTypes = new LinkedHashSet<>();
        private final Map<String, Integer> linkProgress = new LinkedHashMap<>();
        private final Set<String> meritPaid = new LinkedHashSet<>();
        private int ownedPoints;
        private int merit;
        private int effectiveLivesBefore;
        private int baselineRank;
        private boolean configLocked;
        private long capturedAt = System.currentTimeMillis();
        private int schemaVersion;
        private boolean captureRacedReset;

        private Builder() {
        }

        public Builder playerId(UUID v) {
            this.playerId = v;
            return this;
        }

        public Builder transactionId(UUID v) {
            this.transactionId = v;
            return this;
        }

        public Builder lifeIndex(long v) {
            this.lifeIndex = v;
            return this;
        }

        public Builder reason(String v) {
            this.reason = v;
            return this;
        }

        public Builder rank(int v) {
            this.rank = v;
            return this;
        }

        public Builder zhuan(int v) {
            this.zhuan = v;
            return this;
        }

        public Builder bestRank(int v) {
            this.bestRank = v;
            return this;
        }

        public Builder bestZhuan(int v) {
            this.bestZhuan = v;
            return this;
        }

        public Builder putSchoolGain(String school, double gain) {
            if (school != null) {
                this.schoolGain.put(school, gain);
            }
            return this;
        }

        public Builder mainSchools(List<String> v) {
            this.mainSchools.clear();
            if (v != null) {
                this.mainSchools.addAll(v);
            }
            return this;
        }

        public Builder signature(String v) {
            this.signature = v;
            return this;
        }

        public Builder basics(List<String> v) {
            this.basics.clear();
            if (v != null) {
                this.basics.addAll(v);
            }
            return this;
        }

        public Builder putPointAllocation(String stat, int n) {
            if (stat != null) {
                this.pointAllocation.put(stat, n);
            }
            return this;
        }

        public Builder challenge(String v) {
            this.challenge = v;
            return this;
        }

        public Builder challengeDone(boolean v) {
            this.challengeDone = v;
            return this;
        }

        public Builder putBiome(String v) {
            if (v != null) {
                this.biomes.add(v);
            }
            return this;
        }

        public Builder putMobType(String v) {
            if (v != null) {
                this.mobTypes.add(v);
            }
            return this;
        }

        public Builder putLinkProgress(String key, int v) {
            if (key != null) {
                this.linkProgress.put(key, v);
            }
            return this;
        }

        public Builder putMeritPaid(String v) {
            if (v != null) {
                this.meritPaid.add(v);
            }
            return this;
        }

        public Builder ownedPoints(int v) {
            this.ownedPoints = v;
            return this;
        }

        public Builder merit(int v) {
            this.merit = v;
            return this;
        }

        public Builder effectiveLivesBefore(int v) {
            this.effectiveLivesBefore = v;
            return this;
        }

        public Builder baselineRank(int v) {
            this.baselineRank = v;
            return this;
        }

        public Builder configLocked(boolean v) {
            this.configLocked = v;
            return this;
        }

        public Builder capturedAt(long v) {
            this.capturedAt = v;
            return this;
        }

        public Builder schemaVersion(int v) {
            this.schemaVersion = v;
            return this;
        }

        public Builder captureRacedReset(boolean v) {
            this.captureRacedReset = v;
            return this;
        }

        public SettlementSnapshot build() {
            SettlementSnapshot s = new SettlementSnapshot(this);
            s.requireIntact();
            return s;
        }
    }
}
