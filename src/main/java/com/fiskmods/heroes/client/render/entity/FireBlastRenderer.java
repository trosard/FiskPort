package com.fiskmods.heroes.client.render.entity;

import com.fiskmods.heroes.common.entity.EntityFireBlast;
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
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code RenderFireBlast}: 10 intersecting spinning
 * fiery additive cubes around a bright incandescent core.
 */
public class FireBlastRenderer extends EntityRenderer<EntityFireBlast> {
    private static final ResourceLocation FALLBACK_TEX =
            ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");

    public FireBlastRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(EntityFireBlast entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float ticks = entity.tickCount + partialTick;
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());

        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getBbHeight() * 0.5F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(pitch));
        renderSpinningFireCubes(poseStack, 0.25F, ticks);
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    public static void renderSpinningFireCubes(PoseStack poseStack, float scale, float ticks) {
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        for (int i = 0; i < 10; i++) {
            float f = ticks * 2.0F + i * 10000.0F;
            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotationDegrees(f));
            poseStack.mulPose(Axis.YP.rotationDegrees(f));
            poseStack.mulPose(Axis.ZP.rotationDegrees(f));
            float s = scale * (0.72F + 0.06F * (i % 5));
            boolean hot = (i % 3 == 0);
            int r = 255;
            int g = hot ? 225 : (115 + (i % 4) * 28);
            int b = hot ? 105 : 22;
            int a = hot ? 175 : 130;
            emitColorCube(poseStack.last().pose(), s, r, g, b, a);
            poseStack.popPose();
        }

        // Bright white-gold core
        emitColorCube(poseStack.last().pose(), scale * 0.45F, 255, 248, 200, 235);

        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    static void emitColorCube(Matrix4f mat, float s, int r, int g, int b, int a) {
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        // Front / Back
        buf.addVertex(mat, -s, -s, s).setColor(r, g, b, a);
        buf.addVertex(mat, s, -s, s).setColor(r, g, b, a);
        buf.addVertex(mat, s, s, s).setColor(r, g, b, a);
        buf.addVertex(mat, -s, s, s).setColor(r, g, b, a);

        buf.addVertex(mat, s, -s, -s).setColor(r, g, b, a);
        buf.addVertex(mat, -s, -s, -s).setColor(r, g, b, a);
        buf.addVertex(mat, -s, s, -s).setColor(r, g, b, a);
        buf.addVertex(mat, s, s, -s).setColor(r, g, b, a);

        // Top / Bottom
        buf.addVertex(mat, -s, s, s).setColor(r, g, b, a);
        buf.addVertex(mat, s, s, s).setColor(r, g, b, a);
        buf.addVertex(mat, s, s, -s).setColor(r, g, b, a);
        buf.addVertex(mat, -s, s, -s).setColor(r, g, b, a);

        buf.addVertex(mat, -s, -s, -s).setColor(r, g, b, a);
        buf.addVertex(mat, s, -s, -s).setColor(r, g, b, a);
        buf.addVertex(mat, s, -s, s).setColor(r, g, b, a);
        buf.addVertex(mat, -s, -s, s).setColor(r, g, b, a);

        // Left / Right
        buf.addVertex(mat, -s, -s, -s).setColor(r, g, b, a);
        buf.addVertex(mat, -s, -s, s).setColor(r, g, b, a);
        buf.addVertex(mat, -s, s, s).setColor(r, g, b, a);
        buf.addVertex(mat, -s, s, -s).setColor(r, g, b, a);

        buf.addVertex(mat, s, -s, s).setColor(r, g, b, a);
        buf.addVertex(mat, s, -s, -s).setColor(r, g, b, a);
        buf.addVertex(mat, s, s, -s).setColor(r, g, b, a);
        buf.addVertex(mat, s, s, s).setColor(r, g, b, a);

        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(EntityFireBlast entity) {
        return FALLBACK_TEX;
    }
}
