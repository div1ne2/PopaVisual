package com.example.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Локальные координаты модели игрока: 1.0 = блок, +Y вниз, +Z за спину.
 * Неизменяемая форма косметики посчитана один раз, в кадре только трансформация.
 */
public class CosmeticsFeatureRenderer extends RenderLayer<AvatarRenderState, PlayerModel> {

    private static final class Motion {
        double phase;
        double intensity;
        long last = System.nanoTime();
    }

    private static final Int2ObjectOpenHashMap<Motion> MOTION = new Int2ObjectOpenHashMap<>();
    private static final Vec3 ORTHO_VIEW = new Vec3(0, 0, 1);

    /**
     * Пул заданий: отрисовка отложенная, а игрок может сабмититься несколько раз за кадр
     * (мир и инвентарь), поэтому у каждого сабмита свои матрицы.
     */
    private static final Job[] JOBS = new Job[256];
    private static int nextJob;

    // Рабочие буферы (только поток рендера)
    private static final float[] POINTS = new float[64 * 3];
    private static final float[] WIDTHS = new float[64];
    private static final int[] COLORS = new int[64];
    private static final Vector3f TMP = new Vector3f();
    private static Matrix4f matrix;
    private static float unit;

    // ---------- Кэш геометрии ----------

    private static final int HEAD_SEGMENTS = 48;
    private static final float[] HEAD_COS = new float[HEAD_SEGMENTS + 1];
    private static final float[] HEAD_SIN = new float[HEAD_SEGMENTS + 1];

    private static final int CROWN_POINTS = 14;
    private static final float[] CROWN_COS = new float[CROWN_POINTS + 1];
    private static final float[] CROWN_SIN = new float[CROWN_POINTS + 1];

    private static final int HORN_STEPS = 14;
    private static final float[] HORN = new float[(HORN_STEPS + 1) * 3];
    private static final float[] HORN_WIDTH = new float[HORN_STEPS + 1];

    private static final int MEMBRANE_STEPS = 8;

    private static final class WingShape {
        final float[][] membrane = new float[4][];
        final float[][] bones = new float[6][];
        final float[] boneStart = new float[6];
        final float[] boneEnd = new float[6];
        /** root, elbow, wrist, base */
        final float[] anchors;

        WingShape(boolean demon) {
            float[] root = {0.0f, 0.0f};
            float[] elbow = demon ? new float[]{0.30f, -0.46f} : new float[]{0.46f, -0.36f};
            float[] wrist = demon ? new float[]{0.62f, -0.72f} : new float[]{0.82f, -0.56f};
            float[][] tips = demon
                    ? new float[][]{{1.12f, -1.02f}, {1.34f, -0.28f}, {0.98f, 0.22f}, {0.54f, 0.60f}}
                    : new float[][]{{1.35f, -0.38f}, {1.17f, 0.16f}, {0.80f, 0.46f}, {0.38f, 0.50f}};
            float[] base = {0.04f, 0.34f};
            float scallop = demon ? 0.46f : 0.26f;

            anchors = new float[]{root[0], root[1], elbow[0], elbow[1], wrist[0], wrist[1], base[0], base[1]};

            for (int f = 0; f < 4; f++) {
                float[] from = tips[f];
                float[] to = f < 3 ? tips[f + 1] : base;
                float mx = (from[0] + to[0]) / 2;
                float my = (from[1] + to[1]) / 2;
                float cx = mx + (wrist[0] - mx) * scallop;
                float cy = my + (wrist[1] - my) * scallop;
                float[] edge = new float[(MEMBRANE_STEPS + 1) * 2];
                for (int i = 0; i <= MEMBRANE_STEPS; i++) {
                    float t = (float) i / MEMBRANE_STEPS;
                    float u = 1 - t;
                    edge[i * 2] = u * u * from[0] + 2 * u * t * cx + t * t * to[0];
                    edge[i * 2 + 1] = u * u * from[1] + 2 * u * t * cy + t * t * to[1];
                }
                membrane[f] = edge;
            }

            bone(0, 0.030f, 0.022f, root, elbow, wrist);
            for (int i = 0; i < 4; i++) bone(1 + i, 0.018f, 0.005f, wrist, tips[i]);
            float[] claw = {wrist[0] + 0.08f, wrist[1] - (demon ? 0.26f : 0.15f)};
            bone(5, 0.020f, 0.002f, wrist, claw);
        }

        private void bone(int index, float start, float end, float[]... joints) {
            int perSegment = 6;
            int count = (joints.length - 1) * perSegment + 1;
            float[] out = new float[count * 2];
            for (int i = 0; i < count; i++) {
                int segment = Math.min(joints.length - 2, i / perSegment);
                float t = (float) (i - segment * perSegment) / perSegment;
                float[] a = joints[segment];
                float[] b = joints[segment + 1];
                out[i * 2] = a[0] + (b[0] - a[0]) * t;
                out[i * 2 + 1] = a[1] + (b[1] - a[1]) * t;
            }
            bones[index] = out;
            boneStart[index] = start;
            boneEnd[index] = end;
        }
    }

    private static final WingShape DRAGON = new WingShape(false);
    private static final WingShape DEMON = new WingShape(true);

    static {
        for (int i = 0; i <= HEAD_SEGMENTS; i++) {
            double a = Math.PI * 2 * i / HEAD_SEGMENTS;
            HEAD_COS[i] = (float) Math.cos(a);
            HEAD_SIN[i] = (float) Math.sin(a);
        }
        for (int i = 0; i <= CROWN_POINTS; i++) {
            double a = Math.PI * 2 * i / CROWN_POINTS;
            CROWN_COS[i] = (float) Math.cos(a);
            CROWN_SIN[i] = (float) Math.sin(a);
        }
        for (int i = 0; i <= HORN_STEPS; i++) {
            float t = (float) i / HORN_STEPS;
            float u = 1 - t;
            HORN[i * 3] = u * u * 0.14f + 2 * u * t * 0.40f + t * t * 0.27f;
            HORN[i * 3 + 1] = u * u * -0.50f + 2 * u * t * -0.58f + t * t * -0.86f;
            HORN[i * 3 + 2] = u * u * -0.14f + 2 * u * t * -0.16f + t * t * -0.08f;
            HORN_WIDTH[i] = 0.045f * u + 0.003f;
        }
        for (int i = 0; i < JOBS.length; i++) JOBS[i] = new Job();
    }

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

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light,
                       AvatarRenderState state, float yRot, float xRot) {
        if (state.isInvisible || state.isSpectator) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        Cosmetics cfg = select(mc, state.id);
        if (cfg == null) return;

        Job job = JOBS[nextJob];
        nextJob = (nextJob + 1) % JOBS.length;

        job.cfg = cfg;
        job.scale = cfg.scale.get();
        job.time = state.ageInTicks;
        job.wings = !cfg.wings.is("Off");
        job.demon = cfg.wings.is("Demon");
        job.head = cfg.head.get();
        job.wisps = cfg.wisps.is("Off") ? 0 : cfg.wisps.is("3") ? 3 : 2;

        job.root.set(poseStack.last().pose());

        if (job.wings) {
            Motion motion = updateMotion(state, mc.level.getEntity(state.id));
            job.phase = motion.phase;
            job.intensity = motion.intensity;
            poseStack.pushPose();
            getParentModel().body.translateAndRotate(poseStack);
            job.body.set(poseStack.last().pose());
            poseStack.popPose();
        }
        if (!job.head.equals("Off")) {
            poseStack.pushPose();
            getParentModel().head.translateAndRotate(poseStack);
            job.headMatrix.set(poseStack.last().pose());
            poseStack.popPose();
        }

        collector.submitCustomGeometry(GlowRender.IDENTITY, GlowRender.TYPE,
                (pose, buffer) -> job.render(pose, buffer));
    }

    /** Чья косметика рисуется на этом игроке; null — ничья. */
    private static Cosmetics select(Minecraft mc, int id) {
        Cosmetics own = ModuleManager.cosmetics();
        if (own == null) return null;
        if (id == mc.player.getId()) return own.isEnabled() ? own : null;
        Friends friends = Friends.instance();
        if (friends != null && friends.isEnabled()
                && mc.level.getEntity(id) instanceof Player p && FriendManager.isFriend(p)) {
            // присланная другом косметика важнее моей
            Cosmetics shared = friends.sync().cosmeticsOf(p.getScoreboardName());
            if (shared != null) return shared;
            if (own.isEnabled() && own.onFriends.is("On")) return own;
        }
        return own.isEnabled() && own.showOn.is("Everyone") ? own : null;
    }

    private static Motion updateMotion(AvatarRenderState state, Entity entity) {
        Motion m = MOTION.get(state.id);
        if (m == null) {
            if (MOTION.size() > 256) MOTION.clear();
            m = new Motion();
            MOTION.put(state.id, m);
        }
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - m.last) / 1.0e9);
        m.last = now;

        boolean airborne = entity != null && !entity.onGround() && !entity.isPassenger();
        double target = airborne ? 1.0 : Math.min(1.0, state.walkAnimationSpeed);
        m.intensity += (target - m.intensity) * (1.0 - Math.exp(-7.0 * dt));
        m.phase = (m.phase + dt * (1.8 + 6.5 * m.intensity)) % (Math.PI * 2);
        return m;
    }

    private static final class Job {
        final Matrix4f root = new Matrix4f();
        final Matrix4f body = new Matrix4f();
        final Matrix4f headMatrix = new Matrix4f();
        final GlowRender glow = new GlowRender();
        Cosmetics cfg;
        String head;
        boolean wings;
        boolean demon;
        int wisps;
        float scale;
        float time;
        double phase;
        double intensity;

        void render(PoseStack.Pose pose, VertexConsumer buffer) {
            // В инвентаре масштаб — десятки пикселей на блок и проекция ортографическая
            use(root);
            glow.begin(pose, buffer, Vec3.ZERO, unit > 4.0f ? ORTHO_VIEW : null);

            if (wisps > 0) wisps(glow, cfg, scale, time, wisps);
            if (wings) {
                use(body);
                wings(glow, cfg, scale, demon ? DEMON : DRAGON, phase, intensity);
            }
            if (!head.equals("Off")) {
                use(headMatrix);
                switch (head) {
                    case "Halo" -> halo(glow, cfg, scale, time);
                    case "Horns" -> horns(glow, cfg, scale);
                    case "Crown" -> crown(glow, cfg, scale, time);
                    case "China Hat" -> chinaHat(glow, cfg, scale);
                    default -> { }
                }
            }
        }
    }

    private static void use(Matrix4f m) {
        matrix = m;
        unit = m.transformDirection(TMP.set(1, 0, 0)).length();
    }

    /** Переводит точку модели в пространство камеры и кладёт в POINTS[index]. */
    private static void put(int index, float x, float y, float z) {
        matrix.transformPosition(x, y, z, TMP);
        POINTS[index * 3] = TMP.x;
        POINTS[index * 3 + 1] = TMP.y;
        POINTS[index * 3 + 2] = TMP.z;
    }

    private static void point(GlowRender g, int index, int color) {
        g.vertex(POINTS[index * 3], POINTS[index * 3 + 1], POINTS[index * 3 + 2], color);
    }

    // ---------- Крылья ----------

    private static void wingPoint(int index, float[] p, int at, int side, float s,
                                  float cos, float sin, float lift) {
        float px = p[at];
        float x = px * s;
        float bend = px * px * 0.09f * s;
        put(index,
                side * (0.07f + x * cos),
                0.20f + p[at + 1] * s + lift * px,
                0.17f + x * sin - bend);
    }

    private static void wings(GlowRender g, Cosmetics cfg, float s, WingShape shape,
                              double phase, double intensity) {
        double angle = 0.55 + Math.sin(phase) * (0.14 + 0.36 * intensity);
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float lift = (float) (Math.sin(phase - 0.6) * 0.03);
        int hubColor = GlowRender.fade(cfg.palette.color(0.0f, 1.0f), 0.14f);
        int inner = GlowRender.fade(cfg.palette.color(0.2f, 1.0f), 0.16f);
        int hub = MEMBRANE_STEPS + 1;

        for (int side = -1; side <= 1; side += 2) {
            // Перепонка: фестоны между пальцами, прогнутые к запястью
            for (int f = 0; f < shape.membrane.length; f++) {
                for (int i = 0; i <= MEMBRANE_STEPS; i++) {
                    float t = (float) i / MEMBRANE_STEPS;
                    wingPoint(i, shape.membrane[f], i * 2, side, s, cos, sin, lift);
                    WIDTHS[i] = unit * 0.011f * s;
                    COLORS[i] = cfg.palette.color((f + t) / shape.membrane.length, 0.95f);
                }
                wingPoint(hub, shape.anchors, 4, side, s, cos, sin, lift);
                for (int i = 0; i < MEMBRANE_STEPS; i++) {
                    point(g, hub, hubColor);
                    point(g, i, GlowRender.fade(COLORS[i], 0.32f));
                    point(g, i + 1, GlowRender.fade(COLORS[i + 1], 0.32f));
                    point(g, hub, hubColor);
                }
                g.neon(POINTS, WIDTHS, COLORS, MEMBRANE_STEPS + 1);
            }

            // Внутренняя часть перепонки у спины
            for (int i = 0; i < 4; i++) {
                wingPoint(i, shape.anchors, i * 2, side, s, cos, sin, lift);
            }
            for (int i = 0; i < 4; i++) point(g, i, inner);

            // Каркас
            for (int b = 0; b < shape.bones.length; b++) {
                float[] bone = shape.bones[b];
                int count = bone.length / 2;
                float start = shape.boneStart[b];
                float end = shape.boneEnd[b];
                for (int i = 0; i < count; i++) {
                    float along = (float) i / (count - 1);
                    wingPoint(i, bone, i * 2, side, s, cos, sin, lift);
                    WIDTHS[i] = unit * (start + (end - start) * along) * s;
                    COLORS[i] = cfg.palette.color(along * 0.5f, 1.0f);
                }
                g.neon(POINTS, WIDTHS, COLORS, count);
            }
        }
    }

    // ---------- Голова (макушка: y = -0.5) ----------

    private static void headPoint(int index, float s, float x, float y, float z) {
        put(index, x * s, -0.5f + (y + 0.5f) * s, z * s);
    }

    private static void headRing(GlowRender g, Cosmetics cfg, float s,
                                 float radius, float y, float width, float alpha) {
        for (int i = 0; i <= HEAD_SEGMENTS; i++) {
            headPoint(i, s, HEAD_COS[i] * radius, y, HEAD_SIN[i] * radius);
            WIDTHS[i] = unit * width * s;
            COLORS[i] = cfg.palette.color((float) i / HEAD_SEGMENTS, alpha);
        }
        g.neon(POINTS, WIDTHS, COLORS, HEAD_SEGMENTS + 1);
    }

    private static void halo(GlowRender g, Cosmetics cfg, float s, float time) {
        float y = (float) (-0.74 + Math.sin(time * 0.08) * 0.025);
        headRing(g, cfg, s, 0.25f, y, 0.022f, 1.0f);
    }

    private static void horns(GlowRender g, Cosmetics cfg, float s) {
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i <= HORN_STEPS; i++) {
                headPoint(i, s, side * HORN[i * 3], HORN[i * 3 + 1], HORN[i * 3 + 2]);
                WIDTHS[i] = unit * HORN_WIDTH[i] * s;
                COLORS[i] = cfg.palette.color((float) i / HORN_STEPS * 0.5f, 1.0f);
            }
            g.neon(POINTS, WIDTHS, COLORS, HORN_STEPS + 1);
        }
    }

    private static void crown(GlowRender g, Cosmetics cfg, float s, float time) {
        float radius = 0.25f;
        float bottom = -0.56f;
        int low = CROWN_POINTS + 1;
        for (int i = 0; i <= CROWN_POINTS; i++) {
            float x = CROWN_COS[i] * radius;
            float z = CROWN_SIN[i] * radius;
            headPoint(i, s, x, i % 2 == 0 ? -0.63f : -0.76f, z);
            headPoint(low + i, s, x, bottom, z);
            WIDTHS[i] = unit * 0.010f * s;
            COLORS[i] = cfg.palette.color((float) i / CROWN_POINTS, 1.0f);
        }
        for (int i = 0; i < CROWN_POINTS; i++) {
            point(g, low + i, GlowRender.fade(COLORS[i], 0.35f));
            point(g, i, GlowRender.fade(COLORS[i], 0.15f));
            point(g, i + 1, GlowRender.fade(COLORS[i + 1], 0.15f));
            point(g, low + i + 1, GlowRender.fade(COLORS[i + 1], 0.35f));
        }
        g.neon(POINTS, WIDTHS, COLORS, CROWN_POINTS + 1);
        for (int i = 1; i < CROWN_POINTS; i += 2) {
            float pulse = (float) (0.75 + 0.25 * Math.sin(time * 0.15 + i));
            g.orb(POINTS[i * 3], POINTS[i * 3 + 1], POINTS[i * 3 + 2], unit * 0.028f * s * pulse, COLORS[i]);
        }
        headRing(g, cfg, s, radius, bottom, 0.012f, 1.0f);
    }

    private static void chinaHat(GlowRender g, Cosmetics cfg, float s) {
        float radius = 0.52f;
        float rimY = -0.45f;
        int apex = HEAD_SEGMENTS + 1;
        headPoint(apex, s, 0, -0.84f, 0);
        for (int i = 0; i <= HEAD_SEGMENTS; i++) {
            headPoint(i, s, HEAD_COS[i] * radius, rimY, HEAD_SIN[i] * radius);
            COLORS[i] = cfg.palette.color((float) i / HEAD_SEGMENTS, 1.0f);
        }
        for (int i = 0; i < HEAD_SEGMENTS; i++) {
            point(g, apex, GlowRender.fade(COLORS[i], 0.55f));
            point(g, i, GlowRender.fade(COLORS[i], 0.22f));
            point(g, i + 1, GlowRender.fade(COLORS[i + 1], 0.22f));
            point(g, apex, GlowRender.fade(COLORS[i + 1], 0.55f));
        }
        headRing(g, cfg, s, radius, rimY, 0.014f, 1.0f);
    }

    // ---------- Сферы ----------

    private static void wisps(GlowRender g, Cosmetics cfg, float s, float time, int count) {
        int trail = 18;
        double radius = 0.62 + 0.2 * s;
        for (int w = 0; w < count; w++) {
            int base = cfg.palette.color((float) w / count, 1.0f);
            for (int i = 0; i < trail; i++) {
                double t = time - i * 0.9;
                double a = t * 0.09 + Math.PI * 2 * w / count;
                double y = 0.65 + Math.sin(t * 0.065 + w * 2.1) * 0.38;
                float fade = 1.0f - (float) i / (trail - 1);
                put(i, (float) (Math.cos(a) * radius), (float) y, (float) (Math.sin(a) * radius));
                WIDTHS[i] = unit * 0.030f * s * fade;
                COLORS[i] = GlowRender.fade(base, fade * 0.8f);
            }
            g.neon(POINTS, WIDTHS, COLORS, trail);
            g.orb(POINTS[0], POINTS[1], POINTS[2], unit * 0.085f * s, base);
        }
    }
}
