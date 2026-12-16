package com.example.mixin.client;

import com.example.client.WaypointRenderer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Забирает матрицу покачивания камеры, чтобы метки не «плавали» при ходьбе. */
@Mixin(GameRenderer.class)
public class WaypointBobMixin {

    @WrapOperation(method = "renderLevel", require = 0, at = @At(value = "INVOKE",
            target = "Lorg/joml/Matrix4f;mul(Lorg/joml/Matrix4fc;)Lorg/joml/Matrix4f;"))
    private Matrix4f popavisuals$captureBob(Matrix4f instance, Matrix4fc right, Operation<Matrix4f> original) {
        WaypointRenderer.captureBob(right);
        return original.call(instance, right);
    }
}
