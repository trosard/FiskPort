package com.fiskmods.heroes.mixin.client;

import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.world.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hides vanilla Minecraft player capes while the player is wearing a superhero suit
 * so player capes never clip through or replace FiskHeroes suit capes.
 */
@Mixin(CapeLayer.class)
public abstract class CapeLayerMixin {
    private static final EquipmentSlot[] EQUIP_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    @Inject(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void fiskheroes$hideVanillaCapeWhenSuited(
            PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
            float partialTick, float ageInTicks, float netHeadYaw, float headPitch,
            CallbackInfo ci) {
        if (HeroTracker.iter(player) != null) {
            ci.cancel();
            return;
        }
        for (EquipmentSlot slot : EQUIP_SLOTS) {
            if (player.getItemBySlot(slot).getItem() instanceof ItemHeroArmor) {
                ci.cancel();
                return;
            }
        }
    }
}
