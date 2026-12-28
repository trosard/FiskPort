package com.fiskmods.heroes.client.render.entity;

import com.fiskmods.heroes.common.entity.EntityIcicle;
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
 * Tapered translucent ice-shard renderer matching FiskHeroes 1.7.10 {@code RenderIcicle}
 * ({@code ModelSpike(0.07F, 0.6F, 0.25F)}).
 */
public class IcicleRenderer extends EntityRenderer<EntityIcicle> {
    public static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/block/packed_ice.png");

    public IcicleRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.05F;
    }

    @Override
    public void render(EntityIcicle entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());

        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getBbHeight() * 0.5F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(pitch - 90.0F));
        poseStack.translate(0.0F, -0.2F, 0.0F);

        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(TEXTURE));
        emitSpike(poseStack.last(), vc, 0.07F, 0.6F, 0.25F, 1.0F, 210, 240, 255, 220, packedLight);
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    static void emitSpike(PoseStack.Pose pose, VertexConsumer vc, float width, float sharpness,
                          float texScale, float scale, int r, int g, int b, int a, int light) {
        float maxV = texScale / width;
        float length = (1.0F - sharpness) * scale;
        float tipY = 1.0F * scale;
        float w = (width * 0.5F) * scale;
        float s = maxV * ((1.0F - sharpness) - sharpness);
        float vl = maxV * (1.0F - sharpness);

        // Base cap (-Y)
        v(vc, pose, w, 0, w, texScale, texScale, 0, -1, 0, r, g, b, a, light);
        v(vc, pose, -w, 0, w, 0, texScale, 0, -1, 0, r, g, b, a, light);
        v(vc, pose, -w, 0, -w, 0, 0, 0, -1, 0, r, g, b, a, light);
        v(vc, pose, w, 0, -w, texScale, 0, 0, -1, 0, r, g, b, a, light);

        // Shaft sides
        v(vc, pose, -w, 0, -w, 0, 0, 0, 0, -1, r, g, b, a, light);
        v(vc, pose, -w, length, -w, 0, vl, 0, 0, -1, r, g, b, a, light);
        v(vc, pose, w, length, -w, texScale, vl, 0, 0, -1, r, g, b, a, light);
        v(vc, pose, w, 0, -w, texScale, 0, 0, 0, -1, r, g, b, a, light);

        v(vc, pose, w, length, w, texScale, vl, 0, 0, 1, r, g, b, a, light);
        v(vc, pose, -w, length, w, 0, vl, 0, 0, 1, r, g, b, a, light);
        v(vc, pose, -w, 0, w, 0, 0, 0, 0, 1, r, g, b, a, light);
        v(vc, pose, w, 0, w, texScale, 0, 0, 0, 1, r, g, b, a, light);

        v(vc, pose, -w, length, w, texScale, vl, -1, 0, 0, r, g, b, a, light);
        v(vc, pose, -w, length, -w, 0, vl, -1, 0, 0, r, g, b, a, light);
        v(vc, pose, -w, 0, -w, 0, 0, -1, 0, 0, r, g, b, a, light);
        v(vc, pose, -w, 0, w, texScale, 0, -1, 0, 0, r, g, b, a, light);

        v(vc, pose, w, 0, -w, 0, 0, 1, 0, 0, r, g, b, a, light);
        v(vc, pose, w, length, -w, 0, vl, 1, 0, 0, r, g, b, a, light);
        v(vc, pose, w, length, w, texScale, vl, 1, 0, 0, r, g, b, a, light);
        v(vc, pose, w, 0, w, texScale, 0, 1, 0, 0, r, g, b, a, light);

        // Tapered pyramid tip (emitted as degenerate quads for QUADS mode)
        tri(vc, pose, -w, length, -w, 0, s, 0, tipY, 0, texScale * 0.5F, 1.0F, w, length, -w, texScale, s, 0, 0.3F, -0.95F, r, g, b, a, light);
        tri(vc, pose, 0, tipY, 0, texScale * 0.5F, 1.0F, -w, length, w, 0, s, w, length, w, texScale, s, 0, 0.3F, 0.95F, r, g, b, a, light);
        tri(vc, pose, 0, tipY, 0, texScale * 0.5F, 1.0F, -w, length, -w, 0, s, -w, length, w, texScale, s, -0.95F, 0.3F, 0, r, g, b, a, light);
        tri(vc, pose, w, length, -w, 0, s, 0, tipY, 0, texScale * 0.5F, 1.0F, w, length, w, texScale, s, 0.95F, 0.3F, 0, r, g, b, a, light);
    }

    private static void tri(VertexConsumer vc, PoseStack.Pose pose,
                            float x0, float y0, float z0, float u0, float v0,
                            float x1, float y1, float z1, float u1, float v1,
                            float x2, float y2, float z2, float u2, float v2,
                            float nx, float ny, float nz, int r, int g, int b, int a, int light) {
        v(vc, pose, x0, y0, z0, u0, v0, nx, ny, nz, r, g, b, a, light);
        v(vc, pose, x1, y1, z1, u1, v1, nx, ny, nz, r, g, b, a, light);
        v(vc, pose, x2, y2, z2, u2, v2, nx, ny, nz, r, g, b, a, light);
        v(vc, pose, x2, y2, z2, u2, v2, nx, ny, nz, r, g, b, a, light);
    }

    private static void v(VertexConsumer vc, PoseStack.Pose pose,
                          float x, float y, float z, float u, float tv,
                          float nx, float ny, float nz, int r, int g, int b, int a, int light) {
        vc.addVertex(pose, x, y, z).setColor(r, g, b, a).setUv(u, tv)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityIcicle entity) {
        return TEXTURE;
    }
}
