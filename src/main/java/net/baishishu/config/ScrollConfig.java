package net.baishishu.config;

import net.baishishu.BaishishuMod;
import net.baishishu.core.ScrollRules;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 服务端配置文件（world/serverconfig/baishishu-server.toml）。
 *
 * <p>加载或热重载时把数值同步至纯 JVM 的 {@link ScrollRules}，
 * 避免离线回归测试因引入 NeoForge 配置类型而无法在纯 JVM 运行。
 */
@EventBusSubscriber(modid = BaishishuMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class ScrollConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue POINT_PRICE;
    public static final ModConfigSpec.IntValue MAX_OWNED_POINTS;
    public static final ModConfigSpec.IntValue MAX_PER_STAT;

    public static final ModConfigSpec.DoubleValue GLOBAL_MERIT_MULTIPLIER;
    public static final ModConfigSpec.IntValue TIANFU_POINT_COST;

    public static final ModConfigSpec.BooleanValue ALLOW_RESHAPE;

    public static final ModConfigSpec.DoubleValue CANYI_CARRY_RATIO;
    public static final ModConfigSpec.IntValue CANYI_CARRY_CAP;
    public static final ModConfigSpec.IntValue YUCAI_YUANSHI;
    public static final ModConfigSpec.IntValue MINGWANG_FAME_BONUS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("永久属性点购买与分配规则").push("points");
        POINT_PRICE = b.comment("购买 1 点永久属性点所需功绩（默认 10）")
                .defineInRange("price", ScrollRules.DEFAULT_POINT_PRICE, 1, 1000);
        MAX_OWNED_POINTS = b.comment("单玩家永久属性点购买上限（默认 100）")
                .defineInRange("maxOwned", ScrollRules.DEFAULT_MAX_OWNED_POINTS, 10, 500);
        MAX_PER_STAT = b.comment("单项属性点每世最高可分配点数（默认 20）")
                .defineInRange("maxPerStat", ScrollRules.DEFAULT_MAX_PER_STAT, 1, 100);
        b.pop();

        b.comment("功绩倍率与天命兑换规则").push("merit");
        GLOBAL_MERIT_MULTIPLIER = b.comment("转世结算全局功绩倍率（默认 1.0，范围 0.1~10.0）")
                .defineInRange("globalMultiplier", ScrollRules.DEFAULT_MERIT_MULTIPLIER, 0.1, 10.0);
        TIANFU_POINT_COST = b.comment("以功绩兑换 1 点天命天赋点的价格（默认 20）")
                .defineInRange("tianfuPointCost", ScrollRules.DEFAULT_TIANFU_POINT_COST, 1, 500);
        b.pop();

        b.comment("11.22 五域转世与投胎重塑规则").push("reincarnation");
        ALLOW_RESHAPE = b.comment("是否允许玩家在确认新一世时选择「投胎重塑」（默认 true）")
                .define("allowReshape", ScrollRules.DEFAULT_ALLOW_RESHAPE);
        b.pop();

        b.comment("0.5.0 机制型特色传承数值配置").push("legacies");
        CANYI_CARRY_RATIO = b.comment("「前世残忆」继承上一世最高流派有效新增熟练度的比例（默认 0.15）")
                .defineInRange("canYiCarryRatio", ScrollRules.DEFAULT_CANYI_CARRY_RATIO, 0.05, 0.50);
        CANYI_CARRY_CAP = b.comment("「前世残忆」继承熟练度的单世封顶值（默认 5000）")
                .defineInRange("canYiCarryCap", ScrollRules.DEFAULT_CANYI_CARRY_CAP, 100, 100000);
        YUCAI_YUANSHI = b.comment("「前世余财」本世开局发放的一次性启动元石数量（默认 1000）")
                .defineInRange("yuCaiYuanShi", ScrollRules.DEFAULT_YUCAI_YUANSHI, 50, 100000);
        MINGWANG_FAME_BONUS = b.comment("「宿世名望」本世开局额外给予的初始名声值（默认 30）")
                .defineInRange("mingWangFameBonus", ScrollRules.DEFAULT_MINGWANG_FAME_BONUS, 5, 200);
        b.pop();

        SPEC = b.build();
    }

    private ScrollConfig() {
    }

    public static void syncToRules() {
        if (!SPEC.isLoaded()) {
            return;
        }
        ScrollRules.apply(
                POINT_PRICE.get(),
                MAX_OWNED_POINTS.get(),
                MAX_PER_STAT.get(),
                GLOBAL_MERIT_MULTIPLIER.get(),
                TIANFU_POINT_COST.get(),
                ALLOW_RESHAPE.get(),
                CANYI_CARRY_RATIO.get(),
                CANYI_CARRY_CAP.get(),
                YUCAI_YUANSHI.get(),
                MINGWANG_FAME_BONUS.get()
        );
    }

    @SubscribeEvent
    public static void onLoad(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == SPEC) {
            syncToRules();
        }
    }

    @SubscribeEvent
    public static void onReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == SPEC) {
            syncToRules();
        }
    }

    @SubscribeEvent
    public static void onUnload(ModConfigEvent.Unloading event) {
        if (event.getConfig().getSpec() == SPEC) {
            ScrollRules.resetDefaults();
        }
    }
}
