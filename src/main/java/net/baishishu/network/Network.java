package net.baishishu.network;

import net.baishishu.BaishishuMod;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@EventBusSubscriber(modid = BaishishuMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class Network {
    private Network() {
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        // 6：0.5.0 第二期玩法扩张；双端需使用相同版本。
        PayloadRegistrar r = event.registrar("6");
        r.playToClient(ScrollSyncPayload.TYPE, ScrollSyncPayload.STREAM_CODEC, ScrollSyncPayload::handle);
        r.playToClient(RebirthPayload.TYPE, RebirthPayload.STREAM_CODEC, RebirthPayload::handle);
        r.playToServer(ConfigSubmitPayload.TYPE, ConfigSubmitPayload.STREAM_CODEC, ConfigSubmitPayload::handle);
        r.playToServer(ActionPayload.TYPE, ActionPayload.STREAM_CODEC, ActionPayload::handle);
    }
}
