package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class ClickGuiScreen extends Screen {

    private static final int PANEL_WIDTH = 540;
    private static final int PANEL_HEIGHT = 340;
    private static final int PANEL_RADIUS = 12;
    private static final int HEADER_HEIGHT = 42;

    private static final int CONTENT_PADDING_X = 16;
    private static final int CONTENT_PADDING_TOP = 8;
    private static final int CONTENT_PADDING_BOTTOM = 24;
    private static final int COLUMN_GAP = 12;

    private static final int CARD_HEIGHT = 30;
    private static final int CARD_GAP = 6;
    private static final int CARD_RADIUS = 8;

    private static final int TAB_HEIGHT = 22;
    private static final int SLIDER_ROW_HEIGHT = 26;
    private static final int VIEWMODEL_SLIDER_COUNT = 7;

    private static final int DOCK_BUTTON_SIZE = 28;
    private static final int DOCK_GAP = 4;
    private static final int DOCK_PADDING = 5;
    private static final int DOCK_WIDTH = DOCK_BUTTON_SIZE * 4 + DOCK_GAP * 3 + DOCK_PADDING * 2;
    private static final int DOCK_HEIGHT = DOCK_BUTTON_SIZE + DOCK_PADDING * 2;
    private static final int DOCK_RADIUS = 12;

    private static final int COLOR_PANEL_BG       = 0xF2121018;
    private static final int COLOR_CARD_ACTIVE    = 0xFF1B1826;
    private static final int COLOR_SETTINGS_BG    = 0xFF171420;
    private static final int COLOR_SEARCH_BG      = 0xFF1B1826;

    private static final int COLOR_TEXT_ACTIVE    = 0xFFFFFFFF;
    private static final int COLOR_TEXT_DISABLED  = 0xFF6B677A;
    private static final int COLOR_TEXT_HOVER     = 0xFF9A96AC;
    private static final int COLOR_TEXT_MUTED     = 0xFF6B677A;
    private static final int COLOR_TEXT_DIM       = 0xFF4F4B60;

    private static final int COLOR_TOGGLE_OFF_BG  = 0xFF2A2736;
    private static final int COLOR_TOGGLE_OFF_DOT = 0xFF55516A;

    private static final int COLOR_SLIDER_TRACK   = 0xFF2A2736;
    private static final int COLOR_TAB_ACTIVE     = 0xFF2A2736;
    private static final int COLOR_DOCK_BG        = 0xFF181522;
    private static final int COLOR_DOCK_SELECTED  = 0xFF262236;

    public static final int[] ACCENT_COLORS = {
            0xFF7B4DFF,
            0xFF3B82F6,
            0xFF2DD4BF,
            0xFFEC4899
    };

    // Если 26.3 требует FontDescription вместо Identifier в Style.withFont:
    // new FontDescription.Resource(INTER_ID)
    private static final Identifier INTER_ID = Identifier.fromNamespaceAndPath("popavisuals", "inter");
    private final Map<String, Component> textCache = new HashMap<>();

    private final Set<Module> expandedModules = new HashSet<>();
    private Module.Category activeCategory = Module.Category.VISUALS;
    private int themeIndex = 0;
    private boolean offHandTab = false;
    private double scrollY = 0.0;

    private boolean searchFocused = false;
    private String searchQuery = "";

    private DraggingSlider draggingSlider = null;

    private static class DraggingSlider {
        final ViewModel module;
        final boolean offHand;
        final int index;
        final int sliderX;
        final int sliderWidth;

        DraggingSlider(ViewModel module, boolean offHand, int index, int sliderX, int sliderWidth) {
            this.module = module;
            this.offHand = offHand;
            this.index = index;
            this.sliderX = sliderX;
            this.sliderWidth = sliderWidth;
        }
    }

    private static class SliderRowLayout {
        final ViewModel module;
        final boolean offHand;
        final int index;
        final int sliderX;
        final int sliderY;
        final int sliderWidth;
        final int barY;
        final int barHeight;

        SliderRowLayout(ViewModel module, boolean offHand, int index,
                        int sliderX, int sliderY, int sliderWidth, int barY, int barHeight) {
            this.module = module;
            this.offHand = offHand;
            this.index = index;
            this.sliderX = sliderX;
            this.sliderY = sliderY;
            this.sliderWidth = sliderWidth;
            this.barY = barY;
            this.barHeight = barHeight;
        }
    }

    private static class CardLayout {
        final Module module;
        final int x;
        final int y;
        final int width;
        final int height;
        final boolean expanded;

        CardLayout(Module module, int x, int y, int width, int height, boolean expanded) {
            this.module = module;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.expanded = expanded;
        }
    }

    private static class LayoutSnapshot {
        final int panelX;
        final int panelY;
        final int contentLeft;
        final int contentRight;
        final int contentTop;
        final int contentBottom;
        final List<CardLayout> cards = new ArrayList<>();
        final List<SliderRowLayout> sliders = new ArrayList<>();
        final int maxScroll;
        final int clampedScroll;

        LayoutSnapshot(int panelX, int panelY, int contentLeft, int contentRight,
                       int contentTop, int contentBottom, int maxScroll, int clampedScroll) {
            this.panelX = panelX;
            this.panelY = panelY;
            this.contentLeft = contentLeft;
            this.contentRight = contentRight;
            this.contentTop = contentTop;
            this.contentBottom = contentBottom;
            this.maxScroll = maxScroll;
            this.clampedScroll = clampedScroll;
        }
    }

    public ClickGuiScreen() {
        super(Component.literal("PopaVisuals"));
    }

    public int accentColor() {
        return ACCENT_COLORS[themeIndex % ACCENT_COLORS.length];
    }

    // ---------- Текст (Inter) ----------

    private Component t(String s) {
        Component c = textCache.get(s);
        if (c == null) {
            if (textCache.size() > 512) textCache.clear();
            c = Component.literal(s).withStyle(st -> st.withFont(INTER_ID));
            textCache.put(s, c);
        }
        return c;
    }

    private int tw(String s) {
        return (s == null || s.isEmpty()) ? 0 : this.font.width(t(s));
    }

    private void text(GuiGraphicsExtractor g, String s, float x, float y, int color) {
        if (s == null || s.isEmpty()) return;
        g.text(this.font, t(s), Math.round(x), Math.round(y), color, false);
    }

    private void textC(GuiGraphicsExtractor g, String s, float cx, float y, int color) {
        if (s == null || s.isEmpty()) return;
        text(g, s, cx - tw(s) / 2.0f, y, color);
    }

    // ---------- Layout ----------

    private LayoutSnapshot computeLayout() {
        int panelX = (this.width - PANEL_WIDTH) / 2;
        int panelY = (this.height - PANEL_HEIGHT) / 2 - 10;

        int contentLeft = panelX + CONTENT_PADDING_X;
        int contentRight = panelX + PANEL_WIDTH - CONTENT_PADDING_X;
        int contentTop = panelY + HEADER_HEIGHT + CONTENT_PADDING_TOP;
        int contentBottom = panelY + PANEL_HEIGHT - CONTENT_PADDING_BOTTOM;

        int contentWidth = contentRight - contentLeft;
        int columnWidth = (contentWidth - COLUMN_GAP) / 2;

        List<Module> visibleModules = getFilteredModules();

        int[] measureY = {contentTop, contentTop};
        for (int i = 0; i < visibleModules.size(); i++) {
            Module m = visibleModules.get(i);
            int col = i % 2;
            measureY[col] += CARD_HEIGHT;
            if (expandedModules.contains(m)) {
                measureY[col] += getSettingsHeight(m);
            }
            measureY[col] += CARD_GAP;
        }

        int maxContentBottom = Math.max(measureY[0], measureY[1]) - CARD_GAP;
        int visibleHeight = contentBottom - contentTop;
        int maxScroll = Math.max(0, maxContentBottom - (contentTop + visibleHeight));
        int clampedScroll = (int) Math.max(0, Math.min(maxScroll, this.scrollY));
        this.scrollY = clampedScroll;

        LayoutSnapshot snapshot = new LayoutSnapshot(
                panelX, panelY, contentLeft, contentRight,
                contentTop, contentBottom, maxScroll, clampedScroll
        );

        int[] colY = {contentTop - clampedScroll, contentTop - clampedScroll};

        for (int i = 0; i < visibleModules.size(); i++) {
            Module m = visibleModules.get(i);
            int col = i % 2;
            int cardX = (col == 0) ? contentLeft : contentLeft + columnWidth + COLUMN_GAP;
            int cardY = colY[col];
            boolean expanded = expandedModules.contains(m);

            snapshot.cards.add(new CardLayout(m, cardX, cardY, columnWidth, CARD_HEIGHT, expanded));
            colY[col] += CARD_HEIGHT;

            if (expanded) {
                int settingsY = colY[col];
                if (m instanceof ViewModel vm) {
                    int dropdownX = cardX + 4;
                    int dropdownW = columnWidth - 8;
                    int sliderX = dropdownX + 10;
                    int sliderWidth = dropdownW - 20;

                    int sliderStartY = settingsY + 6 + TAB_HEIGHT + 6;
                    for (int s = 0; s < VIEWMODEL_SLIDER_COUNT; s++) {
                        int rowY = sliderStartY + s * SLIDER_ROW_HEIGHT;
                        int barY = rowY + 14;
                        snapshot.sliders.add(new SliderRowLayout(
                                vm, offHandTab, s, sliderX, rowY, sliderWidth, barY, 4
                        ));
                    }
                }
                colY[col] += getSettingsHeight(m);
            }
            colY[col] += CARD_GAP;
        }
        return snapshot;
    }

    private List<Module> getFilteredModules() {
        List<Module> result = new ArrayList<>();
        String query = searchQuery.trim().toLowerCase(Locale.ROOT);

        for (Module m : ModuleManager.MODULES) {
            if (!query.isEmpty()) {
                if (m.getName().toLowerCase(Locale.ROOT).contains(query)) {
                    result.add(m);
                }
            } else if (m.getCategory() == activeCategory) {
                result.add(m);
            }
        }
        return result;
    }

    private int getSettingsHeight(Module m) {
        if (m instanceof ViewModel) {
            return 6 + TAB_HEIGHT + 6 + VIEWMODEL_SLIDER_COUNT * SLIDER_ROW_HEIGHT + 10;
        }
        return 28;
    }

    private String searchDisplayText() {
        boolean blink = (System.currentTimeMillis() / 500L) % 2L == 0L;
        if (searchQuery.isEmpty()) {
            return "Search modules..." + (searchFocused && blink ? "|" : "");
        }
        return searchQuery + (searchFocused && blink ? "|" : "");
    }

    private void toggleAllSettings() {
        List<Module> vis = getFilteredModules();
        boolean any = false;
        for (Module m : vis) {
            if (expandedModules.contains(m)) { any = true; break; }
        }
        if (any) expandedModules.removeAll(vis);
        else expandedModules.addAll(vis);
    }

    // ---------- Render ----------

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        LayoutSnapshot layout = computeLayout();
        int accent = accentColor();

        graphics.fill(0, 0, this.width, this.height, 0x66000000);
        HudDragManager.renderAllHudWidgets(graphics, mouseX, mouseY);

        Module.fillRoundedRect(graphics, layout.panelX, layout.panelY, PANEL_WIDTH, PANEL_HEIGHT,
                PANEL_RADIUS, COLOR_PANEL_BG);

        drawHeader(graphics, layout, mouseX, mouseY, accent);

        graphics.enableScissor(layout.contentLeft - 2, layout.contentTop - 2,
                layout.contentRight + 2, layout.contentBottom + 2);

        if (layout.cards.isEmpty()) {
            String emptyText = searchQuery.isEmpty() ? "No modules in this category" : "Nothing found";
            textC(graphics, emptyText, layout.panelX + PANEL_WIDTH / 2.0f,
                    layout.contentTop + 60, COLOR_TEXT_MUTED);
        } else {
            for (CardLayout card : layout.cards) {
                drawModuleCard(graphics, card, mouseX, mouseY, accent);
            }
            for (CardLayout card : layout.cards) {
                if (!card.expanded) continue;
                if (card.module instanceof ViewModel vm) {
                    drawViewModelContainerOnce(graphics, card, vm, accent);
                } else {
                    drawEmptySettings(graphics, card);
                }
            }
            for (SliderRowLayout sl : layout.sliders) {
                drawViewModelSliderOnly(graphics, sl, accent);
            }
        }

        graphics.disableScissor();

        text(graphics, "LMB toggle   |   RMB settings   |   Chat: drag / wheel to resize HUD",
                layout.panelX + 18, layout.panelY + PANEL_HEIGHT - 17, COLOR_TEXT_DIM);

        drawDock(graphics, layout, mouseX, mouseY, accent);
    }

    private boolean iconHover(int mouseX, int mouseY, int iconX, int panelY) {
        return mouseX >= iconX - 7 && mouseX <= iconX + 19
                && mouseY >= panelY + 6 && mouseY <= panelY + HEADER_HEIGHT - 6;
    }

    private void drawHeader(GuiGraphicsExtractor g, LayoutSnapshot layout,
                            int mouseX, int mouseY, int accent) {
        int x = layout.panelX;
        int y = layout.panelY;

        drawPulseIcon(g, x + 16, y + 15, accent);

        if (searchFocused || !searchQuery.isEmpty()) {
            int boxX = x + 46;
            int boxY = y + 9;
            Module.fillRoundedRect(g, boxX, boxY, 200, 24, 7, COLOR_SEARCH_BG);
            int color = searchQuery.isEmpty() ? COLOR_TEXT_MUTED : COLOR_TEXT_ACTIVE;
            text(g, searchDisplayText(), boxX + 10, boxY + 8, color);
        } else {
            int tabX = x + 48;
            int textY = y + (HEADER_HEIGHT - 8) / 2;
            for (Module.Category cat : Module.Category.values()) {
                String label = cat.getDisplayName();
                int w = tw(label);
                boolean active = cat == activeCategory;
                boolean hovered = mouseX >= tabX - 4 && mouseX <= tabX + w + 4
                        && mouseY >= y + 6 && mouseY <= y + HEADER_HEIGHT - 6;
                int color = active ? COLOR_TEXT_ACTIVE : (hovered ? COLOR_TEXT_HOVER : COLOR_TEXT_MUTED);
                text(g, label, tabX, textY, color);
                tabX += w + 22;
            }
        }

        int rightX = x + PANEL_WIDTH - 16;
        int iconY = y + 15;

        int themeX = rightX - 98;
        int searchX = rightX - 72;
        int settingsX = rightX - 46;

        drawThemeIcon(g, themeX, iconY, iconHover(mouseX, mouseY, themeX, y) ? COLOR_TEXT_ACTIVE : COLOR_TEXT_MUTED);
        drawSearchIcon(g, searchX, iconY,
                (searchFocused || iconHover(mouseX, mouseY, searchX, y)) ? COLOR_TEXT_ACTIVE : COLOR_TEXT_MUTED);
        drawSettingsIcon(g, settingsX, iconY, iconHover(mouseX, mouseY, settingsX, y) ? COLOR_TEXT_ACTIVE : COLOR_TEXT_MUTED);

        drawPlayerHead(g, rightX - 20, y + 11, 20);
    }

    private void drawPlayerHead(GuiGraphicsExtractor g, int ax, int ay, int size) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            PlayerFaceExtractor.extractRenderState(g, mc.player.getSkin(), ax, ay, size);
        } else {
            Module.fillRoundedRect(g, ax, ay, size, size, 5, COLOR_TOGGLE_OFF_BG);
        }
    }

    // ---------- Иконки (тонкие, 1px) ----------

    private static void ring(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
        for (int y = -r; y <= r; y++) {
            int xo = (int) Math.round(Math.sqrt(r * r - y * y));
            if (Math.abs(y) == r) {
                g.fill(cx - xo, cy + y, cx + xo + 1, cy + y + 1, color);
            } else {
                int xi = (int) Math.round(Math.sqrt((r - 1) * (r - 1) - y * y));
                int leftEnd = Math.max(cx - xi, cx - xo + 1);
                int rightStart = Math.min(cx + xi + 1, cx + xo);
                g.fill(cx - xo, cy + y, leftEnd, cy + y + 1, color);
                g.fill(rightStart, cy + y, cx + xo + 1, cy + y + 1, color);
            }
        }
    }

    private void drawPulseIcon(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x,      y + 6, x + 4,  y + 8,  color);
        g.fill(x + 4,  y + 4, x + 6,  y + 8,  color);
        g.fill(x + 6,  y + 6, x + 7,  y + 8,  color);
        g.fill(x + 7,  y,     x + 9,  y + 8,  color);
        g.fill(x + 9,  y + 6, x + 11, y + 12, color);
        g.fill(x + 11, y + 4, x + 13, y + 8,  color);
        g.fill(x + 13, y + 6, x + 18, y + 8,  color);
    }

    private void drawThemeIcon(GuiGraphicsExtractor g, int x, int y, int color) {
        int cx = x + 6;
        int cy = y + 6;
        ring(g, cx, cy, 5, color);
        for (int yy = -3; yy <= 3; yy++) {
            int w = (int) Math.round(Math.sqrt(9 - yy * yy));
            g.fill(cx - w, cy + yy, cx + 1, cy + yy + 1, color);
        }
    }

    private void drawSearchIcon(GuiGraphicsExtractor g, int x, int y, int color) {
        ring(g, x + 5, y + 5, 4, color);
        for (int i = 0; i < 3; i++) {
            g.fill(x + 8 + i, y + 8 + i, x + 10 + i, y + 10 + i, color);
        }
    }

    private void drawSettingsIcon(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x, y + 2,  x + 12, y + 3,  color);
        g.fill(x + 7, y + 1, x + 10, y + 4, color);
        g.fill(x, y + 6,  x + 12, y + 7,  color);
        g.fill(x + 2, y + 5, x + 5, y + 8,  color);
        g.fill(x, y + 10, x + 12, y + 11, color);
        g.fill(x + 6, y + 9, x + 9, y + 12, color);
    }

    // ---------- Карточки модулей ----------

    private void drawModuleCard(GuiGraphicsExtractor g, CardLayout card,
                                int mouseX, int mouseY, int accent) {
        Module m = card.module;
        int x = card.x;
        int y = card.y;
        int w = card.width;
        int h = card.height;

        boolean hovered = mouseX >= x && mouseX <= x + w
                && mouseY >= y && mouseY <= y + h;
        boolean enabled = m.isEnabled();

        if (enabled || card.expanded) {
            Module.fillRoundedRect(g, x, y, w, h, CARD_RADIUS, COLOR_CARD_ACTIVE);
        }

        int textColor = enabled ? COLOR_TEXT_ACTIVE : (hovered ? COLOR_TEXT_HOVER : COLOR_TEXT_DISABLED);
        text(g, m.getName(), x + 12, y + (h - 8) / 2.0f, textColor);

        int dotsX = x + w - 62;
        boolean dotsHover = mouseX >= dotsX - 4 && mouseX <= dotsX + 18
                && mouseY >= y + 4 && mouseY <= y + h - 4;
        text(g, "...", dotsX, y + (h - 8) / 2.0f, dotsHover ? COLOR_TEXT_ACTIVE : COLOR_TEXT_DIM);

        int toggleW = 26;
        int toggleH = 14;
        int toggleX = x + w - toggleW - 12;
        int toggleY = y + (h - toggleH) / 2;

        if (enabled) {
            Module.fillRoundedRect(g, toggleX, toggleY, toggleW, toggleH, 7, accent);
            Module.fillRoundedRect(g, toggleX + toggleW - 12, toggleY + 2, 10, 10, 5, 0xFFFFFFFF);
        } else {
            Module.fillRoundedRect(g, toggleX, toggleY, toggleW, toggleH, 7, COLOR_TOGGLE_OFF_BG);
            Module.fillRoundedRect(g, toggleX + 2, toggleY + 2, 10, 10, 5, COLOR_TOGGLE_OFF_DOT);
        }
    }

    private void drawEmptySettings(GuiGraphicsExtractor g, CardLayout card) {
        int dx = card.x + 4;
        int dy = card.y + card.height;
        int dw = card.width - 8;
        int dh = getSettingsHeight(card.module) - 2;
        Module.fillRoundedRect(g, dx, dy, dw, dh, 8, COLOR_SETTINGS_BG);
        textC(g, "No settings", dx + dw / 2.0f, dy + (dh - 8) / 2.0f, COLOR_TEXT_DIM);
    }

    private void drawViewModelContainerOnce(GuiGraphicsExtractor g, CardLayout parentCard,
                                            ViewModel vm, int accent) {
        int dropdownX = parentCard.x + 4;
        int dropdownY = parentCard.y + parentCard.height;
        int dropdownW = parentCard.width - 8;
        int dropdownH = getSettingsHeight(vm) - 2;

        Module.fillRoundedRect(g, dropdownX, dropdownY, dropdownW, dropdownH, 8, COLOR_SETTINGS_BG);

        int tabX = dropdownX + 10;
        int tabY = dropdownY + 6;
        int tabTotalW = dropdownW - 20;
        int halfW = tabTotalW / 2;
        int tabH = TAB_HEIGHT;
        int textY = tabY + (tabH - 8) / 2;

        int leftCx = tabX + (halfW - 2) / 2;
        int rightCx = tabX + halfW + 2 + (halfW - 2) / 2;

        if (!offHandTab) {
            Module.fillRoundedRect(g, tabX, tabY, halfW - 2, tabH, 6, COLOR_TAB_ACTIVE);
            textC(g, "Main Hand", leftCx, textY, COLOR_TEXT_ACTIVE);
            textC(g, "Off Hand", rightCx, textY, COLOR_TEXT_MUTED);
        } else {
            Module.fillRoundedRect(g, tabX + halfW + 2, tabY, halfW - 2, tabH, 6, COLOR_TAB_ACTIVE);
            textC(g, "Main Hand", leftCx, textY, COLOR_TEXT_MUTED);
            textC(g, "Off Hand", rightCx, textY, COLOR_TEXT_ACTIVE);
        }
    }

    private void drawViewModelSliderOnly(GuiGraphicsExtractor g, SliderRowLayout sl, int accent) {
        ViewModel vm = sl.module;

        String scaleLabel = sl.offHand ? "Off Scale" : "Main Scale";
        String[] labels = {"Offset X", "Offset Y", "Offset Z", scaleLabel, "Rot X", "Rot Y", "Rot Z"};
        float[] values = sl.offHand
                ? new float[]{vm.offX, vm.offY, vm.offZ, vm.offScale, vm.offRotX, vm.offRotY, vm.offRotZ}
                : new float[]{vm.mainX, vm.mainY, vm.mainZ, vm.mainScale, vm.mainRotX, vm.mainRotY, vm.mainRotZ};
        float[] mins = {-2.0f, -2.0f, -2.0f, 0.2f, -180.0f, -180.0f, -180.0f};
        float[] maxs = {2.0f, 2.0f, 2.0f, 2.0f, 180.0f, 180.0f, 180.0f};

        text(g, labels[sl.index], sl.sliderX, sl.sliderY + 2, COLOR_TEXT_MUTED);
        String valStr = String.format(Locale.ROOT, "%.2f", values[sl.index]);
        text(g, valStr, sl.sliderX + sl.sliderWidth - tw(valStr), sl.sliderY + 2, COLOR_TEXT_ACTIVE);

        Module.fillRoundedRect(g, sl.sliderX, sl.barY, sl.sliderWidth, sl.barHeight, 2, COLOR_SLIDER_TRACK);

        float percent = (values[sl.index] - mins[sl.index]) / (maxs[sl.index] - mins[sl.index]);
        percent = Math.max(0.0f, Math.min(1.0f, percent));
        int fillW = Math.max(2, (int) (sl.sliderWidth * percent));

        Module.fillRoundedRect(g, sl.sliderX, sl.barY, fillW, sl.barHeight, 2, accent);
        Module.fillRoundedRect(g, sl.sliderX + fillW - 2, sl.barY - 3, 4, sl.barHeight + 6, 2, 0xFFFFFFFF);
    }

    // ---------- Dock ----------

    private void drawDock(GuiGraphicsExtractor g, LayoutSnapshot layout,
                          int mouseX, int mouseY, int accent) {
        int dockX = (this.width - DOCK_WIDTH) / 2;
        int dockY = layout.panelY + PANEL_HEIGHT + 10;

        Module.fillRoundedRect(g, dockX, dockY, DOCK_WIDTH, DOCK_HEIGHT, DOCK_RADIUS, COLOR_DOCK_BG);

        Module.Category[] cats = Module.Category.values();
        for (int i = 0; i < 4; i++) {
            int bx = dockX + DOCK_PADDING + i * (DOCK_BUTTON_SIZE + DOCK_GAP);
            int by = dockY + DOCK_PADDING;

            boolean hovered = mouseX >= bx && mouseX <= bx + DOCK_BUTTON_SIZE
                    && mouseY >= by && mouseY <= by + DOCK_BUTTON_SIZE;

            if (i < 3) {
                boolean selected = cats[i] == activeCategory && searchQuery.isEmpty();
                if (selected) {
                    Module.fillRoundedRect(g, bx, by, DOCK_BUTTON_SIZE, DOCK_BUTTON_SIZE, 8, COLOR_DOCK_SELECTED);
                }
                int iconColor = selected ? COLOR_TEXT_ACTIVE : (hovered ? COLOR_TEXT_HOVER : COLOR_TEXT_MUTED);
                drawDockCategoryIcon(g, bx + 6, by + 6, i, iconColor);
            } else {
                if (hovered) {
                    Module.fillRoundedRect(g, bx, by, DOCK_BUTTON_SIZE, DOCK_BUTTON_SIZE, 8, COLOR_DOCK_SELECTED);
                }
                drawThemeIcon(g, bx + 8, by + 8, accent);
            }
        }
    }

    private void drawDockCategoryIcon(GuiGraphicsExtractor g, int x, int y, int index, int color) {
        if (index == 0) {
            g.fill(x, y + 2, x + 16, y + 4, color);
            g.fill(x + 4, y, x + 8, y + 6, color);
            g.fill(x, y + 10, x + 16, y + 12, color);
            g.fill(x + 10, y + 8, x + 14, y + 14, color);
        } else if (index == 1) {
            g.fill(x, y + 1, x + 6, y + 15, color);
            g.fill(x + 10, y + 1, x + 16, y + 15, color);
        } else {
            g.fill(x, y, x + 7, y + 7, color);
            g.fill(x + 9, y, x + 16, y + 7, color);
            g.fill(x, y + 9, x + 7, y + 16, color);
            g.fill(x + 9, y + 9, x + 16, y + 16, color);
        }
    }

    // ---------- Слайдеры ----------

    private void updateSlider(DraggingSlider slider, double mouseX) {
        float percent = (float) (mouseX - slider.sliderX) / slider.sliderWidth;
        percent = Math.max(0.0f, Math.min(1.0f, percent));

        if (slider.offHand) {
            switch (slider.index) {
                case 0 -> slider.module.offX = -2.0f + percent * 4.0f;
                case 1 -> slider.module.offY = -2.0f + percent * 4.0f;
                case 2 -> slider.module.offZ = -2.0f + percent * 4.0f;
                case 3 -> slider.module.offScale = 0.2f + percent * 1.8f;
                case 4 -> slider.module.offRotX = -180.0f + percent * 360.0f;
                case 5 -> slider.module.offRotY = -180.0f + percent * 360.0f;
                case 6 -> slider.module.offRotZ = -180.0f + percent * 360.0f;
            }
        } else {
            switch (slider.index) {
                case 0 -> slider.module.mainX = -2.0f + percent * 4.0f;
                case 1 -> slider.module.mainY = -2.0f + percent * 4.0f;
                case 2 -> slider.module.mainZ = -2.0f + percent * 4.0f;
                case 3 -> slider.module.mainScale = 0.2f + percent * 1.8f;
                case 4 -> slider.module.mainRotX = -180.0f + percent * 360.0f;
                case 5 -> slider.module.mainRotY = -180.0f + percent * 360.0f;
                case 6 -> slider.module.mainRotZ = -180.0f + percent * 360.0f;
            }
        }
    }

    // ---------- Ввод ----------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        LayoutSnapshot layout = computeLayout();
        int mouseX = (int) event.x();
        int mouseY = (int) event.y();
        int button = event.button();

        int panelX = layout.panelX;
        int panelY = layout.panelY;
        int dockX = (this.width - DOCK_WIDTH) / 2;
        int dockY = panelY + PANEL_HEIGHT + 10;

        boolean insidePanel = mouseX >= panelX && mouseX <= panelX + PANEL_WIDTH
                && mouseY >= panelY && mouseY <= panelY + PANEL_HEIGHT;
        boolean insideDock = mouseX >= dockX && mouseX <= dockX + DOCK_WIDTH
                && mouseY >= dockY && mouseY <= dockY + DOCK_HEIGHT;

        if (!insidePanel && !insideDock) {
            if (HudDragManager.onMouseClicked(event.x(), event.y(), event.button())) {
                return true;
            }
            searchFocused = false;
            return super.mouseClicked(event, doubleClick);
        }

        if (insideDock && button == InputConstants.MOUSE_BUTTON_LEFT) {
            searchFocused = false;
            Module.Category[] cats = Module.Category.values();
            for (int i = 0; i < 4; i++) {
                int bx = dockX + DOCK_PADDING + i * (DOCK_BUTTON_SIZE + DOCK_GAP);
                int by = dockY + DOCK_PADDING;
                if (mouseX >= bx && mouseX <= bx + DOCK_BUTTON_SIZE
                        && mouseY >= by && mouseY <= by + DOCK_BUTTON_SIZE) {
                    if (i < 3) {
                        activeCategory = cats[i];
                        searchQuery = "";
                        scrollY = 0;
                    } else {
                        themeIndex = (themeIndex + 1) % ACCENT_COLORS.length;
                    }
                    return true;
                }
            }
            return true;
        }

        if (mouseY >= panelY && mouseY <= panelY + HEADER_HEIGHT
                && mouseX >= panelX && mouseX <= panelX + PANEL_WIDTH) {
            int rightX = panelX + PANEL_WIDTH - 16;
            int themeX = rightX - 98;
            int searchX = rightX - 72;
            int settingsX = rightX - 46;
            boolean left = button == InputConstants.MOUSE_BUTTON_LEFT;

            if (left && iconHover(mouseX, mouseY, searchX, panelY)) {
                searchFocused = true;
                return true;
            }

            boolean clickedSearchBox = left
                    && (searchFocused || !searchQuery.isEmpty())
                    && mouseX >= panelX + 46 && mouseX <= panelX + 246
                    && mouseY >= panelY + 6 && mouseY <= panelY + 38;
            if (clickedSearchBox) {
                searchFocused = true;
                return true;
            }

            if (left && iconHover(mouseX, mouseY, themeX, panelY)) {
                themeIndex = (themeIndex + 1) % ACCENT_COLORS.length;
                return true;
            }

            if (left && iconHover(mouseX, mouseY, settingsX, panelY)) {
                toggleAllSettings();
                return true;
            }

            if (left && !searchFocused && searchQuery.isEmpty()) {
                int tabX = panelX + 48;
                for (Module.Category cat : Module.Category.values()) {
                    int w = tw(cat.getDisplayName());
                    if (mouseX >= tabX - 4 && mouseX <= tabX + w + 4) {
                        activeCategory = cat;
                        scrollY = 0;
                        return true;
                    }
                    tabX += w + 22;
                }
            }

            searchFocused = false;
            return super.mouseClicked(event, doubleClick);
        }

        if (mouseX < layout.contentLeft - 2 || mouseX > layout.contentRight + 2
                || mouseY < layout.contentTop - 2 || mouseY > layout.contentBottom + 2) {
            searchFocused = false;
            return super.mouseClicked(event, doubleClick);
        }

        searchFocused = false;

        for (CardLayout card : layout.cards) {
            if (!card.expanded) continue;
            if (card.module instanceof ViewModel) {
                int dropdownX = card.x + 4;
                int dropdownY = card.y + card.height;
                int dropdownW = card.width - 8;

                int tabX = dropdownX + 10;
                int tabY = dropdownY + 6;
                int tabTotalW = dropdownW - 20;
                int halfW = tabTotalW / 2;

                if (button == InputConstants.MOUSE_BUTTON_LEFT
                        && mouseX >= tabX && mouseX <= tabX + tabTotalW
                        && mouseY >= tabY && mouseY <= tabY + TAB_HEIGHT) {
                    offHandTab = mouseX >= tabX + halfW;
                    return true;
                }
            }
        }

        for (SliderRowLayout sl : layout.sliders) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT
                    && mouseX >= sl.sliderX && mouseX <= sl.sliderX + sl.sliderWidth
                    && mouseY >= sl.barY - 6 && mouseY <= sl.barY + sl.barHeight + 6) {
                draggingSlider = new DraggingSlider(sl.module, sl.offHand, sl.index, sl.sliderX, sl.sliderWidth);
                updateSlider(draggingSlider, mouseX);
                return true;
            }
        }

        for (CardLayout card : layout.cards) {
            if (mouseX >= card.x && mouseX <= card.x + card.width
                    && mouseY >= card.y && mouseY <= card.y + card.height) {

                Module m = card.module;

                if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
                    if (!expandedModules.remove(m)) {
                        expandedModules.add(m);
                    }
                    return true;
                }

                if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                    int dotsX = card.x + card.width - 66;
                    if (mouseX >= dotsX && mouseX <= dotsX + 22) {
                        if (!expandedModules.remove(m)) {
                            expandedModules.add(m);
                        }
                        return true;
                    }
                    m.toggle();
                    return true;
                }
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (HudDragManager.onMouseDragged(event.x(), event.y())) {
            return true;
        }
        if (draggingSlider != null) {
            updateSlider(draggingSlider, event.x());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (HudDragManager.onMouseReleased()) {
            return true;
        }
        if (draggingSlider != null) {
            draggingSlider = null;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        LayoutSnapshot layout = computeLayout();
        if (mouseX >= layout.panelX && mouseX <= layout.panelX + PANEL_WIDTH
                && mouseY >= layout.contentTop && mouseY <= layout.contentBottom) {
            this.scrollY = Math.max(0, Math.min(layout.maxScroll, this.scrollY - scrollY * 22));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        int codePoint = event.codepoint();
        if (codePoint >= 32 && codePoint != 127) {
            searchFocused = true;
            if (searchQuery.length() < 32) {
                searchQuery += Character.toString(codePoint);
                scrollY = 0;
            }
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();

        if (searchFocused || !searchQuery.isEmpty()) {
            if (key == InputConstants.KEY_BACKSPACE) {
                if (!searchQuery.isEmpty()) {
                    searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                    scrollY = 0;
                }
                return true;
            }
            if (key == InputConstants.KEY_RETURN) {
                searchFocused = false;
                return true;
            }
            if (key == InputConstants.KEY_ESCAPE) {
                if (!searchQuery.isEmpty()) {
                    searchQuery = "";
                    searchFocused = false;
                    scrollY = 0;
                    return true;
                }
                searchFocused = false;
                return super.keyPressed(event);
            }
        }

        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        searchFocused = false;
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
