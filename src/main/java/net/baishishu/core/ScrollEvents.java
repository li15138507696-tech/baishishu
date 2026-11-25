package net.baishishu.core;

import net.baishishu.BaishishuMod;
import net.baishishu.compat.BaseMod;
import net.baishishu.compat.TianfuLink;
import net.baishishu.item.ScrollBookItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 游戏事件层：服务端权威。
 * 只做「绑定玩家身份、每 20 tick 记账、属性效果、挑战统计」，
 * 不含任何结算/发奖逻辑（那部分只在 ScrollService 的转世锚点里）。
 */
@EventBusSubscriber(modid = BaishishuMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class ScrollEvents {
    private static int ticks;

    private ScrollEvents() {
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        ticks++;
        if (ticks % 20 != 0) {
            return;
        }
        boolean slow = ticks % 100 == 0;
        for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) {
            try {
                // 身份映射：@Redirect 只能拿到 PlayerVariables，这里每 20 tick 刷新一次。
                GainHooks.bind(BaseMod.vars(p), p);
                ScrollService.tick(p);
                KarmaService.tick(p, slow);
                TianfuLink.tick(p);
                if (slow) {
                    ScrollService.onBiome(p);
                }
            } catch (Throwable t) {
                BaishishuMod.LOG.debug("百世书 tick 异常：{}", t.toString());
            }
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            try {
                GainHooks.bind(BaseMod.vars(sp), sp);
                ScrollService.scroll(sp);
                // 崩溃恢复：只自动完成能证明数据一致的事务，其余保持待审核
                SettlementService.recoverSettlement(sp);
                ScrollService.applyEffects(sp);
                ScrollService.sendSnapshot(sp);
            } catch (Throwable t) {
                BaishishuMod.LOG.error("百世书：登录处理失败 —— {}", t.toString());
            }
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            try {
                ScrollService.applyEffects(sp);
            } catch (Throwable ignored) {
            }
        }
    }

    /** 基础传承：摔落伤害 -10%（只改这一处乘数，不碰其他伤害）。 */
    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp
                && ScrollService.hasLegacy(sp, "basic_fall")) {
            event.setDamageMultiplier(event.getDamageMultiplier() * 0.9F);
        }
    }

    /** 基础传承：原版经验拾取 +10%（整数向下取整）。 */
    @SubscribeEvent
    public static void onXp(PlayerXpEvent.XpChange event) {
        if (event.getEntity() instanceof ServerPlayer sp && ScrollService.hasLegacy(sp, "basic_xp")) {
            int amount = event.getAmount();
            event.setAmount(amount + (int) Math.floor(amount * 0.1));
        }
    }

    /** 特色传承「逆命之途」：普通可调整的受伤量 ×1.15（虚空等绕过该事件的特殊伤害不在此列）。 */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || !ScrollService.hasLegacy(sp, Legacies.NIMING)) {
            return;
        }
        // 只调整走常规伤害处理的普通伤害：虚空、/kill 这类特殊伤害保持原样。
        if (event.getSource().is(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD)
                || event.getSource().is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)) {
            return;
        }
        event.setAmount(event.getAmount() * 1.15F);
    }

    /** 挑战：亲自击杀敌对生物类型。 */
    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (victim instanceof ServerPlayer) {
            return;
        }
        if (event.getSource().getEntity() instanceof ServerPlayer killer
                && victim.getType().getCategory() == MobCategory.MONSTER) {
            try {
                ScrollService.onKill(killer, victim);
            } catch (Throwable ignored) {
            }
        }
    }
}
