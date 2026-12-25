package com.fiskmods.heroes.client.render.tile;

import com.fiskmods.heroes.client.model.tile.SuitFabricatorModel;
import com.fiskmods.heroes.common.block.ModBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Renders the real 3D 2-block capsule Suit Fabricator / Cosmic Suit Fabricator inside inventory, hotbar, and hand.
 */
public class FiskTileItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final FiskTileItemRenderer INSTANCE = new FiskTileItemRenderer();
    private SuitFabricatorModel fabricatorModel;

    public FiskTileItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    private SuitFabricatorModel getModel() {
        if (fabricatorModel == null) {
            fabricatorModel = new SuitFabricatorModel(SuitFabricatorModel.createLayer().bakeRoot());
        }
        return fabricatorModel;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        boolean cosmic = stack.is(ModBlocks.COSMIC_SUIT_FABRICATOR.get().asItem());
        ResourceLocation baseTex = cosmic ? SuitFabricatorBlockEntityRenderer.TEX_COSMIC : SuitFabricatorBlockEntityRenderer.TEX_NORMAL;
        ResourceLocation lightsTex = cosmic ? SuitFabricatorBlockEntityRenderer.TEX_COSMIC_LIGHTS : SuitFabricatorBlockEntityRenderer.TEX_NORMAL_LIGHTS;

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.scale(0.65F, -0.65F, -0.65F);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        poseStack.translate(0.0F, -0.95F, -0.5F);

        SuitFabricatorModel model = getModel();
        VertexConsumer baseVc = buffer.getBuffer(RenderType.entityTranslucent(baseTex));
        model.renderToBuffer(poseStack, baseVc, packedLight, packedOverlay, 0xFFFFFFFF);
        VertexConsumer lightsVc = buffer.getBuffer(RenderType.eyes(lightsTex));
        model.renderToBuffer(poseStack, lightsVc, LightTexture.FULL_BRIGHT, packedOverlay, 0xFFFFFFFF);
        poseStack.popPose();
    }
}
