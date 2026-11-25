package net.baishishu.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.baishishu.BaishishuMod;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

/**
 * 默认绑定 B 键（可冲突时在「按键设置 → 百世书」里改；书物品与 /baishishu open 永远可用）。
 * 旧版默认未绑定，玩家实际上没有入口，这一版改为默认可用。
 */
@EventBusSubscriber(modid = BaishishuMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class Keybinds {
    public static final KeyMapping OPEN = new KeyMapping(
            "key.baishishu.open", InputConstants.Type.KEYSYM,
            org.lwjgl.glfw.GLFW.GLFW_KEY_B, "key.categories.baishishu");

    private Keybinds() {
    }

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OPEN);
    }
}
