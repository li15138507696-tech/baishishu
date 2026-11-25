package net.baishishu.settle;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

/**
 * 快照/结果的确定性二进制编解码（B1-01 第四步）。
 *
 * <p>为什么不用 NBT：{@code CompoundTag} 会把本类拖进 Minecraft 运行时，
 * 而 WAL 的正确性必须能在纯 JVM 下用 T06–T24 反复验证。这里用 {@link DataOutputStream}
 * 写一个自描述的紧凑格式。
 *
 * <p>确定性（同一个对象每次编码出的字节完全一致）靠两点：
 * <ul>
 *   <li>语义上是"集合/字典"的字段（流派增量、属性分配、联动进度、生物群系、击杀类型、已发功绩）
 *       编码前按 key <b>排序</b>；</li>
 *   <li>语义上是"顺序"的字段（主修流派、基础传承、功绩明细）<b>保持原顺序</b>——
 *       功绩明细的顺序就是界面展示顺序，不能被打乱。</li>
 * </ul>
 *
 * <p>本类不引用任何 Minecraft 类型。
 */
public final class SettlementCodec {

    public static final byte SNAPSHOT_VERSION = 1;
    public static final byte RESULT_VERSION = 1;

    private SettlementCodec() {
    }

    // ------------------------------------------------------------------ 快照

    public static byte[] encodeSnapshot(SettlementSnapshot s) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(1024);
        try (DataOutputStream out = new DataOutputStream(bos)) {
            out.writeByte(SNAPSHOT_VERSION);
            writeUuid(out, s.playerId());
            writeUuid(out, s.transactionId());
            out.writeLong(s.lifeIndex());
            out.writeUTF(s.reason());
            out.writeInt(s.rank());
            out.writeInt(s.zhuan());
            out.writeInt(s.bestRank());
            out.writeInt(s.bestZhuan());

            // 排序：字典语义
            Map<String, Double> gain = new TreeMap<>(s.schoolGain());
            out.writeInt(gain.size());
            for (Map.Entry<String, Double> e : gain.entrySet()) {
                out.writeUTF(e.getKey());
                out.writeDouble(e.getValue());
            }

            out.writeInt(s.mainSchools().size());
            for (String v : s.mainSchools()) {
                out.writeUTF(v);
            }
            out.writeUTF(s.signature());
            out.writeInt(s.basics().size());
            for (String v : s.basics()) {
                out.writeUTF(v);
            }

            Map<String, Integer> alloc = new TreeMap<>(s.pointAllocation());
            out.writeInt(alloc.size());
            for (Map.Entry<String, Integer> e : alloc.entrySet()) {
                out.writeUTF(e.getKey());
                out.writeInt(e.getValue());
            }

            out.writeUTF(s.challenge());
            out.writeBoolean(s.challengeDone());

            Set<String> biomes = new TreeSet<>(s.biomes());
            out.writeInt(biomes.size());
            for (String v : biomes) {
                out.writeUTF(v);
            }
            Set<String> mobs = new TreeSet<>(s.mobTypes());
            out.writeInt(mobs.size());
            for (String v : mobs) {
                out.writeUTF(v);
            }

            Map<String, Integer> link = new TreeMap<>(s.linkProgress());
            out.writeInt(link.size());
            for (Map.Entry<String, Integer> e : link.entrySet()) {
                out.writeUTF(e.getKey());
                out.writeInt(e.getValue());
            }
            Set<String> paid = new TreeSet<>(s.meritPaid());
            out.writeInt(paid.size());
            for (String v : paid) {
                out.writeUTF(v);
            }

            out.writeInt(s.ownedPoints());
            out.writeInt(s.merit());
            out.writeInt(s.effectiveLivesBefore());
            out.writeInt(s.baselineRank());
            out.writeBoolean(s.configLocked());
            out.writeLong(s.capturedAt());
            out.writeInt(s.schemaVersion());
            out.writeBoolean(s.captureRacedReset());
        } catch (IOException e) {
            throw new UncheckedIOException("编码快照失败", e);
        }
        return bos.toByteArray();
    }

    public static SettlementSnapshot decodeSnapshot(byte[] data) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            byte version = in.readByte();
            if (version != SNAPSHOT_VERSION) {
                throw new IllegalStateException("未知的快照编码版本：" + version);
            }
            UUID player = readUuid(in);
            UUID tx = readUuid(in);
            long life = in.readLong();
            String reason = in.readUTF();
            int rank = in.readInt();
            int zhuan = in.readInt();
            int bestRank = in.readInt();
            int bestZhuan = in.readInt();

            SettlementSnapshot.Builder b = SettlementSnapshot.builder()
                    .playerId(player).transactionId(tx).lifeIndex(life).reason(reason)
                    .rank(rank).zhuan(zhuan).bestRank(bestRank).bestZhuan(bestZhuan);

            int gainN = in.readInt();
            for (int i = 0; i < gainN; i++) {
                b.putSchoolGain(in.readUTF(), in.readDouble());
            }
            int schoolN = in.readInt();
            List<String> schools = new ArrayList<>(schoolN);
            for (int i = 0; i < schoolN; i++) {
                schools.add(in.readUTF());
            }
            b.mainSchools(schools);
            b.signature(in.readUTF());
            int basicN = in.readInt();
            List<String> basics = new ArrayList<>(basicN);
            for (int i = 0; i < basicN; i++) {
                basics.add(in.readUTF());
            }
            b.basics(basics);

            int allocN = in.readInt();
            for (int i = 0; i < allocN; i++) {
                b.putPointAllocation(in.readUTF(), in.readInt());
            }
            b.challenge(in.readUTF());
            b.challengeDone(in.readBoolean());

            int biomeN = in.readInt();
            for (int i = 0; i < biomeN; i++) {
                b.putBiome(in.readUTF());
            }
            int mobN = in.readInt();
            for (int i = 0; i < mobN; i++) {
                b.putMobType(in.readUTF());
            }
            int linkN = in.readInt();
            for (int i = 0; i < linkN; i++) {
                b.putLinkProgress(in.readUTF(), in.readInt());
            }
            int paidN = in.readInt();
            for (int i = 0; i < paidN; i++) {
                b.putMeritPaid(in.readUTF());
            }

            b.ownedPoints(in.readInt());
            b.merit(in.readInt());
            b.effectiveLivesBefore(in.readInt());
            b.baselineRank(in.readInt());
            b.configLocked(in.readBoolean());
            b.capturedAt(in.readLong());
            b.schemaVersion(in.readInt());
            b.captureRacedReset(in.readBoolean());
            return b.build();
        } catch (IOException e) {
            throw new UncheckedIOException("解码快照失败", e);
        }
    }

    // ------------------------------------------------------------------ 结果

    public static byte[] encodeResult(SettlementResult r) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(512);
        try (DataOutputStream out = new DataOutputStream(bos)) {
            out.writeByte(RESULT_VERSION);
            writeUuid(out, r.transactionId());
            // 功绩明细保持原顺序：这就是界面展示顺序
            out.writeInt(r.meritDetail().size());
            for (Map.Entry<String, Integer> e : r.meritDetail().entrySet()) {
                out.writeUTF(e.getKey());
                out.writeInt(e.getValue());
            }
            out.writeInt(r.meritTotal());
            out.writeInt(r.permanentPoints());
            Map<String, Integer> other = new TreeMap<>(r.otherRewards());
            out.writeInt(other.size());
            for (Map.Entry<String, Integer> e : other.entrySet()) {
                out.writeUTF(e.getKey());
                out.writeInt(e.getValue());
            }
            out.writeLong(r.expectedLifeAfter());
            out.writeInt(r.expectedMeritAfter());
            out.writeInt(r.expectedOwnedPointsAfter());
            out.writeLong(r.computedAt());
        } catch (IOException e) {
            throw new UncheckedIOException("编码结算结果失败", e);
        }
        return bos.toByteArray();
    }

    public static SettlementResult decodeResult(byte[] data) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            byte version = in.readByte();
            if (version != RESULT_VERSION) {
                throw new IllegalStateException("未知的结果编码版本：" + version);
            }
            UUID tx = readUuid(in);
            Map<String, Integer> detail = new LinkedHashMap<>();
            int n = in.readInt();
            for (int i = 0; i < n; i++) {
                detail.put(in.readUTF(), in.readInt());
            }
            int total = in.readInt();
            int points = in.readInt();
            int otherN = in.readInt();
            Map<String, Integer> other = new LinkedHashMap<>();
            for (int i = 0; i < otherN; i++) {
                other.put(in.readUTF(), in.readInt());
            }
            long lifeAfter = in.readLong();
            int meritAfter = in.readInt();
            int ownedAfter = in.readInt();
            long computedAt = in.readLong();

            SettlementResult.Builder b = SettlementResult.builder(tx);
            for (Map.Entry<String, Integer> e : detail.entrySet()) {
                b.merit(e.getKey(), e.getValue());
            }
            for (Map.Entry<String, Integer> e : other.entrySet()) {
                b.otherReward(e.getKey(), e.getValue());
            }
            SettlementResult built = b.permanentPoints(points)
                    .expectedLifeAfter(lifeAfter)
                    .expectedMeritAfter(meritAfter)
                    .expectedOwnedPointsAfter(ownedAfter)
                    .computedAt(computedAt)
                    .build();
            // 明细逐条累加出来的总额必须与落盘的总额一致，否则就是被改过
            if (built.meritTotal() != total) {
                throw new IllegalStateException("结果明细之和 " + built.meritTotal() + " 与记录总额 "
                        + total + " 不一致（WAL 可能被篡改）");
            }
            return built;
        } catch (IOException e) {
            throw new UncheckedIOException("解码结算结果失败", e);
        }
    }

    // ------------------------------------------------------------------ 工具

    private static void writeUuid(DataOutputStream out, UUID id) throws IOException {
        out.writeLong(id.getMostSignificantBits());
        out.writeLong(id.getLeastSignificantBits());
    }

    private static UUID readUuid(DataInputStream in) throws IOException {
        return new UUID(in.readLong(), in.readLong());
    }
}
