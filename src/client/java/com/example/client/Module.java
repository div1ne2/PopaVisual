package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

public abstract class Module {

    public enum Category {
        VISUALS("Visuals"),
        HUD("HUD"),
        UTILITIES("Utilities");

        private final String displayName;

        Category(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    private final String name;
    private Category category;
    private boolean enabled;
    private String keyBind;

    public Module(String name) {
        this(name, inferCategory(name));
    }

    public Module(String name, Category category) {
        this.name = name;
        this.category = category;
    }

    private static Category inferCategory(String name) {
        return switch (name) {
            case "WatermarkHUD", "TargetHUD", "CoordsHUD", "ActiveModulesHUD", "HotkeysHUD" -> Category.HUD;
            case "JumpCircles", "Trails", "TargetESP", "ViewModel", "HitParticles", "DamageIndicators" -> Category.VISUALS;
            default -> Category.UTILITIES;
        };
    }

    public String getName() { return name; }
    public Category getCategory() { return category; }
    public void setCategory(Category category) { this.category = category; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public void toggle() { this.enabled = !this.enabled; }

    public String getKeyBind() { return keyBind; }
    public void setKeyBind(String keyBind) { this.keyBind = keyBind; }

    // ==========================================
    // Настройки
    // ==========================================

    private final List<Setting> settings = new ArrayList<>();

    public List<Setting> getSettings() { return settings; }

    protected <T extends Setting> T add(T setting) {
        settings.add(setting);
        return setting;
    }

    public static abstract class Setting {
        public final String name;
        private BooleanSupplier visibility = () -> true;

        protected Setting(String name) { this.name = name; }

        public boolean isVisible() { return visibility.getAsBoolean(); }
        public void visibleWhen(BooleanSupplier condition) { visibility = condition; }
    }

    public static final class BooleanSetting extends Setting {
        private boolean value;

        public BooleanSetting(String name, boolean value) {
            super(name);
            this.value = value;
        }

        public boolean get() { return value; }
        public void set(boolean v) { value = v; }
        public void toggle() { value = !value; }
    }

    public static final class ModeSetting extends Setting {
        private final String[] options;
        private int index;

        public ModeSetting(String name, String... options) {
            super(name);
            this.options = options;
        }

        public String get() { return options[index]; }
        public boolean is(String option) { return get().equals(option); }
        public void cycle(int step) { index = Math.floorMod(index + step, options.length); }

        /** Неизвестный вариант (старый конфиг) игнорируется. */
        public void set(String option) {
            for (int i = 0; i < options.length; i++) {
                if (options[i].equals(option)) index = i;
            }
        }
    }

    public static final class SliderSetting extends Setting {
        public final float min;
        public final float max;
        private float value;

        public SliderSetting(String name, float min, float max, float value) {
            super(name);
            this.min = min;
            this.max = max;
            this.value = value;
        }

        public float get() { return value; }
        public void set(float v) {
            if (Float.isFinite(v)) value = Math.max(min, Math.min(max, v));
        }
        public float percent() { return (value - min) / (max - min); }
        public void setPercent(float t) { value = min + (max - min) * Math.max(0.0f, Math.min(1.0f, t)); }
    }

    public static final class ColorSetting extends Setting {
        public static final int STATIC = 0, RAINBOW = 1, WAVE = 2;

        private int rgb;
        private int alpha = 255;
        private int mode = STATIC;
        /** HSB хранится отдельно, чтобы оттенок не терялся при нулевой насыщенности или яркости. */
        private float hue, saturation, brightness;
        private final float[] hsb = new float[3];

        public ColorSetting(String name, int rgb) {
            super(name);
            set(rgb);
        }

        /** Текущий RGB с учётом Rainbow/Wave. */
        public int get() {
            if (mode == STATIC) return rgb;
            double time = (System.currentTimeMillis() % 600_000L) / 1000.0;
            if (mode == RAINBOW) {
                return java.awt.Color.HSBtoRGB((float) (time / 6.0 % 1.0) + hue,
                        Math.max(0.6f, saturation), Math.max(0.8f, brightness)) & 0xFFFFFF;
            }
            float wave = (float) Math.sin(time * 2.5);
            return java.awt.Color.HSBtoRGB(hue + 0.07f * wave, saturation,
                    brightness * (0.85f + 0.15f * wave)) & 0xFFFFFF;
        }

        public int argb() { return (alpha << 24) | get(); }
        public int base() { return rgb; }
        public int alpha() { return alpha; }
        public float alphaF() { return alpha / 255.0f; }
        public int mode() { return mode; }
        public float hue() { return hue; }
        public float saturation() { return saturation; }
        public float brightness() { return brightness; }

        public void setAlpha(int value) { alpha = Math.max(0, Math.min(255, value)); }
        public void setMode(int value) { mode = Math.max(STATIC, Math.min(WAVE, value)); }

        public void set(int value) {
            rgb = value & 0xFFFFFF;
            java.awt.Color.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, hsb);
            hue = hsb[0];
            saturation = hsb[1];
            brightness = hsb[2];
        }

        public void setHsb(float h, float s, float b) {
            hue = clamp(h);
            saturation = clamp(s);
            brightness = clamp(b);
            rgb = java.awt.Color.HSBtoRGB(hue, saturation, brightness) & 0xFFFFFF;
        }

        private static float clamp(float v) { return Math.max(0.0f, Math.min(1.0f, v)); }

        public int channel(int i) { return (rgb >> (16 - i * 8)) & 0xFF; }

        public void setChannel(int i, int v) {
            int shift = 16 - i * 8;
            set((rgb & ~(0xFF << shift)) | (Math.max(0, Math.min(255, v)) << shift));
        }

        /** Формат #AARRGGBB:режим. */
        public String serialize() {
            return String.format(java.util.Locale.ROOT, "#%02X%06X:%d", alpha, rgb, mode);
        }

        /** Читает и новый формат, и старый #RRGGBB. */
        public void load(String text) {
            String[] parts = text.replace("#", "").split(":");
            long value = Long.parseLong(parts[0], 16);
            set((int) value);
            setAlpha(parts[0].length() > 6 ? (int) (value >>> 24) & 0xFF : 255);
            setMode(parts.length > 1 ? Integer.parseInt(parts[1]) : STATIC);
        }
    }

    /** Бинд из ClickGUI; клавиша сохраняется в options.txt вместе с обычными биндами. */
    public static final class BindSetting extends Setting {
        private final KeyMapping mapping;

        public BindSetting(String name, KeyMapping mapping) {
            super(name);
            this.mapping = mapping;
        }

        public void bind(InputConstants.Key key) {
            mapping.setKey(key);
            KeyMapping.resetMapping();
            Minecraft.getInstance().options.save();
        }

        /** Например key.keyboard.r или key.mouse.middle. */
        public String keyName() {
            return KeyMappingHelper.getBoundKeyOf(mapping).getName();
        }

        public void load(String keyName) {
            if (!keyName.equals(keyName())) bind(InputConstants.getKey(keyName));
        }

        public String label() {
            InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(mapping);
            if (key.equals(InputConstants.UNKNOWN)) return "NONE";
            if (key.getType() == InputConstants.Type.MOUSE) {
                int b = key.getValue();
                if (b == InputConstants.MOUSE_BUTTON_LEFT) return "LMB";
                if (b == InputConstants.MOUSE_BUTTON_MIDDLE) return "MMB";
                if (b == InputConstants.MOUSE_BUTTON_RIGHT) return "RMB";
                return "MOUSE " + b;
            }
            return key.getDisplayName().getString().toUpperCase(java.util.Locale.ROOT);
        }
    }

    public final class Palette {
        private final ModeSetting mode;
        private final ColorSetting primary;
        private final ColorSetting secondary;
        private final SliderSetting glow;

        public Palette(int first, int second) {
            mode = add(new ModeSetting("Color Mode", "Static", "Gradient", "Astolfo", "Rainbow", "Pulse"));
            primary = add(new ColorSetting("Color", first));
            secondary = add(new ColorSetting("Second Color", second));
            glow = add(new SliderSetting("Glow Alpha", 0.1f, 1.0f, 0.75f));
            primary.visibleWhen(() -> !mode.is("Astolfo") && !mode.is("Rainbow"));
            secondary.visibleWhen(() -> mode.is("Gradient"));
        }

        /** ARGB; phase 0..1 бесшовно замыкается по кругу. */
        public int color(float phase, float alpha) {
            double time = (System.currentTimeMillis() % 1_200_000L) / 1000.0;
            float flow = (float) ((phase + time * 0.25) % 1.0);
            float wave = (float) (0.5 - 0.5 * Math.cos(flow * Math.PI * 2));
            float a = alpha * glow.get() * primary.alphaF();
            int rgb = switch (mode.get()) {
                case "Gradient" -> lerpColor(primary.get(), secondary.get(), wave);
                case "Astolfo" -> java.awt.Color.HSBtoRGB(0.52f + 0.4f * wave, 0.55f, 1.0f);
                case "Rainbow" -> java.awt.Color.HSBtoRGB(flow, 0.75f, 1.0f);
                default -> primary.get();
            };
            if (mode.is("Pulse")) a *= (float) (0.65 + 0.35 * Math.sin(time * 4.0));
            int ai = (int) (Math.max(0.0f, Math.min(1.0f, a)) * 255);
            return (ai << 24) | (rgb & 0xFFFFFF);
        }
    }

    public void onTick() {}

    public void onRenderHud(GuiGraphicsExtractor graphics, DeltaTracker delta) {}

    public int getX() { return 0; }
    public int getY() { return 0; }
    public void setPosition(int x, int y) {}

    public int getWidth() { return 0; }
    public int getHeight() { return 0; }

    public boolean isHovered(int mouseX, int mouseY) {
        return mouseX >= getX() && mouseX <= getX() + getWidth()
                && mouseY >= getY() && mouseY <= getY() + getHeight();
    }

    // ==========================================
    // Чистые векторные 1px иконки и бейджи
    // ==========================================

    public static void drawIconBolt(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x + 4, y + 1, x + 7, y + 5, color);
        g.fill(x + 2, y + 5, x + 8, y + 6, color);
        g.fill(x + 3, y + 6, x + 6, y + 10, color);
        g.fill(x + 4, y + 10, x + 5, y + 12, color);
    }

    public static void drawIconCompass(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x + 2, y + 1, x + 9, y + 2, color);
        g.fill(x + 2, y + 9, x + 9, y + 10, color);
        g.fill(x + 1, y + 2, x + 2, y + 9, color);
        g.fill(x + 9, y + 2, x + 10, y + 9, color);
        g.fill(x + 5, y + 2, x + 6, y + 5, 0xFFFF4D4D);
        g.fill(x + 5, y + 6, x + 6, y + 9, 0xFFE0E0E0);
        g.fill(x + 4, y + 4, x + 7, y + 7, 0xFFFFFFFF);
    }

    public static void drawIconPearl(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x + 2, y + 1, x + 9, y + 2, color);
        g.fill(x + 2, y + 9, x + 9, y + 10, color);
        g.fill(x + 1, y + 2, x + 10, y + 9, color);
        g.fill(x + 2, y + 5, x + 9, y + 6, 0x55000000);
        g.fill(x + 5, y + 2, x + 6, y + 9, 0x55000000);
        g.fill(x + 4, y + 4, x + 7, y + 7, 0xFFFFFFFF);
    }

    public static void drawIconClock(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x + 2, y + 1, x + 9, y + 2, color);
        g.fill(x + 2, y + 9, x + 9, y + 10, color);
        g.fill(x + 1, y + 2, x + 10, y + 9, color);
        g.fill(x + 2, y + 2, x + 9, y + 9, 0xFF16181D);
        g.fill(x + 5, y + 3, x + 6, y + 6, color);
        g.fill(x + 5, y + 5, x + 8, y + 6, color);
    }

    public static void drawSignalBars(GuiGraphicsExtractor g, int x, int y, int ping, int activeColor) {
        int dimColor = 0x33FFFFFF;
        int bar1 = ping < 300 ? activeColor : dimColor;
        int bar2 = ping < 150 ? activeColor : dimColor;
        int bar3 = ping < 80  ? activeColor : dimColor;

        g.fill(x,     y + 7, x + 2, y + 10, bar1);
        g.fill(x + 3, y + 4, x + 5, y + 10, bar2);
        g.fill(x + 6, y + 1, x + 8, y + 10, bar3);
    }

    public static void drawIconTag(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x + 2, y + 2, x + 10, y + 9, color);
        g.fill(x + 1, y + 3, x + 11, y + 8, color);
        g.fill(x + 3, y + 4, x + 5, y + 6, 0xFF16181D);
    }

    public static void drawIconShard(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x + 5, y + 1, x + 7, y + 3, color);
        g.fill(x + 4, y + 3, x + 8, y + 5, color);
        g.fill(x + 3, y + 5, x + 9, y + 7, color);
        g.fill(x + 4, y + 7, x + 8, y + 9, color);
        g.fill(x + 5, y + 9, x + 7, y + 11, color);
        g.fill(x + 5, y + 4, x + 7, y + 8, 0xFFFFFFFF);
    }

    public static void drawCrosshairIcon(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x + 3, y + 1, x + 9, y + 2, color);
        g.fill(x + 3, y + 10, x + 9, y + 11, color);
        g.fill(x + 1, y + 3, x + 2, y + 9, color);
        g.fill(x + 10, y + 3, x + 11, y + 9, color);
        g.fill(x + 5, y, x + 7, y + 4, color);
        g.fill(x + 5, y + 8, x + 7, y + 12, color);
        g.fill(x, y + 5, x + 4, y + 7, color);
        g.fill(x + 8, y + 5, x + 12, y + 7, color);
        g.fill(x + 5, y + 5, x + 7, y + 7, 0xFFFFFFFF);
    }

    // ==========================================
    // Скругленные прямоугольники (кэш склеенных рядов)
    // ==========================================

    private static final int[][][] CORNER_CACHE = new int[40][][];

    private static int cornerInset(int r, int i) {
        double yDist = r - 0.5 - i;
        double xInset = r - Math.sqrt(Math.max(0.0, r * r - yDist * yDist));
        return (int) Math.round(xInset);
    }

    private static int[][] computeCornerRuns(int r) {
        List<int[]> list = new ArrayList<>();
        int start = 0;
        int cur = cornerInset(r, 0);
        for (int i = 1; i < r; i++) {
            int in = cornerInset(r, i);
            if (in != cur) {
                list.add(new int[]{start, i - 1, cur});
                start = i;
                cur = in;
            }
        }
        list.add(new int[]{start, r - 1, cur});
        return list.toArray(new int[0][]);
    }

    private static int[][] cornerRuns(int r) {
        if (r >= CORNER_CACHE.length) return computeCornerRuns(r);
        int[][] c = CORNER_CACHE[r];
        if (c == null) {
            c = computeCornerRuns(r);
            CORNER_CACHE[r] = c;
        }
        return c;
    }

    public static void fillRoundedRect(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        r = Math.min(r, Math.min(w / 2, h / 2));
        if (r <= 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        for (int[] run : cornerRuns(r)) {
            int in = run[2];
            g.fill(x + in, y + run[0], x + w - in, y + run[1] + 1, color);
            g.fill(x + in, y + h - 1 - run[1], x + w - in, y + h - run[0], color);
        }
        g.fill(x, y + r, x + w, y + h - r, color);
    }

    public static void drawBorderedRoundedRect(GuiGraphicsExtractor g, int x, int y, int w, int h,
                                               int r, int bgColor, int borderColor) {
        fillRoundedRect(g, x, y, w, h, r, borderColor);
        if (w > 2 && h > 2) {
            fillRoundedRect(g, x + 1, y + 1, w - 2, h - 2, Math.max(0, r - 1), bgColor);
        }
    }

    public static int lerpColor(int c1, int c2, float t) {
        t = Math.max(0.0f, Math.min(1.0f, t));
        int a1 = (c1 >>> 24) & 0xFF, r1 = (c1 >>> 16) & 0xFF, g1 = (c1 >>> 8) & 0xFF, b1 = c1 & 0xFF;
        int a2 = (c2 >>> 24) & 0xFF, r2 = (c2 >>> 16) & 0xFF, g2 = (c2 >>> 8) & 0xFF, b2 = c2 & 0xFF;

        int a = (int) (a1 + (a2 - a1) * t);
        int r = (int) (r1 + (r2 - r1) * t);
        int gg = (int) (g1 + (g2 - g1) * t);
        int b = (int) (b1 + (b2 - b1) * t);

        return (a << 24) | (r << 16) | (gg << 8) | b;
    }
}
