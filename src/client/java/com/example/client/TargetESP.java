package com.example.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public class TargetESP extends Module {

    private final ModeSetting mode = add(new ModeSetting("Mode", "Corners", "Ghosts", "Ring"));
    private final Palette palette = new Palette(0x7B61FF, 0x38E0FF);
    private final SliderSetting size = add(new SliderSetting("Size", 0.6f, 1.8f, 1.0f));
    private final SliderSetting thickness = add(new SliderSetting("Thickness", 0.01f, 0.08f, 0.028f));
    private final SliderSetting speed = add(new SliderSetting("Speed", 0.3f, 2.5f, 1.0f));

    private LivingEntity wanted;
    private LivingEntity shown;
    private float appear;
    private long lastFrame = System.nanoTime();
    private double time;

    public TargetESP() {
        super("TargetESP");
        GlowRender.register(this, this::render);
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (!isEnabled() || mc.player == null || mc.level == null) return;

        Player player = mc.player;
        LivingEntity nearest = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(6.0),
                e -> e != player && e.isAlive() && !e.isInvisible())) {
            double distance = e.distanceToSqr(player);
            if (distance < best) {
                best = distance;
                nearest = e;
            }
        }
        wanted = nearest;
    }

    private void render(GlowRender g) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastFrame) / 1.0e9f);
        lastFrame = now;
        time += dt * speed.get();

        if (shown != null && shown.level() != Minecraft.getInstance().level) {
            shown = null;
            wanted = null;
            appear = 0;
        }
        if (shown != wanted) {
            appear -= dt * 6.0f;
            if (appear <= 0) {
                appear = 0;
                shown = wanted;
            }
        } else if (shown != null) {
            appear = Math.min(1.0f, appear + dt * 4.0f);
        }
        if (shown == null || appear <= 0) return;

        float eased = 1.0f - (float) Math.pow(1.0f - appear, 3);
        float flash = Math.min(1.0f, shown.hurtTime / 10.0f);
        Vec3 base = g.local(shown.getPosition(GlowRender.partialTick()));
        float width = shown.getBbWidth() * size.get() * (1.0f + 0.35f * (1.0f - eased));
        float height = shown.getBbHeight();

        switch (mode.get()) {
            case "Corners" -> corners(g, base, width, height, eased, flash);
            case "Ghosts" -> ghosts(g, base, width, height, eased, flash);
            default -> scanRing(g, base, width, height, eased, flash);
        }
    }

    private int color(float phase, float alpha, float flash) {
        int argb = palette.color(phase, alpha);
        return flash <= 0 ? argb : lerpColor(argb, 0xFFFF3048, flash);
    }

    private void corners(GlowRender g, Vec3 base, float width, float height, float alpha, float flash) {
        double half = width * 0.5 + 0.12;
        double bob = Math.sin(time * 3.0) * 0.08;
        double length = Math.min(half, height * 0.5) * 0.55;
        float t = thickness.get() * 0.7f;

        for (int i = 0; i < 8; i++) {
            int sx = (i & 1) == 0 ? -1 : 1;
            int sy = (i & 2) == 0 ? -1 : 1;
            int sz = (i & 4) == 0 ? -1 : 1;
            Vec3 corner = base.add(sx * half,
                    height * 0.5 + sy * (height * 0.5 + 0.06) + bob, sz * half);
            int c = color(i / 8.0f, alpha, flash);
            Vec3[] ends = {
                    corner.add(-sx * length, 0, 0),
                    corner.add(0, -sy * length, 0),
                    corner.add(0, 0, -sz * length)
            };
            for (Vec3 end : ends) {
                g.neon(new Vec3[]{corner, corner.lerp(end, 0.5), end},
                        new float[]{t, t, t * 0.4f},
                        new int[]{c, c, GlowRender.fade(c, 0.35f)});
            }
            g.orb(corner, t * 5.0f, GlowRender.fade(c, 0.6f));
        }
    }

    private void ghosts(GlowRender g, Vec3 base, float width, float height, float alpha, float flash) {
        int samples = 32;
        double radius = width * 0.5 + 0.35;
        for (int ghost = 0; ghost < 3; ghost++) {
            double offset = Math.PI * 2 * ghost / 3;
            Vec3[] points = new Vec3[samples];
            float[] widths = new float[samples];
            int[] colors = new int[samples];
            for (int i = 0; i < samples; i++) {
                double past = time - i * 0.018;
                double angle = past * 3.6 + offset;
                double y = height * 0.5 + Math.sin(past * 2.1 + offset) * height * 0.4;
                points[i] = GlowRender.flat(base, angle, radius).add(0, y, 0);
                float tail = 1.0f - i / (float) (samples - 1);
                widths[i] = thickness.get() * 1.6f * tail;
                colors[i] = color(ghost / 3.0f + i * 0.008f, alpha * tail * tail, flash);
            }
            g.neon(points, widths, colors);
            g.orb(points[0], thickness.get() * 7.0f, colors[0]);
        }
    }

    private void scanRing(GlowRender g, Vec3 base, float width, float height, float alpha, float flash) {
        float radius = width * 0.5f + 0.3f;
        double phase = time * 2.2;
        Vec3 center = base.add(0, height * (0.5 - 0.5 * Math.cos(phase)), 0);
        double tail = -Math.sin(phase) * 0.45;

        int segments = 96;
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2 * i / segments;
            double a1 = Math.PI * 2 * (i + 1) / segments;
            Vec3 p0 = GlowRender.flat(center, a0, radius);
            Vec3 p1 = GlowRender.flat(center, a1, radius);
            int c0 = color(i / (float) segments, alpha * 0.55f, flash);
            int c1 = color((i + 1) / (float) segments, alpha * 0.55f, flash);
            g.quad(p0, c0, p1, c1, p1.add(0, tail, 0), GlowRender.fade(c1, 0),
                    p0.add(0, tail, 0), GlowRender.fade(c0, 0));
        }
        g.ring(center, radius, thickness.get() * 4.0f,
                i -> color(i / 96.0f, alpha * 0.4f, flash));
        Vec3[] points = new Vec3[segments + 1];
        float[] widths = new float[segments + 1];
        int[] colors = new int[segments + 1];
        for (int i = 0; i <= segments; i++) {
            points[i] = GlowRender.flat(center, Math.PI * 2 * i / segments, radius);
            widths[i] = thickness.get() * 0.7f;
            colors[i] = color(i / (float) segments, alpha, flash);
        }
        g.neon(points, widths, colors);
    }
}
