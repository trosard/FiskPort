package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.common.entity.EntityEnergyBolt;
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
import com.mojang.math.Axis;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code RenderEnergyBolt}:
 * renders glowing colored energy bolts as layered 6-face 3D rectangular prism boxes
 * surrounding a crisp white-hot core (no crossed '+' quads).
 */
public class EnergyBoltRenderer extends EntityRenderer<EntityEnergyBolt> {
    private static final ResourceLocation BEAM_TEX = ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");
    private static final int BLOOM_LAYERS = 10;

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
        } else {
            poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTick, entity.yRotO, entity.getYRot())));
            poseStack.mulPose(Axis.XP.rotationDegrees(-Mth.lerp(partialTick, entity.xRotO, entity.getXRot())));
        }

        Matrix4f mat = poseStack.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder bloomBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < BLOOM_LAYERS; i++) {
            float size = 0.325F + i * (2.5F / BLOOM_LAYERS);
            float d = (1.0F - (float) i / BLOOM_LAYERS) * 0.1F;
            float w = 0.0625F * size;
            float halfLen = 0.45F + d;
            int a = Math.max(8, Math.round((0.5F / BLOOM_LAYERS) * 255.0F));
            emitPrismBox(bloomBuf, mat, w, w, -halfLen, halfLen, r, g, b, a);
        }
        MeshData bloomMesh = bloomBuf.build();
        if (bloomMesh != null) {
            BufferUploader.drawWithShader(bloomMesh);
        }

        // Solid crisp white-hot inner 3D rectangular prism core
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        BufferBuilder coreBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float coreW = 0.0625F * 0.325F;
        emitPrismBox(coreBuf, mat, coreW, coreW, -0.45F, 0.45F, 255, 255, 255, 255);
        MeshData coreMesh = coreBuf.build();
        if (coreMesh != null) {
            BufferUploader.drawWithShader(coreMesh);
        }

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    /**
     * Emits all 6 faces (24 vertices) of a 3D rectangular prism box aligned along Z.
     */
    public static void emitPrismBox(VertexConsumer vc, Matrix4f mat,
                                    float hw, float hh, float z0, float z1,
                                    int r, int g, int b, int a) {
        // +Y (top)
        vc.addVertex(mat, -hw,  hh, z1).setColor(r, g, b, a);
        vc.addVertex(mat,  hw,  hh, z1).setColor(r, g, b, a);
        vc.addVertex(mat,  hw,  hh, z0).setColor(r, g, b, a);
        vc.addVertex(mat, -hw,  hh, z0).setColor(r, g, b, a);

        // -Y (bottom)
        vc.addVertex(mat,  hw, -hh, z0).setColor(r, g, b, a);
        vc.addVertex(mat,  hw, -hh, z1).setColor(r, g, b, a);
        vc.addVertex(mat, -hw, -hh, z1).setColor(r, g, b, a);
        vc.addVertex(mat, -hw, -hh, z0).setColor(r, g, b, a);

        // -X (left)
        vc.addVertex(mat, -hw, -hh, z0).setColor(r, g, b, a);
        vc.addVertex(mat, -hw, -hh, z1).setColor(r, g, b, a);
        vc.addVertex(mat, -hw,  hh, z1).setColor(r, g, b, a);
        vc.addVertex(mat, -hw,  hh, z0).setColor(r, g, b, a);

        // +X (right)
        vc.addVertex(mat,  hw,  hh, z1).setColor(r, g, b, a);
        vc.addVertex(mat,  hw, -hh, z1).setColor(r, g, b, a);
        vc.addVertex(mat,  hw, -hh, z0).setColor(r, g, b, a);
        vc.addVertex(mat,  hw,  hh, z0).setColor(r, g, b, a);

        // +Z (front)
        vc.addVertex(mat,  hw, -hh, z1).setColor(r, g, b, a);
        vc.addVertex(mat,  hw,  hh, z1).setColor(r, g, b, a);
        vc.addVertex(mat, -hw,  hh, z1).setColor(r, g, b, a);
        vc.addVertex(mat, -hw, -hh, z1).setColor(r, g, b, a);

        // -Z (back)
        vc.addVertex(mat,  hw, -hh, z0).setColor(r, g, b, a);
        vc.addVertex(mat,  hw,  hh, z0).setColor(r, g, b, a);
        vc.addVertex(mat, -hw,  hh, z0).setColor(r, g, b, a);
        vc.addVertex(mat, -hw, -hh, z0).setColor(r, g, b, a);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityEnergyBolt entity) {
        return BEAM_TEX;
    }
}
