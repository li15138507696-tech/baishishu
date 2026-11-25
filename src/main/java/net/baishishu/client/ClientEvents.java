package net.baishishu.client;

import net.baishishu.BaishishuMod;
import net.baishishu.network.ActionPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = BaishishuMod.MOD_ID, value = Dist.CLIENT)
public final class ClientEvents {
    private ClientEvents() {
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        RebirthVisual.tick();
        while (Keybinds.OPEN.consumeClick()) {
            PacketDistributor.sendToServer(new ActionPayload("open"));
        }
    }
}
