package com.example.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

public final class SmoothIconRenderer {

    public enum Icon {
        PULSE_LOGO,
        SUN,
        SEARCH,
        SETTINGS,
        DOCK_SLIDERS,
        DOCK_LAYOUT,
        DOCK_PRESETS,
        DOCK_CONTRAST
    }

    @FunctionalInterface
    private interface Sdf {
        double dist(double x, double y);
    }

    /**
     * DynamicTexture с билинейным сэмплером.
     * В 1.21.11 метод setFilter(boolean, boolean) удалён: фильтрация задаётся GpuSampler,
     * а GuiGraphics.blit читает его через AbstractTexture#getSampler() (protected-поле sampler).
     */
    private static final class LinearTexture extends DynamicTexture {
        LinearTexture(Supplier<String> label, NativeImage image) {
            super(label, image);
            this.sampler = RenderSystem.getSamplerCache().getSampler(
                    AddressMode.CLAMP_TO_EDGE,
                    AddressMode.CLAMP_TO_EDGE,
                    FilterMode.LINEAR,
                    FilterMode.LINEAR,
                    false
            );
        }
    }

    private static final String NAMESPACE = "popavisuals";
    private static final double REF = 64.0;
    private static final int[] ICON_LEVELS = {32, 64};
    private static final int[] SHAPE_LEVELS = {16, 32, 64};
    private static final double RECT_RADIUS_RATIO = 0.375;

    private static final Map<Icon, Identifier[]> ICONS = new EnumMap<>(Icon.class);
    private static final Identifier[] CIRCLES = new Identifier[SHAPE_LEVELS.length];
    private static final Identifier[] PILLS = new Identifier[SHAPE_LEVELS.length];
    private static final Identifier[] RECTS = new Identifier[SHAPE_LEVELS.length];
    private static boolean ready = false;

    private SmoothIconRenderer() {
    }

    // =====================================================================
    // Публичное API
    // =====================================================================

    /** Гладкая иконка size x size, перекрашенная в ARGB color. */
    public static void icon(GuiGraphicsExtractor g, Icon icon, int x, int y, int size, int color) {
        if (size <= 0 || (color >>> 24) == 0) return;
        init();
        Identifier[] ids = ICONS.get(icon);
        int idx = (size * guiScale() <= 40.0) ? 0 : ICON_LEVELS.length - 1;
        int n = ICON_LEVELS[idx];
        blit(g, ids[idx], x, y, size, size, 0, 0, n, n, n, n, color);
    }

    /** Гладкий круг диаметром size. */
    public static void circle(GuiGraphicsExtractor g, int x, int y, int size, int color) {
        if (size <= 0 || (color >>> 24) == 0) return;
        init();
        double dev = size * guiScale();
        int idx = SHAPE_LEVELS.length - 1;
        for (int i = 0; i < SHAPE_LEVELS.length; i++) {
            if (SHAPE_LEVELS[i] >= dev) {
                idx = i;
                break;
            }
        }
        int n = SHAPE_LEVELS[idx];
        blit(g, CIRCLES[idx], x, y, size, size, 0, 0, n, n, n, n, color);
    }

    /** Гладкая капсула w x h (радиус = h / 2). */
    public static void pill(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        if (w < h) {
            roundedRect(g, x, y, w, h, Math.min(w, h) / 2, color);
            return;
        }
        init();
        double dev = h * guiScale();
        int idx = SHAPE_LEVELS.length - 1;
        for (int i = 0; i < SHAPE_LEVELS.length; i++) {
            if (SHAPE_LEVELS[i] >= dev) {
                idx = i;
                break;
            }
        }
        int hh = SHAPE_LEVELS[idx];
        int tw = hh * 2;
        int cap = hh / 2;
        int capL = h / 2;
        int capR = h - capL;
        Identifier id = PILLS[idx];
        blit(g, id, x, y, capL, h, 0, 0, cap, hh, tw, hh, color);
        if (w - h > 0) {
            blit(g, id, x + capL, y, w - h, h, cap, 0, hh, hh, tw, hh, color);
        }
        blit(g, id, x + w - capR, y, capR, h, cap + hh, 0, cap, hh, tw, hh, color);
    }

    /** Гладкий скруглённый прямоугольник (9-slice). */
    public static void roundedRect(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        int c = Math.min(radius, Math.min(w, h) / 2);
        if (c <= 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        init();
        double dev = c * guiScale();
        int idx = SHAPE_LEVELS.length - 1;
        for (int i = 0; i < SHAPE_LEVELS.length; i++) {
            if (SHAPE_LEVELS[i] * RECT_RADIUS_RATIO >= dev) {
                idx = i;
                break;
            }
        }
        int l = SHAPE_LEVELS[idx];
        int r = (int) Math.round(l * RECT_RADIUS_RATIO);
        int mid = l - 2 * r;
        Identifier id = RECTS[idx];
        int mw = w - 2 * c;
        int mh = h - 2 * c;

        blit(g, id, x, y, c, c, 0, 0, r, r, l, l, color);
        blit(g, id, x + w - c, y, c, c, l - r, 0, r, r, l, l, color);
        blit(g, id, x, y + h - c, c, c, 0, l - r, r, r, l, l, color);
        blit(g, id, x + w - c, y + h - c, c, c, l - r, l - r, r, r, l, l, color);

        if (mw > 0) {
            blit(g, id, x + c, y, mw, c, r, 0, mid, r, l, l, color);
            blit(g, id, x + c, y + h - c, mw, c, r, l - r, mid, r, l, l, color);
        }
        if (mh > 0) {
            blit(g, id, x, y + c, c, mh, 0, r, r, mid, l, l, color);
            blit(g, id, x + w - c, y + c, c, mh, l - r, r, r, mid, l, l, color);
        }
        if (mw > 0 && mh > 0) {
            blit(g, id, x + c, y + c, mw, mh, r, r, mid, mid, l, l, color);
        }
    }

    /** Скруглённый прямоугольник с гладкой 1-px обводкой (fill должен быть непрозрачным). */
    public static void borderedRoundedRect(GuiGraphicsExtractor g, int x, int y, int w, int h,
                                           int radius, int fill, int border) {
        roundedRect(g, x, y, w, h, radius, border);
        if (w > 2 && h > 2) {
            roundedRect(g, x + 1, y + 1, w - 2, h - 2, Math.max(0, radius - 1), fill);
        }
    }

    // =====================================================================
    // Низкоуровневый вывод
    // =====================================================================

    private static double guiScale() {
        return Minecraft.getInstance().getWindow().getGuiScale();
    }

    private static void blit(GuiGraphicsExtractor g, Identifier id,
                             int x, int y, int w, int h,
                             int u, int v, int uw, int vh,
                             int texW, int texH, int color) {
        if (w <= 0 || h <= 0) return;
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, (float) u, (float) v, w, h, uw, vh, texW, texH, color);
    }

    // =====================================================================
    // Генерация текстур
    // =====================================================================

    private static void init() {
        if (ready) return;
        ready = true;

        for (Icon icon : Icon.values()) {
            Sdf sdf = iconSdf(icon);
            String name = icon.name().toLowerCase(Locale.ROOT);
            Identifier[] ids = new Identifier[ICON_LEVELS.length];
            for (int i = 0; i < ICON_LEVELS.length; i++) {
                int n = ICON_LEVELS[i];
                ids[i] = generate("smooth/icon_" + name + "_" + n, n, n, REF / n, 0.8, sdf);
            }
            ICONS.put(icon, ids);
        }

        Sdf circleSdf = (x, y) -> circle(x, y, 32, 32, 32);
        Sdf pillSdf = (x, y) -> seg(x, y, 32, 32, 96, 32, 32);
        Sdf rectSdf = (x, y) -> rbox(x, y, 32, 32, 32, 32, 24);
        for (int i = 0; i < SHAPE_LEVELS.length; i++) {
            int n = SHAPE_LEVELS[i];
            double scale = REF / n;
            CIRCLES[i] = generate("smooth/circle_" + n, n, n, scale, 1.0, circleSdf);
            PILLS[i] = generate("smooth/pill_" + n, n * 2, n, scale, 1.0, pillSdf);
            RECTS[i] = generate("smooth/rounded_rect_" + n, n, n, scale, 1.0, rectSdf);
        }
    }

    /**
     * Рисует SDF в NativeImage (белый цвет + альфа-покрытие) и регистрирует как DynamicTexture.
     * scale — размер пикселя текстуры в логических единицах SDF, soft — ширина полосы сглаживания.
     */
    private static Identifier generate(String path, int w, int h, double scale, double soft, Sdf sdf) {
        Identifier id = Identifier.fromNamespaceAndPath(NAMESPACE, path);
        NativeImage image = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        for (int py = 0; py < h; py++) {
            for (int px = 0; px < w; px++) {
                double d = sdf.dist((px + 0.5) * scale, (py + 0.5) * scale) / scale;
                double a = 0.5 - d * soft;
                a = a < 0.0 ? 0.0 : (a > 1.0 ? 1.0 : a);
                int alpha = (int) Math.round(a * 255.0);
                image.setPixel(px, py, (alpha << 24) | 0x00FFFFFF);
            }
        }
        LinearTexture texture = new LinearTexture(id::toString, image);
        texture.upload();
        Minecraft.getInstance().getTextureManager().register(id, texture);
        return id;
    }

    // =====================================================================
    // SDF-примитивы (координаты в опорной сетке 64x64)
    // =====================================================================

    private static double circle(double x, double y, double cx, double cy, double r) {
        return Math.hypot(x - cx, y - cy) - r;
    }

    private static double seg(double x, double y, double ax, double ay, double bx, double by, double hw) {
        double pax = x - ax;
        double pay = y - ay;
        double bax = bx - ax;
        double bay = by - ay;
        double t = (pax * bax + pay * bay) / (bax * bax + bay * bay);
        t = t < 0.0 ? 0.0 : (t > 1.0 ? 1.0 : t);
        return Math.hypot(pax - bax * t, pay - bay * t) - hw;
    }

    private static double ring(double x, double y, double cx, double cy, double r, double hw) {
        return Math.abs(Math.hypot(x - cx, y - cy) - r) - hw;
    }

    private static double rbox(double x, double y, double cx, double cy, double hx, double hy, double r) {
        double qx = Math.abs(x - cx) - hx + r;
        double qy = Math.abs(y - cy) - hy + r;
        return Math.hypot(Math.max(qx, 0.0), Math.max(qy, 0.0)) + Math.min(Math.max(qx, qy), 0.0) - r;
    }

    private static double rboxOutline(double x, double y, double cx, double cy,
                                      double hx, double hy, double r, double hw) {
        return Math.abs(rbox(x, y, cx, cy, hx, hy, r)) - hw;
    }

    // =====================================================================
    // Иконки
    // =====================================================================

    private static Sdf iconSdf(Icon icon) {
        switch (icon) {
            case PULSE_LOGO: {
                final double[][] p = {
                        {7, 36}, {19, 36}, {26, 25}, {34, 50}, {44, 14}, {51, 36}, {57, 36}
                };
                return (x, y) -> {
                    double d = 1e9;
                    for (int i = 0; i < p.length - 1; i++) {
                        d = Math.min(d, seg(x, y, p[i][0], p[i][1], p[i + 1][0], p[i + 1][1], 3.0));
                    }
                    return d;
                };
            }
            case SUN:
                return (x, y) -> {
                    double d = circle(x, y, 32, 32, 10.5);
                    for (int k = 0; k < 8; k++) {
                        double a = k * Math.PI / 4.0;
                        double c = Math.cos(a);
                        double s = Math.sin(a);
                        d = Math.min(d, seg(x, y,
                                32 + c * 17.0, 32 + s * 17.0,
                                32 + c * 24.5, 32 + s * 24.5, 2.6));
                    }
                    return d;
                };
            case SEARCH:
                return (x, y) -> Math.min(
                        ring(x, y, 27, 27, 15, 3.0),
                        seg(x, y, 38.5, 38.5, 53, 53, 3.5));
            case SETTINGS:
                return (x, y) -> {
                    double rx = x - 32;
                    double ry = y - 32;
                    double d = circle(x, y, 32, 32, 18.5);
                    for (int k = 0; k < 8; k++) {
                        double a = k * Math.PI / 4.0;
                        double c = Math.cos(a);
                        double s = Math.sin(a);
                        double lx = rx * c + ry * s;
                        double ly = -rx * s + ry * c;
                        d = Math.min(d, rbox(lx, ly, 21, 0, 6, 5, 2.0));
                    }
                    return Math.max(d, -circle(x, y, 32, 32, 8.0));
                };
            case DOCK_SLIDERS:
                return (x, y) -> {
                    double l1 = Math.max(seg(x, y, 8, 20, 56, 20, 2.75), -circle(x, y, 24, 20, 11.5));
                    double l2 = Math.max(seg(x, y, 8, 44, 56, 44, 2.75), -circle(x, y, 42, 44, 11.5));
                    double k1 = ring(x, y, 24, 20, 7.5, 2.75);
                    double k2 = ring(x, y, 42, 44, 7.5, 2.75);
                    return Math.min(Math.min(l1, l2), Math.min(k1, k2));
                };
            case DOCK_LAYOUT:
                return (x, y) -> {
                    double box = rboxOutline(x, y, 32, 32, 24, 24, 9, 2.75);
                    double h = seg(x, y, 8, 25, 56, 25, 2.75);
                    double v = seg(x, y, 28, 25, 28, 56, 2.75);
                    return Math.min(box, Math.min(h, v));
                };
            case DOCK_PRESETS:
                return (x, y) -> {
                    double box = rboxOutline(x, y, 32, 36, 24, 20, 8, 2.75);
                    double h = seg(x, y, 8, 34, 56, 34, 2.75);
                    double t1 = seg(x, y, 21, 8, 21, 22, 2.75);
                    double t2 = seg(x, y, 43, 8, 43, 22, 2.75);
                    return Math.min(Math.min(box, h), Math.min(t1, t2));
                };
            case DOCK_CONTRAST:
                return (x, y) -> {
                    double outer = ring(x, y, 32, 32, 23, 2.75);
                    double half = Math.max(circle(x, y, 32, 32, 16), x - 32);
                    return Math.min(outer, half);
                };
            default:
                return (x, y) -> 1e9;
        }
    }
}
