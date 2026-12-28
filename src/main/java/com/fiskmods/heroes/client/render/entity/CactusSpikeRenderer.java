package com.fiskmods.heroes.client.render.entity;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.entity.EntityCactusSpike;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Green tapered needle renderer matching FiskHeroes 1.7.10 {@code RenderCactusSpike}
 * ({@code ModelSpike(0.085F, 0.8F, 0.125F)} at scale {@code 0.4F}).
 */
public class CactusSpikeRenderer extends EntityRenderer<EntityCactusSpike> {
    public static final ResourceLocation TEXTURE = FiskHeroes.id("textures/block/cactus_spike.png");

    public CactusSpikeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.04F;
    }

    @Override
    public void render(EntityCactusSpike entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());

        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getBbHeight() * 0.5F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(pitch - 90.0F));
        poseStack.translate(0.0F, -0.1F, 0.0F);

        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(TEXTURE));
        IcicleRenderer.emitSpike(poseStack.last(), vc, 0.085F, 0.8F, 0.125F, 0.4F, 255, 255, 255, 255, packedLight);
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityCactusSpike entity) {
        return TEXTURE;
    }
}
