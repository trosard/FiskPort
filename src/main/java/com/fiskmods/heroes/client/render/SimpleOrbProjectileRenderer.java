package com.fiskmods.heroes.client.render;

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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/**
 * Reusable glowing 3D orb/tracer Blaze3D renderer for FireBlast, ColdBall, Bullet, and GrappleHook
 * (with optional live tether cable drawn back to the shooter).
 */
public class SimpleOrbProjectileRenderer<T extends Entity> extends EntityRenderer<T> {
    private static final ResourceLocation BEAM_TEX = ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");

    private final int rgbColor;
    private final float size;
    private final boolean drawTetherToOwner;

    public SimpleOrbProjectileRenderer(EntityRendererProvider.Context ctx, int rgbColor, float size, boolean drawTetherToOwner) {
        super(ctx);
        this.rgbColor = rgbColor;
        this.size = size;
        this.drawTetherToOwner = drawTetherToOwner;
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        int r = (rgbColor >> 16) & 0xFF;
        int g = (rgbColor >> 8) & 0xFF;
        int b = rgbColor & 0xFF;

        poseStack.pushPose();
        float spin = (entity.tickCount + partialTick) * 18.0F;
        poseStack.mulPose(Axis.YP.rotationDegrees(spin));
        poseStack.mulPose(Axis.XP.rotationDegrees(spin * 0.7F));
        VertexConsumer vc = buffer.getBuffer(RenderType.beaconBeam(BEAM_TEX, true));
        drawCube(poseStack, vc, size, r, g, b, 230);
        drawCube(poseStack, vc, size * 0.55F, 255, 255, 255, 255);
        poseStack.popPose();

        if (drawTetherToOwner && entity instanceof Projectile proj && proj.getOwner() != null) {
            Entity owner = proj.getOwner();
            double ox = Mth.lerp(partialTick, owner.xo, owner.getX());
            double oy = Mth.lerp(partialTick, owner.yo, owner.getY()) + owner.getEyeHeight() * 0.75;
            double oz = Mth.lerp(partialTick, owner.zo, owner.getZ());
            double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
            double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
            double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());
            Vec3 delta = new Vec3(ox - ex, oy - ey, oz - ez);

            VertexConsumer lineVc = buffer.getBuffer(RenderType.lines());
            PoseStack.Pose pose = poseStack.last();
            Vec3 norm = delta.lengthSqr() > 1e-6 ? delta.normalize() : new Vec3(0, 1, 0);
            lineVc.addVertex(pose, 0, 0, 0).setColor(235, 235, 245, 255).setNormal(pose, (float) norm.x, (float) norm.y, (float) norm.z);
            lineVc.addVertex(pose, (float) delta.x, (float) delta.y, (float) delta.z).setColor(200, 200, 215, 255).setNormal(pose, (float) norm.x, (float) norm.y, (float) norm.z);
        }

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void drawCube(PoseStack poseStack, VertexConsumer vc, float s, int r, int g, int b, int a) {
        PoseStack.Pose pose = poseStack.last();
        quad(vc, pose, -s, -s, s, s, -s, s, s, s, s, -s, s, s, r, g, b, a);
        quad(vc, pose, s, -s, -s, -s, -s, -s, -s, s, -s, s, s, -s, r, g, b, a);
        quad(vc, pose, -s, s, -s, -s, s, s, s, s, s, s, s, -s, r, g, b, a);
        quad(vc, pose, -s, -s, s, -s, -s, -s, s, -s, -s, s, -s, s, r, g, b, a);
        quad(vc, pose, s, -s, s, s, -s, -s, s, s, -s, s, s, s, r, g, b, a);
        quad(vc, pose, -s, -s, -s, -s, -s, s, -s, s, s, -s, s, -s, r, g, b, a);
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
    public ResourceLocation getTextureLocation(T entity) {
        return BEAM_TEX;
    }
}
