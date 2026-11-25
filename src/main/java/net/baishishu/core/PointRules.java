package net.baishishu.core;

import net.baishishu.data.PlayerScroll;

import java.util.Map;

/** 购点与分配规则，不依赖客户端输入的余额。 */
public final class PointRules {
    public static final int PRICE = ScrollRules.DEFAULT_POINT_PRICE;
    public static final int MAX_OWNED = ScrollRules.DEFAULT_MAX_OWNED_POINTS;
    public static final int MAX_PER_STAT = ScrollRules.DEFAULT_MAX_PER_STAT;

    private PointRules() {}

    /** 本世实际允许分配的属性点总量（苦修归零，前世残忆折半）。 */
    public static int maxAllocatable(PlayerScroll scroll, String signature) {
        if (scroll == null) return 0;
        return maxAllocatable(scroll.ownedPoints, signature);
    }

    public static int maxAllocatable(int ownedPoints, String signature) {
        int owned = Math.max(0, ownedPoints);
        if (Legacies.KUXIU.equals(signature)) return 0;
        if (Legacies.CANYI.equals(signature)) return owned / 2;
        return owned;
    }

    /** 旧版基础传承按已付的解锁费用折算，每个存档只执行一次。 */
    public static boolean migrate(PlayerScroll scroll) {
        if (scroll.pointsMigrated) return false;
        int recovered = 0;
        for (String id : scroll.unlocked) {
            Legacy legacy = Legacies.get(id);
            if (legacy != null && legacy.kind() == Legacy.Kind.BASIC)
                recovered += legacy.cost() / PRICE;
        }
        scroll.ownedPoints = Math.min(ScrollRules.maxOwnedPoints(), Math.max(scroll.ownedPoints, recovered));
        scroll.pointsMigrated = true;
        return true;
    }

    public static String buy(PlayerScroll scroll, long expectedLife, int expectedOwned) {
        int price = ScrollRules.pointPrice();
        int maxOwned = ScrollRules.maxOwnedPoints();
        if (scroll.life < 2) return "第二世起才能购买属性点。";
        if (scroll.life != expectedLife) return "世数已变化，请重新打开百世书。";
        if (scroll.configLocked) return "本世配置已锁定，下世可继续购买。";
        if (expectedOwned != scroll.ownedPoints) return "点数已变化，请刷新书页后重试。";
        if (scroll.ownedPoints >= maxOwned) return "永久属性点已达上限。";
        if (scroll.merit < price) return "功绩不足：购买一点需要 " + price + " 功绩。";
        scroll.merit -= price;
        scroll.ownedPoints++;
        return null;
    }

    public static String validate(PlayerScroll scroll, Map<String, Integer> allocation, String signature) {
        if (allocation == null) return "缺少属性分配。";
        int maxPerStat = ScrollRules.maxPerStat();
        long used = 0;
        for (var entry : allocation.entrySet()) {
            if (PointStat.get(entry.getKey()) == null || entry.getValue() == null)
                return "未知的属性点类型。";
            int count = entry.getValue();
            if (count < 0 || count > maxPerStat)
                return "单项属性只能分配 0 至 " + maxPerStat + " 点。";
            used += count;
        }
        if (used > scroll.ownedPoints) return "分配点数超过已购买点数。";
        if (Legacies.KUXIU.equals(signature) && used > 0)
            return "「苦修之路」本世不能分配基础属性点。";
        if (Legacies.CANYI.equals(signature)) {
            int cap = maxAllocatable(scroll, signature);
            if (used > cap) {
                return "「前世残忆」本世最多分配已购属性点的一半（" + cap + " 点）。";
            }
        }
        return null;
    }

    public static int used(Map<String, Integer> allocation) {
        int n = 0;
        for (int count : allocation.values()) n += count;
        return n;
    }

    public static int count(Map<String, Integer> allocation, String id) {
        return allocation.getOrDefault(id, 0);
    }
}
