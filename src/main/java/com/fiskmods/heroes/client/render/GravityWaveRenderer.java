package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.common.entity.EntityGravityWave;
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
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Renders an expanding translucent horizontal shockwave ring that fades smoothly
 * over {@link EntityGravityWave}'s short lifetime.
 */
public class GravityWaveRenderer extends EntityRenderer<EntityGravityWave> {
    private static final ResourceLocation FALLBACK_TEX =
            ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");

    private static final int SEGMENTS = 48;

    public GravityWaveRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public boolean shouldRender(EntityGravityWave entity, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public void render(EntityGravityWave entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        float maxLife = Math.max(1.0F, entity.getLifeTicks());
        float t = Mth.clamp(age / maxLife, 0.0F, 1.0F);
        if (t >= 1.0F) return;

        // Smooth ease-out expansion with clean fade-out
        float ease = 1.0F - (1.0F - t) * (1.0F - t);
        float maxRadius = entity.getRadius();
        float outerR = Math.max(0.25F, maxRadius * (0.12F + 0.88F * ease));
        float thickness = Math.max(0.35F, maxRadius * (0.28F - 0.16F * t));
        float innerR = Math.max(0.05F, outerR - thickness);
        float alpha = (1.0F - t) * (1.0F - t * 0.35F);

        int color = entity.getColor();
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int outerAlpha = Math.round(alpha * 220.0F);
        int innerAlpha = Math.round(alpha * 10.0F);
        int wallHeight = Math.round((0.6F + 0.4F * (1.0F - t)) * 100.0F);
        float h = wallHeight * 0.01F;

        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < SEGMENTS; i++) {
            float a0 = (float) (Math.PI * 2.0 * i / SEGMENTS);
            float a1 = (float) (Math.PI * 2.0 * (i + 1) / SEGMENTS);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            // Horizontal shockwave ring
            buf.addVertex(mat, c0 * innerR, 0.12F, s0 * innerR).setColor(r, g, b, innerAlpha);
            buf.addVertex(mat, c0 * outerR, 0.12F, s0 * outerR).setColor(r, g, b, outerAlpha);
            buf.addVertex(mat, c1 * outerR, 0.12F, s1 * outerR).setColor(r, g, b, outerAlpha);
            buf.addVertex(mat, c1 * innerR, 0.12F, s1 * innerR).setColor(r, g, b, innerAlpha);

            // Bright crisp vertical shockwave rim for eye-level readability
            int rimR = Math.min(255, r + 55);
            int rimG = Math.min(255, g + 55);
            int rimB = Math.min(255, b + 55);
            buf.addVertex(mat, c0 * outerR, 0.05F, s0 * outerR).setColor(rimR, rimG, rimB, outerAlpha);
            buf.addVertex(mat, c1 * outerR, 0.05F, s1 * outerR).setColor(rimR, rimG, rimB, outerAlpha);
            buf.addVertex(mat, c1 * outerR, 0.05F + h, s1 * outerR).setColor(r, g, b, 0);
            buf.addVertex(mat, c0 * outerR, 0.05F + h, s0 * outerR).setColor(r, g, b, 0);
        }

        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(EntityGravityWave entity) {
        return FALLBACK_TEX;
    }
}
