package com.fiskmods.heroes.mixin.client;

import com.fiskmods.heroes.client.animation.FskModelRunner;
import com.fiskmods.heroes.client.animation.HatLayerFixer;
import com.fiskmods.heroes.client.render.tile.CapsShieldItemRenderer;
import com.fiskmods.heroes.common.item.weapon.ItemCapsShield;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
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
        HumanoidModel<?> model = (HumanoidModel<?>) (Object) this;
        FskModelRunner.applyHeroAnimations(model,
                entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        if (entity != null && entity.isUsingItem() && entity.getUseItem().getItem() instanceof ItemCapsShield) {
            HumanoidArm useArm = entity.getUsedItemHand() == InteractionHand.MAIN_HAND
                    ? entity.getMainArm()
                    : entity.getMainArm().getOpposite();
            boolean right = useArm == HumanoidArm.RIGHT;
            ModelPart arm = right ? model.rightArm : model.leftArm;
            arm.xRot = CapsShieldItemRenderer.BLOCK_ARM_X_ROT;
            arm.yRot = right ? -CapsShieldItemRenderer.BLOCK_ARM_Y_ROT_ABS : CapsShieldItemRenderer.BLOCK_ARM_Y_ROT_ABS;
            arm.zRot = 0.0F;
            if (model instanceof PlayerModel<?> pm) {
                if (right) {
                    pm.rightSleeve.copyFrom(pm.rightArm);
                } else {
                    pm.leftSleeve.copyFrom(pm.leftArm);
                }
            }
        }
        HatLayerFixer.applyFixHatPostAnim(model, entity);
    }
}
