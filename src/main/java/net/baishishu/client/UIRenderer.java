package net.baishishu.client;

import net.baishishu.core.ScrollTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * 百世书古风宣纸卷轴像素渲染工具类（支持 5 款里程碑卷轴材质主题）。
 * 所有图元均绘制在 1px 逻辑像素网格上，保证在整数 GUI 缩放下锐利清晰。
 */
public final class UIRenderer {
    private static ScrollTheme activeTheme = ScrollTheme.GOLD;

    private UIRenderer() {}

    public static void setTheme(ScrollTheme theme) {
        activeTheme = theme == null ? ScrollTheme.GOLD : theme;
    }

    public static ScrollTheme theme() {
        return activeTheme;
    }

    /** 垂直渐变（仅用于微小色差与鎏金按钮） */
    public static void drawVerticalGradient(GuiGraphics g, int x, int y, int w, int h, int colorTop, int colorBottom) {
        if (w <= 0 || h <= 0) return;
        for (int i = 0; i < h; i++) {
            float ratio = h == 1 ? 0f : (float) i / (h - 1);
            g.fill(x, y + i, x + w, y + i + 1, blendColors(colorTop, colorBottom, ratio));
        }
    }

    private static int blendColors(int c1, int c2, float ratio) {
        int a1 = (c1 >> 24) & 0xFF, r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
        int a2 = (c2 >> 24) & 0xFF, r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
        int a = (int) (a1 + (a2 - a1) * ratio);
        int r = (int) (r1 + (r2 - r1) * ratio);
        int gr = (int) (g1 + (g2 - g1) * ratio);
        int b = (int) (b1 + (b2 - b1) * ratio);
        return (a << 24) | (r << 16) | (gr << 8) | b;
    }

    /** 绘制主卷轴整体（投影 + 上下横框 + 宣纸 + 左右立体立轴与雕花轴头） */
    public static void drawMainScroll(GuiGraphics g, int innerX, int topBarY, int innerW, int innerH) {
        int barH = UIConstants.SCROLL_BAR_H;
        int rollerW = UIConstants.ROLLER_W;
        int innerY = topBarY + barH;
        int bottomBarY = innerY + innerH;
        int leftRollerX = innerX - rollerW;
        int rightRollerX = innerX + innerW;
        int bodyTop = topBarY - 5;
        int bodyBottom = bottomBarY + barH + 5;

        // 卷轴整体投影
        g.fill(leftRollerX + 3, bodyTop + 3, rightRollerX + rollerW + 3, bodyBottom + 4, 0x3D000000);
        g.fill(innerX + 2, topBarY + 2, innerX + innerW + 2, bottomBarY + barH + 3, 0x44000000);

        // 宣纸卷面（极微纵变 + 内沿柔和阴影 + 稀疏纤维斑点）
        drawVerticalGradient(g, innerX, innerY, innerW, innerH, activeTheme.paperTop(), activeTheme.paperBottom());
        g.fill(innerX, innerY, innerX + innerW, innerY + 2, 0x1A5C4212);
        g.fill(innerX, bottomBarY - 2, innerX + innerW, bottomBarY, 0x165C4212);
        g.fill(innerX, innerY, innerX + 3, bottomBarY, 0x1E5C4212);
        g.fill(innerX + innerW - 3, innerY, innerX + innerW, bottomBarY, 0x1E5C4212);

        int speckles = Math.max(16, (innerW * innerH) / 2600);
        int speckleColor = activeTheme.paperSpeckle();
        for (int i = 0; i < speckles; i++) {
            int px = innerX + 8 + Math.floorMod(i * 97 + i * i * 19, Math.max(1, innerW - 16));
            int py = innerY + 8 + Math.floorMod(i * 131 + i * i * 23, Math.max(1, innerH - 16));
            g.fill(px, py, px + 1 + (i % 2), py + 1, speckleColor);
        }

        // 上下横边框
        drawHorizontalScrollBar(g, innerX, topBarY, innerW, barH);
        drawHorizontalScrollBar(g, innerX, bottomBarY, innerW, barH);

        // 左右立体立轴
        drawScrollRoller(g, leftRollerX, bodyTop, bodyBottom);
        drawScrollRoller(g, rightRollerX, bodyTop, bodyBottom);
    }

    /** 绘制上下横框（12px 高，多阶像素高光与镶边） */
    private static void drawHorizontalScrollBar(GuiGraphics g, int x, int y, int w, int h) {
        if (w <= 0 || h < 6) return;
        g.fill(x, y, x + w, y + 1, activeTheme.rollerOutline());
        g.fill(x, y + 1, x + w, y + 2, activeTheme.rollerDark());
        g.fill(x, y + 2, x + w, y + 4, activeTheme.rollerGold());
        g.fill(x, y + 4, x + w, y + 6, activeTheme.rollerHighlight());
        g.fill(x, y + 6, x + w, y + h - 3, activeTheme.rollerMid());
        g.fill(x, y + h - 3, x + w, y + h - 2, activeTheme.rollerDark());
        g.fill(x, y + h - 2, x + w, y + h - 1, activeTheme.barInnerRim());
        g.fill(x, y + h - 1, x + w, y + h, activeTheme.rollerOutline());
    }

    /** 绘制单个 24px 宽立体立轴及上下雕花轴头 */
    public static void drawScrollRoller(GuiGraphics g, int x, int bodyTop, int bodyBottom) {
        if (bodyBottom <= bodyTop) return;
        int[] profile = activeTheme.rollerProfile();
        for (int col = 0; col < profile.length; col++) {
            g.fill(x + col, bodyTop, x + col + 1, bodyBottom, profile[col]);
        }
        // 上下封口暗纹
        g.fill(x, bodyTop, x + 24, bodyTop + 1, activeTheme.rollerOutline());
        g.fill(x + 1, bodyTop + 1, x + 23, bodyTop + 2, activeTheme.rollerHighlight());
        g.fill(x, bodyBottom - 1, x + 24, bodyBottom, activeTheme.rollerOutline());
        g.fill(x + 1, bodyBottom - 2, x + 23, bodyBottom - 1, activeTheme.rollerDark());

        // 柱身上下两道横纹装饰环
        drawRollerRing(g, x, bodyTop + 11);
        drawRollerRing(g, x, bodyBottom - 14);

        // 上下对称雕花轴头
        drawRollerFinial(g, x, bodyTop, true);
        drawRollerFinial(g, x, bodyBottom, false);
    }

    private static void drawRollerRing(GuiGraphics g, int x, int y) {
        g.fill(x + 1, y, x + 23, y + 1, activeTheme.rollerOutline());
        g.fill(x + 1, y + 1, x + 23, y + 2, activeTheme.rollerHighlight());
        g.fill(x + 1, y + 2, x + 23, y + 3, activeTheme.rollerDark());
    }

    private static void drawRollerFinial(GuiGraphics g, int x, int baseY, boolean top) {
        int[] halfWidths = {10, 10, 8, 8, 9, 9, 6, 6, 6, 4, 4, 4, 2, 2, 1, 1};
        int[] profile = activeTheme.rollerProfile();
        int cx = x + 12;
        for (int i = 0; i < halfWidths.length; i++) {
            int rowY = top ? (baseY - 1 - i) : (baseY + i);
            int hw = halfWidths[i];
            int left = cx - hw;
            int right = cx + hw;
            for (int px = left; px < right; px++) {
                int color;
                if (px == left || px == right - 1 || i == halfWidths.length - 1) {
                    color = activeTheme.rollerOutline();
                } else {
                    int relCol = px - x;
                    color = (i == 1 || i == 4) ? activeTheme.rollerHighlight()
                            : (i == 0 || i == 3 || i == 6) ? activeTheme.rollerDark()
                            : profile[Math.max(1, Math.min(22, relCol))];
                }
                g.fill(px, rowY, px + 1, rowY + 1, color);
            }
        }
    }

    /** 绘制带中式回纹角饰的宣纸内框 */
    public static void drawOrnateFrame(GuiGraphics g, int x, int y, int w, int h) {
        if (w < 20 || h < 20) return;
        int c = activeTheme.ornamentGold();
        int inset = 2;
        int gap = 7;

        g.fill(x + gap, y + inset, x + w - gap, y + inset + 1, c);
        g.fill(x + gap, y + h - inset - 1, x + w - gap, y + h - inset, c);
        g.fill(x + inset, y + gap, x + inset + 1, y + h - gap, c);
        g.fill(x + w - inset - 1, y + gap, x + w - inset, y + h - gap, c);

        drawCornerMeander(g, x, y, 1, 1, c);
        drawCornerMeander(g, x + w - 1, y, -1, 1, c);
        drawCornerMeander(g, x, y + h - 1, 1, -1, c);
        drawCornerMeander(g, x + w - 1, y + h - 1, -1, -1, c);
    }

    private static void drawCornerMeander(GuiGraphics g, int cx, int cy, int dx, int dy, int color) {
        for (int i = 0; i <= 5; i++) {
            pixel(g, cx + i * dx, cy, color);
            pixel(g, cx, cy + i * dy, color);
        }
        pixel(g, cx + 5 * dx, cy + 1 * dy, color);
        pixel(g, cx + 5 * dx, cy + 2 * dy, color);
        pixel(g, cx + 6 * dx, cy + 2 * dy, color);

        pixel(g, cx + 1 * dx, cy + 5 * dy, color);
        pixel(g, cx + 2 * dx, cy + 5 * dy, color);
        pixel(g, cx + 2 * dx, cy + 6 * dy, color);

        pixel(g, cx + 2 * dx, cy + 2 * dy, color);
        pixel(g, cx + 3 * dx, cy + 2 * dy, color);
        pixel(g, cx + 2 * dx, cy + 3 * dy, color);
    }

    private static void pixel(GuiGraphics g, int x, int y, int color) {
        g.fill(x, y, x + 1, y + 1, color);
    }

    /** 绘制 1px 切角矩形 */
    public static void fillChamferedRect(GuiGraphics g, int x, int y, int w, int h, int color) {
        if (w <= 2 || h <= 2) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        g.fill(x + 1, y, x + w - 1, y + 1, color);
        g.fill(x, y + 1, x + w, y + h - 1, color);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, color);
    }

    /** 绘制切角宣纸条 / 卡片 */
    public static void drawStatPill(GuiGraphics g, int x, int y, int w, int h, boolean selected, boolean hovered) {
        if (w < 4 || h < 4) return;
        int border = selected ? activeTheme.pillBorderSelected()
                : hovered ? activeTheme.pillBorderHover() : activeTheme.pillBorder();
        int fill = selected ? activeTheme.pillFillSelected()
                : hovered ? activeTheme.pillFillHover() : activeTheme.pillFill();

        fillChamferedRect(g, x, y, w, h, border);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        pixel(g, x + 1, y + 1, border);
        pixel(g, x + w - 2, y + 1, border);
        pixel(g, x + 1, y + h - 2, border);
        pixel(g, x + w - 2, y + h - 2, border);

        int innerTop = hovered
                ? blendColors(activeTheme.pillInnerLight(), 0xFFFFFFFF, 0.35f)
                : activeTheme.pillInnerLight();
        g.fill(x + 2, y + 1, x + w - 2, y + 2, innerTop);
        g.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, activeTheme.pillInnerShadow());

        if (selected) {
            g.fill(x + 2, y + 2, x + 5, y + h - 2, UIColors.INK_GREEN);
            g.fill(x + 5, y + 2, x + 6, y + h - 2, activeTheme.ornamentGold());
        }
    }

    /** 绘制顶部展开式小卷轴页签 */
    public static void drawTopScrollTab(GuiGraphics g, Font font, int x, int y, int w, int h,
                                        String label, boolean selected, boolean hovered) {
        if (selected) {
            int sy = y - 1;
            int sh = h + 2;
            g.fill(x + 1, sy + 1, x + w + 1, sy + sh, 0x33000000);
            g.fill(x, sy, x + w, sy + sh, activeTheme.tabActiveBorder());
            g.fill(x + 1, sy + 1, x + w - 1, sy + sh, activeTheme.tabActiveFill());
            int hiBevel = blendColors(activeTheme.tabActiveFill(), 0xFFFFFFFF, 0.45f);
            g.fill(x + 1, sy + 1, x + w - 1, sy + 2, hiBevel);
            g.fill(x + 1, sy + 1, x + 2, sy + sh - 1, hiBevel);
            g.fill(x + w - 2, sy + 2, x + w - 1, sy + sh, activeTheme.pillInnerShadow());
            g.fill(x + w / 2 - 4, sy + sh - 3, x + w / 2 + 4, sy + sh - 1, activeTheme.ornamentGold());

            String text = ellipsis(font, label, Math.max(0, w - 8));
            drawCenteredText(g, font, text, x + w / 2, sy + (sh - 8) / 2, UIColors.INK_DARK, false);
            return;
        }

        int bodyLeft = x + 3;
        int bodyRight = x + w - 3;
        int bodyTop = y + 4;
        int bodyBottom = y + h - 3;
        int fill = hovered ? activeTheme.tabScrollHover() : activeTheme.tabScrollFill();
        int textColor = hovered ? activeTheme.tabScrollTextHover() : activeTheme.tabScrollText();

        g.fill(bodyLeft + 1, bodyTop + 1, bodyRight + 1, bodyBottom + 2, 0x30000000);

        g.fill(bodyLeft, bodyTop, bodyRight, bodyBottom, activeTheme.tabScrollEdge());
        g.fill(bodyLeft + 1, bodyTop, bodyRight - 1, bodyBottom, fill);

        drawMiniHorizontalRoll(g, x, y + 2, w);
        drawMiniHorizontalRoll(g, x, y + h - 5, w);

        int mid = x + w / 2;
        g.fill(mid - 7, y + h - 1, mid + 7, y + h + 1, activeTheme.tabScrollEdge());
        g.fill(mid - 6, y + h - 1, mid + 6, y + h, activeTheme.tabScrollRoll());

        String text = ellipsis(font, label, Math.max(0, w - 12));
        drawCenteredText(g, font, text, x + w / 2, y + (h - 8) / 2, textColor, true);
    }

    private static void drawMiniHorizontalRoll(GuiGraphics g, int x, int y, int w) {
        g.fill(x + 1, y, x + w - 1, y + 1, activeTheme.tabScrollEdge());
        g.fill(x, y + 1, x + w, y + 3, activeTheme.tabScrollEdge());
        g.fill(x + 1, y + 1, x + w - 1, y + 2, activeTheme.tabScrollRoll());
        g.fill(x + 1, y + 2, x + w - 1, y + 3, activeTheme.rollerMid());
        g.fill(x + 1, y + 3, x + w - 1, y + 4, activeTheme.tabScrollEdge());
    }

    /** 绘制右侧悬挂式小卷轴牌 */
    public static void drawSideScrollTag(GuiGraphics g, Font font, int x, int y, int w, int h,
                                         String line1, String line2, boolean interactive, boolean hovered) {
        int txtColor = hovered ? activeTheme.tabScrollTextHover() : activeTheme.tabScrollText();
        drawSideScrollTag(g, font, x, y, w, h, line1, txtColor, line2, txtColor, hovered);
    }

    /** 绘制右侧悬挂式小卷轴牌（支持双行独立配色） */
    public static void drawSideScrollTag(GuiGraphics g, Font font, int x, int y, int w, int h,
                                         String line1, int color1, String line2, int color2, boolean hovered) {
        int fill = hovered ? activeTheme.tabScrollHover() : activeTheme.tabScrollFill();

        g.fill(x, y + 3, x + w + 2, y + h + 2, 0x38000000);

        g.fill(x, y + 3, x + w, y + h - 3, activeTheme.tabScrollEdge());
        g.fill(x, y + 4, x + w - 1, y + h - 4, fill);
        g.fill(x, y + 4, x + 2, y + h - 4, 0x26000000);

        drawMiniHorizontalRoll(g, x - 1, y, w + 3);
        drawMiniHorizontalRoll(g, x - 1, y + h - 4, w + 3);

        int mid = x + w / 2;
        g.fill(mid - 6, y + h, mid + 6, y + h + 2, activeTheme.tabScrollEdge());
        g.fill(mid - 5, y + h, mid + 5, y + h + 1, activeTheme.tabScrollRoll());

        int maxW = Math.max(0, w - 6);
        if (line2 == null || line2.isEmpty()) {
            drawCenteredText(g, font, ellipsis(font, line1, maxW), x + w / 2, y + (h - 8) / 2, color1, true);
        } else {
            drawCenteredText(g, font, ellipsis(font, line1, maxW), x + w / 2, y + 7, color1, true);
            drawCenteredText(g, font, ellipsis(font, line2, maxW), x + w / 2, y + h - 16, color2, true);
        }
    }

    /** 绘制像素切角按钮（常规宣纸按钮 / 重要鎏金按钮） */
    public static void drawScrollButton(GuiGraphics g, Font font, int x, int y, int w, int h,
                                        String label, boolean gold, boolean active, boolean hovered, boolean selected) {
        if (w < 4 || h < 4) return;
        int border = active
                ? (gold ? (hovered ? activeTheme.rollerOutline() : UIColors.BTN_BORDER)
                : (hovered || selected ? activeTheme.pillBorderHover() : activeTheme.pillBorder()))
                : UIColors.BTN_BORDER_DISABLED;

        fillChamferedRect(g, x, y, w, h, border);
        if (gold) {
            if (!active) {
                g.fill(x + 1, y + 1, x + w - 1, y + h - 1, UIColors.GOLD_BTN_DISABLED);
            } else {
                int top = hovered ? UIColors.GOLD_BTN_HOVER_TOP : UIColors.GOLD_BTN_TOP;
                int bot = hovered ? UIColors.GOLD_BTN_HOVER_BOTTOM : UIColors.GOLD_BTN_BOTTOM;
                drawVerticalGradient(g, x + 1, y + 1, w - 2, h - 2, top, bot);
                g.fill(x + 2, y + 1, x + w - 2, y + 2, 0x48FFF8D8);
                g.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, 0x333E2C0D);
            }
        } else {
            int body = active
                    ? (selected ? activeTheme.pillFillSelected()
                    : hovered ? activeTheme.pillFillHover() : activeTheme.pillFill())
                    : UIColors.BTN_FILL_DISABLED;
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, body);
            if (active) {
                int topHi = hovered
                        ? blendColors(activeTheme.pillInnerLight(), 0xFFFFFFFF, 0.35f)
                        : activeTheme.pillInnerLight();
                g.fill(x + 2, y + 1, x + w - 2, y + 2, topHi);
                g.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, activeTheme.pillInnerShadow());
            }
        }

        pixel(g, x + 1, y + 1, border);
        pixel(g, x + w - 2, y + 1, border);
        pixel(g, x + 1, y + h - 2, border);
        pixel(g, x + w - 2, y + h - 2, border);

        if (selected && !gold) {
            g.fill(x + 3, y + 3, x + 6, y + h - 3, UIColors.INK_GREEN);
        }

        int textColor = gold
                ? (active ? UIColors.GOLD_BTN_TEXT : UIColors.GOLD_BTN_TEXT_DISABLED)
                : (active ? UIColors.INK_DARK : UIColors.GOLD_BTN_TEXT_DISABLED);
        int textPad = selected && !gold ? 14 : 8;
        String clipped = ellipsis(font, label, Math.max(0, w - textPad));
        drawCenteredText(g, font, clipped, x + w / 2 + (selected && !gold ? 2 : 0),
                y + (h - 8) / 2, textColor, gold && active);
    }

    /** 绘制切角像素进度条 */
    public static void drawProgressBar(GuiGraphics g, int x, int y, int w, int h, double progress) {
        if (w < 6 || h < 5) return;
        double clamped = Math.max(0.0, Math.min(1.0, progress));
        fillChamferedRect(g, x, y, w, h, activeTheme.pillBorder());
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF473518);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xFF5A4523);

        int innerW = w - 4;
        int fillW = (int) Math.round(innerW * clamped);
        if (fillW > 0) {
            int barTop = clamped >= 1.0 ? 0xFF49B844 : 0xFF3E9E3B;
            int barBot = clamped >= 1.0 ? 0xFF2D8529 : 0xFF287526;
            int midY = y + h / 2;
            g.fill(x + 2, y + 2, x + 2 + fillW, midY, barTop);
            g.fill(x + 2, midY, x + 2 + fillW, y + h - 2, barBot);
            if (fillW >= 2) {
                g.fill(x + fillW, y + 2, x + 2 + fillW, y + h - 2,
                        clamped >= 1.0 ? activeTheme.rollerHighlight() : 0xFF7AD66E);
            }
        }
    }

    /** 绘制小像素三角箭头 */
    public static void drawMiniArrow(GuiGraphics g, int x, int y, boolean right, int color) {
        for (int row = 0; row < 5; row++) {
            int span = 3 - Math.abs(row - 2);
            if (right) {
                g.fill(x, y + row, x + span, y + row + 1, color);
            } else {
                g.fill(x + 3 - span, y + row, x + 3, y + row + 1, color);
            }
        }
    }

    /** 绘制水平分割线（两端带点缀） */
    public static void drawDivider(GuiGraphics g, int x1, int y, int x2) {
        if (x2 <= x1 + 4) return;
        g.fill(x1 + 2, y, x2 - 2, y + 1, activeTheme.ornamentGold());
        pixel(g, x1, y, activeTheme.pillBorder());
        pixel(g, x2 - 1, y, activeTheme.pillBorder());
    }

    /** 居中绘制文字（支持是否带阴影） */
    public static void drawCenteredText(GuiGraphics g, Font font, String text, int cx, int y, int color, boolean shadow) {
        if (text == null) return;
        g.drawString(font, text, cx - font.width(text) / 2, y, color, shadow);
    }

    /** 文本超出宽度时自动截断加省略号 */
    public static String ellipsis(Font font, String text, int maxWidth) {
        if (text == null) return "";
        if (maxWidth <= 0) return "";
        if (font.width(text) <= maxWidth) return text;
        while (!text.isEmpty() && font.width(text + "…") > maxWidth) {
            text = text.substring(0, text.length() - 1);
        }
        return text + "…";
    }
}
