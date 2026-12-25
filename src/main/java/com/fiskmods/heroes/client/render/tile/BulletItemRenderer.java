package com.fiskmods.heroes.client.render.tile;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.item.BulletRegistry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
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
 * Renders all 540 {@code ItemBullet} variants by compositing the authentic 1.7.10
 * {@code bullet_casing_<name>.png} and {@code bullet_tip_<name>.png} layers.
 */
public class BulletItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final BulletItemRenderer INSTANCE = new BulletItemRenderer();

    private static final Map<String, ResourceLocation> CASING_TEX = new HashMap<>();
    private static final Map<String, ResourceLocation> TIP_TEX = new HashMap<>();

    private BulletItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    private static ResourceLocation casingTex(String key) {
        return CASING_TEX.computeIfAbsent(key, k -> FiskHeroes.id("textures/item/bullets/bullet_casing_" + k + ".png"));
    }

    private static ResourceLocation tipTex(String key) {
        return TIP_TEX.computeIfAbsent(key, k -> FiskHeroes.id("textures/item/bullets/bullet_tip_" + k + ".png"));
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        ModDataComponents.BulletData data = BulletRegistry.getData(stack);
        ResourceLocation casing = casingTex(BulletRegistry.Casing.byId(data.casing()).key);
        ResourceLocation tip = tipTex(BulletRegistry.Tip.byId(data.tip()).key);
        boolean isGui = ctx == ItemDisplayContext.GUI;

        poseStack.pushPose();
        PoseStack.Pose pose = poseStack.last();
        if (isGui) {
            // Render casing then tip on top with zero diffuse dimming
            drawUnlitQuad(buffer.getBuffer(RenderType.text(casing)), pose, 0.50F);
            drawUnlitQuad(buffer.getBuffer(RenderType.text(tip)), pose, 0.51F);
        } else {
            int light = packedLight;
            drawLitQuad(buffer.getBuffer(RenderType.entityCutoutNoCull(casing)), pose, 0.50F, light, OverlayTexture.NO_OVERLAY);
            drawLitQuad(buffer.getBuffer(RenderType.entityCutoutNoCull(tip)), pose, 0.505F, light, OverlayTexture.NO_OVERLAY);
        }
        poseStack.popPose();
    }

    private static void drawUnlitQuad(VertexConsumer vc, PoseStack.Pose pose, float z) {
        vc.addVertex(pose, 0.0F, 0.0F, z).setColor(255, 255, 255, 255).setUv(0.0F, 1.0F).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(pose, 1.0F, 0.0F, z).setColor(255, 255, 255, 255).setUv(1.0F, 1.0F).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(pose, 1.0F, 1.0F, z).setColor(255, 255, 255, 255).setUv(1.0F, 0.0F).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(pose, 0.0F, 1.0F, z).setColor(255, 255, 255, 255).setUv(0.0F, 0.0F).setLight(LightTexture.FULL_BRIGHT);
    }

    private static void drawLitQuad(VertexConsumer vc, PoseStack.Pose pose, float z, int light, int overlay) {
        vc.addVertex(pose, 0.0F, 0.0F, z).setColor(255, 255, 255, 255).setUv(0.0F, 1.0F).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, 1);
        vc.addVertex(pose, 1.0F, 0.0F, z).setColor(255, 255, 255, 255).setUv(1.0F, 1.0F).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, 1);
        vc.addVertex(pose, 1.0F, 1.0F, z).setColor(255, 255, 255, 255).setUv(1.0F, 0.0F).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, 1);
        vc.addVertex(pose, 0.0F, 1.0F, z).setColor(255, 255, 255, 255).setUv(0.0F, 0.0F).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, 1);
    }
}
