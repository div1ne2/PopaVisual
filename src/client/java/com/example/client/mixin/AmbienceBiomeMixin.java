package com.example.client.mixin;

import com.example.client.Ambience;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Дождь или снег в любом биоме, только на клиентском потоке. */
@Mixin(Biome.class)
public class AmbienceBiomeMixin {

    @Inject(method = "getPrecipitationAt", at = @At("HEAD"), cancellable = true, require = 0)
    private void popavisuals$precipitation(BlockPos pos, int seaLevel,
                                           CallbackInfoReturnable<Biome.Precipitation> cir) {
        Ambience ambience = Ambience.get();
        if (ambience == null || !Minecraft.getInstance().isSameThread()) return;
        String forced = ambience.forcedPrecipitation();
        if (forced != null) {
            cir.setReturnValue(forced.equals("Snow") ? Biome.Precipitation.SNOW : Biome.Precipitation.RAIN);
        }
    }
}
