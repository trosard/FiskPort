package com.fiskmods.heroes.client.render.tile;

import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTextureResolver;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Renders authentic 16x16 pixel-art superhero armor item icons from {@code textures/items/heroes/*.png}
 * (honoring {@code renderer.setItemIcons(...)} / {@code renderer.setItemIcon(...)}).
 * Uses unlit {@link RenderType#text(ResourceLocation)} in GUI so icons match vanilla
 * {@code minecraft:item/generated} brightness and true colors without directional diffuse dimming.
 */
public class HeroArmorItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final HeroArmorItemRenderer INSTANCE = new HeroArmorItemRenderer();

    private static final EquipmentSlot[] EQUIP_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private HeroArmorItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext displayContext, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (!(stack.getItem() instanceof ItemHeroArmor armor)) return;
        HeroIteration iter = ItemHeroArmor.get(stack);
        if (iter == null) return;

        int slotIdx = Math.max(0, Math.min(3, armor.armorSlotIndex));
        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
        boolean isGui = displayContext == ItemDisplayContext.GUI;

        ResourceLocation itemIcon = HeroRendererSpec.resolveItemIcon(iter, spec, slotIdx);
        if (itemIcon != null) {
            float[] uv = HeroRendererSpec.resolveItemIconUv(itemIcon);
            float v0 = uv[0];
            float v1 = uv[1];
            poseStack.pushPose();
            PoseStack.Pose pose = poseStack.last();
            if (isGui) {
                VertexConsumer vc = buffer.getBuffer(RenderType.text(itemIcon));
                unlitQuad(vc, pose, 0.0F, 0.0F, 0.50F, 1.0F, 1.0F, 0.0F, v0, 1.0F, v1);
            } else {
                VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(itemIcon));
                litQuad(vc, pose, 0.0F, 0.0F, 0.50F, 1.0F, 1.0F, 0.0F, v0, 1.0F, v1, packedLight, OverlayTexture.NO_OVERLAY);
                litQuadBack(vc, pose, 0.0F, 0.0F, 0.50F, 1.0F, 1.0F, 0.0F, v0, 1.0F, v1, packedLight, OverlayTexture.NO_OVERLAY);
            }
            poseStack.popPose();
            return;
        }

        // Fallback: crop front-facing silhouette from 64x64 suit skin texture
        ResourceLocation baseTex = spec != null ? spec.resolveBaseTexture(null, slotIdx) : null;
        if (baseTex == null) {
            baseTex = HeroTextureResolver.resolveArmorTexture(iter, EQUIP_SLOTS[slotIdx]);
        }
        ResourceLocation lightsTex = spec != null ? spec.resolveLightsTexture(null, slotIdx) : null;
        if (lightsTex == null) {
            lightsTex = HeroTextureResolver.resolveEmissiveArmorTexture(iter, EQUIP_SLOTS[slotIdx]);
        }

        poseStack.pushPose();
        if (isGui) {
            VertexConsumer vc = buffer.getBuffer(RenderType.text(baseTex));
            drawArmorIcon(poseStack, vc, slotIdx, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, true);
            if (lightsTex != null) {
                VertexConsumer lvc = buffer.getBuffer(RenderType.text(lightsTex));
                drawArmorIcon(poseStack, lvc, slotIdx, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, true);
            }
        } else {
            VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(baseTex));
            drawArmorIcon(poseStack, vc, slotIdx, packedLight, OverlayTexture.NO_OVERLAY, false);
            if (lightsTex != null) {
                VertexConsumer lvc = buffer.getBuffer(RenderType.eyes(lightsTex));
                drawArmorIcon(poseStack, lvc, slotIdx, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, false);
            }
        }
        poseStack.popPose();
    }

    private void drawArmorIcon(PoseStack poseStack, VertexConsumer vc, int slotIdx, int light, int overlay, boolean unlit) {
        PoseStack.Pose pose = poseStack.last();
        switch (slotIdx) {
            case 0 -> {
                quad(vc, pose, 0.14F, 0.14F, 0.50F, 0.86F, 0.86F, 8 / 64F, 8 / 64F, 16 / 64F, 16 / 64F, light, overlay, unlit);
                quad(vc, pose, 0.12F, 0.12F, 0.51F, 0.88F, 0.88F, 40 / 64F, 8 / 64F, 48 / 64F, 16 / 64F, light, overlay, unlit);
            }
            case 1 -> {
                quad(vc, pose, 0.28F, 0.12F, 0.50F, 0.72F, 0.88F, 20 / 64F, 20 / 64F, 28 / 64F, 32 / 64F, light, overlay, unlit);
                quad(vc, pose, 0.06F, 0.14F, 0.49F, 0.28F, 0.86F, 44 / 64F, 20 / 64F, 48 / 64F, 32 / 64F, light, overlay, unlit);
                quad(vc, pose, 0.72F, 0.14F, 0.49F, 0.94F, 0.86F, 36 / 64F, 52 / 64F, 40 / 64F, 64 / 64F, light, overlay, unlit);
            }
            case 2 -> {
                quad(vc, pose, 0.24F, 0.68F, 0.50F, 0.76F, 0.88F, 20 / 64F, 28 / 64F, 28 / 64F, 32 / 64F, light, overlay, unlit);
                quad(vc, pose, 0.24F, 0.12F, 0.49F, 0.48F, 0.68F, 4 / 64F, 20 / 64F, 8 / 64F, 30 / 64F, light, overlay, unlit);
                quad(vc, pose, 0.52F, 0.12F, 0.49F, 0.76F, 0.68F, 20 / 64F, 52 / 64F, 24 / 64F, 62 / 64F, light, overlay, unlit);
            }
            default -> {
                quad(vc, pose, 0.18F, 0.18F, 0.50F, 0.46F, 0.54F, 4 / 64F, 27 / 64F, 8 / 64F, 32 / 64F, light, overlay, unlit);
                quad(vc, pose, 0.54F, 0.18F, 0.50F, 0.82F, 0.54F, 20 / 64F, 59 / 64F, 24 / 64F, 64 / 64F, light, overlay, unlit);
            }
        }
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose,
                             float x0, float y0, float z, float x1, float y1,
                             float u0, float v0, float u1, float v1,
                             int light, int overlay, boolean unlit) {
        if (unlit) {
            unlitQuad(vc, pose, x0, y0, z, x1, y1, u0, v0, u1, v1);
        } else {
            litQuad(vc, pose, x0, y0, z, x1, y1, u0, v0, u1, v1, light, overlay);
        }
    }

    private static void unlitQuad(VertexConsumer vc, PoseStack.Pose pose,
                                  float x0, float y0, float z, float x1, float y1,
                                  float u0, float v0, float u1, float v1) {
        vc.addVertex(pose, x0, y0, z).setColor(255, 255, 255, 255).setUv(u0, v1).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(pose, x1, y0, z).setColor(255, 255, 255, 255).setUv(u1, v1).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(pose, x1, y1, z).setColor(255, 255, 255, 255).setUv(u1, v0).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(pose, x0, y1, z).setColor(255, 255, 255, 255).setUv(u0, v0).setLight(LightTexture.FULL_BRIGHT);
    }

    private static void litQuad(VertexConsumer vc, PoseStack.Pose pose,
                                float x0, float y0, float z, float x1, float y1,
                                float u0, float v0, float u1, float v1,
                                int light, int overlay) {
        vc.addVertex(pose, x0, y0, z).setColor(255, 255, 255, 255).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x1, y0, z).setColor(255, 255, 255, 255).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x1, y1, z).setColor(255, 255, 255, 255).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x0, y1, z).setColor(255, 255, 255, 255).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
    }

    private static void litQuadBack(VertexConsumer vc, PoseStack.Pose pose,
                                    float x0, float y0, float z, float x1, float y1,
                                    float u0, float v0, float u1, float v1,
                                    int light, int overlay) {
        vc.addVertex(pose, x1, y0, z).setColor(255, 255, 255, 255).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x0, y0, z).setColor(255, 255, 255, 255).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x0, y1, z).setColor(255, 255, 255, 255).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x1, y1, z).setColor(255, 255, 255, 255).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
    }
}
