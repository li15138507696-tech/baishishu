package net.baishishu.network;

import net.baishishu.BaishishuMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 仅本体转世锚点确认并完成结算后发送的一次性过场信号。 */
public record RebirthPayload(long newLife) implements CustomPacketPayload {
    public static final Type<RebirthPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BaishishuMod.MOD_ID, "rebirth"));
    public static final StreamCodec<FriendlyByteBuf, RebirthPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_LONG, RebirthPayload::newLife, RebirthPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(RebirthPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> net.baishishu.client.RebirthVisual.start(payload.newLife()));
    }
}
