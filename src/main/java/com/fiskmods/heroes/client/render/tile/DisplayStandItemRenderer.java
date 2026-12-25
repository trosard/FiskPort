package com.fiskmods.heroes.client.render.tile;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.item.ItemDisplayStand;
import com.fiskmods.heroes.common.item.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * Renders authentic 3D mannequin icons for all 40 Display Stand variants (16 wool, 1 glass,
 * 17 clay, 6 wood) using {@code textures/models/tiles/display_stand/*}, plus a 3D glass Display Case.
 */
public class DisplayStandItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final DisplayStandItemRenderer INSTANCE = new DisplayStandItemRenderer();

    private static final ResourceLocation GLASS_TEX = FiskHeroes.id("textures/models/tiles/display_stand/glass_display_mannequin.png");
    private static final ResourceLocation CASE_GLASS_TEX = ResourceLocation.withDefaultNamespace("textures/block/glass.png");
    private static final ResourceLocation CASE_FRAME_TEX = FiskHeroes.id("textures/block/nexus_bricks.png");
    private static final Map<String, ResourceLocation> TEX_CACHE = new HashMap<>();

    private static ModelPart mannequinModel;
    private static ModelPart caseBaseModel;
    private static ModelPart caseGlassModel;

    private DisplayStandItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    private static void ensureModels() {
        if (mannequinModel != null) return;
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8, 8, 8), PartPose.ZERO);
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(16, 16).addBox(-4.0F, 0.0F, -2.0F, 8, 12, 4), PartPose.ZERO);
        root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(40, 16).addBox(-3.0F, -2.0F, -2.0F, 4, 12, 4), PartPose.offset(-5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(40, 16).mirror().addBox(-1.0F, -2.0F, -2.0F, 4, 12, 4), PartPose.offset(5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(0, 16).addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4), PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(0, 16).mirror().addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4), PartPose.offset(1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("base", CubeListBuilder.create().texOffs(0, 32).addBox(-6.0F, 24.0F, -6.0F, 12, 2, 12), PartPose.ZERO);
        mannequinModel = LayerDefinition.create(mesh, 64, 64).bakeRoot();

        MeshDefinition cBase = new MeshDefinition();
        cBase.getRoot().addOrReplaceChild("bottom", CubeListBuilder.create().texOffs(0, 0).addBox(-8, 14, -8, 16, 2, 16), PartPose.ZERO);
        cBase.getRoot().addOrReplaceChild("top", CubeListBuilder.create().texOffs(0, 0).addBox(-8, -16, -8, 16, 2, 16), PartPose.ZERO);
        caseBaseModel = LayerDefinition.create(cBase, 16, 16).bakeRoot();

        MeshDefinition cGlass = new MeshDefinition();
        cGlass.getRoot().addOrReplaceChild("walls", CubeListBuilder.create().texOffs(0, 0).addBox(-7.5F, -14, -7.5F, 15, 28, 15), PartPose.ZERO);
        caseGlassModel = LayerDefinition.create(cGlass, 16, 16).bakeRoot();
    }

    private static ResourceLocation resolveMannequinTexture(ItemStack stack) {
        if (stack.is(ModBlocks.GLASS_DISPLAY_STAND.get().asItem())) {
            return GLASS_TEX;
        }
        int meta = ItemDisplayStand.getVariant(stack);
        if (stack.is(ModBlocks.WOOD_DISPLAY_STAND.get().asItem())) {
            String wood = ItemDisplayStand.WOOD_NAMES[Math.max(0, Math.min(ItemDisplayStand.WOOD_NAMES.length - 1, meta))];
            return TEX_CACHE.computeIfAbsent("wood_" + wood, k ->
                    FiskHeroes.id("textures/models/tiles/display_stand/display_mannequin_" + wood + ".png"));
        }
        String prefix = stack.is(ModBlocks.CLAY_DISPLAY_STAND.get().asItem()) ? "clay_" : "";
        String suffix = (meta == ItemDisplayStand.UNDYED)
                ? ""
                : "_" + ItemDisplayStand.DYE_TEXTURE_NAMES[Math.max(0, Math.min(15, 15 - meta))];
        String key = prefix + suffix;
        return TEX_CACHE.computeIfAbsent(key, k ->
                FiskHeroes.id("textures/models/tiles/display_stand/" + prefix + "display_mannequin" + suffix + ".png"));
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        ensureModels();
        int light = ctx == ItemDisplayContext.GUI ? LightTexture.FULL_BRIGHT : packedLight;

        if (stack.is(ModItems.DISPLAY_CASE.get())) {
            poseStack.pushPose();
            poseStack.translate(0.5F, 0.5F, 0.5F);
            switch (ctx) {
                case GUI -> {
                    poseStack.mulPose(Axis.XP.rotationDegrees(25.0F));
                    poseStack.mulPose(Axis.YP.rotationDegrees(45.0F));
                    poseStack.scale(0.45F, 0.45F, 0.45F);
                }
                default -> poseStack.scale(0.45F, 0.45F, 0.45F);
            }
            VertexConsumer bvc = buffer.getBuffer(RenderType.entityCutoutNoCull(CASE_FRAME_TEX));
            caseBaseModel.render(poseStack, bvc, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            VertexConsumer gvc = buffer.getBuffer(RenderType.entityTranslucent(CASE_GLASS_TEX));
            caseGlassModel.render(poseStack, gvc, light, OverlayTexture.NO_OVERLAY, 0xCCFFFFFF);
            poseStack.popPose();
            return;
        }

        ResourceLocation tex = resolveMannequinTexture(stack);
        boolean isGlass = stack.is(ModBlocks.GLASS_DISPLAY_STAND.get().asItem());

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        switch (ctx) {
            case GUI -> {
                poseStack.mulPose(Axis.XP.rotationDegrees(14.0F));
                poseStack.mulPose(Axis.YP.rotationDegrees(205.0F));
                poseStack.scale(0.46F, -0.46F, -0.46F);
                poseStack.translate(0.0F, -0.52F, 0.0F);
            }
            case FIRST_PERSON_RIGHT_HAND, FIRST_PERSON_LEFT_HAND -> {
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
                poseStack.scale(0.40F, -0.40F, -0.40F);
                poseStack.translate(0.0F, -0.5F, 0.0F);
            }
            default -> {
                poseStack.scale(0.45F, -0.45F, -0.45F);
                poseStack.translate(0.0F, -0.5F, 0.0F);
            }
        }
        VertexConsumer vc = buffer.getBuffer(isGlass ? RenderType.entityTranslucent(tex) : RenderType.entityCutoutNoCull(tex));
        mannequinModel.render(poseStack, vc, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        poseStack.popPose();
    }
}
