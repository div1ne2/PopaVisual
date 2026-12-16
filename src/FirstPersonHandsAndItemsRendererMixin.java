package com.example.client.mixin;

import com.example.client.HandChams;
import com.example.client.ModuleManager;
import com.example.client.ViewModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class FirstPersonHandsAndItemsRendererMixin {

    @Unique
    private boolean popavisuals$outerPushed = false;

    @Unique
    private boolean popavisuals$innerPushed = false;

    // 0. HandChams: перехват геометрии руки и предмета
    @ModifyVariable(method = "submitArmWithItem", at = @At("HEAD"), argsOnly = true)
    private SubmitNodeCollector popavisuals$wrapCollector(
            SubmitNodeCollector collector,
            PlayerRenderState playerState,
            FirstPersonHandsAndItemsRenderState state,
            float partialTicks,
            float xRot,
            InteractionHand hand,
            float attack,
            ItemStack itemStack,
            float inverseArmHeight,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            int lightCoords
    ) {
        return HandChams.wrap(collector, itemStack);
    }

    // 1. Смещения X/Y/Z в пространстве камеры
    @Inject(method = "submitArmWithItem", at = @At("HEAD"))
    private void onArmStart(
            PlayerRenderState playerState,
            FirstPersonHandsAndItemsRenderState state,
            float partialTicks,
            float xRot,
            InteractionHand hand,
            float attack,
            ItemStack itemStack,
            float inverseArmHeight,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            int lightCoords,
            CallbackInfo ci
    ) {
        this.popavisuals$outerPushed = false;
        this.popavisuals$innerPushed = false;

        ViewModel vm = getViewModel();
        if (vm == null || !vm.isEnabled()) return;

        boolean isMainHand = hand == InteractionHand.MAIN_HAND;
        float ox = isMainHand ? vm.mainX : vm.offX;
        float oy = isMainHand ? vm.mainY : vm.offY;
        float oz = isMainHand ? vm.mainZ : vm.offZ;

        poseStack.pushPose();
        this.popavisuals$outerPushed = true;
        poseStack.translate(ox, oy, oz);
    }

    // 2. Масштаб и повороты ПОСЛЕ того, как игра расположила руку
    @Inject(
        method = "submitArmWithItem",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;applyItemArmTransform(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V",
            shift = At.Shift.AFTER
        )
    )
    private void onAfterArmTransform(
            PlayerRenderState playerState,
            FirstPersonHandsAndItemsRenderState state,
            float partialTicks,
            float xRot,
            InteractionHand hand,
            float attack,
            ItemStack itemStack,
            float inverseArmHeight,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            int lightCoords,
            CallbackInfo ci
    ) {
        ViewModel vm = getViewModel();
        if (vm == null || !vm.isEnabled()) return;

        boolean isMainHand = hand == InteractionHand.MAIN_HAND;
        float sc = isMainHand ? vm.mainScale : vm.offScale;
        float rx = isMainHand ? vm.mainRotX : vm.offRotX;
        float ry = isMainHand ? vm.mainRotY : vm.offRotY;
        float rz = isMainHand ? vm.mainRotZ : vm.offRotZ;

        poseStack.pushPose();
        this.popavisuals$innerPushed = true;

        if (rx != 0.0f) poseStack.rotateDegrees(Axis.XP, rx);
        if (ry != 0.0f) poseStack.rotateDegrees(Axis.YP, ry);
        if (rz != 0.0f) poseStack.rotateDegrees(Axis.ZP, rz);

        poseStack.scale(sc, sc, sc);
    }

    @Inject(method = "submitArmWithItem", at = @At("RETURN"))
    private void onArmReturn(
            PlayerRenderState playerState,
            FirstPersonHandsAndItemsRenderState state,
            float partialTicks,
            float xRot,
            InteractionHand hand,
            float attack,
            ItemStack itemStack,
            float inverseArmHeight,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            int lightCoords,
            CallbackInfo ci
    ) {
        if (this.popavisuals$innerPushed) {
            poseStack.popPose();
            this.popavisuals$innerPushed = false;
        }
        if (this.popavisuals$outerPushed) {
            poseStack.popPose();
            this.popavisuals$outerPushed = false;
        }
    }

    @Unique
    private static ViewModel getViewModel() {
        return (ViewModel) ModuleManager.MODULES.stream()
                .filter(m -> m instanceof ViewModel)
                .findFirst()
                .orElse(null);
    }
}
