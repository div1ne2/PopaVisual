package com.example.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** SDF-иконки меток: генерируются в памяти, без PNG. */
public final class WaypointIcons {

    private static final int SIZE = 32;

    @FunctionalInterface
    private interface Sdf {
        /** Координаты и расстояние в пикселях текстуры 32x32. */
        double dist(double x, double y);
    }

    private static Identifier enemy, point, base, loot, pointer;

    private WaypointIcons() {
    }

    public static void draw(GuiGraphicsExtractor g, Waypoint.Type type, int x, int y, int size, int color) {
        init();
        Identifier id = switch (type) {
            case ENEMY -> enemy;
            case POINT -> point;
            case BASE -> base;
            case LOOT -> loot;
        };
        blit(g, id, x, y, size, size, color);
    }

    /** Треугольник вершиной вниз. */
    public static void pointer(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        init();
        blit(g, pointer, x, y, w, h, color);
    }

    private static void blit(GuiGraphicsExtractor g, Identifier id, int x, int y, int w, int h, int color) {
        if ((color >>> 24) == 0) return;
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0.0f, 0.0f, w, h, SIZE, SIZE, SIZE, SIZE, color);
    }

    private static void init() {
        if (enemy != null) return;

        // прицел
        enemy = generate("enemy", (x, y) -> {
            double r = Math.hypot(x - 16, y - 16);
            double ring = Math.abs(r - 10) - 1.6;
            double dot = r - 3;
            double ax = Math.abs(x - 16), ay = Math.abs(y - 16);
            double vertical = Math.max(ax - 1.6, Math.abs(ay - 11.5) - 4);
            double horizontal = Math.max(ay - 1.6, Math.abs(ax - 11.5) - 4);
            return Math.min(Math.min(ring, dot), Math.min(vertical, horizontal));
        });

        // ромб с точкой
        point = generate("point", (x, y) -> {
            double rhombus = (Math.abs(x - 16) + Math.abs(y - 16) - 13) / Math.sqrt(2);
            return Math.min(Math.abs(rhombus) - 1.7, Math.hypot(x - 16, y - 16) - 3.5);
        });

        // дом
        base = generate("base", (x, y) -> {
            double roof = Math.max((Math.abs(x - 16) * 0.8 - (y - 4)) / 1.28, y - 16);
            double walls = box(x, y, 16, 21, 9, 7);
            double door = box(x, y, 16, 24, 2.8, 5);
            return Math.max(Math.min(roof, walls), -door);
        });

        // сундук
        loot = generate("loot", (x, y) -> {
            double box = Math.abs(box(x, y, 16, 17, 12, 10)) - 1.6;
            double lid = box(x, y, 16, 14, 12, 1.3);
            double lock = box(x, y, 16, 17, 2.6, 3.6);
            return Math.min(box, Math.min(lid, lock));
        });

        // вершина внизу по центру, основание сверху
        pointer = generate("pointer", (x, y) ->
                Math.max(-y, (Math.abs(x - 16) * 2 + y - 32) / Math.sqrt(5)));
    }

    private static double box(double x, double y, double cx, double cy, double hx, double hy) {
        double qx = Math.abs(x - cx) - hx;
        double qy = Math.abs(y - cy) - hy;
        return Math.hypot(Math.max(qx, 0), Math.max(qy, 0)) + Math.min(Math.max(qx, qy), 0);
    }

    private static Identifier generate(String name, Sdf sdf) {
        Identifier id = Identifier.fromNamespaceAndPath("popavisuals", "waypoint/" + name);
        NativeImage image = new NativeImage(NativeImage.Format.RGBA, SIZE, SIZE, false);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                double a = Math.max(0.0, Math.min(1.0, 0.5 - sdf.dist(x + 0.5, y + 0.5) * 0.8));
                image.setPixel(x, y, ((int) Math.round(a * 255) << 24) | 0x00FFFFFF);
            }
        }
        Minecraft.getInstance().getTextureManager().register(id, new LinearTexture(id, image));
        return id;
    }

    private static final class LinearTexture extends DynamicTexture {
        private LinearTexture(Identifier id, NativeImage image) {
            super(id::toString, image);
            this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        }
    }
}
