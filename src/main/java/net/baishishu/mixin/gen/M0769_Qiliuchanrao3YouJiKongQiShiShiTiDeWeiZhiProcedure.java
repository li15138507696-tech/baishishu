package net.baishishu.mixin.gen;

import net.baishishu.core.GainHooks;
import net.guzhenren.network.GuzhenrenModVariables.PlayerVariables;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 自动生成：本体 net.guzhenren.procedures.Qiliuchanrao3YouJiKongQiShiShiTiDeWeiZhiProcedure 的 liupai_* 正常收益写入点（见 _analysis/reports/liupai_writes.json）。 */
@Mixin(targets = "net.guzhenren.procedures.Qiliuchanrao3YouJiKongQiShiShiTiDeWeiZhiProcedure")
public class M0769_Qiliuchanrao3YouJiKongQiShiShiTiDeWeiZhiProcedure {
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

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 11))
    private static void bs$11(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 12))
    private static void bs$12(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 13))
    private static void bs$13(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 14))
    private static void bs$14(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 15))
    private static void bs$15(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 16))
    private static void bs$16(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 17))
    private static void bs$17(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 18))
    private static void bs$18(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 19))
    private static void bs$19(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 20))
    private static void bs$20(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 21))
    private static void bs$21(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_qidao:D", opcode = 181, ordinal = 22))
    private static void bs$22(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_qidao", value);
    }

}
