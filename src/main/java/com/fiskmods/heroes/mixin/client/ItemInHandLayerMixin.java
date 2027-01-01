package com.fiskmods.heroes.mixin.client;

import com.fiskmods.heroes.client.render.tile.CapsShieldItemRenderer;
import com.fiskmods.heroes.client.render.tile.Equipment3DItemRenderer;
import com.fiskmods.heroes.client.render.tile.FiskTagWeaponItemRenderer;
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
 * Exposes the exact rendering {@link LivingEntity} to third-person custom item renderers
 * ({@link CapsShieldItemRenderer}, {@link Equipment3DItemRenderer}, {@link FiskTagWeaponItemRenderer})
 * so blocking poses, weapon animations, and suit liveries work reliably for both local and remote entities.
 */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {
    @Unique
    private LivingEntity fiskheroes$prevShieldHolder;
    @Unique
    private LivingEntity fiskheroes$prevEquipHolder;
    @Unique
    private LivingEntity fiskheroes$prevWeaponHolder;

    @Inject(method = "renderArmWithItem", at = @At("HEAD"))
    private void fiskheroes$pushShieldHolder(LivingEntity livingEntity, ItemStack itemStack,
                                             ItemDisplayContext displayContext, HumanoidArm arm,
                                             PoseStack poseStack, MultiBufferSource buffer,
                                             int packedLight, CallbackInfo ci) {
        this.fiskheroes$prevShieldHolder = CapsShieldItemRenderer.CURRENT_HOLDER.get();
        this.fiskheroes$prevEquipHolder = Equipment3DItemRenderer.CURRENT_HOLDER.get();
        this.fiskheroes$prevWeaponHolder = FiskTagWeaponItemRenderer.CURRENT_HOLDER.get();
        CapsShieldItemRenderer.CURRENT_HOLDER.set(livingEntity);
        Equipment3DItemRenderer.CURRENT_HOLDER.set(livingEntity);
        FiskTagWeaponItemRenderer.CURRENT_HOLDER.set(livingEntity);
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
        if (this.fiskheroes$prevEquipHolder != null) {
            Equipment3DItemRenderer.CURRENT_HOLDER.set(this.fiskheroes$prevEquipHolder);
            this.fiskheroes$prevEquipHolder = null;
        } else {
            Equipment3DItemRenderer.CURRENT_HOLDER.remove();
        }
        if (this.fiskheroes$prevWeaponHolder != null) {
            FiskTagWeaponItemRenderer.CURRENT_HOLDER.set(this.fiskheroes$prevWeaponHolder);
            this.fiskheroes$prevWeaponHolder = null;
        } else {
            FiskTagWeaponItemRenderer.CURRENT_HOLDER.remove();
        }
    }
}
