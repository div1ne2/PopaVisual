package com.example.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;
import java.util.function.IntUnaryOperator;

/** Аддитивная геометрия в координатах относительно камеры. */
public final class GlowRender {

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("popavisuals", "pipeline/glow"))
                    .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
                    .withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false))
                    .withCull(false)
                    .build());

    private static final RenderType TYPE = RenderType.create("popavisuals_glow",
            RenderSetup.builder(PIPELINE).createRenderSetup());

    private static final Vec3 UP = new Vec3(0, 1, 0);

    private final PoseStack.Pose pose;
    private final VertexConsumer buffer;
    private final Vec3 camera;

    /** null — перспектива из начала координат; иначе фиксированный взгляд (инвентарь). */
    private final Vec3 view;

    private GlowRender(PoseStack.Pose pose, VertexConsumer buffer, Vec3 camera, Vec3 view) {
        this.pose = pose;
        this.buffer = buffer;
        this.camera = camera;
        this.view = view;
    }

    /** Геометрия, точки которой уже переведены в пространство камеры. */
    public static void submit(SubmitNodeCollector collector, Vec3 view, Consumer<GlowRender> frame) {
        collector.submitCustomGeometry(new PoseStack(), TYPE,
                (pose, buffer) -> frame.accept(new GlowRender(pose, buffer, Vec3.ZERO, view)));
    }

    private Vec3 eye(Vec3 point) {
        return view != null ? view : point;
    }

    public static void register(Module module, Consumer<GlowRender> frame) {
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            Minecraft mc = Minecraft.getInstance();
            if (!module.isEnabled() || mc.player == null || mc.level == null) return;
            Vec3 camera = context.levelState().cameraRenderState.pos;
            context.submitNodeCollector().submitCustomGeometry(context.poseStack(), TYPE,
                    (pose, buffer) -> frame.accept(new GlowRender(pose, buffer, camera, null)));
        });
    }

    public static float partialTick() {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    public Vec3 local(Vec3 world) {
        return world.subtract(camera);
    }

    public static int fade(int argb, float multiplier) {
        int a = (int) (((argb >>> 24) & 0xFF) * Math.max(0.0f, Math.min(1.0f, multiplier)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    private void vertex(Vec3 p, int color) {
        buffer.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(color);
    }

    public void quad(Vec3 a, int ca, Vec3 b, int cb, Vec3 c, int cc, Vec3 d, int cd) {
        vertex(a, ca);
        vertex(b, cb);
        vertex(c, cc);
        vertex(d, cd);
    }

    /** Лента лицом к камере с мягкими краями. */
    public void ribbon(Vec3[] points, float[] widths, int[] colors) {
        Vec3 prevA = null;
        Vec3 prevB = null;
        for (int i = 0; i < points.length; i++) {
            Vec3 dir = points[Math.min(i + 1, points.length - 1)].subtract(points[Math.max(i - 1, 0)]);
            Vec3 side = dir.cross(eye(points[i])).normalize().scale(widths[i]);
            Vec3 a = points[i].subtract(side);
            Vec3 b = points[i].add(side);
            if (i > 0) {
                int c0 = colors[i - 1];
                int c1 = colors[i];
                quad(prevA, fade(c0, 0), a, fade(c1, 0), points[i], c1, points[i - 1], c0);
                quad(points[i - 1], c0, points[i], c1, b, fade(c1, 0), prevB, fade(c0, 0));
            }
            prevA = a;
            prevB = b;
        }
    }

    /** Ореол + яркое ядро. */
    public void neon(Vec3[] points, float[] widths, int[] colors) {
        float[] wide = new float[widths.length];
        int[] soft = new int[colors.length];
        for (int i = 0; i < widths.length; i++) {
            wide[i] = widths[i] * 3.5f;
            soft[i] = fade(colors[i], 0.35f);
        }
        ribbon(points, wide, soft);
        ribbon(points, widths, colors);
    }

    public void orb(Vec3 center, float radius, int color) {
        Vec3 forward = eye(center).normalize();
        Vec3 right = forward.cross(UP);
        right = right.lengthSqr() < 1.0e-6 ? new Vec3(1, 0, 0) : right.normalize();
        Vec3 up = right.cross(forward).normalize();
        disc(center, right.scale(radius), up.scale(radius), color);
        disc(center, right.scale(radius * 0.35), up.scale(radius * 0.35), color);
    }

    public void disc(Vec3 center, Vec3 axisA, Vec3 axisB, int color) {
        int segments = 24;
        int edge = fade(color, 0);
        Vec3 prev = center.add(axisA);
        for (int i = 1; i <= segments; i++) {
            double angle = Math.PI * 2 * i / segments;
            Vec3 next = center.add(axisA.scale(Math.cos(angle))).add(axisB.scale(Math.sin(angle)));
            quad(center, color, prev, edge, next, edge, center, color);
            prev = next;
        }
    }

    /** Четырёхконечная искра. */
    public void star(Vec3 center, float size, float rotation, int color) {
        Vec3 forward = eye(center).normalize();
        Vec3 right = forward.cross(UP);
        right = right.lengthSqr() < 1.0e-6 ? new Vec3(1, 0, 0) : right.normalize();
        Vec3 up = right.cross(forward).normalize();
        int tip = fade(color, 0.15f);
        for (int i = 0; i < 4; i++) {
            double angle = rotation + Math.PI / 2 * i;
            quad(center, color,
                    around(center, right, up, angle - Math.PI / 4, size * 0.18), color,
                    around(center, right, up, angle, size), tip,
                    around(center, right, up, angle + Math.PI / 4, size * 0.18), color);
        }
        orb(center, size * 0.6f, fade(color, 0.5f));
    }

    private static Vec3 around(Vec3 c, Vec3 right, Vec3 up, double angle, double radius) {
        return c.add(right.scale(Math.cos(angle) * radius)).add(up.scale(Math.sin(angle) * radius));
    }

    /** Горизонтальное кольцо: прозрачные края, яркая середина. colorAt получает номер сегмента 0..96. */
    public void ring(Vec3 center, float radius, float width, IntUnaryOperator colorAt) {
        int segments = 96;
        float inner = Math.max(0.0f, radius - width);
        float outer = radius + width;
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2 * i / segments;
            double a1 = Math.PI * 2 * (i + 1) / segments;
            int c0 = colorAt.applyAsInt(i);
            int c1 = colorAt.applyAsInt(i + 1);
            quad(flat(center, a0, inner), fade(c0, 0), flat(center, a1, inner), fade(c1, 0),
                    flat(center, a1, radius), c1, flat(center, a0, radius), c0);
            quad(flat(center, a0, radius), c0, flat(center, a1, radius), c1,
                    flat(center, a1, outer), fade(c1, 0), flat(center, a0, outer), fade(c0, 0));
        }
    }

    public static Vec3 flat(Vec3 center, double angle, double radius) {
        return center.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
    }
}
