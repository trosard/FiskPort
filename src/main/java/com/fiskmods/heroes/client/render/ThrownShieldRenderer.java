package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.render.tile.CapsShieldItemRenderer;
import com.fiskmods.heroes.common.entity.EntityThrownShield;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Renders {@link EntityThrownShield} using the exact 3D curved vibranium shield model
 * from {@link CapsShieldItemRenderer}, resolving suit livery ({@code fiskheroes:livery})
 * from the shield NBT or the thrower's worn suit.
 */
public class ThrownShieldRenderer extends EntityRenderer<EntityThrownShield> {
    public ThrownShieldRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.35F;
    }

    @Override
    public void render(EntityThrownShield entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        ItemStack stack = entity.getShieldStack();
        Entity owner = entity.getOwner();
        LivingEntity thrower = (owner instanceof LivingEntity living) ? living : null;

        poseStack.pushPose();
        poseStack.scale(1.35F, 1.35F, 1.35F);
        poseStack.mulPose(Axis.YP.rotationDegrees((entity.tickCount + partialTick) * 48.0F));
        CapsShieldItemRenderer.renderShieldModel(
                stack,
                poseStack,
                buffer,
                packedLight,
                OverlayTexture.NO_OVERLAY,
                false,
                ItemDisplayContext.FIXED,
                thrower
        );
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityThrownShield entity) {
        Entity owner = entity.getOwner();
        LivingEntity thrower = (owner instanceof LivingEntity living) ? living : null;
        ResourceLocation tex = CapsShieldItemRenderer.resolveShieldTexture(
                entity.getShieldStack(), thrower, ItemDisplayContext.FIXED);
        return tex != null ? tex : FiskHeroes.id("textures/models/captain_americas_shield.png");
    }
}
