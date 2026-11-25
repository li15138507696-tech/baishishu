package net.baishishu.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.baishishu.BaishishuMod;
import net.baishishu.core.Integrations;
import net.baishishu.core.ScrollService;
import net.baishishu.core.SettlementService;
import net.baishishu.data.PlayerScroll;
import net.baishishu.data.ScrollStore;
import net.baishishu.settle.SettlementJournal;
import net.baishishu.settle.SettlementPhase;
import net.baishishu.settle.SettlementTransaction;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 命令层：玩家命令 + 管理员审核（B1-01 第十步）。
 *
 * <p>管理员命令的硬约束：
 * <ul>
 *   <li>{@code cancel} 只能用于<b>能证明本体未发生转世</b>的事务（转数/境界还在），
 *       在 {@code NEEDS_REVIEW} 下由管理员举证；</li>
 *   <li>{@code mark-reset-confirmed} 必须给出明确证据文本，且仍然走<b>真实结算</b>
 *       （算功绩、幂等提交、初始化新一世），不是把状态改成已结算；</li>
 *   <li>{@code resolve} 已删除——它只改状态，违反规则 10；</li>
 *   <li>每个管理员操作都写审计日志（服务端日志 + {@code baishishu_transactions/admin-audit.log}）。</li>
 * </ul>
 */
@EventBusSubscriber(modid = BaishishuMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class ScrollCommand {

    private ScrollCommand() {
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(root());
    }

    private static LiteralArgumentBuilder<CommandSourceStack> root() {
        return Commands.literal("baishishu")
                .then(Commands.literal("open").executes(ScrollCommand::open))
                .then(Commands.literal("status").executes(ScrollCommand::status))
                .then(admin());
    }

    private static LiteralArgumentBuilder<CommandSourceStack> admin() {
        return Commands.literal("admin")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("transactions").executes(ScrollCommand::transactions))
                .then(Commands.literal("review").executes(ScrollCommand::review))
                .then(Commands.literal("inspect")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .executes(ScrollCommand::inspect)))
                .then(Commands.literal("recover")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .executes(ScrollCommand::recover)))
                .then(Commands.literal("mark-reset-confirmed")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .then(Commands.argument("evidence", StringArgumentType.greedyString())
                                        .executes(ScrollCommand::markResetConfirmed))))
                .then(Commands.literal("cancel")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .then(Commands.argument("reason", StringArgumentType.greedyString())
                                        .executes(ScrollCommand::cancel))))
                .then(Commands.literal("merit")
                        .then(Commands.argument("amount", IntegerArgumentType.integer(-100000, 100000))
                                .executes(ScrollCommand::merit)));
    }

    // ------------------------------------------------------------------ 玩家命令

    private static int open(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        ScrollService.scroll(p);
        ScrollService.sendOpen(p);
        return 1;
    }

    private static int status(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        PlayerScroll s = ScrollService.scroll(p);
        say(ctx, "第 " + s.life + " 世｜功绩 " + s.merit + "｜永久属性点 " + s.ownedPoints
                + "｜配置" + (s.configLocked ? "已锁定" : "未锁定")
                + "｜待结算 " + (s.pendingStatus.isEmpty() ? "无" : s.pendingStatus));
        for (String line : Integrations.lines(p, s)) {
            say(ctx, " - " + line);
        }
        return 1;
    }

    // ------------------------------------------------------------------ 查看

    private static int transactions(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer server = ctx.getSource().getServer();
        int total = 0;
        for (UUID id : ScrollStore.get(server).all().keySet()) {
            for (SettlementJournal.TxSummary t : SettlementService.transactions(server, id)) {
                total++;
                say(ctx, " - " + id + " " + t.transactionId()
                        + " 阶段=" + t.lastPhase()
                        + " WAL=" + t.read().status()
                        + (t.blocksNewTransaction() ? " 〔未完成〕" : ""));
            }
        }
        say(ctx, "事务总数：" + total);
        return total;
    }

    private static int review(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer server = ctx.getSource().getServer();
        List<SettlementJournal.TxSummary> rows = new ArrayList<>();
        for (UUID id : ScrollStore.get(server).all().keySet()) {
            rows.addAll(SettlementService.openTransactions(server, id));
        }
        say(ctx, "未完成 / 待处理事务：" + rows.size() + " 笔");
        for (SettlementJournal.TxSummary t : rows) {
            SettlementTransaction tx = SettlementService.load(server, t.playerId(), t.transactionId());
            say(ctx, " - " + (tx == null ? t.toString() : tx.describe()));
            if (tx != null && !tx.error().isEmpty()) {
                say(ctx, "   异常原因：" + tx.error());
            }
            if (t.corrupt()) {
                say(ctx, "   ！WAL 损坏：" + t.read().message());
            }
        }
        return rows.size();
    }

    private static int inspect(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer server = ctx.getSource().getServer();
        String token = StringArgumentType.getString(ctx, "player");
        UUID id = resolveId(server, token);
        if (id == null) {
            fail(ctx, "找不到玩家：" + token);
            return 0;
        }
        audit(ctx.getSource(), "inspect", id, "-", token);
        List<SettlementJournal.TxSummary> list = SettlementService.transactions(server, id);
        say(ctx, "玩家 " + id + " 共 " + list.size() + " 笔事务");
        for (SettlementJournal.TxSummary t : list) {
            SettlementTransaction tx = SettlementService.load(server, id, t.transactionId());
            if (tx == null) {
                say(ctx, " - " + t.transactionId() + " 无法读取（WAL 损坏：" + t.read().message() + "）");
                continue;
            }
            say(ctx, " - 事务 " + tx.transactionId() + " 阶段=" + tx.phase()
                    + " 源世=" + tx.sourceLifeIndex() + " 原因=" + tx.reason());
            say(ctx, "   快照：" + SettlementService.snapshotSummary(tx.snapshot()));
            if (tx.result() != null) {
                say(ctx, "   功绩：" + tx.result().meritTotal()
                        + "（" + tx.result().meritDetail() + "） 永久点=" + tx.result().permanentPoints());
            }
            if (!tx.error().isEmpty()) {
                say(ctx, "   异常原因：" + tx.error());
            }
            say(ctx, "   自动恢复是否安全：" + verdict(server, id, tx));
        }
        return list.size();
    }

    // ------------------------------------------------------------------ 处置

    private static int recover(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer target = online(ctx.getSource().getServer(), StringArgumentType.getString(ctx, "player"));
        if (target == null) {
            fail(ctx, "该玩家必须在线（恢复需要读取本体实时状态）");
            return 0;
        }
        audit(ctx.getSource(), "recover", target.getUUID(), "-", "");
        SettlementService.recoverSettlement(target);
        SettlementTransaction tx = SettlementService.loadOpen(target);
        String phase = tx == null ? "已完成 / 无事务" : tx.phase().name();
        say(ctx, "已尝试恢复 " + target.getGameProfile().getName() + "，当前：" + phase);
        return 1;
    }

    private static int markResetConfirmed(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer target = online(ctx.getSource().getServer(), StringArgumentType.getString(ctx, "player"));
        String evidence = StringArgumentType.getString(ctx, "evidence");
        if (target == null) {
            fail(ctx, "该玩家必须在线（需要重建新一世）");
            return 0;
        }
        SettlementTransaction before = SettlementService.loadOpen(target);
        String txid = before == null ? "-" : before.transactionId().toString();
        audit(ctx.getSource(), "mark-reset-confirmed", target.getUUID(), txid, evidence);
        boolean ok = SettlementService.forceConfirmReset(target,
                SettlementService.REASON_DEATH_RESET, evidence);
        say(ctx, ok ? "已按证据完成真实结算：" + txid
                : "已拒绝：事务不在 CAPTURED / 缺快照 / 证据不足（≥4 字）");
        return ok ? 1 : 0;
    }

    private static int cancel(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer target = online(ctx.getSource().getServer(), StringArgumentType.getString(ctx, "player"));
        String reason = StringArgumentType.getString(ctx, "reason");
        if (target == null) {
            fail(ctx, "该玩家必须在线（需要确认本体状态）");
            return 0;
        }
        SettlementTransaction tx = SettlementService.loadOpen(target);
        if (tx == null) {
            fail(ctx, "没有未完成事务");
            return 0;
        }
        boolean provable = SettlementService.canProveNoReset(target);
        if (tx.phase() == SettlementPhase.CAPTURED && !provable) {
            fail(ctx, "拒绝作废：无法证明本体未发生重置（转数/境界已归零）");
            return 0;
        }
        if (reason.trim().length() < 4) {
            fail(ctx, "拒绝作废：必须写出理由（≥4 字）");
            return 0;
        }
        audit(ctx.getSource(), "cancel", target.getUUID(), tx.transactionId().toString(), reason);
        boolean ok = SettlementService.cancel(target, tx, reason);
        say(ctx, ok ? "事务已作废：" + tx.transactionId() : "作废失败");
        return ok ? 1 : 0;
    }

    private static int merit(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        PlayerScroll s = ScrollService.scroll(p);
        int delta = IntegerArgumentType.getInteger(ctx, "amount");
        s.merit = Math.max(0, s.merit + delta);
        ScrollStore.get(p.server).setDirty();
        audit(ctx.getSource(), "merit", p.getUUID(), "-", "delta=" + delta);
        say(ctx, "功绩调整为 " + s.merit);
        return 1;
    }

    // ------------------------------------------------------------------ 工具

    /** 自动恢复是否安全：给管理员一句人话结论。 */
    private static String verdict(MinecraftServer server, UUID playerId, SettlementTransaction tx) {
        ServerPlayer online = server.getPlayerList().getPlayer(playerId);
        switch (tx.phase()) {
            case CAPTURED:
                if (online == null) {
                    return "未知（玩家离线，无法读取本体状态）";
                }
                return SettlementService.canProveNoReset(online)
                        ? "安全：可证明本体未重置 → 会被自动作废"
                        : "不安全：无法证明重置状态 → 需人工确认";
            case RESET_CONFIRMED:
            case REWARDS_PREPARED:
            case REWARDS_COMMITTED:
            case NEW_LIFE_STARTED:
                return "安全：可从 " + tx.phase() + " 幂等续跑";
            case COMPLETED:
                return "已完成：只需归档";
            case NEEDS_REVIEW:
                return "需人工处置：" + (tx.error().isEmpty() ? "（无原因记录）" : tx.error());
            case CANCELLED:
                return "已作废";
            default:
                return "未知";
        }
    }

    private static ServerPlayer online(MinecraftServer server, String token) {
        ServerPlayer byName = server.getPlayerList().getPlayerByName(token);
        if (byName != null) {
            return byName;
        }
        UUID id = resolveId(server, token);
        return id == null ? null : server.getPlayerList().getPlayer(id);
    }

    /** 支持完整 UUID、UUID 前缀（含/不含横线）、在线玩家名。 */
    private static UUID resolveId(MinecraftServer server, String token) {
        ServerPlayer byName = server.getPlayerList().getPlayerByName(token);
        if (byName != null) {
            return byName.getUUID();
        }
        String lower = token.toLowerCase(Locale.ROOT);
        for (UUID id : ScrollStore.get(server).all().keySet()) {
            if (id.toString().startsWith(lower) || id.toString().replace("-", "").startsWith(lower)) {
                return id;
            }
        }
        return null;
    }

    private static void say(CommandContext<CommandSourceStack> ctx, String message) {
        ctx.getSource().sendSuccess(() -> Component.literal(message), false);
    }

    private static void fail(CommandContext<CommandSourceStack> ctx, String message) {
        ctx.getSource().sendFailure(Component.literal(message));
    }

    /** 管理员操作审计：服务端日志 + 世界目录下的独立文件。 */
    private static void audit(CommandSourceStack source, String action, UUID playerId,
                              String txid, String detail) {
        String line = Instant.now() + "\t" + source.getTextName() + "\t" + action + "\t" + playerId
                + "\t" + txid + "\t" + (detail == null ? "" : detail.replace('\n', ' '));
        BaishishuMod.LOG.info("[百世书·审计] {}", line);
        try {
            Path log = source.getServer().getWorldPath(LevelResource.ROOT)
                    .resolve(SettlementService.WAL_DIR).resolve("admin-audit.log");
            Files.createDirectories(log.getParent());
            Files.write(log, (line + System.lineSeparator()).getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            BaishishuMod.LOG.warn("百世书：审计日志写入失败 —— {}", e.toString());
        }
    }
}
