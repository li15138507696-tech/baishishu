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
 * 转世识别（11.22 内嵌本体 6 参 {@code execute} 适配）。
 *
 * <p>证据（11.22 内嵌本体 {@code JingJieBaoCunProcedure} 字节码）：
 * <ul>
 *   <li>私有 {@code execute(Event, LevelAccessor, double, double, double, Entity)} 内含两处
 *       {@code putfield shiqiao=false}：offset 1527（XIUWEI 开启 + 寿元耗尽）与 offset 2754（XIUWEI 关闭死亡重置）；</li>
 *   <li>由 {@link JingJieBaoCunMixinPlugin} 按运行期字节码签名在 10.20 与本类之间择一启用。</li>
 * </ul>
 */
@Mixin(targets = "net.guzhenren.procedures.JingJieBaoCunProcedure")
public class JingJieBaoCun1122Mixin {

    private static final String EXECUTE =
            "execute(Lnet/neoforged/bus/api/Event;Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V";
    private static final String SHIQIAO =
            "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;shiqiao:Z";

    /** 分支一：XIUWEI 开启、寿元耗尽。 */
    @Inject(method = EXECUTE, at = @At(value = "FIELD", target = SHIQIAO, opcode = 181, ordinal = 0))
    private static void baishishu$settleShouyuan1122(Event event, LevelAccessor level,
                                                      double x, double y, double z,
                                                      Entity entity, CallbackInfo ci) {
        settle(entity, SettlementService.REASON_LIFESPAN);
    }

    /** 分支二：XIUWEI 关闭时的死亡重置。 */
    @Inject(method = EXECUTE, at = @At(value = "FIELD", target = SHIQIAO, opcode = 181, ordinal = 1))
    private static void baishishu$settleXiuweiOff1122(Event event, LevelAccessor level,
                                                       double x, double y, double z,
                                                       Entity entity, CallbackInfo ci) {
        settle(entity, SettlementService.REASON_DEATH_RESET);
    }

    private static void settle(Entity entity, String reason) {
        try {
            if (entity instanceof ServerPlayer sp) {
                ScrollService.settleAtReset(sp, reason);
            }
        } catch (Throwable t) {
            BaishishuMod.LOG.error("百世书：锚点结算失败（{}）—— {}", reason, t.toString());
        }
    }
}
