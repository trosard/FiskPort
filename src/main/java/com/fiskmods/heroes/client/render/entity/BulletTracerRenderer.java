package com.fiskmods.heroes.client.render.entity;

import com.fiskmods.heroes.common.entity.EntityBullet;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code BulletProjectileRenderer}:
 * renders a 6-sided 3D tapered tracer cone aligned along bullet velocity (no crossed '+' quads).
 */
public class BulletTracerRenderer extends EntityRenderer<EntityBullet> {
    private static final ResourceLocation FALLBACK_TEX =
            ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");
    public static final int CONE_SIDES = 6;

    public BulletTracerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(EntityBullet entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        Vec3 vel = entity.getDeltaMovement();
        double speed = vel.length();
        Vec3 dir = speed > 1e-4 ? vel.scale(1.0 / speed) : entity.getLookAngle();
        float tracerLen = (float) Math.min(1.6, Math.max(0.45, speed * 0.55));
        float tailX = (float) (-dir.x * tracerLen);
        float tailY = (float) (-dir.y * tracerLen);
        float tailZ = (float) (-dir.z * tracerLen);

        // Build orthonormal basis around flight direction
        Vec3 ref = Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 side = dir.cross(ref).normalize();
        Vec3 up = side.cross(dir).normalize();

        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getBbHeight() * 0.5F, 0.0F);
        Matrix4f mat = poseStack.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        // Outer golden-amber 6-sided tapered cone
        emitTracerCone(buf, mat, tailX, tailY, tailZ, side, up, 0.012F, 0.048F, 255, 195, 70, 210);
        // Bright white-hot inner 6-sided tapered cone
        emitTracerCone(buf, mat, tailX * 0.65F, tailY * 0.65F, tailZ * 0.65F, side, up, 0.005F, 0.022F, 255, 250, 220, 255);

        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    /**
     * Emits a 6-sided 3D tapered tracer frustum/cone (24 vertices = 6 quads).
     */
    public static void emitTracerCone(VertexConsumer vc, Matrix4f mat,
                                      float tx, float ty, float tz,
                                      Vec3 side, Vec3 up,
                                      float headR, float tailR,
                                      int r, int g, int b, int headAlpha) {
        float sx = (float) side.x, sy = (float) side.y, sz = (float) side.z;
        float ux = (float) up.x, uy = (float) up.y, uz = (float) up.z;
        for (int j = 0; j < CONE_SIDES; j++) {
            float a0 = (float) (j * (Math.PI * 2.0 / CONE_SIDES));
            float a1 = (float) ((j + 1) * (Math.PI * 2.0 / CONE_SIDES));
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            float dx0 = sx * c0 + ux * s0;
            float dy0 = sy * c0 + uy * s0;
            float dz0 = sz * c0 + uz * s0;
            float dx1 = sx * c1 + ux * s1;
            float dy1 = sy * c1 + uy * s1;
            float dz1 = sz * c1 + uz * s1;

            vc.addVertex(mat, tx + dx0 * tailR, ty + dy0 * tailR, tz + dz0 * tailR).setColor(r, g, b, 0);
            vc.addVertex(mat, tx + dx1 * tailR, ty + dy1 * tailR, tz + dz1 * tailR).setColor(r, g, b, 0);
            vc.addVertex(mat, dx1 * headR, dy1 * headR, dz1 * headR).setColor(r, g, b, headAlpha);
            vc.addVertex(mat, dx0 * headR, dy0 * headR, dz0 * headR).setColor(r, g, b, headAlpha);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(EntityBullet entity) {
        return FALLBACK_TEX;
    }
}
