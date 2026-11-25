package net.baishishu.client;

import net.baishishu.core.BiographyRules;
import net.baishishu.core.Challenge;
import net.baishishu.core.Challenges;
import net.baishishu.core.Legacies;
import net.baishishu.core.Legacy;
import net.baishishu.core.PointRules;
import net.baishishu.core.PointStat;
import net.baishishu.core.Schools;
import net.baishishu.core.ScrollRules;
import net.baishishu.core.ScrollTheme;
import net.baishishu.network.ActionPayload;
import net.baishishu.network.ConfigSubmitPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 百世书古风卷轴界面（0.4.0）。
 * 支持五域生平/前世传记展开、实时预估功绩、快捷配点与「兵解重修 / 投胎重塑」抉择。
 */
public class ScrollScreen extends Screen {
    private static final int W = UIConstants.SCREEN_WIDTH;
    private static final int H = UIConstants.SCREEN_HEIGHT;
    private static final String[] TABS = {"今生", "前世", "传承", "挑战", "里程碑"};

    private record TooltipRegion(int x, int y, int w, int h, List<Component> lines) {}
    private record HistoryHit(int x, int y, int w, int h, int historyIndex) {}

    private CompoundTag data;
    private int tab;
    private int historyPage;
    private int selectedHistoryIndex = -1;
    private int schoolPage;
    private int sigPage;
    private int challengePage;
    private boolean showSchools;
    private String draftSignature = "";
    private final Map<String, Integer> draftPoints = new LinkedHashMap<>();
    private String draftChallenge = "";
    private final List<String> draftSchools = new ArrayList<>();
    private boolean draftReshape = false;
    private float scale;
    private int left;
    private int top;
    private final List<TooltipRegion> hoverTooltips = new ArrayList<>();
    private final List<HistoryHit> historyHits = new ArrayList<>();

    public ScrollScreen(CompoundTag data) {
        super(Component.literal("百世书"));
        this.data = data;
        readDrafts();
    }

    private void readDrafts() {
        draftSignature = data.getString("signature");
        draftPoints.clear();
        CompoundTag allocation = data.getCompound("pointAllocation");
        for (PointStat stat : PointStat.all()) {
            draftPoints.put(stat.id(), allocation.getInt(stat.id()));
        }
        draftChallenge = data.getString("challenge");
        draftSchools.clear();
        ListTag schools = data.getList("mainSchools", Tag.TAG_STRING);
        for (int i = 0; i < schools.size(); i++) {
            draftSchools.add(schools.getString(i));
        }
        draftReshape = false;
    }

    public void update(CompoundTag next) {
        boolean keepDraft = data.getLong("life") == next.getLong("life")
                && !next.getBoolean("locked");
        int prevPage = historyPage;
        long prevLife = data.getLong("life");
        data = next;
        historyPage = next.getInt("historyPage");
        if (historyPage != prevPage || prevLife != next.getLong("life")) {
            selectedHistoryIndex = -1;
        }
        if (!keepDraft) readDrafts();
        rebuild();
    }

    private boolean canConfigure() {
        return data.getInt("configurable") == 1;
    }

    private int pointPrice() {
        return data.contains("pointPrice") ? data.getInt("pointPrice") : ScrollRules.DEFAULT_POINT_PRICE;
    }

    private int maxOwnedPoints() {
        return data.contains("maxOwnedPoints") ? data.getInt("maxOwnedPoints") : ScrollRules.DEFAULT_MAX_OWNED_POINTS;
    }

    private int maxPerStat() {
        return data.contains("maxPerStat") ? data.getInt("maxPerStat") : ScrollRules.DEFAULT_MAX_PER_STAT;
    }

    private int maxAllocatable() {
        return PointRules.maxAllocatable(data.getInt("ownedPoints"), draftSignature);
    }

    private ScrollTheme currentTheme() {
        return ScrollTheme.byId(data.getString("scrollTheme"));
    }

    private void clampDraftPoints(int cap) {
        int perStat = maxPerStat();
        for (PointStat stat : PointStat.all()) {
            int cur = Math.max(0, draftPoints.getOrDefault(stat.id(), 0));
            if (cur > perStat) {
                draftPoints.put(stat.id(), perStat);
            }
        }
        int excess = Math.max(0, draftUsed() - Math.max(0, cap));
        List<PointStat> all = PointStat.all();
        for (int i = all.size() - 1; i >= 0 && excess > 0; i--) {
            String id = all.get(i).id();
            int cur = draftPoints.getOrDefault(id, 0);
            int drop = Math.min(cur, excess);
            if (drop > 0) {
                draftPoints.put(id, cur - drop);
                excess -= drop;
            }
        }
    }

    private void layout() {
        float fit = Math.min((float) width / W, (float) height / H);
        scale = fit >= 1 ? Math.max(1, (int) fit) : fit;
        left = Math.round((width - W * scale) / 2);
        top = Math.round((height - H * scale) / 2);
    }

    private int sx(int x) { return left + Math.round(x * scale); }
    private int sy(int y) { return top + Math.round(y * scale); }
    private int sw(int n) { return Math.max(1, Math.round(n * scale)); }

    private Button addButton(int x, int y, int w, int h, String label,
                             Consumer<Button> action, boolean active,
                             ScrollButton.Kind kind, boolean selected) {
        Button b = new ScrollButton(x, y, w, h, label, action, kind, selected);
        b.active = active;
        return addRenderableWidget(b);
    }

    private final class ScrollButton extends Button {
        private enum Kind { TOP_TAB, SIDE_TAG, SCROLL_BTN, GOLD_BTN, CHOICE_PILL }

        private final int vw;
        private final int vh;
        private final Kind kind;
        private final boolean selected;

        private ScrollButton(int vx, int vy, int vw, int vh, String label,
                             Consumer<Button> action, Kind kind, boolean selected) {
            super(sx(vx), sy(vy), sw(vw), sw(vh), Component.literal(label), action::accept, DEFAULT_NARRATION);
            this.vw = vw;
            this.vh = vh;
            this.kind = kind;
            this.selected = selected;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean hovered = active && (isHovered || isFocused());
            g.pose().pushPose();
            g.pose().translate(getX(), getY(), 0);
            g.pose().scale(scale, scale, 1);
            String label = getMessage().getString();
            switch (kind) {
                case TOP_TAB -> UIRenderer.drawTopScrollTab(g, font, 0, 0, vw, vh, label, selected, hovered);
                case SIDE_TAG -> UIRenderer.drawSideScrollTag(g, font, 0, 0, vw, vh, label, null, active, hovered);
                case SCROLL_BTN -> UIRenderer.drawScrollButton(g, font, 0, 0, vw, vh, label, false, active, hovered, selected);
                case GOLD_BTN -> UIRenderer.drawScrollButton(g, font, 0, 0, vw, vh, label, true, active, hovered, selected);
                case CHOICE_PILL -> {
                    UIRenderer.drawStatPill(g, 0, 0, vw, vh, selected, hovered);
                    int textColor = !active ? UIColors.GOLD_BTN_TEXT_DISABLED
                            : selected ? UIColors.INK_GREEN : UIColors.INK_DARK;
                    int textX = selected ? 10 : 8;
                    String clipped = UIRenderer.ellipsis(font, label, Math.max(0, vw - textX - 6));
                    g.drawString(font, clipped, textX, (vh - 8) / 2, textColor, false);
                }
            }
            g.pose().popPose();
        }
    }

    @Override
    protected void init() {
        rebuild();
    }

    private void rebuild() {
        layout();
        clearWidgets();
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            int tx = UIConstants.TAB_START_X + i * (UIConstants.TAB_W + UIConstants.TAB_GAP);
            addButton(tx, UIConstants.TAB_Y, UIConstants.TAB_W, UIConstants.TAB_H,
                    TABS[i], b -> {
                        tab = idx;
                        showSchools = false;
                        selectedHistoryIndex = -1;
                        rebuild();
                    }, true, ScrollButton.Kind.TOP_TAB, i == tab);
        }
        switch (tab) {
            case 0 -> buildLife();
            case 1 -> buildPast();
            case 2 -> buildLegacy();
            case 3 -> buildChallenge();
            case 4 -> buildMilestone();
            default -> { }
        }
        addButton(UIConstants.SIDE_TAG_X, 276, UIConstants.SIDE_TAG_W, 28,
                "关闭", b -> onClose(), true, ScrollButton.Kind.SIDE_TAG, false);
    }

    private void buildLife() {
        ListTag pending = data.getList("pendingItems", Tag.TAG_STRING);
        if (!pending.isEmpty()) {
            addButton(72, 260, 108, 19, "领取旧补给", b ->
                    PacketDistributor.sendToServer(new ActionPayload("claim_pending")),
                    true, ScrollButton.Kind.GOLD_BTN, false);
            addButton(72, 284, 108, 19, "刷新", b ->
                    PacketDistributor.sendToServer(new ActionPayload("refresh")),
                    true, ScrollButton.Kind.SCROLL_BTN, false);
        } else {
            addButton(72, 282, 108, 21, "刷新", b ->
                    PacketDistributor.sendToServer(new ActionPayload("refresh")),
                    true, ScrollButton.Kind.SCROLL_BTN, false);
        }
        addButton(376, 281, 164, 22, "查看传承", b -> {
            tab = 2;
            rebuild();
        }, true, ScrollButton.Kind.GOLD_BTN, false);
    }

    private void buildPast() {
        ListTag history = data.getList("history", Tag.TAG_COMPOUND);
        if (selectedHistoryIndex >= 0 && selectedHistoryIndex < history.size()) {
            addButton(416, 281, 124, 21, "返回前世列表", b -> {
                selectedHistoryIndex = -1;
                rebuild();
            }, true, ScrollButton.Kind.GOLD_BTN, false);
            return;
        }
        selectedHistoryIndex = -1;
        addButton(200, 281, 82, 21, "◀ 上一页", b -> {
            if (historyPage > 0) {
                historyPage--;
                selectedHistoryIndex = -1;
                PacketDistributor.sendToServer(new ActionPayload("history:" + historyPage));
            }
        }, historyPage > 0, ScrollButton.Kind.SCROLL_BTN, false);
        boolean more = (historyPage + 1) * 10 < data.getInt("historyTotal");
        addButton(330, 281, 82, 21, "下一页 ▶", b -> {
            historyPage++;
            selectedHistoryIndex = -1;
            PacketDistributor.sendToServer(new ActionPayload("history:" + historyPage));
        }, more, ScrollButton.Kind.SCROLL_BTN, false);
    }

    private int neededPicks() {
        int count = 0;
        Legacy sig = Legacies.get(draftSignature);
        if (sig != null) count += sig.schoolPicks();
        return count;
    }

    private int draftUsed() {
        return PointRules.used(draftPoints);
    }

    private void buildLegacy() {
        if (showSchools) {
            buildSchoolPicker();
            return;
        }
        List<Legacy> signatures = Legacies.signatures(data.getBoolean("libAvailable"));
        int totalSigPages = Math.max(1, (signatures.size() + 3) / 4);
        sigPage = Math.max(0, Math.min(sigPage, totalSigPages - 1));
        int sigFrom = sigPage * 4;
        for (int i = sigFrom; i < Math.min(sigFrom + 4, signatures.size()); i++) {
            Legacy legacy = signatures.get(i);
            int slot = i - sigFrom;
            int cardY = 73 + slot * 36;
            boolean picked = draftSignature.equals(legacy.id());
            String label = picked ? "已选"
                    : unlocked(legacy.id()) ? "选择" : legacy.cost() + "功绩";
            addButton(228, cardY + 7, 54, 19, label, b -> {
                draftSignature = draftSignature.equals(legacy.id()) ? "" : legacy.id();
                clampDraftPoints(maxAllocatable());
                if (draftSchools.size() > neededPicks()) draftSchools.clear();
                rebuild();
            }, canConfigure(), ScrollButton.Kind.SCROLL_BTN, picked);
        }
        if (totalSigPages > 1) {
            addButton(72, 217, 24, 16, "◀", b -> { sigPage--; rebuild(); },
                    sigPage > 0, ScrollButton.Kind.SCROLL_BTN, false);
            addButton(100, 217, 24, 16, "▶", b -> { sigPage++; rebuild(); },
                    sigPage + 1 < totalSigPages, ScrollButton.Kind.SCROLL_BTN, false);
        }

        if (data.getBoolean("canReshape")) {
            addButton(72, 255, 106, 19, "兵解重修", b -> {
                draftReshape = false;
                rebuild();
            }, canConfigure(), ScrollButton.Kind.SCROLL_BTN, !draftReshape);
            addButton(182, 255, 106, 19, "投胎重塑", b -> {
                draftReshape = true;
                rebuild();
            }, canConfigure(), ScrollButton.Kind.SCROLL_BTN, draftReshape);
        }

        int owned = data.getInt("ownedPoints");
        int maxAlloc = maxAllocatable();
        int maxPerStat = maxPerStat();
        int price = pointPrice();
        int maxOwned = maxOwnedPoints();
        boolean pointsEnabled = canConfigure() && maxAlloc > 0;
        List<PointStat> stats = PointStat.all();
        for (int i = 0; i < stats.size(); i++) {
            PointStat stat = stats.get(i);
            int rowY = 75 + i * 24;
            int allocated = draftPoints.getOrDefault(stat.id(), 0);
            addButton(474, rowY + 2, 18, 18, "−", b -> {
                int step = Screen.hasControlDown() ? 10 : Screen.hasShiftDown() ? 5 : 1;
                draftPoints.put(stat.id(), Math.max(0, draftPoints.getOrDefault(stat.id(), 0) - step));
                rebuild();
            }, pointsEnabled && allocated > 0, ScrollButton.Kind.SCROLL_BTN, false);
            addButton(516, rowY + 2, 18, 18, "+", b -> {
                int step = Screen.hasControlDown() ? 10 : Screen.hasShiftDown() ? 5 : 1;
                int cur = draftPoints.getOrDefault(stat.id(), 0);
                int room = Math.min(maxPerStat - cur, Math.max(0, maxAlloc - draftUsed()));
                int add = Math.max(0, Math.min(step, room));
                if (add > 0) {
                    draftPoints.put(stat.id(), cur + add);
                    rebuild();
                }
            }, pointsEnabled && allocated < maxPerStat && draftUsed() < maxAlloc,
                    ScrollButton.Kind.SCROLL_BTN, false);
        }

        addButton(312, 258, 104, 19, "购1点·" + price + "功", b ->
                PacketDistributor.sendToServer(new ActionPayload("buy_point:"
                        + data.getLong("life") + ":" + data.getInt("ownedPoints"))),
                canConfigure() && data.getInt("merit") >= price
                        && owned < maxOwned,
                ScrollButton.Kind.SCROLL_BTN, false);

        CompoundTag lastAlloc = data.getCompound("lastPointAllocation");
        addButton(420, 258, 64, 19, "沿用上世", b -> {
            applyLastPoints(lastAlloc);
            rebuild();
        }, pointsEnabled && !lastAlloc.isEmpty() && maxAlloc > 0, ScrollButton.Kind.SCROLL_BTN, false);

        addButton(488, 258, 52, 19, "清空", b -> {
            draftPoints.replaceAll((id, n) -> 0);
            rebuild();
        }, pointsEnabled && draftUsed() > 0, ScrollButton.Kind.SCROLL_BTN, false);

        int need = neededPicks();
        addButton(72, 282, 216, 21, "选择流派 " + draftSchools.size() + "/" + need,
                b -> { showSchools = true; rebuild(); },
                canConfigure() && need > 0, ScrollButton.Kind.SCROLL_BTN, false);

        boolean doReshape = draftReshape && data.getBoolean("canReshape");
        addButton(312, 282, 228, 21, doReshape ? "确认并投胎重塑" : "确认本世配置", b ->
                PacketDistributor.sendToServer(new ConfigSubmitPayload(
                        data.getLong("life"), draftSignature, draftChallenge,
                        new ArrayList<>(draftSchools), new LinkedHashMap<>(draftPoints), doReshape)),
                canConfigure(), ScrollButton.Kind.GOLD_BTN, false);
    }

    private void applyLastPoints(CompoundTag lastAlloc) {
        if (lastAlloc == null || lastAlloc.isEmpty()) return;
        int remaining = maxAllocatable();
        int maxPerStat = maxPerStat();
        draftPoints.replaceAll((id, n) -> 0);
        for (PointStat stat : PointStat.all()) {
            if (remaining <= 0) break;
            int want = Math.max(0, Math.min(maxPerStat, lastAlloc.getInt(stat.id())));
            int take = Math.min(want, remaining);
            draftPoints.put(stat.id(), take);
            remaining -= take;
        }
    }

    private void buildSchoolPicker() {
        List<Schools.School> all = Schools.all();
        int from = schoolPage * 12;
        for (int i = from; i < Math.min(from + 12, all.size()); i++) {
            Schools.School school = all.get(i);
            int local = i - from;
            int x = local < 6 ? 76 : 312;
            int y = 80 + (local % 6) * 31;
            boolean picked = draftSchools.contains(school.id());
            addButton(x, y, 224, 26, school.name(), b -> {
                if (!draftSchools.remove(school.id()) && draftSchools.size() < neededPicks()) {
                    draftSchools.add(school.id());
                }
                rebuild();
            }, canConfigure(), ScrollButton.Kind.CHOICE_PILL, picked);
        }
        addButton(76, 281, 88, 21, "◀ 上一组", b -> { schoolPage--; rebuild(); },
                schoolPage > 0, ScrollButton.Kind.SCROLL_BTN, false);
        addButton(248, 281, 88, 21, "下一组 ▶", b -> { schoolPage++; rebuild(); },
                from + 12 < all.size(), ScrollButton.Kind.SCROLL_BTN, false);
        addButton(412, 281, 124, 21, "返回传承", b -> { showSchools = false; rebuild(); },
                true, ScrollButton.Kind.GOLD_BTN, false);
    }

    private void buildChallenge() {
        if (data.getLong("life") < 2) return;
        List<Challenge> all = Challenges.available(data.getBoolean("libAvailable"));
        int totalPages = Math.max(1, (all.size() + 5) / 6);
        challengePage = Math.max(0, Math.min(challengePage, totalPages - 1));
        int from = challengePage * 6;
        for (int i = from; i < Math.min(from + 6, all.size()); i++) {
            Challenge challenge = all.get(i);
            int local = i - from;
            int cardX = local < 3 ? 74 : 312;
            int cardY = 80 + (local % 3) * 64;
            boolean picked = draftChallenge.equals(challenge.id());
            addButton(cardX + 162, cardY + 33, 56, 19,
                    picked ? "已选" : "选择",
                    b -> {
                        draftChallenge = draftChallenge.equals(challenge.id()) ? "" : challenge.id();
                        rebuild();
                    }, canConfigure(), ScrollButton.Kind.SCROLL_BTN, picked);
        }
        if (totalPages > 1) {
            addButton(74, 281, 24, 21, "◀", b -> { challengePage--; rebuild(); },
                    challengePage > 0, ScrollButton.Kind.SCROLL_BTN, false);
            addButton(132, 281, 24, 21, "▶", b -> { challengePage++; rebuild(); },
                    challengePage + 1 < totalPages, ScrollButton.Kind.SCROLL_BTN, false);
        }
        boolean doReshape = draftReshape && data.getBoolean("canReshape");
        addButton(312, 281, 226, 21, doReshape ? "确认并投胎重塑" : "确认本世配置", b ->
                PacketDistributor.sendToServer(new ConfigSubmitPayload(
                        data.getLong("life"), draftSignature, draftChallenge,
                        new ArrayList<>(draftSchools), new LinkedHashMap<>(draftPoints), doReshape)),
                canConfigure(), ScrollButton.Kind.GOLD_BTN, false);
    }

    /** 里程页：卷轴皮肤切换 + 三界联动状态 + 功绩换天赋点。 */
    private void buildMilestone() {
        int lives = data.getInt("effectiveLives");
        ScrollTheme current = currentTheme();
        ScrollTheme[] themes = ScrollTheme.values();
        for (int i = 0; i < themes.length; i++) {
            ScrollTheme theme = themes[i];
            int y = 104 + i * 32;
            boolean isCurrent = current == theme;
            boolean themeUnlocked = theme.requiredLives() <= 0
                    || lives >= theme.requiredLives()
                    || unlocked(theme.milestoneKey());
            String btnLabel = isCurrent ? "使用中" : themeUnlocked ? "启用" : "未锁";
            addButton(234, y + 5, 48, 19, btnLabel, b -> {
                b.active = false;
                PacketDistributor.sendToServer(new ActionPayload("theme:" + theme.id()));
            }, !isCurrent && themeUnlocked, ScrollButton.Kind.SCROLL_BTN, isCurrent);
        }

        if (!data.getBoolean("linkAvailable") || !data.getBoolean("tianfuAvailable")) {
            return;
        }
        int cost = data.getInt("tianfuPointCost");
        boolean affordable = data.getInt("merit") >= cost;
        addButton(320, 276, 212, 20, "以 " + cost + " 功绩换 1 天赋点", b -> {
            b.active = false;
            PacketDistributor.sendToServer(new ActionPayload("tianfu_point"));
        }, affordable, ScrollButton.Kind.GOLD_BTN, false);
    }

    private void line(GuiGraphics g, String value, int x, int y, int color) {
        g.drawString(font, value, x, y, color, false);
    }

    private String ellipsis(String value, int maxWidth) {
        return UIRenderer.ellipsis(font, value, maxWidth);
    }

    private void drawFrame(GuiGraphics g) {
        ScrollTheme theme = UIRenderer.theme();
        UIRenderer.drawMainScroll(g,
                UIConstants.SCROLL_BODY_X,
                UIConstants.SCROLL_TOP_BAR_Y,
                UIConstants.SCROLL_BODY_W,
                UIConstants.SCROLL_INNER_H);

        UIRenderer.drawSideScrollTag(g, font,
                UIConstants.SIDE_TAG_X, 56, UIConstants.SIDE_TAG_W, 34,
                "百世书", theme.tabScrollText(),
                "第" + data.getLong("life") + "世", theme.tabScrollTextHover(),
                false);
        UIRenderer.drawSideScrollTag(g, font,
                UIConstants.SIDE_TAG_X, 100, UIConstants.SIDE_TAG_W, 34,
                "功绩", theme.tabScrollText(),
                String.valueOf(data.getInt("merit")), theme.rollerHighlight(),
                false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        UIRenderer.setTheme(currentTheme());
        layout();
        hoverTooltips.clear();
        historyHits.clear();
        g.fill(0, 0, width, height, UIColors.OVERLAY);

        float virtualMouseX = (mouseX - left) / scale;
        float virtualMouseY = (mouseY - top) / scale;

        g.pose().pushPose();
        g.pose().translate(left, top, 0);
        g.pose().scale(scale, scale, 1);
        drawFrame(g);
        switch (tab) {
            case 0 -> drawLife(g, virtualMouseX, virtualMouseY);
            case 1 -> drawPast(g, virtualMouseX, virtualMouseY);
            case 2 -> drawLegacy(g, virtualMouseX, virtualMouseY);
            case 3 -> drawChallenge(g, virtualMouseX, virtualMouseY);
            default -> drawMilestone(g, virtualMouseX, virtualMouseY);
        }
        g.pose().popPose();

        super.render(g, mouseX, mouseY, partialTick);

        for (TooltipRegion region : hoverTooltips) {
            if (virtualMouseX >= region.x() && virtualMouseX < region.x() + region.w()
                    && virtualMouseY >= region.y() && virtualMouseY < region.y() + region.h()) {
                g.renderComponentTooltip(font, region.lines(), mouseX, mouseY);
                break;
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0 && tab == 1 && selectedHistoryIndex < 0) {
            double vx = (mouseX - left) / scale;
            double vy = (mouseY - top) / scale;
            for (HistoryHit hit : historyHits) {
                if (vx >= hit.x() && vx < hit.x() + hit.w()
                        && vy >= hit.y() && vy < hit.y() + hit.h()) {
                    selectedHistoryIndex = hit.historyIndex();
                    rebuild();
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 保留半透明背景遮罩而不触发原版高斯模糊
    }

    private void drawLife(GuiGraphics g, float virtualMouseX, float virtualMouseY) {
        // === 左回纹内框：世数、角色模型、名号与刷新 ===
        UIRenderer.drawOrnateFrame(g, 64, 55, 124, 256);

        UIRenderer.drawStatPill(g, 72, 63, 108, 18, false, false);
        UIRenderer.drawCenteredText(g, font, "第 " + data.getLong("life") + " 世", 126, 68, UIColors.INK_DARK, false);

        UIRenderer.drawMiniArrow(g, 74, 146, false, UIRenderer.theme().ornamentGold());
        UIRenderer.drawMiniArrow(g, 175, 146, true, UIRenderer.theme().ornamentGold());

        if (minecraft != null && minecraft.player != null) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(
                    g, 74, 87, 178, 209, 42, 0, virtualMouseX, virtualMouseY, minecraft.player);
        }

        CompoundTag curBio = data.getCompound("currentBio");
        String charTitle = curBio.getString("charTitle");
        String playerName = minecraft != null && minecraft.player != null
                ? minecraft.player.getName().getString() : "无名";
        String displayTitle = !charTitle.isEmpty() ? charTitle : playerName;

        UIRenderer.drawStatPill(g, 72, 214, 108, 18, false, false);
        UIRenderer.drawCenteredText(g, font, ellipsis(displayTitle, 96), 126, 219, UIColors.INK_DARK, false);
        if (data.getBoolean("libAvailable")) {
            hoverTooltips.add(new TooltipRegion(72, 214, 108, 18, buildBioTooltipLines(curBio, displayTitle)));
        }

        UIRenderer.drawStatPill(g, 72, 236, 108, 18, false, false);
        boolean locked = data.getBoolean("locked");
        UIRenderer.drawCenteredText(g, font, locked ? "本世已锁定" : "本世待确认",
                126, 241, locked ? UIColors.INK_GREEN : UIColors.INK_GOLD, false);

        if (data.getList("pendingItems", Tag.TAG_STRING).isEmpty()
                && !data.getString("pendingStatus").isEmpty()) {
            line(g, ellipsis("结算：" + data.getString("pendingStatus"), 108), 72, 264, UIColors.INK_CRIMSON);
        }

        // === 右回纹内框：双列宣纸属性条 + 挑战进度 + 七项加点 ===
        UIRenderer.drawOrnateFrame(g, 196, 55, 352, 256);

        // 上半区左列
        UIRenderer.drawStatPill(g, 204, 63, 164, 18, false, false);
        line(g, ellipsis("境界：" + data.getInt("bestZhuan") + " 转 · 阶位 " + data.getInt("bestRank"), 148),
                212, 68, UIColors.INK_CYAN);

        UIRenderer.drawStatPill(g, 204, 84, 164, 18, false, false);
        ListTag schools = data.getList("mainSchools", Tag.TAG_STRING);
        StringBuilder schoolJoin = new StringBuilder();
        for (int i = 0; i < schools.size(); i++) {
            if (!schoolJoin.isEmpty()) schoolJoin.append("、");
            schoolJoin.append(Schools.nameOf(schools.getString(i)));
        }
        String schoolText = schoolJoin.isEmpty() ? "尚未选择" : schoolJoin.toString();
        line(g, ellipsis("主修：" + schoolText, 148), 212, 89,
                schoolJoin.isEmpty() ? UIColors.INK_MUTED : UIColors.INK_GREEN);

        CompoundTag gain = data.getCompound("lifeGain");
        String lead = "";
        double best = 0;
        for (String id : gain.getAllKeys()) {
            double value = gain.getDouble(id);
            if (value > best) { best = value; lead = id; }
        }
        UIRenderer.drawStatPill(g, 204, 105, 164, 18, false, false);
        line(g, lead.isEmpty() ? "成长：尚无记录"
                        : ellipsis("成长：" + Schools.nameOf(lead) + " +" + Math.round(best), 148),
                212, 110, lead.isEmpty() ? UIColors.INK_MUTED : UIColors.INK_GOLD);

        int estTotal = data.getInt("estMeritTotal");
        boolean estHovered = virtualMouseX >= 204 && virtualMouseX < 368
                && virtualMouseY >= 126 && virtualMouseY < 144;
        UIRenderer.drawStatPill(g, 204, 126, 164, 18, false, estHovered);
        line(g, "预估功绩：+" + estTotal, 212, 131,
                estTotal > 0 ? UIColors.INK_GOLD : UIColors.INK_MUTED);
        hoverTooltips.add(new TooltipRegion(204, 126, 164, 18, buildEstMeritTooltip(estTotal)));

        // 上半区右列
        Legacy sig = Legacies.get(data.getString("signature"));
        String benefit = "无增益";
        String price = "未配置";
        if (sig != null) {
            benefit = sig.summary();
            price = "确认后锁定";
            if (Legacies.ZHUANXIU.equals(sig.id())) {
                benefit = "主修成长 +30%";
                price = "余流派 -30%";
            } else if (Legacies.SANDAO.equals(sig.id())) {
                benefit = "三道成长 +15%";
                price = "余流派 -20%";
            } else if (Legacies.KUXIU.equals(sig.id())) {
                benefit = "全流派 +20%";
                price = "禁用属性点";
            } else if (Legacies.NIMING.equals(sig.id())) {
                benefit = "挑战功绩 +50%";
                price = "普通受伤 +15%";
            } else if (Legacies.CANYI.equals(sig.id())) {
                String cs = data.getString("canyiSchool");
                benefit = !cs.isEmpty()
                        ? "承" + Schools.nameOf(cs) + "+" + Math.round(data.getDouble("canyiBonus"))
                        : "继承上世最高流派";
                price = "配点折半 · 他派-25%";
            } else if (Legacies.GUYIN.equals(sig.id())) {
                if (data.getBoolean("guyinBroken")) {
                    benefit = "散修加成已失效";
                    price = "已入宗门/家族";
                } else {
                    benefit = "全流派/挑战 +25%";
                    price = "入宗门/家族即失效";
                }
            } else if (Legacies.MINGWANG.equals(sig.id())) {
                int bonus = data.contains("mingWangFameBonus")
                        ? data.getInt("mingWangFameBonus") : ScrollRules.DEFAULT_MINGWANG_FAME_BONUS;
                benefit = "开局名声 +" + bonus;
                price = "全流派成长 -10%";
            } else if (Legacies.YUCAI.equals(sig.id())) {
                int ys = data.contains("yuCaiYuanShi")
                        ? data.getInt("yuCaiYuanShi") : ScrollRules.DEFAULT_YUCAI_YUANSHI;
                benefit = "开局元石 +" + ys;
                price = "全流派成长 -10%";
            }
        }

        UIRenderer.drawStatPill(g, 376, 63, 164, 18, false, false);
        line(g, ellipsis("传承：" + (sig == null ? "尚未选定" : sig.name()), 148),
                384, 68, sig == null ? UIColors.INK_MUTED : UIColors.INK_PURPLE);

        UIRenderer.drawStatPill(g, 376, 84, 164, 18, false, false);
        line(g, ellipsis("增益：" + benefit, 148),
                384, 89, sig == null ? UIColors.INK_MUTED : UIColors.INK_GREEN);

        UIRenderer.drawStatPill(g, 376, 105, 164, 18, false, false);
        line(g, ellipsis("代价：" + price, 148),
                384, 110, sig == null ? UIColors.INK_MUTED : UIColors.INK_CRIMSON);

        if (data.getBoolean("libAvailable")) {
            boolean bioHover = virtualMouseX >= 376 && virtualMouseX < 540
                    && virtualMouseY >= 126 && virtualMouseY < 144;
            UIRenderer.drawStatPill(g, 376, 126, 164, 18, false, bioHover);
            String fName = curBio.getString("factionName");
            String fRank = curBio.getString("factionRank");
            if (!fName.isEmpty()) {
                String label = fRank.isEmpty() ? fName : fName + "·" + fRank;
                line(g, ellipsis("势力：" + label, 148), 384, 131, UIColors.INK_BLUE);
            } else {
                String dom = curBio.getString("birthDomain");
                String orig = curBio.getString("origin");
                String originText = !dom.isEmpty() && !orig.isEmpty() ? dom + "·" + orig
                        : !dom.isEmpty() ? dom : !orig.isEmpty() ? orig : "尚未建档";
                line(g, ellipsis("出身：" + originText, 148), 384, 131,
                        "尚未建档".equals(originText) ? UIColors.INK_MUTED : UIColors.INK_DARK);
            }
            hoverTooltips.add(new TooltipRegion(376, 126, 164, 18, buildBioTooltipLines(curBio, displayTitle)));
        } else {
            UIRenderer.drawStatPill(g, 376, 126, 164, 18, false, false);
            line(g, "历世：有效 " + data.getInt("effectiveLives") + " 世", 384, 131, UIColors.INK_GOLD);
        }

        // 中部：挑战进度条
        UIRenderer.drawStatPill(g, 204, 149, 336, 38, false, false);
        String challengeId = data.getString("challenge");
        Challenge challenge = Challenges.get(challengeId);
        line(g, ellipsis("挑战：" + (challenge == null ? "未选择" : challenge.name()), 190),
                212, 156, UIColors.INK_DARK);
        double ratio = 0.0;
        if (challenge != null) {
            int target = data.getInt("challengeTarget");
            int progress = data.getInt("challengeProgress");
            boolean done = data.getBoolean("challengeDone");
            ratio = target > 0 ? Math.min((double) progress / target, 1.0) : 0.0;
            String progText = progress + " / " + target + (done ? " · 已完成" : "");
            line(g, progText, 532 - font.width(progText), 156,
                    done ? UIColors.INK_GREEN : UIColors.INK_MUTED);
        }
        UIRenderer.drawProgressBar(g, 212, 171, 320, 9, ratio);

        // 下半区：七项属性加点迷你宣纸条 + 第 8 格汇总
        CompoundTag allocation = data.getCompound("pointAllocation");
        List<PointStat> stats = PointStat.all();
        int totalAllocated = 0;
        for (int i = 0; i < stats.size(); i++) {
            PointStat stat = stats.get(i);
            int count = allocation.getInt(stat.id());
            totalAllocated += count;
            int px = i < 4 ? 204 : 376;
            int py = 193 + (i % 4) * 20;
            UIRenderer.drawStatPill(g, px, py, 164, 17, false, false);
            line(g, stat.name() + "：" + count + " 点", px + 8, py + 5,
                    count > 0 ? UIColors.statColor(stat.id()) : UIColors.INK_MUTED);
        }

        UIRenderer.drawStatPill(g, 376, 253, 164, 17, false, false);
        if (!data.getList("basics", Tag.TAG_STRING).isEmpty()) {
            line(g, "旧版基础效果本世生效", 384, 258, UIColors.INK_GOLD);
        } else {
            line(g, "已配属性：总计 " + totalAllocated + " 点", 384, 258,
                    totalAllocated > 0 ? UIColors.INK_DARK : UIColors.INK_MUTED);
        }

        String footerNote = data.getLong("life") < 2
                ? "有效 " + data.getInt("effectiveLives") + " 世 · 首世只作记录"
                : locked ? "有效 " + data.getInt("effectiveLives") + " 世 · 本世已锁定"
                : "有效 " + data.getInt("effectiveLives") + " 世 · 前往「传承」配置";
        line(g, ellipsis(footerNote, 164), 206, 287, UIColors.INK_MUTED);
    }

    private List<Component> buildEstMeritTooltip(int estTotal) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("此刻转世预估功绩：+" + estTotal).withStyle(ChatFormatting.GOLD));
        ListTag detail = data.getList("estMeritDetail", Tag.TAG_COMPOUND);
        if (detail.isEmpty()) {
            lines.add(Component.literal("尚无本世结算功绩（修为突破一转或流派新增达 500 起算）")
                    .withStyle(ChatFormatting.GRAY));
        } else {
            for (int i = 0; i < detail.size(); i++) {
                CompoundTag row = detail.getCompound(i);
                lines.add(Component.literal("• " + row.getString("k") + "：+" + row.getInt("v"))
                        .withStyle(ChatFormatting.YELLOW));
            }
        }
        return lines;
    }

    private List<Component> buildBioTooltipLines(CompoundTag bio, String title) {
        List<Component> lines = new ArrayList<>();
        String gender = bio.getString("gender");
        String header = title + (gender.isEmpty() ? "" : "（" + gender + "）");
        lines.add(Component.literal(header).withStyle(ChatFormatting.GOLD));

        String dom = bio.getString("birthDomain");
        String orig = bio.getString("origin");
        if (!dom.isEmpty() || !orig.isEmpty()) {
            lines.add(Component.literal("出身：" + (!dom.isEmpty() && !orig.isEmpty() ? dom + " · " + orig : dom + orig))
                    .withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(Component.literal("尚未在五域建档").withStyle(ChatFormatting.GRAY));
        }

        String fName = bio.getString("factionName");
        String fRank = bio.getString("factionRank");
        if (!fName.isEmpty()) {
            lines.add(Component.literal("势力：" + fName + (fRank.isEmpty() ? "" : " · " + fRank))
                    .withStyle(ChatFormatting.AQUA));
        }
        lines.add(Component.literal("名声 " + bio.getInt("fame") + " · 道德 " + bio.getInt("morality"))
                .withStyle(ChatFormatting.GREEN));
        lines.add(Component.literal("人脉：道侣 " + bio.getInt("companionCount")
                        + " · 结义 " + bio.getInt("swornCount")
                        + " · 挚交 " + bio.getInt("friendCount")
                        + " · 血仇 " + bio.getInt("enemyCount"))
                .withStyle(ChatFormatting.GRAY));
        return lines;
    }

    private void drawPast(GuiGraphics g, float virtualMouseX, float virtualMouseY) {
        UIRenderer.drawOrnateFrame(g, 64, 55, 484, 256);

        ListTag history = data.getList("history", Tag.TAG_COMPOUND);
        if (selectedHistoryIndex >= 0 && selectedHistoryIndex < history.size()) {
            drawPastDetail(g, history.getCompound(selectedHistoryIndex));
            return;
        }

        line(g, "前 世 纪 录", 74, 62, UIColors.INK_DARK);
        String summary = "共 " + data.getInt("historyTotal") + " 世 · 点击卡片展开传记 · 第 " + (historyPage + 1) + " 页";
        line(g, summary, 538 - font.width(summary), 62, UIColors.INK_MUTED);
        UIRenderer.drawDivider(g, 72, 74, 540);

        if (history.isEmpty()) {
            UIRenderer.drawStatPill(g, 196, 152, 220, 36, false, false);
            UIRenderer.drawCenteredText(g, font, "本页暂无前世记录", 306, 166, UIColors.INK_MUTED, false);
        } else {
            int row = 0;
            for (int i = history.size() - 1; i >= 0; i--) {
                CompoundTag record = history.getCompound(i);
                int x = row < 5 ? 72 : 310;
                int y = 78 + (row % 5) * 39;
                boolean hovered = virtualMouseX >= x && virtualMouseX < x + 230
                        && virtualMouseY >= y && virtualMouseY < y + 36;
                historyHits.add(new HistoryHit(x, y, 230, 36, i));

                UIRenderer.drawStatPill(g, x, y, 230, 36, false, hovered);

                CompoundTag bio = record.getCompound("bio");
                String bioTitle = bio.getString("charTitle");
                String head = "第" + record.getLong("life") + "世" + (bioTitle.isEmpty() ? "" : "·" + bioTitle);
                line(g, ellipsis(head, 110), x + 8, y + 5, UIColors.INK_DARK);
                line(g, record.getInt("zhuan") + "转", x + 124, y + 5, UIColors.INK_CYAN);
                String meritStr = "功绩 +" + record.getInt("meritTotal");
                line(g, meritStr, x + 222 - font.width(meritStr), y + 5, UIColors.INK_GOLD);

                String epitaph = record.getString("epitaph");
                if (epitaph.isEmpty()) epitaph = record.getString("reason");
                line(g, ellipsis(epitaph, 214), x + 8, y + 15, UIColors.INK_MUTED);

                String allocLine = formatPointSummary(record.getCompound("pointAllocation"));
                if (!allocLine.isEmpty()) {
                    line(g, ellipsis("加点：" + allocLine, 214), x + 8, y + 25, UIColors.INK_GREEN);
                } else if (!record.getString("basics").isEmpty()) {
                    line(g, "旧版基础传承", x + 8, y + 25, UIColors.INK_MUTED);
                } else {
                    line(g, ellipsis("结世：" + record.getString("reason"), 214), x + 8, y + 25, UIColors.INK_MUTED);
                }

                if (hovered) {
                    hoverTooltips.add(new TooltipRegion(x, y, 230, 36, List.of(
                            Component.literal("第 " + record.getLong("life") + " 世前世传记").withStyle(ChatFormatting.GOLD),
                            Component.literal(epitaph).withStyle(ChatFormatting.YELLOW),
                            Component.literal("点击卡片查看完整生平与功绩账单").withStyle(ChatFormatting.GRAY)
                    )));
                }
                row++;
            }
        }

        int total = data.getInt("historyTotal");
        int totalPages = Math.max(1, (total + 9) / 10);
        UIRenderer.drawStatPill(g, 288, 281, 36, 21, false, false);
        UIRenderer.drawCenteredText(g, font, (historyPage + 1) + "/" + totalPages,
                306, 287, UIColors.INK_DARK, false);
    }

    private void drawPastDetail(GuiGraphics g, CompoundTag rec) {
        long life = rec.getLong("life");
        String reason = rec.getString("reason");
        int meritTotal = rec.getInt("meritTotal");

        line(g, "第 " + life + " 世 · 传 记 详 录", 74, 62, UIColors.INK_DARK);
        String topRight = reason + " · 共 +" + meritTotal + " 功绩";
        line(g, topRight, 538 - font.width(topRight), 62, UIColors.INK_GOLD);
        UIRenderer.drawDivider(g, 72, 74, 540);

        // 顶部结世评语通栏
        String epitaph = rec.getString("epitaph");
        if (epitaph.isEmpty()) epitaph = reason;
        UIRenderer.drawStatPill(g, 72, 78, 468, 22, true, false);
        UIRenderer.drawCenteredText(g, font, ellipsis(epitaph, 444), 306, 85, UIColors.INK_DARK, false);

        // 左列：完整生平与修行
        UIRenderer.drawStatPill(g, 72, 106, 260, 170, false, false);
        CompoundTag bio = rec.getCompound("bio");
        boolean hasBio = !bio.isEmpty() && (!bio.getString("charTitle").isEmpty()
                || !bio.getString("factionName").isEmpty()
                || !bio.getString("birthDomain").isEmpty());

        int ly = 113;
        if (hasBio) {
            String title = bio.getString("charTitle").isEmpty() ? "无名" : bio.getString("charTitle");
            String gender = bio.getString("gender");
            line(g, ellipsis("名号：" + title + (gender.isEmpty() ? "" : "（" + gender + "）"), 244),
                    80, ly, UIColors.INK_DARK);
            ly += 15;

            String dom = bio.getString("birthDomain");
            String orig = bio.getString("origin");
            String originStr = !dom.isEmpty() && !orig.isEmpty() ? dom + " · " + orig : dom + orig;
            line(g, ellipsis("出身：" + (originStr.isEmpty() ? "未载" : originStr), 244),
                    80, ly, UIColors.INK_MUTED);
            ly += 15;

            String fName = bio.getString("factionName");
            String fRank = bio.getString("factionRank");
            String factionStr = fName.isEmpty() ? "散修无籍" : fName + (fRank.isEmpty() ? "" : " · " + fRank);
            line(g, ellipsis("势力：" + factionStr, 244), 80, ly,
                    fName.isEmpty() ? UIColors.INK_MUTED : UIColors.INK_BLUE);
            ly += 15;

            line(g, ellipsis("修为：" + rec.getInt("zhuan") + "转" + rec.getInt("rank") + "阶 · 名声 "
                            + bio.getInt("fame") + " · 道德 " + bio.getInt("morality"), 244),
                    80, ly, UIColors.INK_CYAN);
            ly += 15;

            line(g, ellipsis("因果：道侣" + bio.getInt("companionCount")
                            + " 结义" + bio.getInt("swornCount")
                            + " 挚交" + bio.getInt("friendCount")
                            + " 血仇" + bio.getInt("enemyCount"), 244),
                    80, ly, UIColors.INK_MUTED);
            ly += 17;
        } else {
            line(g, "修为：" + rec.getInt("zhuan") + " 转 · 阶位 " + rec.getInt("rank"),
                    80, ly, UIColors.INK_CYAN);
            ly += 16;
            line(g, "结世原因：" + reason, 80, ly, UIColors.INK_MUTED);
            ly += 18;
        }

        Legacy sig = Legacies.get(rec.getString("signature"));
        Challenge ch = Challenges.get(rec.getString("challenge"));
        String sigName = sig == null ? "无" : sig.name();
        String chName = ch == null ? "无" : ch.name() + (rec.getBoolean("challengeDone") ? "(成)" : "(未)");
        line(g, ellipsis("传承：" + sigName + " ｜ 挑战：" + chName, 244), 80, ly, UIColors.INK_PURPLE);
        ly += 16;

        String topSchools = formatTopSchools(rec.getCompound("gain"));
        line(g, ellipsis("流派：" + (topSchools.isEmpty() ? "无明显成长" : topSchools), 244),
                80, ly, UIColors.INK_GREEN);
        ly += 16;

        String alloc = formatPointSummary(rec.getCompound("pointAllocation"));
        if (!alloc.isEmpty()) {
            line(g, ellipsis("加点：" + alloc, 244), 80, ly, UIColors.INK_DARK);
        } else if (!rec.getString("basics").isEmpty()) {
            line(g, ellipsis("旧版传承：" + rec.getString("basics"), 244), 80, ly, UIColors.INK_MUTED);
        } else {
            line(g, "加点：未分配", 80, ly, UIColors.INK_MUTED);
        }

        // 右列：功绩逐项账单
        UIRenderer.drawStatPill(g, 340, 106, 200, 170, false, false);
        line(g, "功 绩 账 单", 350, 113, UIColors.INK_DARK);
        String totalLabel = "+" + meritTotal;
        line(g, totalLabel, 530 - font.width(totalLabel), 113, UIColors.INK_GOLD);
        UIRenderer.drawDivider(g, 348, 125, 532);

        List<Map.Entry<String, Integer>> rows = new ArrayList<>();
        ListTag meritList = rec.getList("meritList", Tag.TAG_COMPOUND);
        if (!meritList.isEmpty()) {
            for (int i = 0; i < meritList.size(); i++) {
                CompoundTag item = meritList.getCompound(i);
                rows.add(Map.entry(item.getString("k"), item.getInt("v")));
            }
        } else {
            CompoundTag meritMap = rec.getCompound("merit");
            for (String k : meritMap.getAllKeys()) {
                rows.add(Map.entry(k, meritMap.getInt(k)));
            }
        }

        if (rows.isEmpty()) {
            line(g, "本世未结算功绩", 350, 134, UIColors.INK_MUTED);
        } else {
            int my = 131;
            int shown = 0;
            for (Map.Entry<String, Integer> e : rows) {
                if (shown >= 9) {
                    line(g, "… 另有 " + (rows.size() - shown) + " 项", 350, my, UIColors.INK_MUTED);
                    break;
                }
                line(g, ellipsis(e.getKey(), 138), 350, my, UIColors.INK_DARK);
                String vStr = "+" + e.getValue();
                line(g, vStr, 530 - font.width(vStr), my, UIColors.INK_GOLD);
                my += 15;
                shown++;
            }
        }

        line(g, "前世因果已定格于百世书", 74, 287, UIColors.INK_MUTED);
    }

    private String formatPointSummary(CompoundTag points) {
        if (points == null || points.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (PointStat stat : PointStat.all()) {
            int count = points.getInt(stat.id());
            if (count > 0) {
                if (!sb.isEmpty()) sb.append("、");
                sb.append(stat.name()).append(count);
            }
        }
        return sb.toString();
    }

    private String formatTopSchools(CompoundTag gain) {
        if (gain == null || gain.isEmpty()) return "";
        List<Map.Entry<String, Double>> list = new ArrayList<>();
        for (String k : gain.getAllKeys()) {
            double v = gain.getDouble(k);
            if (v > 0) list.add(Map.entry(k, v));
        }
        list.sort(Comparator.comparingDouble((Map.Entry<String, Double> e) -> e.getValue()).reversed());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(3, list.size()); i++) {
            if (!sb.isEmpty()) sb.append("、");
            sb.append(Schools.nameOf(list.get(i).getKey())).append("+").append(Math.round(list.get(i).getValue()));
        }
        return sb.toString();
    }

    private void drawLegacy(GuiGraphics g, float virtualMouseX, float virtualMouseY) {
        if (showSchools) {
            UIRenderer.drawOrnateFrame(g, 64, 55, 484, 256);
            line(g, "选 择 主 修 流 派", 76, 62, UIColors.INK_DARK);
            String hint = "已选 " + draftSchools.size() + "/" + neededPicks() + " · 点击可取消";
            line(g, hint, 536 - font.width(hint), 62, UIColors.INK_MUTED);
            UIRenderer.drawDivider(g, 74, 74, 538);

            int totalGroups = Math.max(1, (Schools.all().size() + 11) / 12);
            UIRenderer.drawStatPill(g, 172, 281, 68, 21, false, false);
            UIRenderer.drawCenteredText(g, font, "第 " + (schoolPage + 1) + "/" + totalGroups + " 组",
                    206, 287, UIColors.INK_DARK, false);
            return;
        }

        // === 左回纹内框：特色传承 + 轮回抉择 + 流派入口 ===
        UIRenderer.drawOrnateFrame(g, 64, 55, 232, 256);
        line(g, "特 色 传 承", 74, 61, UIColors.INK_DARK);
        String sigCount = "已选 " + (draftSignature.isEmpty() ? "0" : "1") + "/1";
        line(g, sigCount, 286 - font.width(sigCount), 61, UIColors.INK_MUTED);

        List<Legacy> signatures = Legacies.signatures(data.getBoolean("libAvailable"));
        int totalSigPages = Math.max(1, (signatures.size() + 3) / 4);
        int curSigPage = Math.max(0, Math.min(sigPage, totalSigPages - 1));
        int sigFrom = curSigPage * 4;
        for (int i = sigFrom; i < Math.min(sigFrom + 4, signatures.size()); i++) {
            Legacy legacy = signatures.get(i);
            int slot = i - sigFrom;
            int cardY = 73 + slot * 36;
            boolean selected = draftSignature.equals(legacy.id());
            boolean hovered = virtualMouseX >= 72 && virtualMouseX < 288
                    && virtualMouseY >= cardY && virtualMouseY < cardY + 33;

            UIRenderer.drawStatPill(g, 72, cardY, 216, 33, selected, hovered);
            line(g, legacy.name(), 81, cardY + 4, selected ? UIColors.INK_PURPLE : UIColors.INK_DARK);
            String stateTag = unlocked(legacy.id()) ? "已解锁" : "需" + legacy.cost() + "功绩";
            line(g, stateTag, 224 - font.width(stateTag), cardY + 4,
                    unlocked(legacy.id()) ? UIColors.INK_GREEN : UIColors.INK_GOLD);
            line(g, ellipsis(legacy.summary(), 142), 81, cardY + 17,
                    selected ? UIColors.INK_DARK : UIColors.INK_MUTED);

            List<Component> tip = new ArrayList<>();
            tip.add(Component.literal(legacy.name()).withStyle(ChatFormatting.GOLD));
            tip.add(Component.literal(legacy.effect()).withStyle(ChatFormatting.GRAY));
            if (Legacies.CANYI.equals(legacy.id())) {
                String pSchool = data.getString("canYiPreviewSchool");
                double pAmt = data.getDouble("canYiPreviewAmount");
                tip.add(!pSchool.isEmpty() && pAmt > 0
                        ? Component.literal("上一世可承继：" + Schools.nameOf(pSchool) + " +" + Math.round(pAmt))
                                .withStyle(ChatFormatting.GREEN)
                        : Component.literal("尚无上一世流派新增记录，本次继承量为 0。")
                                .withStyle(ChatFormatting.YELLOW));
            } else if (Legacies.MINGWANG.equals(legacy.id())) {
                int bonus = data.contains("mingWangFameBonus")
                        ? data.getInt("mingWangFameBonus") : ScrollRules.DEFAULT_MINGWANG_FAME_BONUS;
                tip.add(Component.literal("当前服务器配置：开局名声 +" + bonus).withStyle(ChatFormatting.GREEN));
            } else if (Legacies.YUCAI.equals(legacy.id())) {
                int ys = data.contains("yuCaiYuanShi")
                        ? data.getInt("yuCaiYuanShi") : ScrollRules.DEFAULT_YUCAI_YUANSHI;
                tip.add(Component.literal("当前服务器配置：开局元石 ×" + ys).withStyle(ChatFormatting.GREEN));
            }
            hoverTooltips.add(new TooltipRegion(72, cardY, 216, 33, tip));
        }

        if (totalSigPages > 1) {
            line(g, "第 " + (curSigPage + 1) + "/" + totalSigPages + " 页", 132, 221, UIColors.INK_MUTED);
        }

        if (neededPicks() > 0) {
            StringBuilder picked = new StringBuilder();
            for (String id : draftSchools) {
                if (!picked.isEmpty()) picked.append("、");
                picked.append(Schools.nameOf(id));
            }
            line(g, ellipsis("流派：" + (picked.isEmpty() ? "未选择" : picked), 212), 74, 236, UIColors.INK_DARK);
        } else if (Legacies.CANYI.equals(draftSignature)) {
            String pSchool = data.getString("canYiPreviewSchool");
            double pAmt = data.getDouble("canYiPreviewAmount");
            String carryStr = !pSchool.isEmpty() && pAmt > 0
                    ? "残忆预承：" + Schools.nameOf(pSchool) + " +" + Math.round(pAmt)
                    : "残忆预承：尚无上世流派记录";
            line(g, ellipsis(carryStr, 212), 74, 236,
                    !pSchool.isEmpty() && pAmt > 0 ? UIColors.INK_GREEN : UIColors.INK_MUTED);
        } else {
            line(g, "流派：本传承无需指定主修流派", 74, 236, UIColors.INK_MUTED);
        }

        String block = legacyBlockReason();
        if (!block.isEmpty()) {
            line(g, ellipsis(block, 212), 74, 245, UIColors.INK_CRIMSON);
        }

        if (data.getBoolean("canReshape")) {
            hoverTooltips.add(new TooltipRegion(72, 255, 106, 19, List.of(
                    Component.literal("兵解重修（保留原身）").withStyle(ChatFormatting.GOLD),
                    Component.literal("保留当前名号、宗门职阶、名声道德与人际关系。").withStyle(ChatFormatting.GRAY)
            )));
            hoverTooltips.add(new TooltipRegion(182, 255, 106, 19, List.of(
                    Component.literal("投胎重塑（换面新生）").withStyle(ChatFormatting.LIGHT_PURPLE),
                    Component.literal("脱离旧宗门（掌门先行传位）、清名声与罪名、切换全新身份，").withStyle(ChatFormatting.GRAY),
                    Component.literal("弹出五域沙盘重择名号与出身；旧人旧宗仍留于五域，日后重逢有因果回响。").withStyle(ChatFormatting.YELLOW)
            )));
        } else {
            line(g, "提示：选好传承与流派后再确认", 74, 260, UIColors.INK_MUTED);
        }

        // === 右回纹内框：属性点分配 ===
        UIRenderer.drawOrnateFrame(g, 304, 55, 244, 256);
        line(g, "基 础 属 性 加 点", 314, 61, UIColors.INK_DARK);
        int owned = data.getInt("ownedPoints");
        int maxAlloc = maxAllocatable();
        int avail = Math.max(0, maxAlloc - draftUsed());
        String ptsHint = Legacies.CANYI.equals(draftSignature)
                ? "永久" + owned + " · 限" + maxAlloc + " · 余" + avail
                : "永久 " + owned + " · 可配 " + avail;
        line(g, ptsHint, 538 - font.width(ptsHint), 61, UIColors.INK_MUTED);

        List<PointStat> stats = PointStat.all();
        for (int i = 0; i < stats.size(); i++) {
            PointStat stat = stats.get(i);
            int rowY = 75 + i * 24;
            int count = draftPoints.getOrDefault(stat.id(), 0);

            UIRenderer.drawStatPill(g, 312, rowY, 228, 22, count > 0, false);
            line(g, stat.name(), 320, rowY + 3, UIColors.statColor(stat.id()));
            line(g, ellipsis(stat.effect(), 150), 320, rowY + 12, UIColors.INK_MUTED);
            UIRenderer.drawCenteredText(g, font, String.valueOf(count), 504, rowY + 7,
                    count > 0 ? UIColors.statColor(stat.id()) : UIColors.INK_MUTED, false);
        }

        if (Legacies.KUXIU.equals(draftSignature)) {
            line(g, "苦修之路：本世无法分配属性点", 314, 245, UIColors.INK_CRIMSON);
        } else if (Legacies.CANYI.equals(draftSignature)) {
            line(g, "前世残忆：可配上限折半（至多 " + maxAlloc + " 点）", 314, 245, UIColors.INK_GOLD);
        } else {
            line(g, "快捷配点：Shift ±5 · Ctrl ±10", 314, 245, UIColors.INK_MUTED);
        }
    }

    /** 传承页为何不能点：第一世、已锁定、功绩不足三态各自给出一句人话。 */
    private String legacyBlockReason() {
        if (data.getLong("life") < 2) {
            return "第一世只作记录 · 转世后才能选传承";
        }
        if (data.getBoolean("locked")) {
            return "本世已锁定 · 下一世才能更换";
        }
        Legacy sig = Legacies.get(draftSignature);
        if (sig != null && !unlocked(sig.id()) && data.getInt("merit") < sig.cost()) {
            return "功绩不足：解锁「" + sig.name() + "」需 " + sig.cost()
                    + "，现有 " + data.getInt("merit");
        }
        if (Legacies.GUYIN.equals(draftSignature) && !draftReshape) {
            String factionId = data.getCompound("currentBio").getString("factionId");
            if (!factionId.isEmpty()) {
                return data.getBoolean("canReshape")
                        ? "当前已归属宗门/家族 · 须勾选「投胎重塑」方可选孤影散修"
                        : "当前已归属宗门/家族 · 退出势力后方可选孤影散修";
            }
        }
        return "";
    }

    private void drawChallenge(GuiGraphics g, float virtualMouseX, float virtualMouseY) {
        UIRenderer.drawOrnateFrame(g, 64, 55, 484, 256);

        line(g, "本 世 挑 战", 74, 62, UIColors.INK_DARK);
        String hint = "每世限选一项 · 确认后不可更换";
        line(g, hint, 538 - font.width(hint), 62, UIColors.INK_MUTED);
        UIRenderer.drawDivider(g, 72, 74, 540);

        if (data.getLong("life") < 2) {
            UIRenderer.drawStatPill(g, 176, 152, 260, 44, false, false);
            UIRenderer.drawCenteredText(g, font, "第一世仅作记录 · 第二世起可选择本世挑战",
                    306, 170, UIColors.INK_MUTED, false);
            return;
        }

        List<Challenge> all = Challenges.available(data.getBoolean("libAvailable"));
        int totalPages = Math.max(1, (all.size() + 5) / 6);
        int curPage = Math.max(0, Math.min(challengePage, totalPages - 1));
        int from = curPage * 6;
        for (int i = from; i < Math.min(from + 6, all.size()); i++) {
            Challenge challenge = all.get(i);
            int local = i - from;
            int cardX = local < 3 ? 74 : 312;
            int cardY = 80 + (local % 3) * 64;
            boolean selected = draftChallenge.equals(challenge.id());
            boolean hovered = virtualMouseX >= cardX && virtualMouseX < cardX + 226
                    && virtualMouseY >= cardY && virtualMouseY < cardY + 58;

            UIRenderer.drawStatPill(g, cardX, cardY, 226, 58, selected, hovered);
            line(g, challenge.name(), cardX + 10, cardY + 7, selected ? UIColors.INK_GREEN : UIColors.INK_DARK);
            line(g, ellipsis(challenge.condition(), 206), cardX + 10, cardY + 21, UIColors.INK_MUTED);
            line(g, "奖励 +" + challenge.merit() + " 功绩", cardX + 10, cardY + 38, UIColors.INK_GOLD);

            hoverTooltips.add(new TooltipRegion(cardX, cardY, 226, 58, List.of(
                    Component.literal(challenge.name()).withStyle(ChatFormatting.GOLD),
                    Component.literal(challenge.condition()).withStyle(ChatFormatting.GRAY),
                    Component.literal("达成奖励：+" + challenge.merit() + " 功绩").withStyle(ChatFormatting.YELLOW)
            )));
        }

        Challenge active = Challenges.get(draftChallenge);
        String status = active == null ? "当前：未选择挑战" : "已选：" + active.name();
        if (totalPages > 1) {
            UIRenderer.drawStatPill(g, 100, 281, 30, 21, false, false);
            UIRenderer.drawCenteredText(g, font, (curPage + 1) + "/" + totalPages,
                    115, 287, UIColors.INK_DARK, false);
            line(g, ellipsis(status, 144), 162, 287, active == null ? UIColors.INK_MUTED : UIColors.INK_DARK);
        } else {
            line(g, ellipsis(status, 226), 76, 287, active == null ? UIColors.INK_MUTED : UIColors.INK_DARK);
        }
    }

    private void drawMilestone(GuiGraphics g, float virtualMouseX, float virtualMouseY) {
        // === 左回纹内框：有效历世与 5 款卷轴皮肤切换 ===
        UIRenderer.drawOrnateFrame(g, 64, 55, 232, 256);

        int lives = data.getInt("effectiveLives");
        UIRenderer.drawStatPill(g, 72, 62, 216, 38, false, false);
        line(g, "有效历世", 82, 67, UIColors.INK_DARK);
        String livesStr = lives + " 世";
        line(g, livesStr, 278 - font.width(livesStr), 67, UIColors.INK_GOLD);
        UIRenderer.drawDivider(g, 82, 78, 278);
        line(g, "每世基础功绩 ≥10 计入 · 解锁卷轴材质", 82, 85, UIColors.INK_MUTED);

        ScrollTheme current = currentTheme();
        ScrollTheme[] themes = ScrollTheme.values();
        int doneCount = 0;
        for (int i = 0; i < themes.length; i++) {
            ScrollTheme theme = themes[i];
            int y = 104 + i * 32;
            boolean themeUnlocked = theme.requiredLives() <= 0
                    || lives >= theme.requiredLives()
                    || unlocked(theme.milestoneKey());
            if (theme.requiredLives() > 0 && themeUnlocked) {
                doneCount++;
            }
            boolean isCurrent = current == theme;
            boolean hovered = virtualMouseX >= 72 && virtualMouseX < 288
                    && virtualMouseY >= y && virtualMouseY < y + 29;

            UIRenderer.drawStatPill(g, 72, y, 216, 29, isCurrent, hovered);

            // 左侧缩略卷轴材质色块预览
            g.fill(78, y + 6, 90, y + 23, theme.rollerOutline());
            g.fill(79, y + 7, 89, y + 22, theme.swatchColor());
            g.fill(81, y + 7, 83, y + 22, theme.rollerHighlight());

            String title = theme.requiredLives() <= 0
                    ? theme.displayName() + "（默认）"
                    : theme.displayName() + "（" + theme.requiredLives() + "世）";
            line(g, ellipsis(title, 134), 95, y + 5,
                    themeUnlocked ? UIColors.INK_DARK : UIColors.INK_MUTED);

            String sub = isCurrent ? "当前佩戴" : themeUnlocked ? "已达成·可启用" : "未达成";
            int subColor = isCurrent ? UIColors.INK_GREEN
                    : themeUnlocked ? UIColors.INK_GOLD : UIColors.INK_MUTED;
            line(g, sub, 95, y + 16, subColor);

            hoverTooltips.add(new TooltipRegion(72, y, 216, 29, List.of(
                    Component.literal(theme.displayName()).withStyle(ChatFormatting.GOLD),
                    Component.literal(theme.description()).withStyle(ChatFormatting.GRAY),
                    Component.literal(theme.requiredLives() <= 0
                            ? "默认卷轴材质"
                            : "解锁条件：有效历世达到 " + theme.requiredLives() + " 世（同步应用于主卷轴与重塑过场）")
                            .withStyle(themeUnlocked ? ChatFormatting.GREEN : ChatFormatting.YELLOW)
            )));
        }

        int karmaFactions = data.getInt("karmaFactionCount");
        int karmaNpcs = data.getInt("karmaNpcCount");
        line(g, ellipsis("里程碑 " + doneCount + " / 4 · 仅饰卷轴不增属性槽", 212),
                74, 267, UIColors.INK_MUTED);
        if (karmaFactions > 0 || karmaNpcs > 0) {
            line(g, ellipsis("已铭记因果：" + karmaFactions + " 势力 · " + karmaNpcs + " 故人", 212),
                    74, 281, UIColors.INK_PURPLE);
        } else {
            line(g, "保持纯粹历世，每世自由换戴已解材质", 74, 281, UIColors.INK_MUTED);
        }

        // === 右回纹内框：里程碑说明与三界联动 ===
        UIRenderer.drawOrnateFrame(g, 304, 55, 244, 256);

        UIRenderer.drawStatPill(g, 312, 63, 228, 88, false, false);
        line(g, "书页留名 · 里程碑说明", 322, 70, UIColors.INK_DARK);
        UIRenderer.drawDivider(g, 322, 82, 530);
        line(g, "• 里程碑赋予称号与卷轴皮肤", 322, 90, UIColors.INK_DARK);
        line(g, "• 保持纯粹历世，不增额外属性槽", 322, 105, UIColors.INK_MUTED);
        line(g, "• 点击左侧「启用」切换主书与过场皮肤", 322, 120, UIColors.INK_MUTED);
        double meritMult = data.contains("meritMultiplier") ? data.getDouble("meritMultiplier") : 1.0;
        if (Math.abs(meritMult - 1.0) > 1e-6) {
            line(g, String.format("• 本服功绩倍率：×%.2f", meritMult), 322, 135, UIColors.INK_GOLD);
        } else {
            line(g, "• 继续历世，留下新的百世篇章", 322, 135, UIColors.INK_MUTED);
        }

        if (!data.getBoolean("linkAvailable")) return;
        ListTag links = data.getList("linkLines", Tag.TAG_STRING);
        if (links.isEmpty()) return;

        UIRenderer.drawStatPill(g, 312, 159, 228, 144, false, false);
        line(g, "三 界 联 动", 322, 166, UIColors.INK_PURPLE);
        UIRenderer.drawDivider(g, 322, 178, 530);

        int ly = 187;
        int visibleLinks = data.getBoolean("tianfuAvailable") ? 4 : 5;
        for (int i = 0; i < links.size() && i < visibleLinks; i++) {
            line(g, ellipsis(links.getString(i), 208), 322, ly, UIColors.INK_MUTED);
            ly += 17;
        }

        if (!data.getBoolean("locked") && !data.getBoolean("tianfuAvailable")) {
            UIRenderer.drawDivider(g, 322, 272, 530);
            line(g, "确认本世配置后开始累计联动", 322, 281, UIColors.INK_GREEN);
        }
    }

    private boolean unlocked(String id) {
        ListTag all = data.getList("unlocked", Tag.TAG_STRING);
        for (int i = 0; i < all.size(); i++) {
            if (all.getString(i).equals(id)) return true;
        }
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
