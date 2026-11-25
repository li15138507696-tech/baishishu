package net.baishishu.core;

import java.util.List;

/** 百世书可分配的七种属性。ID 写入存档和网络包，保持稳定。 */
public record PointStat(String id, String name, String effect) {
    private static final List<PointStat> ALL = List.of(
            new PointStat("health", "生命", "每点最大生命 +20"),
            new PointStat("energy", "精力", "每点精力上限 +50（封顶 1000）"),
            new PointStat("thought", "念头", "每点念头上限 +100"),
            new PointStat("attack", "攻击力", "每点攻击伤害 +5"),
            new PointStat("armor", "护甲", "每点护甲 +10"),
            new PointStat("fortune", "气运", "每点本世气运 +10"),
            new PointStat("lifespan", "寿命", "每点本世寿元 +10")
    );

    public static List<PointStat> all() {
        return ALL;
    }

    public static PointStat get(String id) {
        for (PointStat stat : ALL) {
            if (stat.id().equals(id)) return stat;
        }
        return null;
    }
}
