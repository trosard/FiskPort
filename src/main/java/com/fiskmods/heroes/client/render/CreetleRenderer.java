package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.common.entity.EntityCreetle;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Renders {@link EntityCreetle} as a small glowing lunar beetle using guaranteed vanilla
 * {@code amethyst_block.png} carapace and full-bright {@code cyan_concrete.png} bioluminescent eyes/crest.
 */
public class CreetleRenderer extends EntityRenderer<EntityCreetle> {
    private static final ResourceLocation SHELL_TEX =
            ResourceLocation.withDefaultNamespace("textures/block/amethyst_block.png");
    private static final ResourceLocation GLOW_TEX =
            ResourceLocation.withDefaultNamespace("textures/block/cyan_concrete.png");

    public CreetleRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.25F;
    }

    @Override
    public void render(EntityCreetle entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float walkPos = entity.walkAnimation.position(partialTick);
        float walkSpeed = entity.walkAnimation.speed(partialTick);
        float yaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        int overlay = entity.hurtTime > 0 ? OverlayTexture.pack(OverlayTexture.u(0.0F), OverlayTexture.v(true)) : OverlayTexture.NO_OVERLAY;

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));

        VertexConsumer shellVc = buffer.getBuffer(RenderType.entityCutoutNoCull(SHELL_TEX));
        // Rounded carapace body
        drawBox(poseStack.last(), shellVc, -0.20F, 0.08F, -0.24F, 0.20F, 0.30F, 0.20F, 210, 195, 255, packedLight, overlay);
        // Smaller head
        drawBox(poseStack.last(), shellVc, -0.14F, 0.08F, 0.20F, 0.14F, 0.24F, 0.34F, 190, 180, 240, packedLight, overlay);

        // 6 animated skittering legs
        for (int i = 0; i < 3; i++) {
            float zOff = -0.15F + i * 0.15F;
            float phase = i * 1.1F;
            float sway = Mth.sin(walkPos * 2.2F + phase) * 0.05F * walkSpeed;
            // Left leg
            drawBox(poseStack.last(), shellVc, -0.30F, 0.0F, zOff - 0.03F + sway, -0.20F, 0.12F, zOff + 0.03F + sway,
                    140, 120, 185, packedLight, overlay);
            // Right leg
            drawBox(poseStack.last(), shellVc, 0.20F, 0.0F, zOff - 0.03F - sway, 0.30F, 0.12F, zOff + 0.03F - sway,
                    140, 120, 185, packedLight, overlay);
        }

        // Full-bright bioluminescent lunar eyes and dorsal crystal crest
        VertexConsumer glowVc = buffer.getBuffer(RenderType.entityCutoutNoCull(GLOW_TEX));
        drawBox(poseStack.last(), glowVc, -0.11F, 0.14F, 0.32F, -0.05F, 0.20F, 0.37F, 150, 255, 255, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        drawBox(poseStack.last(), glowVc, 0.05F, 0.14F, 0.32F, 0.11F, 0.20F, 0.37F, 150, 255, 255, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        drawBox(poseStack.last(), glowVc, -0.06F, 0.29F, -0.14F, 0.06F, 0.35F, 0.06F, 120, 240, 255, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void drawBox(PoseStack.Pose pose, VertexConsumer vc,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                int r, int g, int b, int light, int overlay) {
        // Front (+Z)
        quad(vc, pose, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, 0, 0, 1, light, overlay);
        // Back (-Z)
        quad(vc, pose, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b, 0, 0, -1, light, overlay);
        // Right (+X)
        quad(vc, pose, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b, 1, 0, 0, light, overlay);
        // Left (-X)
        quad(vc, pose, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, -1, 0, 0, light, overlay);
        // Top (+Y)
        quad(vc, pose, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b, 0, 1, 0, light, overlay);
        // Bottom (-Y)
        quad(vc, pose, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, 0, -1, 0, light, overlay);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             int r, int g, int b,
                             float nx, float ny, float nz,
                             int light, int overlay) {
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, 255).setUv(0, 1).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, 255).setUv(1, 1).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, 255).setUv(1, 0).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, 255).setUv(0, 0).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityCreetle entity) {
        return SHELL_TEX;
    }
}
