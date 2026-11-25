package net.baishishu.network;

import net.baishishu.BaishishuMod;
import net.baishishu.core.ScrollRules;
import net.baishishu.core.ScrollService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 客户端 → 服务端：简单动作（领取待领补给、请求刷新）。 */
public record ActionPayload(String action) implements CustomPacketPayload {
    public static final Type<ActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BaishishuMod.MOD_ID, "action"));
    public static final StreamCodec<FriendlyByteBuf, ActionPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.STRING_UTF8, ActionPayload::action, ActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer sp) {
                switch (payload.action()) {
                    case "claim_pending" -> {
                        int n = ScrollService.claimPending(sp);
                        ScrollService.reply(sp, n > 0 ? "已领取 " + n + " 件待领补给。" : "背包放不下，补给仍留在书中。");
                    }
                    case "open" -> {
                        ScrollService.sendOpen(sp);
                        return;
                    }
                    case "tianfu_point" -> {
                        String error = ScrollService.buyTianfuPoint(sp);
                        ScrollService.reply(sp, error == null
                                ? "已用 " + ScrollRules.tianfuPointCost() + " 功绩兑换 1 点天赋点。"
                                : error);
                        ScrollService.sendSnapshot(sp);
                        return;
                    }
                    default -> {
                        if (payload.action().startsWith("buy_point:")) {
                            try {
                                String[] expected = payload.action().substring("buy_point:".length()).split(":", -1);
                                if (expected.length != 2) throw new NumberFormatException();
                                long life = Long.parseLong(expected[0]);
                                int owned = Integer.parseInt(expected[1]);
                                String error = ScrollService.buyPoint(sp, life, owned);
                                ScrollService.reply(sp, error == null ? "已购入 1 个永久属性点。" : error);
                            } catch (NumberFormatException ignored) {
                                ScrollService.reply(sp, "无效的属性点购买请求。");
                            }
                            ScrollService.sendSnapshot(sp);
                            return;
                        }
                        if (payload.action().startsWith("theme:")) {
                            String id = payload.action().substring("theme:".length());
                            String error = ScrollService.selectTheme(sp, id);
                            if (error != null) {
                                ScrollService.reply(sp, error);
                            }
                            ScrollService.sendSnapshot(sp);
                            return;
                        }
                        if (payload.action().startsWith("history:")) {
                            try {
                                int page = Integer.parseInt(payload.action().substring("history:".length()));
                                ScrollService.sendHistory(sp, page);
                                return;
                            } catch (NumberFormatException ignored) {
                            }
                        }
                    }
                }
                ScrollService.sendSnapshot(sp);
            }
        });
    }
}
