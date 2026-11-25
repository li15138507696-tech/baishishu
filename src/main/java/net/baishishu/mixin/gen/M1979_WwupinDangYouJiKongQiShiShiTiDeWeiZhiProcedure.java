package net.baishishu.mixin.gen;

import net.baishishu.core.GainHooks;
import net.guzhenren.network.GuzhenrenModVariables.PlayerVariables;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 自动生成：本体 net.guzhenren.procedures.WwupinDangYouJiKongQiShiShiTiDeWeiZhiProcedure 的 liupai_* 正常收益写入点（见 _analysis/reports/liupai_writes.json）。 */
@Mixin(targets = "net.guzhenren.procedures.WwupinDangYouJiKongQiShiShiTiDeWeiZhiProcedure")
public class M1979_WwupinDangYouJiKongQiShiShiTiDeWeiZhiProcedure {
    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_liandao:D", opcode = 181, ordinal = 0))
    private static void bs$0(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_liandao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_yandao:D", opcode = 181, ordinal = 0))
    private static void bs$1(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_yandao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_leidao:D", opcode = 181, ordinal = 0))
    private static void bs$2(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_leidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_daodao:D", opcode = 181, ordinal = 0))
    private static void bs$3(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_daodao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_jiandao:D", opcode = 181, ordinal = 0))
    private static void bs$4(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_jiandao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_bingxuedao:D", opcode = 181, ordinal = 0))
    private static void bs$5(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_bingxuedao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_shuidao:D", opcode = 181, ordinal = 0))
    private static void bs$6(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_shuidao", value);
    }

}
