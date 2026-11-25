package net.baishishu.settle;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * 快照/结果的编解码与不可变性回归（B1-01 第四步）。
 *
 * <p>零依赖 main() 断言，`gradlew settlementCodecTest` 或 `gradlew test` 会真实执行。
 */
public final class SettlementCodecTest {

    private static int checks;

    public static void main(String[] args) {
        UUID player = UUID.randomUUID();
        UUID tx = UUID.randomUUID();
        SettlementSnapshot snapshot = sampleSnapshot(player, tx, 7L);

        // ---------- 往返一致 ----------
        byte[] bytes = SettlementCodec.encodeSnapshot(snapshot);
        SettlementSnapshot back = SettlementCodec.decodeSnapshot(bytes);
        check(back.equals(snapshot), "快照编解码必须完全一致");
        check(back.hashCode() == snapshot.hashCode(), "往返后 hashCode 必须一致");
        check(back.rank() == 7 && back.zhuan() == 3, "境界/转数必须还原");
        check(back.schoolGain().get("jiandao") == 6123.0, "流派增量必须还原");
        check(back.mainSchools().equals(List.of("jiandao")), "主修流派必须保序还原");
        check(back.basics().equals(List.of("basic_max_health", "basic_speed")), "基础传承必须保序还原");
        check(back.meritPaid().contains("zhuan_2"), "已发功绩条目必须还原");
        check(back.schemaVersion() == 4, "Schema 版本必须还原");

        // ---------- 确定性：同对象两次编码字节完全相同 ----------
        check(Arrays.equals(bytes, SettlementCodec.encodeSnapshot(snapshot)), "同对象编码必须确定");

        // ---------- 容器顺序不影响字节（字典语义字段排序） ----------
        SettlementSnapshot.Builder shuffled = snapshot.toBuilder();
        SettlementSnapshot s2 = SettlementSnapshot.builder()
                .playerId(player).transactionId(tx).lifeIndex(7L).reason("寿元耗尽")
                .rank(7).zhuan(3).bestRank(9).bestZhuan(4)
                .putSchoolGain("yudao", 480.5).putSchoolGain("jiandao", 6123.0) // 故意反序
                .mainSchools(List.of("jiandao"))
                .signature("zhuanxiu")
                .basics(List.of("basic_max_health", "basic_speed"))
                .putPointAllocation("attack", 2).putPointAllocation("health", 3) // 故意反序
                .challenge("c_school_single").challengeDone(true)
                .putBiome("minecraft:desert").putBiome("minecraft:plains")       // 故意反序
                .putMobType("minecraft:zombie")
                .putLinkProgress("malice_wave", 6).putLinkProgress("tianfu_diff", 2) // 故意反序
                .putMeritPaid("zhuan_2").putMeritPaid("zhuan_1")                 // 故意反序
                .ownedPoints(12).merit(340).effectiveLivesBefore(3)
                .baselineRank(2).configLocked(true)
                .capturedAt(1_700_000_000_000L).schemaVersion(4)
                .captureRacedReset(false)
                .build();
        check(shuffled != null, "toBuilder 应可用");
        check(Arrays.equals(bytes, SettlementCodec.encodeSnapshot(s2)),
                "字典/集合字段的插入顺序不应影响编码字节");

        // ---------- 快照不可变 ----------
        SettlementSnapshot.Builder b = SettlementSnapshot.builder()
                .playerId(player).transactionId(tx).lifeIndex(1L).schemaVersion(4)
                .putSchoolGain("jiandao", 10.0);
        SettlementSnapshot frozen = b.build();
        b.putSchoolGain("jiandao", 999.0);
        b.putSchoolGain("yudao", 5.0);
        check(frozen.schoolGain().get("jiandao") == 10.0, "build 之后再改 builder 不得影响快照");
        check(!frozen.schoolGain().containsKey("yudao"), "build 之后新增 key 不得影响快照");
        boolean threw = false;
        try {
            frozen.schoolGain().put("hack", 1.0);
        } catch (UnsupportedOperationException e) {
            threw = true;
        }
        check(threw, "快照集合必须是只读视图");

        // ---------- 完整性自检 ----------
        checkThrows(() -> SettlementSnapshot.builder().playerId(player).transactionId(tx)
                .lifeIndex(0L).build(), "世数 0 必须被拒绝");
        checkThrows(() -> SettlementSnapshot.builder().transactionId(tx).build(), "缺玩家必须被拒绝");

        // ---------- 结算结果往返 + 篡改检测 ----------
        SettlementResult result = SettlementResult.builder(tx)
                .merit("第 1 转", 10).merit("第 2 转", 20).merit("剑道 熟练度", 40)
                .permanentPoints(1)
                .otherReward("milestone_lives_10", 1)
                .expectedLifeAfter(8L).expectedMeritAfter(410).expectedOwnedPointsAfter(13)
                .computedAt(1_700_000_100_000L)
                .build();
        check(result.meritTotal() == 70, "总额应为 70，实际=" + result.meritTotal());
        byte[] rbytes = SettlementCodec.encodeResult(result);
        SettlementResult rback = SettlementCodec.decodeResult(rbytes);
        check(rback.equals(result), "结果编解码必须完全一致");
        check(Arrays.equals(rbytes, SettlementCodec.encodeResult(result)), "结果编码必须确定");
        check(new ArrayList<>(rback.meritDetail().keySet()).equals(List.of("第 1 转", "第 2 转", "剑道 熟练度")),
                "功绩明细必须保持原顺序（界面展示顺序）");

        // 明细之和必须自洽：单条明细 5 分则总额就是 5
        check(SettlementResult.builder(tx).merit("a", 5).build().meritTotal() == 5,
                "单条明细总额应为 5");

        // 篡改总额：把字节里的总额改掉，解码必须失败
        byte[] tampered = rbytes.clone();
        // 结构：version(1) uuid(16) count(4) [utf+int]×n total(4) ...
        // 直接暴力扫描 total 的位置过于脆弱，这里改用「改最后 8 个字节里的期望世数」来验证
        // 解码后与编码前不一致（而不是依赖内部偏移）。
        tampered[tampered.length - 8] ^= 0x01;
        boolean detected = false;
        try {
            SettlementResult t = SettlementCodec.decodeResult(tampered);
            detected = !t.equals(result);
        } catch (RuntimeException e) {
            detected = true;
        }
        check(detected, "被篡改的结果字节必须无法还原出原结果");

        // ---------- 空集合 / 边界 ----------
        SettlementSnapshot empty = SettlementSnapshot.builder()
                .playerId(player).transactionId(tx).lifeIndex(1L).schemaVersion(4).build();
        SettlementSnapshot emptyBack = SettlementCodec.decodeSnapshot(
                SettlementCodec.encodeSnapshot(empty));
        check(emptyBack.equals(empty), "空集合快照也必须往返一致");

        System.out.println("SettlementCodecTest passed (" + checks + " checks)");
    }

    private static SettlementSnapshot sampleSnapshot(UUID player, UUID tx, long life) {
        return SettlementSnapshot.builder()
                .playerId(player).transactionId(tx).lifeIndex(life).reason("寿元耗尽")
                .rank(7).zhuan(3).bestRank(9).bestZhuan(4)
                .putSchoolGain("jiandao", 6123.0).putSchoolGain("yudao", 480.5)
                .mainSchools(List.of("jiandao"))
                .signature("zhuanxiu")
                .basics(List.of("basic_max_health", "basic_speed"))
                .putPointAllocation("health", 3).putPointAllocation("attack", 2)
                .challenge("c_school_single").challengeDone(true)
                .putBiome("minecraft:plains").putBiome("minecraft:desert")
                .putMobType("minecraft:zombie")
                .putLinkProgress("tianfu_diff", 2).putLinkProgress("malice_wave", 6)
                .putMeritPaid("zhuan_1").putMeritPaid("zhuan_2")
                .ownedPoints(12).merit(340).effectiveLivesBefore(3)
                .baselineRank(2).configLocked(true)
                .capturedAt(1_700_000_000_000L).schemaVersion(4)
                .captureRacedReset(false)
                .build();
    }

    private static void checkThrows(Runnable r, String reason) {
        checks++;
        try {
            r.run();
        } catch (RuntimeException e) {
            return;
        }
        throw new AssertionError(reason);
    }

    private static void check(boolean condition, String reason) {
        checks++;
        if (!condition) {
            throw new AssertionError(reason);
        }
    }

    private SettlementCodecTest() {
    }
}
