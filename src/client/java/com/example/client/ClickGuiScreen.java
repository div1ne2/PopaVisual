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
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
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
    private static final int SEARCH_WIDTH = 130;
    private static final int SEARCH_HEIGHT = 24;
    private static final int SEARCH_PAD = 10;
    private static final int SEARCH_MAX_LENGTH = 32;

    private static int COLOR_PANEL_BG = 0xF2121117;
    private static int COLOR_SEPARATOR = 0x14FFFFFF;
    private static int COLOR_CARD_ACTIVE = 0xFF1D1A29;
    private static int COLOR_CARD_BORDER = 0x1AFFFFFF;
    private static int COLOR_CARD_BORDER_HV = 0x33FFFFFF;
    private static int COLOR_SETTINGS_BG = 0xFF171420;
    private static int COLOR_SEARCH_BG = 0xFF1D1A29;

    private static int COLOR_TEXT_ACTIVE = 0xFFFFFFFF;
    private static int COLOR_TEXT_MUTED = 0xFF6E6B7B;
    private static int COLOR_TEXT_HOVER = 0xFF9A97AA;
    private static int COLOR_TEXT_DIM = 0xFF4F4B5E;
    private static int COLOR_DOTS_ON = 0xFFB8B4C8;

    private static int COLOR_TOGGLE_OFF_BG = 0xFF23212C;
    private static int COLOR_TOGGLE_OFF_DOT = 0xFF5A5768;

    private static int COLOR_SLIDER_TRACK = 0xFF2A2736;
    private static int COLOR_TAB_ACTIVE = 0xFF2A2736;

    private static int COLOR_DOCK_BG = 0xFF1A1824;
    private static int COLOR_DOCK_BORDER = 0x18FFFFFF;
    private static int COLOR_SUN = 0xFFE68A3E;

    private static final int MODE_ROW_HEIGHT = 24;
    private static final int WP_HEAD_HEIGHT = 46;
    private static final int WP_ROW_HEIGHT = 30;

    private static final int PICKER_W = 156;
    private static final int PICKER_H = 194;
    private static final int PICKER_INNER = PICKER_W - 16;
    private static final int SV_H = 80;
    private static final int SV_Y = 22;
    private static final int HUE_Y = SV_Y + SV_H + 6;
    private static final int ALPHA_Y = HUE_Y + 14;
    private static final int MODE_Y = ALPHA_Y + 14;
    private static final int PRESET_Y = MODE_Y + 22;
    private static final int HEX_Y = PRESET_Y + 18;
    private static final String[] COLOR_MODES = {"Static", "Rainbow", "Wave"};
    private static final Module.ColorSetting ACCENT = new Module.ColorSetting("Theme Accent", 0x7B61FF);

    private static final int[] COLOR_PRESETS = {
            0x7B61FF, 0x3B82F6, 0x38E0FF, 0x2DD4BF, 0x6EF06E, 0xFFC14D, 0xFF4D6D, 0xFFFFFF
    };

    private static final Module.Category[] CATEGORIES = Module.Category.values();
    private static final SmoothIconRenderer.Icon[] DOCK_ICONS = {
            SmoothIconRenderer.Icon.DOCK_SLIDERS,
            SmoothIconRenderer.Icon.DOCK_LAYOUT,
            SmoothIconRenderer.Icon.DOCK_PRESETS,
            SmoothIconRenderer.Icon.DOCK_CONTRAST
    };
    private static final String[] MAIN_LABELS =
            {"Offset X", "Offset Y", "Offset Z", "Main Scale", "Rot X", "Rot Y", "Rot Z"};
    private static final String[] OFF_LABELS =
            {"Offset X", "Offset Y", "Offset Z", "Off Scale", "Rot X", "Rot Y", "Rot Z"};
    private static final int TEXT_CACHE_LIMIT = 512;

    private static final FontDescription INTER_FONT =
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("popavisuals", "inter"));

    /** Компонент и его ширина считаются один раз на строку. */
    private static final class Label {
        final Component component;
        int width = -1;

        Label(Component component) {
            this.component = component;
        }
    }

    private final Map<String, Label> textCache = new LinkedHashMap<>(128, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Label> eldest) {
            return size() > TEXT_CACHE_LIMIT;
        }
    };
    private final Map<String, String> rowFitCache = new HashMap<>();
    private final Map<String, String> bindFitCache = new HashMap<>();
    private final Map<Module.BindSetting, String> bindLabels = new HashMap<>();
    private final Map<Waypoint, WaypointInfo> waypointInfo = new IdentityHashMap<>();
    private final ValueText[] viewModelText = new ValueText[VIEWMODEL_SLIDER_COUNT];
    private int shownWaypointCount = -1;
    private String waypointCountText;

    private final Set<Module> expandedModules = new HashSet<>();
    private Module.Category activeCategory = Module.Category.VISUALS;
    private Module.BindSetting listening = null;
    private boolean offHandTab = false;
    private double scrollY = 0.0;

    private boolean searchFocused = false;
    private String searchQuery = "";
    private String searchNeedle = "";
    private String searchVisible;
    private boolean searchSelectAll = false;

    private DraggingSlider draggingSlider = null;

    private DoubleConsumer draggingSetting = null;
    private int settingDragX;
    private int settingDragWidth;

    /** Строка значения с двумя знаками: форматируется только при изменении. */
    private static final class ValueText {
        private int bits;
        private String text;

        String of(float value) {
            int b = Float.floatToIntBits(value);
            if (text == null || b != bits) {
                bits = b;
                text = String.format(Locale.ROOT, "%.2f", value);
            }
            return text;
        }
    }

    private static final class WaypointInfo {
        int x, y, z;
        long meters;
        String text;
    }

    private static final class SettingRow {
        int clip;
        Module.Setting setting;
        int x, y, width;
        final ValueText value = new ValueText();
        int hexBits = -1;
        String hex;
    }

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

    private static final class SliderRowLayout {
        int clip;
        ViewModel module;
        boolean offHand;
        int index;
        int sliderX;
        int sliderY;
        int sliderWidth;
        int barY;
        int barHeight;
    }

    private static final class CardLayout {
        boolean open;
        Module module;
        int x;
        int y;
        int width;
        int height;
        int settingsHeight;
        boolean expanded;
    }

    /** Один экземпляр на экран: объекты строк и карточек берутся из пулов. */
    private static final class Layout {
        int panelX;
        int panelY;
        int contentLeft;
        int contentRight;
        int contentTop;
        int contentBottom;
        int maxScroll;
        final List<CardLayout> cards = new ArrayList<>();
        final List<SliderRowLayout> sliders = new ArrayList<>();
        final List<SettingRow> rows = new ArrayList<>();
        final List<CardLayout> cardPool = new ArrayList<>();
        final List<SliderRowLayout> sliderPool = new ArrayList<>();
        final List<SettingRow> rowPool = new ArrayList<>();
        Waypoints waypoints;
        List<Waypoint> waypointList;
        int wpX, wpY, wpWidth;
        boolean friends;
        List<String> friendNames;
        List<String> nearby;
        int frX, frY, frWidth;

        void clear() {
            cards.clear();
            sliders.clear();
            rows.clear();
            waypoints = null;
            waypointList = null;
            friends = false;
        }

        CardLayout card() {
            if (cards.size() == cardPool.size()) cardPool.add(new CardLayout());
            CardLayout c = cardPool.get(cards.size());
            cards.add(c);
            return c;
        }

        SliderRowLayout slider() {
            if (sliders.size() == sliderPool.size()) sliderPool.add(new SliderRowLayout());
            SliderRowLayout s = sliderPool.get(sliders.size());
            sliders.add(s);
            return s;
        }

        SettingRow row() {
            if (rows.size() == rowPool.size()) rowPool.add(new SettingRow());
            SettingRow r = rowPool.get(rows.size());
            rows.add(r);
            return r;
        }
    }

    private final Layout layoutCache = new Layout();
    private final long openedAt = System.nanoTime();
    private final Map<Module, Float> expandAnim = new HashMap<>();
    private double scrollTarget;
    private long animNano = System.nanoTime();
    private final List<Module> filtered = new ArrayList<>();

    /** Открытая палитра: null — закрыта. */
    private Module.ColorSetting picker;
    private int pickerX, pickerY;
    /** 0 — нет, 1 — квадрат S/B, 2 — спектр, 3 — прозрачность. */
    private int pickerDrag;
    private int pickerHexBits = -1;
    private String pickerHex;

    public ClickGuiScreen() {
        super(Component.literal("PopaVisuals"));
        for (int i = 0; i < viewModelText.length; i++) viewModelText[i] = new ValueText();
    }

    public int accentColor() {
        return themeColor();
    }

    // ---------- Тема и палитра ----------

    public enum Palette {
        PURPLE("Purple", 0xFF7B61FF, 0xFFB45CFF),
        CYBER("Cyber Blue", 0xFF2F8CFF, 0xFF36E0FF),
        EMERALD("Emerald", 0xFF14B86E, 0xFF5CEBA8),
        CRIMSON("Crimson", 0xFFE5304F, 0xFFFF6B81),
        SUNSET("Sunset", 0xFFFF7A2F, 0xFFFF4D8D),
        RAINBOW("Rainbow", 0, 0),
        CUSTOM("Custom", 0, 0);

        public final String title;
        private final int primary, secondary;

        Palette(String title, int primary, int secondary) {
            this.title = title;
            this.primary = primary;
            this.secondary = secondary;
        }
    }

    /** Тёмные и светлые значения в одном порядке с refreshColors(). */
    private static final int[] DARK = {0xDC101016, 0x20FFFFFF, 0x26FFFFFF, 0x1AFFFFFF, 0x40FFFFFF, 0x30000000, 0x24FFFFFF, 0xFFFFFFFF, 0xFFA09DB0, 0xFFC9C6D8, 0xFF807C92, 0xFFD0CCE0, 0x40000000, 0xFFA09DB0, 0x40FFFFFF, 0x28FFFFFF, 0xFF1A1824, 0x28FFFFFF, 0xFFE68A3E};
    private static final int[] LIGHT = {0xEBF0F2F8, 0x221A1C2E, 0x90FFFFFF, 0x1F1A1C2E, 0x401A1C2E, 0x141A1C2E, 0x70FFFFFF, 0xFF17182A, 0xFF50536A, 0xFF33364A, 0xFF74778A, 0xFF454860, 0x301A1C2E, 0xFFFFFFFF, 0x301A1C2E, 0x221A1C2E, 0xFFF4F5FB, 0x1F1A1C2E, 0xFFD9772B};

    private static boolean lightMode = false;
    private static Palette palette = Palette.PURPLE;
    private static float themeT = 0.0f;
    private static long themeNano = 0L;

    public static boolean isLightMode() { return lightMode; }

    public static void setLightMode(boolean light) { lightMode = light; }

    public static Palette palette() { return palette; }

    public static void setPalette(String name) {
        for (Palette p : Palette.values()) {
            if (p.name().equalsIgnoreCase(name)) palette = p;
        }
    }

    public static Module.ColorSetting accentSetting() {
        return ACCENT;
    }

    /** 0 — тёмная тема, 1 — светлая; меняется плавно. */
    public static float lightAmount() {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - themeNano) / 1_000_000_000.0f);
        themeNano = now;
        float goal = lightMode ? 1.0f : 0.0f;
        themeT += (goal - themeT) * (1.0f - (float) Math.exp(-12.0f * dt));
        if (Math.abs(goal - themeT) < 0.005f) themeT = goal;
        return themeT;
    }

    public static int mix(int a, int b, float t) {
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int ca = (a >>> shift) & 0xFF;
            int cb = (b >>> shift) & 0xFF;
            result |= Math.round(ca + (cb - ca) * t) << shift;
        }
        return result;
    }

    private static int rainbow(float offset) {
        float hue = (System.currentTimeMillis() % 6000L) / 6000.0f + offset;
        return 0xFF000000 | java.awt.Color.HSBtoRGB(hue, 0.6f, 1.0f);
    }

    /** Текущий акцент палитры (используется метками, HUD и эффектами). */
    public static int themeColor() {
        if (palette == Palette.CUSTOM) {
            // минимальная непрозрачность, чтобы интерфейс не исчез полностью
            return (Math.max(64, ACCENT.alpha()) << 24) | ACCENT.get();
        }
        return palette == Palette.RAINBOW ? rainbow(0.0f) : palette.primary;
    }

    /** Второй цвет градиента палитры. */
    public static int themeColor2() {
        if (palette == Palette.CUSTOM) {
            return (themeColor() & 0xFF000000) | (java.awt.Color.HSBtoRGB(ACCENT.hue() + 0.09f,
                    ACCENT.saturation() * 0.85f, Math.min(1.0f, ACCENT.brightness() + 0.1f)) & 0xFFFFFF);
        }
        return palette == Palette.RAINBOW ? rainbow(0.18f) : palette.secondary;
    }

    private static void refreshColors() {
        float t = lightAmount();
        int i = 0;
        COLOR_PANEL_BG = mix(DARK[0], LIGHT[0], t);
        COLOR_SEPARATOR = mix(DARK[1], LIGHT[1], t);
        COLOR_CARD_ACTIVE = mix(DARK[2], LIGHT[2], t);
        COLOR_CARD_BORDER = mix(DARK[3], LIGHT[3], t);
        COLOR_CARD_BORDER_HV = mix(DARK[4], LIGHT[4], t);
        COLOR_SETTINGS_BG = mix(DARK[5], LIGHT[5], t);
        COLOR_SEARCH_BG = mix(DARK[6], LIGHT[6], t);
        COLOR_TEXT_ACTIVE = mix(DARK[7], LIGHT[7], t);
        COLOR_TEXT_MUTED = mix(DARK[8], LIGHT[8], t);
        COLOR_TEXT_HOVER = mix(DARK[9], LIGHT[9], t);
        COLOR_TEXT_DIM = mix(DARK[10], LIGHT[10], t);
        COLOR_DOTS_ON = mix(DARK[11], LIGHT[11], t);
        COLOR_TOGGLE_OFF_BG = mix(DARK[12], LIGHT[12], t);
        COLOR_TOGGLE_OFF_DOT = mix(DARK[13], LIGHT[13], t);
        COLOR_SLIDER_TRACK = mix(DARK[14], LIGHT[14], t);
        COLOR_TAB_ACTIVE = mix(DARK[15], LIGHT[15], t);
        COLOR_DOCK_BG = mix(DARK[16], LIGHT[16], t);
        COLOR_DOCK_BORDER = mix(DARK[17], LIGHT[17], t);
        COLOR_SUN = mix(DARK[18], LIGHT[18], t);
    }

    // ---------- Текст (Inter) ----------

    private Label label(String s) {
        Label l = textCache.get(s);
        if (l == null) {
            l = new Label(Component.literal(s).withStyle(st -> st.withFont(INTER_FONT)));
            textCache.put(s, l);
        }
        return l;
    }

    private int tw(String s) {
        if (s == null || s.isEmpty()) return 0;
        Label l = label(s);
        if (l.width < 0) l.width = this.font.width(l.component);
        return l.width;
    }

    private void text(GuiGraphicsExtractor g, String s, float x, float y, int color) {
        if (s == null || s.isEmpty()) return;
        g.text(this.font, label(s).component, Math.round(x), Math.round(y), color, false);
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

    private static void glass(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        GlowRender.drawGlassPanel(g, x, y, w, h);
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

    private void animate() {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - animNano) / 1_000_000_000.0f);
        animNano = now;
        float k = 1.0f - (float) Math.exp(-16.0f * dt);
        for (Module m : ModuleManager.MODULES) {
            float goal = expandedModules.contains(m) ? 1.0f : 0.0f;
            float v = expandAnim.getOrDefault(m, 0.0f);
            v += (goal - v) * k;
            expandAnim.put(m, Math.abs(goal - v) < 0.01f ? goal : v);
        }
        double diff = scrollTarget - this.scrollY;
        // scrollY целочисленный после layout, поэтому минимальный шаг 1px
        if (Math.abs(diff) <= 1.0) this.scrollY = scrollTarget;
        else this.scrollY += Math.signum(diff) * Math.max(1.0, Math.abs(diff) * k);
    }

    private Layout computeLayout() {
        Layout layout = layoutCache;
        layout.clear();

        int panelX = (this.width - PANEL_WIDTH) / 2;
        int panelY = (this.height - PANEL_HEIGHT) / 2 - 10;

        int contentLeft = panelX + CONTENT_PADDING_X;
        int contentRight = panelX + PANEL_WIDTH - CONTENT_PADDING_X;
        int contentTop = panelY + HEADER_HEIGHT + CONTENT_PADDING_TOP;
        int contentBottom = panelY + PANEL_HEIGHT - CONTENT_PADDING_BOTTOM;
        int columnWidth = (contentRight - contentLeft - COLUMN_GAP) / 2;

        updateFilteredModules();

        // первый проход: высоты и общая высота колонок
        int leftY = contentTop;
        int rightY = contentTop;
        for (int i = 0; i < filtered.size(); i++) {
            Module m = filtered.get(i);
            CardLayout card = layout.card();
            card.module = m;
            card.width = columnWidth;
            card.height = CARD_HEIGHT;
            float anim = expandAnim.getOrDefault(m, 0.0f);
            card.expanded = anim > 0.0f || expandedModules.contains(m);
            card.settingsHeight = 0;
            if (card.expanded) {
                List<Waypoint> list = null;
                if (m instanceof Waypoints wp) {
                    list = wp.active();
                    layout.waypoints = wp;
                    layout.waypointList = list;
                }
                card.settingsHeight = getSettingsHeight(m, list);
                if (m instanceof Friends) {
                    layout.friends = true;
                    layout.friendNames = FriendManager.names();
                    layout.nearby = nearbyPlayers();
                    card.settingsHeight += friendsHeight(layout);
                }
            }
            card.settingsHeight = Math.round(card.settingsHeight * anim);
            card.open = anim >= 1.0f;
            int step = CARD_HEIGHT + card.settingsHeight + CARD_GAP;
            if (i % 2 == 0) leftY += step;
            else rightY += step;
        }

        layout.maxScroll = Math.max(0, Math.max(leftY, rightY) - CARD_GAP - contentBottom);
        int scroll = (int) Math.max(0, Math.min(layout.maxScroll, this.scrollY));
        this.scrollY = scroll;
        this.scrollTarget = Math.max(0, Math.min(layout.maxScroll, this.scrollTarget));

        layout.panelX = panelX;
        layout.panelY = panelY;
        layout.contentLeft = contentLeft;
        layout.contentRight = contentRight;
        layout.contentTop = contentTop;
        layout.contentBottom = contentBottom;

        // второй проход: позиции
        leftY = contentTop - scroll;
        rightY = leftY;
        for (int i = 0; i < layout.cards.size(); i++) {
            CardLayout card = layout.cards.get(i);
            Module m = card.module;
            boolean leftColumn = i % 2 == 0;
            card.x = leftColumn ? contentLeft : contentLeft + columnWidth + COLUMN_GAP;
            card.y = leftColumn ? leftY : rightY;

            if (card.expanded) {
                int settingsY = card.y + CARD_HEIGHT;
                if (m instanceof ViewModel vm) {
                    int sliderStartY = settingsY + 6 + TAB_HEIGHT + 6;
                    for (int s = 0; s < VIEWMODEL_SLIDER_COUNT; s++) {
                        SliderRowLayout sl = layout.slider();
                        sl.module = vm;
                        sl.offHand = offHandTab;
                        sl.index = s;
                        sl.sliderX = card.x + 14;
                        sl.sliderY = sliderStartY + s * SLIDER_ROW_HEIGHT;
                        sl.sliderWidth = columnWidth - 28;
                        sl.barY = sl.sliderY + 14;
                        sl.barHeight = 4;
                        sl.clip = card.y + card.height + card.settingsHeight;
                    }
                } else {
                    int rowY = settingsY + 6;
                    for (Module.Setting setting : m.getSettings()) {
                        if (!setting.isVisible()) continue;
                        SettingRow row = layout.row();
                        if (row.setting != setting) row.setting = setting;
                        row.x = card.x + 14;
                        row.y = rowY;
                        row.width = columnWidth - 28;
                        row.clip = card.y + card.height + card.settingsHeight;
                        rowY += rowHeight(setting);
                    }
                    if (m instanceof Waypoints) {
                        layout.wpX = card.x + 14;
                        layout.wpY = rowY;
                        layout.wpWidth = columnWidth - 28;
                    }
                    if (m instanceof Friends) {
                        layout.frX = card.x + 14;
                        layout.frY = rowY;
                        layout.frWidth = columnWidth - 28;
                    }
                }
            }
            int step = CARD_HEIGHT + card.settingsHeight + CARD_GAP;
            if (leftColumn) leftY += step;
            else rightY += step;
        }
        return layout;
    }

    private static boolean isOpen(Layout layout, Class<? extends Module> type) {
        for (CardLayout c : layout.cards) {
            if (type.isInstance(c.module)) return c.open;
        }
        return false;
    }

    private void updateFilteredModules() {
        filtered.clear();
        boolean searching = !searchNeedle.isEmpty();
        for (int i = 0, n = ModuleManager.MODULES.size(); i < n; i++) {
            Module m = ModuleManager.MODULES.get(i);
            if (searching ? containsIgnoreCase(m.getName(), searchNeedle) : m.getCategory() == activeCategory) {
                filtered.add(m);
            }
        }
    }

    private static boolean containsIgnoreCase(String text, String needle) {
        for (int i = 0, last = text.length() - needle.length(); i <= last; i++) {
            if (text.regionMatches(true, i, needle, 0, needle.length())) return true;
        }
        return false;
    }

    private int getSettingsHeight(Module m, List<Waypoint> waypoints) {
        if (m instanceof ViewModel) {
            return 6 + TAB_HEIGHT + 6 + VIEWMODEL_SLIDER_COUNT * SLIDER_ROW_HEIGHT + 10;
        }
        if (m.getSettings().isEmpty()) return 28;
        int height = 14;
        for (Module.Setting setting : m.getSettings()) {
            if (setting.isVisible()) height += rowHeight(setting);
        }
        if (waypoints != null) {
            height += WP_HEAD_HEIGHT + Math.max(1, waypoints.size()) * WP_ROW_HEIGHT;
        }
        return height;
    }

    private static int rowHeight(Module.Setting setting) {
        if (setting instanceof Module.BooleanSetting) return MODE_ROW_HEIGHT;
        if (setting instanceof Module.ModeSetting) return MODE_ROW_HEIGHT;
        if (setting instanceof Module.ColorSetting) return MODE_ROW_HEIGHT;
        if (setting instanceof Module.BindSetting) return MODE_ROW_HEIGHT;
        return SLIDER_ROW_HEIGHT;
    }

    // ---------- Настройки модулей ----------

    private void drawSettingRow(GuiGraphicsExtractor g, SettingRow row, int accent) {
        int x = row.x;
        int y = row.y;
        int w = row.width;

        if (row.setting instanceof Module.BooleanSetting flag) {
            text(g, flag.name, x, y + 7, COLOR_TEXT_MUTED);
            int toggleX = x + w - 26;
            pill(g, toggleX, y + 4, 26, 14, flag.get() ? accent : COLOR_TOGGLE_OFF_BG);
            dot(g, flag.get() ? toggleX + 14 : toggleX + 2, y + 6, 10,
                    flag.get() ? 0xFFFFFFFF : COLOR_TOGGLE_OFF_DOT);
        } else if (row.setting instanceof Module.ModeSetting mode) {
            text(g, mode.name, x, y + 7, COLOR_TEXT_MUTED);
            int boxW = 104;
            int boxX = x + w - boxW;
            rr(g, boxX, y + 2, boxW, 18, 6, COLOR_TAB_ACTIVE);
            text(g, "<", boxX + 7, y + 7, COLOR_TEXT_MUTED);
            text(g, ">", boxX + boxW - 7 - tw(">"), y + 7, COLOR_TEXT_MUTED);
            textC(g, mode.get(), boxX + boxW / 2.0f, y + 7, COLOR_TEXT_ACTIVE);
        } else if (row.setting instanceof Module.BindSetting bind) {
            text(g, bind.name, x, y + 7, COLOR_TEXT_MUTED);
            boolean waiting = listening == bind;
            int boxW = 104;
            int boxX = x + w - boxW;
            rr(g, boxX, y + 2, boxW, 18, 6, waiting ? accent : COLOR_TAB_ACTIVE);
            String caption = "Bind: [...]";
            if (!waiting) {
                caption = bindLabels.get(bind);
                if (caption == null) {
                    caption = "Bind: [" + bind.label() + "]";
                    bindLabels.put(bind, caption);
                }
            }
            textC(g, fit(caption, boxW - 8, bindFitCache), boxX + boxW / 2.0f, y + 7, waiting ? 0xFFFFFFFF : COLOR_TEXT_ACTIVE);
        } else if (row.setting instanceof Module.SliderSetting slider) {
            text(g, slider.name, x, y + 2, COLOR_TEXT_MUTED);
            String value = row.value.of(slider.get());
            text(g, value, x + w - tw(value), y + 2, COLOR_TEXT_ACTIVE);
            drawBar(g, x, y + 14, w, slider.percent(), accent);
        } else if (row.setting instanceof Module.ColorSetting color) {
            text(g, color.name, x, y + 7, COLOR_TEXT_MUTED);
            String caption = COLOR_MODES[color.mode()];
            if (color.mode() == Module.ColorSetting.STATIC) {
                if (row.hex == null || row.hexBits != color.base()) {
                    row.hexBits = color.base();
                    row.hex = String.format(Locale.ROOT, "#%06X", row.hexBits);
                }
                caption = row.hex;
            }
            text(g, caption, x + w - 22 - tw(caption), y + 7, COLOR_TEXT_HOVER);
            rr(g, x + w - 16, y + 4, 16, 16, 5, picker == color ? COLOR_TEXT_ACTIVE : COLOR_CARD_BORDER_HV);
            rr(g, x + w - 15, y + 5, 14, 14, 4, 0xFF000000 | color.get());
        }
    }

    private void drawBar(GuiGraphicsExtractor g, int x, int y, int w, float percent, int color) {
        pill(g, x, y, w, 4, COLOR_SLIDER_TRACK);
        int fill = Math.max(4, (int) (w * percent));
        pill(g, x, y, fill, 4, color);
        rr(g, x + fill - 2, y - 3, 4, 10, 2, mix(0xFFFFFFFF, 0xFF3D4053, themeT));
    }

    private boolean clickSettingRow(SettingRow row, int mouseX, int mouseY, int button) {
        int x = row.x;
        int y = row.y;
        int w = row.width;
        if (mouseX < x || mouseX > x + w || mouseY < y || mouseY >= y + rowHeight(row.setting)) {
            return false;
        }
        boolean left = button == InputConstants.MOUSE_BUTTON_LEFT;

        if (row.setting instanceof Module.BooleanSetting flag) {
            if (left) flag.toggle();
        } else if (row.setting instanceof Module.BindSetting bind) {
            if (left && mouseX >= x + w - 104) listening = bind;
        } else if (row.setting instanceof Module.ModeSetting mode) {
            if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
                mode.cycle(-1);
            } else if (left) {
                boolean back = mouseX >= x + w - 104 && mouseX < x + w - 80;
                mode.cycle(back ? -1 : 1);
            }
        } else if (left && row.setting instanceof Module.SliderSetting slider) {
            startSettingDrag(x, w, mouseX, t -> slider.setPercent((float) t));
        } else if (left && row.setting instanceof Module.ColorSetting color) {
            openPicker(color, x + w + 20, y - 40);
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

    // ---------- Палитра ----------

    private void openPicker(Module.ColorSetting target, int x, int y) {
        picker = target;
        pickerDrag = 0;
        pickerHexBits = -1;
        pickerX = Math.max(4, Math.min(this.width - PICKER_W - 4, x));
        pickerY = Math.max(4, Math.min(this.height - PICKER_H - 4, y));
    }

    private void openThemePicker(int panelX, int panelY) {
        // стартуем с цвета текущего пресета; тема меняется только после действия пользователя
        if (palette != Palette.CUSTOM && palette != Palette.RAINBOW) ACCENT.set(palette.primary);
        openPicker(ACCENT, panelX + PANEL_WIDTH - 22 - 148 - PICKER_W / 2, panelY + 46);
    }

    private void closePicker() {
        picker = null;
        pickerDrag = 0;
    }

    private void touchTheme() {
        if (picker == ACCENT) palette = Palette.CUSTOM;
    }

    private void drawPicker(GuiGraphicsExtractor g) {
        if (picker == null) return;
        g.nextStratum();
        int x = pickerX + 8;
        int y = pickerY;
        float hue = picker.hue();
        glass(g, pickerX, y, PICKER_W, PICKER_H);
        rr(g, pickerX + 1, y + 1, PICKER_W - 2, PICKER_H - 2, InterfaceModule.radius(), 0x66000000 | (COLOR_DOCK_BG & 0xFFFFFF));
        text(g, picker.name, x, y + 8, COLOR_TEXT_ACTIVE);

        // квадрат S/B: колонки с вертикальным градиентом до чёрного
        for (int i = 0; i < PICKER_INNER; i += 2) {
            int top = 0xFF000000 | java.awt.Color.HSBtoRGB(hue, i / (float) (PICKER_INNER - 2), 1.0f);
            g.fillGradient(x + i, y + SV_Y, x + i + 2, y + SV_Y + SV_H, top, 0xFF000000);
        }
        int cx = x + Math.round(picker.saturation() * (PICKER_INNER - 1));
        int cy = y + SV_Y + Math.round((1.0f - picker.brightness()) * (SV_H - 1));
        dot(g, cx - 4, cy - 4, 9, 0xFFFFFFFF);
        dot(g, cx - 3, cy - 3, 7, 0xFF000000 | picker.base());

        for (int i = 0; i < PICKER_INNER; i++) {
            g.fill(x + i, y + HUE_Y, x + i + 1, y + HUE_Y + 8,
                    0xFF000000 | java.awt.Color.HSBtoRGB(i / (float) PICKER_INNER, 1.0f, 1.0f));
        }
        int hx = x + Math.round(hue * (PICKER_INNER - 1));
        rr(g, hx - 2, y + HUE_Y - 2, 4, 12, 2, 0xFFFFFFFF);

        for (int i = 0; i < PICKER_INNER; i += 4) {
            boolean odd = (i / 4) % 2 == 0;
            g.fill(x + i, y + ALPHA_Y, x + i + 4, y + ALPHA_Y + 4, odd ? 0xFF808080 : 0xFFC0C0C0);
            g.fill(x + i, y + ALPHA_Y + 4, x + i + 4, y + ALPHA_Y + 8, odd ? 0xFFC0C0C0 : 0xFF808080);
        }
        for (int i = 0; i < PICKER_INNER; i += 2) {
            int alpha = i * 255 / (PICKER_INNER - 2);
            g.fill(x + i, y + ALPHA_Y, x + i + 2, y + ALPHA_Y + 8, (alpha << 24) | picker.base());
        }
        int ax = x + Math.round(picker.alphaF() * (PICKER_INNER - 1));
        rr(g, ax - 2, y + ALPHA_Y - 2, 4, 12, 2, 0xFFFFFFFF);

        boolean theme = picker == ACCENT;
        boolean custom = !theme || palette == Palette.CUSTOM;
        int chip = (PICKER_INNER - 8) / 3;
        for (int i = 0; i < 3; i++) {
            int bx = x + i * (chip + 4);
            boolean on = custom && picker.mode() == i;
            rr(g, bx, y + MODE_Y, chip, 16, 5, on ? accentColor() : COLOR_TAB_ACTIVE);
            textC(g, COLOR_MODES[i], bx + chip / 2.0f, y + MODE_Y + 4, on ? 0xFFFFFFFF : COLOR_TEXT_MUTED);
        }

        int count = theme ? Palette.CUSTOM.ordinal() : COLOR_PRESETS.length;
        int step = PICKER_INNER / count;
        for (int i = 0; i < count; i++) {
            int px = x + i * step + (step - 12) / 2;
            int fill;
            boolean on;
            if (theme) {
                Palette p = Palette.values()[i];
                fill = p == Palette.RAINBOW ? rainbow(0.0f) : p.primary;
                on = palette == p;
            } else {
                fill = 0xFF000000 | COLOR_PRESETS[i];
                on = picker.base() == COLOR_PRESETS[i];
            }
            if (on) dot(g, px - 2, y + PRESET_Y - 2, 16, COLOR_TEXT_ACTIVE);
            dot(g, px, y + PRESET_Y, 12, fill);
        }

        int bits = (picker.alpha() << 24) | picker.base();
        if (pickerHex == null || pickerHexBits != bits) {
            pickerHexBits = bits;
            pickerHex = String.format(Locale.ROOT, "#%06X  %d%%", picker.base(), Math.round(picker.alphaF() * 100));
        }
        text(g, pickerHex, x, y + HEX_Y, COLOR_TEXT_HOVER);
        rr(g, x + PICKER_INNER - 24, y + HEX_Y - 2, 24, 12, 4, (picker.alpha() << 24) | picker.get());
    }

    private boolean clickPicker(int mx, int my) {
        if (!inside(mx, my, pickerX, pickerY, PICKER_W, PICKER_H)) return false;
        int x = pickerX + 8;
        int y = pickerY;
        if (inside(mx, my, x, y + SV_Y, PICKER_INNER, SV_H)) pickerDrag = 1;
        else if (inside(mx, my, x, y + HUE_Y - 2, PICKER_INNER, 12)) pickerDrag = 2;
        else if (inside(mx, my, x, y + ALPHA_Y - 2, PICKER_INNER, 12)) pickerDrag = 3;
        if (pickerDrag != 0) {
            dragPicker(mx, my);
            return true;
        }
        if (inside(mx, my, x, y + MODE_Y, PICKER_INNER, 16)) {
            int chip = (PICKER_INNER - 8) / 3;
            picker.setMode((mx - x) / (chip + 4));
            touchTheme();
        } else if (inside(mx, my, x, y + PRESET_Y - 2, PICKER_INNER, 16)) {
            boolean theme = picker == ACCENT;
            int count = theme ? Palette.CUSTOM.ordinal() : COLOR_PRESETS.length;
            int i = (mx - x) / (PICKER_INNER / count);
            if (i < count) {
                if (theme) {
                    palette = Palette.values()[i];
                    if (palette != Palette.RAINBOW) ACCENT.set(palette.primary);
                    ACCENT.setMode(Module.ColorSetting.STATIC);
                } else {
                    picker.set(COLOR_PRESETS[i]);
                    picker.setMode(Module.ColorSetting.STATIC);
                }
            }
        }
        return true;
    }

    private void dragPicker(double mouseX, double mouseY) {
        float t = (float) Math.max(0.0, Math.min(1.0, (mouseX - pickerX - 8) / (PICKER_INNER - 1)));
        if (pickerDrag == 1) {
            float v = 1.0f - (float) ((mouseY - pickerY - SV_Y) / (SV_H - 1));
            picker.setHsb(picker.hue(), t, v);
            picker.setMode(Module.ColorSetting.STATIC);
        } else if (pickerDrag == 2) {
            // 0.999: правый край не должен перескакивать в начало спектра
            picker.setHsb(Math.min(0.999f, t), picker.saturation(), picker.brightness());
        } else {
            picker.setAlpha(Math.round(t * 255));
        }
        touchTheme();
    }

    // ---------- Менеджер меток ----------

    private String fit(String s, int maxWidth, Map<String, String> cache) {
        String result = cache.get(s);
        if (result != null) return result;
        result = s;
        if (tw(s) > maxWidth) {
            int end = s.length();
            // ширина меряется напрямую, чтобы обрезки не засоряли кэш текста
            while (end > 0 && this.font.width(Component.literal(s.substring(0, end) + "…")
                    .withStyle(st -> st.withFont(INTER_FONT))) > maxWidth) {
                end = s.offsetByCodePoints(end, -1);
            }
            result = s.substring(0, end) + "…";
        }
        if (cache.size() >= TEXT_CACHE_LIMIT) cache.clear();
        cache.put(s, result);
        return result;
    }

    private String waypointInfo(Waypoint wp, Minecraft mc) {
        var pos = wp.position();
        int x = (int) Math.floor(pos.x);
        int y = (int) Math.floor(pos.y);
        int z = (int) Math.floor(pos.z);
        long meters = -1; // нет игрока
        if (mc.player != null && mc.level != null) {
            meters = wp.dimension == mc.level.dimension()
                    ? Math.round(mc.player.position().distanceTo(pos))
                    : -2; // другое измерение
        }
        WaypointInfo info = waypointInfo.get(wp);
        if (info == null) {
            info = new WaypointInfo();
            waypointInfo.put(wp, info);
        }
        if (info.text == null || info.x != x || info.y != y || info.z != z || info.meters != meters) {
            info.x = x;
            info.y = y;
            info.z = z;
            info.meters = meters;
            info.text = x + " " + y + " " + z
                    + (meters >= 0 ? " · " + meters + "m" : meters == -2 ? " · other dim" : "");
        }
        return info.text;
    }

    private static boolean inside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void drawWaypoints(GuiGraphicsExtractor g, Layout layout,
                               int mouseX, int mouseY, int accent) {
        Waypoints module = layout.waypoints;
        if (module == null) return;
        int x = layout.wpX;
        int y = layout.wpY;
        int w = layout.wpWidth;
        int half = (w - 6) / 2;
        List<Waypoint> list = layout.waypointList;

        rr(g, x, y + 2, half, 20, 6, inside(mouseX, mouseY, x, y + 2, half, 20) ? accent : COLOR_TAB_ACTIVE);
        textC(g, "+ Add My Pos", x + half / 2.0f, y + 8,
                inside(mouseX, mouseY, x, y + 2, half, 20) ? 0xFFFFFFFF : COLOR_TEXT_ACTIVE);
        int clearX = x + half + 6;
        rr(g, clearX, y + 2, half, 20, 6,
                inside(mouseX, mouseY, clearX, y + 2, half, 20) ? 0xFF8A3345 : COLOR_TAB_ACTIVE);
        textC(g, "Clear All", clearX + half / 2.0f, y + 8,
                inside(mouseX, mouseY, clearX, y + 2, half, 20) ? 0xFFFFFFFF : COLOR_TEXT_ACTIVE);

        if (shownWaypointCount != list.size()) {
            shownWaypointCount = list.size();
            waypointCountText = "Waypoints: " + shownWaypointCount;
        }
        text(g, waypointCountText, x, y + 30, COLOR_TEXT_DIM);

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

            text(g, fit(wp.name, w - 72, rowFitCache), x + 27, rowY + 4,
                    wp.visible ? COLOR_TEXT_ACTIVE : COLOR_TEXT_MUTED);
            text(g, fit(waypointInfo(wp, mc), w - 72, rowFitCache), x + 27, rowY + 15, COLOR_TEXT_MUTED);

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

    private boolean clickWaypoints(Layout layout, int mouseX, int mouseY) {
        Waypoints module = layout.waypoints;
        if (module == null) return false;
        int x = layout.wpX;
        int y = layout.wpY;
        int w = layout.wpWidth;
        int half = (w - 6) / 2;
        List<Waypoint> list = layout.waypointList;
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
            if (inside(mouseX, mouseY, x + 3, rowY + 3, 20, 20)) {
                wp.cycleType();
                break;
            }
            if (inside(mouseX, mouseY, x + w - 44, rowY + 3, 21, 21)) {
                wp.visible = !wp.visible;
                break;
            }
            if (inside(mouseX, mouseY, x + w - 20, rowY + 3, 20, 21)) {
                waypointInfo.remove(wp);
                wp.remove();
                break;
            }
            rowY += WP_ROW_HEIGHT;
        }
        return true;
    }

    // ---------- Друзья ----------

    private static final int FR_ROW = 22;
    private static final int FR_HEAD = 42;
    private static final int FR_NEARBY_HEAD = 16;

    private static List<String> nearbyPlayers() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return List.of();
        return mc.level.players().stream()
                .filter(p -> p != mc.player && !p.isSpectator()
                        && !FriendManager.isFriend(p.getScoreboardName()))
                .sorted(java.util.Comparator.comparingDouble(p -> p.distanceToSqr(mc.player)))
                .limit(6)
                .map(p -> p.getScoreboardName())
                .toList();
    }

    private static int friendsHeight(Layout layout) {
        return FR_HEAD + Math.max(1, layout.friendNames.size()) * FR_ROW
                + FR_NEARBY_HEAD + Math.max(1, layout.nearby.size()) * FR_ROW;
    }

    private void drawFriends(GuiGraphicsExtractor g, Layout layout, int mouseX, int mouseY, int accent) {
        if (!layout.friends) return;
        int x = layout.frX;
        int y = layout.frY;
        int w = layout.frWidth;

        rr(g, x, y + 2, w, 20, 6, inside(mouseX, mouseY, x, y + 2, w, 20) ? 0xFF8A3345 : COLOR_TAB_ACTIVE);
        textC(g, "Clear All", x + w / 2.0f, y + 8,
                inside(mouseX, mouseY, x, y + 2, w, 20) ? 0xFFFFFFFF : COLOR_TEXT_ACTIVE);
        text(g, "Friends: " + layout.friendNames.size(), x, y + 30, COLOR_TEXT_DIM);

        int rowY = y + FR_HEAD;
        if (layout.friendNames.isEmpty()) {
            textC(g, "No friends yet", x + w / 2.0f, rowY + 6, COLOR_TEXT_DIM);
            rowY += FR_ROW;
        }
        for (String name : layout.friendNames) {
            rr(g, x, rowY, w, FR_ROW - 3, 6, COLOR_CARD_ACTIVE);
            boolean online = FriendManager.isOnline(name);
            dot(g, x + 7, rowY + 6, 7, online ? 0xFF5CE08A : COLOR_TOGGLE_OFF_DOT);
            text(g, fit(FriendManager.displayName(name), w - 48, rowFitCache), x + 20, rowY + 6,
                    online ? COLOR_TEXT_ACTIVE : COLOR_TEXT_MUTED);
            textC(g, "X", x + w - 11, rowY + 6,
                    inside(mouseX, mouseY, x + w - 22, rowY, 22, FR_ROW - 3) ? 0xFFFF4D6A : COLOR_TEXT_MUTED);
            rowY += FR_ROW;
        }

        text(g, "Nearby Players", x, rowY + 4, COLOR_TEXT_DIM);
        rowY += FR_NEARBY_HEAD;
        if (layout.nearby.isEmpty()) {
            textC(g, "Nobody around", x + w / 2.0f, rowY + 6, COLOR_TEXT_DIM);
        }
        for (String name : layout.nearby) {
            rr(g, x, rowY, w, FR_ROW - 3, 6, COLOR_CARD_ACTIVE);
            text(g, fit(name, w - 40, rowFitCache), x + 8, rowY + 6, COLOR_TEXT_MUTED);
            textC(g, "+", x + w - 11, rowY + 6,
                    inside(mouseX, mouseY, x + w - 22, rowY, 22, FR_ROW - 3) ? accent : COLOR_TEXT_HOVER);
            rowY += FR_ROW;
        }
    }

    private boolean clickFriends(Layout layout, int mouseX, int mouseY) {
        if (!layout.friends) return false;
        int x = layout.frX;
        int y = layout.frY;
        int w = layout.frWidth;
        if (!inside(mouseX, mouseY, x, y, w, friendsHeight(layout))) return false;

        if (inside(mouseX, mouseY, x, y + 2, w, 20)) {
            FriendManager.clear();
            return true;
        }
        int rowY = y + FR_HEAD;
        for (String name : layout.friendNames) {
            if (inside(mouseX, mouseY, x + w - 22, rowY, 22, FR_ROW - 3)) {
                FriendManager.remove(name);
                return true;
            }
            rowY += FR_ROW;
        }
        if (layout.friendNames.isEmpty()) rowY += FR_ROW;
        rowY += FR_NEARBY_HEAD;
        for (String name : layout.nearby) {
            if (inside(mouseX, mouseY, x + w - 22, rowY, 22, FR_ROW - 3)) {
                FriendManager.add(name);
                return true;
            }
            rowY += FR_ROW;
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
        searchNeedle = query.trim();
        searchVisible = null;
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
        if (searchVisible == null) {
            searchVisible = searchQuery;
            while (!searchVisible.isEmpty() && tw(searchVisible) > SEARCH_WIDTH - SEARCH_PAD * 2 - 2) {
                searchVisible = searchVisible.substring(Character.charCount(searchVisible.codePointAt(0)));
            }
        }
        String visible = searchVisible;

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
        updateFilteredModules();
        List<Module> vis = filtered;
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
        refreshColors();
        animate();
        Layout layout = computeLayout();
        int accent = accentColor();

        graphics.fill(0, 0, this.width, this.height, mix(0x66000000, 0x40101428, themeT));
        HudDragManager.renderAllHudWidgets(graphics, mouseX, mouseY);

        float t = Math.min(1.0f, (System.nanoTime() - openedAt) / 220_000_000.0f);
        float open = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
        graphics.pose().pushMatrix();
        graphics.pose().translate(this.width / 2.0f, this.height / 2.0f);
        graphics.pose().scale(0.92f + 0.08f * open, 0.92f + 0.08f * open);
        graphics.pose().translate(-this.width / 2.0f, -this.height / 2.0f);
        GlowRender.drawGlassPanel(graphics, layout.panelX, layout.panelY, PANEL_WIDTH, PANEL_HEIGHT,
                PANEL_RADIUS, open);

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
                if (card.settingsHeight < 4) continue;
                if (card.module instanceof ViewModel vm) {
                    if (card.settingsHeight >= TAB_HEIGHT + 8) drawViewModelContainerOnce(graphics, card);
                    else glass(graphics, card.x + 4, card.y + card.height, card.width - 8, card.settingsHeight - 2);
                } else if (card.module.getSettings().isEmpty()) {
                    drawEmptySettings(graphics, card);
                } else {
                    glass(graphics, card.x + 4, card.y + card.height, card.width - 8,
                            card.settingsHeight - 2);
                }
            }
            for (SliderRowLayout sl : layout.sliders) {
                if (sl.barY + 8 <= sl.clip) drawViewModelSliderOnly(graphics, sl, accent);
            }
            for (SettingRow row : layout.rows) {
                if (row.y + 20 <= row.clip) drawSettingRow(graphics, row, accent);
            }
            if (isOpen(layout, Waypoints.class)) drawWaypoints(graphics, layout, mouseX, mouseY, accent);
            if (isOpen(layout, Friends.class)) drawFriends(graphics, layout, mouseX, mouseY, accent);
        }

        graphics.disableScissor();

        drawDock(graphics, layout, mouseX, mouseY, accent);
        drawPicker(graphics);
        graphics.pose().popMatrix();
    }

    /** Без ванильного размытия всего экрана: стекло размывает только под панелями. */
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
    }

    private boolean iconHover(int mouseX, int mouseY, int iconX, int panelY) {
        return mouseX >= iconX - 7 && mouseX <= iconX + 19
                && mouseY >= panelY + 8 && mouseY <= panelY + HEADER_HEIGHT - 8;
    }

    private void drawHeader(GuiGraphicsExtractor g, Layout layout,
                            int mouseX, int mouseY, int accent) {
        int x = layout.panelX;
        int y = layout.panelY;

        icon(g, SmoothIconRenderer.Icon.PULSE_LOGO, x + 21, y + 20, 20, accent);

        int tabX = x + 56;
        int textY = y + (HEADER_HEIGHT - 8) / 2;
        for (Module.Category cat : CATEGORIES) {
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

        drawThemeIcon(g, themeX + 6, iconY + 6, iconHover(mouseX, mouseY, themeX, y));

        int paletteX = rightX - 148;
        boolean paletteHover = iconHover(mouseX, mouseY, paletteX, y);
        icon(g, SmoothIconRenderer.Icon.DROP, paletteX - 1, iconY - 1, 14, accent);
        if (paletteHover && picker == null) {
            int w = tw(palette.title) + 12;
            int tipX = paletteX + 6 - w / 2;
            glass(g, tipX, y + 43, w, 15);
            text(g, palette.title, tipX + 6, y + 46, COLOR_TEXT_ACTIVE);
        }

        icon(g, SmoothIconRenderer.Icon.SEARCH, searchX - 1, iconY - 1, 14,
                (searchFocused || iconHover(mouseX, mouseY, searchX, y)) ? COLOR_TEXT_ACTIVE : COLOR_TEXT_MUTED);
        icon(g, SmoothIconRenderer.Icon.SETTINGS, settingsX - 1, iconY - 1, 14,
                iconHover(mouseX, mouseY, settingsX, y) ? COLOR_TEXT_ACTIVE : COLOR_TEXT_MUTED);

        drawPlayerHead(g, rightX - 26, y + 19, 22);
    }

    /** Солнце и луна перетекают друг в друга с поворотом. */
    private void drawThemeIcon(GuiGraphicsExtractor g, int cx, int cy, boolean hovered) {
        int color = hovered ? COLOR_TEXT_ACTIVE : COLOR_SUN;
        drawSpinIcon(g, SmoothIconRenderer.Icon.MOON, cx, cy, 1.0f - themeT, themeT * 1.6f, color);
        drawSpinIcon(g, SmoothIconRenderer.Icon.SUN, cx, cy, themeT, (themeT - 1.0f) * 1.6f, color);
    }

    private void drawSpinIcon(GuiGraphicsExtractor g, SmoothIconRenderer.Icon image,
                              int cx, int cy, float alpha, float angle, int color) {
        if (alpha <= 0.02f) return;
        g.pose().pushMatrix();
        g.pose().translate((float) cx, (float) cy);
        g.pose().rotate(angle);
        g.pose().scale(0.6f + 0.4f * alpha, 0.6f + 0.4f * alpha);
        icon(g, image, -8, -8, 16, GlowRender.fade(color, alpha));
        g.pose().popMatrix();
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

        glass(g, x, y, w, h);
        if (enabled || card.expanded || hovered) {
            rr(g, x + 1, y + 1, w - 2, h - 2, Math.max(0, InterfaceModule.radius() - 1), COLOR_CARD_ACTIVE);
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
        int dh = card.settingsHeight - 2;
        glass(g, dx, dy, dw, dh);
        textC(g, "No settings", dx + dw / 2.0f, dy + (dh - 8) / 2.0f, COLOR_TEXT_DIM);
    }

    private void drawViewModelContainerOnce(GuiGraphicsExtractor g, CardLayout parentCard) {
        int dropdownX = parentCard.x + 4;
        int dropdownY = parentCard.y + parentCard.height;
        int dropdownW = parentCard.width - 8;
        int dropdownH = parentCard.settingsHeight - 2;

        glass(g, dropdownX, dropdownY, dropdownW, dropdownH);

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

        int index = sl.index;
        boolean off = sl.offHand;
        float value = switch (index) {
            case 0 -> off ? vm.offX : vm.mainX;
            case 1 -> off ? vm.offY : vm.mainY;
            case 2 -> off ? vm.offZ : vm.mainZ;
            case 3 -> off ? vm.offScale : vm.mainScale;
            case 4 -> off ? vm.offRotX : vm.mainRotX;
            case 5 -> off ? vm.offRotY : vm.mainRotY;
            default -> off ? vm.offRotZ : vm.mainRotZ;
        };
        float min = index < 3 ? -2.0f : index == 3 ? 0.2f : -180.0f;
        float max = index < 4 ? 2.0f : 180.0f;

        text(g, (off ? OFF_LABELS : MAIN_LABELS)[index], sl.sliderX, sl.sliderY + 2, COLOR_TEXT_MUTED);
        String valStr = viewModelText[index].of(value);
        text(g, valStr, sl.sliderX + sl.sliderWidth - tw(valStr), sl.sliderY + 2, COLOR_TEXT_ACTIVE);

        pill(g, sl.sliderX, sl.barY, sl.sliderWidth, sl.barHeight, COLOR_SLIDER_TRACK);

        float percent = (value - min) / (max - min);
        percent = Math.max(0.0f, Math.min(1.0f, percent));
        int fillW = Math.max(sl.barHeight, (int) (sl.sliderWidth * percent));

        pill(g, sl.sliderX, sl.barY, fillW, sl.barHeight, accent);
        rr(g, sl.sliderX + fillW - 2, sl.barY - 3, 4, sl.barHeight + 6, 2, mix(0xFFFFFFFF, 0xFF3D4053, themeT));
    }

    // ---------- Dock ----------

    private void drawDock(GuiGraphicsExtractor g, Layout layout,
                          int mouseX, int mouseY, int accent) {
        int dockX = dockX();
        int dockY = dockY(layout.panelY);

        glass(g, dockX, dockY, DOCK_WIDTH, DOCK_HEIGHT);

        for (int i = 0; i < 4; i++) {
            int bx = dockX + DOCK_PAD_X + i * (DOCK_BUTTON_SIZE + DOCK_GAP);
            int by = dockY + DOCK_PAD_Y;

            boolean hovered = mouseX >= bx && mouseX <= bx + DOCK_BUTTON_SIZE
                    && mouseY >= by && mouseY <= by + DOCK_BUTTON_SIZE;

            int iconSize = 16;
            int ix = bx + (DOCK_BUTTON_SIZE - iconSize) / 2;
            int iy = by + (DOCK_BUTTON_SIZE - iconSize) / 2;

            if (i < 3) {
                boolean selected = CATEGORIES[i] == activeCategory && searchQuery.isEmpty();
                if (selected) {
                    rr(g, bx, by, DOCK_BUTTON_SIZE, DOCK_BUTTON_SIZE, 6, accent);
                }
                int iconColor = selected ? 0xFFFFFFFF : (hovered ? COLOR_TEXT_ACTIVE : COLOR_TEXT_MUTED);
                icon(g, DOCK_ICONS[i], ix, iy, iconSize, iconColor);
            } else {
                icon(g, DOCK_ICONS[i], ix, iy, iconSize, hovered ? COLOR_TEXT_ACTIVE : COLOR_TEXT_MUTED);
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
        Layout layout = computeLayout();
        int mouseX = (int) event.x();
        int mouseY = (int) event.y();
        int button = event.button();
        boolean left = button == InputConstants.MOUSE_BUTTON_LEFT;

        // ожидание бинда перехватывает любую кнопку мыши
        if (listening != null) {
            listening.bind(InputConstants.Type.MOUSE.getOrCreate(button));
            bindLabels.remove(listening);
            listening = null;
            return true;
        }

        if (picker != null) {
            if (clickPicker(mouseX, mouseY)) return true;
            boolean wasTheme = picker == ACCENT;
            closePicker();
            if (wasTheme && iconHover(mouseX, mouseY, layout.panelX + PANEL_WIDTH - 22 - 148, layout.panelY)) {
                return true;
            }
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
                for (int i = 0; i < 4; i++) {
                    int bx = dockX + DOCK_PAD_X + i * (DOCK_BUTTON_SIZE + DOCK_GAP);
                    int by = dockY + DOCK_PAD_Y;
                    if (mouseX >= bx && mouseX <= bx + DOCK_BUTTON_SIZE
                            && mouseY >= by && mouseY <= by + DOCK_BUTTON_SIZE) {
                        if (i < 3) {
                            activeCategory = CATEGORIES[i];
                            setSearchQuery("");
                        } else {
                            setLightMode(!lightMode);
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
                setLightMode(!lightMode);
                return true;
            }

            if (left && iconHover(mouseX, mouseY, rightX - 148, panelY)) {
                openThemePicker(panelX, panelY);
                return true;
            }

            if (left && iconHover(mouseX, mouseY, settingsX, panelY)) {
                toggleAllSettings();
                return true;
            }

            if (left) {
                int tabX = panelX + 56;
                for (Module.Category cat : CATEGORIES) {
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
            if (left && sl.barY + 8 <= sl.clip
                    && mouseX >= sl.sliderX && mouseX <= sl.sliderX + sl.sliderWidth
                    && mouseY >= sl.barY - 6 && mouseY <= sl.barY + sl.barHeight + 6) {
                draggingSlider = new DraggingSlider(sl.module, sl.offHand, sl.index, sl.sliderX, sl.sliderWidth);
                updateSlider(draggingSlider, mouseX);
                return true;
            }
        }

        for (SettingRow row : layout.rows) {
            if (row.y + 20 <= row.clip && clickSettingRow(row, mouseX, mouseY, button)) return true;
        }
        if (left && isOpen(layout, Waypoints.class) && clickWaypoints(layout, mouseX, mouseY)) return true;
        if (left && isOpen(layout, Friends.class) && clickFriends(layout, mouseX, mouseY)) return true;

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
        if (picker != null && pickerDrag != 0) {
            dragPicker(event.x(), event.y());
            return true;
        }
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
        if (pickerDrag != 0) {
            pickerDrag = 0;
            return true;
        }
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
        closePicker();
        Layout layout = computeLayout();
        if (mouseX >= layout.panelX && mouseX <= layout.panelX + PANEL_WIDTH
                && mouseY >= layout.contentTop && mouseY <= layout.contentBottom) {
            this.scrollTarget = Math.max(0, Math.min(layout.maxScroll, this.scrollTarget - scrollY * 30));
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
                bindLabels.remove(listening);
            }
            listening = null;
            return true;
        }
        if (picker != null && event.isEscape()) {
            closePicker();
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
        ConfigManager.save();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
