package net.baishishu.core;

import net.baishishu.data.LifeRecord;
import net.baishishu.data.PlayerScroll;

import java.util.List;
import java.util.Map;

/**
 * 0.5.0 机制型传承与五域江湖挑战的纯 JVM 判定规则（零 Minecraft 依赖）。
 */
public final class LegacyRules {
    public record CanYiCarry(String schoolId, double amount) {
        public static final CanYiCarry EMPTY = new CanYiCarry("", 0.0);
    }

    /** 11.22 FactionRank.ELDER 的 tier 值（LOWEST=1, MEMBER=2, ELDER=3, LEADER=4, GRAND_ELDER=5）。 */
    public static final int ELDER_TIER = 3;

    private LegacyRules() {
    }

    /**
     * 计算「前世残忆」可继承的流派与数值（取上一世有效新增最高的一门流派）。
     * 并列时按流派 id 升序确定，保证与结算排行规则完全一致。
     */
    public static CanYiCarry computeCanYiCarry(List<LifeRecord> history) {
        if (history == null || history.isEmpty()) {
            return CanYiCarry.EMPTY;
        }
        LifeRecord last = history.get(history.size() - 1);
        if (last == null || last.schoolGain == null || last.schoolGain.isEmpty()) {
            return CanYiCarry.EMPTY;
        }
        String bestSchool = "";
        double bestVal = 0.0;
        for (Map.Entry<String, Double> e : last.schoolGain.entrySet()) {
            String id = e.getKey();
            double v = e.getValue() == null ? 0.0 : e.getValue();
            if (id == null || id.isEmpty() || v <= 0.0 || Schools.byId(id) == null) {
                continue;
            }
            if (bestSchool.isEmpty() || v > bestVal || (v == bestVal && id.compareTo(bestSchool) < 0)) {
                bestSchool = id;
                bestVal = v;
            }
        }
        if (bestSchool.isEmpty() || bestVal <= 0.0) {
            return CanYiCarry.EMPTY;
        }
        double raw = Math.floor(Math.min(ScrollRules.canYiCarryCap(), bestVal * ScrollRules.canYiCarryRatio()));
        if (raw < 1.0) {
            return CanYiCarry.EMPTY;
        }
        return new CanYiCarry(bestSchool, raw);
    }

    /** 判定 11.22 新增的 5 项江湖挑战是否达成。 */
    public static boolean evaluateWuyuChallenge(Challenge c, PlayerScroll s,
                                                boolean elderOrAbove, boolean leaderOrFounder) {
        if (c == null || s == null) {
            return false;
        }
        return switch (c.type()) {
            case FACTION_ELDER -> elderOrAbove && s.baselineFactionTier < ELDER_TIER;
            case FACTION_FOUND_OR_LEADER -> leaderOrFounder && !s.baselineLeaderOrFounder;
            case WUYU_DOMAINS -> s.visitedDomains.size() >= (int) c.target();
            case SOCIAL_BOND -> (s.currentBio.swornCount + s.currentBio.companionCount)
                    >= s.baselineBonds + (int) c.target();
            case STANDING_PEAK -> s.baselineStanding < (int) c.target()
                    && Math.max(s.currentBio.fame, Math.abs(s.currentBio.morality)) >= (int) c.target();
            default -> false;
        };
    }

    /** 返回当前挑战进度 {progress, target}，供客户端快照展示。 */
    public static int[] challengeProgress(Challenge c, PlayerScroll s) {
        if (c == null || s == null) {
            return new int[]{0, 0};
        }
        int target = c.type() == Challenge.Type.SCHOOL_THREE ? 3 : (int) c.target();
        int raw = switch (c.type()) {
            case SCHOOL_SINGLE -> (int) Math.floor(s.lifeGain.values().stream()
                    .mapToDouble(Double::doubleValue).max().orElse(0));
            case SCHOOL_THREE -> (int) s.lifeGain.values().stream()
                    .filter(value -> value >= c.target()).count();
            case RANK_UP -> s.bestRank;
            case BIOMES -> s.biomes.size();
            case KILLS -> s.mobTypes.size();
            case FACTION_ELDER, FACTION_FOUND_OR_LEADER -> s.challengeDone ? 1 : 0;
            case WUYU_DOMAINS -> s.visitedDomains.size();
            case SOCIAL_BOND -> Math.max(0,
                    (s.currentBio.swornCount + s.currentBio.companionCount) - s.baselineBonds);
            case STANDING_PEAK -> (!s.challengeDone && s.baselineStanding >= (int) c.target())
                    ? 0 : Math.max(s.currentBio.fame, Math.abs(s.currentBio.morality));
        };
        int clamped = Math.min(target, s.challengeDone ? target : Math.max(0, raw));
        return new int[]{clamped, target};
    }
}
