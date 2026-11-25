package net.baishishu.core;

import net.baishishu.BaishishuMod;
import net.baishishu.data.PlayerScroll;
import net.baishishu.data.ScrollStore;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import java.util.Map;
import java.util.UUID;

/**
 * 结算相关的事件入口（B1-01 第五步）。
 *
 * <p>关键点：死亡捕获用 <b>HIGHEST 优先级</b>。本体的两个死亡监听器
 * （{@code JingJieBaoCunProcedure.onEntityDeath} 与 {@code SiwangdiaowupinProcedure.onEntityDeath}）
 * 都是无 priority 的 {@code NORMAL}，而 NeoForge 按 HIGHEST→…→LOWEST 调度，
 * 所以本监听器<b>必定</b>先跑——这样前世快照一定抓在"本体重置之前"，
 * 不依赖任何类扫描顺序（审计 §2.5 的 D11）。
 */
@EventBusSubscriber(modid = BaishishuMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class SettlementEvents {

    private SettlementEvents() {
    }

    /** 死亡即捕获快照（不结算）。被取消的死亡不建事务。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        if (sp.level().isClientSide() || event.isCanceled()) {
            return;
        }
        try {
            KarmaService.refreshBio(sp, ScrollService.scroll(sp));
            SettlementService.captureDeath(sp, SettlementService.REASON_DEATH_RESET);
        } catch (Throwable t) {
            BaishishuMod.LOG.error("百世书：死亡捕获异常 —— {}", t.toString());
        }
    }

    /**
     * 启动时三件事（顺序不能换）：
     * <ol>
     *   <li>把 Schema 3 → 4 迁移前的原始档案写成备份文件（迁移在读取存档时已完成）；</li>
     *   <li>为旧版 PENDING 遗留建立无快照的待审核占位事务；</li>
     *   <li>归档：只有 SavedData 里确实记着 txid，才把对应 WAL 移进 archive/。</li>
     * </ol>
     */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        try {
            int backedUp = ScrollStore.writeLegacyBackup(server);
            if (backedUp > 0) {
                BaishishuMod.LOG.info("百世书：已备份 {} 个 0.3.2 迁移前档案", backedUp);
            }
        } catch (Throwable t) {
            BaishishuMod.LOG.error("百世书：迁移备份失败 —— {}", t.toString());
        }
        try {
            ScrollStore store = ScrollStore.get(server);
            int moved = 0;
            int placeholders = 0;
            for (Map.Entry<UUID, PlayerScroll> e : store.all().entrySet()) {
                PlayerScroll s = e.getValue();
                moved += SettlementService.archiveSettled(server, s);
                // 旧版 PENDING 迁移成 NEEDS_REVIEW 后没有任何 WAL 记录 → 补一个占位，
                // 否则管理员 /baishishu admin review 里看不到它。
                if (PlayerScroll.STATUS_NEEDS_REVIEW.equals(s.pendingStatus)
                        && (s.activeTransactionId == null || s.activeTransactionId.isEmpty())
                        && SettlementService.openTransactions(server, e.getKey()).isEmpty()) {
                    SettlementService.createReviewPlaceholder(server, e.getKey(),
                            s.pendingReason == null || s.pendingReason.isEmpty()
                                    ? "历史遗留待审核" : s.pendingReason);
                    placeholders++;
                }
            }
            if (moved > 0) {
                BaishishuMod.LOG.info("百世书：已归档 {} 个已完成事务的 WAL", moved);
            }
            if (placeholders > 0) {
                BaishishuMod.LOG.warn("百世书：已建立 {} 个待审核占位事务，请用 /baishishu admin review 处理",
                        placeholders);
            }
        } catch (Throwable t) {
            BaishishuMod.LOG.error("百世书：启动归档/占位失败 —— {}", t.toString());
        }
    }
}
