package com.fiskmods.heroes.client.render.tile;

import com.fiskmods.heroes.client.render.SuitPreviewRenderer;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.item.ItemFlashRing;
import com.fiskmods.heroes.common.item.ItemMiniSuit;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Renders miniaturized 3D superhero suits ({@code ItemMiniSuit}, e.g. Atom) in inventory, hand, and ground.
 */
public class MiniSuitItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final MiniSuitItemRenderer INSTANCE = new MiniSuitItemRenderer();

    private MiniSuitItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        HeroIteration iter = ItemFlashRing.getStoredHero(stack);
        if (iter == null) {
            List<Hero> eligible = ItemMiniSuit.getEligibleHeroes();
            if (!eligible.isEmpty()) iter = eligible.get(0).getDefault();
        }
        if (iter == null) return;

        int light = ctx == ItemDisplayContext.GUI ? LightTexture.FULL_BRIGHT : packedLight;
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        switch (ctx) {
            case GUI -> {
                poseStack.mulPose(Axis.XP.rotationDegrees(-12.0F));
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
                poseStack.scale(0.52F, -0.52F, -0.52F);
                poseStack.translate(0.0F, -0.78F, 0.0F);
            }
            case FIRST_PERSON_RIGHT_HAND, FIRST_PERSON_LEFT_HAND -> {
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
                poseStack.scale(0.32F, -0.32F, -0.32F);
                poseStack.translate(0.0F, -0.75F, 0.0F);
            }
            default -> {
                poseStack.scale(0.28F, -0.28F, -0.28F);
                poseStack.translate(0.0F, -0.8F, 0.0F);
            }
        }
        SuitPreviewRenderer.renderSuitStatic(poseStack, buffer, light, OverlayTexture.NO_OVERLAY, iter, null);
        poseStack.popPose();
    }
}
