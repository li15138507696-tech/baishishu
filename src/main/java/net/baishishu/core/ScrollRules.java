package net.baishishu.core;

/**
 * 服务端可配置规则的纯 JVM 数值视图（零 Minecraft / NeoForge 依赖）。
 *
 * <p>默认值与 0.4.0 完全一致；运行期由 {@code ScrollConfig} 在加载与重载时同步写入，
 * 离线回归测试可直接调用 {@link #apply} / {@link #resetDefaults} 验证不同配置下的规则行为。
 */
public final class ScrollRules {
    public static final int DEFAULT_POINT_PRICE = 10;
    public static final int DEFAULT_MAX_OWNED_POINTS = 100;
    public static final int DEFAULT_MAX_PER_STAT = 20;
    public static final double DEFAULT_MERIT_MULTIPLIER = 1.0;
    public static final int DEFAULT_TIANFU_POINT_COST = 20;
    public static final boolean DEFAULT_ALLOW_RESHAPE = true;
    public static final double DEFAULT_CANYI_CARRY_RATIO = 0.15;
    public static final int DEFAULT_CANYI_CARRY_CAP = 5000;
    public static final int DEFAULT_YUCAI_YUANSHI = 1000;
    public static final int DEFAULT_MINGWANG_FAME_BONUS = 30;

    private static volatile int pointPrice = DEFAULT_POINT_PRICE;
    private static volatile int maxOwnedPoints = DEFAULT_MAX_OWNED_POINTS;
    private static volatile int maxPerStat = DEFAULT_MAX_PER_STAT;
    private static volatile double meritMultiplier = DEFAULT_MERIT_MULTIPLIER;
    private static volatile int tianfuPointCost = DEFAULT_TIANFU_POINT_COST;
    private static volatile boolean allowReshape = DEFAULT_ALLOW_RESHAPE;
    private static volatile double canYiCarryRatio = DEFAULT_CANYI_CARRY_RATIO;
    private static volatile int canYiCarryCap = DEFAULT_CANYI_CARRY_CAP;
    private static volatile int yuCaiYuanShi = DEFAULT_YUCAI_YUANSHI;
    private static volatile int mingWangFameBonus = DEFAULT_MINGWANG_FAME_BONUS;

    private ScrollRules() {
    }

    public static int pointPrice() {
        return pointPrice;
    }

    public static int maxOwnedPoints() {
        return maxOwnedPoints;
    }

    public static int maxPerStat() {
        return maxPerStat;
    }

    public static double meritMultiplier() {
        return meritMultiplier;
    }

    public static int tianfuPointCost() {
        return tianfuPointCost;
    }

    public static boolean allowReshape() {
        return allowReshape;
    }

    public static double canYiCarryRatio() {
        return canYiCarryRatio;
    }

    public static int canYiCarryCap() {
        return canYiCarryCap;
    }

    public static int yuCaiYuanShi() {
        return yuCaiYuanShi;
    }

    public static int mingWangFameBonus() {
        return mingWangFameBonus;
    }

    public static void apply(
            int pointPrice,
            int maxOwnedPoints,
            int maxPerStat,
            double meritMultiplier,
            int tianfuPointCost,
            boolean allowReshape,
            double canYiCarryRatio,
            int canYiCarryCap,
            int yuCaiYuanShi,
            int mingWangFameBonus
    ) {
        ScrollRules.pointPrice = clampInt(pointPrice, 1, 1000);
        ScrollRules.maxOwnedPoints = clampInt(maxOwnedPoints, 10, 500);
        ScrollRules.maxPerStat = clampInt(maxPerStat, 1, 100);
        ScrollRules.meritMultiplier = clampDouble(meritMultiplier, 0.1, 10.0);
        ScrollRules.tianfuPointCost = clampInt(tianfuPointCost, 1, 500);
        ScrollRules.allowReshape = allowReshape;
        ScrollRules.canYiCarryRatio = clampDouble(canYiCarryRatio, 0.05, 0.50);
        ScrollRules.canYiCarryCap = clampInt(canYiCarryCap, 100, 100000);
        ScrollRules.yuCaiYuanShi = clampInt(yuCaiYuanShi, 50, 100000);
        ScrollRules.mingWangFameBonus = clampInt(mingWangFameBonus, 5, 200);
    }

    public static void resetDefaults() {
        pointPrice = DEFAULT_POINT_PRICE;
        maxOwnedPoints = DEFAULT_MAX_OWNED_POINTS;
        maxPerStat = DEFAULT_MAX_PER_STAT;
        meritMultiplier = DEFAULT_MERIT_MULTIPLIER;
        tianfuPointCost = DEFAULT_TIANFU_POINT_COST;
        allowReshape = DEFAULT_ALLOW_RESHAPE;
        canYiCarryRatio = DEFAULT_CANYI_CARRY_RATIO;
        canYiCarryCap = DEFAULT_CANYI_CARRY_CAP;
        yuCaiYuanShi = DEFAULT_YUCAI_YUANSHI;
        mingWangFameBonus = DEFAULT_MINGWANG_FAME_BONUS;
    }

    private static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static double clampDouble(double v, double min, double max) {
        if (Double.isNaN(v)) return min;
        return Math.max(min, Math.min(max, v));
    }
}
