package com.example.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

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
    // Чистые векторные 1px иконки и бейджи (без артефактов)
    // ==========================================

    /** Молния (FPS) - чёткие прямые линии без лесенок */
    public static void drawIconBolt(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x + 4, y + 1, x + 7, y + 5, color);
        g.fill(x + 2, y + 5, x + 8, y + 6, color);
        g.fill(x + 3, y + 6, x + 6, y + 10, color);
        g.fill(x + 4, y + 10, x + 5, y + 12, color);
    }

    /** Компас (Position) - ровная рамка с красно-белой стрелкой */
    public static void drawIconCompass(GuiGraphicsExtractor g, int x, int y, int color) {
        // Рамка 11x11
        g.fill(x + 2, y + 1, x + 9, y + 2, color);
        g.fill(x + 2, y + 9, x + 9, y + 10, color);
        g.fill(x + 1, y + 2, x + 2, y + 9, color);
        g.fill(x + 9, y + 2, x + 10, y + 9, color);
        // Северная стрелка (красная)
        g.fill(x + 5, y + 2, x + 6, y + 5, 0xFFFF4D4D);
        // Южная стрелка (светлая)
        g.fill(x + 5, y + 6, x + 6, y + 9, 0xFFE0E0E0);
        // Центр
        g.fill(x + 4, y + 4, x + 7, y + 7, 0xFFFFFFFF);
    }

    /** Сервер / Планета (Server IP) */
    public static void drawIconPearl(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x + 2, y + 1, x + 9, y + 2, color);
        g.fill(x + 2, y + 9, x + 9, y + 10, color);
        g.fill(x + 1, y + 2, x + 10, y + 9, color);
        // Концентрический экватор
        g.fill(x + 2, y + 5, x + 9, y + 6, 0x55000000);
        g.fill(x + 5, y + 2, x + 6, y + 9, 0x55000000);
        g.fill(x + 4, y + 4, x + 7, y + 7, 0xFFFFFFFF);
    }

    /** Часы (tick/s) */
    public static void drawIconClock(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x + 2, y + 1, x + 9, y + 2, color);
        g.fill(x + 2, y + 9, x + 9, y + 10, color);
        g.fill(x + 1, y + 2, x + 10, y + 9, color);
        // Внутренний циферблат
        g.fill(x + 2, y + 2, x + 9, y + 9, 0xFF16181D);
        // Стрелки на 3 часа
        g.fill(x + 5, y + 3, x + 6, y + 6, color);
        g.fill(x + 5, y + 5, x + 8, y + 6, color);
    }

    /** Столбики пинга / сигнала */
    public static void drawSignalBars(GuiGraphicsExtractor g, int x, int y, int ping, int activeColor) {
        int dimColor = 0x33FFFFFF;
        int bar1 = ping < 300 ? activeColor : dimColor;
        int bar2 = ping < 150 ? activeColor : dimColor;
        int bar3 = ping < 80  ? activeColor : dimColor;

        g.fill(x,     y + 7, x + 2, y + 10, bar1);
        g.fill(x + 3, y + 4, x + 5, y + 10, bar2);
        g.fill(x + 6, y + 1, x + 8, y + 10, bar3);
    }

    /** Бирка / Тэг (Hotkeys) */
    public static void drawIconTag(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x + 2, y + 2, x + 10, y + 9, color);
        g.fill(x + 1, y + 3, x + 11, y + 8, color);
        // Отверстие
        g.fill(x + 3, y + 4, x + 5, y + 6, 0xFF16181D);
    }

    /** Кристалл / Модули (Active modules) */
    public static void drawIconShard(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x + 5, y + 1, x + 7, y + 3, color);
        g.fill(x + 4, y + 3, x + 8, y + 5, color);
        g.fill(x + 3, y + 5, x + 9, y + 7, color);
        g.fill(x + 4, y + 7, x + 8, y + 9, color);
        g.fill(x + 5, y + 9, x + 7, y + 11, color);
        g.fill(x + 5, y + 4, x + 7, y + 8, 0xFFFFFFFF);
    }

    /** Иконка прицела для мобов (Crosshair) */
    public static void drawCrosshairIcon(GuiGraphicsExtractor g, int x, int y, int color) {
        // Окружность 12x12
        g.fill(x + 3, y + 1, x + 9, y + 2, color);
        g.fill(x + 3, y + 10, x + 9, y + 11, color);
        g.fill(x + 1, y + 3, x + 2, y + 9, color);
        g.fill(x + 10, y + 3, x + 11, y + 9, color);
        // Перекрестие
        g.fill(x + 5, y, x + 7, y + 4, color);
        g.fill(x + 5, y + 8, x + 7, y + 12, color);
        g.fill(x, y + 5, x + 4, y + 7, color);
        g.fill(x + 8, y + 5, x + 12, y + 7, color);
        // Точка
        g.fill(x + 5, y + 5, x + 7, y + 7, 0xFFFFFFFF);
    }

    // ==========================================
    // Скругленные прямоугольники
    // ==========================================

    public static void fillRoundedRect(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        r = Math.min(r, Math.min(w / 2, h / 2));
        if (r <= 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        for (int i = 0; i < r; i++) {
            double yDist = r - 0.5 - i;
            double xInset = r - Math.sqrt(Math.max(0.0, r * r - yDist * yDist));
            int inset = (int) Math.round(xInset);
            g.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            g.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, color);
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

    /** Вспомогательный метод для интерполяции цвета */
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
