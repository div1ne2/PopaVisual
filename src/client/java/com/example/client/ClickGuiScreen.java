package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class ClickGuiScreen extends Screen {

    private static final int PANEL_WIDTH = 540;
    private static final int PANEL_HEIGHT = 340;
    private static final int PANEL_RADIUS = 14;
    private static final int HEADER_HEIGHT = 44;

    private static final int CONTENT_PADDING_X = 14;
    private static final int CONTENT_PADDING_TOP = 10;
    private static final int CONTENT_PADDING_BOTTOM = 22;
    private static final int COLUMN_GAP = 12;

    private static final int CARD_HEIGHT = 34;
    private static final int CARD_GAP = 8;
    private static final int CARD_RADIUS = 8;

    private static final int TAB_HEIGHT = 22;
    private static final int SLIDER_ROW_HEIGHT = 26;
    private static final int VIEWMODEL_SLIDER_COUNT = 7;

    private static final int DOCK_BUTTON_SIZE = 32;
    private static final int DOCK_GAP = 6;
    private static final int DOCK_PADDING = 6;
    private static final int DOCK_WIDTH = DOCK_BUTTON_SIZE * 4 + DOCK_GAP * 3 + DOCK_PADDING * 2;
    private static final int DOCK_HEIGHT = DOCK_BUTTON_SIZE + DOCK_PADDING * 2;
    private static final int DOCK_RADIUS = 13;

    private static final int COLOR_PANEL_BG       = 0xEE13111A;
    private static final int COLOR_PANEL_BORDER   = 0x22FFFFFF;
    private static final int COLOR_HEADER_SEP     = 0x18FFFFFF;

    private static final int COLOR_CARD_ACTIVE    = 0xFF1F1C2C;
    private static final int COLOR_CARD_HOVER     = 0xFF272338;
    private static final int COLOR_CARD_BORDER    = 0x28FFFFFF;
    private static final int COLOR_CARD_DIS_HOVER = 0x12FFFFFF;

    private static final int COLOR_SETTINGS_BG    = 0xFF171520;
    private static final int COLOR_SETTINGS_BORD  = 0x18FFFFFF;

    private static final int COLOR_TEXT_ACTIVE    = 0xFFFFFFFF;
    private static final int COLOR_TEXT_DISABLED  = 0xFF8E8A9E;
    private static final int COLOR_TEXT_MUTED     = 0xFF7A7688;
    private static final int COLOR_TEXT_DIM       = 0xFF5E5A6E;

    private static final int COLOR_TOGGLE_OFF_BG  = 0xFF262330;
    private static final int COLOR_TOGGLE_OFF_DOT = 0xFF77738A;

    private static final int COLOR_SLIDER_TRACK   = 0xFF2A2736;
    private static final int COLOR_TAB_IDLE       = 0xFF201D2B;
    private static final int COLOR_DOCK_BG        = 0xEE181522;
    private static final int COLOR_DOCK_BORDER    = 0x22FFFFFF;

    public static final int[] ACCENT_COLORS = {
            0xFF7B4DFF, // Neon Purple
            0xFF3B82F6, // Vivid Blue
            0xFF2DD4BF, // Neon Teal
            0xFFEC4899  // Hot Pink
    };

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
                                vm, offHandTab, s, sliderX, rowY, sliderWidth, barY, 5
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

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        LayoutSnapshot layout = computeLayout();
        int accent = accentColor();

        // 1. Полупрозрачное затемнение заднего плана
        graphics.fill(0, 0, this.width, this.height, 0x88000000);

        // 2. Отрисовка всех включенных HUD под окном ClickGUI (с возможностью перетаскивания)
        HudDragManager.renderAllHudWidgets(graphics, mouseX, mouseY);

        // 3. Основная панель ClickGUI
        Module.drawBorderedRoundedRect(graphics, layout.panelX, layout.panelY, PANEL_WIDTH, PANEL_HEIGHT,
                PANEL_RADIUS, COLOR_PANEL_BG, COLOR_PANEL_BORDER);

        // 4. Шапка (Header)
        drawHeader(graphics, layout, mouseX, mouseY, accent);
        graphics.fill(layout.panelX + 1, layout.panelY + HEADER_HEIGHT,
                layout.panelX + PANEL_WIDTH - 1, layout.panelY + HEADER_HEIGHT + 1, COLOR_HEADER_SEP);

        // 5. Scissor для области контента с модулями
        graphics.enableScissor(layout.contentLeft - 2, layout.contentTop - 2,
                layout.contentRight + 2, layout.contentBottom + 2);

        if (layout.cards.isEmpty()) {
            String emptyText = searchQuery.isEmpty() ? "No modules in this category" : "Nothing found";
            int tw = FontHelper.textWidth(this.font, emptyText);
            FontHelper.drawText(graphics, this.font, emptyText,
                    layout.panelX + (PANEL_WIDTH - tw) / 2.0f,
                    layout.contentTop + 60, COLOR_TEXT_MUTED, false);
        } else {
            for (CardLayout card : layout.cards) {
                drawModuleCard(graphics, card, mouseX, mouseY, accent);
            }
            for (CardLayout card : layout.cards) {
                if (card.expanded && card.module instanceof ViewModel vm) {
                    drawViewModelContainerOnce(graphics, card, vm, accent);
                }
            }
            for (SliderRowLayout sl : layout.sliders) {
                drawViewModelSliderOnly(graphics, sl, accent);
            }
        }

        graphics.disableScissor();

        // 6. Подвал (Футер с подсказками)
        String footer = "LMB - toggle  |  RMB - settings  |  Drag HUDs in Chat";
        FontHelper.drawText(graphics, this.font, footer,
                layout.panelX + 16, layout.panelY + PANEL_HEIGHT - 15, COLOR_TEXT_DIM, false);

        // 7. Нижняя док-панель (Dock)
        drawDock(graphics, layout, mouseX, mouseY, accent);
    }

    private void drawHeader(GuiGraphicsExtractor g, LayoutSnapshot layout,
                            int mouseX, int mouseY, int accent) {
        int x = layout.panelX;
        int y = layout.panelY;

        // Слева: аккуратная стильная буква 'P' в неоновом бейдже (логотип PopaVisuals)
        int logoX = x + 16;
        int logoY = y + 12;
        Module.fillRoundedRect(g, logoX, logoY, 20, 20, 5, accent);
        FontHelper.drawCentered(g, this.font, "P", logoX + 10, logoY + 6, COLOR_TEXT_ACTIVE, false);

        // Вкладки категорий или поле поиска
        if (searchFocused || !searchQuery.isEmpty()) {
            int boxX = x + 44;
            int boxY = y + 10;
            int boxW = 220;
            int boxH = 24;
            Module.fillRoundedRect(g, boxX, boxY, boxW, boxH, 6, 0xFF1D1A29);
            int color = searchQuery.isEmpty() ? COLOR_TEXT_MUTED : COLOR_TEXT_ACTIVE;
            FontHelper.drawText(g, this.font, searchDisplayText(), boxX + 8, boxY + 8, color, false);
        } else {
            int tabX = x + 44;
            for (Module.Category cat : Module.Category.values()) {
                String label = cat.getDisplayName();
                int tw = FontHelper.textWidth(this.font, label);
                boolean active = cat == activeCategory;

                int tabY = y + 12;
                boolean hovered = mouseX >= tabX - 4 && mouseX <= tabX + tw + 4
                        && mouseY >= y + 6 && mouseY <= y + HEADER_HEIGHT - 6;

                int textColor = active ? COLOR_TEXT_ACTIVE : (hovered ? 0xFFB8B4C8 : COLOR_TEXT_MUTED);
                FontHelper.drawText(g, this.font, label, tabX, tabY, textColor, false);

                if (active) {
                    Module.fillRoundedRect(g, tabX, tabY + 14, tw, 2, 1, accent);
                }
                tabX += tw + 22;
            }
        }

        // Правая часть шапки: Аватар игрока, Поиск, Смена темы
        int rightX = x + PANEL_WIDTH - 16;

        // 1. Аватарка (голова скина) текущего игрока
        int avatarX = rightX - 22;
        int avatarY = y + 11;
        drawPlayerAvatar(g, avatarX, avatarY, 22);

        // 2. Кнопка поиска
        int searchX = rightX - 56;
        int searchY = y + 14;
        boolean searchHover = mouseX >= searchX - 6 && mouseX <= searchX + 22
                && mouseY >= y + 8 && mouseY <= y + 36;
        drawSearchIcon(g, searchX, searchY, searchFocused || searchHover ? COLOR_TEXT_ACTIVE : COLOR_TEXT_MUTED);

        // 3. Кнопка смены темы
        int themeX = rightX - 88;
        int themeY = y + 14;
        boolean themeHover = mouseX >= themeX - 6 && mouseX <= themeX + 20
                && mouseY >= y + 8 && mouseY <= y + 36;
        drawThemeIcon(g, themeX, themeY, themeHover ? 0xFFFFD166 : accent);
    }

    private void drawPlayerAvatar(GuiGraphicsExtractor g, int ax, int ay, int size) {
        Minecraft mc = Minecraft.getInstance();
        Module.fillRoundedRect(g, ax, ay, size, size, 5, 0xFF2A2736);

        boolean renderedHead = false;
        if (mc.player != null) {
            Identifier skin = getPlayerSkin(mc.player);
            if (skin != null) {
                try {
                    PlayerFaceRenderer.draw(g, skin, ax + 1, ay + 1, size - 2);
                    renderedHead = true;
                } catch (Throwable ignored) {}
            }
        }

        if (!renderedHead) {
            // Резервный отрисовщик аватарки
            String name = (mc.player != null) ? mc.player.getName().getString() : "P";
            String letter = name.isEmpty() ? "P" : name.substring(0, 1).toUpperCase(Locale.ROOT);
            FontHelper.drawCentered(g, this.font, letter, ax + size / 2.0f, ay + size / 2.0f - 4, 0xFFDDD9EA, false);
        }

        // Зеленый индикатор онлайна в правом нижнем углу аватарки
        g.fill(ax + size - 5, ay + size - 5, ax + size, ay + size, 0xFF2BD67B);
        g.fill(ax + size - 4, ay + size - 4, ax + size - 1, ay + size - 1, 0xFFFFFFFF);
    }

    private static Identifier getPlayerSkin(Player player) {
        if (player == null) return null;
        try {
            return player.getSkin().body().texturePath();
        } catch (Throwable t) {
            try {
                return Minecraft.getInstance().getSkinManager().getInsecureSkin(player.getGameProfile()).body().texturePath();
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    private void drawSearchIcon(GuiGraphicsExtractor g, int x, int y, int color) {
        // Чистая 10x10 лупа
        g.fill(x + 2, y,     x + 8, y + 2, color);
        g.fill(x + 2, y + 6, x + 8, y + 8, color);
        g.fill(x,     y + 2, x + 2, y + 6, color);
        g.fill(x + 8, y + 2, x + 10, y + 6, color);
        // Ручка
        g.fill(x + 7, y + 7, x + 11, y + 9, color);
        g.fill(x + 9, y + 9, x + 12, y + 12, color);
    }

    private void drawThemeIcon(GuiGraphicsExtractor g, int x, int y, int color) {
        // Чистая иконка палитры / темы
        g.fill(x + 3, y + 3, x + 9, y + 9, color);
        g.fill(x + 5, y,     x + 7, y + 2, color);
        g.fill(x + 5, y + 10, x + 7, y + 12, color);
        g.fill(x,     y + 5, x + 2, y + 7, color);
        g.fill(x + 10, y + 5, x + 12, y + 7, color);
    }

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
            int bg = hovered ? COLOR_CARD_HOVER : COLOR_CARD_ACTIVE;
            int border = hovered ? accent : COLOR_CARD_BORDER;
            Module.drawBorderedRoundedRect(g, x, y, w, h, CARD_RADIUS, bg, border);
        } else if (hovered) {
            Module.fillRoundedRect(g, x, y, w, h, CARD_RADIUS, COLOR_CARD_DIS_HOVER);
        }

        int textColor = enabled ? COLOR_TEXT_ACTIVE : COLOR_TEXT_DISABLED;
        FontHelper.drawText(g, this.font, m.getName(), x + 14, y + (h - 8) / 2.0f, textColor, false);

        // Кнопка '...' для раскрытия настроек
        int dotsX = x + w - 58;
        int dotsY = y + (h - 8) / 2;
        boolean dotsHover = mouseX >= dotsX - 4 && mouseX <= dotsX + 18
                && mouseY >= y + 4 && mouseY <= y + h - 4;
        FontHelper.drawText(g, this.font, "...", dotsX, dotsY, dotsHover ? COLOR_TEXT_ACTIVE : COLOR_TEXT_DIM, false);

        // Тумблер (Switch)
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

    private void drawViewModelContainerOnce(GuiGraphicsExtractor g, CardLayout parentCard,
                                            ViewModel vm, int accent) {
        int dropdownX = parentCard.x + 4;
        int dropdownY = parentCard.y + parentCard.height;
        int dropdownW = parentCard.width - 8;
        int dropdownH = getSettingsHeight(vm) - 2;

        Module.drawBorderedRoundedRect(g, dropdownX, dropdownY, dropdownW, dropdownH, 8,
                COLOR_SETTINGS_BG, COLOR_SETTINGS_BORD);

        int tabX = dropdownX + 10;
        int tabY = dropdownY + 6;
        int tabTotalW = dropdownW - 20;
        int halfW = tabTotalW / 2;
        int tabH = TAB_HEIGHT;

        if (!offHandTab) {
            Module.fillRoundedRect(g, tabX, tabY, halfW - 2, tabH, 6, accent);
            FontHelper.drawCentered(g, this.font, "Main Hand", tabX + (halfW - 2) / 2.0f, tabY + 7, 0xFFFFFFFF, false);

            Module.fillRoundedRect(g, tabX + halfW + 2, tabY, halfW - 2, tabH, 6, COLOR_TAB_IDLE);
            FontHelper.drawCentered(g, this.font, "Off Hand", tabX + halfW + 2 + (halfW - 2) / 2.0f, tabY + 7, COLOR_TEXT_MUTED, false);
        } else {
            Module.fillRoundedRect(g, tabX, tabY, halfW - 2, tabH, 6, COLOR_TAB_IDLE);
            FontHelper.drawCentered(g, this.font, "Main Hand", tabX + (halfW - 2) / 2.0f, tabY + 7, COLOR_TEXT_MUTED, false);

            Module.fillRoundedRect(g, tabX + halfW + 2, tabY, halfW - 2, tabH, 6, accent);
            FontHelper.drawCentered(g, this.font, "Off Hand", tabX + halfW + 2 + (halfW - 2) / 2.0f, tabY + 7, 0xFFFFFFFF, false);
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

        FontHelper.drawText(g, this.font, labels[sl.index], sl.sliderX, sl.sliderY + 2, COLOR_TEXT_MUTED, false);
        String valStr = String.format(Locale.ROOT, "%.2f", values[sl.index]);
        int valW = FontHelper.textWidth(this.font, valStr);
        FontHelper.drawText(g, this.font, valStr,
                sl.sliderX + sl.sliderWidth - valW, sl.sliderY + 2, COLOR_TEXT_ACTIVE, false);

        Module.fillRoundedRect(g, sl.sliderX, sl.barY, sl.sliderWidth, sl.barHeight, 2, COLOR_SLIDER_TRACK);

        float percent = (values[sl.index] - mins[sl.index]) / (maxs[sl.index] - mins[sl.index]);
        percent = Math.max(0.0f, Math.min(1.0f, percent));
        int fillW = Math.max(2, (int) (sl.sliderWidth * percent));

        Module.fillRoundedRect(g, sl.sliderX, sl.barY, fillW, sl.barHeight, 2, accent);

        int thumbX = sl.sliderX + fillW - 2;
        Module.fillRoundedRect(g, thumbX, sl.barY - 3, 4, sl.barHeight + 6, 2, 0xFFFFFFFF);
    }

    private void drawDock(GuiGraphicsExtractor g, LayoutSnapshot layout,
                          int mouseX, int mouseY, int accent) {
        int dockX = (this.width - DOCK_WIDTH) / 2;
        int dockY = layout.panelY + PANEL_HEIGHT + 10;

        Module.drawBorderedRoundedRect(g, dockX, dockY, DOCK_WIDTH, DOCK_HEIGHT,
                DOCK_RADIUS, COLOR_DOCK_BG, COLOR_DOCK_BORDER);

        Module.Category[] cats = Module.Category.values();
        for (int i = 0; i < 4; i++) {
            int bx = dockX + DOCK_PADDING + i * (DOCK_BUTTON_SIZE + DOCK_GAP);
            int by = dockY + DOCK_PADDING;

            boolean hovered = mouseX >= bx && mouseX <= bx + DOCK_BUTTON_SIZE
                    && mouseY >= by && mouseY <= by + DOCK_BUTTON_SIZE;

            if (i < 3) {
                boolean selected = cats[i] == activeCategory && searchQuery.isEmpty();
                int bg = selected ? accent : (hovered ? 0xFF262236 : 0x00000000);
                if (bg != 0) {
                    Module.fillRoundedRect(g, bx, by, DOCK_BUTTON_SIZE, DOCK_BUTTON_SIZE, 8, bg);
                }
                int iconColor = selected ? 0xFFFFFFFF : COLOR_TEXT_MUTED;
                drawDockCategoryIcon(g, bx + 8, by + 8, i, iconColor);
            } else {
                int bg = hovered ? 0xFF262236 : 0x00000000;
                if (bg != 0) {
                    Module.fillRoundedRect(g, bx, by, DOCK_BUTTON_SIZE, DOCK_BUTTON_SIZE, 8, bg);
                }
                drawThemeIcon(g, bx + 9, by + 9, accent);
            }
        }
    }

    private void drawDockCategoryIcon(GuiGraphicsExtractor g, int x, int y, int index, int color) {
        if (index == 0) {
            // Visuals
            g.fill(x, y + 2, x + 16, y + 4, color);
            g.fill(x + 4, y, x + 8, y + 6, color);
            g.fill(x, y + 10, x + 16, y + 12, color);
            g.fill(x + 10, y + 8, x + 14, y + 14, color);
        } else if (index == 1) {
            // HUD
            g.fill(x, y + 1, x + 6, y + 15, color);
            g.fill(x + 10, y + 1, x + 16, y + 15, color);
            g.fill(x + 2, y + 4, x + 4, y + 12, 0x00000000);
        } else {
            // Utilities
            g.fill(x, y, x + 7, y + 7, color);
            g.fill(x + 9, y, x + 16, y + 7, color);
            g.fill(x, y + 9, x + 7, y + 16, color);
            g.fill(x + 9, y + 9, x + 16, y + 16, color);
        }
    }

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

        // Клик по нижней док-панели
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

        // Клик по шапке
        if (mouseY >= panelY && mouseY <= panelY + HEADER_HEIGHT
                && mouseX >= panelX && mouseX <= panelX + PANEL_WIDTH) {
            int rightX = panelX + PANEL_WIDTH - 16;

            int searchX = rightX - 56;
            boolean clickedSearchIcon = button == InputConstants.MOUSE_BUTTON_LEFT
                    && mouseX >= searchX - 10 && mouseX <= searchX + 24;

            boolean clickedSearchBox = button == InputConstants.MOUSE_BUTTON_LEFT
                    && (searchFocused || !searchQuery.isEmpty())
                    && mouseX >= panelX + 40 && mouseX <= panelX + 40 + 230
                    && mouseY >= panelY + 6 && mouseY <= panelY + 38;

            if (clickedSearchIcon || clickedSearchBox) {
                searchFocused = true;
                return true;
            }

            int themeX = rightX - 88;
            if (button == InputConstants.MOUSE_BUTTON_LEFT
                    && mouseX >= themeX - 6 && mouseX <= themeX + 20) {
                themeIndex = (themeIndex + 1) % ACCENT_COLORS.length;
                return true;
            }

            if (button == InputConstants.MOUSE_BUTTON_LEFT && !searchFocused && searchQuery.isEmpty()) {
                int tabX = panelX + 44;
                for (Module.Category cat : Module.Category.values()) {
                    String label = cat.getDisplayName();
                    int tw = FontHelper.textWidth(this.font, label);
                    if (mouseX >= tabX - 4 && mouseX <= tabX + tw + 4) {
                        activeCategory = cat;
                        scrollY = 0;
                        return true;
                    }
                    tabX += tw + 22;
                }
            }

            searchFocused = false;
            return super.mouseClicked(event, doubleClick);
        }

        // Клик вне области карточек
        if (mouseX < layout.contentLeft - 2 || mouseX > layout.contentRight + 2
                || mouseY < layout.contentTop - 2 || mouseY > layout.contentBottom + 2) {
            searchFocused = false;
            return super.mouseClicked(event, doubleClick);
        }

        searchFocused = false;

        // Клик по табам ViewModel (Main Hand / Off Hand)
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

        // Клик по слайдерам
        for (SliderRowLayout sl : layout.sliders) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT
                    && mouseX >= sl.sliderX && mouseX <= sl.sliderX + sl.sliderWidth
                    && mouseY >= sl.barY - 6 && mouseY <= sl.barY + sl.barHeight + 6) {
                draggingSlider = new DraggingSlider(sl.module, sl.offHand, sl.index, sl.sliderX, sl.sliderWidth);
                updateSlider(draggingSlider, mouseX);
                return true;
            }
        }

        // Клик по карточке модуля (Включение / Раскрытие)
        for (CardLayout card : layout.cards) {
            if (mouseX >= card.x && mouseX <= card.x + card.width
                    && mouseY >= card.y && mouseY <= card.y + card.height) {

                Module m = card.module;

                // ПКМ — раскрыть / скрыть настройки
                if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
                    if (!expandedModules.remove(m)) {
                        expandedModules.add(m);
                    }
                    return true;
                }

                // ЛКМ
                if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                    int dotsX = card.x + card.width - 62;
                    // Клик по троеточию
                    if (mouseX >= dotsX && mouseX <= dotsX + 20) {
                        if (!expandedModules.remove(m)) {
                            expandedModules.add(m);
                        }
                        return true;
                    }
                    // Клик по телу карточки или тумблеру — переключить состояние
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
