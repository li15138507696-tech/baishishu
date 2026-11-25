package net.baishishu.core;

import net.baishishu.BaishishuMod;
import net.baishishu.compat.BaseMod;
import net.baishishu.data.PlayerScroll;
import net.baishishu.data.ScrollStore;
import net.baishishu.settle.SettlementEngine;
import net.baishishu.settle.SettlementJournal;
import net.baishishu.settle.SettlementResult;
import net.baishishu.settle.SettlementSnapshot;
import net.baishishu.settle.SettlementTransaction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * 转世结算的 Minecraft 适配层（B1-01 第五～九步）。
 *
 * <p><b>这里只有胶水，没有判定</b>：全部状态机、幂等、恢复逻辑都在
 * {@link SettlementEngine}（零 MC 依赖，可离线测试）。本类负责四件事：
 * <ol>
 *   <li>定位世界目录下的 WAL（{@code getWorldPath(LevelResource.ROOT)/baishishu_transactions}）；</li>
 *   <li>把 {@link PlayerScroll} 交给引擎；</li>
 *   <li>把原生转数/境界探针（{@link BaseMod}）交给引擎；</li>
 *   <li>完成后的副作用：移除属性效果、聊天提示、界面同步。</li>
 * </ol>
 */
public final class SettlementService {

    public static final String REASON_LIFESPAN = SettlementEngine.REASON_LIFESPAN;
    public static final String REASON_DEATH_RESET = SettlementEngine.REASON_DEATH_RESET;
    public static final String WAL_DIR = "baishishu_transactions";

    private static final Map<MinecraftServer, SettlementEngine> ENGINES = new WeakHashMap<>();

    private SettlementService() {
    }

    public static SettlementJournal journal(MinecraftServer server) {
        return new SettlementJournal(server.getWorldPath(LevelResource.ROOT).resolve(WAL_DIR))
                .logger(msg -> BaishishuMod.LOG.warn("[百世书·WAL] {}", msg));
    }

    /** 每个服务器实例一个引擎（弱引用：关服即回收）。 */
    public static SettlementEngine engine(MinecraftServer server) {
        synchronized (ENGINES) {
            SettlementEngine e = ENGINES.get(server);
            if (e == null) {
                e = new SettlementEngine(journal(server), new McHost(server));
                ENGINES.put(server, e);
            }
            return e;
        }
    }

    // ------------------------------------------------------------------ 八个统一入口

    /** 为一次死亡开事务并捕获前世快照（早于本体重置，由 HIGHEST 优先级保证）。 */
    public static SettlementTransaction captureDeath(ServerPlayer player, String reason) {
        try {
            return engine(player.server).captureDeath(player.getUUID(), reason);
        } catch (Throwable t) {
            BaishishuMod.LOG.error("百世书：死亡捕获失败（不结算）—— {}", t.toString());
            return null;
        }
    }

    /** 本体重置锚点命中后调用，内部依次推进剩余阶段。 */
    public static void confirmReset(ServerPlayer player, String reason) {
        if (engine(player.server).confirmReset(player.getUUID(), reason)) {
            // 仅真实本体锚点调用此入口；登录恢复和管理员补救不播放过场。
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                    new net.baishishu.network.RebirthPayload(scrollLife(player)));
        }
    }

    private static long scrollLife(ServerPlayer player) {
        PlayerScroll scroll = ScrollStore.get(player.server).peek(player.getUUID());
        return scroll == null ? 1 : scroll.life;
    }

    /** 登录 / 启动时恢复。 */
    public static void recoverSettlement(ServerPlayer player) {
        engine(player.server).recover(player.getUUID());
    }

    public static SettlementTransaction loadOpen(ServerPlayer player) {
        return engine(player.server).loadOpen(player.getUUID());
    }

    public static SettlementTransaction load(MinecraftServer server, UUID playerId, UUID txid) {
        return engine(server).load(playerId, txid);
    }

    public static boolean cancel(ServerPlayer player, SettlementTransaction tx, String why) {
        return engine(player.server).cancel(player.getUUID(), tx, why);
    }

    /** 管理员「已确认重置」：跳过原生探针但仍走真实结算（需证据文本）。 */
    public static boolean forceConfirmReset(ServerPlayer player, String reason, String evidence) {
        return engine(player.server).forceConfirmReset(player.getUUID(), reason, evidence);
    }

    /** 为「旧版 PENDING」建立无快照的待审核占位事务（迁移用）。 */
    public static void createReviewPlaceholder(MinecraftServer server, UUID playerId, String reason) {
        engine(server).createReviewPlaceholder(playerId, reason);
    }

    public static int archiveSettled(MinecraftServer server, PlayerScroll scroll) {
        return engine(server).archiveSettled(scroll);
    }

    public static List<String> describe(MinecraftServer server, UUID playerId) {
        return engine(server).describe(playerId);
    }

    public static Map<String, Integer> meritDetail(MinecraftServer server, UUID playerId, UUID txid) {
        return engine(server).meritDetail(playerId, txid);
    }

    public static List<SettlementJournal.TxSummary> transactions(MinecraftServer server, UUID playerId) {
        return journal(server).scanPlayer(playerId);
    }

    public static List<SettlementJournal.TxSummary> openTransactions(MinecraftServer server, UUID playerId) {
        return journal(server).openTransactions(playerId);
    }

    public static boolean canProveNoReset(ServerPlayer player) {
        return engine(player.server).canProveNoReset(player.getUUID());
    }

    /** 快照摘要（管理员 inspect 用）。 */
    public static String snapshotSummary(SettlementSnapshot s) {
        if (s == null) {
            return "（无快照）";
        }
        return "世=" + s.lifeIndex() + " 境界=" + s.rank() + " 转数=" + s.zhuan()
                + " 流派=" + s.schoolGain().size() + " 已发档位=" + s.meritPaid().size()
                + " 永久点=" + s.ownedPoints() + " 功绩余额=" + s.merit()
                + (s.captureRacedReset() ? " ［捕获竞态］" : "");
    }

    // ------------------------------------------------------------------ Host 实现

    private static final class McHost implements SettlementEngine.Host {
        private final MinecraftServer server;

        McHost(MinecraftServer server) {
            this.server = server;
        }

        @Override
        public PlayerScroll scroll(UUID playerId) {
            ScrollStore store = ScrollStore.get(server);
            PlayerScroll s = store.peek(playerId);
            return s != null ? s : store.getOrCreate(playerId);
        }

        @Override
        public int nativeRank(UUID playerId) {
            ServerPlayer p = server.getPlayerList().getPlayer(playerId);
            return p == null ? 0 : BaseMod.rank(p);
        }

        @Override
        public int nativeZhuan(UUID playerId) {
            ServerPlayer p = server.getPlayerList().getPlayer(playerId);
            return p == null ? 0 : BaseMod.zhuan(p);
        }

        @Override
        public void markDirty(UUID playerId) {
            ScrollStore.get(server).setDirty();
        }

        @Override
        public void onCompleted(UUID playerId, SettlementResult result, PlayerScroll scroll) {
            ServerPlayer p = server.getPlayerList().getPlayer(playerId);
            if (p == null) {
                return;
            }
            try {
                ScrollService.removeEffects(p);
            } catch (Throwable t) {
                BaishishuMod.LOG.warn("百世书：移除属性效果失败 —— {}", t.toString());
            }
            try {
                String summary = scroll.pendingSummary == null || scroll.pendingSummary.isEmpty()
                        ? "转世结算完成" : scroll.pendingSummary;
                ScrollService.reply(p, summary + "现为第 " + scroll.life + " 世。"
                        + "按 B（或 /baishishu open、右键百世书）打开书页配置本世传承。");
                ScrollService.sendSnapshot(p);
            } catch (Throwable t) {
                BaishishuMod.LOG.warn("百世书：结算提示发送失败 —— {}", t.toString());
            }
        }

        @Override
        public void info(String message) {
            BaishishuMod.LOG.info("百世书：{}", message);
        }

        @Override
        public void warn(String message) {
            BaishishuMod.LOG.warn("百世书：{}", message);
        }

        @Override
        public void error(String message) {
            BaishishuMod.LOG.error("百世书：{}", message);
        }
    }

    /** 管理员 inspect 用的明细表（保持顺序）。 */
    public static Map<String, Integer> emptyDetail() {
        return new LinkedHashMap<>();
    }
}
