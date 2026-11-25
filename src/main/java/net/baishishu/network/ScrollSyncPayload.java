package net.baishishu.network;

import net.baishishu.BaishishuMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 服务端 → 客户端：本世摘要（不做全量人生同步，历史按页请求）。
 *
 * {@code open=false} 是纯数据同步：界面已打开时原地刷新，未打开时什么也不做（绝不弹窗）。
 * {@code open=true} 才是「请打开百世书」：书物品、快捷键、/baishishu open 三处使用。
 */
public record ScrollSyncPayload(CompoundTag data, boolean open) implements CustomPacketPayload {
    public static final Type<ScrollSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BaishishuMod.MOD_ID, "scroll_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScrollSyncPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.COMPOUND_TAG, ScrollSyncPayload::data,
                    ByteBufCodecs.BOOL, ScrollSyncPayload::open, ScrollSyncPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ScrollSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() ->
                net.baishishu.client.ClientPayloadHandler.accept(payload.data(), payload.open()));
    }
}
