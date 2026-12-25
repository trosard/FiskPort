package com.fiskmods.heroes.client.render.tile;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.model.item.FiskEquipmentModels;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.item.ItemFlashRing;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code RenderItemFlashRing}, rendering the golden
 * 3D Flash ring with either its lightning bolt (empty) or the stored suit's core emblem icon.
 */
public class FlashRingItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final FlashRingItemRenderer INSTANCE = new FlashRingItemRenderer();
    private static final ResourceLocation TEXTURE = FiskHeroes.id("textures/models/the_flash_ring.png");

    private FlashRingItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        HeroIteration iter = ItemFlashRing.getStoredHero(stack);
        FiskEquipmentModels.BuiltModel model = FiskEquipmentModels.get(FiskEquipmentModels.Kind.FLASH_RING);
        model.setChildVisible("lightningBolt1", iter == null);
        int light = ctx == ItemDisplayContext.GUI ? LightTexture.FULL_BRIGHT : packedLight;

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        switch (ctx) {
            case GUI -> {
                poseStack.mulPose(Axis.XP.rotationDegrees(42.0F));
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
                poseStack.translate(0.0F, 0.14F, 0.0F);
                poseStack.scale(1.65F, -1.65F, -1.65F);
            }
            case FIRST_PERSON_RIGHT_HAND, FIRST_PERSON_LEFT_HAND -> {
                float m = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND ? -1.0F : 1.0F;
                poseStack.translate(m * 0.05F, 0.05F, -0.05F);
                poseStack.mulPose(Axis.YP.rotationDegrees(m * 90.0F));
                poseStack.mulPose(Axis.XP.rotationDegrees(-25.0F));
                poseStack.scale(0.85F, -0.85F, -0.85F);
            }
            case THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND -> {
                poseStack.translate(0.0F, 0.0F, -0.05F);
                poseStack.mulPose(Axis.XP.rotationDegrees(70.0F));
                poseStack.scale(0.45F, -0.45F, -0.45F);
            }
            default -> {
                poseStack.translate(0.0F, 0.05F, 0.0F);
                poseStack.scale(1.0F, -1.0F, -1.0F);
            }
        }

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        model.render(poseStack, vc, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);

        if (iter != null) {
            int coreSlot = Math.max(0, iter.hero.getCorePieceOfSet());
            HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
            ResourceLocation icon = HeroRendererSpec.resolveItemIcon(iter, spec, coreSlot);
            if (icon != null) {
                poseStack.pushPose();
                poseStack.translate(0.0F, -0.095F, 0.0F);
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
                float s = 0.22F;
                poseStack.scale(s, s, s);
                PoseStack.Pose p = poseStack.last();
                VertexConsumer ivc = buffer.getBuffer(RenderType.text(icon));
                ivc.addVertex(p, -0.5F, -0.5F, 0.0F).setColor(255, 255, 255, 255).setUv(0.0F, 1.0F).setLight(LightTexture.FULL_BRIGHT);
                ivc.addVertex(p, 0.5F, -0.5F, 0.0F).setColor(255, 255, 255, 255).setUv(1.0F, 1.0F).setLight(LightTexture.FULL_BRIGHT);
                ivc.addVertex(p, 0.5F, 0.5F, 0.0F).setColor(255, 255, 255, 255).setUv(1.0F, 0.0F).setLight(LightTexture.FULL_BRIGHT);
                ivc.addVertex(p, -0.5F, 0.5F, 0.0F).setColor(255, 255, 255, 255).setUv(0.0F, 0.0F).setLight(LightTexture.FULL_BRIGHT);
                poseStack.popPose();
            }
        }
        poseStack.popPose();
    }
}
