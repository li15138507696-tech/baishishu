package net.baishishu.network;

import net.baishishu.BaishishuMod;
import net.baishishu.core.KarmaService;
import net.baishishu.core.PointStat;
import net.baishishu.core.ScrollService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 客户端 → 服务端：提交本世特色传承、挑战、属性点分配与是否投胎重塑。 */
public record ConfigSubmitPayload(long life, String signature, String challenge, List<String> schools,
                                  Map<String, Integer> points, boolean reshape) implements CustomPacketPayload {
    public static final Type<ConfigSubmitPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BaishishuMod.MOD_ID, "config_submit"));
    public static final StreamCodec<FriendlyByteBuf, ConfigSubmitPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public ConfigSubmitPayload decode(FriendlyByteBuf buf) {
            long life = buf.readVarLong();
            String signature = buf.readUtf(64);
            String challenge = buf.readUtf(64);
            int count = buf.readVarInt();
            if (count < 0 || count > 3) throw new IllegalArgumentException("流派数量超限");
            List<String> schools = new ArrayList<>();
            for (int i = 0; i < count; i++) schools.add(buf.readUtf(64));
            Map<String, Integer> points = new LinkedHashMap<>();
            for (PointStat stat : PointStat.all()) points.put(stat.id(), buf.readVarInt());
            boolean reshape = buf.readBoolean();
            return new ConfigSubmitPayload(life, signature, challenge, schools, points, reshape);
        }

        @Override
        public void encode(FriendlyByteBuf buf, ConfigSubmitPayload payload) {
            buf.writeVarLong(payload.life());
            buf.writeUtf(payload.signature(), 64);
            buf.writeUtf(payload.challenge(), 64);
            buf.writeVarInt(payload.schools().size());
            for (String school : payload.schools()) buf.writeUtf(school, 64);
            for (PointStat stat : PointStat.all())
                buf.writeVarInt(payload.points().getOrDefault(stat.id(), 0));
            buf.writeBoolean(payload.reshape());
        }
    };

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(ConfigSubmitPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                String error = ScrollService.confirm(player, payload.life(), payload.signature(),
                        payload.challenge(), payload.schools(), payload.points(), payload.reshape());
                ScrollService.sendSnapshot(player);
                if (error != null) {
                    ScrollService.reply(player, error);
                    return;
                }
                if (payload.reshape()) {
                    var scroll = ScrollService.scroll(player);
                    String reshapeErr = KarmaService.archiveAndReshape(player, scroll);
                    if (reshapeErr != null) {
                        ScrollService.grantDeferredLibraryLegacies(player, scroll);
                        ScrollService.sendSnapshot(player);
                        ScrollService.reply(player, "本世属性点已锁定，但投胎重塑未完成：" + reshapeErr);
                    } else {
                        ScrollService.reply(player, "本世配置已锁定，已脱旧籍断前尘，请重择名号降生五域。");
                    }
                    return;
                }
                ScrollService.reply(player, "本世配置与属性点已锁定。");
            }
        });
    }
}
