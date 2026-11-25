package net.baishishu.settle;

import net.baishishu.core.Challenge;
import net.baishishu.core.Challenges;
import net.baishishu.core.Legacies;
import net.baishishu.core.LinkProgressRules;
import net.baishishu.core.Schools;
import net.baishishu.core.ScrollRules;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 把 {@link SettlementSnapshot} 算成 {@link SettlementResult}。
 *
 * <p>默认配置（{@link ScrollRules#DEFAULT_MERIT_MULTIPLIER} = 1.0）下，所有既有项与 0.3.2/0.4.0 完全一致；
 * 0.5.0 新增：
 * <ul>
 *   <li>「孤影散修」全程未入宗门/家族时挑战功绩 ×1.25（与「逆命之途」×1.50 互斥）；</li>
 *   <li>支持服务端配置的全局功绩倍率与永久属性点上限。</li>
 * </ul>
 *
 * <p>本类不引用任何 Minecraft 类型。
 */
public final class SettlementCalculator {

    /** 本体最高五转：转数功绩只结算到第 5 转（0.3.2 同值，不得修改）。 */
    public static final int MAX_ZHUAN = 5;

    /** 有效历世里程碑阈值（1 / 3 / 5 / 10 有效历世）。 */
    public static final int[] MILESTONE_LIVES = {1, 3, 5, 10};

    private SettlementCalculator() {
    }

    public static SettlementResult compute(SettlementSnapshot s) {
        return compute(s, System.currentTimeMillis());
    }

    /**
     * 同上，但由调用方给定时间戳——测试用它验证「同一快照必然算出同一个结果」。
     */
    public static SettlementResult compute(SettlementSnapshot s, long now) {
        s.requireIntact();
        SettlementResult.Builder b = SettlementResult.builder(s.transactionId());
        double gMult = ScrollRules.meritMultiplier();

        // ---- 转数档位 ----
        int maxZhuan = Math.min(MAX_ZHUAN, Math.max(s.zhuan(), s.bestZhuan()));
        for (int r = 1; r <= maxZhuan; r++) {
            if (!s.meritPaid().contains("zhuan_" + r)) {
                addMerit(b, "第 " + r + " 转", 10 * r, gMult);
            }
        }

        // ---- 流派熟练度：前三名，各按 500/5000/50000 累加 ----
        List<Map.Entry<String, Double>> schools = new ArrayList<>(s.schoolGain().entrySet());
        schools.sort(Comparator
                .comparingDouble((Map.Entry<String, Double> e) -> e.getValue() == null ? 0.0 : e.getValue())
                .reversed()
                .thenComparing(Map.Entry::getKey));
        int taken = 0;
        for (Map.Entry<String, Double> e : schools) {
            if (taken >= 3) {
                break;
            }
            double g = e.getValue() == null ? 0.0 : e.getValue();
            int v = 0;
            if (g >= 50000) {
                v += 40;
            }
            if (g >= 5000) {
                v += 20;
            }
            if (g >= 500) {
                v += 10;
            }
            if (v > 0) {
                addMerit(b, Schools.nameOf(e.getKey()) + " 熟练度", v, gMult);
                taken++;
            }
        }

        // ---- 挑战：逆命之途 ×1.5，孤影散修（未入势力）×1.25 ----
        if (s.challengeDone()) {
            Challenge c = Challenges.get(s.challenge());
            if (c != null) {
                double mult = 1.0;
                if (Legacies.NIMING.equals(s.signature())) {
                    mult = 1.5;
                } else if (Legacies.GUYIN.equals(s.signature())
                        && s.linkProgress().getOrDefault(LinkProgressRules.K_GUYIN_ACTIVE, 0) > 0) {
                    mult = 1.25;
                }
                addMerit(b, "挑战：" + c.name(), (int) Math.floor(c.merit() * mult), gMult);
            }
        }

        // ---- 三界联动（只吃快照里的键值表） ----
        for (Map.Entry<String, Integer> e : LinkProgressRules.merit(s.linkProgress()).entrySet()) {
            addMerit(b, e.getKey(), e.getValue(), gMult);
        }

        // ---- 永久属性点 ----
        int bonus = LinkProgressRules.bonusPoints(s.linkProgress());
        int points = Math.min(bonus, Math.max(0, ScrollRules.maxOwnedPoints() - s.ownedPoints()));
        b.permanentPoints(points);

        // ---- 里程碑（本世结算完成后才计入有效历世） ----
        int total = b.build().meritTotal();
        int livesAfter = s.effectiveLivesBefore() + (total >= 10 ? 1 : 0);
        for (int threshold : MILESTONE_LIVES) {
            if (livesAfter >= threshold) {
                b.otherReward("milestone_lives_" + threshold, 1);
            }
        }

        b.expectedLifeAfter(s.lifeIndex() + 1)
                .expectedMeritAfter(s.merit() + total)
                .expectedOwnedPointsAfter(s.ownedPoints() + points)
                .computedAt(now);
        return b.build();
    }

    private static void addMerit(SettlementResult.Builder b, String key, int raw, double gMult) {
        if (raw <= 0) {
            return;
        }
        int scaled = Math.abs(gMult - 1.0) < 1e-9 ? raw : Math.max(1, (int) Math.floor(raw * gMult));
        b.merit(key, scaled);
    }
}
