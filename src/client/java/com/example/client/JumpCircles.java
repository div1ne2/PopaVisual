package com.example.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

public class JumpCircles extends Module {
    private boolean wasOnGround = true;
    private final List<Ring> activeRings = new ArrayList<>();

    private static class Ring {
        final double x, y, z;
        int age;
        final int maxAge = 15;
        Ring(double x, double y, double z) { this.x = x; this.y = y; this.z = z; }
    }

    public JumpCircles() {
        super("JumpCircles");
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        Player player = mc.player;
        boolean onGround = player.onGround();

        if (wasOnGround && !onGround && player.getDeltaMovement().y > 0.1) {
            activeRings.add(new Ring(player.getX(), player.getY() + 0.1, player.getZ()));
        }
        wasOnGround = onGround;

        if (!activeRings.isEmpty()) {
            for (Ring ring : activeRings) {
                double progress = (double) ring.age / ring.maxAge;
                double radius = 0.4 + progress * 1.2;
                int points = 28;

                for (int i = 0; i < points; i++) {
                    double angle = 2 * Math.PI * i / points;
                    double dx = Math.cos(angle) * radius;
                    double dz = Math.sin(angle) * radius;
                    mc.level.addParticle(ParticleTypes.END_ROD, ring.x + dx, ring.y, ring.z + dz, 0, 0.01, 0);
                }
            }
        }
        activeRings.removeIf(ring -> ++ring.age > ring.maxAge);
    }
}
