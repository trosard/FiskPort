package com.fiskmods.heroes.mixin.client;

import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents vanilla Minecraft's 64x32 {@link HumanoidArmorLayer} from rendering FiskHeroes suits,
 * which are rendered cleanly at 64x64 dual-layer resolution by {@code HeroSuitLayer}.
 */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin<T extends LivingEntity, M extends HumanoidModel<T>, A extends HumanoidModel<T>> {

    @Inject(method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;)V",
            at = @At("HEAD"), cancellable = true)
    private void fiskheroes$skipVanillaArmor6(PoseStack poseStack, MultiBufferSource buffer, T entity,
                                              EquipmentSlot slot, int packedLight, A model,
                                              CallbackInfo ci) {
        if (entity.getItemBySlot(slot).getItem() instanceof ItemHeroArmor) {
            ci.cancel();
        }
    }

    @Inject(method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void fiskheroes$skipVanillaArmor12(PoseStack poseStack, MultiBufferSource buffer, T entity,
                                               EquipmentSlot slot, int packedLight, A model,
                                               float limbSwing, float limbSwingAmount, float partialTick,
                                               float ageInTicks, float netHeadYaw, float headPitch,
                                               CallbackInfo ci) {
        if (entity.getItemBySlot(slot).getItem() instanceof ItemHeroArmor) {
            ci.cancel();
        }
    }
}
