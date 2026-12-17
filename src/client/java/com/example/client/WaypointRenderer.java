package com.example.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class WaypointRenderer {

    private static final int BACKGROUND = 0xB40F0F14;
    private static final int PLATE_HEIGHT = 24;
    private static final FontDescription INTER_FONT =
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("popavisuals", "inter"));

    /** Покачивание камеры из WaypointBobMixin; без миксина остаётся единичной. */
    private static final Matrix4f BOB = new Matrix4f();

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

    private record Projected(Waypoint waypoint, float x, float y, double distance) {
    }

    private static void renderHud(Waypoints module, GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!module.isEnabled() || mc.level == null || mc.player == null || module.all().isEmpty()) return;

        // камера текущего кадра: извлекается до HUD, поэтому без отставания
        CameraRenderState camera = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
        Matrix4f matrix = new Matrix4f(camera.projectionMatrix).mul(BOB).mul(camera.viewRotationMatrix);

        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        Vec3 player = mc.player.getPosition(partialTick);
        List<Projected> visible = new ArrayList<>();

        for (Waypoint w : module.all()) {
            if (!w.visible || w.dimension != mc.level.dimension()) continue;
            Vec3 anchor = w.anchor(mc.level, partialTick);
            double distance = player.distanceTo(w.base(mc.level, partialTick));
            if (distance > module.maxDistance.get()) continue;

            Vec3 rel = anchor.subtract(camera.pos);
            Vector4f clip = matrix.transform(new Vector4f((float) rel.x, (float) rel.y, (float) rel.z, 1.0f));
            if (clip.w <= 0.05f) continue; // за спиной

            float x = (clip.x / clip.w * 0.5f + 0.5f) * g.guiWidth();
            float y = (0.5f - clip.y / clip.w * 0.5f) * g.guiHeight();
            if (x < -80 || x > g.guiWidth() + 80 || y < -40 || y > g.guiHeight() + 40) continue;
            visible.add(new Projected(w, x, y, distance));
        }

        // дальние рисуются первыми
        visible.sort(Comparator.comparingDouble(Projected::distance).reversed());
        for (Projected p : visible) drawPlate(module, g, mc, p);
    }

    private static void drawPlate(Waypoints module, GuiGraphicsExtractor g, Minecraft mc, Projected p) {
        Waypoint w = p.waypoint();
        float anim = w.animation();
        if (anim <= 0.03f) return;

        String title = w.name.length() > 24 ? w.name.substring(0, 23) + "…" : w.name;
        String sub = Math.round(p.distance()) + "m" + (w.isLastKnown() ? " · last" : "");

        Font font = mc.font;
        int textWidth = Math.max(textWidth(font, title), textWidth(font, sub));
        int width = 25 + textWidth + 7;

        float distanceFactor = (float) Math.max(0.8, Math.min(1.0, 1.0 - (p.distance() - 20.0) / 900.0));
        float scale = module.scale.get() * distanceFactor * (0.7f + 0.3f * anim);
        int guiScale = (int) mc.getWindow().getGuiScale();
        float x = Math.round(p.x() * guiScale) / (float) guiScale;
        float y = Math.round(p.y() * guiScale) / (float) guiScale;

        int color = 0xFF000000 | module.color(w.type);
        int left = -width / 2;
        int top = -PLATE_HEIGHT - 5;

        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);

        SmoothIconRenderer.roundedRect(g, left, top, width, PLATE_HEIGHT, 6, GlowRender.fade(BACKGROUND, anim));
        SmoothIconRenderer.roundedRect(g, left + 4, top + 5, 2, PLATE_HEIGHT - 10, 1, GlowRender.fade(color, anim));
        WaypointIcons.draw(g, w.type, left + 10, top + 7, 10, GlowRender.fade(color, anim));
        drawText(g, font, title, left + 25, top + 3, GlowRender.fade(0xFFFFFFFF, anim));
        drawText(g, font, sub, left + 25, top + 13, GlowRender.fade(0xFF9A9AA8, anim));
        WaypointIcons.pointer(g, -5, -5, 10, 5, GlowRender.fade(BACKGROUND, anim));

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

    private static void drawText(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
        if ((color >>> 24) > 8) g.text(font, inter(text), x, y, color, false);
    }

    private static int textWidth(Font font, String text) {
        return font.width(inter(text));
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

        for (Waypoint w : module.all()) {
            if (!w.visible || w.dimension != mc.level.dimension()) continue;
            Vec3 base = w.base(mc.level, partialTick);
            double distance = mc.player.position().distanceTo(base);
            if (distance > module.maxDistance.get()) continue;

            float anim = w.animation();
            int color = 0xFF000000 | module.color(w.type);

            if (beam) {
                // вблизи луч гаснет, чтобы не мешать обзору
                float near = (float) Math.max(0.0, Math.min(1.0, (distance - 3.0) / 8.0));
                float thickness = (float) Math.max(1.0, distance / 60.0);
                glow.neon(
                        new Vec3[]{glow.local(base), glow.local(base.add(0, 24, 0)), glow.local(base.add(0, 64, 0))},
                        new float[]{0.06f * thickness, 0.045f * thickness, 0.02f * thickness},
                        new int[]{
                                GlowRender.fade(color, 0.7f * anim * near),
                                GlowRender.fade(color, 0.35f * anim * near),
                                GlowRender.fade(color, 0.0f)
                        });
            }
            if (ring) {
                int ringColor = GlowRender.fade(color, (0.5f + 0.3f * pulse) * anim);
                glow.ring(glow.local(base.add(0, 0.05, 0)), (0.6f + 0.12f * pulse) * anim, 0.12f, i -> ringColor);
            }
        }
    }
}
