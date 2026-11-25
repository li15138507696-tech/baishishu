package net.baishishu.core;

/** 人生挑战定义（第二世起每世可选一个，与配置一起锁定）。 */
public record Challenge(
        String id,
        String name,
        String condition,
        int merit,
        Type type,
        double target,
        boolean libraryOnly
) {
    public Challenge(String id, String name, String condition, int merit, Type type, double target) {
        this(id, name, condition, merit, type, target, false);
    }

    public enum Type {
        /** 单个流派有效新增达到 target。 */
        SCHOOL_SINGLE,
        /** 三个不同流派各自有效新增达到 target。 */
        SCHOOL_THREE,
        /** 从 target 转以下实际成长到 target 对应境界。 */
        RANK_UP,
        /** 到访 target 种不同生物群系。 */
        BIOMES,
        /** 亲自击杀 target 种不同敌对生物类型。 */
        KILLS,
        /** 在 11.22 五域宗门/家族中晋升至长老/家老及以上职阶。 */
        FACTION_ELDER,
        /** 在 11.22 五域中开宗立派，或成为任意宗门/家族掌门/族长。 */
        FACTION_FOUND_OR_LEADER,
        /** 本世在 11.22 五域大域中亲身踏足达到 target 个大域。 */
        WUYU_DOMAINS,
        /** 本世在 11.22 五域中新结义或结为道侣达到 target 人。 */
        SOCIAL_BOND,
        /** 本世在 11.22 五域中名声或 |道德| 突破 target。 */
        STANDING_PEAK
    }
}
