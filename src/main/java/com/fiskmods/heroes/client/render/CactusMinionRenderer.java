package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.common.entity.EntityCactus;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Renders {@link EntityCactus} as a charming miniature cactus column with stubby arms
 * using guaranteed vanilla {@code cactus_side.png} and {@code cactus_top.png} textures.
 */
public class CactusMinionRenderer extends EntityRenderer<EntityCactus> {
    private static final ResourceLocation CACTUS_SIDE =
            ResourceLocation.withDefaultNamespace("textures/block/cactus_side.png");
    private static final ResourceLocation CACTUS_TOP =
            ResourceLocation.withDefaultNamespace("textures/block/cactus_top.png");

    public CactusMinionRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.3F;
    }

    @Override
    public void render(EntityCactus entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float walkPos = entity.walkAnimation.position(partialTick);
        float walkSpeed = entity.walkAnimation.speed(partialTick);
        float yaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        float waddle = Mth.sin(walkPos * 1.4F) * 10.0F * walkSpeed;
        float hop = Math.abs(Mth.sin(walkPos * 0.7F)) * 0.08F * walkSpeed;
        int overlay = entity.hurtTime > 0 ? OverlayTexture.pack(OverlayTexture.u(0.0F), OverlayTexture.v(true)) : OverlayTexture.NO_OVERLAY;

        int size = Math.max(1, entity.getCactusSize());
        this.shadowRadius = 0.3F * Math.min(size, 3);
        float segH = 0.95F;
        float topY = size * segH;

        poseStack.pushPose();
        poseStack.translate(0.0F, hop, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
        poseStack.mulPose(Axis.ZP.rotationDegrees(waddle));

        VertexConsumer sideVc = buffer.getBuffer(RenderType.entityCutoutNoCull(CACTUS_SIDE));
        // Stacked cactus body segments matching EntityCactus.getCactusSize()
        for (int s = 0; s < size; s++) {
            float y0 = s * segH;
            drawBoxSides(poseStack.last(), sideVc, -0.25F, y0, -0.25F, 0.25F, y0 + segH, 0.25F, packedLight, overlay);
        }
        float armBase = (size - 1) * segH;
        // Left stubby arm on top segment
        drawBoxSides(poseStack.last(), sideVc, -0.45F, armBase + 0.38F, -0.10F, -0.25F, armBase + 0.56F, 0.10F, packedLight, overlay);
        drawBoxSides(poseStack.last(), sideVc, -0.45F, armBase + 0.56F, -0.10F, -0.30F, armBase + 0.76F, 0.10F, packedLight, overlay);
        // Right stubby arm on top segment
        drawBoxSides(poseStack.last(), sideVc, 0.25F, armBase + 0.45F, -0.10F, 0.45F, armBase + 0.63F, 0.10F, packedLight, overlay);
        drawBoxSides(poseStack.last(), sideVc, 0.30F, armBase + 0.63F, -0.10F, 0.45F, armBase + 0.84F, 0.10F, packedLight, overlay);

        VertexConsumer topVc = buffer.getBuffer(RenderType.entityCutoutNoCull(CACTUS_TOP));
        drawTopAndBottom(poseStack.last(), topVc, -0.25F, 0.0F, -0.25F, 0.25F, topY, 0.25F, packedLight, overlay);
        drawTopAndBottom(poseStack.last(), topVc, -0.45F, armBase + 0.38F, -0.10F, -0.30F, armBase + 0.76F, 0.10F, packedLight, overlay);
        drawTopAndBottom(poseStack.last(), topVc, 0.30F, armBase + 0.45F, -0.10F, 0.45F, armBase + 0.84F, 0.10F, packedLight, overlay);

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void drawBoxSides(PoseStack.Pose pose, VertexConsumer vc,
                                     float x0, float y0, float z0, float x1, float y1, float z1,
                                     int light, int overlay) {
        // Front (+Z)
        quad(vc, pose, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, light, overlay);
        // Back (-Z)
        quad(vc, pose, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, light, overlay);
        // Right (+X)
        quad(vc, pose, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, light, overlay);
        // Left (-X)
        quad(vc, pose, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, light, overlay);
    }

    private static void drawTopAndBottom(PoseStack.Pose pose, VertexConsumer vc,
                                         float x0, float y0, float z0, float x1, float y1, float z1,
                                         int light, int overlay) {
        // Top (+Y)
        quad(vc, pose, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, light, overlay);
        // Bottom (-Y)
        quad(vc, pose, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, light, overlay);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float nx, float ny, float nz,
                             int light, int overlay) {
        vc.addVertex(pose, x0, y0, z0).setColor(255, 255, 255, 255).setUv(0, 1).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x1, y1, z1).setColor(255, 255, 255, 255).setUv(1, 1).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(255, 255, 255, 255).setUv(1, 0).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x3, y3, z3).setColor(255, 255, 255, 255).setUv(0, 0).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityCactus entity) {
        return CACTUS_SIDE;
    }
}
