package com.fiskmods.heroes.client.render.entity;

import com.fiskmods.heroes.common.entity.EntitySonicWave;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Expanding concentric translucent acoustic ring renderer matching FiskHeroes 1.7.10
 * {@code RenderSonicWave}.
 */
public class SonicWaveRenderer extends EntityRenderer<EntitySonicWave> {
    private static final ResourceLocation FALLBACK_TEX =
            ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");
    private static final int SEGMENTS = 36;

    public SonicWaveRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public boolean shouldRender(EntitySonicWave entity, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public void render(EntitySonicWave entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        float life = 18.0F;
        float progress = Mth.clamp(age / life, 0.0F, 1.0F);
        float alpha = (1.0F - progress) * 0.72F;
        if (alpha <= 0.02F) return;

        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        float radius = 0.25F + age * 0.22F;
        float innerRadius = radius / 1.25F;
        float length = Math.max(radius / 5.0F, 0.1F);

        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getBbHeight() * 0.5F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(-pitch));

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Matrix4f mat = poseStack.last().pose();
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        // Primary outer acoustic ring + secondary softer inner ripple
        emitRing(buf, mat, radius, innerRadius, length, 230, 248, 255, Math.round(alpha * 255.0F));
        emitRing(buf, mat, radius * 0.68F, radius * 0.54F, length * 0.65F, 185, 225, 255, Math.round(alpha * 130.0F));

        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    private static void emitRing(BufferBuilder buf, Matrix4f mat, float rOut, float rIn, float len,
                                 int r, int g, int b, int a) {
        if (a <= 2) return;
        for (int i = 0; i < SEGMENTS; i++) {
            float a0 = (float) (Math.PI * 2.0 * i / SEGMENTS);
            float a1 = (float) (Math.PI * 2.0 * (i + 1) / SEGMENTS);
            float x0 = -Mth.sin(a0) * rOut;
            float y0 = Mth.cos(a0) * rOut;
            float x1 = -Mth.sin(a1) * rOut;
            float y1 = Mth.cos(a1) * rOut;
            float ix0 = -Mth.sin(a0) * rIn;
            float iy0 = Mth.cos(a0) * rIn;
            float ix1 = -Mth.sin(a1) * rIn;
            float iy1 = Mth.cos(a1) * rIn;

            // Cylindrical acoustic tube sleeve
            buf.addVertex(mat, x1, y1, 0.0F).setColor(r, g, b, a);
            buf.addVertex(mat, x1, y1, len).setColor(r, g, b, 0);
            buf.addVertex(mat, x0, y0, len).setColor(r, g, b, 0);
            buf.addVertex(mat, x0, y0, 0.0F).setColor(r, g, b, a);

            // Front concentric disc face
            buf.addVertex(mat, ix1, iy1, 0.0F).setColor(r, g, b, 0);
            buf.addVertex(mat, x1, y1, 0.0F).setColor(r, g, b, a);
            buf.addVertex(mat, x0, y0, 0.0F).setColor(r, g, b, a);
            buf.addVertex(mat, ix0, iy0, 0.0F).setColor(r, g, b, 0);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(EntitySonicWave entity) {
        return FALLBACK_TEX;
    }
}
