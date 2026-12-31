package com.example.client.mixin;

import com.example.client.GlassBlur;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
public class GlassBlurMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void popavisuals$blur(CallbackInfo ci) {
        GlassBlur.process();
    }
}
