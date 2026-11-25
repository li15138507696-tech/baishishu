package net.baishishu.mixin.gen;

import net.baishishu.core.GainHooks;
import net.guzhenren.network.GuzhenrenModVariables.PlayerVariables;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 自动生成：本体 net.guzhenren.procedures.QiliuchanraoYouJiKongQiShiShiTiDeWeiZhiProcedure 的 liupai_* 正常收益写入点（见 _analysis/reports/liupai_writes.json）。 */
@Mixin(targets = "net.guzhenren.procedures.QiliuchanraoYouJiKongQiShiShiTiDeWeiZhiProcedure")
public class M0772_QiliuchanraoYouJiKongQiShiShiTiDeWeiZhiProcedure {
    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 0))
    private static void bs$0(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 1))
    private static void bs$1(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 2))
    private static void bs$2(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 3))
    private static void bs$3(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 4))
    private static void bs$4(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 5))
    private static void bs$5(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 6))
    private static void bs$6(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 7))
    private static void bs$7(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 8))
    private static void bs$8(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 9))
    private static void bs$9(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 10))
    private static void bs$10(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

}
