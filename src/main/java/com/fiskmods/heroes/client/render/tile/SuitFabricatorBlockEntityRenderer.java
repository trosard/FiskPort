package com.fiskmods.heroes.client.render.tile;

import com.fiskmods.heroes.client.model.tile.SuitFabricatorModel;
import com.fiskmods.heroes.client.render.SuitPreviewRenderer;
import com.fiskmods.heroes.common.block.BlockSuitFabricator;
import com.fiskmods.heroes.common.blockentity.SuitFabricatorBlockEntity;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * Renders the 2-block capsule Suit Fabricator / Cosmic Suit Fabricator with glowing LED lights,
 * live 3D printed suit inside the capsule, and animated scanning laser beams while printing.
 */
public class SuitFabricatorBlockEntityRenderer implements BlockEntityRenderer<SuitFabricatorBlockEntity> {
    public static final ResourceLocation TEX_NORMAL = ResourceLocation.fromNamespaceAndPath("fiskheroes", "textures/models/tiles/suit_fabricator.png");
    public static final ResourceLocation TEX_NORMAL_LIGHTS = ResourceLocation.fromNamespaceAndPath("fiskheroes", "textures/models/tiles/suit_fabricator_lights.png");
    public static final ResourceLocation TEX_COSMIC = ResourceLocation.fromNamespaceAndPath("fiskheroes", "textures/models/tiles/cosmic_suit_fabricator.png");
    public static final ResourceLocation TEX_COSMIC_LIGHTS = ResourceLocation.fromNamespaceAndPath("fiskheroes", "textures/models/tiles/cosmic_suit_fabricator_lights.png");

    private final SuitFabricatorModel model;

    public SuitFabricatorBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        this.model = new SuitFabricatorModel(SuitFabricatorModel.createLayer().bakeRoot());
    }

    @Override
    public AABB getRenderBoundingBox(SuitFabricatorBlockEntity be) {
        BlockPos p = be.getBlockPos();
        return new AABB(p.getX() - 1.5, p.getY() - 0.5, p.getZ() - 1.5, p.getX() + 2.5, p.getY() + 2.5, p.getZ() + 2.5);
    }

    @Override
    public void render(SuitFabricatorBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        BlockState state = be.getBlockState();
        if (state.hasProperty(BlockSuitFabricator.FRONT) && state.getValue(BlockSuitFabricator.FRONT)) {
            return;
        }

        boolean cosmic = be.isCosmic();
        Direction facing = state.hasProperty(BlockSuitFabricator.FACING) ? state.getValue(BlockSuitFabricator.FACING) : Direction.NORTH;
        boolean vertical = state.hasProperty(BlockSuitFabricator.VERTICAL) && state.getValue(BlockSuitFabricator.VERTICAL);

        float yRot = switch (facing) {
            case NORTH -> 0.0F;
            case EAST -> 270.0F;
            case SOUTH -> 180.0F;
            case WEST -> 90.0F;
            default -> 0.0F;
        };

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.scale(1.0F, -1.0F, -1.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(yRot));
        if (vertical) {
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        }

        // Base 2-block capsule + glowing lights
        poseStack.pushPose();
        poseStack.translate(0.0F, -1.0F, 0.0F);
        ResourceLocation baseTex = cosmic ? TEX_COSMIC : TEX_NORMAL;
        ResourceLocation lightsTex = cosmic ? TEX_COSMIC_LIGHTS : TEX_NORMAL_LIGHTS;

        VertexConsumer baseVc = buffer.getBuffer(RenderType.entityTranslucent(baseTex));
        model.renderToBuffer(poseStack, baseVc, packedLight, packedOverlay, 0xFFFFFFFF);

        VertexConsumer lightsVc = buffer.getBuffer(RenderType.eyes(lightsTex));
        model.renderToBuffer(poseStack, lightsVc, LightTexture.FULL_BRIGHT, packedOverlay, 0xFFFFFFFF);
        poseStack.popPose();

        // Render suit inside capsule when printing or output ready
        boolean hasOutput = be.hasOutputItems();
        if (be.isPrinting() || hasOutput) {
            ItemStack[] outputArmor = new ItemStack[4];
            com.fiskmods.heroes.common.hero.HeroIteration iter = null;
            if (be.isPrinting()) {
                Hero hero = be.getSelectedHero();
                if (hero != null) iter = hero.getDefault();
            } else {
                for (int i = 0; i < 4; i++) {
                    outputArmor[i] = be.getInventory().getItem(SuitFabricatorBlockEntity.SLOT_OUTPUT_START + i);
                    if (iter == null && !outputArmor[i].isEmpty() && outputArmor[i].getItem() instanceof ItemHeroArmor) {
                        iter = ItemHeroArmor.get(outputArmor[i]);
                    }
                }
            }

            if (iter != null) {
                poseStack.pushPose();
                poseStack.translate(0.0F, 0.05F, -0.375F);
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                poseStack.scale(0.875F, 0.875F, 0.875F);
                poseStack.translate(0.0F, 1.53F, 0.0F);
                poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
                SuitPreviewRenderer.renderSuitStatic(poseStack, buffer, packedLight, packedOverlay, iter,
                        be.isPrinting() ? null : outputArmor);
                poseStack.popPose();
            }

            // Animated laser printing scan plane & dual beams
            float t1 = Mth.lerp(partialTick, be.prevWarmup, be.warmup);
            if (be.isPrinting() && t1 > 0.01F) {
                float prog = Mth.clamp(be.getPrintProgress(partialTick) * 1.75F, 0.02F, 1.75F);
                float ticks = (Minecraft.getInstance().player != null ? Minecraft.getInstance().player.tickCount : 0) + partialTick;
                int cr = cosmic ? 235 : 119;
                int cg = cosmic ? 110 : 204;
                int cb = cosmic ? 255 : 255;
                int aPlane = (int) (135 * t1);

                poseStack.pushPose();
                poseStack.translate(0.0F, 0.05F, -0.375F);
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                Matrix4f mat = poseStack.last().pose();
                VertexConsumer lvc = buffer.getBuffer(RenderType.debugQuads());

                float minX = -0.4375F, maxX = 0.4375F;
                float minZ = -0.1875F, maxZ = 0.25F;
                // Glowing scan plane
                lvc.addVertex(mat, minX, prog, maxZ).setColor(cr, cg, cb, aPlane);
                lvc.addVertex(mat, maxX, prog, maxZ).setColor(cr, cg, cb, aPlane);
                lvc.addVertex(mat, maxX, prog, minZ).setColor(cr, cg, cb, aPlane);
                lvc.addVertex(mat, minX, prog, minZ).setColor(cr, cg, cb, aPlane);

                // Sweeping dual laser beam fan
                float sweep = Mth.lerp((1.0F + Mth.sin(ticks * 0.8F)) * 0.5F, minZ, maxZ);
                int aBeam = (int) (95 * t1);
                lvc.addVertex(mat, -0.02F, 1.78F, 0.08F).setColor(cr, cg, cb, aBeam);
                lvc.addVertex(mat, 0.02F, 1.78F, 0.08F).setColor(cr, cg, cb, aBeam);
                lvc.addVertex(mat, maxX, prog, sweep).setColor(cr, cg, cb, 0);
                lvc.addVertex(mat, minX, prog, sweep).setColor(cr, cg, cb, 0);
                poseStack.popPose();
            }
        }

        poseStack.popPose();
    }
}
