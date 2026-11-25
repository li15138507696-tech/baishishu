package net.baishishu.settle;

import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.UUID;

/**
 * WAL 离线回归（T06–T10 + 边界）。
 *
 * <p>零依赖 main() 断言：`gradlew settlementJournalTest` 或 `gradlew test` 会真实执行。
 * 全部在临时目录里跑，不碰任何存档。
 */
public final class SettlementJournalTest {

    private static int checks;

    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("bswal-test");
        SettlementJournal journal = new SettlementJournal(root);
        UUID player = UUID.randomUUID();
        UUID tx = UUID.randomUUID();

        // ---------- T06 正常写入与读取 ----------
        byte[] snapshot = "snapshot-bytes-0.3.3".getBytes(StandardCharsets.UTF_8);
        SettlementRecord r1 = journal.append(player, tx, SettlementPhase.CAPTURED,
                SettlementJournal.FLAG_SNAPSHOT, snapshot);
        SettlementRecord r2 = journal.append(player, tx, SettlementPhase.RESET_CONFIRMED, 0, null);
        check(r1.seq() == 1, "T06 首条记录 seq 应为 1");
        check(r2.seq() == 2, "T06 第二条记录 seq 应为 2");

        SettlementJournal.ReadOutcome out = journal.readTransaction(player, tx);
        check(out.status() == SettlementJournal.ReadStatus.OK, "T06 正常文件应读到 OK，实际=" + out);
        check(out.records().size() == 2, "T06 应读到 2 条记录");
        check(out.records().get(0).phase() == SettlementPhase.CAPTURED, "T06 第一条阶段应为 CAPTURED");
        check(java.util.Arrays.equals(out.records().get(0).payload(), snapshot), "T06 payload 应完整还原");
        check(out.records().get(0).flags() == SettlementJournal.FLAG_SNAPSHOT, "T06 flags 应保留");
        check(out.last().phase() == SettlementPhase.RESET_CONFIRMED, "T06 最后阶段应为 RESET_CONFIRMED");
        check(journal.verifyReadable(player, tx, 2), "T06 回读校验应通过");

        Path file = journal.fileFor(player, tx);
        byte[] good = Files.readAllBytes(file);

        // ---------- T07 CRC32C：篡改中间记录 ----------
        // 第 1 条记录不是最后一条，篡改它的 payload 必须被判为中间损坏
        byte[] broken = good.clone();
        broken[SettlementJournal.HEADER_LEN] ^= 0x5A;
        Files.write(file, broken);
        SettlementJournal.ReadOutcome crcOut = journal.readTransaction(player, tx);
        check(crcOut.status() == SettlementJournal.ReadStatus.MID_CORRUPT,
                "T07 中间记录 CRC 不符必须判 MID_CORRUPT，实际=" + crcOut.status());
        check(crcOut.isFatal(), "T07 中间损坏必须算致命（进人工审核）");
        check(Files.size(file) == broken.length, "T07 中间损坏不允许自动截断");
        Files.write(file, good);
        check(journal.readTransaction(player, tx).status() == SettlementJournal.ReadStatus.OK,
                "T07 还原后应恢复 OK");

        // ---------- T08 文件尾部写入中断 ----------
        journal.append(player, tx, SettlementPhase.REWARDS_PREPARED,
                SettlementJournal.FLAG_RESULT, new byte[]{1, 2, 3, 4, 5, 6, 7, 8});
        long size = Files.size(file);
        try (FileChannel ch = FileChannel.open(file, StandardOpenOption.WRITE)) {
            ch.truncate(size - 4); // 模拟撕裂：最后一条 payload 只写了一半
        }
        SettlementJournal.ReadOutcome tornOut = journal.readTransaction(player, tx);
        check(tornOut.status() == SettlementJournal.ReadStatus.TAIL_REPAIRED,
                "T08 尾部未完成写入应判 TAIL_REPAIRED，实际=" + tornOut.status());
        check(tornOut.records().size() == 2, "T08 撕裂的那条应被丢弃，保留 2 条");
        check(Files.size(file) == tornOut.validBytes(), "T08 应自动把文件截断到有效长度");
        SettlementRecord afterRepair = journal.append(player, tx, SettlementPhase.REWARDS_PREPARED,
                SettlementJournal.FLAG_RESULT, new byte[]{9});
        check(afterRepair.seq() == 3, "T08 修复后新记录 seq 应为 3，实际=" + afterRepair.seq());

        // 尾部只剩半个头的极端情况
        long size2 = Files.size(file);
        try (FileChannel ch = FileChannel.open(file, StandardOpenOption.WRITE)) {
            ch.truncate(size2 - 30);
        }
        SettlementJournal.ReadOutcome tornHead = journal.readTransaction(player, tx);
        check(tornHead.status() == SettlementJournal.ReadStatus.TAIL_REPAIRED,
                "T08 残头也应判 TAIL_REPAIRED，实际=" + tornHead.status());
        check(tornHead.records().size() == 2, "T08 残头那部分应被丢弃");

        // ---------- T09 中间记录损坏 ----------
        UUID tx2 = UUID.randomUUID();
        journal.append(player, tx2, SettlementPhase.CAPTURED, SettlementJournal.FLAG_SNAPSHOT, new byte[]{9});
        journal.append(player, tx2, SettlementPhase.RESET_CONFIRMED, 0, null);
        journal.append(player, tx2, SettlementPhase.REWARDS_PREPARED, 0, new byte[]{7, 7});
        Path file2 = journal.fileFor(player, tx2);
        byte[] bad2 = Files.readAllBytes(file2);
        bad2[SettlementJournal.HEADER_LEN] ^= 0x01; // 破坏第 1 条 payload，但后面还有 2 条
        Files.write(file2, bad2);
        SettlementJournal.ReadOutcome midOut = journal.readTransaction(player, tx2);
        check(midOut.status() == SettlementJournal.ReadStatus.MID_CORRUPT,
                "T09 中间记录损坏必须判 MID_CORRUPT，实际=" + midOut.status());
        check(midOut.records().isEmpty(), "T09 损坏点之后不许跳过继续读");
        check(Files.size(file2) == bad2.length, "T09 中间损坏不允许截断");
        SettlementJournal.TxSummary sum2 = find(journal.scanPlayer(player), tx2);
        check(sum2 != null && sum2.blocksNewTransaction(), "T09 损坏事务必须阻止新事务");

        // magic 被破坏同样进审核，不静默
        byte[] badMagic = bad2.clone();
        badMagic[0] = 'X';
        Files.write(file2, badMagic);
        check(journal.readTransaction(player, tx2).status() == SettlementJournal.ReadStatus.MID_CORRUPT,
                "T09 magic 不符必须判 MID_CORRUPT");

        // ---------- T10 两个玩家同时拥有事务 ----------
        UUID player2 = UUID.randomUUID();
        UUID txB = UUID.randomUUID();
        journal.append(player2, txB, SettlementPhase.CAPTURED, SettlementJournal.FLAG_SNAPSHOT, new byte[]{4, 4});
        check(!journal.fileFor(player, txB).equals(journal.fileFor(player2, txB)),
                "T10 不同玩家必须落在不同文件");
        List<SettlementJournal.TxSummary> p1 = journal.openTransactions(player);
        List<SettlementJournal.TxSummary> p2 = journal.openTransactions(player2);
        check(p1.size() >= 1, "T10 玩家 1 应有未完成事务");
        check(p2.size() == 1, "T10 玩家 2 应恰好 1 笔未完成事务，实际=" + p2.size());
        check(p2.get(0).transactionId().equals(txB), "T10 玩家 2 的事务应是自己的");
        check(journal.readTransaction(player2, txB).records().size() == 1, "T10 玩家 2 记录数应为 1");
        check(journal.readTransaction(player2, tx).status() == SettlementJournal.ReadStatus.MISSING,
                "T10 玩家 2 不该看到玩家 1 的事务");

        // ---------- 空文件 / 完成后不再占位 / 归档 ----------
        UUID tx3 = UUID.randomUUID();
        Path file3 = journal.fileFor(player, tx3);
        Files.createDirectories(file3.getParent());
        Files.createFile(file3);
        check(journal.readTransaction(player, tx3).status() == SettlementJournal.ReadStatus.EMPTY,
                "空 WAL 应判 EMPTY");
        check(find(journal.scanPlayer(player), tx3).blocksNewTransaction(), "空 WAL 应阻止新事务");

        UUID tx4 = UUID.randomUUID();
        journal.append(player, tx4, SettlementPhase.CAPTURED, SettlementJournal.FLAG_SNAPSHOT, new byte[]{1});
        journal.append(player, tx4, SettlementPhase.RESET_CONFIRMED, 0, null);
        journal.append(player, tx4, SettlementPhase.REWARDS_PREPARED, 0, null);
        journal.append(player, tx4, SettlementPhase.REWARDS_COMMITTED, 0, null);
        journal.append(player, tx4, SettlementPhase.NEW_LIFE_STARTED, 0, null);
        journal.append(player, tx4, SettlementPhase.COMPLETED, 0, null);
        check(!find(journal.scanPlayer(player), tx4).blocksNewTransaction(),
                "已完成事务不应阻止新事务");

        UUID tx5 = UUID.randomUUID();
        journal.append(player, tx5, SettlementPhase.CAPTURED, 0, null);
        journal.append(player, tx5, SettlementPhase.CANCELLED, 0, null);
        check(!find(journal.scanPlayer(player), tx5).blocksNewTransaction(),
                "已作废事务不应阻止新事务");

        Path archived = journal.archive(player2, txB);
        check(archived != null && Files.isRegularFile(archived), "归档后文件应存在于 archive 目录");
        check(!Files.exists(journal.fileFor(player2, txB)), "归档后原 WAL 应移走");

        // ---------- 记录不可变 ----------
        byte[] hostile = {1, 2, 3};
        SettlementRecord rec = new SettlementRecord(1, tx, player, SettlementPhase.CAPTURED, 0, hostile);
        hostile[0] = 99;
        check(rec.payload()[0] == 1, "SettlementRecord 必须防御性复制 payload");

        System.out.println("SettlementJournalTest passed (" + checks + " checks)");
    }

    private static SettlementJournal.TxSummary find(List<SettlementJournal.TxSummary> list, UUID id) {
        for (SettlementJournal.TxSummary s : list) {
            if (s.transactionId().equals(id)) {
                return s;
            }
        }
        throw new AssertionError("找不到事务：" + id);
    }

    private static void check(boolean condition, String reason) {
        checks++;
        if (!condition) {
            throw new AssertionError(reason);
        }
    }

    private SettlementJournalTest() {
    }
}
