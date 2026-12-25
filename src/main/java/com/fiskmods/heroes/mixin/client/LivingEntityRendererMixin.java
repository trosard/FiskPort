package com.fiskmods.heroes.mixin.client;

import com.fiskmods.heroes.client.animation.FskModelRunner;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applies whole-body FiskHeroes FSK transforms ({@code out "pivot"}, {@code out "rotate"},
 * {@code out "translate"}) to the {@link PoseStack} during entity rotation setup so flight leaning,
 * Superman/Iron Man horizontal boost flight, hover tilt, barrel rolls, and speedster lean render properly.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity> {

    @Inject(method = "setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At("TAIL"))
    private void fiskheroes$applyBodyFskTransforms(T entity, PoseStack poseStack, float bob,
                                                   float yBodyRot, float partialTick, float scale,
                                                   CallbackInfo ci) {
        FskModelRunner.applyBodyTransforms(entity, poseStack, yBodyRot, partialTick);
    }
}
