package com.example.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.List;

public class TargetESP extends Module {

    private float angle = 0;

    public TargetESP() {
        super("TargetESP");
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        Player player = mc.player;
        
        // Ищем ближайшую сущность в радиусе 6 блоков (кроме себя)
        List<LivingEntity> entities = mc.level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(6.0),
                e -> e != player && e.isAlive());

        if (entities.isEmpty()) return;

        LivingEntity target = entities.get(0);
        
        // Вращение кольца
        angle += 0.15f;
        
        double radius = 0.8 + Math.sin(System.currentTimeMillis() / 200.0) * 0.2; // Пульсация
        int points = 16;
        
        for (int i = 0; i < points; i++) {
            double theta = angle + (2 * Math.PI * i / points);
            double dx = Math.cos(theta) * radius;
            double dz = Math.sin(theta) * radius;
            
            mc.level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                    target.getX() + dx,
                    target.getY() + 1.0,
                    target.getZ() + dz,
                    0, 0, 0);
        }
    }
}
