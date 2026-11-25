package net.baishishu.settle;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.zip.CRC32C;

/**
 * 独立 Write-Ahead Log（B1-01 第三步）。
 *
 * <p>布局：{@code <root>/<playerUUID>/<transactionUUID>.wal}，按玩家隔离。
 *
 * <pre>
 * 偏移  长度  字段
 * 0     4     magic "BSWL"
 * 4     2     walVersion (u16, 大端)
 * 6     1     phase id
 * 7     1     flags
 * 8     4     seq (u32)
 * 12    16    transactionId
 * 28    16    playerUUID
 * 44    4     payloadLen (u32)
 * 48    4     CRC32C（覆盖 [0,48) 与 payload）
 * 52    N     payload
 * </pre>
 *
 * <p>设计约束（逐条对应需求）：
 * <ul>
 *   <li>纯 Java NIO；关键记录写完立刻 {@link FileChannel#force(boolean) force(true)}；</li>
 *   <li>CRC32C 校验；</li>
 *   <li>WAL 损坏绝不静默：{@link ReadStatus#MID_CORRUPT} 一律交给调用方进人工审核，
 *       只有能被证明是"文件尾部未完成写入"的情况才自动截断修复；</li>
 *   <li>支持多玩家并发（每人一个目录，互不干扰）；</li>
 *   <li>同一玩家未完成事务的判定由 {@link #openTransactions(UUID)} 提供，供上层"拒绝第二笔"。</li>
 * </ul>
 *
 * <p>本类不引用任何 Minecraft 类型，可在纯 JVM 下测试（T06–T10）。
 */
public final class SettlementJournal {

    public static final byte[] MAGIC = {'B', 'S', 'W', 'L'};
    public static final int WAL_VERSION = 1;
    public static final int HEADER_LEN = 52;
    /** 单条 payload 上限；超过视为头部损坏，不当成"超长记录"。 */
    public static final int MAX_PAYLOAD = 8 * 1024 * 1024;
    /** 单个 WAL 文件大小上限（正常只有几条记录）。 */
    public static final int MAX_FILE = 16 * 1024 * 1024;

    public static final int FLAG_SNAPSHOT = 1;
    public static final int FLAG_RESULT = 1 << 1;

    private final Path root;
    private volatile Consumer<String> logger = s -> { };

    public SettlementJournal(Path root) {
        this.root = Objects.requireNonNull(root, "root").toAbsolutePath().normalize();
    }

    public SettlementJournal logger(Consumer<String> consumer) {
        this.logger = consumer == null ? s -> { } : consumer;
        return this;
    }

    public Path root() {
        return root;
    }

    public Path playerDir(UUID playerId) {
        return root.resolve(playerId.toString());
    }

    public Path fileFor(UUID playerId, UUID transactionId) {
        return playerDir(playerId).resolve(transactionId + ".wal");
    }

    public Path archiveDir(UUID playerId) {
        return root.resolve("archive").resolve(playerId.toString());
    }

    // ------------------------------------------------------------------ 写入

    /**
     * 追加一条阶段记录并强制落盘。
     *
     * @return 实际写入的记录（含分配的 seq）
     */
    public SettlementRecord append(UUID playerId, UUID transactionId, SettlementPhase phase,
                                   int flags, byte[] payload) throws IOException {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(transactionId, "transactionId");
        Objects.requireNonNull(phase, "phase");
        byte[] body = payload == null ? new byte[0] : payload;
        if (body.length > MAX_PAYLOAD) {
            throw new IOException("payload 超限：" + body.length + " > " + MAX_PAYLOAD);
        }
        Path file = fileFor(playerId, transactionId);
        Files.createDirectories(file.getParent());

        int seq = lastSeq(file) + 1;
        ByteBuffer buf = ByteBuffer.allocate(HEADER_LEN + body.length);
        buf.put(MAGIC);
        buf.putShort((short) WAL_VERSION);
        buf.put((byte) phase.id());
        buf.put((byte) flags);
        buf.putInt(seq);
        putUuid(buf, transactionId);
        putUuid(buf, playerId);
        buf.putInt(body.length);
        CRC32C crc = new CRC32C();
        crc.update(buf.array(), 0, HEADER_LEN - 4);
        crc.update(body, 0, body.length);
        buf.putInt((int) crc.getValue());
        buf.put(body);
        buf.flip();

        try (FileChannel ch = FileChannel.open(file, StandardOpenOption.CREATE,
                StandardOpenOption.WRITE, StandardOpenOption.APPEND)) {
            while (buf.hasRemaining()) {
                ch.write(buf);
            }
            ch.force(true);
        }
        return new SettlementRecord(seq, transactionId, playerId, phase, flags, body);
    }

    /**
     * 写完之后立刻回读校验：这是"关键数据已落盘"能给到的最强证据
     * （Java 无法 fsync 目录项，见审计文档 §9）。
     */
    public boolean verifyReadable(UUID playerId, UUID transactionId, int expectedSeq) {
        ReadOutcome out = readTransaction(playerId, transactionId);
        if (out.status != ReadStatus.OK && out.status != ReadStatus.TAIL_REPAIRED) {
            return false;
        }
        for (SettlementRecord r : out.records) {
            if (r.seq() == expectedSeq) {
                return true;
            }
        }
        return false;
    }

    private int lastSeq(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return 0;
        }
        ReadOutcome out = readFile(file, null, null, false);
        int max = 0;
        for (SettlementRecord r : out.records) {
            max = Math.max(max, r.seq());
        }
        return max;
    }

    // ------------------------------------------------------------------ 读取

    public ReadOutcome readTransaction(UUID playerId, UUID transactionId) {
        Path file = fileFor(playerId, transactionId);
        return readFile(file, transactionId, playerId, true);
    }

    /** 直接读一个文件；{@code expected*} 为 null 时不校验身份（仅用于 seq 探测）。 */
    public ReadOutcome readFile(Path file, UUID expectedTx, UUID expectedPlayer, boolean allowRepair) {
        if (!Files.isRegularFile(file)) {
            return new ReadOutcome(ReadStatus.MISSING, List.of(), -1, "WAL 不存在：" + file.getFileName());
        }
        long size;
        try {
            size = Files.size(file);
        } catch (IOException e) {
            return new ReadOutcome(ReadStatus.MID_CORRUPT, List.of(), 0, "无法读取大小：" + e);
        }
        if (size == 0) {
            return new ReadOutcome(ReadStatus.EMPTY, List.of(), 0, "WAL 为空文件（捕获记录未落盘）");
        }
        if (size > MAX_FILE) {
            return new ReadOutcome(ReadStatus.MID_CORRUPT, List.of(), 0, "WAL 超过上限：" + size);
        }
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(file);
        } catch (IOException e) {
            return new ReadOutcome(ReadStatus.MID_CORRUPT, List.of(), 0, "无法读取：" + e);
        }

        List<SettlementRecord> records = new ArrayList<>();
        int offset = 0;
        ByteBuffer bb = ByteBuffer.wrap(bytes);
        while (offset < bytes.length) {
            int remaining = bytes.length - offset;
            if (remaining < HEADER_LEN) {
                return repairOrReport(file, records, offset, allowRepair,
                        "尾部残头：" + remaining + " 字节不足 " + HEADER_LEN);
            }
            bb.position(offset);
            byte[] magic = new byte[4];
            bb.get(magic);
            int version = bb.getShort() & 0xFFFF;
            int phaseId = bb.get() & 0xFF;
            int flags = bb.get() & 0xFF;
            int seq = bb.getInt();
            UUID tx = getUuid(bb);
            UUID player = getUuid(bb);
            int payloadLen = bb.getInt();
            int storedCrc = bb.getInt();

            boolean identityOk = Arrays.equals(magic, MAGIC) && version == WAL_VERSION
                    && phaseId >= 1 && phaseId <= 8
                    && (expectedTx == null || expectedTx.equals(tx))
                    && (expectedPlayer == null || expectedPlayer.equals(player));

            if (!identityOk) {
                return new ReadOutcome(ReadStatus.MID_CORRUPT, records, offset,
                        "头部损坏（magic/版本/阶段/UUID 不符）@" + offset);
            }
            if (payloadLen < 0 || payloadLen > MAX_PAYLOAD) {
                // 长度字段非法：只有在"头部正好是文件最后一块"时才可能是截断
                if (offset + HEADER_LEN == bytes.length) {
                    return repairOrReport(file, records, offset, allowRepair,
                            "尾部记录只有头部、payload 长度非法 @" + offset);
                }
                return new ReadOutcome(ReadStatus.MID_CORRUPT, records, offset,
                        "payload 长度非法 @" + offset + "：" + payloadLen);
            }
            long end = (long) offset + HEADER_LEN + payloadLen;
            if (end > bytes.length) {
                // 头部合法、身份合法、只是数据没写完 —— 典型撕裂写
                return repairOrReport(file, records, offset, allowRepair,
                        "尾部 payload 未写完 @" + offset + "（声明 " + payloadLen + "，实剩 "
                                + (bytes.length - offset - HEADER_LEN) + "）");
            }
            CRC32C crc = new CRC32C();
            crc.update(bytes, offset, HEADER_LEN - 4);
            crc.update(bytes, offset + HEADER_LEN, payloadLen);
            if ((int) crc.getValue() != storedCrc) {
                boolean isLast = end == bytes.length;
                if (isLast) {
                    return repairOrReport(file, records, offset, allowRepair,
                            "尾部记录 CRC 不符 @" + offset + "（未完成写入）");
                }
                return new ReadOutcome(ReadStatus.MID_CORRUPT, records, offset,
                        "中间记录 CRC 不符 @" + offset + "（后面还有 " + (bytes.length - end) + " 字节）");
            }
            SettlementPhase phase = SettlementPhase.byId(phaseId);
            byte[] payload = Arrays.copyOfRange(bytes, offset + HEADER_LEN, offset + HEADER_LEN + payloadLen);
            records.add(new SettlementRecord(seq, tx, player, phase, flags, payload));
            offset = (int) end;
        }
        return new ReadOutcome(ReadStatus.OK, records, offset, "共 " + records.size() + " 条记录");
    }

    /**
     * 只有"能确认是尾部未完成写入"才截断。判定已经通过前面的身份+长度+末尾位置检查，
     * 到这里可以安全截断到 {@code offset} 并 force。
     */
    private ReadOutcome repairOrReport(Path file, List<SettlementRecord> records, int offset,
                                       boolean allowRepair, String why) {
        if (!allowRepair) {
            return new ReadOutcome(ReadStatus.TAIL_REPAIRED, records, offset, why + "（只读模式未修复）");
        }
        try (FileChannel ch = FileChannel.open(file, StandardOpenOption.WRITE)) {
            ch.truncate(offset);
            ch.force(true);
        } catch (IOException e) {
            return new ReadOutcome(ReadStatus.MID_CORRUPT, records, offset,
                    why + "；截断失败：" + e);
        }
        logger.accept("WAL 尾部未完成写入已修复（截断到 " + offset + "）：" + file.getFileName() + " — " + why);
        return new ReadOutcome(ReadStatus.TAIL_REPAIRED, records, offset, why + "（已截断修复）");
    }

    // ------------------------------------------------------------------ 扫描

    /** 扫一个玩家的事务文件，返回每个事务的最后状态。 */
    public List<TxSummary> scanPlayer(UUID playerId) {
        Path dir = playerDir(playerId);
        List<TxSummary> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) {
            return out;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.wal")) {
            for (Path p : ds) {
                String name = p.getFileName().toString();
                UUID tx;
                try {
                    tx = UUID.fromString(name.substring(0, name.length() - 4));
                } catch (RuntimeException e) {
                    logger.accept("WAL 文件名非法，已跳过（未删除）：" + name);
                    continue;
                }
                ReadOutcome r = readFile(p, tx, playerId, true);
                out.add(new TxSummary(tx, playerId, r));
            }
        } catch (IOException e) {
            logger.accept("扫描事务目录失败：" + dir + " — " + e);
        }
        out.sort(Comparator.comparing(TxSummary::transactionId));
        return out;
    }

    /** 未完成事务：非终态，或损坏到无法判定（一律算未完成，防止覆盖）。 */
    public List<TxSummary> openTransactions(UUID playerId) {
        List<TxSummary> out = new ArrayList<>();
        for (TxSummary s : scanPlayer(playerId)) {
            if (s.blocksNewTransaction()) {
                out.add(s);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ 归档

    /**
     * 归档：只有调用方确认 SavedData 里已经持久化了该事务结果之后才可调用。
     *
     * @return 归档后的路径；源文件不存在时返回 null
     */
    public Path archive(UUID playerId, UUID transactionId) throws IOException {
        Path src = fileFor(playerId, transactionId);
        if (!Files.isRegularFile(src)) {
            return null;
        }
        Path dir = archiveDir(playerId);
        Files.createDirectories(dir);
        Path dst = dir.resolve(src.getFileName());
        Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING);
        return dst;
    }

    // ------------------------------------------------------------------ 工具

    private static void putUuid(ByteBuffer buf, UUID id) {
        buf.putLong(id.getMostSignificantBits());
        buf.putLong(id.getLeastSignificantBits());
    }

    private static UUID getUuid(ByteBuffer buf) {
        long hi = buf.getLong();
        long lo = buf.getLong();
        return new UUID(hi, lo);
    }

    public enum ReadStatus {
        /** 全部记录完好。 */
        OK,
        /** 尾部有未完成写入，已（或本可）截断修复。 */
        TAIL_REPAIRED,
        /** 中间记录损坏 —— 必须进人工审核，绝不静默忽略。 */
        MID_CORRUPT,
        /** 文件存在但 0 字节。 */
        EMPTY,
        /** 文件不存在。 */
        MISSING
    }

    /** 一次读取的结果。 */
    public static final class ReadOutcome {
        private final ReadStatus status;
        private final List<SettlementRecord> records;
        private final int validBytes;
        private final String message;

        ReadOutcome(ReadStatus status, List<SettlementRecord> records, int validBytes, String message) {
            this.status = status;
            this.records = List.copyOf(records);
            this.validBytes = validBytes;
            this.message = message;
        }

        public ReadStatus status() {
            return status;
        }

        public List<SettlementRecord> records() {
            return records;
        }

        /** 有效记录占用的字节数（截断后的位置）。 */
        public int validBytes() {
            return validBytes;
        }

        public String message() {
            return message;
        }

        public boolean hasRecords() {
            return !records.isEmpty();
        }

        public SettlementRecord last() {
            return records.isEmpty() ? null : records.get(records.size() - 1);
        }

        /** 是否属于"不能自动继续"的损坏。 */
        public boolean isFatal() {
            return status == ReadStatus.MID_CORRUPT;
        }

        @Override
        public String toString() {
            return "Read[" + status + " n=" + records.size() + " " + message + "]";
        }
    }

    /** 一个事务文件的概览。 */
    public static final class TxSummary {
        private final UUID transactionId;
        private final UUID playerId;
        private final ReadOutcome read;

        TxSummary(UUID transactionId, UUID playerId, ReadOutcome read) {
            this.transactionId = transactionId;
            this.playerId = playerId;
            this.read = read;
        }

        public UUID transactionId() {
            return transactionId;
        }

        public UUID playerId() {
            return playerId;
        }

        public ReadOutcome read() {
            return read;
        }

        public SettlementPhase lastPhase() {
            SettlementRecord r = read.last();
            return r == null ? null : r.phase();
        }

        public SettlementRecord lastRecord() {
            return read.last();
        }

        public int recordCount() {
            return read.records().size();
        }

        public boolean corrupt() {
            return read.isFatal();
        }

        /** 是否应当阻止同一玩家再开新事务。 */
        public boolean blocksNewTransaction() {
            if (read.isFatal()) {
                return true; // 损坏到判不出来 = 当作未完成
            }
            SettlementPhase p = lastPhase();
            if (p == null) {
                return true; // 空文件/没记录：捕获记录没落成，仍占位
            }
            return p.blocksNewTransaction();
        }

        @Override
        public String toString() {
            return "TxSummary[" + transactionId + " " + lastPhase() + " " + read.status() + "]";
        }
    }
}
