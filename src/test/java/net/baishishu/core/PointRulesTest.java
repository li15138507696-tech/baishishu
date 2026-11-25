package net.baishishu.core;

import net.baishishu.data.PlayerScroll;
import java.util.Map;
import java.util.UUID;

/** 可脱离 Minecraft 运行的购点及旧存档迁移回归检查。 */
public final class PointRulesTest {
    public static void main(String[] args) {
        PlayerScroll player = new PlayerScroll(UUID.randomUUID());
        player.life = 2;
        player.merit = 50;
        player.unlocked.add("basic_max_health");
        player.unlocked.add("supply_bread");
        check(PointRules.migrate(player), "首次迁移应发生");
        check(player.ownedPoints == 2, "旧基础传承应按已付功绩折算");
        check(!PointRules.migrate(player) && player.ownedPoints == 2, "迁移不能重复");
        check(PointRules.buy(player, 2, 2) == null, "有效购点应成功");
        check(player.ownedPoints == 3 && player.merit == 40, "购点应同时扣费和加点");
        check(PointRules.buy(player, 2, 2) != null && player.merit == 40, "重复请求不能再次购点");
        check(PointRules.buy(player, 1, 3) != null && player.merit == 40, "上一世请求不能扣费");
        check(PointRules.validate(player, Map.of("health", 2, "armor", 1), "") == null,
                "合法分配应通过");
        check(PointRules.validate(player, Map.of("health", 4), "") != null,
                "不能分配超过已购点数");
        check(PointRules.validate(player, Map.of("health", -1), "") != null,
                "负点数不能通过");
        check(PointRules.validate(player, Map.of("invalid", 1), "") != null,
                "未知属性不能通过");
        check(PointRules.validate(player, Map.of("health", 1), Legacies.KUXIU) != null,
                "苦修不能携带基础属性点");
        player.configLocked = true;
        check(PointRules.buy(player, 2, 3) != null, "锁定后不能购点");
        System.out.println("PointRulesTest passed");
    }

    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }
}
