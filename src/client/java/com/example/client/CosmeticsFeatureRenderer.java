package com.example.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Локальные координаты модели игрока: 1.0 = блок, +Y вниз, +Z за спину.
 */
public class CosmeticsFeatureRenderer extends RenderLayer<AvatarRenderState, PlayerModel> {

    private static final class Motion {
        double phase;
        double intensity;
        long last = System.nanoTime();
    }

    /** Переводит точки модели в пространство камеры. */
    private record Space(Matrix4f matrix, float unit) {
        Vec3 at(double x, double y, double z) {
            Vector3f v = matrix.transformPosition(new Vector3f((float) x, (float) y, (float) z));
            return new Vec3(v.x, v.y, v.z);
        }

        float width(double w) {
            return (float) (w * unit);
        }
    }

    private static final Map<Integer, Motion> MOTION = new HashMap<>();

    public CosmeticsFeatureRenderer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    public static void register() {
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((entityType, renderer, helper, context) -> {
            if (renderer instanceof AvatarRenderer<?> avatar) {
                helper.register(new CosmeticsFeatureRenderer(avatar));
            }
        });
    }

    private static Cosmetics module() {
        for (Module m : ModuleManager.MODULES) {
            if (m instanceof Cosmetics cosmetics) return cosmetics;
        }
        return null;
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light,
                       AvatarRenderState state, float yRot, float xRot) {
        Cosmetics cfg = module();
        Minecraft mc = Minecraft.getInstance();
        if (cfg == null || !cfg.isEnabled() || mc.player == null || mc.level == null) return;
        if (state.isInvisible || state.isSpectator) return;
        if (cfg.showOn.is("Self") && state.id != mc.player.getId()) return;

        float s = cfg.scale.get();
        float time = state.ageInTicks;
        Motion motion = updateMotion(state, mc.level.getEntity(state.id));

        if (!cfg.wings.is("Off")) {
            boolean demon = cfg.wings.is("Demon");
            double phase = motion.phase;
            double intensity = motion.intensity;
            poseStack.pushPose();
            getParentModel().body.translateAndRotate(poseStack);
            emit(poseStack, collector, (g, space) -> wings(g, space, cfg, s, demon, phase, intensity));
            poseStack.popPose();
        }

        if (!cfg.head.is("Off")) {
            String type = cfg.head.get();
            poseStack.pushPose();
            getParentModel().head.translateAndRotate(poseStack);
            emit(poseStack, collector, (g, space) -> {
                switch (type) {
                    case "Halo" -> halo(g, space, cfg, s, time);
                    case "Horns" -> horns(g, space, cfg, s);
                    case "Crown" -> crown(g, space, cfg, s, time);
                    case "China Hat" -> chinaHat(g, space, cfg, s);
                    default -> { }
                }
            });
            poseStack.popPose();
        }

        if (!cfg.wisps.is("Off")) {
            int count = Integer.parseInt(cfg.wisps.get());
            emit(poseStack, collector, (g, space) -> wisps(g, space, cfg, s, time, count));
        }
    }

    private static Motion updateMotion(AvatarRenderState state, Entity entity) {
        if (MOTION.size() > 256) MOTION.clear();
        Motion m = MOTION.computeIfAbsent(state.id, id -> new Motion());
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - m.last) / 1.0e9);
        m.last = now;

        boolean airborne = entity != null && !entity.onGround() && !entity.isPassenger();
        double target = airborne ? 1.0 : Math.min(1.0, state.walkAnimationSpeed);
        m.intensity += (target - m.intensity) * (1.0 - Math.exp(-7.0 * dt));
        m.phase = (m.phase + dt * (1.8 + 6.5 * m.intensity)) % (Math.PI * 2);
        return m;
    }

    private static void emit(PoseStack poseStack, SubmitNodeCollector collector,
                             BiConsumer<GlowRender, Space> draw) {
        Matrix4f matrix = new Matrix4f(poseStack.last().pose());
        float unit = matrix.transformDirection(new Vector3f(1, 0, 0)).length();
        // В инвентаре масштаб — десятки пикселей на блок и проекция ортографическая
        Vec3 view = unit > 4.0f ? new Vec3(0, 0, 1) : null;
        Space space = new Space(matrix, unit);
        GlowRender.submit(collector, view, g -> draw.accept(g, space));
    }

    // ---------- Крылья ----------

    private static final double[][] DRAGON_TIPS = {{1.35, -0.38}, {1.17, 0.16}, {0.80, 0.46}, {0.38, 0.50}};
    private static final double[][] DEMON_TIPS = {{1.12, -1.02}, {1.34, -0.28}, {0.98, 0.22}, {0.54, 0.60}};

    private static void wings(GlowRender g, Space space, Cosmetics cfg, float s, boolean demon,
                              double phase, double intensity) {
        double[] root = {0.0, 0.0};
        double[] elbow = demon ? new double[]{0.30, -0.46} : new double[]{0.46, -0.36};
        double[] wrist = demon ? new double[]{0.62, -0.72} : new double[]{0.82, -0.56};
        double[][] tips = demon ? DEMON_TIPS : DRAGON_TIPS;
        double[] base = {0.04, 0.34};
        double scallop = demon ? 0.46 : 0.26;

        double angle = 0.55 + Math.sin(phase) * (0.14 + 0.36 * intensity);
        double lift = Math.sin(phase - 0.6) * 0.03;

        for (int side = -1; side <= 1; side += 2) {
            // Перепонка: фестоны между пальцами, прогнутые к запястью
            for (int f = 0; f < tips.length; f++) {
                double[] from = tips[f];
                double[] to = f + 1 < tips.length ? tips[f + 1] : base;
                double[] mid = {(from[0] + to[0]) / 2, (from[1] + to[1]) / 2};
                double[] control = {mid[0] + (wrist[0] - mid[0]) * scallop, mid[1] + (wrist[1] - mid[1]) * scallop};

                int steps = 8;
                Vec3[] edge = new Vec3[steps + 1];
                float[] widths = new float[steps + 1];
                int[] colors = new int[steps + 1];
                for (int i = 0; i <= steps; i++) {
                    double t = (double) i / steps;
                    double[] p = bezier(from, control, to, t);
                    edge[i] = wing(space, p, side, s, angle, lift);
                    widths[i] = space.width(0.011 * s);
                    colors[i] = cfg.palette.color((float) ((f + t) / tips.length), 0.95f);
                }
                Vec3 hub = wing(space, wrist, side, s, angle, lift);
                int hubColor = GlowRender.fade(cfg.palette.color(0.0f, 1.0f), 0.14f);
                for (int i = 0; i < steps; i++) {
                    g.quad(hub, hubColor,
                            edge[i], GlowRender.fade(colors[i], 0.32f),
                            edge[i + 1], GlowRender.fade(colors[i + 1], 0.32f),
                            hub, hubColor);
                }
                g.neon(edge, widths, colors);
            }

            // Внутренняя часть перепонки у спины
            Vec3 r = wing(space, root, side, s, angle, lift);
            Vec3 e = wing(space, elbow, side, s, angle, lift);
            Vec3 w = wing(space, wrist, side, s, angle, lift);
            Vec3 b = wing(space, base, side, s, angle, lift);
            int inner = GlowRender.fade(cfg.palette.color(0.2f, 1.0f), 0.16f);
            g.quad(r, inner, e, inner, w, inner, b, inner);

            // Каркас
            bone(g, space, cfg, new double[][]{root, elbow, wrist}, side, s, angle, lift, 0.030, 0.022);
            for (double[] tip : tips) {
                bone(g, space, cfg, new double[][]{wrist, tip}, side, s, angle, lift, 0.018, 0.005);
            }
            double[] claw = {wrist[0] + 0.08, wrist[1] - (demon ? 0.26 : 0.15)};
            bone(g, space, cfg, new double[][]{wrist, claw}, side, s, angle, lift, 0.020, 0.002);
        }
    }

    private static Vec3 wing(Space space, double[] p, int side, float s, double angle, double lift) {
        double x = p[0] * s;
        double bend = p[0] * p[0] * 0.09 * s;
        return space.at(
                side * (0.07 + x * Math.cos(angle)),
                0.20 + p[1] * s + lift * p[0],
                0.17 + x * Math.sin(angle) - bend);
    }

    private static double[] bezier(double[] a, double[] c, double[] b, double t) {
        double u = 1 - t;
        return new double[]{
                u * u * a[0] + 2 * u * t * c[0] + t * t * b[0],
                u * u * a[1] + 2 * u * t * c[1] + t * t * b[1]
        };
    }

    private static void bone(GlowRender g, Space space, Cosmetics cfg, double[][] joints, int side, float s,
                             double angle, double lift, double startWidth, double endWidth) {
        int perSegment = 6;
        int count = (joints.length - 1) * perSegment + 1;
        Vec3[] points = new Vec3[count];
        float[] widths = new float[count];
        int[] colors = new int[count];
        for (int i = 0; i < count; i++) {
            int segment = Math.min(joints.length - 2, i / perSegment);
            double t = (double) (i - segment * perSegment) / perSegment;
            double[] a = joints[segment];
            double[] b = joints[segment + 1];
            double[] p = {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t};
            float along = (float) i / (count - 1);
            points[i] = wing(space, p, side, s, angle, lift);
            widths[i] = space.width((startWidth + (endWidth - startWidth) * along) * s);
            colors[i] = cfg.palette.color(along * 0.5f, 1.0f);
        }
        g.neon(points, widths, colors);
    }

    // ---------- Голова (макушка: y = -0.5) ----------

    private static Vec3 headAt(Space space, float s, double x, double y, double z) {
        return space.at(x * s, -0.5 + (y + 0.5) * s, z * s);
    }

    private static void headRing(GlowRender g, Space space, Cosmetics cfg, float s,
                                 double radius, double y, double width, float alpha) {
        int segments = 48;
        Vec3[] points = new Vec3[segments + 1];
        float[] widths = new float[segments + 1];
        int[] colors = new int[segments + 1];
        for (int i = 0; i <= segments; i++) {
            double a = Math.PI * 2 * i / segments;
            points[i] = headAt(space, s, Math.cos(a) * radius, y, Math.sin(a) * radius);
            widths[i] = space.width(width * s);
            colors[i] = cfg.palette.color((float) i / segments, alpha);
        }
        g.neon(points, widths, colors);
    }

    private static void halo(GlowRender g, Space space, Cosmetics cfg, float s, float time) {
        double y = -0.74 + Math.sin(time * 0.08) * 0.025;
        headRing(g, space, cfg, s, 0.25, y, 0.022, 1.0f);
    }

    private static void horns(GlowRender g, Space space, Cosmetics cfg, float s) {
        int steps = 14;
        for (int side = -1; side <= 1; side += 2) {
            Vec3[] points = new Vec3[steps + 1];
            float[] widths = new float[steps + 1];
            int[] colors = new int[steps + 1];
            for (int i = 0; i <= steps; i++) {
                double t = (double) i / steps;
                double u = 1 - t;
                double x = u * u * 0.14 + 2 * u * t * 0.40 + t * t * 0.27;
                double y = u * u * -0.50 + 2 * u * t * -0.58 + t * t * -0.86;
                double z = u * u * -0.14 + 2 * u * t * -0.16 + t * t * -0.08;
                points[i] = headAt(space, s, side * x, y, z);
                widths[i] = space.width((0.045 * u + 0.003) * s);
                colors[i] = cfg.palette.color((float) t * 0.5f, 1.0f);
            }
            g.neon(points, widths, colors);
        }
    }

    private static void crown(GlowRender g, Space space, Cosmetics cfg, float s, float time) {
        int spikes = 7;
        double radius = 0.25;
        double bottom = -0.56;
        double top = -0.63;
        Vec3[] points = new Vec3[spikes * 2 + 1];
        float[] widths = new float[spikes * 2 + 1];
        int[] colors = new int[spikes * 2 + 1];
        for (int i = 0; i <= spikes * 2; i++) {
            double a = Math.PI * i / spikes;
            double y = i % 2 == 0 ? top : -0.76;
            points[i] = headAt(space, s, Math.cos(a) * radius, y, Math.sin(a) * radius);
            widths[i] = space.width(0.010 * s);
            colors[i] = cfg.palette.color((float) i / (spikes * 2), 1.0f);
        }
        for (int i = 0; i < spikes * 2; i++) {
            double a0 = Math.PI * i / spikes;
            double a1 = Math.PI * (i + 1) / spikes;
            Vec3 low0 = headAt(space, s, Math.cos(a0) * radius, bottom, Math.sin(a0) * radius);
            Vec3 low1 = headAt(space, s, Math.cos(a1) * radius, bottom, Math.sin(a1) * radius);
            g.quad(low0, GlowRender.fade(colors[i], 0.35f), points[i], GlowRender.fade(colors[i], 0.15f),
                    points[i + 1], GlowRender.fade(colors[i + 1], 0.15f), low1, GlowRender.fade(colors[i + 1], 0.35f));
        }
        g.neon(points, widths, colors);
        headRing(g, space, cfg, s, radius, bottom, 0.012, 1.0f);
        for (int i = 1; i < spikes * 2; i += 2) {
            float pulse = (float) (0.75 + 0.25 * Math.sin(time * 0.15 + i));
            g.orb(points[i], space.width(0.028 * s * pulse), colors[i]);
        }
    }

    private static void chinaHat(GlowRender g, Space space, Cosmetics cfg, float s) {
        int segments = 48;
        double radius = 0.52;
        double rimY = -0.45;
        Vec3 apex = headAt(space, s, 0, -0.84, 0);
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2 * i / segments;
            double a1 = Math.PI * 2 * (i + 1) / segments;
            int c0 = cfg.palette.color((float) i / segments, 1.0f);
            int c1 = cfg.palette.color((float) (i + 1) / segments, 1.0f);
            Vec3 p0 = headAt(space, s, Math.cos(a0) * radius, rimY, Math.sin(a0) * radius);
            Vec3 p1 = headAt(space, s, Math.cos(a1) * radius, rimY, Math.sin(a1) * radius);
            g.quad(apex, GlowRender.fade(c0, 0.55f), p0, GlowRender.fade(c0, 0.22f),
                    p1, GlowRender.fade(c1, 0.22f), apex, GlowRender.fade(c1, 0.55f));
        }
        headRing(g, space, cfg, s, radius, rimY, 0.014, 1.0f);
    }

    // ---------- Сферы ----------

    private static void wisps(GlowRender g, Space space, Cosmetics cfg, float s, float time, int count) {
        int trail = 18;
        double radius = 0.62 + 0.2 * s;
        for (int w = 0; w < count; w++) {
            float hue = (float) w / count;
            Vec3[] points = new Vec3[trail];
            float[] widths = new float[trail];
            int[] colors = new int[trail];
            for (int i = 0; i < trail; i++) {
                double t = time - i * 0.9;
                double a = t * 0.09 + Math.PI * 2 * w / count;
                double y = 0.65 + Math.sin(t * 0.065 + w * 2.1) * 0.38;
                float fade = 1.0f - (float) i / (trail - 1);
                points[i] = space.at(Math.cos(a) * radius, y, Math.sin(a) * radius);
                widths[i] = space.width(0.030 * s * fade);
                colors[i] = GlowRender.fade(cfg.palette.color(hue, 1.0f), fade * 0.8f);
            }
            g.neon(points, widths, colors);
            g.orb(points[0], space.width(0.085 * s), cfg.palette.color(hue, 1.0f));
        }
    }
}
