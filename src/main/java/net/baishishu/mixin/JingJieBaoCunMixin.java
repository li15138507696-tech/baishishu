package net.baishishu.mixin;

import net.baishishu.BaishishuMod;
import net.baishishu.core.ScrollService;
import net.baishishu.core.SettlementService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.neoforged.bus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 转世识别（10.20 内嵌本体 3 参 {@code execute} 适配；与 11.22 由 {@link JingJieBaoCunMixinPlugin} 按字节码择一启用）。
 *
 * 证据（10.20 内嵌本体 JingJieBaoCunProcedure 字节码）：
 *  - onEntityDeath(LivingDeathEvent) 是本体唯一的死亡入口；
 *  - 私有 execute(Event, LevelAccessor, Entity) 内含两处 putfield shiqiao=false：
 *      offset 1489（XIUWEI 开启 + 寿元耗尽的转世分支）
 *      offset 2700（XIUWEI 关闭时任意死亡的重置分支）
 *    两处都在 SxProcedure 与全量清零之后，是「本体重置已完成」的唯一位置；
 *  - 全方法只有一个 return（2749），早退全是 goto，因此 @At("RETURN") 无法区分转世与普通死亡；
 *  - 重生路径 JingJieDuQuProcedure 会再次调用 execute(LevelAccessor, Entity)，但没有死亡令牌，
 *    因此不会二次结算。
 */
@Mixin(targets = "net.guzhenren.procedures.JingJieBaoCunProcedure")
public class JingJieBaoCunMixin {

    private static final String EXECUTE =
            "execute(Lnet/neoforged/bus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V";
    private static final String SHIQIAO =
            "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;shiqiao:Z";

    /**
     * 死亡捕获点已<b>移出</b>本 Mixin。
     *
     * <p>原因（审计 §2.5）：本体有两个无 priority 的 {@code NORMAL} 死亡监听器，
     * 谁先跑取决于类扫描顺序；如果 {@code SiwangdiaowupinProcedure} 先跑，它会在本方法 HEAD
     * 之前就完成一次重置。因此捕获改由 {@code SettlementEvents} 里
     * {@code @SubscribeEvent(priority = EventPriority.HIGHEST)} 的监听器负责——优先级保证必然先跑。
     *
     * <p>本 Mixin 现在只保留两条「本体重置已完成」的锚点通知。
     */

    /** 分支一：XIUWEI 开启、寿元耗尽。 */
    @Inject(method = EXECUTE, at = @At(value = "FIELD", target = SHIQIAO, opcode = 181, ordinal = 0))
    private static void baishishu$settleShouyuan(Event event, LevelAccessor level, Entity entity, CallbackInfo ci) {
        settle(entity, SettlementService.REASON_LIFESPAN);
    }

    /** 分支二：XIUWEI 关闭时的死亡重置。 */
    @Inject(method = EXECUTE, at = @At(value = "FIELD", target = SHIQIAO, opcode = 181, ordinal = 1))
    private static void baishishu$settleXiuweiOff(Event event, LevelAccessor level, Entity entity, CallbackInfo ci) {
        settle(entity, SettlementService.REASON_DEATH_RESET);
    }

    private static void settle(Entity entity, String reason) {
        try {
            if (entity instanceof ServerPlayer sp) {
                ScrollService.settleAtReset(sp, reason);
            }
        } catch (Throwable t) {
            // 不再静默吞异常：结算失败必须留下痕迹（事务内部会转 NEEDS_REVIEW）
            BaishishuMod.LOG.error("百世书：锚点结算失败（{}）—— {}", reason, t.toString());
        }
    }
}
