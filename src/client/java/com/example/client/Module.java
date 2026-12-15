package com.example.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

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
            case "JumpCircles", "Trails", "TargetESP", "ViewModel" -> Category.VISUALS;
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
