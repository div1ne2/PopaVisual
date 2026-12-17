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
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleConsumer;

public class ClickGuiScreen extends Screen {

    private static final int PANEL_WIDTH = 540;
    private static final int PANEL_HEIGHT = 380;
    private static final int PANEL_RADIUS = 12;
    private static final int HEADER_HEIGHT = 60;

    private static final int CONTENT_PADDING_X = 18;
    private static final int CONTENT_PADDING_TOP = 10;
    private static final int CONTENT_PADDING_BOTTOM = 16;
    private static final int COLUMN_GAP = 12;

    private static final int CARD_HEIGHT = 38;
    private static final int CARD_GAP = 8;
    private static final int CARD_RADIUS = 8;

    private static final int TAB_HEIGHT = 22;
    private static final int SLIDER_ROW_HEIGHT = 26;
    private static final int VIEWMODEL_SLIDER_COUNT = 7;

    private static final int DOCK_BUTTON_SIZE = 24;
    private static final int DOCK_GAP = 9;
    private static final int DOCK_PAD_X = 10;
    private static final int DOCK_PAD_Y = 4;
    private static final int DOCK_WIDTH = DOCK_BUTTON_SIZE * 4 + DOCK_GAP * 3 + DOCK_PAD_X * 2;
    private static final int DOCK_HEIGHT = DOCK_BUTTON_SIZE + DOCK_PAD_Y * 2;
    private static final int DOCK_RADIUS = 8;
    private static final int DOCK_OVERLAP = 17;

    private static final int SEARCH_X = 226;
    private static final int SEARCH_Y = 18;
    private static final int SEARCH_WIDTH = 156;
    private static final int SEARCH_HEIGHT = 24;
    private static final int SEARCH_PAD = 10;
    private static final int SEARCH_MAX_LENGTH = 32;

    private static final int COLOR_PANEL_BG       = 0xF2121117;
    private static final int COLOR_SEPARATOR      = 0x14FFFFFF;
    private static final int COLOR_CARD_ACTIVE    = 0xFF1D1A29;
    private static final int COLOR_CARD_BORDER    = 0x1AFFFFFF;
    private static final int COLOR_CARD_BORDER_HV = 0x33FFFFFF;
    private static final int COLOR_SETTINGS_BG    = 0xFF171420;
    private static final int COLOR_SEARCH_BG      = 0xFF1D1A29;

    private static final int COLOR_TEXT_ACTIVE    = 0xFFFFFFFF;
    private static final int COLOR_TEXT_MUTED     = 0xFF6E6B7B;
    private static final int COLOR_TEXT_HOVER     = 0xFF9A97AA;
    private static final int COLOR_TEXT_DIM       = 0xFF4F4B5E;
    private static final int COLOR_DOTS_ON        = 0xFFB8B4C8;

    private static final int COLOR_TOGGLE_OFF_BG  = 0xFF23212C;
    private static final int COLOR_TOGGLE_OFF_DOT = 0xFF5A5768;

    private static final int COLOR_SLIDER_TRACK   = 0xFF2A2736;
    private static final int COLOR_TAB_ACTIVE     = 0xFF2A2736;

    private static final int COLOR_DOCK_BG        = 0xFF1A1824;
    private static final int COLOR_DOCK_BORDER    = 0x18FFFFFF;
    private static final int COLOR_SUN            = 0xFFE68A3E;

    private static final int MODE_ROW_HEIGHT = 24;
    private static final int WP_HEAD_HEIGHT = 46;
    private static final int WP_ROW_HEIGHT = 30;
    private static final int COLOR_ROW_HEIGHT = 36;
    private static final int CHANNEL_ROW_HEIGHT = 16;

    private static final int[] COLOR_PRESETS = {
            0x7B61FF, 0x3B82F6, 0x38E0FF, 0x2DD4BF, 0x6EF06E, 0xFFC14D, 0xFF4D6D, 0xFFFFFF
    };

    public static final int[] ACCENT_COLORS = {
            0xFF7B4DFF,
            0xFF3B82F6,
            0xFF2DD4BF,
            0xFFEC4899
    };

    private static final FontDescription INTER_FONT =
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("popavisuals", "inter"));
    private final Map<String, Component> textCache = new HashMap<>();

    private final Set<Module> expandedModules = new HashSet<>();
    private Module.Category activeCategory = Module.Category.VISUALS;
    private static int themeIndex = 0;
    private Module.BindSetting listening = null;
    private boolean offHandTab = false;
    private double scrollY = 0.0;

    private boolean searchFocused = false;
    private String searchQuery = "";
    private boolean searchSelectAll = false;

    private DraggingSlider draggingSlider = null;

    private DoubleConsumer draggingSetting = null;
    private int settingDragX;
    private int settingDragWidth;

    private record SettingRow(Module.Setting setting, int x, int y, int width) {}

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
        final List<SettingRow> rows = new ArrayList<>();
        Waypoints waypoints;
        int wpX, wpY, wpWidth;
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
        return themeColor();
    }

    /** Текущий акцент темы GUI (используется метками). */
    public static int themeColor() {
        return ACCENT_COLORS[themeIndex % ACCENT_COLORS.length];
    }

    // ---------- Текст (Inter) ----------

    private Component t(String s) {
        Component c = textCache.get(s);
        if (c == null) {
            if (textCache.size() > 512) textCache.clear();
            c = Component.literal(s).withStyle(st -> st.withFont(INTER_FONT));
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

    // ---------- Гладкие примитивы ----------

    private static void rr(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        SmoothIconRenderer.roundedRect(g, x, y, w, h, r, color);
    }

    private static void rrBorder(GuiGraphicsExtractor g, int x, int y, int w, int h, int r,
                                 int fill, int border) {
        SmoothIconRenderer.borderedRoundedRect(g, x, y, w, h, r, fill, border);
    }

    private static void pill(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        SmoothIconRenderer.pill(g, x, y, w, h, color);
    }

    private static void dot(GuiGraphicsExtractor g, int x, int y, int size, int color) {
        SmoothIconRenderer.circle(g, x, y, size, color);
    }

    private static void icon(GuiGraphicsExtractor g, SmoothIconRenderer.Icon icon,
                             int x, int y, int size, int color) {
        SmoothIconRenderer.icon(g, icon, x, y, size, color);
    }

    // ---------- Layout ----------

    private int dockX() {
        return (this.width - DOCK_WIDTH) / 2;
    }

    private int dockY(int panelY) {
        return panelY + PANEL_HEIGHT - DOCK_OVERLAP;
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
                                vm, offHandTab, s, sliderX, rowY, sliderWidth, barY, 4
                        ));
                    }
                } else {
                    int rowY = settingsY + 6;
                    for (Module.Setting setting : m.getSettings()) {
                        if (!setting.isVisible()) continue;
                        snapshot.rows.add(new SettingRow(setting, cardX + 14, rowY, columnWidth - 28));
                        rowY += rowHeight(setting);
                    }
                    if (m instanceof Waypoints wp) {
                        snapshot.waypoints = wp;
                        snapshot.wpX = cardX + 14;
                        snapshot.wpY = rowY;
                        snapshot.wpWidth = columnWidth - 28;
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
        if (m.getSettings().isEmpty()) return 28;
        int height = 14;
        for (Module.Setting setting : m.getSettings()) {
            if (setting.isVisible()) height += rowHeight(setting);
        }
        if (m instanceof Waypoints wp) {
            height += WP_HEAD_HEIGHT + Math.max(1, wp.active().size()) * WP_ROW_HEIGHT;
        }
        return height;
    }

    private static int rowHeight(Module.Setting setting) {
        if (setting instanceof Module.ModeSetting) return MODE_ROW_HEIGHT;
        if (setting instanceof Module.ColorSetting color) {
            return COLOR_ROW_HEIGHT + (color.expanded ? 3 * CHANNEL_ROW_HEIGHT : 0);
        }
        if (setting instanceof Module.BindSetting) return MODE_ROW_HEIGHT;
        return SLIDER_ROW_HEIGHT;
    }

    // ---------- Настройки модулей ----------

    private void drawSettingRow(GuiGraphicsExtractor g, SettingRow row, int accent) {
        int x = row.x();
        int y = row.y();
        int w = row.width();

        if (row.setting() instanceof Module.ModeSetting mode) {
            text(g, mode.name, x, y + 7, COLOR_TEXT_MUTED);
            int boxW = 104;
            int boxX = x + w - boxW;
            rr(g, boxX, y + 2, boxW, 18, 6, COLOR_TAB_ACTIVE);
            text(g, "<", boxX + 7, y + 7, COLOR_TEXT_MUTED);
            text(g, ">", boxX + boxW - 7 - tw(">"), y + 7, COLOR_TEXT_MUTED);
            textC(g, mode.get(), boxX + boxW / 2.0f, y + 7, COLOR_TEXT_ACTIVE);
        } else if (row.setting() instanceof Module.BindSetting bind) {
            text(g, bind.name, x, y + 7, COLOR_TEXT_MUTED);
            boolean waiting = listening == bind;
            int boxW = 104;
            int boxX = x + w - boxW;
            rr(g, boxX, y + 2, boxW, 18, 6, waiting ? accent : COLOR_TAB_ACTIVE);
            textC(g, fit("Bind: [" + (waiting ? "..." : bind.label()) + "]", boxW - 8),
                    boxX + boxW / 2.0f, y + 7, COLOR_TEXT_ACTIVE);
        } else if (row.setting() instanceof Module.SliderSetting slider) {
            text(g, slider.name, x, y + 2, COLOR_TEXT_MUTED);
            String value = String.format(Locale.ROOT, "%.2f", slider.get());
            text(g, value, x + w - tw(value), y + 2, COLOR_TEXT_ACTIVE);
            drawBar(g, x, y + 14, w, slider.percent(), accent);
        } else if (row.setting() instanceof Module.ColorSetting color) {
            text(g, color.name, x, y + 3, COLOR_TEXT_MUTED);
            String label = color.expanded ? "RGB -" : "RGB +";
            text(g, label, x + w - 18 - tw(label), y + 3, COLOR_TEXT_HOVER);
            rr(g, x + w - 12, y + 1, 12, 12, 4, 0xFF000000 | color.get());

            int step = w / COLOR_PRESETS.length;
            for (int i = 0; i < COLOR_PRESETS.length; i++) {
                int px = x + i * step + (step - 12) / 2;
                if (color.get() == COLOR_PRESETS[i]) dot(g, px - 2, y + 18, 16, 0xFFFFFFFF);
                dot(g, px, y + 20, 12, 0xFF000000 | COLOR_PRESETS[i]);
            }

            if (color.expanded) {
                String[] names = {"R", "G", "B"};
                int[] tints = {0xFFFF5C6C, 0xFF5CE08A, 0xFF5C9CFF};
                for (int i = 0; i < 3; i++) {
                    int cy = y + COLOR_ROW_HEIGHT + i * CHANNEL_ROW_HEIGHT;
                    text(g, names[i], x, cy + 2, COLOR_TEXT_MUTED);
                    String value = Integer.toString(color.channel(i));
                    text(g, value, x + w - tw(value), cy + 2, COLOR_TEXT_ACTIVE);
                    drawBar(g, x + 14, cy + 4, w - 40, color.channel(i) / 255.0f, tints[i]);
                }
            }
        }
    }

    private void drawBar(GuiGraphicsExtractor g, int x, int y, int w, float percent, int color) {
        pill(g, x, y, w, 4, COLOR_SLIDER_TRACK);
        int fill = Math.max(4, (int) (w * percent));
        pill(g, x, y, fill, 4, color);
        rr(g, x + fill - 2, y - 3, 4, 10, 2, 0xFFFFFFFF);
    }

    private boolean clickSettingRow(SettingRow row, int mouseX, int mouseY, int button) {
        int x = row.x();
        int y = row.y();
        int w = row.width();
        if (mouseX < x || mouseX > x + w || mouseY < y || mouseY >= y + rowHeight(row.setting())) {
            return false;
        }
        boolean left = button == InputConstants.MOUSE_BUTTON_LEFT;

        if (row.setting() instanceof Module.BindSetting bind) {
            if (left && mouseX >= x + w - 104) listening = bind;
        } else if (row.setting() instanceof Module.ModeSetting mode) {
            if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
                mode.cycle(-1);
            } else if (left) {
                boolean back = mouseX >= x + w - 104 && mouseX < x + w - 80;
                mode.cycle(back ? -1 : 1);
            }
        } else if (left && row.setting() instanceof Module.SliderSetting slider) {
            startSettingDrag(x, w, mouseX, t -> slider.setPercent((float) t));
        } else if (left && row.setting() instanceof Module.ColorSetting color) {
            if (mouseY < y + 16) {
                color.expanded = !color.expanded;
            } else if (mouseY < y + COLOR_ROW_HEIGHT) {
                int index = (mouseX - x) / (w / COLOR_PRESETS.length);
                if (index < COLOR_PRESETS.length) color.set(COLOR_PRESETS[index]);
            } else {
                int channel = Math.min(2, (mouseY - y - COLOR_ROW_HEIGHT) / CHANNEL_ROW_HEIGHT);
                startSettingDrag(x + 14, w - 40, mouseX, t -> color.setChannel(channel, (int) Math.round(t * 255)));
            }
        }
        return true;
    }

    private void startSettingDrag(int x, int width, double mouseX, DoubleConsumer setter) {
        draggingSetting = setter;
        settingDragX = x;
        settingDragWidth = width;
        updateSettingDrag(mouseX);
    }

    private void updateSettingDrag(double mouseX) {
        draggingSetting.accept(Math.max(0.0, Math.min(1.0, (mouseX - settingDragX) / settingDragWidth)));
    }

    // ---------- Менеджер меток ----------

    private String fit(String s, int maxWidth) {
        if (tw(s) <= maxWidth) return s;
        while (!s.isEmpty() && tw(s + "…") > maxWidth) {
            s = s.substring(0, s.offsetByCodePoints(s.length(), -1));
        }
        return s + "…";
    }

    private static boolean inside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void drawWaypoints(GuiGraphicsExtractor g, LayoutSnapshot layout,
                               int mouseX, int mouseY, int accent) {
        Waypoints module = layout.waypoints;
        if (module == null) return;
        int x = layout.wpX;
        int y = layout.wpY;
        int w = layout.wpWidth;
        int half = (w - 6) / 2;
        List<Waypoint> list = module.active();

        rr(g, x, y + 2, half, 20, 6, inside(mouseX, mouseY, x, y + 2, half, 20) ? accent : COLOR_TAB_ACTIVE);
        textC(g, "+ Add My Pos", x + half / 2.0f, y + 8, COLOR_TEXT_ACTIVE);
        int clearX = x + half + 6;
        rr(g, clearX, y + 2, half, 20, 6,
                inside(mouseX, mouseY, clearX, y + 2, half, 20) ? 0xFF8A3345 : COLOR_TAB_ACTIVE);
        textC(g, "Clear All", clearX + half / 2.0f, y + 8, COLOR_TEXT_ACTIVE);

        text(g, "Waypoints: " + list.size(), x, y + 30, COLOR_TEXT_DIM);

        int rowY = y + WP_HEAD_HEIGHT - 4;
        if (list.isEmpty()) {
            textC(g, "No waypoints yet", x + w / 2.0f, rowY + 10, COLOR_TEXT_DIM);
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        for (Waypoint wp : list) {
            rr(g, x, rowY, w, WP_ROW_HEIGHT - 3, 6, COLOR_CARD_ACTIVE);

            // иконка: клик меняет тип
            if (inside(mouseX, mouseY, x + 3, rowY + 3, 20, 20)) {
                rr(g, x + 3, rowY + 3, 20, 20, 5, COLOR_TAB_ACTIVE);
            }
            WaypointIcons.draw(g, wp.type, x + 7, rowY + 7, 12, 0xFF000000 | module.color(wp.type));

            var pos = wp.position();
            String info = (int) Math.floor(pos.x) + " " + (int) Math.floor(pos.y) + " " + (int) Math.floor(pos.z);
            if (mc.player != null && mc.level != null) {
                info += wp.dimension == mc.level.dimension()
                        ? " · " + Math.round(mc.player.position().distanceTo(pos)) + "m"
                        : " · other dim";
            }
            text(g, fit(wp.name, w - 72), x + 27, rowY + 4, wp.visible ? COLOR_TEXT_ACTIVE : COLOR_TEXT_MUTED);
            text(g, fit(info, w - 72), x + 27, rowY + 15, COLOR_TEXT_MUTED);

            // чекбокс видимости
            int checkX = x + w - 40;
            rr(g, checkX, rowY + 7, 13, 13, 4, wp.visible ? accent : COLOR_TOGGLE_OFF_BG);
            if (wp.visible) dot(g, checkX + 3, rowY + 10, 7, 0xFFFFFFFF);

            int removeX = x + w - 16;
            textC(g, "X", removeX + 4, rowY + 9,
                    inside(mouseX, mouseY, removeX - 4, rowY + 4, 18, 19) ? 0xFFFF4D6A : COLOR_TEXT_MUTED);
            rowY += WP_ROW_HEIGHT;
        }
    }

    private boolean clickWaypoints(LayoutSnapshot layout, int mouseX, int mouseY) {
        Waypoints module = layout.waypoints;
        if (module == null) return false;
        int x = layout.wpX;
        int y = layout.wpY;
        int w = layout.wpWidth;
        int half = (w - 6) / 2;
        List<Waypoint> list = module.active();
        int height = WP_HEAD_HEIGHT + Math.max(1, list.size()) * WP_ROW_HEIGHT;
        if (!inside(mouseX, mouseY, x, y, w, height)) return false;

        if (inside(mouseX, mouseY, x, y + 2, half, 20)) {
            module.addMyPosition();
            return true;
        }
        if (inside(mouseX, mouseY, x + half + 6, y + 2, half, 20)) {
            module.removeAll();
            return true;
        }

        int rowY = y + WP_HEAD_HEIGHT - 4;
        for (Waypoint wp : list) {
            if (inside(mouseX, mouseY, x + 3, rowY + 3, 20, 20)) wp.cycleType();
            else if (inside(mouseX, mouseY, x + w - 44, rowY + 3, 21, 21)) wp.visible = !wp.visible;
            else if (inside(mouseX, mouseY, x + w - 20, rowY + 3, 20, 21)) wp.remove();
            rowY += WP_ROW_HEIGHT;
        }
        return true;
    }

    // ---------- Поиск ----------

    private void setSearchFocused(boolean focused) {
        searchSelectAll = false;
        if (searchFocused == focused) return;
        searchFocused = focused;
        // 26.3 (SDL3): без этого игра не присылает charTyped
        if (focused) {
            Minecraft.getInstance().textInputManager().startTextInput(this);
        } else {
            Minecraft.getInstance().textInputManager().stopTextInput(this);
        }
    }

    private void setSearchQuery(String query) {
        searchQuery = query;
        searchSelectAll = false;
        scrollY = 0;
    }

    private void insertSearchText(String input) {
        StringBuilder result = new StringBuilder(searchSelectAll ? "" : searchQuery);
        input.codePoints()
                .filter(cp -> cp >= 32 && cp != 127)
                .forEach(cp -> {
                    if (result.length() + Character.charCount(cp) <= SEARCH_MAX_LENGTH) {
                        result.appendCodePoint(cp);
                    }
                });
        setSearchQuery(result.toString());
    }

    private boolean isOverSearch(int mouseX, int mouseY, int panelX, int panelY) {
        int boxX = panelX + SEARCH_X;
        int boxY = panelY + SEARCH_Y;
        boolean overBox = mouseX >= boxX && mouseX <= boxX + SEARCH_WIDTH
                && mouseY >= boxY && mouseY <= boxY + SEARCH_HEIGHT;
        int iconX = panelX + PANEL_WIDTH - 22 - 92;
        return overBox || iconHover(mouseX, mouseY, iconX, panelY);
    }

    private void drawSearchField(GuiGraphicsExtractor g, int panelX, int panelY, int accent) {
        int boxX = panelX + SEARCH_X;
        int boxY = panelY + SEARCH_Y;
        rr(g, boxX, boxY, SEARCH_WIDTH, SEARCH_HEIGHT, 7, COLOR_SEARCH_BG);

        int textX = boxX + SEARCH_PAD;
        int textY = boxY + 8;

        // Длинный запрос: показываем конец строки, чтобы курсор не выходил за поле
        String visible = searchQuery;
        while (!visible.isEmpty() && tw(visible) > SEARCH_WIDTH - SEARCH_PAD * 2 - 2) {
            visible = visible.substring(Character.charCount(visible.codePointAt(0)));
        }

        if (searchQuery.isEmpty()) {
            int hintX = searchFocused ? textX + 3 : textX;
            text(g, "Search modules...", hintX, textY, COLOR_TEXT_MUTED);
        } else {
            if (searchSelectAll) {
                g.fill(textX - 1, textY - 2, textX + tw(visible) + 1, textY + 10,
                        (accent & 0x00FFFFFF) | 0x80000000);
            }
            text(g, visible, textX, textY, COLOR_TEXT_ACTIVE);
        }

        if (searchFocused && (System.currentTimeMillis() / 500L) % 2L == 0L) {
            int cursorX = textX + tw(visible);
            g.fill(cursorX, textY - 1, cursorX + 1, textY + 9, COLOR_TEXT_ACTIVE);
        }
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

        rr(graphics, layout.panelX, layout.panelY, PANEL_WIDTH, PANEL_HEIGHT,
                PANEL_RADIUS, COLOR_PANEL_BG);

        drawHeader(graphics, layout, mouseX, mouseY, accent);
        graphics.fill(layout.panelX + 1, layout.panelY + HEADER_HEIGHT,
                layout.panelX + PANEL_WIDTH - 1, layout.panelY + HEADER_HEIGHT + 1, COLOR_SEPARATOR);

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
                    drawViewModelContainerOnce(graphics, card, vm);
                } else if (card.module.getSettings().isEmpty()) {
                    drawEmptySettings(graphics, card);
                } else {
                    rr(graphics, card.x + 4, card.y + card.height, card.width - 8,
                            getSettingsHeight(card.module) - 2, 8, COLOR_SETTINGS_BG);
                }
            }
            for (SliderRowLayout sl : layout.sliders) {
                drawViewModelSliderOnly(graphics, sl, accent);
            }
            for (SettingRow row : layout.rows) {
                drawSettingRow(graphics, row, accent);
            }
            drawWaypoints(graphics, layout, mouseX, mouseY, accent);
        }

        graphics.disableScissor();

        drawDock(graphics, layout, mouseX, mouseY, accent);
    }

    private boolean iconHover(int mouseX, int mouseY, int iconX, int panelY) {
        return mouseX >= iconX - 7 && mouseX <= iconX + 19
                && mouseY >= panelY + 8 && mouseY <= panelY + HEADER_HEIGHT - 8;
    }

    private void drawHeader(GuiGraphicsExtractor g, LayoutSnapshot layout,
                            int mouseX, int mouseY, int accent) {
        int x = layout.panelX;
        int y = layout.panelY;

        icon(g, SmoothIconRenderer.Icon.PULSE_LOGO, x + 21, y + 20, 20, accent);

        int tabX = x + 56;
        int textY = y + (HEADER_HEIGHT - 8) / 2;
        for (Module.Category cat : Module.Category.values()) {
            String label = cat.getDisplayName();
            int w = tw(label);
            boolean active = cat == activeCategory && searchQuery.isEmpty();
            boolean hovered = mouseX >= tabX - 4 && mouseX <= tabX + w + 4
                    && mouseY >= y + 8 && mouseY <= y + HEADER_HEIGHT - 8;
            int color = active ? COLOR_TEXT_ACTIVE : (hovered ? COLOR_TEXT_HOVER : COLOR_TEXT_MUTED);
            text(g, label, tabX, textY, color);
            tabX += w + 22;
        }

        drawSearchField(g, x, y, accent);

        int rightX = x + PANEL_WIDTH - 22;
        int iconY = y + 24;

        int themeX = rightX - 120;
        int searchX = rightX - 92;
        int settingsX = rightX - 64;

        icon(g, SmoothIconRenderer.Icon.SUN, themeX - 2, iconY - 2, 16,
                iconHover(mouseX, mouseY, themeX, y) ? 0xFFFFA85C : COLOR_SUN);
        icon(g, SmoothIconRenderer.Icon.SEARCH, searchX - 1, iconY - 1, 14,
                (searchFocused || iconHover(mouseX, mouseY, searchX, y)) ? COLOR_TEXT_ACTIVE : COLOR_TEXT_MUTED);
        icon(g, SmoothIconRenderer.Icon.SETTINGS, settingsX - 1, iconY - 1, 14,
                iconHover(mouseX, mouseY, settingsX, y) ? COLOR_TEXT_ACTIVE : COLOR_TEXT_MUTED);

        drawPlayerHead(g, rightX - 26, y + 19, 22);
    }

    private void drawPlayerHead(GuiGraphicsExtractor g, int ax, int ay, int size) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            PlayerFaceExtractor.extractRenderState(g, mc.player.getSkin(), ax, ay, size);
        } else {
            rr(g, ax, ay, size, size, 5, COLOR_TOGGLE_OFF_BG);
        }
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
            rrBorder(g, x, y, w, h, CARD_RADIUS, COLOR_CARD_ACTIVE,
                    hovered ? COLOR_CARD_BORDER_HV : COLOR_CARD_BORDER);
        }

        int textColor = enabled ? COLOR_TEXT_ACTIVE : (hovered ? COLOR_TEXT_HOVER : COLOR_TEXT_MUTED);
        text(g, m.getName(), x + 16, y + (h - 8) / 2.0f, textColor);

        int dotsX = x + w - 62;
        boolean dotsHover = mouseX >= dotsX - 4 && mouseX <= dotsX + 18
                && mouseY >= y + 4 && mouseY <= y + h - 4;
        int dotsColor = dotsHover ? COLOR_TEXT_ACTIVE : (enabled ? COLOR_DOTS_ON : COLOR_TEXT_MUTED);

        int dotSize = 4;
        int dotStep = 6;
        int dotY = y + (h - dotSize) / 2;
        for (int i = 0; i < 3; i++) {
            dot(g, dotsX - 1 + i * dotStep, dotY, dotSize, dotsColor);
        }

        int toggleW = 26;
        int toggleH = 14;
        int toggleX = x + w - toggleW - 14;
        int toggleY = y + (h - toggleH) / 2;

        if (enabled) {
            pill(g, toggleX, toggleY, toggleW, toggleH, accent);
            dot(g, toggleX + toggleW - 12, toggleY + 2, 10, 0xFFFFFFFF);
        } else {
            pill(g, toggleX, toggleY, toggleW, toggleH, COLOR_TOGGLE_OFF_BG);
            dot(g, toggleX + 2, toggleY + 2, 10, COLOR_TOGGLE_OFF_DOT);
        }
    }

    private void drawEmptySettings(GuiGraphicsExtractor g, CardLayout card) {
        int dx = card.x + 4;
        int dy = card.y + card.height;
        int dw = card.width - 8;
        int dh = getSettingsHeight(card.module) - 2;
        rr(g, dx, dy, dw, dh, 8, COLOR_SETTINGS_BG);
        textC(g, "No settings", dx + dw / 2.0f, dy + (dh - 8) / 2.0f, COLOR_TEXT_DIM);
    }

    private void drawViewModelContainerOnce(GuiGraphicsExtractor g, CardLayout parentCard, ViewModel vm) {
        int dropdownX = parentCard.x + 4;
        int dropdownY = parentCard.y + parentCard.height;
        int dropdownW = parentCard.width - 8;
        int dropdownH = getSettingsHeight(vm) - 2;

        rr(g, dropdownX, dropdownY, dropdownW, dropdownH, 8, COLOR_SETTINGS_BG);

        int tabX = dropdownX + 10;
        int tabY = dropdownY + 6;
        int tabTotalW = dropdownW - 20;
        int halfW = tabTotalW / 2;
        int tabH = TAB_HEIGHT;
        int textY = tabY + (tabH - 8) / 2;

        int leftCx = tabX + (halfW - 2) / 2;
        int rightCx = tabX + halfW + 2 + (halfW - 2) / 2;

        if (!offHandTab) {
            rr(g, tabX, tabY, halfW - 2, tabH, 6, COLOR_TAB_ACTIVE);
            textC(g, "Main Hand", leftCx, textY, COLOR_TEXT_ACTIVE);
            textC(g, "Off Hand", rightCx, textY, COLOR_TEXT_MUTED);
        } else {
            rr(g, tabX + halfW + 2, tabY, halfW - 2, tabH, 6, COLOR_TAB_ACTIVE);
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

        pill(g, sl.sliderX, sl.barY, sl.sliderWidth, sl.barHeight, COLOR_SLIDER_TRACK);

        float percent = (values[sl.index] - mins[sl.index]) / (maxs[sl.index] - mins[sl.index]);
        percent = Math.max(0.0f, Math.min(1.0f, percent));
        int fillW = Math.max(sl.barHeight, (int) (sl.sliderWidth * percent));

        pill(g, sl.sliderX, sl.barY, fillW, sl.barHeight, accent);
        rr(g, sl.sliderX + fillW - 2, sl.barY - 3, 4, sl.barHeight + 6, 2, 0xFFFFFFFF);
    }

    // ---------- Dock ----------

    private void drawDock(GuiGraphicsExtractor g, LayoutSnapshot layout,
                          int mouseX, int mouseY, int accent) {
        int dockX = dockX();
        int dockY = dockY(layout.panelY);

        rrBorder(g, dockX, dockY, DOCK_WIDTH, DOCK_HEIGHT, DOCK_RADIUS,
                COLOR_DOCK_BG, COLOR_DOCK_BORDER);

        Module.Category[] cats = Module.Category.values();
        SmoothIconRenderer.Icon[] dockIcons = {
                SmoothIconRenderer.Icon.DOCK_SLIDERS,
                SmoothIconRenderer.Icon.DOCK_LAYOUT,
                SmoothIconRenderer.Icon.DOCK_PRESETS,
                SmoothIconRenderer.Icon.DOCK_CONTRAST
        };

        for (int i = 0; i < 4; i++) {
            int bx = dockX + DOCK_PAD_X + i * (DOCK_BUTTON_SIZE + DOCK_GAP);
            int by = dockY + DOCK_PAD_Y;

            boolean hovered = mouseX >= bx && mouseX <= bx + DOCK_BUTTON_SIZE
                    && mouseY >= by && mouseY <= by + DOCK_BUTTON_SIZE;

            int iconSize = 16;
            int ix = bx + (DOCK_BUTTON_SIZE - iconSize) / 2;
            int iy = by + (DOCK_BUTTON_SIZE - iconSize) / 2;

            if (i < 3) {
                boolean selected = cats[i] == activeCategory && searchQuery.isEmpty();
                if (selected) {
                    rr(g, bx, by, DOCK_BUTTON_SIZE, DOCK_BUTTON_SIZE, 6, accent);
                }
                int iconColor = selected ? 0xFFFFFFFF : (hovered ? COLOR_TEXT_ACTIVE : COLOR_TEXT_MUTED);
                icon(g, dockIcons[i], ix, iy, iconSize, iconColor);
            } else {
                icon(g, dockIcons[i], ix, iy, iconSize, hovered ? COLOR_TEXT_ACTIVE : COLOR_TEXT_MUTED);
            }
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
        boolean left = button == InputConstants.MOUSE_BUTTON_LEFT;

        // ожидание бинда перехватывает любую кнопку мыши
        if (listening != null) {
            listening.bind(InputConstants.Type.MOUSE.getOrCreate(button));
            listening = null;
            return true;
        }

        int panelX = layout.panelX;
        int panelY = layout.panelY;
        int dockX = dockX();
        int dockY = dockY(panelY);

        boolean insidePanel = mouseX >= panelX && mouseX <= panelX + PANEL_WIDTH
                && mouseY >= panelY && mouseY <= panelY + PANEL_HEIGHT;
        boolean insideDock = mouseX >= dockX && mouseX <= dockX + DOCK_WIDTH
                && mouseY >= dockY && mouseY <= dockY + DOCK_HEIGHT;

        if (left && isOverSearch(mouseX, mouseY, panelX, panelY)) {
            setSearchFocused(true);
            searchSelectAll = false;
            return true;
        }
        setSearchFocused(false);

        if (insideDock) {
            if (left) {
                Module.Category[] cats = Module.Category.values();
                for (int i = 0; i < 4; i++) {
                    int bx = dockX + DOCK_PAD_X + i * (DOCK_BUTTON_SIZE + DOCK_GAP);
                    int by = dockY + DOCK_PAD_Y;
                    if (mouseX >= bx && mouseX <= bx + DOCK_BUTTON_SIZE
                            && mouseY >= by && mouseY <= by + DOCK_BUTTON_SIZE) {
                        if (i < 3) {
                            activeCategory = cats[i];
                            setSearchQuery("");
                        } else {
                            themeIndex = (themeIndex + 1) % ACCENT_COLORS.length;
                        }
                        return true;
                    }
                }
            }
            return true;
        }

        if (!insidePanel) {
            if (HudDragManager.onMouseClicked(event.x(), event.y(), event.button())) {
                return true;
            }
            return super.mouseClicked(event, doubleClick);
        }

        if (mouseY >= panelY && mouseY <= panelY + HEADER_HEIGHT) {
            int rightX = panelX + PANEL_WIDTH - 22;
            int themeX = rightX - 120;
            int settingsX = rightX - 64;

            if (left && iconHover(mouseX, mouseY, themeX, panelY)) {
                themeIndex = (themeIndex + 1) % ACCENT_COLORS.length;
                return true;
            }

            if (left && iconHover(mouseX, mouseY, settingsX, panelY)) {
                toggleAllSettings();
                return true;
            }

            if (left) {
                int tabX = panelX + 56;
                for (Module.Category cat : Module.Category.values()) {
                    int w = tw(cat.getDisplayName());
                    if (mouseX >= tabX - 4 && mouseX <= tabX + w + 4) {
                        activeCategory = cat;
                        setSearchQuery("");
                        return true;
                    }
                    tabX += w + 22;
                }
            }

            return super.mouseClicked(event, doubleClick);
        }

        if (mouseX < layout.contentLeft - 2 || mouseX > layout.contentRight + 2
                || mouseY < layout.contentTop - 2 || mouseY > layout.contentBottom + 2) {
            return super.mouseClicked(event, doubleClick);
        }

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

                if (left
                        && mouseX >= tabX && mouseX <= tabX + tabTotalW
                        && mouseY >= tabY && mouseY <= tabY + TAB_HEIGHT) {
                    offHandTab = mouseX >= tabX + halfW;
                    return true;
                }
            }
        }

        for (SliderRowLayout sl : layout.sliders) {
            if (left
                    && mouseX >= sl.sliderX && mouseX <= sl.sliderX + sl.sliderWidth
                    && mouseY >= sl.barY - 6 && mouseY <= sl.barY + sl.barHeight + 6) {
                draggingSlider = new DraggingSlider(sl.module, sl.offHand, sl.index, sl.sliderX, sl.sliderWidth);
                updateSlider(draggingSlider, mouseX);
                return true;
            }
        }

        for (SettingRow row : layout.rows) {
            if (clickSettingRow(row, mouseX, mouseY, button)) return true;
        }
        if (left && clickWaypoints(layout, mouseX, mouseY)) return true;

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

                if (left) {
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
        if (draggingSetting != null) {
            updateSettingDrag(event.x());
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
        if (draggingSetting != null) {
            draggingSetting = null;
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
        if (!searchFocused) {
            return super.charTyped(event);
        }
        insertSearchText(Character.toString(event.codepoint()));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (listening != null) {
            // Esc: отмена, Delete: снять бинд
            if (!event.isEscape()) {
                listening.bind(event.key() == InputConstants.KEY_DELETE
                        ? InputConstants.UNKNOWN
                        : InputConstants.getKey(event));
            }
            listening = null;
            return true;
        }
        if (!searchFocused) {
            return super.keyPressed(event);
        }

        if (event.isEscape()) {
            if (!searchQuery.isEmpty()) {
                setSearchQuery("");
                return true;
            }
            setSearchFocused(false);
            return super.keyPressed(event);
        }
        if (event.isConfirmation()) {
            setSearchFocused(false);
            return true;
        }
        if (event.isSelectAll()) {
            searchSelectAll = !searchQuery.isEmpty();
            return true;
        }
        if (event.isPaste()) {
            String clipboard = Minecraft.getInstance().keyboardHandler.getClipboard();
            if (!clipboard.isEmpty()) {
                insertSearchText(clipboard);
            }
            return true;
        }
        if (event.key() == InputConstants.KEY_BACKSPACE) {
            if (searchSelectAll) {
                setSearchQuery("");
            } else if (!searchQuery.isEmpty()) {
                int end = searchQuery.offsetByCodePoints(searchQuery.length(), -1);
                setSearchQuery(searchQuery.substring(0, end));
            }
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        setSearchFocused(false);
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
