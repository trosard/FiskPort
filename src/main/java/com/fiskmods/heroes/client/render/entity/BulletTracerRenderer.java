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
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Sleek velocity-oriented glowing bullet tracer streak renderer for {@link EntityBullet}.
 */
public class BulletTracerRenderer extends EntityRenderer<EntityBullet> {
    private static final ResourceLocation FALLBACK_TEX =
            ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");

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

        // Build perpendicular basis for crisp crossed volumetric ribbon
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
        // Outer golden-amber tracer halo
        emitTracerQuad(buf, mat, tailX, tailY, tailZ, side, 0.042F, 255, 195, 70, 210);
        emitTracerQuad(buf, mat, tailX, tailY, tailZ, up, 0.042F, 255, 195, 70, 210);
        // Bright white-hot core
        emitTracerQuad(buf, mat, tailX * 0.65F, tailY * 0.65F, tailZ * 0.65F, side, 0.018F, 255, 250, 220, 255);
        emitTracerQuad(buf, mat, tailX * 0.65F, tailY * 0.65F, tailZ * 0.65F, up, 0.018F, 255, 250, 220, 255);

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

    private static void emitTracerQuad(BufferBuilder buf, Matrix4f mat,
                                       float tx, float ty, float tz, Vec3 axis, float halfW,
                                       int r, int g, int b, int headAlpha) {
        float ax = (float) axis.x * halfW;
        float ay = (float) axis.y * halfW;
        float az = (float) axis.z * halfW;
        float tW = 0.25F;

        buf.addVertex(mat, tx - ax * tW, ty - ay * tW, tz - az * tW).setColor(r, g, b, 0);
        buf.addVertex(mat, tx + ax * tW, ty + ay * tW, tz + az * tW).setColor(r, g, b, 0);
        buf.addVertex(mat, ax, ay, az).setColor(r, g, b, headAlpha);
        buf.addVertex(mat, -ax, -ay, -az).setColor(r, g, b, headAlpha);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityBullet entity) {
        return FALLBACK_TEX;
    }
}
