package com.example.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public class HitParticles extends Module {

    private static final int MAX = 768;
    private static final int SPARK = 0, HEART = 1, RING = 2, STAR = 3, ORB = 4, CRYSTAL = 5;
    private static final int HEART_POINTS = 24;

    private final ModeSetting shape = add(new ModeSetting("Shape",
            "Sparks", "Hearts", "Rings", "Stars", "Orbs", "Crystals", "Mixed"));
    private final ModeSetting trigger = add(new ModeSetting("Trigger", "All Hits", "Crits Only", "Kills Only"));
    private final SliderSetting amount = add(new SliderSetting("Amount", 5, 50, 18));
    private final SliderSetting size = add(new SliderSetting("Size", 0.3f, 2.5f, 1.0f));
    private final SliderSetting speed = add(new SliderSetting("Speed", 0.2f, 3.0f, 1.0f));
    private final SliderSetting gravity = add(new SliderSetting("Gravity", -1.0f, 2.0f, 0.8f));
    private final SliderSetting lifetime = add(new SliderSetting("Lifetime", 0.3f, 4.0f, 1.2f));
    private final BooleanSetting bounce = add(new BooleanSetting("Bounce on Ground", true));
    private final ModeSetting colorMode = add(new ModeSetting("Color Mode",
            "Theme Sync", "Custom", "Rainbow", "Target Health"));
    private final ColorSetting color = add(new ColorSetting("Color", 0x7B61FF));

    private static final class Particle {
        boolean active;
        int type, rgb;
        double x, y, z;
        float vx, vy, vz, age, life, size, spin, spinSpeed, alpha, hue;
    }

    private final Particle[] pool = new Particle[MAX];
    private int next;
    private long lastNano;

    private final BlockPos.MutableBlockPos blockPos = new BlockPos.MutableBlockPos();
    private final float[] trail = new float[6];
    private final float[] widths = new float[2];
    private final int[] colors = new int[2];
    private final float[] heartX = new float[HEART_POINTS + 1];
    private final float[] heartY = new float[HEART_POINTS + 1];
    private float rx, rz, ux, uy, uz;

    public HitParticles() {
        super("HitParticles", Category.VISUALS);
        for (int i = 0; i < MAX; i++) pool[i] = new Particle();
        color.visibleWhen(() -> colorMode.is("Custom"));
        bounce.visibleWhen(() -> !shape.is("Rings"));
        for (int i = 0; i <= HEART_POINTS; i++) {
            double t = Math.PI * 2 * i / HEART_POINTS;
            double s = Math.sin(t);
            heartX[i] = (float) (16 * s * s * s / 17.0);
            heartY[i] = (float) ((13 * Math.cos(t) - 5 * Math.cos(2 * t)
                    - 2 * Math.cos(3 * t) - Math.cos(4 * t) + 2.5) / 17.0);
        }
    }

    public void register() {
        GlowRender.register(this, this::render);
    }

    public void onHit(LivingEntity e, boolean crit, boolean killed) {
        if (trigger.is("Crits Only") && !crit) return;
        if (trigger.is("Kills Only") && !killed) return;
        Vec3 eye = Minecraft.getInstance().player.getEyePosition();
        double dx = eye.x - e.getX();
        double dz = eye.z - e.getZ();
        double length = Math.max(0.001, Math.sqrt(dx * dx + dz * dz));
        // точка удара: сторона хитбокса, обращённая к игроку
        double x = e.getX() + dx / length * e.getBbWidth() * 0.5;
        double y = e.getY() + e.getBbHeight() * 0.6;
        double z = e.getZ() + dz / length * e.getBbWidth() * 0.5;
        float health = Math.max(0, Math.min(1, e.getHealth() / Math.max(1, e.getMaxHealth())));
        int healthRgb = java.awt.Color.HSBtoRGB(health * 0.33f, 0.8f, 1.0f) & 0xFFFFFF;

        int count = Math.round(amount.get());
        if (shape.is("Rings")) {
            for (int i = 0; i < 3; i++) spawn(RING, x, y, z, healthRgb, i);
            return;
        }
        if (shape.is("Mixed")) {
            spawn(RING, x, y, z, healthRgb, 0);
            for (int i = 0; i < count; i++) spawn(i % 3 == 0 ? STAR : SPARK, x, y, z, healthRgb, i);
            return;
        }
        int type = switch (shape.get()) {
            case "Hearts" -> HEART;
            case "Stars" -> STAR;
            case "Orbs" -> ORB;
            case "Crystals" -> CRYSTAL;
            default -> SPARK;
        };
        for (int i = 0; i < count; i++) spawn(type, x, y, z, healthRgb, i);
    }

    private static float random(float min, float max) {
        return min + (float) Math.random() * (max - min);
    }

    private void spawn(int type, double x, double y, double z, int healthRgb, int index) {
        Particle p = pool[next];
        next = (next + 1) % MAX;
        p.active = true;
        p.type = type;
        p.x = x;
        p.y = y;
        p.z = z;
        double yaw = Math.random() * Math.PI * 2;
        double vertical = random(-0.6f, 1.0f);
        double flat = Math.sqrt(1 - vertical * vertical);
        float v = speed.get() * random(1.5f, 4.5f) * (type == SPARK ? 1.3f : 0.8f);
        p.vx = (float) (Math.cos(yaw) * flat) * v;
        p.vy = (float) vertical * v + 0.6f;
        p.vz = (float) (Math.sin(yaw) * flat) * v;
        p.age = type == RING ? -index * 0.1f : 0;
        p.life = lifetime.get() * (type == RING ? 0.6f : random(0.7f, 1.0f));
        p.size = size.get() * random(0.7f, 1.2f);
        p.spin = random(0, 6.28f);
        p.spinSpeed = random(-5, 5);
        p.hue = index * 0.047f;
        p.rgb = healthRgb;
        p.alpha = colorMode.is("Custom") ? color.alphaF() : 1.0f;
    }

    private int rgb(Particle p) {
        return switch (colorMode.get()) {
            case "Custom" -> color.get();
            case "Rainbow" -> java.awt.Color.HSBtoRGB(
                    (System.currentTimeMillis() % 3000L) / 3000.0f + p.hue, 0.75f, 1.0f) & 0xFFFFFF;
            case "Target Health" -> p.rgb;
            default -> ClickGuiScreen.themeColor() & 0xFFFFFF;
        };
    }

    private void render(GlowRender r) {
        long now = System.nanoTime();
        float gap = (now - lastNano) / 1.0e9f;
        lastNano = now;
        Minecraft mc = Minecraft.getInstance();
        if (gap > 0.5f) for (Particle p : pool) p.active = false;
        float dt = mc.isPaused() ? 0 : Math.min(0.05f, gap);
        Vec3 camera = r.camera();
        float drag = (float) Math.exp(-1.8f * dt);

        for (Particle p : pool) {
            if (!p.active) continue;
            p.age += dt;
            if (p.age < 0) continue;
            if (p.age >= p.life) {
                p.active = false;
                continue;
            }
            if (p.type != RING) step(mc, p, dt, drag);
            float t = p.age / p.life;
            float alpha = p.alpha * (t < 0.55f ? 1.0f : (1.0f - t) / 0.45f);
            int c = ((int) (alpha * 255) << 24) | rgb(p);
            float x = (float) (p.x - camera.x);
            float y = (float) (p.y - camera.y);
            float z = (float) (p.z - camera.z);

            switch (p.type) {
                case SPARK -> spark(r, p, x, y, z, c);
                case HEART -> heart(r, p, x, y, z, c);
                case RING -> {
                    float out = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
                    r.ring(x, y, z, 0.1f + out * 1.4f * p.size, 0.09f * p.size * (1.0f - t) + 0.01f, c);
                }
                case STAR -> star(r, p, x, y, z, c);
                case ORB -> r.orb(x, y, z, 0.11f * p.size, c);
                default -> crystal(r, p, x, y, z, c);
            }
        }
    }

    private void step(Minecraft mc, Particle p, float dt, float drag) {
        p.vx *= drag;
        p.vy *= drag;
        p.vz *= drag;
        p.vy -= gravity.get() * 9.0f * dt;
        p.spin += p.spinSpeed * dt;
        double nx = p.x + p.vx * dt;
        double ny = p.y + p.vy * dt;
        double nz = p.z + p.vz * dt;
        if (bounce.get() && p.vy < 0 && mc.level != null) {
            blockPos.set((int) Math.floor(nx), (int) Math.floor(ny), (int) Math.floor(nz));
            BlockState state = mc.level.getBlockState(blockPos);
            if (!state.isAir()) {
                VoxelShape shape = state.getCollisionShape(mc.level, blockPos);
                if (!shape.isEmpty()) {
                    double top = blockPos.getY() + shape.max(Direction.Axis.Y);
                    if (ny <= top && p.y >= top - 0.01) {
                        ny = top + 0.01;
                        p.vy = -p.vy * 0.5f;
                        p.vx *= 0.7f;
                        p.vz *= 0.7f;
                    }
                }
            }
        }
        p.x = nx;
        p.y = ny;
        p.z = nz;
    }

    /** Базис плоскости, повёрнутой к камере (координаты уже относительно неё). */
    private void basis(float x, float y, float z) {
        float inv = 1.0f / Math.max(1.0e-4f, (float) Math.sqrt(x * x + y * y + z * z));
        float fx = x * inv, fy = y * inv, fz = z * inv;
        float flat = (float) Math.sqrt(fx * fx + fz * fz);
        if (flat < 1.0e-3f) {
            rx = 1;
            rz = 0;
        } else {
            rx = -fz / flat;
            rz = fx / flat;
        }
        ux = -rz * fy;
        uy = rz * fx - rx * fz;
        uz = rx * fy;
    }

    private void point(GlowRender r, float x, float y, float z, float a, float b, int c) {
        r.vertex(x + rx * a + ux * b, y + uy * b, z + rz * a + uz * b, c);
    }

    private void spark(GlowRender r, Particle p, float x, float y, float z, int c) {
        trail[0] = x - p.vx * 0.09f;
        trail[1] = y - p.vy * 0.09f;
        trail[2] = z - p.vz * 0.09f;
        trail[3] = x;
        trail[4] = y;
        trail[5] = z;
        widths[0] = 0.002f;
        widths[1] = 0.018f * p.size;
        colors[0] = c & 0xFFFFFF;
        colors[1] = c;
        r.neon(trail, widths, colors, 2);
    }

    private void heart(GlowRender r, Particle p, float x, float y, float z, int c) {
        basis(x, y, z);
        float s = 0.13f * p.size;
        float turn = 0.35f + 0.65f * Math.abs((float) Math.cos(p.spin * 0.5f));
        int edge = GlowRender.fade(c, 0.45f);
        for (int i = 0; i < HEART_POINTS; i++) {
            point(r, x, y, z, 0, 0, c);
            point(r, x, y, z, heartX[i] * s * turn, heartY[i] * s, edge);
            point(r, x, y, z, heartX[i + 1] * s * turn, heartY[i + 1] * s, edge);
            point(r, x, y, z, 0, 0, c);
        }
        r.orb(x, y, z, s * 1.8f, GlowRender.fade(c, 0.3f));
    }

    private void star(GlowRender r, Particle p, float x, float y, float z, int c) {
        basis(x, y, z);
        float pulse = 0.75f + 0.25f * (float) Math.sin(p.age * 14 + p.spin);
        float length = 0.2f * p.size * pulse;
        float waist = length * 0.16f;
        float cos = (float) Math.cos(p.spin * 0.4f), sin = (float) Math.sin(p.spin * 0.4f);
        int tip = c & 0xFFFFFF;
        for (int i = 0; i < 4; i++) {
            point(r, x, y, z, 0, 0, c);
            point(r, x, y, z, (cos - sin) * waist * 0.7f, (sin + cos) * waist * 0.7f, c);
            point(r, x, y, z, cos * length, sin * length, tip);
            point(r, x, y, z, (cos + sin) * waist * 0.7f, (sin - cos) * waist * 0.7f, c);
            float old = cos;
            cos = -sin;
            sin = old;
        }
        r.orb(x, y, z, length * 0.45f, c);
    }

    private void crystal(GlowRender r, Particle p, float x, float y, float z, int c) {
        float w = 0.07f * p.size;
        float h = 0.13f * p.size;
        float ax = (float) Math.cos(p.spin) * w;
        float az = (float) Math.sin(p.spin) * w;
        for (int i = 0; i < 4; i++) {
            float bx = -az, bz = ax;
            int face = GlowRender.fade(c, 0.35f + 0.15f * i);
            for (int k = -1; k <= 1; k += 2) {
                r.vertex(x, y + h * k, z, c);
                r.vertex(x + ax, y, z + az, face);
                r.vertex(x + bx, y, z + bz, face);
                r.vertex(x, y + h * k, z, c);
            }
            ax = bx;
            az = bz;
        }
        r.orb(x, y, z, h * 1.2f, GlowRender.fade(c, 0.35f));
    }
}
