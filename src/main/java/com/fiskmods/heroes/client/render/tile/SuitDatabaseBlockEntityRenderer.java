package com.fiskmods.heroes.client.render.tile;

import com.fiskmods.heroes.common.blockentity.SuitDatabaseBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * Renders the iconic animated cyan holographic projection cone rising above the Suit Database block
 * whenever a player has the Suit Database UI open.
 */
public class SuitDatabaseBlockEntityRenderer implements BlockEntityRenderer<SuitDatabaseBlockEntity> {
    public SuitDatabaseBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public AABB getRenderBoundingBox(SuitDatabaseBlockEntity be) {
        BlockPos p = be.getBlockPos();
        return new AABB(p.getX() - 0.5, p.getY(), p.getZ() - 0.5, p.getX() + 1.5, p.getY() + 2.0, p.getZ() + 1.5);
    }

    @Override
    public void render(SuitDatabaseBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        float open = Mth.lerp(partialTick, be.prevOpenTimer, be.openTimer);
        if (open <= 0.01F) return;

        poseStack.pushPose();
        poseStack.translate(0.5F, 1.01F, 0.5F);
        Matrix4f mat = poseStack.last().pose();

        float height = 0.75F * open;
        float rBottom = 0.22F;
        float rTop = 0.52F * open;
        int alpha = (int) (95 * open);
        int segs = 12;

        VertexConsumer vc = buffer.getBuffer(RenderType.debugQuads());
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
            float x0b = Mth.cos(a0) * rBottom;
            float z0b = Mth.sin(a0) * rBottom;
            float x1b = Mth.cos(a1) * rBottom;
            float z1b = Mth.sin(a1) * rBottom;

            float x0t = Mth.cos(a0) * rTop;
            float z0t = Mth.sin(a0) * rTop;
            float x1t = Mth.cos(a1) * rTop;
            float z1t = Mth.sin(a1) * rTop;

            vc.addVertex(mat, x0b, 0.0F, z0b).setColor(80, 225, 255, alpha);
            vc.addVertex(mat, x1b, 0.0F, z1b).setColor(80, 225, 255, alpha);
            vc.addVertex(mat, x1t, height, z1t).setColor(80, 225, 255, 0);
            vc.addVertex(mat, x0t, height, z0t).setColor(80, 225, 255, 0);
        }
        poseStack.popPose();
    }
}
