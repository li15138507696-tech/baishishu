package net.baishishu.client;

import net.baishishu.BaishishuMod;
import net.baishishu.core.ScrollTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.DeathScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** 本体确认转世后播放的客户端视觉过场；不参与结算和存档。 */
@EventBusSubscriber(modid = BaishishuMod.MOD_ID, value = Dist.CLIENT)
public final class RebirthVisual {
    private static final int BOOK_END = 109;
    private static final int BLACK_END = 116;
    private static final int FINISH = 164;
    private static int ticks = -1;
    private static long newLife;
    private static boolean respawnRequested;
    private static ScrollTheme theme = ScrollTheme.GOLD;

    private RebirthVisual() {}

    public static void setTheme(ScrollTheme t) {
        theme = t == null ? ScrollTheme.GOLD : t;
    }

    public static void start(long life) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        newLife = Math.max(1, life);
        ticks = 0;
        respawnRequested = false;
    }

    public static void tick() {
        if (ticks < 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            ticks = -1;
            return;
        }
        ticks++;
        if (ticks >= BLACK_END && !respawnRequested
                && mc.screen instanceof DeathScreen && !mc.player.isAlive()
                && !mc.level.getLevelData().isHardcore()) {
            respawnRequested = true;
            mc.player.respawn();
        }
        if (ticks >= FINISH) ticks = -1;
    }

    @SubscribeEvent
    public static void renderWorldOverlay(RenderGuiEvent.Post event) {
        if (Minecraft.getInstance().screen == null) draw(event.getGuiGraphics());
    }

    @SubscribeEvent
    public static void renderScreenOverlay(ScreenEvent.Render.Post event) {
        draw(event.getGuiGraphics());
    }

    private static void draw(GuiGraphics g) {
        if (ticks < 0) return;
        Minecraft mc = Minecraft.getInstance();
        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();
        Font font = mc.font;

        if (ticks < BOOK_END) {
            int dim = Math.min(200, 85 + ticks * 6);
            g.fill(0, 0, width, height, dim << 24);
            float scale = Math.min(width / 640f, height / 360f);
            g.pose().pushPose();
            g.pose().translate((width - 640 * scale) / 2, (height - 360 * scale) / 2, 0);
            g.pose().scale(scale, scale, 1);
            drawScrollTransition(g, font);
            g.pose().popPose();
        }

        if (ticks >= 72) {
            int alpha = ticks < BLACK_END
                    ? Math.min(255, (ticks - 72) * 7)
                    : ticks < 143 ? 255 : Math.max(0, 255 - (ticks - 143) * 13);
            g.fill(0, 0, width, height, alpha << 24);
            if (ticks >= 104 && ticks < 153) {
                int textAlpha = Math.min(255, Math.min((ticks - 104) * 17, (153 - ticks) * 17));
                int color = (textAlpha << 24) | 0xF2DC9B;
                UIRenderer.drawCenteredText(g, font, "第 " + newLife + " 世", width / 2, height / 2 - 9, color, true);
                UIRenderer.drawCenteredText(g, font, "重生", width / 2, height / 2 + 10, color, true);
            }
        }
    }

    private static void drawScrollTransition(GuiGraphics g, Font font) {
        float t = Math.min(1f, ticks / 22f);
        float ease = 1f - (1f - t) * (1f - t);
        int targetW = 460;
        int curW = Math.max(24, Math.round(targetW * ease));
        int innerX = 320 - curW / 2;
        int topBarY = 42;
        int innerH = 252;

        UIRenderer.setTheme(theme);
        UIRenderer.drawMainScroll(g, innerX, topBarY, curW, innerH);

        if (curW < 420) return;

        // 顶部百世书题头
        UIRenderer.drawStatPill(g, 250, 62, 140, 20, false, false);
        UIRenderer.drawCenteredText(g, font, "百 世 书", 320, 68, UIColors.INK_DARK, false);

        // 左卷面：前世
        UIRenderer.drawOrnateFrame(g, 102, 88, 210, 206);
        UIRenderer.drawStatPill(g, 137, 104, 140, 20, false, false);
        UIRenderer.drawCenteredText(g, font, "前 世", 207, 110, UIColors.INK_DARK, false);
        UIRenderer.drawCenteredText(g, font, "第 " + Math.max(1, newLife - 1) + " 世",
                207, 134, UIColors.INK_MUTED, false);

        // 右卷面：今生
        UIRenderer.drawOrnateFrame(g, 328, 88, 210, 206);
        UIRenderer.drawStatPill(g, 363, 104, 140, 20, true, false);
        UIRenderer.drawCenteredText(g, font, "今 生", 433, 110, UIColors.INK_DARK, false);
        UIRenderer.drawCenteredText(g, font, "第 " + newLife + " 世",
                433, 134, UIColors.INK_GREEN, false);

        // 卷面居中金线与传统横格纹
        int lineColor = theme.ornamentGold();
        int gridColor = (0x55 << 24) | (lineColor & 0x00FFFFFF);
        g.fill(319, 92, 321, 290, lineColor);
        for (int i = 0; i < 6; i++) {
            int y = 164 + i * 22;
            g.fill(124, y, 290, y + 1, gridColor);
            g.fill(350, y, 516, y + 1, gridColor);
        }

        // 展开完毕后柔和辉光掠过卷面
        if (ticks >= 22) {
            int paperLeft = innerX;
            int paperRight = innerX + curW;
            int paperTop = topBarY + UIConstants.SCROLL_BAR_H;
            int paperBottom = paperTop + innerH;
            int sweepX = paperLeft + (ticks - 22) * 14;
            int bandLeft = Math.max(paperLeft, sweepX - 24);
            int bandRight = Math.min(paperRight, sweepX + 24);
            if (bandRight > bandLeft) {
                g.fill(bandLeft, paperTop, bandRight, paperBottom, theme.sweepOuter());
                int coreL = Math.max(paperLeft, sweepX - 8);
                int coreR = Math.min(paperRight, sweepX + 8);
                if (coreR > coreL) {
                    g.fill(coreL, paperTop, coreR, paperBottom, theme.sweepCore());
                }
            }
        }
    }
}
