package com.fiskmods.heroes.mixin.client;

import com.fiskmods.heroes.client.animation.FskModelRunner;
import com.fiskmods.heroes.client.animation.HatLayerFixer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Resets limb positions to vanilla defaults before {@link HumanoidModel#setupAnim} (preventing
 * any permanent leg/arm offset drift from FSK position edits) and applies active per-hero FSK
 * skeletal animations at {@code TAIL}.
 */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin<T extends LivingEntity> {

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void fiskheroes$resetLimbPoses(T entity, float limbSwing, float limbSwingAmount,
                                           float ageInTicks, float netHeadYaw, float headPitch,
                                           CallbackInfo ci) {
        FskModelRunner.resetModelParts((HumanoidModel<?>) (Object) this);
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void fiskheroes$applyFskAnimations(T entity, float limbSwing, float limbSwingAmount,
                                               float ageInTicks, float netHeadYaw, float headPitch,
                                               CallbackInfo ci) {
        FskModelRunner.applyHeroAnimations((HumanoidModel<?>) (Object) this,
                entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        HatLayerFixer.applyFixHatPostAnim((HumanoidModel<?>) (Object) this, entity);
    }
}
