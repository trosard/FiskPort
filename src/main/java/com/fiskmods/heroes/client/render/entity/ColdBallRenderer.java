package com.fiskmods.heroes.client.render.entity;

import com.fiskmods.heroes.common.entity.EntityColdBall;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code RenderColdBall}: 10 intersecting spinning
 * icy-blue additive cubes matching {@link FireBlastRenderer}.
 */
public class ColdBallRenderer extends EntityRenderer<EntityColdBall> {
    private static final ResourceLocation FALLBACK_TEX =
            ResourceLocation.withDefaultNamespace("textures/block/packed_ice.png");

    public ColdBallRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(EntityColdBall entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float ticks = entity.tickCount + partialTick;
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        float scale = entity.isGrenade() ? 0.34F : 0.25F;

        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getBbHeight() * 0.5F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(pitch));
        renderSpinningColdCubes(poseStack, scale, ticks);
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    public static void renderSpinningColdCubes(PoseStack poseStack, float scale, float ticks) {
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        for (int i = 0; i < 10; i++) {
            float f = ticks * 2.0F + i * 10000.0F;
            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotationDegrees(f));
            poseStack.mulPose(Axis.YP.rotationDegrees(f));
            poseStack.mulPose(Axis.ZP.rotationDegrees(f));
            float s = scale * (0.72F + 0.06F * (i % 5));
            boolean pale = (i % 3 == 0);
            int r = pale ? 165 : 64;
            int g = pale ? 230 : 145;
            int b = 255;
            int a = pale ? 160 : 120;
            FireBlastRenderer.emitColorCube(poseStack.last().pose(), s, r, g, b, a);
            poseStack.popPose();
        }

        // Crisp frost-white core
        FireBlastRenderer.emitColorCube(poseStack.last().pose(), scale * 0.42F, 225, 248, 255, 230);

        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    @Override
    public ResourceLocation getTextureLocation(EntityColdBall entity) {
        return FALLBACK_TEX;
    }
}
