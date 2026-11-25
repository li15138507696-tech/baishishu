package net.baishishu.settle;

import net.baishishu.core.Legacies;

import java.util.UUID;

/**
 * 功绩计算回归：验证「公式与 0.3.2 完全一致」以及「同一快照必得同一结果」。
 *
 * <p>零依赖 main() 断言，`gradlew settlementCalculatorTest` 或 `gradlew test` 会真实执行。
 * 本测试同时是 T17–T20（幂等/重放不变量）的计算层证据。
 */
public final class SettlementCalculatorTest {

    private static int checks;
    private static final long NOW = 1_700_000_000_000L;

    public static void main(String[] args) {
        UUID player = UUID.randomUUID();

        // ---------- 转数：1..min(5, max(zhuan,bestZhuan))，10×r ----------
        SettlementResult r1 = calc(base(player, 7L).zhuan(3).bestZhuan(4).build());
        check(r1.meritDetail().get("第 1 转") == 10, "第 1 转应 10，实际=" + r1.meritDetail().get("第 1 转"));
        check(r1.meritDetail().get("第 4 转") == 40, "第 4 转应 40（bestZhuan 兜底）");
        check(!r1.meritDetail().containsKey("第 5 转"), "第 5 转不该出现");
        check(r1.meritTotal() == 100, "四档转数应共 100，实际=" + r1.meritTotal());

        // 已发过的档位不再发
        SettlementResult r2 = calc(base(player, 7L).zhuan(3).bestZhuan(4)
                .putMeritPaid("zhuan_1").putMeritPaid("zhuan_2").build());
        check(!r2.meritDetail().containsKey("第 1 转"), "已发档位不得重发");
        check(r2.meritTotal() == 70, "只剩 30+40=70，实际=" + r2.meritTotal());

        // 超过 5 转只结算到 5
        SettlementResult r3 = calc(base(player, 7L).zhuan(9).bestZhuan(9).build());
        check(r3.meritTotal() == 150, "满额 10+20+30+40+50=150，实际=" + r3.meritTotal());
        check(r3.meritDetail().get("第 5 转") == 50, "第 5 转应 50");

        // ---------- 流派：前三名 × (10/20/40) ----------
        SettlementResult r4 = calc(base(player, 7L)
                .putSchoolGain("jiandao", 60000)   // 40+20+10 = 70
                .putSchoolGain("yudao", 50000)     // 40+20+10 = 70
                .putSchoolGain("shuidao", 5000)    // 20+10 = 30
                .putSchoolGain("mudao", 4999)      // 第四名不进
                .build());
        check(r4.meritDetail().get("剑道 熟练度") == 70, "60000 应为 40+20+10=70");
        check(r4.meritDetail().get("宇道 熟练度") == 70, "50000 应为 70");
        check(r4.meritDetail().get("水道 熟练度") == 30, "5000 应为 30");
        check(!r4.meritDetail().containsKey("木道 熟练度"), "第四名不得计分");
        check(r4.meritTotal() == 170, "流派共 170，实际=" + r4.meritTotal());

        // 低于 500 不计分，且不占前三名额
        SettlementResult r5 = calc(base(player, 7L)
                .putSchoolGain("jiandao", 499)
                .putSchoolGain("yudao", 500)
                .build());
        check(!r5.meritDetail().containsKey("剑道 熟练度"), "499 不够 500 不计分");
        check(r5.meritDetail().get("宇道 熟练度") == 10, "500 计 10");

        // 并列时按 id 升序决定名次（保证重放一致）
        SettlementResult r6 = calc(base(player, 7L)
                .putSchoolGain("yudao", 1000).putSchoolGain("jiandao", 1000).putSchoolGain("mudao", 1000)
                .putSchoolGain("shuidao", 1000) // 四个并列，只取 id 最小的三个
                .build());
        check(r6.meritDetail().containsKey("剑道 熟练度"), "并列时 jiandao 应入选");
        check(r6.meritDetail().containsKey("木道 熟练度"), "并列时 mudao 应入选");
        check(r6.meritDetail().containsKey("水道 熟练度"), "并列时 shuidao 应入选");
        check(!r6.meritDetail().containsKey("宇道 熟练度"), "并列第四名 yudao 应被排除");

        // ---------- 挑战：逆命之途 ×1.5 ----------
        SettlementResult r7 = calc(base(player, 7L)
                .challenge("school_1000").challengeDone(true).build());
        check(r7.meritDetail().get("挑战：一门千锤") == 20, "无逆命应为 20，实际="
                + r7.meritDetail().get("挑战：一门千锤"));
        SettlementResult r8 = calc(base(player, 7L)
                .signature(Legacies.NIMING)
                .challenge("school_1000").challengeDone(true).build());
        check(r8.meritDetail().get("挑战：一门千锤") == 30, "逆命应 floor(20×1.5)=30，实际="
                + r8.meritDetail().get("挑战：一门千锤"));

        // 未完成 / 未知挑战不计分
        SettlementResult r9 = calc(base(player, 7L).challenge("school_1000").challengeDone(false).build());
        check(!r9.meritDetail().containsKey("挑战：一门千锤"), "未完成的挑战不得计分");
        SettlementResult r10 = calc(base(player, 7L).challenge("no_such").challengeDone(true).build());
        check(r10.meritTotal() == 0, "未知挑战不得计分");

        // ---------- 联动 ----------
        SettlementResult r11 = calc(base(player, 7L)
                .putLinkProgress("tianfu_diff", 2)      // 10×(2+1)=30
                .putLinkProgress("malice_diff", 1)      // 5×(1+1)=10
                .putLinkProgress("malice_wave", 6)      // 15+30=45
                .putLinkProgress("malice_final", 1)     // 20
                .putLinkProgress("malice_clear", 1)     // 60
                .putLinkProgress("daotu_trial", 1)      // 40
                .putLinkProgress("daotu_dao", 1)        // 25
                .build());
        check(r11.meritDetail().get("联动·天命难度") == 30, "天命难度 2 档应 30");
        check(r11.meritDetail().get("联动·恶意难度") == 10, "恶意档 1 应 10");
        check(r11.meritDetail().get("联动·百人劫三波") == 15, "三波 15");
        check(r11.meritDetail().get("联动·百人劫六波") == 30, "六波 30");
        check(r11.meritDetail().get("联动·百人劫终局") == 20, "终局 20");
        check(r11.meritDetail().get("联动·百人劫通关") == 60, "通关 60");
        check(r11.meritDetail().get("联动·道途试炼") == 40, "试炼 40");
        check(r11.meritDetail().get("联动·道途共鸣") == 25, "共鸣 25");
        check(r11.meritTotal() == 230, "联动共 230，实际=" + r11.meritTotal());

        // 两波不够三波
        SettlementResult r12 = calc(base(player, 7L).putLinkProgress("malice_wave", 2).build());
        check(r12.meritTotal() == 0, "两波不得计分");

        // ---------- 永久属性点 ----------
        SettlementResult r13 = calc(base(player, 7L).putLinkProgress("malice_clear", 1).ownedPoints(10).build());
        check(r13.permanentPoints() == 1, "通关应 +1 永久点");
        SettlementResult r14 = calc(base(player, 7L).putLinkProgress("malice_clear", 1).ownedPoints(100).build());
        check(r14.permanentPoints() == 0, "已满 100 点不得再加");
        check(r14.expectedOwnedPointsAfter() == 100, "期望值应为 100");

        // ---------- 里程碑（1 / 3 / 5 / 10） ----------
        SettlementResult r15 = calc(base(player, 7L)
                .effectiveLivesBefore(9).zhuan(1).build()); // 本世 10 分 → 有效历世 10
        check(r15.meritTotal() == 10, "第 1 转应得 10 分");
        check(r15.otherRewards().containsKey("milestone_lives_1")
                        && r15.otherRewards().containsKey("milestone_lives_3")
                        && r15.otherRewards().containsKey("milestone_lives_5")
                        && r15.otherRewards().containsKey("milestone_lives_10"),
                "第 10 个有效历世应达成 1/3/5/10 全部里程碑");
        SettlementResult r16 = calc(base(player, 7L).effectiveLivesBefore(9).build());
        check(!r16.otherRewards().containsKey("milestone_lives_10"),
                "本世 0 分时有效历世仍是 9，不该解锁 10 世里程碑");
        SettlementResult r17 = calc(base(player, 7L).effectiveLivesBefore(0).build());
        check(r17.otherRewards().isEmpty(), "有效历世 0 不该解锁任何里程碑");
        SettlementResult r17a = calc(base(player, 7L).effectiveLivesBefore(0).zhuan(1).build());
        check(r17a.otherRewards().containsKey("milestone_lives_1")
                        && !r17a.otherRewards().containsKey("milestone_lives_3"),
                "第 1 个有效历世只应解锁 1 世里程碑");
        SettlementResult r17b = calc(base(player, 7L).effectiveLivesBefore(2).zhuan(1).build());
        check(r17b.otherRewards().containsKey("milestone_lives_3")
                        && !r17b.otherRewards().containsKey("milestone_lives_5"),
                "第 3 个有效历世应解锁至 3 世里程碑");
        SettlementResult r17c = calc(base(player, 7L).effectiveLivesBefore(4).zhuan(1).build());
        check(r17c.otherRewards().containsKey("milestone_lives_5")
                        && !r17c.otherRewards().containsKey("milestone_lives_10"),
                "第 5 个有效历世应解锁至 5 世里程碑");

        // ---------- 期望值 ----------
        SettlementResult r18 = calc(base(player, 7L).zhuan(1).merit(340).ownedPoints(12).build());
        check(r18.expectedLifeAfter() == 8L, "结算后应为第 8 世");
        check(r18.expectedMeritAfter() == 350, "功绩应为 340+10=350，实际=" + r18.expectedMeritAfter());

        // ---------- 确定性 / 重放一致 ----------
        SettlementSnapshot rich = base(player, 7L)
                .zhuan(4).bestZhuan(5)
                .putSchoolGain("jiandao", 5200).putSchoolGain("yudao", 60000)
                .challenge("rank_up_3").challengeDone(true)
                .putLinkProgress("tianfu_diff", 3).putLinkProgress("malice_wave", 3)
                .ownedPoints(5).merit(100).effectiveLivesBefore(2)
                .build();
        SettlementResult a = calc(rich);
        SettlementResult b = calc(rich);
        check(a.equals(b), "同一快照两次计算必须完全相同");

        SettlementSnapshot replayed = SettlementCodec.decodeSnapshot(SettlementCodec.encodeSnapshot(rich));
        SettlementResult c = calc(replayed);
        check(a.equals(c), "经 WAL 编解码后重算必须与首次完全相同");
        check(new java.util.ArrayList<>(a.meritDetail().keySet())
                        .equals(new java.util.ArrayList<>(c.meritDetail().keySet())),
                "功绩明细顺序也必须一致");

        // ---------- 明细与总额自洽 ----------
        int sum = 0;
        for (int v : a.meritDetail().values()) {
            sum += v;
        }
        check(sum == a.meritTotal(), "明细之和必须等于总额");

        System.out.println("SettlementCalculatorTest passed (" + checks + " checks)");
    }

    private static SettlementResult calc(SettlementSnapshot s) {
        return SettlementCalculator.compute(s, NOW);
    }

    private static SettlementSnapshot.Builder base(UUID player, long life) {
        return SettlementSnapshot.builder()
                .playerId(player).transactionId(UUID.randomUUID())
                .lifeIndex(life).reason("寿元耗尽")
                .schemaVersion(4);
    }

    private static void check(boolean condition, String reason) {
        checks++;
        if (!condition) {
            throw new AssertionError(reason);
        }
    }

    private SettlementCalculatorTest() {
    }
}
