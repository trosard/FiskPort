package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.common.entity.EntityShadowDome;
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
 * Renders an expanding, fading translucent dark sphere/dome for {@link EntityShadowDome}
 * using double-sided {@code POSITION_COLOR} quads so it is visible from both outside and inside.
 */
public class ShadowDomeRenderer extends EntityRenderer<EntityShadowDome> {
    private static final ResourceLocation FALLBACK_TEX =
            ResourceLocation.withDefaultNamespace("textures/block/black_concrete.png");

    private static final int STACKS = 14;
    private static final int SLICES = 28;

    public ShadowDomeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public boolean shouldRender(EntityShadowDome entity, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public void render(EntityShadowDome entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        float maxLife = Math.max(1.0F, entity.getLifeTicks());

        // Smooth expansion ease-out over first 18 ticks
        float expandT = Mth.clamp(age / 18.0F, 0.0F, 1.0F);
        float expandEase = 1.0F - (1.0F - expandT) * (1.0F - expandT) * (1.0F - expandT);
        float radius = entity.getRadius() * (0.12F + 0.88F * expandEase);

        // Smooth fade-in (15 ticks) and fade-out (25 ticks)
        float fadeIn = Mth.clamp(age / 15.0F, 0.0F, 1.0F);
        float fadeOut = Mth.clamp((maxLife - age) / 25.0F, 0.0F, 1.0F);
        float lifeAlpha = Math.min(fadeIn, fadeOut);
        if (lifeAlpha <= 0.01F) return;

        int color = entity.getColor();
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;

        // Subtle pulse breathing
        float pulse = 0.96F + 0.04F * Mth.sin(age * 0.15F);
        float outerR = radius * pulse;
        float innerR = outerR * 0.985F;

        int outerAlpha = Math.round(lifeAlpha * 185.0F);
        int innerAlpha = Math.round(lifeAlpha * 115.0F);

        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        emitSphere(buf, mat, outerR, r, g, b, outerAlpha);
        emitSphere(buf, mat, innerR, Math.min(255, r + 28), g, Math.min(255, b + 46), innerAlpha);

        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    private static void emitSphere(BufferBuilder buf, Matrix4f mat, float radius, int r, int g, int b, int a) {
        if (a <= 0) return;
        for (int i = 0; i < STACKS; i++) {
            float phi0 = (float) (-Math.PI * 0.5 + Math.PI * i / STACKS);
            float phi1 = (float) (-Math.PI * 0.5 + Math.PI * (i + 1) / STACKS);
            float y0 = Mth.sin(phi0) * radius;
            float y1 = Mth.sin(phi1) * radius;
            float cosPhi0 = Mth.cos(phi0) * radius;
            float cosPhi1 = Mth.cos(phi1) * radius;

            for (int j = 0; j < SLICES; j++) {
                float theta0 = (float) (Math.PI * 2.0 * j / SLICES);
                float theta1 = (float) (Math.PI * 2.0 * (j + 1) / SLICES);

                float x00 = Mth.cos(theta0) * cosPhi0;
                float z00 = Mth.sin(theta0) * cosPhi0;
                float x01 = Mth.cos(theta1) * cosPhi0;
                float z01 = Mth.sin(theta1) * cosPhi0;
                float x11 = Mth.cos(theta1) * cosPhi1;
                float z11 = Mth.sin(theta1) * cosPhi1;
                float x10 = Mth.cos(theta0) * cosPhi1;
                float z10 = Mth.sin(theta0) * cosPhi1;

                buf.addVertex(mat, x00, y0, z00).setColor(r, g, b, a);
                buf.addVertex(mat, x01, y0, z01).setColor(r, g, b, a);
                buf.addVertex(mat, x11, y1, z11).setColor(r, g, b, a);
                buf.addVertex(mat, x10, y1, z10).setColor(r, g, b, a);
            }
        }
    }

    @Override
    public ResourceLocation getTextureLocation(EntityShadowDome entity) {
        return FALLBACK_TEX;
    }
}
