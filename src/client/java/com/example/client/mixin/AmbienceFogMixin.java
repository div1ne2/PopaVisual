package com.example.client.mixin;

import com.example.client.Ambience;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Приоритет ниже 1000: Sodium должен прочитать уже изменённый туман. */
@Mixin(value = FogRenderer.class, priority = 900)
public class AmbienceFogMixin {

    @Inject(method = "setupFog", at = @At("RETURN"))
    private void popavisuals$fog(Camera camera, int renderDistance, DeltaTracker delta, float darken,
                                 ClientLevel level, CallbackInfoReturnable<FogData> cir) {
        Ambience ambience = Ambience.get();
        if (ambience != null) ambience.applyFog(cir.getReturnValue(), camera);
    }
}
