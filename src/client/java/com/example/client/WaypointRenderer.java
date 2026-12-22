package com.example.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class WaypointRenderer {

    private static final int BACKGROUND = 0xB40F0F14;
    private static final int LOST_COLOR = 0x8A8A96;
    private static final int PLATE_HEIGHT = 24;
    private static final FontDescription INTER_FONT =
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("popavisuals", "inter"));

    /** Покачивание камеры из WaypointBobMixin; без миксина остаётся единичной. */
    private static final Matrix4f BOB = new Matrix4f();
    private static final Matrix4f MATRIX = new Matrix4f();
    private static final Vector4f CLIP = new Vector4f();

    private static final float[] BEAM_POINTS = new float[9];
    private static final float[] BEAM_WIDTHS = new float[3];
    private static final int[] BEAM_COLORS = new int[3];

    /** Тексты плашки: пересобираются только при смене имени или числа метров. */
    private static final class Plate {
        String name;
        Component title;
        Component sub;
        int titleWidth;
        int width;
        long meters = -1;
        boolean last;
    }

    private static final Map<Waypoint, Plate> PLATES = new IdentityHashMap<>();

    private record Projected(Waypoint waypoint, float x, float y, double distanceSq) {}

    private static final List<Projected> VISIBLE = new ArrayList<>();

    private WaypointRenderer() {
    }

    public static void captureBob(Matrix4fc matrix) {
        BOB.set(matrix);
    }

    public static void register(Waypoints module) {
        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("popavisuals", "waypoints"),
                (graphics, delta) -> renderHud(module, graphics, delta));
        GlowRender.register(module, glow -> renderWorld(module, glow));
    }

    // ==========================================
    // 2D-плашки
    // ==========================================

    private static void renderHud(Waypoints module, GuiGraphicsExtractor g, DeltaTracker delta) {
        if (!module.isEnabled()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (mc.level == null || player == null || module.all().isEmpty()) return;

        // камера текущего кадра: извлекается до HUD, поэтому без отставания
        CameraRenderState camera = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
        MATRIX.set(camera.projectionMatrix).mul(BOB).mul(camera.viewRotationMatrix);

        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        double px = Mth.lerp(partialTick, player.xo, player.getX());
        double py = Mth.lerp(partialTick, player.yo, player.getY());
        double pz = Mth.lerp(partialTick, player.zo, player.getZ());
        double max = module.maxDistance.get();
        double maxSq = max * max;
        // guiWidth() округлён вверх, поэтому проекция идёт от реального размера кадра
        float guiScale = (float) mc.getWindow().getGuiScale();
        float screenWidth = mc.getWindow().getWidth() / guiScale;
        float screenHeight = mc.getWindow().getHeight() / guiScale;
        VISIBLE.clear();

        for (Waypoint w : module.all()) {
            if (!w.visible || w.dimension != mc.level.dimension()) continue;
            Vec3 base = w.base(mc.level, partialTick);
            double distanceSq = base.distanceToSqr(px, py, pz);
            if (distanceSq > maxSq) continue;

            Vec3 anchor = w.anchor(mc.level, partialTick);
            MATRIX.transform(CLIP.set(
                    (float) (anchor.x - camera.pos.x),
                    (float) (anchor.y - camera.pos.y),
                    (float) (anchor.z - camera.pos.z), 1.0f));
            if (CLIP.w <= 0.05f) continue; // за спиной

            float x = (CLIP.x / CLIP.w * 0.5f + 0.5f) * screenWidth;
            float y = (0.5f - CLIP.y / CLIP.w * 0.5f) * screenHeight;
            if (x < -80 || x > screenWidth + 80 || y < -40 || y > screenHeight + 40) continue;
            VISIBLE.add(new Projected(w, x, y, distanceSq));
        }

        if (PLATES.size() > module.all().size() + 16) PLATES.clear();
        // дальние рисуются первыми
        VISIBLE.sort((a, b) -> Double.compare(b.distanceSq(), a.distanceSq()));
        for (Projected p : VISIBLE) drawPlate(module, g, mc, p);
        VISIBLE.clear();
    }

    private static void drawPlate(Waypoints module, GuiGraphicsExtractor g, Minecraft mc, Projected p) {
        Waypoint w = p.waypoint();
        float anim = w.animation();
        if (anim <= 0.03f) return;

        double distance = Math.sqrt(p.distanceSq());
        Font font = mc.font;
        Plate plate = PLATES.get(w);
        if (plate == null) {
            plate = new Plate();
            PLATES.put(w, plate);
        }
        if (!w.name.equals(plate.name)) {
            plate.name = w.name;
            plate.title = inter(w.name.length() > 24 ? w.name.substring(0, 23) + "…" : w.name);
            plate.titleWidth = font.width(plate.title);
            plate.meters = -1;
        }
        long meters = Math.round(distance);
        boolean last = w.isEntityBound() && !w.isLive(mc.level);
        if (meters != plate.meters || last != plate.last) {
            boolean reset = plate.meters < 0 || last != plate.last
                    || String.valueOf(meters).length() != String.valueOf(plate.meters).length();
            plate.meters = meters;
            plate.last = last;
            plate.sub = inter(meters + "m" + (last ? " · Last seen" : ""));
            int width = 25 + Math.max(plate.titleWidth, font.width(plate.sub)) + 7;
            width = (width + 3) & ~3;
            // ширина не дрожит при смене цифр
            plate.width = reset ? width : Math.max(plate.width, width);
        }
        int width = plate.width;

        float distanceFactor = (float) Math.max(0.8, Math.min(1.0, 1.0 - (distance - 20.0) / 900.0));
        float scale = module.scale.get() * distanceFactor * (0.7f + 0.3f * anim);
        float guiScale = (float) mc.getWindow().getGuiScale();
        float x = Math.round(p.x() * guiScale) / guiScale;
        float y = Math.round(p.y() * guiScale) / guiScale;

        int color = 0xFF000000 | (last ? LOST_COLOR : module.color(w.type));
        int left = -width / 2;
        int top = -PLATE_HEIGHT - 5;
        int background = GlowRender.fade(BACKGROUND, anim);

        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);

        SmoothIconRenderer.roundedRect(g, left, top, width, PLATE_HEIGHT, 6, background);
        SmoothIconRenderer.roundedRect(g, left + 4, top + 5, 2, PLATE_HEIGHT - 10, 1, GlowRender.fade(color, anim));
        WaypointIcons.draw(g, w.type, left + 10, top + 7, 10, GlowRender.fade(color, anim));
        drawText(g, font, plate.title, left + 25, top + 3, GlowRender.fade(0xFFFFFFFF, anim));
        drawText(g, font, plate.sub, left + 25, top + 13, GlowRender.fade(0xFF9A9AA8, anim));
        WaypointIcons.pointer(g, -5, -5, 10, 5, background);

        g.pose().popMatrix();

        w.left = x + left * scale;
        w.right = x + (left + width) * scale;
        w.top = y + top * scale;
        w.bottom = y;
        w.drawnAt = System.currentTimeMillis();
    }

    private static Component inter(String text) {
        return Component.literal(text).withStyle(style -> style.withFont(INTER_FONT));
    }

    private static void drawText(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color) {
        if ((color >>> 24) > 8) g.text(font, text, x, y, color, false);
    }

    // ==========================================
    // Луч и кольцо в мире
    // ==========================================

    private static void renderWorld(Waypoints module, GlowRender glow) {
        boolean beam = module.beam.is("On");
        boolean ring = module.ring.is("On");
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || (!beam && !ring)) return;

        float partialTick = GlowRender.partialTick();
        float pulse = (float) (0.5 + 0.5 * Math.sin((System.currentTimeMillis() % 100_000L) / 320.0));
        double max = module.maxDistance.get();
        double maxSq = max * max;
        Vec3 camera = glow.camera();

        for (Waypoint w : module.all()) {
            if (!w.visible || w.dimension != mc.level.dimension()) continue;
            Vec3 base = w.base(mc.level, partialTick);
            double distanceSq = mc.player.position().distanceToSqr(base);
            if (distanceSq > maxSq) continue;

            float anim = w.animation();
            boolean lost = w.isEntityBound() && !w.isLive(mc.level);
            int color = 0xFF000000 | (lost ? LOST_COLOR : module.color(w.type));
            float x = (float) (base.x - camera.x);
            float y = (float) (base.y - camera.y);
            float z = (float) (base.z - camera.z);

            if (beam) {
                double distance = Math.sqrt(distanceSq);
                // вблизи луч гаснет, чтобы не мешать обзору
                float near = (float) Math.max(0.0, Math.min(1.0, (distance - 3.0) / 8.0));
                float thickness = (float) Math.max(1.0, distance / 60.0);
                for (int i = 0; i < 3; i++) {
                    BEAM_POINTS[i * 3] = x;
                    BEAM_POINTS[i * 3 + 2] = z;
                }
                BEAM_POINTS[1] = y;
                BEAM_POINTS[4] = y + 24;
                BEAM_POINTS[7] = y + 64;
                BEAM_WIDTHS[0] = 0.06f * thickness;
                BEAM_WIDTHS[1] = 0.045f * thickness;
                BEAM_WIDTHS[2] = 0.02f * thickness;
                BEAM_COLORS[0] = GlowRender.fade(color, 0.7f * anim * near);
                BEAM_COLORS[1] = GlowRender.fade(color, 0.35f * anim * near);
                BEAM_COLORS[2] = GlowRender.fade(color, 0.0f);
                glow.neon(BEAM_POINTS, BEAM_WIDTHS, BEAM_COLORS, 3);
            }
            if (ring) {
                glow.ring(x, y + 0.05f, z, (0.6f + 0.12f * pulse) * anim, 0.12f,
                        GlowRender.fade(color, (0.5f + 0.3f * pulse) * anim));
            }
        }
    }
}
