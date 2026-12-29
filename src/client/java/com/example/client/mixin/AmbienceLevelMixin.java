package com.example.client.mixin;

import com.example.client.Ambience;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
public class AmbienceLevelMixin {

    @Inject(method = "getRainLevel", at = @At("HEAD"), cancellable = true)
    private void popavisuals$rain(float partialTick, CallbackInfoReturnable<Float> cir) {
        Ambience ambience = Ambience.get();
        if (ambience == null || !((Object) this instanceof ClientLevel level)) return;
        float rain = ambience.rainOverride(level);
        if (rain >= 0) cir.setReturnValue(rain);
    }

    @Inject(method = "getThunderLevel", at = @At("HEAD"), cancellable = true)
    private void popavisuals$thunder(float partialTick, CallbackInfoReturnable<Float> cir) {
        Ambience ambience = Ambience.get();
        if (ambience == null || !((Object) this instanceof ClientLevel level)) return;
        if (ambience.rainOverride(level) >= 0) cir.setReturnValue(0.0f);
    }
}
