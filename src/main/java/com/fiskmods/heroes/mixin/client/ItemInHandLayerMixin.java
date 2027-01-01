package com.fiskmods.heroes.mixin.client;

import com.fiskmods.heroes.client.render.tile.CapsShieldItemRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Exposes the exact rendering {@link LivingEntity} to {@link CapsShieldItemRenderer#CURRENT_HOLDER}
 * during third-person held-item rendering so blocking poses and suit liveries work reliably for
 * both the local player and remote entities.
 */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {
    @Unique
    private LivingEntity fiskheroes$prevShieldHolder;

    @Inject(method = "renderArmWithItem", at = @At("HEAD"))
    private void fiskheroes$pushShieldHolder(LivingEntity livingEntity, ItemStack itemStack,
                                             ItemDisplayContext displayContext, HumanoidArm arm,
                                             PoseStack poseStack, MultiBufferSource buffer,
                                             int packedLight, CallbackInfo ci) {
        this.fiskheroes$prevShieldHolder = CapsShieldItemRenderer.CURRENT_HOLDER.get();
        CapsShieldItemRenderer.CURRENT_HOLDER.set(livingEntity);
    }

    @Inject(method = "renderArmWithItem", at = @At("RETURN"))
    private void fiskheroes$popShieldHolder(LivingEntity livingEntity, ItemStack itemStack,
                                            ItemDisplayContext displayContext, HumanoidArm arm,
                                            PoseStack poseStack, MultiBufferSource buffer,
                                            int packedLight, CallbackInfo ci) {
        if (this.fiskheroes$prevShieldHolder != null) {
            CapsShieldItemRenderer.CURRENT_HOLDER.set(this.fiskheroes$prevShieldHolder);
            this.fiskheroes$prevShieldHolder = null;
        } else {
            CapsShieldItemRenderer.CURRENT_HOLDER.remove();
        }
    }
}
