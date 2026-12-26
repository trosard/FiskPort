package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTextureResolver;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;

import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Set;

/**
 * Shared 1.21.1 helper for rendering rotating 3D superhero suit previews
 * inside GUIs (HeroTreeScreen sidebar, SuitFabricatorScreen, SuitIteratorScreen)
 * and inside the 2-block Suit Fabricator capsule.
 * Uses a neutral dummy {@link ArmorStand} so {@code mc.player}'s state never leaks into previews.
 */
public final class SuitPreviewRenderer {
    private static final int[] RENDER_SLOT_ORDER = {2, 3, 1, 0};
    private static final EquipmentSlot[] EQUIP_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final boolean[][] DEFAULT_SHOW = {
            {true, true, false, false, false, false, false},
            {false, false, true, true, true, false, false},
            {false, false, true, false, false, true, true},
            {false, false, false, false, false, true, true}
    };

    private static HeroSuitModel innerModel;
    private static HeroSuitModel outerModel;
    private static WeakReference<Level> cachedLevelRef;
    private static ArmorStand neutralPreviewEntity;

    private SuitPreviewRenderer() {}

    private static void ensureModels() {
        if (innerModel == null) {
            innerModel = new HeroSuitModel(0.14F, 0.50F);
            outerModel = new HeroSuitModel(0.22F, 0.60F);
        }
    }

    /**
     * Returns a clean neutral {@link LivingEntity} with default empty {@code HeroEntityData}
     * scoped to the current client level, preventing {@code mc.player} state from leaking into previews.
     */
    public static LivingEntity getNeutralPreviewEntity() {
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            neutralPreviewEntity = null;
            cachedLevelRef = null;
            return null;
        }
        Level cached = cachedLevelRef != null ? cachedLevelRef.get() : null;
        if (neutralPreviewEntity == null || cached != level) {
            neutralPreviewEntity = new ArmorStand(level, 0.0, 0.0, 0.0);
            cachedLevelRef = new WeakReference<>(level);
        }
        return neutralPreviewEntity;
    }

    public static void renderHeroInGui(GuiGraphics gui, HeroIteration iter, float centerX, float feetY, float scale, float rotationDeg) {
        if (iter == null) return;
        ensureModels();
        gui.flush();

        PoseStack pose = gui.pose();
        pose.pushPose();
        pose.translate(centerX, feetY, 60.0F);
        pose.mulPose(new Matrix4f().scaling(scale, scale, -scale));
        pose.mulPose(Axis.XP.rotationDegrees(-10.0F));
        pose.mulPose(Axis.YP.rotationDegrees(rotationDeg));
        pose.translate(0.0F, -1.45F, 0.0F);

        Lighting.setupForEntityInInventory();
        MultiBufferSource.BufferSource buf = Minecraft.getInstance().renderBuffers().bufferSource();
        renderSuitStatic(pose, buf, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, iter, null);
        buf.endBatch();
        Lighting.setupFor3DItems();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        pose.popPose();
    }

    public static void renderSuitInWorld(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                         HeroIteration iter, float partialTick) {
        if (iter == null) return;
        ensureModels();
        renderSuitStatic(poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY, iter, null);
    }

    public static void renderSuitStatic(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                        int packedOverlay, HeroIteration iter, ItemStack[] overrideArmor) {
        ensureModels();
        LivingEntity entity = getNeutralPreviewEntity();
        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
        Set<String> renderedFrameEffects = new HashSet<>();

        JSEntity.setDisplayType("SUIT_PREVIEW");
        try {
            for (int slotIdx : RENDER_SLOT_ORDER) {
                if (overrideArmor != null) {
                    if (overrideArmor[slotIdx] == null || overrideArmor[slotIdx].isEmpty()) continue;
                } else if (!iter.hero.hasPieceOfSet(slotIdx)) {
                    continue;
                }

                ResourceLocation baseTex = spec != null
                        ? spec.resolveBaseTexture(entity, slotIdx)
                        : HeroTextureResolver.resolveArmorTexture(iter, EQUIP_SLOTS[slotIdx]);
                // Honor explicit null returned by JS setTexture (do NOT fall back to the_flash_layer1.png!)
                if (baseTex == null && (spec == null || !spec.hasTextureFunc())) {
                    baseTex = HeroTextureResolver.resolveArmorTexture(iter, EQUIP_SLOTS[slotIdx]);
                }

                ResourceLocation lightsTex = spec != null
                        ? spec.resolveLightsTexture(entity, slotIdx)
                        : HeroTextureResolver.resolveEmissiveArmorTexture(iter, EQUIP_SLOTS[slotIdx]);

                boolean[] visibility = spec != null ? spec.showModel[slotIdx] : DEFAULT_SHOW[slotIdx];
                HeroSuitModel model = (slotIdx == 2) ? innerModel : outerModel;
                resetPose(model);
                model.applyVisibility(visibility);

                if (baseTex != null) {
                    VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(baseTex));
                    model.renderToBuffer(poseStack, vc, packedLight, packedOverlay, 0xFFFFFFFF);
                }
                if (lightsTex != null) {
                    VertexConsumer lvc = buffer.getBuffer(RenderType.eyes(lightsTex));
                    model.renderToBuffer(poseStack, lvc, LightTexture.FULL_BRIGHT, packedOverlay, 0xFFFFFFFF);
                }

                if (spec != null && spec.hasRenderFunc() && entity != null) {
                    spec.invokeRender(entity, HeroRendererSpec.SLOT_NAMES[slotIdx], false);
                    HeroSuitLayer.renderPreviewDynamicEffects(poseStack, buffer, packedLight, entity, spec,
                            model, baseTex, lightsTex, visibility, 1.0F, 0.0F, renderedFrameEffects);
                }
            }
        } finally {
            JSEntity.clearDisplayType();
        }
    }

    private static void resetPose(HeroSuitModel model) {
        resetPart(model.head, 0.0F, 0.0F, 0.0F);
        resetPart(model.hat, 0.0F, 0.0F, 0.0F);
        resetPart(model.body, 0.0F, 0.0F, 0.0F);
        resetPart(model.jacket, 0.0F, 0.0F, 0.0F);
        resetPart(model.rightArm, -5.0F, 2.0F, 0.0F);
        resetPart(model.rightSleeve, -5.0F, 2.0F, 0.0F);
        resetPart(model.leftArm, 5.0F, 2.0F, 0.0F);
        resetPart(model.leftSleeve, 5.0F, 2.0F, 0.0F);
        resetPart(model.rightLeg, -1.9F, 12.0F, 0.0F);
        resetPart(model.rightPants, -1.9F, 12.0F, 0.0F);
        resetPart(model.leftLeg, 1.9F, 12.0F, 0.0F);
        resetPart(model.leftPants, 1.9F, 12.0F, 0.0F);
    }

    private static void resetPart(net.minecraft.client.model.geom.ModelPart part, float x, float y, float z) {
        part.setPos(x, y, z);
        part.setRotation(0.0F, 0.0F, 0.0F);
        part.xScale = 1.0F;
        part.yScale = 1.0F;
        part.zScale = 1.0F;
    }
}
