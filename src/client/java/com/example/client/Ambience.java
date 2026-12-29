package com.example.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.clock.ClockManager;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.util.Optional;
import java.util.Random;

public final class Ambience extends Module {

    private static Ambience instance;

    private static final RenderPipeline SKY_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("popavisuals", "pipeline/sky"))
                    .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false))
                    .withCull(false)
                    .build());

    private static final RenderType SKY_TYPE = RenderType.create("popavisuals_sky",
            RenderSetup.builder(SKY_PIPELINE).createRenderSetup());

    private final ModeSetting dimensions = add(new ModeSetting("Dimensions", "Overworld", "All"));

    private final BooleanSetting fog = add(new BooleanSetting("Custom Fog", true));
    private final ModeSetting fogMode = add(new ModeSetting("Fog Mode", "Atmospheric", "Custom", "Neon", "No Fog"));
    private final SliderSetting fogStart = add(new SliderSetting("Fog Start", 0, 256, 24));
    private final SliderSetting fogEnd = add(new SliderSetting("Fog End", 8, 512, 160));
    private final SliderSetting fogDensity = add(new SliderSetting("Fog Density", 0.05f, 1.0f, 0.9f));
    private final ModeSetting fogColorMode = add(new ModeSetting("Fog Color Mode", "Sky Match", "Theme", "Custom", "Rainbow"));
    private final ColorSetting fogColor = add(new ColorSetting("Fog Color", 0x8C7BFF));
    private final BooleanSetting fogFluids = add(new BooleanSetting("Affect Water & Lava", false));

    private final ModeSetting skyMode = add(new ModeSetting("Sky Mode", "Gradient", "Galaxy", "Aurora", "Synthwave", "Pastel", "Vanilla"));
    private final ModeSetting skyColors = add(new ModeSetting("Sky Colors", "Custom", "Theme"));
    private final ColorSetting topColor = add(new ColorSetting("Top Color", 0x2A1B6B));
    private final BooleanSetting threeColors = add(new BooleanSetting("Three Colors", true));
    private final ColorSetting middleColor = add(new ColorSetting("Middle Color", 0x7B4FD6));
    private final ColorSetting horizonColor = add(new ColorSetting("Horizon Color", 0xFF7AB0));
    private final SliderSetting starAmount = add(new SliderSetting("Stars Amount", 0, 1500, 700));
    private final SliderSetting starBrightness = add(new SliderSetting("Stars Brightness", 0.1f, 1.0f, 0.8f));
    private final BooleanSetting hideSun = add(new BooleanSetting("Hide Sun / Moon", false));
    private final SliderSetting sunSize = add(new SliderSetting("Sun Size", 0.3f, 3.0f, 1.0f));
    private final SliderSetting sunGlow = add(new SliderSetting("Sun Glow", 0.0f, 1.0f, 0.5f));

    private final ModeSetting timeMode = add(new ModeSetting("Time", "Dynamic", "Custom"));
    private final SliderSetting customTime = add(new SliderSetting("Custom Time", 0, 24000, 12500));
    private final ModeSetting weather = add(new ModeSetting("Custom Weather", "Vanilla", "Clear", "Rain", "Snow"));

    private static final int RINGS = 32, SEGMENTS = 48, MAX_STARS = 1500, BLOBS = 26, AURORA_STEPS = 72;
    private final float[] domeX = new float[(RINGS + 1) * (SEGMENTS + 1)];
    private final float[] domeY = new float[(RINGS + 1) * (SEGMENTS + 1)];
    private final float[] domeZ = new float[(RINGS + 1) * (SEGMENTS + 1)];
    private final int[] ringColor = new int[RINGS + 1];
    private final float[][] stars = new float[MAX_STARS][11];
    private final float[][] blobs = new float[BLOBS][11];

    private PoseStack.Pose pose;
    private VertexConsumer out;
    private float radius;

    private Field clockField;
    private boolean clockBroken;
    private Object overriddenClock;
    private long savedTicks, savedGameTime;
    private long dayTime = 6000;

    public Ambience() {
        super("Ambience", Category.VISUALS);
        instance = this;
        visibility();
        buildGeometry();
    }

    public static Ambience get() {
        return instance;
    }

    private void visibility() {
        for (Setting s : new Setting[]{fogMode, fogColorMode, fogFluids}) s.visibleWhen(fog::get);
        fogStart.visibleWhen(() -> fog.get() && fogMode.is("Custom"));
        fogEnd.visibleWhen(() -> fog.get() && (fogMode.is("Custom") || fogMode.is("Neon")));
        fogDensity.visibleWhen(() -> fog.get() && !fogMode.is("No Fog"));
        fogColor.visibleWhen(() -> fog.get() && fogColorMode.is("Custom"));
        skyColors.visibleWhen(() -> !skyMode.is("Vanilla"));
        topColor.visibleWhen(() -> !skyMode.is("Vanilla") && skyColors.is("Custom"));
        horizonColor.visibleWhen(() -> skyColors.is("Custom"));
        threeColors.visibleWhen(() -> skyMode.is("Gradient"));
        middleColor.visibleWhen(() -> skyMode.is("Gradient") && threeColors.get() && skyColors.is("Custom"));
        starAmount.visibleWhen(() -> skyMode.is("Galaxy") || skyMode.is("Aurora") || skyMode.is("Synthwave"));
        starBrightness.visibleWhen(() -> skyMode.is("Galaxy") || skyMode.is("Aurora") || skyMode.is("Synthwave"));
        hideSun.visibleWhen(() -> !skyMode.is("Vanilla"));
        sunSize.visibleWhen(() -> !skyMode.is("Vanilla") && !hideSun.get());
        sunGlow.visibleWhen(() -> !skyMode.is("Vanilla") && !hideSun.get());
        customTime.visibleWhen(() -> timeMode.is("Custom"));
    }

    private void buildGeometry() {
        for (int r = 0; r <= RINGS; r++) {
            double el = Math.PI * r / RINGS - Math.PI / 2;
            for (int s = 0; s <= SEGMENTS; s++) {
                double az = Math.PI * 2 * s / SEGMENTS;
                int i = r * (SEGMENTS + 1) + s;
                domeX[i] = (float) (Math.cos(el) * Math.cos(az));
                domeY[i] = (float) Math.sin(el);
                domeZ[i] = (float) (Math.cos(el) * Math.sin(az));
            }
        }
        Random random = new Random(7421L);
        for (float[] star : stars) {
            place(star, random.nextFloat() * 6.2832f, (float) Math.asin(0.02 + random.nextFloat() * 0.98));
            star[9] = 0.0011f + random.nextFloat() * random.nextFloat() * 0.0028f;
            star[10] = random.nextFloat() * 6.2832f;
        }
        for (float[] blob : blobs) {
            place(blob, random.nextFloat() * 6.2832f, 0.12f + random.nextFloat() * 0.75f);
            blob[9] = 0.12f + random.nextFloat() * 0.22f;
            blob[10] = random.nextFloat();
        }
    }

    /** Направление (0..2) и касательный базис (3..5 вправо, 6..8 вверх). */
    private static void place(float[] v, float az, float el) {
        float ca = (float) Math.cos(az), sa = (float) Math.sin(az);
        float ce = (float) Math.cos(el), se = (float) Math.sin(el);
        v[0] = ce * ca;
        v[1] = se;
        v[2] = ce * sa;
        v[3] = -sa;
        v[4] = 0;
        v[5] = ca;
        v[6] = -se * ca;
        v[7] = ce;
        v[8] = -se * sa;
    }

    public void register() {
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            Minecraft mc = Minecraft.getInstance();
            if (!active(mc.level) || mc.player == null) return;
            if (mc.gameRenderer.mainCamera().getFluidInCamera() != FogType.NONE || blind(mc)) return;
            boolean sky = !skyMode.is("Vanilla");
            boolean neon = fog.get() && fogMode.is("Neon");
            if (!sky && !neon) return;
            radius = Math.max(64.0f, context.levelState().cameraRenderState.depthFar * 0.85f);
            SubmitNodeCollector collector = context.submitNodeCollector();
            if (sky) {
                collector.order(-2).submitCustomGeometry(context.poseStack(), SKY_TYPE, (p, buffer) -> {
                    pose = p;
                    out = buffer;
                    drawBase();
                });
            }
            collector.order(-1).submitCustomGeometry(context.poseStack(), GlowRender.TYPE, (p, buffer) -> {
                pose = p;
                out = buffer;
                if (sky) drawEffects();
                if (neon) band(-0.02f, 0.03f, 0.22f, fogRgb(), 0.55f);
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::tickClock);
    }

    private boolean active(Level level) {
        return isEnabled() && level != null && (dimensions.is("All") || level.dimension() == Level.OVERWORLD);
    }

    private static boolean blind(Minecraft mc) {
        return mc.player.hasEffect(MobEffects.BLINDNESS) || mc.player.hasEffect(MobEffects.DARKNESS);
    }

    // ---------- Туман ----------

    public void applyFog(FogData data, Camera camera) {
        Minecraft mc = Minecraft.getInstance();
        if (!fog.get() || !active(mc.level) || mc.player == null || blind(mc)) return;
        FogType type = camera.getFluidInCamera();
        boolean fluid = type == FogType.WATER || type == FogType.LAVA;
        if (type != FogType.NONE && !(fluid && fogFluids.get())) return;

        if (fogMode.is("No Fog")) {
            data.environmentalStart = data.renderDistanceStart = 1.0e7f;
            data.environmentalEnd = data.renderDistanceEnd = 1.1e7f;
            return;
        }
        float view = mc.options.getEffectiveRenderDistance() * 16.0f;
        float start, end;
        switch (fogMode.get()) {
            case "Custom" -> {
                end = fogEnd.get();
                start = Math.min(fogStart.get(), end - 1.0f);
            }
            case "Neon" -> {
                end = fogEnd.get();
                start = end * 0.2f;
            }
            default -> {
                end = view;
                start = -view * 0.15f;
            }
        }
        if (fluid) {
            start = Math.min(start, 8.0f);
            end = Math.min(end, type == FogType.LAVA ? 24.0f : 96.0f);
        }
        data.environmentalStart = start;
        data.environmentalEnd = end;
        data.renderDistanceStart = Math.max(end, view) - 8.0f;
        data.renderDistanceEnd = Math.max(end, view);
        int rgb = fogRgb();
        data.color.set(((rgb >> 16) & 0xFF) / 255.0f, ((rgb >> 8) & 0xFF) / 255.0f,
                (rgb & 0xFF) / 255.0f, fogDensity.get());
    }

    private int fogRgb() {
        int rgb = switch (fogColorMode.get()) {
            case "Theme" -> ClickGuiScreen.themeColor();
            case "Custom" -> fogColor.get();
            case "Rainbow" -> java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 12_000L) / 12_000.0f, 0.6f, 1.0f);
            default -> horizon();
        };
        return rgb & 0xFFFFFF;
    }

    // ---------- Цвета неба ----------

    private int horizon() {
        int c = skyColors.is("Theme") ? ClickGuiScreen.themeColor2() : horizonColor.get();
        return switch (skyMode.get()) {
            case "Galaxy" -> shade(c, 0.45f);
            case "Aurora" -> shade(c, 0.30f);
            case "Pastel" -> lerpColor(0xFFFFFFFF, c | 0xFF000000, 0.55f) & 0xFFFFFF;
            default -> c & 0xFFFFFF;
        };
    }

    private int top() {
        int c = skyColors.is("Theme") ? shade(ClickGuiScreen.themeColor(), 0.55f) : topColor.get();
        return switch (skyMode.get()) {
            case "Galaxy" -> shade(c, 0.18f);
            case "Aurora" -> shade(c, 0.15f);
            case "Synthwave" -> shade(c, 0.55f);
            case "Pastel" -> lerpColor(0xFFFFFFFF, c | 0xFF000000, 0.5f) & 0xFFFFFF;
            default -> c & 0xFFFFFF;
        };
    }

    private static int shade(int rgb, float k) {
        return ((int) (((rgb >> 16) & 0xFF) * k) << 16) | ((int) (((rgb >> 8) & 0xFF) * k) << 8)
                | (int) ((rgb & 0xFF) * k);
    }

    private static int argb(int rgb, float alpha) {
        return ((int) (Math.max(0.0f, Math.min(1.0f, alpha)) * 255) << 24) | (rgb & 0xFFFFFF);
    }

    // ---------- Рендер ----------

    private void vertex(float x, float y, float z, int color) {
        out.addVertex(pose, x * radius, y * radius, z * radius).setColor(color);
    }

    /** Точка в касательной плоскости направления v. */
    private void local(float[] v, float a, float b, int color) {
        vertex(v[0] + v[3] * a + v[6] * b, v[1] + v[4] * a + v[7] * b, v[2] + v[5] * a + v[8] * b, color);
    }

    private void drawBase() {
        int top = 0xFF000000 | top();
        int low = 0xFF000000 | horizon();
        boolean three = skyMode.is("Gradient") && threeColors.get();
        int middle = 0xFF000000 | (skyColors.is("Theme")
                ? lerpColor(top, low, 0.5f) : middleColor.get());
        for (int r = 0; r <= RINGS; r++) {
            float h = Math.max(0.0f, domeY[r * (SEGMENTS + 1)]);
            float t = (float) Math.pow(h, 0.6);
            ringColor[r] = !three ? lerpColor(low, top, t)
                    : t < 0.5f ? lerpColor(low, middle, t * 2) : lerpColor(middle, top, t * 2 - 1);
        }
        for (int r = 0; r < RINGS; r++) {
            for (int s = 0; s < SEGMENTS; s++) {
                int a = r * (SEGMENTS + 1) + s, b = a + SEGMENTS + 1;
                vertex(domeX[a], domeY[a], domeZ[a], ringColor[r]);
                vertex(domeX[a + 1], domeY[a + 1], domeZ[a + 1], ringColor[r]);
                vertex(domeX[b + 1], domeY[b + 1], domeZ[b + 1], ringColor[r + 1]);
                vertex(domeX[b], domeY[b], domeZ[b], ringColor[r + 1]);
            }
        }
        if (skyMode.is("Pastel")) clouds();
        if (!hideSun.get()) {
            if (skyMode.is("Synthwave")) retroSun();
            else sunAndMoon();
        }
    }

    private void drawEffects() {
        if (skyMode.is("Galaxy")) {
            for (int i = 0; i < 14; i++) {
                float[] blob = blobs[i];
                int rgb = lerpColor(0xFF5B2BD9, 0xFF1FB6D9, blob[10]);
                soft(blob, 0, 0, blob[9] * 1.7f, blob[9], argb(rgb, 0.16f));
            }
            band(-0.01f, 0.02f, 0.16f, skyColors.is("Theme") ? ClickGuiScreen.themeColor() : horizonColor.get(), 0.7f);
        }
        if (skyMode.is("Aurora")) aurora();
        if (skyMode.is("Galaxy") || skyMode.is("Aurora") || skyMode.is("Synthwave")) drawStars();
    }

    private void drawStars() {
        float time = (System.currentTimeMillis() % 1_000_000L) / 1000.0f;
        int count = Math.min(MAX_STARS, (int) starAmount.get());
        for (int i = 0; i < count; i++) {
            float[] star = stars[i];
            float twinkle = 0.7f + 0.3f * (float) Math.sin(time * 2.0f + star[10]);
            int color = argb(0xE8ECFF, starBrightness.get() * twinkle);
            float size = star[9];
            local(star, -size, 0, color);
            local(star, 0, -size, color);
            local(star, size, 0, color);
            local(star, 0, size, color);
        }
    }

    /** Мягкое эллиптическое пятно с прозрачными краями. */
    private void soft(float[] v, float x, float y, float rx, float ry, int color) {
        int edge = color & 0xFFFFFF;
        float px = x + rx, py = y;
        for (int i = 1; i <= 20; i++) {
            double angle = Math.PI * 2 * i / 20;
            float nx = x + (float) Math.cos(angle) * rx;
            float ny = y + (float) Math.sin(angle) * ry;
            local(v, x, y, color);
            local(v, px, py, edge);
            local(v, nx, ny, edge);
            local(v, x, y, color);
            px = nx;
            py = ny;
        }
    }

    private void clouds() {
        int tint = lerpColor(0xFFFFFFFF, 0xFF000000 | horizon(), 0.2f);
        for (float[] blob : blobs) {
            float s = blob[9];
            soft(blob, 0, 0, s * 1.5f, s * 0.35f, argb(tint, 0.45f));
            soft(blob, s * 0.5f, s * 0.12f, s * 0.8f, s * 0.3f, argb(0xFFFFFF, 0.35f));
            soft(blob, -s * 0.6f, -s * 0.05f, s * 0.9f, s * 0.22f, argb(tint, 0.3f));
        }
    }

    private void band(float bottom, float middle, float height, int rgb, float alpha) {
        int clear = argb(rgb, 0), bright = argb(rgb, alpha);
        for (int s = 0; s < SEGMENTS; s++) {
            double a = Math.PI * 2 * s / SEGMENTS, b = Math.PI * 2 * (s + 1) / SEGMENTS;
            float ax = (float) Math.cos(a), az = (float) Math.sin(a);
            float bx = (float) Math.cos(b), bz = (float) Math.sin(b);
            quad(ax, bottom - 0.08f, az, bx, bottom - 0.08f, bz, middle, clear, bright);
            quad(ax, middle, az, bx, middle, bz, height, bright, clear);
        }
    }

    private void quad(float ax, float ay, float az, float bx, float by, float bz,
                      float upper, int lowColor, int highColor) {
        vertex(ax, ay, az, lowColor);
        vertex(bx, by, bz, lowColor);
        vertex(bx * 0.98f, upper, bz * 0.98f, highColor);
        vertex(ax * 0.98f, upper, az * 0.98f, highColor);
    }

    private void aurora() {
        float time = (System.currentTimeMillis() % 1_000_000L) / 1000.0f;
        for (int layer = 0; layer < 3; layer++) {
            float px = 0, py = 0, pz = 0, pa = 0;
            int pc = 0;
            for (int i = 0; i <= AURORA_STEPS; i++) {
                double az = Math.PI * 2 * i / AURORA_STEPS;
                float wave = (float) (Math.sin(az * 3 + time * 0.25 + layer * 2.1) * 0.09
                        + Math.sin(az * 7 - time * 0.4 + layer) * 0.035);
                float y = 0.22f + layer * 0.13f + wave;
                float horizontal = (float) Math.sqrt(1 - y * y);
                float x = horizontal * (float) Math.cos(az), z = horizontal * (float) Math.sin(az);
                float alpha = 0.3f + 0.2f * (float) Math.sin(az * 11 + time * 1.3 + layer * 3);
                int color = lerpColor(0xFF2CFFA0, 0xFF8A5CFF,
                        0.5f + 0.5f * (float) Math.sin(az * 2 + time * 0.15 + layer));
                if (i > 0) {
                    vertex(px, py - 0.04f, pz, pc & 0xFFFFFF);
                    vertex(x, y - 0.04f, z, color & 0xFFFFFF);
                    vertex(x, y, z, argb(color, alpha));
                    vertex(px, py, pz, argb(pc, pa));
                    vertex(px, py, pz, argb(pc, pa));
                    vertex(x, y, z, argb(color, alpha));
                    vertex(x * 0.94f, y + 0.24f, z * 0.94f, color & 0xFFFFFF);
                    vertex(px * 0.94f, py + 0.24f, pz * 0.94f, pc & 0xFFFFFF);
                }
                px = x;
                py = y;
                pz = z;
                pa = alpha;
                pc = color;
            }
        }
    }

    private final float[] body = new float[9];

    private void sunAndMoon() {
        double angle = (dayTime - 6000) / 24000.0 * Math.PI * 2;
        float sin = (float) Math.sin(angle), cos = (float) Math.cos(angle);
        disc(-sin, cos, 0xFFF2C4, 0.06f * sunSize.get());
        disc(sin, -cos, 0xDCE4FF, 0.04f * sunSize.get());
    }

    private void disc(float x, float y, int rgb, float size) {
        if (y < -0.15f) return;
        body[0] = x;
        body[1] = y;
        body[2] = 0;
        body[3] = 0;
        body[4] = 0;
        body[5] = 1;
        body[6] = -y;
        body[7] = x;
        body[8] = 0;
        soft(body, 0, 0, size * 4, size * 4, argb(rgb, 0.45f * sunGlow.get()));
        soft(body, 0, 0, size * 1.25f, size * 1.25f, argb(rgb, 0.8f));
        int color = argb(rgb, 1);
        for (int i = 0; i < 24; i++) {
            double a = Math.PI * 2 * i / 24, b = Math.PI * 2 * (i + 1) / 24;
            local(body, 0, 0, color);
            local(body, (float) Math.cos(a) * size, (float) Math.sin(a) * size, color);
            local(body, (float) Math.cos(b) * size, (float) Math.sin(b) * size, color);
            local(body, 0, 0, color);
        }
    }

    private void retroSun() {
        place(body, (float) Math.PI, 0.17f);
        float size = 0.22f * sunSize.get();
        soft(body, 0, 0, size * 2.2f, size * 2.2f, argb(0xFF4FA0, 0.6f * sunGlow.get()));
        int slices = 40;
        for (int i = 0; i < slices; i++) {
            float t0 = (float) i / slices, t1 = (float) (i + 1) / slices;
            if (t0 < 0.5f && i % 4 == 0) continue;
            float y0 = (t0 * 2 - 1) * size, y1 = (t1 * 2 - 1) * size;
            float w0 = (float) Math.sqrt(Math.max(0, size * size - y0 * y0));
            float w1 = (float) Math.sqrt(Math.max(0, size * size - y1 * y1));
            int c0 = lerpColor(0xFFFF2E93, 0xFFFFE45C, t0);
            int c1 = lerpColor(0xFFFF2E93, 0xFFFFE45C, t1);
            local(body, -w0, y0, c0);
            local(body, w0, y0, c0);
            local(body, w1, y1, c1);
            local(body, -w1, y1, c1);
        }
    }

    // ---------- Погода ----------

    /** -1 — ваниль, 0 — ясно, 1 — осадки. */
    public float rainOverride(Level level) {
        if (!active(level) || weather.is("Vanilla")) return -1.0f;
        return weather.is("Clear") ? 0.0f : 1.0f;
    }

    public String forcedPrecipitation() {
        Level level = Minecraft.getInstance().level;
        return active(level) && (weather.is("Rain") || weather.is("Snow")) ? weather.get() : null;
    }

    // ---------- Время ----------

    private void tickClock(Minecraft mc) {
        if (mc.level == null || mc.getConnection() == null) {
            overriddenClock = null;
            return;
        }
        Optional<Holder<WorldClock>> holder = mc.level.dimensionType().defaultClock();
        if (holder.isEmpty() || clockBroken) {
            dayTime = 6000;
            return;
        }
        try {
            ClockManager manager = (ClockManager) (Object) mc.getConnection().clockManager();
            Object clock = manager.getInstance(holder.get());
            if (clockField == null || !clockField.getDeclaringClass().isInstance(clock)) {
                clockField = findField(clock.getClass(), "totalTicks");
            }
            long ticks = clockField.getLong(clock);
            long gameTime = mc.level.getGameTime();
            if (active(mc.level) && timeMode.is("Custom")) {
                if (overriddenClock != clock) {
                    overriddenClock = clock;
                    savedTicks = ticks;
                    savedGameTime = gameTime;
                }
                ticks = Math.floorDiv(ticks, 24000L) * 24000L + (long) customTime.get();
                clockField.setLong(clock, ticks);
            } else if (overriddenClock == clock) {
                ticks = savedTicks + gameTime - savedGameTime;
                clockField.setLong(clock, ticks);
                overriddenClock = null;
            }
            dayTime = Math.floorMod(ticks, 24000L);
        } catch (Exception e) {
            clockBroken = true;
            LoggerFactory.getLogger("PopaVisuals/Ambience").warn("Custom Time недоступен", e);
        }
    }

    private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // поле может быть объявлено в родителе
            }
        }
        throw new NoSuchFieldException(type.getName() + ": " + java.util.Arrays.toString(type.getDeclaredFields()));
    }
}
