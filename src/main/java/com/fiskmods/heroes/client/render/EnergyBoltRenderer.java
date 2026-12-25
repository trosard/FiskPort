package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.common.entity.EntityEnergyBolt;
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
import net.minecraft.world.phys.Vec3;

/**
 * Renders glowing colored energy bolts (Repulsor Blast, Rip's Gun, Chronos Rifle, Sentry bolts)
 * as full-bright double-layered Blaze3D energy prisms aligned with velocity.
 */
public class EnergyBoltRenderer extends EntityRenderer<EntityEnergyBolt> {
    private static final ResourceLocation BEAM_TEX = ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");

    public EnergyBoltRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(EntityEnergyBolt entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        int rgb = entity.getColor();
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;

        poseStack.pushPose();
        Vec3 vel = entity.getDeltaMovement();
        if (vel.lengthSqr() > 1e-6) {
            float yaw = (float) (Mth.atan2(vel.x, vel.z) * (180.0 / Math.PI));
            float pitch = (float) (Mth.atan2(vel.y, vel.horizontalDistance()) * (180.0 / Math.PI));
            poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(-pitch));
        }

        VertexConsumer vc = buffer.getBuffer(RenderType.beaconBeam(BEAM_TEX, true));
        drawBolt(poseStack, vc, 0.14F, 0.75F, r, g, b, 210);
        drawBolt(poseStack, vc, 0.065F, 0.65F, 255, 255, 255, 255);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void drawBolt(PoseStack poseStack, VertexConsumer vc, float halfW, float halfLen, int r, int g, int b, int a) {
        PoseStack.Pose pose = poseStack.last();
        // Horizontal crossed quad along Z
        quad(vc, pose, -halfW, 0, -halfLen, halfW, 0, -halfLen, halfW, 0, halfLen, -halfW, 0, halfLen, r, g, b, a);
        quad(vc, pose, halfW, 0, -halfLen, -halfW, 0, -halfLen, -halfW, 0, halfLen, halfW, 0, halfLen, r, g, b, a);
        // Vertical crossed quad along Z
        quad(vc, pose, 0, -halfW, -halfLen, 0, halfW, -halfLen, 0, halfW, halfLen, 0, -halfW, halfLen, r, g, b, a);
        quad(vc, pose, 0, halfW, -halfLen, 0, -halfW, -halfLen, 0, -halfW, halfLen, 0, halfW, halfLen, r, g, b, a);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             int r, int g, int b, int a) {
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityEnergyBolt entity) {
        return BEAM_TEX;
    }
}
