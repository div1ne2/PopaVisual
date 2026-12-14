package com.example.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;

public class Trails extends Module {

    public Trails() {
        super("Trails");
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        Player player = mc.player;
        
        // Проверяем, движется ли игрок
        double speedSqr = player.getDeltaMovement().lengthSqr();
        if (speedSqr > 0.005) {
            // Спавним частицы позади игрока (с небольшим разбросом)
            double x = player.getX() - player.getDeltaMovement().x * 2;
            double y = player.getY() + 0.5 + (Math.random() - 0.5) * 0.4;
            double z = player.getZ() - player.getDeltaMovement().z * 2;
            
            // Спавним 2 частицы за тик для более плотного шлейфа
            for (int i = 0; i < 2; i++) {
                double offsetX = (Math.random() - 0.5) * 0.3;
                double offsetZ = (Math.random() - 0.5) * 0.3;
                mc.level.addParticle(ParticleTypes.END_ROD,
                        x + offsetX, y, z + offsetZ,
                        0, 0, 0);
            }
        }
    }
}
