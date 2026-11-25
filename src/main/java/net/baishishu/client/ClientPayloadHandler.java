package net.baishishu.client;

import net.baishishu.core.ScrollTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

/**
 * 客户端入口：只负责展示，不持有任何进度状态。
 *
 * 同步不再等于弹窗：界面已打开时原地刷新（保留标签页与草稿），未打开时由 open 标志决定是否弹出。
 */
public final class ClientPayloadHandler {
    private ClientPayloadHandler() {
    }

    public static void accept(CompoundTag data, boolean open) {
        try {
            if (data != null) {
                RebirthVisual.setTheme(ScrollTheme.byId(data.getString("scrollTheme")));
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen instanceof ScrollScreen screen) {
                screen.update(data);
                return;
            }
            if (open) {
                mc.setScreen(new ScrollScreen(data));
            }
        } catch (Throwable ignored) {
        }
    }
}
