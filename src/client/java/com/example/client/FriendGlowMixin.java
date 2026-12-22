package com.example.client.mixin;

import com.example.client.Friends;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class FriendGlowMixin {

    @Inject(method = "isCurrentlyGlowing", at = @At("HEAD"), cancellable = true)
    private void popavisuals$glow(CallbackInfoReturnable<Boolean> cir) {
        if (Friends.outlines((Entity) (Object) this)) cir.setReturnValue(true);
    }

    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void popavisuals$color(CallbackInfoReturnable<Integer> cir) {
        if (Friends.outlines((Entity) (Object) this)) cir.setReturnValue(Friends.outlineColor());
    }
}
