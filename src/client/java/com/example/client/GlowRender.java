package com.example.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import org.joml.Vector2f;

import java.util.function.Consumer;
import java.util.function.IntUnaryOperator;

/** Аддитивная геометрия в координатах относительно камеры. Внутри только примитивы, без временных объектов. */
public final class GlowRender {

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("popavisuals", "pipeline/glow"))
                    .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
                    .withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false))
                    .withCull(false)
                    .build());

    static final RenderType TYPE = RenderType.create("popavisuals_glow",
            RenderSetup.builder(PIPELINE).createRenderSetup());

    /** Единичная матрица: сабмит копирует позу, поэтому стек можно переиспользовать. */
    static final PoseStack IDENTITY = new PoseStack();

    private static final int DISC_SEGMENTS = 24;
    private static final int RING_SEGMENTS = 96;
    private static final float[] DISC_COS = new float[DISC_SEGMENTS + 1];
    private static final float[] DISC_SIN = new float[DISC_SEGMENTS + 1];
    private static final float[] RING_COS = new float[RING_SEGMENTS + 1];
    private static final float[] RING_SIN = new float[RING_SEGMENTS + 1];

    static {
        for (int i = 0; i <= DISC_SEGMENTS; i++) {
            double a = Math.PI * 2 * i / DISC_SEGMENTS;
            DISC_COS[i] = (float) Math.cos(a);
            DISC_SIN[i] = (float) Math.sin(a);
        }
        for (int i = 0; i <= RING_SEGMENTS; i++) {
            double a = Math.PI * 2 * i / RING_SEGMENTS;
            RING_COS[i] = (float) Math.cos(a);
            RING_SIN[i] = (float) Math.sin(a);
        }
    }

    private PoseStack.Pose pose;
    private VertexConsumer buffer;
    private boolean identity;
    private Vec3 camera = Vec3.ZERO;

    /** null — перспектива из начала координат; иначе фиксированный взгляд (инвентарь). */
    private Vec3 view;

    // Базис биллборда
    private float rx, ry, rz, ux, uy, uz;

    // Боковые смещения предыдущей и текущей точки ленты
    private float sideX, sideY, sideZ;

    GlowRender() {
    }

    GlowRender begin(PoseStack.Pose pose, VertexConsumer buffer, Vec3 camera, Vec3 view) {
        this.pose = pose;
        this.buffer = buffer;
        this.camera = camera;
        this.view = view;
        this.identity = (pose.pose().properties() & Matrix4fc.PROPERTY_IDENTITY) != 0;
        return this;
    }

    /** Геометрия, точки которой уже переведены в пространство камеры. */
    public static void submit(SubmitNodeCollector collector, Vec3 view, Consumer<GlowRender> frame) {
        collector.submitCustomGeometry(IDENTITY, TYPE,
                (pose, buffer) -> frame.accept(new GlowRender().begin(pose, buffer, Vec3.ZERO, view)));
    }

    public static void register(Module module, Consumer<GlowRender> frame) {
        GlowRender renderer = new GlowRender();
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            if (!module.isEnabled()) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) return;
            Vec3 camera = context.levelState().cameraRenderState.pos;
            context.submitNodeCollector().submitCustomGeometry(context.poseStack(), TYPE,
                    (pose, buffer) -> frame.accept(renderer.begin(pose, buffer, camera, null)));
        });
    }

    // ---------- Матовое стекло (GUI) ----------

    public static int textMain() {
        return ClickGuiScreen.mix(0xFFFFFFFF, 0xFF17182A, ClickGuiScreen.lightAmount());
    }

    public static int textMuted() {
        return ClickGuiScreen.mix(0xFFA6A9B8, 0xFF565A6E, ClickGuiScreen.lightAmount());
    }

    public static void drawGlassPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        drawGlassPanel(g, x, y, w, h, InterfaceModule.radius(), 1.0f);
    }

    /** Тень, размытый фон, тонировка и светящаяся рамка. alpha — общая прозрачность для анимаций. */
    public static void drawGlassPanel(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, float alpha) {
        if (w <= 0 || h <= 0 || alpha <= 0.01f) return;
        int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));
        float glow = InterfaceModule.glow();
        float light = ClickGuiScreen.lightAmount();
        int accent = ClickGuiScreen.themeColor() & 0xFFFFFF;

        // тень: три мягких слоя
        for (int i = 3; i >= 1; i--) {
            SmoothIconRenderer.roundedRect(g, x - i, y - i + 2, w + i * 2, h + i * 2, r + i,
                    fade(0xFF000000, alpha * glow * 0.07f));
        }

        if (InterfaceModule.blur() > 0.0f) blurQuad(g, x, y, w, h, r, fade(0xFFFFFFFF, alpha));

        int base = ClickGuiScreen.mix(0xFF0E0E16, 0xFFF4F5FB, light);
        int tint = ClickGuiScreen.mix(base, 0xFF000000 | accent, 0.08f);
        SmoothIconRenderer.roundedRect(g, x, y, w, h, r, fade(tint, alpha * InterfaceModule.opacity()));

        // блик сверху
        if (w > r * 2) {
            g.fillGradient(x + r, y + 1, x + w - r, y + Math.max(2, Math.min(h / 2, 12)),
                    fade(0xFFFFFFFF, alpha * 0.08f), 0x00FFFFFF);
        }

        int top = ClickGuiScreen.mix(0xFFFFFFFF, 0xFF000000 | accent, 0.25f);
        int bottom = 0xFF000000 | accent;
        border(g, x, y, w, h, r, fade(top, alpha * (0.20f + 0.45f * glow)),
                fade(bottom, alpha * (0.08f + 0.30f * glow)));
    }

    /** Кусок размытой текстуры, обрезанный по скруглению в физических пикселях. */
    private static void blurQuad(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        GlassBlur.request();
        Minecraft mc = Minecraft.getInstance();
        float gs = (float) mc.getWindow().getGuiScale();
        int screenW = mc.getWindow().getWidth();
        int screenH = mc.getWindow().getHeight();

        Vector2f a = g.pose().transformPosition(new Vector2f(x, y));
        Vector2f b = g.pose().transformPosition(new Vector2f(x + w, y + h));
        int x0 = Math.round(a.x * gs), y0 = Math.round(a.y * gs);
        int x1 = Math.round(b.x * gs), y1 = Math.round(b.y * gs);
        if (x1 <= x0 || y1 <= y0) return;
        int pr = Math.min(Math.round(r * (x1 - x0) / (float) w), Math.min(x1 - x0, y1 - y0) / 2);

        g.pose().pushMatrix();
        g.pose().identity();
        g.pose().scale(1.0f / gs, 1.0f / gs);
        int start = 0;
        while (start < pr) {
            int in = inset(pr, start);
            int end = start + 1;
            while (end < pr && inset(pr, end) == in) end++;
            blurRect(g, x0 + in, y0 + start, x1 - x0 - in * 2, end - start, screenW, screenH, color);
            blurRect(g, x0 + in, y1 - end, x1 - x0 - in * 2, end - start, screenW, screenH, color);
            start = end;
        }
        blurRect(g, x0, y0 + pr, x1 - x0, y1 - y0 - pr * 2, screenW, screenH, color);
        g.pose().popMatrix();
    }

    private static int inset(int r, int row) {
        double dy = r - 0.5 - row;
        return (int) Math.ceil(r - Math.sqrt(Math.max(0.0, r * r - dy * dy)));
    }

    private static void blurRect(GuiGraphicsExtractor g, int x, int y, int w, int h,
                                 int screenW, int screenH, int color) {
        if (w <= 0 || h <= 0) return;
        // render target перевёрнут по вертикали
        g.blit(RenderPipelines.GUI_TEXTURED, GlassBlur.TEXTURE, x, y, (float) x, (float) (screenH - y),
                w, h, w, -h, screenW, screenH, color);
    }

    private static void border(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int top, int bottom) {
        int left = x + r, right = x + w - r;
        g.fill(left, y, right, y + 1, top);
        g.fill(left, y + h - 1, right, y + h, bottom);
        g.fillGradient(x, y + r, x + 1, y + h - r, top, bottom);
        g.fillGradient(x + w - 1, y + r, x + w, y + h - r, ClickGuiScreen.mix(top, bottom, 0.5f), bottom);
        int prev = r;
        for (int row = 0; row < r; row++) {
            int in = inset(r, row);
            int len = Math.max(1, prev - in);
            int ct = ClickGuiScreen.mix(top, bottom, row / (float) h);
            int cb = ClickGuiScreen.mix(top, bottom, (h - 1 - row) / (float) h);
            g.fill(x + in, y + row, x + in + len, y + row + 1, ct);
            g.fill(x + w - in - len, y + row, x + w - in, y + row + 1, ct);
            g.fill(x + in, y + h - 1 - row, x + in + len, y + h - row, cb);
            g.fill(x + w - in - len, y + h - 1 - row, x + w - in, y + h - row, cb);
            prev = in;
        }
    }

    public static float partialTick() {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    public Vec3 local(Vec3 world) {
        return world.subtract(camera);
    }

    public Vec3 camera() {
        return camera;
    }

    public static int fade(int argb, float multiplier) {
        int a = (int) (((argb >>> 24) & 0xFF) * Math.max(0.0f, Math.min(1.0f, multiplier)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    public void vertex(float x, float y, float z, int color) {
        if (identity) {
            buffer.addVertex(x, y, z).setColor(color);
        } else {
            buffer.addVertex(pose, x, y, z).setColor(color);
        }
    }

    private void vertex(Vec3 p, int color) {
        vertex((float) p.x, (float) p.y, (float) p.z, color);
    }

    public void quad(Vec3 a, int ca, Vec3 b, int cb, Vec3 c, int cc, Vec3 d, int cd) {
        vertex(a, ca);
        vertex(b, cb);
        vertex(c, cc);
        vertex(d, cd);
    }

    // ---------- Ленты ----------

    /** Единичный вектор поперёк ленты в точке i (результат в sideX/Y/Z). p — тройки xyz. */
    private void side(float[] p, int i, int count) {
        int next = Math.min(i + 1, count - 1) * 3;
        int prev = Math.max(i - 1, 0) * 3;
        float dx = p[next] - p[prev];
        float dy = p[next + 1] - p[prev + 1];
        float dz = p[next + 2] - p[prev + 2];
        float ex = view != null ? (float) view.x : p[i * 3];
        float ey = view != null ? (float) view.y : p[i * 3 + 1];
        float ez = view != null ? (float) view.z : p[i * 3 + 2];
        float x = dy * ez - dz * ey;
        float y = dz * ex - dx * ez;
        float z = dx * ey - dy * ex;
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        float inv = length < 1.0e-5f ? 0.0f : 1.0f / length;
        sideX = x * inv;
        sideY = y * inv;
        sideZ = z * inv;
    }

    private void segment(float[] p, int i,
                         float px, float py, float pz, float pw, int c0,
                         float x, float y, float z, float w, int c1) {
        int j = i * 3;
        int k = j - 3;
        int e0 = c0 & 0xFFFFFF;
        int e1 = c1 & 0xFFFFFF;
        vertex(p[k] - px * pw, p[k + 1] - py * pw, p[k + 2] - pz * pw, e0);
        vertex(p[j] - x * w, p[j + 1] - y * w, p[j + 2] - z * w, e1);
        vertex(p[j], p[j + 1], p[j + 2], c1);
        vertex(p[k], p[k + 1], p[k + 2], c0);
        vertex(p[k], p[k + 1], p[k + 2], c0);
        vertex(p[j], p[j + 1], p[j + 2], c1);
        vertex(p[j] + x * w, p[j + 1] + y * w, p[j + 2] + z * w, e1);
        vertex(p[k] + px * pw, p[k + 1] + py * pw, p[k + 2] + pz * pw, e0);
    }

    /** Лента лицом к камере с мягкими краями. */
    public void ribbon(float[] points, float[] widths, int[] colors, int count) {
        float px = 0, py = 0, pz = 0;
        for (int i = 0; i < count; i++) {
            side(points, i, count);
            if (i > 0) {
                segment(points, i, px, py, pz, widths[i - 1], colors[i - 1],
                        sideX, sideY, sideZ, widths[i], colors[i]);
            }
            px = sideX;
            py = sideY;
            pz = sideZ;
        }
    }

    /** Ореол + яркое ядро за один проход: поперечные векторы считаются один раз. */
    public void neon(float[] points, float[] widths, int[] colors, int count) {
        float px = 0, py = 0, pz = 0;
        for (int i = 0; i < count; i++) {
            side(points, i, count);
            if (i > 0) {
                float w0 = widths[i - 1];
                float w1 = widths[i];
                segment(points, i, px, py, pz, w0 * 3.5f, fade(colors[i - 1], 0.35f),
                        sideX, sideY, sideZ, w1 * 3.5f, fade(colors[i], 0.35f));
                segment(points, i, px, py, pz, w0, colors[i - 1],
                        sideX, sideY, sideZ, w1, colors[i]);
            }
            px = sideX;
            py = sideY;
            pz = sideZ;
        }
    }

    private static float[] flatten(Vec3[] points) {
        float[] out = new float[points.length * 3];
        for (int i = 0; i < points.length; i++) {
            out[i * 3] = (float) points[i].x;
            out[i * 3 + 1] = (float) points[i].y;
            out[i * 3 + 2] = (float) points[i].z;
        }
        return out;
    }

    public void ribbon(Vec3[] points, float[] widths, int[] colors) {
        ribbon(flatten(points), widths, colors, points.length);
    }

    public void neon(Vec3[] points, float[] widths, int[] colors) {
        neon(flatten(points), widths, colors, points.length);
    }

    // ---------- Биллборды ----------

    private void basis(float cx, float cy, float cz) {
        float fx = view != null ? (float) view.x : cx;
        float fy = view != null ? (float) view.y : cy;
        float fz = view != null ? (float) view.z : cz;
        float inv = 1.0f / Math.max(1.0e-5f, (float) Math.sqrt(fx * fx + fy * fy + fz * fz));
        fx *= inv;
        fy *= inv;
        fz *= inv;
        float x = -fz;
        float z = fx;
        float length = (float) Math.sqrt(x * x + z * z);
        if (length < 1.0e-3f) {
            rx = 1;
            ry = 0;
            rz = 0;
        } else {
            rx = x / length;
            ry = 0;
            rz = z / length;
        }
        float a = ry * fz - rz * fy;
        float b = rz * fx - rx * fz;
        float c = rx * fy - ry * fx;
        float n = 1.0f / Math.max(1.0e-5f, (float) Math.sqrt(a * a + b * b + c * c));
        ux = a * n;
        uy = b * n;
        uz = c * n;
    }

    public void orb(Vec3 center, float radius, int color) {
        orb((float) center.x, (float) center.y, (float) center.z, radius, color);
    }

    public void orb(float x, float y, float z, float radius, int color) {
        basis(x, y, z);
        billboardDisc(x, y, z, radius, color);
        billboardDisc(x, y, z, radius * 0.35f, color);
    }

    private void billboardDisc(float x, float y, float z, float r, int color) {
        disc(x, y, z, rx * r, ry * r, rz * r, ux * r, uy * r, uz * r, color);
    }

    public void disc(Vec3 center, Vec3 axisA, Vec3 axisB, int color) {
        disc((float) center.x, (float) center.y, (float) center.z,
                (float) axisA.x, (float) axisA.y, (float) axisA.z,
                (float) axisB.x, (float) axisB.y, (float) axisB.z, color);
    }

    private void disc(float x, float y, float z, float ax, float ay, float az,
                      float bx, float by, float bz, int color) {
        int edge = color & 0xFFFFFF;
        float px = x + ax, py = y + ay, pz = z + az;
        for (int i = 1; i <= DISC_SEGMENTS; i++) {
            float c = DISC_COS[i];
            float s = DISC_SIN[i];
            float nx = x + ax * c + bx * s;
            float ny = y + ay * c + by * s;
            float nz = z + az * c + bz * s;
            vertex(x, y, z, color);
            vertex(px, py, pz, edge);
            vertex(nx, ny, nz, edge);
            vertex(x, y, z, color);
            px = nx;
            py = ny;
            pz = nz;
        }
    }

    /** Четырёхконечная искра. */
    public void star(Vec3 center, float size, float rotation, int color) {
        float x = (float) center.x, y = (float) center.y, z = (float) center.z;
        basis(x, y, z);
        int tip = fade(color, 0.15f);
        for (int i = 0; i < 4; i++) {
            double angle = rotation + Math.PI / 2 * i;
            vertex(x, y, z, color);
            around(x, y, z, angle - Math.PI / 4, size * 0.18f, color);
            around(x, y, z, angle, size, tip);
            around(x, y, z, angle + Math.PI / 4, size * 0.18f, color);
        }
        orb(x, y, z, size * 0.6f, fade(color, 0.5f));
    }

    private void around(float x, float y, float z, double angle, float radius, int color) {
        float c = (float) Math.cos(angle) * radius;
        float s = (float) Math.sin(angle) * radius;
        vertex(x + rx * c + ux * s, y + ry * c + uy * s, z + rz * c + uz * s, color);
    }

    // ---------- Кольца ----------

    /** Горизонтальное кольцо: прозрачные края, яркая середина. colorAt получает номер сегмента 0..96. */
    public void ring(Vec3 center, float radius, float width, IntUnaryOperator colorAt) {
        float x = (float) center.x, y = (float) center.y, z = (float) center.z;
        int c0 = colorAt.applyAsInt(0);
        for (int i = 0; i < RING_SEGMENTS; i++) {
            int c1 = colorAt.applyAsInt(i + 1);
            ringSegment(x, y, z, radius, width, i, c0, c1);
            c0 = c1;
        }
    }

    /** Одноцветное кольцо без лямбды. */
    public void ring(float x, float y, float z, float radius, float width, int color) {
        for (int i = 0; i < RING_SEGMENTS; i++) {
            ringSegment(x, y, z, radius, width, i, color, color);
        }
    }

    private void ringSegment(float x, float y, float z, float radius, float width, int i, int c0, int c1) {
        float inner = Math.max(0.0f, radius - width);
        float outer = radius + width;
        float a = RING_COS[i], b = RING_SIN[i], c = RING_COS[i + 1], d = RING_SIN[i + 1];
        int e0 = c0 & 0xFFFFFF;
        int e1 = c1 & 0xFFFFFF;
        vertex(x + a * inner, y, z + b * inner, e0);
        vertex(x + c * inner, y, z + d * inner, e1);
        vertex(x + c * radius, y, z + d * radius, c1);
        vertex(x + a * radius, y, z + b * radius, c0);
        vertex(x + a * radius, y, z + b * radius, c0);
        vertex(x + c * radius, y, z + d * radius, c1);
        vertex(x + c * outer, y, z + d * outer, e1);
        vertex(x + a * outer, y, z + b * outer, e0);
    }

    public static Vec3 flat(Vec3 center, double angle, double radius) {
        return center.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
    }
}
