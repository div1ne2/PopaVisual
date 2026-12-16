package com.example.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class JumpCircles extends Module {

    private final ModeSetting mode = add(new ModeSetting("Mode", "Sparkles", "Neon", "Lotus"));
    private final Palette palette = new Palette(0x7B61FF, 0xFF4DC4);
    private final SliderSetting radius = add(new SliderSetting("Size", 0.6f, 3.0f, 1.5f));
    private final SliderSetting thickness = add(new SliderSetting("Thickness", 0.05f, 0.4f, 0.16f));
    private final SliderSetting duration = add(new SliderSetting("Duration", 0.4f, 2.5f, 1.1f));

    private final List<Circle> circles = new ArrayList<>();
    private boolean wasOnGround = true;
    private double groundY;

    private record Circle(Vec3 pos, long start) {}

    public JumpCircles() {
        super("JumpCircles");
        GlowRender.register(this, this::render);
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (!isEnabled() || mc.player == null || mc.level == null) return;

        Player player = mc.player;
        boolean onGround = player.onGround();

        if (wasOnGround && !onGround && player.getDeltaMovement().y > 0.1) {
            circles.add(new Circle(new Vec3(player.getX(), groundY + 0.03, player.getZ()),
                    System.currentTimeMillis()));
        }
        if (onGround) groundY = player.getY();
        wasOnGround = onGround;
    }

    private void render(GlowRender g) {
        long now = System.currentTimeMillis();
        long life = (long) (duration.get() * 1000);
        circles.removeIf(c -> now - c.start() >= life);

        for (Circle circle : circles) {
            float p = (now - circle.start()) / (float) life;
            float grow = 1.0f - (float) Math.pow(1.0f - p, 3);
            float alpha = Math.min(1.0f, p * 10.0f) * (float) Math.pow(1.0f - p, 1.4);
            Vec3 center = g.local(circle.pos());

            switch (mode.get()) {
                case "Sparkles" -> sparkles(g, center, p, grow, alpha);
                case "Neon" -> neon(g, center, grow, alpha);
                default -> lotus(g, center, p, alpha);
            }
        }
    }

    private void sparkles(GlowRender g, Vec3 center, float p, float grow, float alpha) {
        float r = 0.25f + radius.get() * grow;
        g.ring(center, r, thickness.get() * 2.2f, i -> palette.color(i / 96.0f, alpha * 0.5f));
        g.ring(center, r, thickness.get() * 0.45f, i -> palette.color(i / 96.0f, alpha));

        int count = 14;
        for (int i = 0; i < count; i++) {
            double angle = Math.PI * 2 * i / count + grow * 1.6;
            double lift = 0.15 + Math.sin(p * Math.PI) * (0.25 + (i % 3) * 0.14);
            Vec3 pos = GlowRender.flat(center, angle, r * (1.08 + (i % 2) * 0.16)).add(0, lift, 0);
            g.star(pos, 0.14f * (1.0f - p * 0.6f) * (1.0f + (i % 3) * 0.2f),
                    p * 5.0f + i, palette.color(i / (float) count, alpha));
        }
    }

    private void neon(GlowRender g, Vec3 center, float grow, float alpha) {
        float r = 0.2f + radius.get() * grow;
        float t = thickness.get();
        g.ring(center, r, t * 3.5f, i -> palette.color(i / 96.0f, alpha * 0.3f));
        g.ring(center, r, t, i -> palette.color(i / 96.0f, alpha * 0.85f));
        g.ring(center, r, t * 0.25f, i -> lerpColor(palette.color(i / 96.0f, alpha),
                GlowRender.fade(0xFFFFFFFF, alpha), 0.6f));
    }

    private void lotus(GlowRender g, Vec3 center, float p, float alpha) {
        float open = 1.0f - (float) Math.pow(1.0f - Math.min(1.0f, p * 1.8f), 3);
        float r = radius.get() * (0.25f + 0.75f * open);

        petals(g, center, 10, r, p * 0.6, 0.10f * open, alpha * 0.55f, 0.0f);
        petals(g, center, 8, r * 0.72f, -p * 0.9 + 0.4, 0.28f * open, alpha * 0.65f, 0.33f);
        petals(g, center, 6, r * 0.45f, p * 1.3, 0.45f * open, alpha * 0.8f, 0.66f);

        int core = palette.color(0.0f, alpha);
        g.disc(center, new Vec3(r * 0.4, 0, 0), new Vec3(0, 0, r * 0.4), core);
        g.orb(center.add(0, 0.12, 0), 0.3f * open + 0.05f, core);
        g.ring(center, r * 1.05f, thickness.get() * 0.6f, i -> palette.color(i / 96.0f, alpha * 0.5f));
    }

    private void petals(GlowRender g, Vec3 center, int count, float length, double rotation,
                        float lift, float alpha, float phase) {
        int steps = 20;
        for (int k = 0; k < count; k++) {
            double angle = Math.PI * 2 * k / count + rotation;
            Vec3 dir = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 side = new Vec3(-dir.z, 0, dir.x);
            float half = (float) (length * Math.sin(Math.PI / count) * 0.85);
            int color = palette.color(phase + k / (float) count, alpha);

            Vec3[][] edges = new Vec3[3][steps + 1];
            for (int i = 0; i <= steps; i++) {
                float s = i / (float) steps;
                Vec3 mid = center.add(dir.scale(length * s)).add(0, lift * s * s, 0);
                Vec3 offset = side.scale(half * Math.sin(Math.PI * Math.pow(s, 0.8)));
                edges[0][i] = mid.subtract(offset);
                edges[1][i] = mid;
                edges[2][i] = mid.add(offset);
            }
            int soft = GlowRender.fade(color, 0.12f);
            int rim = GlowRender.fade(color, 0.55f);
            for (int i = 0; i < steps; i++) {
                g.quad(edges[0][i], rim, edges[0][i + 1], rim, edges[1][i + 1], soft, edges[1][i], soft);
                g.quad(edges[1][i], soft, edges[1][i + 1], soft, edges[2][i + 1], rim, edges[2][i], rim);
            }
            float[] widths = new float[steps + 1];
            int[] colors = new int[steps + 1];
            java.util.Arrays.fill(widths, thickness.get() * 0.09f);
            java.util.Arrays.fill(colors, color);
            g.neon(edges[0], widths, colors);
            g.neon(edges[2], widths, colors);
        }
    }
}
