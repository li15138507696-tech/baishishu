package net.baishishu.mixin.gen;

import net.baishishu.core.GainHooks;
import net.guzhenren.network.GuzhenrenModVariables.PlayerVariables;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 自动生成：本体 net.guzhenren.procedures.WeiLianHuaBingBuGuWuPinZaiWuPinLanShiMeiKeFaShengProcedure 的 liupai_* 正常收益写入点（见 _analysis/reports/liupai_writes.json）。 */
@Mixin(targets = "net.guzhenren.procedures.WeiLianHuaBingBuGuWuPinZaiWuPinLanShiMeiKeFaShengProcedure")
public class M1130_WeiLianHuaBingBuGuWuPinZaiWuPinLanShiMeiKeFaShengProcedure {
    @Redirect(method = "execute", at = @At(value = "FIELD", target = "Lnet/guzhenren/network/GuzhenrenModVariables$PlayerVariables;liupai_bingxuedao:D", opcode = 181, ordinal = 0))
    private static void bs$0(PlayerVariables pv, double value) {
        GainHooks.write(pv, "liupai_bingxuedao", value);
    }

}
