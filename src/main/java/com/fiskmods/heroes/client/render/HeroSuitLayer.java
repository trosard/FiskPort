package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.render.hero.JSRendererProxies;
import com.fiskmods.heroes.client.render.model.TabulaModel;
import com.fiskmods.heroes.client.render.model.TabulaModelRegistry;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTextureResolver;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.openjdk.nashorn.api.scripting.JSObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Replaces vanilla 64x32 armor rendering for all FiskHeroes suits:
 * renders authentic 64x64 dual-layer {@link HeroSuitModel} passes (base + emissive lights),
 * obeys per-hero JS {@code showModel(...)} masks, evaluates dynamic {@code render(...)} effects
 * (`overlay`, `glowerlay`, `arm_overlay`, `shield`, Tabula `.tbl` `model`, `booster`, `metal_heat`,
 * `opening_mask`, `vibration`, `ears`, `chest`, `lines`, `antennae`, flowing 3D `cape`,
 * articulated Falcon `wings`, dynamic underarm `wingsuit`, and `equipped_item`).
 */
public class HeroSuitLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final int[] RENDER_SLOT_ORDER = {2, 3, 1, 0};
    private static final EquipmentSlot[] EQUIP_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final boolean[][] DEFAULT_SHOW = {
            {true, true, false, false, false, false, false},  // HELMET
            {false, false, true, true, true, false, false},   // CHESTPLATE
            {false, false, true, false, false, true, true},   // LEGGINGS
            {false, false, false, false, false, true, true}   // BOOTS
    };
    private static final float[] FALCON_FOLDED_Z = {
            (float) (Math.PI * 0.5),
            (float) (Math.PI / 5.0),
            1.0821041F,
            1.1693707F,
            1.012291F,
            1.1868238F,
            1.2740904F,
            (float) (Math.PI * 2.0 / 5.0)
    };

    private record ShapeData(List<double[]> segments, boolean isCircular) {}
    private static final Map<String, ShapeData> SHAPE_CACHE = new ConcurrentHashMap<>();

    private final HeroSuitModel innerSuitModel;
    private final HeroSuitModel outerSuitModel;
    private final HeroSuitModel overlaySuitModel;
    private final HeroSuitModel maskSuitModel;

    private static HeroSuitModel previewOverlayModel;
    private static HeroSuitModel previewMaskModel;

    public HeroSuitLayer(RenderLayerParent<T, M> parent) {
        super(parent);
        this.innerSuitModel = new HeroSuitModel(0.14F, 0.50F);
        this.outerSuitModel = new HeroSuitModel(0.22F, 0.60F);
        this.overlaySuitModel = new HeroSuitModel(0.28F, 0.66F);
        this.maskSuitModel = new HeroSuitModel(0.22F, 0.60F);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity,
                       float limbSwing, float limbSwingAmount, float partialTick,
                       float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isInvisible()) return;
        JSEntity.setRenderPartialTick(partialTick);

        HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
        float intangTimer = data.getInterpolatedFloat("fiskheroes:intangibility_timer", partialTick);
        float baseAlpha = 1.0F - 0.55F * intangTimer;
        HeroRendererSpec chestSpec = null;
        HeroIteration chestIter = null;
        boolean hasExplicitCapeEffect = false;
        boolean hasExplicitWingsEffect = false;
        float chestEffectiveAlpha = baseAlpha;
        Set<String> renderedFrameEffects = new HashSet<>();

        for (int slotIdx : RENDER_SLOT_ORDER) {
            ItemStack stack = entity.getItemBySlot(EQUIP_SLOTS[slotIdx]);
            if (stack.isEmpty() || !(stack.getItem() instanceof ItemHeroArmor)) continue;
            HeroIteration iter = ItemHeroArmor.get(stack);
            if (iter == null) continue;

            HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
            String slotName = HeroRendererSpec.SLOT_NAMES[slotIdx];
            float specOpacity = spec != null ? spec.resolveOpacity(entity, slotName, 1.0F) : 1.0F;
            float effectiveAlpha = Mth.clamp(baseAlpha * specOpacity, 0.0F, 1.0F);
            int baseColor = (Math.round(effectiveAlpha * 255.0F) << 24) | 0xFFFFFF;

            if (slotIdx == 1) {
                chestSpec = spec;
                chestIter = iter;
                chestEffectiveAlpha = effectiveAlpha;
            }
            if (spec != null) {
                for (JSRendererProxies.JSEffect e : spec.effects) {
                    if ("fiskheroes:cape".equals(e.type)) hasExplicitCapeEffect = true;
                    if ("fiskheroes:wingsuit".equals(e.type) || "fiskheroes:wings".equals(e.type)) hasExplicitWingsEffect = true;
                }
            }

            ResourceLocation baseTex = spec != null
                    ? spec.resolveBaseTexture(entity, slotIdx)
                    : HeroTextureResolver.resolveArmorTexture(iter, EQUIP_SLOTS[slotIdx]);
            if (baseTex == null && (spec == null || !spec.hasTextureFunc())) {
                baseTex = HeroTextureResolver.resolveArmorTexture(iter, EQUIP_SLOTS[slotIdx]);
            }

            ResourceLocation lightsTex = spec != null
                    ? spec.resolveLightsTexture(entity, slotIdx)
                    : HeroTextureResolver.resolveEmissiveArmorTexture(iter, EQUIP_SLOTS[slotIdx]);

            boolean[] visibility = spec != null ? spec.showModel[slotIdx] : DEFAULT_SHOW[slotIdx];
            HeroSuitModel model = (slotIdx == 2) ? innerSuitModel : outerSuitModel;

            model.copyFrom(getParentModel());
            model.applyVisibility(visibility);

            if (effectiveAlpha > 0.01F) {
                if (baseTex != null) {
                    VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(baseTex));
                    model.renderToBuffer(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, baseColor);
                }
                if (lightsTex != null) {
                    int lightsColor = (Math.round(effectiveAlpha * 255.0F) << 24) | 0xFFFFFF;
                    VertexConsumer lvc = buffer.getBuffer(RenderType.eyes(lightsTex));
                    model.renderToBuffer(poseStack, lvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, lightsColor);
                }
            }

            if (spec != null && spec.hasRenderFunc()) {
                spec.invokeRender(entity, slotName, false);
                renderDynamicEffects(poseStack, buffer, packedLight, entity, data, spec, baseTex, lightsTex,
                        visibility, effectiveAlpha, partialTick, limbSwing, limbSwingAmount, ageInTicks,
                        renderedFrameEffects);
            }
        }

        if (chestSpec != null) {
            if (!hasExplicitCapeEffect) {
                ResourceLocation capeTex = chestSpec.resolveCapeTexture(entity);
                if (capeTex != null) {
                    renderHeroCape(poseStack, buffer, packedLight, entity, data, getParentModel().body,
                            capeTex, null, ageInTicks, chestEffectiveAlpha, 1.0F, 1.0F, 1.0F,
                            12.0F, 24.0F, 0.0F, 0.0F, 0.0F, null);
                }
            }
            if (!hasExplicitWingsEffect) {
                ResourceLocation wingsTex = chestSpec.resolveWingsTexture(entity);
                if (wingsTex != null && (data.getBool("fiskheroes:gliding") || data.getFloat("fiskheroes:gliding_timer") > 0.05F || data.getBool("fiskheroes:flying"))) {
                    float unfold = Math.max(data.getFloat("fiskheroes:gliding_timer"), data.getFloat("fiskheroes:flight_timer"));
                    if (unfold < 0.1F) unfold = 1.0F;
                    renderWingsuit(poseStack, buffer, packedLight, getParentModel().body, getParentModel().rightArm,
                            getParentModel().leftArm, wingsTex, null, unfold, chestEffectiveAlpha,
                            1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F);
                }
            }
            if (chestIter != null && chestIter.hero != null) {
                renderEquippedItems(poseStack, buffer, packedLight, entity, chestIter, chestSpec);
            }
        }
    }

    /**
     * Renders dynamic JS renderer effects for GUI/world suit previews and Display Stands
     * using a neutral {@link HeroSuitModel} pose (no live player state required).
     */
    public static void renderPreviewDynamicEffects(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                                   LivingEntity entity, HeroRendererSpec spec, HeroSuitModel baseModel,
                                                   ResourceLocation suitBaseTex, ResourceLocation suitLightsTex,
                                                   boolean[] visibility, float baseAlpha, float ageInTicks,
                                                   Set<String> renderedFrameEffects) {
        if (spec == null || baseModel == null) return;
        if (previewOverlayModel == null) {
            previewOverlayModel = new HeroSuitModel(0.28F, 0.66F);
            previewMaskModel = new HeroSuitModel(0.22F, 0.60F);
        }
        HeroEntityData data = entity != null ? entity.getData(ModAttachments.HERO_DATA) : null;
        renderDynamicEffectsInternal(poseStack, buffer, packedLight, entity, data, spec, suitBaseTex, suitLightsTex,
                visibility, baseAlpha, 0.0F, 0.0F, 0.0F, ageInTicks, renderedFrameEffects,
                baseModel.head, baseModel.body, baseModel.rightArm, baseModel.leftArm, baseModel.rightLeg, baseModel.leftLeg,
                previewOverlayModel, previewMaskModel, baseModel, true);
    }

    private void renderDynamicEffects(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                      T entity, HeroEntityData data, HeroRendererSpec spec,
                                      ResourceLocation suitBaseTex, ResourceLocation suitLightsTex,
                                      boolean[] visibility, float baseAlpha, float partialTick,
                                      float limbSwing, float limbSwingAmount, float ageInTicks,
                                      Set<String> renderedFrameEffects) {
        M parent = getParentModel();
        renderDynamicEffectsInternal(poseStack, buffer, packedLight, entity, data, spec, suitBaseTex, suitLightsTex,
                visibility, baseAlpha, partialTick, limbSwing, limbSwingAmount, ageInTicks, renderedFrameEffects,
                parent.head, parent.body, parent.rightArm, parent.leftArm, parent.rightLeg, parent.leftLeg,
                overlaySuitModel, maskSuitModel, parent, false);
    }

    private static void renderDynamicEffectsInternal(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                                     LivingEntity entity, HeroEntityData data, HeroRendererSpec spec,
                                                     ResourceLocation suitBaseTex, ResourceLocation suitLightsTex,
                                                     boolean[] visibility, float baseAlpha, float partialTick,
                                                     float limbSwing, float limbSwingAmount, float ageInTicks,
                                                     Set<String> renderedFrameEffects,
                                                     ModelPart headPart, ModelPart bodyPart,
                                                     ModelPart rightArmPart, ModelPart leftArmPart,
                                                     ModelPart rightLegPart, ModelPart leftLegPart,
                                                     HeroSuitModel overlayModel, HeroSuitModel maskModel,
                                                     Object copySource, boolean isPreview) {
        List<JSRendererProxies.EffectSnapshot> queue = spec.renderQueue;
        Set<String> renderedThisPass = new HashSet<>();

        for (JSRendererProxies.EffectSnapshot snap : queue) {
            if (snap.opacity <= 0.01) continue;
            float alpha = (float) Math.max(0.0, Math.min(1.0, snap.opacity * baseAlpha));
            int argb = (Math.round(alpha * 255.0F) << 24) | (snap.colorRgb & 0xFFFFFF);

            if (isNonSlotEffect(snap.type)) {
                String dedupKey = System.identityHashCode(snap.source) + "|" + snap.anchorPart
                        + "|" + snap.offsetX + "|" + snap.offsetY + "|" + snap.offsetZ
                        + "|" + snap.rotX + "|" + snap.rotY + "|" + snap.rotZ
                        + "|" + snap.scaleX + "|" + snap.scaleY + "|" + snap.scaleZ
                        + "|" + snap.modelKey + "|" + snap.baseTexKey + "|" + snap.lightsTexKey;
                if ("fiskheroes:cape".equals(snap.type) || "fiskheroes:ears".equals(snap.type)
                        || "fiskheroes:chest".equals(snap.type) || "fiskheroes:antennae".equals(snap.type)) {
                    dedupKey = String.valueOf(System.identityHashCode(snap.source));
                }
                if (!renderedThisPass.contains(dedupKey) && !renderedFrameEffects.add(dedupKey)) {
                    continue;
                }
                renderedThisPass.add(dedupKey);
            }

            if ("fiskheroes:overlay".equals(snap.type)) {
                copyOverlayFrom(overlayModel, copySource);
                overlayModel.applyVisibility(visibility);
                ResourceLocation baseTex = spec.resolveTextureKey(snap.baseTexKey, entity);
                ResourceLocation lightsTex = spec.resolveTextureKey(snap.lightsTexKey, entity);
                if (baseTex != null) {
                    overlayModel.renderToBuffer(poseStack, buffer.getBuffer(RenderType.entityTranslucent(baseTex)),
                            packedLight, OverlayTexture.NO_OVERLAY, argb);
                }
                if (lightsTex != null) {
                    overlayModel.renderToBuffer(poseStack, buffer.getBuffer(RenderType.eyes(lightsTex)),
                            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
                }
            } else if ("fiskheroes:glowerlay".equals(snap.type)) {
                copyOverlayFrom(overlayModel, copySource);
                overlayModel.applyVisibility(visibility);
                ResourceLocation glowBaseTex = spec.resolveTextureKey(snap.baseTexKey, entity);
                if (glowBaseTex == null) glowBaseTex = suitBaseTex;
                ResourceLocation glowLightsTex = spec.resolveTextureKey(snap.lightsTexKey, entity);
                int glowRgb = snap.colorSet ? (snap.colorRgb & 0xFFFFFF) : 0xFFFFFF;
                int glowArgb = (Math.round(alpha * 255.0F) << 24) | glowRgb;
                if (glowBaseTex != null) {
                    overlayModel.renderToBuffer(poseStack, buffer.getBuffer(RenderType.eyes(glowBaseTex)),
                            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowArgb);
                }
                if (glowLightsTex != null) {
                    overlayModel.renderToBuffer(poseStack, buffer.getBuffer(RenderType.eyes(glowLightsTex)),
                            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowArgb);
                }
                if (!snap.source.includedEffects.isEmpty()) {
                    renderIncludedEffectsGlow(poseStack, buffer, entity, spec, queue, snap.source.includedEffects,
                            glowArgb, partialTick, limbSwing, limbSwingAmount, ageInTicks,
                            headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                }
            } else if ("fiskheroes:arm_overlay".equals(snap.type)) {
                if (isPreview) continue;
                copyOverlayFrom(overlayModel, copySource);
                overlayModel.applyVisibility(visibility);
                boolean doRight = "BOTH".equalsIgnoreCase(snap.side) || !"LEFT".equalsIgnoreCase(snap.side);
                boolean doLeft = "BOTH".equalsIgnoreCase(snap.side) || "LEFT".equalsIgnoreCase(snap.side);
                if (doRight) {
                    HeroFirstPersonHandRenderer.renderArmOverlay(poseStack, buffer, packedLight, entity, spec, snap,
                            rightArmPart, true, overlayModel, argb);
                }
                if (doLeft) {
                    HeroFirstPersonHandRenderer.renderArmOverlay(poseStack, buffer, packedLight, entity, spec, snap,
                            leftArmPart, false, overlayModel, argb);
                }
            } else if ("fiskheroes:shield".equals(snap.type)) {
                ModelPart mp = resolvePart(snap.anchorPart, headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                HeroFirstPersonHandRenderer.renderShieldEffect(poseStack, buffer, packedLight, entity, spec, snap, mp, false, argb);
                if (snap.mirror) {
                    ModelPart opp = resolveOpposite(snap.anchorPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                    HeroFirstPersonHandRenderer.renderShieldEffect(poseStack, buffer, packedLight, entity, spec, snap,
                            opp != null ? opp : mp, true, argb);
                }
            } else if ("fiskheroes:model".equals(snap.type) && snap.modelKey != null) {
                TabulaModel tbl = TabulaModelRegistry.INSTANCE.get(snap.modelKey);
                if (tbl == null) continue;
                ModelPart mp = resolvePart(snap.anchorPart, headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                renderPositionedModel3P(poseStack, buffer, packedLight, entity, spec, snap, mp, false, tbl, argb,
                        partialTick, limbSwing, limbSwingAmount, ageInTicks);
                if (snap.mirror) {
                    ModelPart opp = resolveOpposite(snap.anchorPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                    renderPositionedModel3P(poseStack, buffer, packedLight, entity, spec, snap,
                            opp != null ? opp : mp, true, tbl, argb, partialTick, limbSwing, limbSwingAmount, ageInTicks);
                }
            } else if ("fiskheroes:booster".equals(snap.type)) {
                if (isPreview) continue;
                ModelPart mp = resolvePart(snap.anchorPart, headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                renderBoosterEffect(poseStack, buffer, entity, spec, snap, mp, false, alpha, ageInTicks);
                if (snap.mirror) {
                    ModelPart opp = resolveOpposite(snap.anchorPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                    renderBoosterEffect(poseStack, buffer, entity, spec, snap, opp != null ? opp : mp, true, alpha, ageInTicks);
                }
            } else if ("fiskheroes:metal_heat".equals(snap.type)) {
                if (isPreview || data == null) continue;
                float heat = data.getInterpolatedFloat("fiskheroes:metal_heat", partialTick);
                float heatAlpha = Mth.clamp((float) snap.opacity * baseAlpha, 0.0F, 1.0F);
                // Do NOT multiply heat * snap.opacity (avoid squared dimming); use snap.opacity directly!
                if (heat > 0.01F && heatAlpha > 0.01F) {
                    int heatRgb = snap.colorSet ? (snap.colorRgb & 0xFFFFFF) : 0xFFBFFF;
                    int heatArgb = (Math.round(heatAlpha * 215.0F) << 24) | heatRgb;
                    ResourceLocation heatTex = spec.resolveTextureKey(snap.baseTexKey, entity);
                    if (heatTex == null) heatTex = suitBaseTex;
                    if (heatTex != null) {
                        copyOverlayFrom(overlayModel, copySource);
                        overlayModel.applyVisibility(visibility);
                        overlayModel.renderToBuffer(poseStack, buffer.getBuffer(RenderType.eyes(heatTex)),
                                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, heatArgb);
                    }
                    if (!snap.source.includedEffects.isEmpty()) {
                        renderIncludedEffectsGlow(poseStack, buffer, entity, spec, queue, snap.source.includedEffects,
                                heatArgb, partialTick, limbSwing, limbSwingAmount, ageInTicks,
                                headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                    }
                }
            } else if ("fiskheroes:opening_mask".equals(snap.type)) {
                ResourceLocation maskTex = spec.resolveTextureKey(snap.baseTexKey, entity);
                ResourceLocation maskLights = spec.resolveTextureKey(snap.lightsTexKey, entity);
                if (maskTex == null && maskLights == null) maskTex = suitBaseTex;
                if (maskTex != null || maskLights != null) {
                    float openProgress = Mth.clamp((float) snap.progress, 0.0F, 1.0F);
                    float yOff = 1.0F - Mth.cos(openProgress * (float) (Math.PI * 0.5));
                    float xOff = Mth.sin(openProgress * (float) (Math.PI * 0.5));
                    float s = 1.0F + 0.002F * openProgress;
                    ModelPart anchor = resolvePart(snap.anchorPart, headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                    poseStack.pushPose();
                    anchor.translateAndRotate(poseStack);
                    poseStack.translate(
                            xOff * (float) (snap.offsetX / 16.0),
                            yOff * (float) (snap.offsetY / 16.0),
                            xOff * (float) (snap.offsetZ / 16.0)
                    );
                    if (snap.rotZ != 0.0) poseStack.mulPose(Axis.ZP.rotationDegrees(openProgress * (float) snap.rotZ));
                    if (snap.rotY != 0.0) poseStack.mulPose(Axis.YP.rotationDegrees(openProgress * (float) snap.rotY));
                    if (snap.rotX != 0.0) poseStack.mulPose(Axis.XP.rotationDegrees(openProgress * (float) snap.rotX));
                    poseStack.scale(s, s, s);
                    applyOpeningMaskPart(maskModel, snap.anchorPart);
                    if (maskTex != null) {
                        maskModel.renderToBuffer(poseStack, buffer.getBuffer(RenderType.entityTranslucent(maskTex)),
                                packedLight, OverlayTexture.NO_OVERLAY, argb);
                    }
                    if (maskLights != null) {
                        maskModel.renderToBuffer(poseStack, buffer.getBuffer(RenderType.eyes(maskLights)),
                                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
                    }
                    poseStack.popPose();
                }
            } else if ("fiskheroes:vibration".equals(snap.type)) {
                if (isPreview) continue;
                if (suitBaseTex != null || suitLightsTex != null) {
                    copyOverlayFrom(overlayModel, copySource);
                    overlayModel.applyVisibility(visibility);
                    int vibAlpha = Math.round(Mth.clamp(alpha * 0.28F, 0.05F, 0.45F) * 255.0F);
                    int vibColor = (vibAlpha << 24) | (snap.colorRgb & 0xFFFFFF);
                    for (int i = 0; i < 3; i++) {
                        float phase = ageInTicks * 2.8F + i * 2.1F;
                        float dx = Mth.sin(phase * 1.9F) * 0.055F;
                        float dz = Mth.cos(phase * 2.3F) * 0.045F;
                        poseStack.pushPose();
                        poseStack.translate(dx, 0.0F, dz);
                        if (suitBaseTex != null) {
                            overlayModel.renderToBuffer(poseStack, buffer.getBuffer(RenderType.entityTranslucent(suitBaseTex)),
                                    packedLight, OverlayTexture.NO_OVERLAY, vibColor);
                        }
                        if (suitLightsTex != null) {
                            overlayModel.renderToBuffer(poseStack, buffer.getBuffer(RenderType.eyes(suitLightsTex)),
                                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, vibColor);
                        }
                        poseStack.popPose();
                    }
                }
            } else if ("fiskheroes:ears".equals(snap.type)) {
                ResourceLocation earTex = spec.resolveTextureKey(snap.baseTexKey, entity);
                if (earTex == null) earTex = suitBaseTex;
                if (earTex != null) {
                    ModelPart anchor = resolvePart(snap.anchorPart, headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                    renderEarsEffect(poseStack, buffer, packedLight, anchor, earTex, snap, argb);
                }
            } else if ("fiskheroes:chest".equals(snap.type)) {
                ResourceLocation chestTex = spec.resolveTextureKey(snap.baseTexKey, entity);
                if (chestTex == null) chestTex = suitBaseTex;
                if (chestTex != null) {
                    renderChestEffect(poseStack, buffer, packedLight, bodyPart, chestTex, snap, argb);
                }
            } else if ("fiskheroes:lines".equals(snap.type)) {
                if (isPreview) continue;
                ModelPart mp = resolvePart(snap.anchorPart, headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                renderLinesEffect(poseStack, buffer, snap, mp, false, alpha, ageInTicks);
                if (snap.mirror) {
                    ModelPart opp = resolveOpposite(snap.anchorPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                    renderLinesEffect(poseStack, buffer, snap, opp != null ? opp : mp, true, alpha, ageInTicks);
                }
            } else if ("fiskheroes:antennae".equals(snap.type)) {
                ModelPart anchor = resolvePart(snap.anchorPart, headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                renderAntennaeEffect(poseStack, buffer, packedLight, anchor, suitBaseTex, snap, argb, alpha, ageInTicks);
            } else if ("fiskheroes:cape".equals(snap.type)) {
                ResourceLocation capeTex = spec.resolveTextureKey(snap.baseTexKey, entity);
                if (capeTex == null) capeTex = spec.resolveCapeTexture(entity);
                ResourceLocation capeLights = spec.resolveTextureKey(snap.lightsTexKey, entity);
                if (capeTex != null && isVisibleScale(snap.scaleX, snap.scaleY, snap.scaleZ)) {
                    renderHeroCape(poseStack, buffer, packedLight, entity, data, bodyPart, capeTex, capeLights, ageInTicks,
                            alpha, (float) snap.scaleX, (float) snap.scaleY, (float) snap.scaleZ,
                            (float) (snap.width > 1.0 ? snap.width : 12.0),
                            (float) (snap.length > 1.0 ? snap.length : 24.0),
                            (float) (snap.offsetX / 16.0), (float) (snap.offsetY / 16.0), (float) (snap.offsetZ / 16.0),
                            snap);
                }
            } else if ("fiskheroes:wings".equals(snap.type)) {
                ResourceLocation wingsTex = spec.resolveTextureKey(snap.baseTexKey, entity);
                if (wingsTex == null) wingsTex = spec.resolveWingsTexture(entity);
                ResourceLocation wingsLights = spec.resolveTextureKey(snap.lightsTexKey, entity);
                if ((wingsTex != null || wingsLights != null) && isVisibleScale(snap.scaleX, snap.scaleY, snap.scaleZ)) {
                    ModelPart anchor = resolvePart(snap.anchorPart, headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                    float unfold = (float) Mth.clamp(Math.max(snap.unfold, snap.progress), 0.0, 1.0);
                    float shieldUnfold = (float) Mth.clamp(snap.shieldUnfold, 0.0, 1.0);
                    renderFalconWings(poseStack, buffer, packedLight, anchor, wingsTex, wingsLights,
                            unfold, shieldUnfold, (float) snap.offsetY, alpha, argb,
                            (float) snap.scaleX, (float) snap.scaleY, (float) snap.scaleZ, false);
                }
            } else if ("fiskheroes:wingsuit".equals(snap.type)) {
                ResourceLocation wingsTex = spec.resolveTextureKey(snap.baseTexKey, entity);
                if (wingsTex == null) wingsTex = spec.resolveWingsTexture(entity);
                ResourceLocation wingsLights = spec.resolveTextureKey(snap.lightsTexKey, entity);
                if ((wingsTex != null || wingsLights != null) && isVisibleScale(snap.scaleX, snap.scaleY, snap.scaleZ)) {
                    float unfold = (float) Mth.clamp(Math.max(snap.unfold, snap.progress), 0.0, 1.0);
                    if (unfold <= 0.005F) continue;
                    renderWingsuit(poseStack, buffer, packedLight, bodyPart, rightArmPart, leftArmPart,
                            wingsTex, wingsLights, unfold, alpha,
                            (float) snap.scaleX, (float) snap.scaleY, (float) snap.scaleZ,
                            (float) (snap.offsetX / 16.0), (float) (snap.offsetY / 16.0), (float) (snap.offsetZ / 16.0));
                }
            }
        }
    }

    private static void copyOverlayFrom(HeroSuitModel overlayModel, Object copySource) {
        if (copySource instanceof HumanoidModel<?> hm) {
            overlayModel.copyFrom(hm);
        } else if (copySource instanceof HeroSuitModel sm) {
            copyPartPose(sm.head, overlayModel.head);
            copyPartPose(sm.head, overlayModel.hat);
            copyPartPose(sm.body, overlayModel.body);
            copyPartPose(sm.body, overlayModel.jacket);
            copyPartPose(sm.rightArm, overlayModel.rightArm);
            copyPartPose(sm.rightArm, overlayModel.rightSleeve);
            copyPartPose(sm.leftArm, overlayModel.leftArm);
            copyPartPose(sm.leftArm, overlayModel.leftSleeve);
            copyPartPose(sm.rightLeg, overlayModel.rightLeg);
            copyPartPose(sm.rightLeg, overlayModel.rightPants);
            copyPartPose(sm.leftLeg, overlayModel.leftLeg);
            copyPartPose(sm.leftLeg, overlayModel.leftPants);
        }
    }

    private static void copyPartPose(ModelPart src, ModelPart dst) {
        dst.x = src.x;
        dst.y = src.y;
        dst.z = src.z;
        dst.xRot = src.xRot;
        dst.yRot = src.yRot;
        dst.zRot = src.zRot;
        dst.xScale = src.xScale;
        dst.yScale = src.yScale;
        dst.zScale = src.zScale;
    }

    private static void applyOpeningMaskPart(HeroSuitModel maskModel, String anchorPart) {
        boolean[] vis = new boolean[7];
        String part = anchorPart != null ? anchorPart : "head";
        switch (part) {
            case "body" -> {
                resetLocalPart(maskModel.body);
                resetLocalPart(maskModel.jacket);
                vis[HeroRendererSpec.PART_BODY] = true;
            }
            case "rightArm" -> {
                resetLocalPart(maskModel.rightArm);
                resetLocalPart(maskModel.rightSleeve);
                vis[HeroRendererSpec.PART_RIGHT_ARM] = true;
            }
            case "leftArm" -> {
                resetLocalPart(maskModel.leftArm);
                resetLocalPart(maskModel.leftSleeve);
                vis[HeroRendererSpec.PART_LEFT_ARM] = true;
            }
            case "rightLeg" -> {
                resetLocalPart(maskModel.rightLeg);
                resetLocalPart(maskModel.rightPants);
                vis[HeroRendererSpec.PART_RIGHT_LEG] = true;
            }
            case "leftLeg" -> {
                resetLocalPart(maskModel.leftLeg);
                resetLocalPart(maskModel.leftPants);
                vis[HeroRendererSpec.PART_LEFT_LEG] = true;
            }
            default -> {
                resetLocalPart(maskModel.head);
                resetLocalPart(maskModel.hat);
                vis[HeroRendererSpec.PART_HEAD] = true;
                vis[HeroRendererSpec.PART_HEADWEAR] = true;
            }
        }
        maskModel.applyVisibility(vis);
    }

    private static void resetLocalPart(ModelPart p) {
        p.setPos(0.0F, 0.0F, 0.0F);
        p.setRotation(0.0F, 0.0F, 0.0F);
        p.xScale = 1.0F;
        p.yScale = 1.0F;
        p.zScale = 1.0F;
    }

    private static void renderIncludedEffectsGlow(PoseStack poseStack, MultiBufferSource buffer,
                                                  LivingEntity entity, HeroRendererSpec spec,
                                                  List<JSRendererProxies.EffectSnapshot> queue,
                                                  List<JSRendererProxies.JSEffect> included,
                                                  int glowArgb, float partialTick, float limbSwing,
                                                  float limbSwingAmount, float ageInTicks,
                                                  ModelPart headPart, ModelPart bodyPart,
                                                  ModelPart rightArmPart, ModelPart leftArmPart,
                                                  ModelPart rightLegPart, ModelPart leftLegPart) {
        for (JSRendererProxies.EffectSnapshot inc : queue) {
            if (!included.contains(inc.source)) continue;
            if ("fiskheroes:shield".equals(inc.type)) {
                ModelPart mp = resolvePart(inc.anchorPart, headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                HeroFirstPersonHandRenderer.renderShieldEffectGlow(poseStack, buffer, entity, spec, inc, mp, false, glowArgb);
                if (inc.mirror) {
                    ModelPart opp = resolveOpposite(inc.anchorPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                    HeroFirstPersonHandRenderer.renderShieldEffectGlow(poseStack, buffer, entity, spec, inc,
                            opp != null ? opp : mp, true, glowArgb);
                }
            } else if ("fiskheroes:model".equals(inc.type) && inc.modelKey != null) {
                TabulaModel tbl = TabulaModelRegistry.INSTANCE.get(inc.modelKey);
                if (tbl != null) {
                    ModelPart mp = resolvePart(inc.anchorPart, headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                    renderPositionedModel3PGlow(poseStack, buffer, entity, spec, inc, mp, false, tbl, glowArgb,
                            partialTick, limbSwing, limbSwingAmount, ageInTicks);
                    if (inc.mirror) {
                        ModelPart opp = resolveOpposite(inc.anchorPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                        renderPositionedModel3PGlow(poseStack, buffer, entity, spec, inc,
                                opp != null ? opp : mp, true, tbl, glowArgb, partialTick, limbSwing, limbSwingAmount, ageInTicks);
                    }
                }
            } else if ("fiskheroes:wings".equals(inc.type)) {
                ResourceLocation wTex = spec.resolveTextureKey(inc.baseTexKey, entity);
                if (wTex == null) wTex = spec.resolveWingsTexture(entity);
                if (wTex != null && isVisibleScale(inc.scaleX, inc.scaleY, inc.scaleZ)) {
                    ModelPart mp = resolvePart(inc.anchorPart, headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                    float unfold = (float) Mth.clamp(Math.max(inc.unfold, inc.progress), 0.0, 1.0);
                    float shieldUnfold = (float) Mth.clamp(inc.shieldUnfold, 0.0, 1.0);
                    renderFalconWings(poseStack, buffer, LightTexture.FULL_BRIGHT, mp, wTex, null,
                            unfold, shieldUnfold, (float) inc.offsetY, ((glowArgb >>> 24) & 0xFF) / 255.0F, glowArgb,
                            (float) inc.scaleX, (float) inc.scaleY, (float) inc.scaleZ, true);
                }
            }
        }
    }

    private static boolean isNonSlotEffect(String type) {
        return "fiskheroes:cape".equals(type)
                || "fiskheroes:shield".equals(type)
                || "fiskheroes:model".equals(type)
                || "fiskheroes:booster".equals(type)
                || "fiskheroes:lines".equals(type)
                || "fiskheroes:ears".equals(type)
                || "fiskheroes:chest".equals(type)
                || "fiskheroes:antennae".equals(type)
                || "fiskheroes:wings".equals(type)
                || "fiskheroes:wingsuit".equals(type);
    }

    public static boolean isVisibleScale(double sx, double sy, double sz) {
        return Math.abs(sx) > 1e-4 && Math.abs(sy) > 1e-4 && Math.abs(sz) > 1e-4;
    }

    public static void applyRotation(PoseStack poseStack, JSRendererProxies.EffectSnapshot snap, float mr) {
        if ("ZYX".equalsIgnoreCase(snap.rotationOrder)) {
            if (snap.rotZ != 0.0) poseStack.mulPose(Axis.ZP.rotationDegrees((float) snap.rotZ * mr));
            if (snap.rotY != 0.0) poseStack.mulPose(Axis.YP.rotationDegrees((float) snap.rotY * mr));
            if (snap.rotX != 0.0) poseStack.mulPose(Axis.XP.rotationDegrees((float) snap.rotX));
        } else {
            if (snap.rotX != 0.0) poseStack.mulPose(Axis.XP.rotationDegrees((float) snap.rotX));
            if (snap.rotY != 0.0) poseStack.mulPose(Axis.YP.rotationDegrees((float) snap.rotY * mr));
            if (snap.rotZ != 0.0) poseStack.mulPose(Axis.ZP.rotationDegrees((float) snap.rotZ * mr));
        }
    }

    public static void applyPositionAndRotation(PoseStack poseStack, JSRendererProxies.EffectSnapshot snap, boolean mirrored) {
        float mx = mirrored ? 1.0F : -1.0F;
        float mr = mirrored ? -1.0F : 1.0F;
        if (snap.anchorHasOffset) {
            poseStack.translate(
                    (float) (snap.anchorOffsetX / 16.0) * mx,
                    (float) (snap.anchorOffsetY / 16.0),
                    (float) (snap.anchorOffsetZ / 16.0)
            );
        }
        poseStack.translate(
                (float) (snap.offsetX / 16.0) * mx,
                (float) (snap.offsetY / 16.0),
                (float) (snap.offsetZ / 16.0)
        );
        applyRotation(poseStack, snap, mr);
        if (mirrored) {
            if (snap.generateMirror) {
                poseStack.scale(-1.0F, 1.0F, 1.0F);
            } else {
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            }
        }
    }

    public static void applyModelAnimation(TabulaModel tbl, JSRendererProxies.JSResource modelRes,
                                           LivingEntity entity, float ageInTicks) {
        applyModelAnimation(tbl, modelRes, entity, JSEntity.getRenderPartialTick(), 0.0F, 0.0F, ageInTicks, null);
    }

    public static void applyModelAnimation(TabulaModel tbl, JSRendererProxies.JSResource modelRes,
                                           LivingEntity entity, float partialTick, float limbSwing,
                                           float limbSwingAmount, float ageInTicks, PoseStack poseStack) {
        if (tbl == null || modelRes == null) return;
        tbl.resetPose();
        JSEntity jsEnt = entity != null ? JSEntity.wrap(entity) : null;

        if (modelRes.boundAnimations != null && !modelRes.boundAnimations.isEmpty()) {
            for (JSRendererProxies.JSResource animRes : modelRes.boundAnimations) {
                if (animRes == null || animRes.key == null || animRes.key.isEmpty()) continue;
                if (animRes.conditionFunc != null && jsEnt != null) {
                    try {
                        Object cond = animRes.conditionFunc.call(null, jsEnt);
                        if (cond == null) continue;
                        if (cond instanceof Boolean b && !b) continue;
                        if (cond instanceof Number n && (n.doubleValue() == 0.0 || Double.isNaN(n.doubleValue()))) continue;
                    } catch (Throwable ignored) {
                        continue;
                    }
                }
                JSRendererProxies.AnimationData animData = new JSRendererProxies.AnimationData();
                JSObject dataFn = animRes.dataFunc != null ? animRes.dataFunc : modelRes.dataFunc;
                if (dataFn != null && jsEnt != null) {
                    try {
                        dataFn.call(null, jsEnt, animData);
                    } catch (Throwable ignored) {}
                }
                tbl.applyFskAnimation(animRes.key, animData, entity, partialTick, limbSwing, limbSwingAmount, poseStack);
            }
            return;
        }

        if (modelRes.eventAnimKeys.isEmpty()) return;
        JSRendererProxies.AnimationData animData = new JSRendererProxies.AnimationData();
        JSObject dataFn = (modelRes.boundAnimation != null && modelRes.boundAnimation.dataFunc != null)
                ? modelRes.boundAnimation.dataFunc
                : modelRes.dataFunc;
        if (dataFn != null && jsEnt != null) {
            try {
                dataFn.call(null, jsEnt, animData);
            } catch (Throwable ignored) {}
        }
        for (String animKey : modelRes.eventAnimKeys) {
            if (animKey != null && !animKey.isEmpty()) {
                tbl.applyFskAnimation(animKey, animData, entity, partialTick, limbSwing, limbSwingAmount, poseStack);
            }
        }
    }

    private static void renderPositionedModel3P(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                                LivingEntity entity, HeroRendererSpec spec,
                                                JSRendererProxies.EffectSnapshot snap, ModelPart anchorPart,
                                                boolean mirrored, TabulaModel tbl, int argb,
                                                float partialTick, float limbSwing, float limbSwingAmount,
                                                float ageInTicks) {
        if (!isVisibleScale(snap.scaleX, snap.scaleY, snap.scaleZ)) return;
        ResourceLocation baseTex = spec.resolveTextureKey(snap.baseTexKey, entity);
        ResourceLocation lightsTex = spec.resolveTextureKey(snap.lightsTexKey, entity);
        if (baseTex == null && lightsTex == null) return;
        poseStack.pushPose();
        anchorPart.translateAndRotate(poseStack);
        applyPositionAndRotation(poseStack, snap, mirrored);
        if (snap.scaleX != 1.0 || snap.scaleY != 1.0 || snap.scaleZ != 1.0) {
            poseStack.scale((float) snap.scaleX, (float) snap.scaleY, (float) snap.scaleZ);
        }
        applyModelAnimation(tbl, snap.modelResource, entity, partialTick, limbSwing, limbSwingAmount, ageInTicks, poseStack);
        if (baseTex != null) {
            tbl.render(poseStack, buffer.getBuffer(RenderType.entityTranslucent(baseTex)),
                    packedLight, OverlayTexture.NO_OVERLAY, argb);
        }
        if (lightsTex != null) {
            tbl.render(poseStack, buffer.getBuffer(RenderType.eyes(lightsTex)),
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
        }
        poseStack.popPose();
    }

    private static void renderPositionedModel3PGlow(PoseStack poseStack, MultiBufferSource buffer,
                                                    LivingEntity entity, HeroRendererSpec spec,
                                                    JSRendererProxies.EffectSnapshot snap, ModelPart anchorPart,
                                                    boolean mirrored, TabulaModel tbl, int glowArgb,
                                                    float partialTick, float limbSwing, float limbSwingAmount,
                                                    float ageInTicks) {
        if (!isVisibleScale(snap.scaleX, snap.scaleY, snap.scaleZ)) return;
        ResourceLocation baseTex = spec.resolveTextureKey(snap.baseTexKey, entity);
        if (baseTex == null) return;
        poseStack.pushPose();
        anchorPart.translateAndRotate(poseStack);
        applyPositionAndRotation(poseStack, snap, mirrored);
        if (snap.scaleX != 1.0 || snap.scaleY != 1.0 || snap.scaleZ != 1.0) {
            poseStack.scale((float) snap.scaleX, (float) snap.scaleY, (float) snap.scaleZ);
        }
        applyModelAnimation(tbl, snap.modelResource, entity, partialTick, limbSwing, limbSwingAmount, ageInTicks, poseStack);
        tbl.render(poseStack, buffer.getBuffer(RenderType.eyes(baseTex)),
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowArgb);
        poseStack.popPose();
    }

    public static void renderBoosterEffect(PoseStack poseStack, MultiBufferSource buffer,
                                           JSRendererProxies.JSEffect eff, ModelPart anchorPart,
                                           boolean mirrored, float alpha, float ageInTicks) {
        renderBoosterEffect(poseStack, buffer, null, null, new JSRendererProxies.EffectSnapshot(eff),
                anchorPart, mirrored, alpha, ageInTicks);
    }

    public static void renderBoosterEffect(PoseStack poseStack, MultiBufferSource buffer,
                                           JSRendererProxies.EffectSnapshot snap, ModelPart anchorPart,
                                           boolean mirrored, float alpha, float ageInTicks) {
        renderBoosterEffect(poseStack, buffer, null, null, snap, anchorPart, mirrored, alpha, ageInTicks);
    }

    public static void renderBoosterEffect(PoseStack poseStack, MultiBufferSource buffer,
                                           LivingEntity entity, HeroRendererSpec spec,
                                           JSRendererProxies.EffectSnapshot snap, ModelPart anchorPart,
                                           boolean mirrored, float alpha, float ageInTicks) {
        // KEEP r32 safety: hide inactive thrusters when progress <= 0.01F
        if (snap.progress <= 0.01F || alpha <= 0.01F || !isVisibleScale(snap.scaleX, snap.scaleY, snap.scaleZ)) return;
        float progress = (float) Mth.clamp(snap.progress, 0.0, 1.5);
        float boostStretch = 1.0F + Math.max(0.0F, (float) snap.speedScale);

        int rgb = snap.colorSet ? snap.colorRgb : 0xFFAA44;
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int outerA = Math.round(Mth.clamp(alpha * 0.72F * Math.min(1.0F, progress), 0.05F, 1.0F) * 255.0F);
        int coreA = Math.round(Mth.clamp(alpha * 0.95F * Math.min(1.0F, progress), 0.1F, 1.0F) * 255.0F);

        float flicker = 0.88F + 0.18F * Mth.sin(ageInTicks * (1.8F + (float) snap.flutter * 0.8F));
        float radius = (float) Math.max(0.015, snap.sizeX / 32.0) * progress;
        float length = (float) Math.max(0.03, snap.sizeY / 16.0) * progress * boostStretch * flicker;

        poseStack.pushPose();
        anchorPart.translateAndRotate(poseStack);
        applyPositionAndRotation(poseStack, snap, mirrored);
        if (snap.scaleX != 1.0 || snap.scaleY != 1.0 || snap.scaleZ != 1.0) {
            poseStack.scale((float) snap.scaleX, (float) snap.scaleY, (float) snap.scaleZ);
        }

        ResourceLocation iconTex = (spec != null && snap.iconKey != null && !snap.iconKey.isEmpty())
                ? spec.resolveTextureKey(snap.iconKey, entity)
                : null;
        if (iconTex != null) {
            VertexConsumer vc = buffer.getBuffer(RenderType.eyes(iconTex));
            PoseStack.Pose pose = poseStack.last();
            int a = Math.round(Mth.clamp(alpha * Math.min(1.0F, progress), 0.05F, 1.0F) * 255.0F);
            // Crossed textured flame planes
            vc.addVertex(pose, -radius, 0.0F, 0.0F).setColor(r, g, b, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, radius, 0.0F, 0.0F).setColor(r, g, b, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, radius * 0.65F, length, 0.0F).setColor(r, g, b, a).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, -radius * 0.65F, length, 0.0F).setColor(r, g, b, a).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, 1);

            vc.addVertex(pose, 0.0F, 0.0F, -radius).setColor(r, g, b, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 1, 0, 0);
            vc.addVertex(pose, 0.0F, 0.0F, radius).setColor(r, g, b, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 1, 0, 0);
            vc.addVertex(pose, 0.0F, length, radius * 0.65F).setColor(r, g, b, a).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 1, 0, 0);
            vc.addVertex(pose, 0.0F, length, -radius * 0.65F).setColor(r, g, b, a).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 1, 0, 0);
        } else {
            VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
            PoseStack.Pose pose = poseStack.last();
            drawFlameCone(vc, pose, radius, length, r, g, b, outerA);
            drawFlameCone(vc, pose, radius * 0.52F, length * 0.72F, 255, 250, 225, coreA);
        }
        poseStack.popPose();
    }

    private static void drawFlameCone(VertexConsumer vc, PoseStack.Pose pose,
                                      float radius, float length, int r, int g, int b, int a) {
        int segs = 6;
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
            float x0 = Mth.cos(a0) * radius;
            float z0 = Mth.sin(a0) * radius;
            float x1 = Mth.cos(a1) * radius;
            float z1 = Mth.sin(a1) * radius;
            vc.addVertex(pose, x0, 0.0F, z0).setColor(r, g, b, a);
            vc.addVertex(pose, x1, 0.0F, z1).setColor(r, g, b, a);
            vc.addVertex(pose, 0.0F, length, 0.0F).setColor(r, g, b, 0);
            vc.addVertex(pose, 0.0F, length, 0.0F).setColor(r, g, b, 0);
        }
    }

    public static void renderLinesEffect(PoseStack poseStack, MultiBufferSource buffer,
                                         JSRendererProxies.JSEffect eff, ModelPart anchorPart,
                                         float alpha, float ageInTicks) {
        renderLinesEffect(poseStack, buffer, new JSRendererProxies.EffectSnapshot(eff),
                anchorPart, false, alpha, ageInTicks);
    }

    public static void renderLinesEffect(PoseStack poseStack, MultiBufferSource buffer,
                                         JSRendererProxies.EffectSnapshot snap, ModelPart anchorPart,
                                         boolean mirrored, float alpha, float ageInTicks) {
        // KEEP r32 safety: hide inactive energy lines when progress <= 0.01F
        if (snap.progress <= 0.01F || alpha <= 0.01F || !isVisibleScale(snap.scaleX, snap.scaleY, snap.scaleZ)) return;
        float prog = (float) Mth.clamp(snap.progress, 0.0, 1.0);
        int rgb = snap.colorSet ? snap.colorRgb : 0xFF9933;
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Math.round(Mth.clamp(alpha * prog * (float) snap.alpha, 0.05F, 1.0F) * 255.0F);
        float thick = (float) Math.max(0.012, snap.thickness * 0.018) * prog;

        poseStack.pushPose();
        anchorPart.translateAndRotate(poseStack);
        applyPositionAndRotation(poseStack, snap, mirrored);
        poseStack.scale((float) snap.scaleX * prog, (float) snap.scaleY * prog, (float) snap.scaleZ * prog);

        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        PoseStack.Pose pose = poseStack.last();

        if (snap.shapeResource != null && !snap.shapeResource.lineEntries.isEmpty()) {
            for (double[] line : snap.shapeResource.lineEntries) {
                float x0 = (float) (line[0] / 16.0), y0 = (float) (line[1] / 16.0), z0 = (float) (line[2] / 16.0);
                float x1 = (float) (line[3] / 16.0), y1 = (float) (line[4] / 16.0), z1 = (float) (line[5] / 16.0);
                float hw = (float) Math.max(0.008, line[6] * 0.012);
                emitSimpleLineQuad(vc, pose, x0, y0, z0, x1, y1, z1, hw, r, g, b, a);
            }
        } else {
            ShapeData loadedShape = snap.shapeKey != null ? loadShapeSegments(snap.shapeKey) : null;
            if (loadedShape != null && !loadedShape.segments().isEmpty()) {
                if (loadedShape.isCircular()) {
                    float spin = ageInTicks * 0.04F;
                    poseStack.mulPose(Axis.ZP.rotation(spin));
                    pose = poseStack.last();
                }
                float hw = (float) Math.max(0.004, thick * 0.25F);
                for (double[] seg : loadedShape.segments()) {
                    emitSimpleLineQuad(vc, pose,
                            (float) seg[0], (float) seg[1], (float) seg[2],
                            (float) seg[3], (float) seg[4], (float) seg[5],
                            hw, r, g, b, a);
                }
            } else {
                float rad = 0.24F * (float) Math.max(0.4, snap.size);
                float spin = ageInTicks * 0.12F;
                int segs = 12;
                for (int i = 0; i < segs; i++) {
                    float a0 = spin + (float) (i * Math.PI * 2.0 / segs);
                    float a1 = spin + (float) ((i + 1) * Math.PI * 2.0 / segs);
                    emitSimpleLineQuad(vc, pose,
                            Mth.cos(a0) * rad, Mth.sin(a0) * rad, -0.02F,
                            Mth.cos(a1) * rad, Mth.sin(a1) * rad, -0.02F,
                            thick, r, g, b, a);
                }
            }
        }
        poseStack.popPose();
    }

    private static ShapeData loadShapeSegments(String rawKey) {
        if (rawKey == null || rawKey.isEmpty()) return new ShapeData(List.of(), false);
        return SHAPE_CACHE.computeIfAbsent(rawKey.toLowerCase(Locale.ROOT), key -> {
            List<double[]> segs = new ArrayList<>();
            boolean isCircular = false;
            try {
                int colon = key.indexOf(':');
                String domain = colon > 0 ? key.substring(0, colon) : "fiskheroes";
                String p = colon > 0 ? key.substring(colon + 1) : key;
                if (p.endsWith(".json")) p = p.substring(0, p.length() - 5);
                String json = HeroPackResourceIndex.INSTANCE.readString(domain, "models/shapes/" + p + ".json");
                if (json == null) json = HeroPackResourceIndex.INSTANCE.readString("fiskheroes", "models/shapes/" + p + ".json");
                if (json == null) return new ShapeData(List.of(), false);
                JsonObject obj = JsonParser.parseString(HeroPackResourceIndex.stripBom(json)).getAsJsonObject();
                String fmt = obj.has("dataFormat") && obj.get("dataFormat").isJsonPrimitive()
                        ? obj.get("dataFormat").getAsString().toUpperCase(Locale.ROOT) : "LINES";
                isCircular = "CIRCLES".equals(fmt);
                if (!obj.has("shapes") || !obj.get("shapes").isJsonArray()) return new ShapeData(List.of(), isCircular);
                JsonArray shapes = obj.getAsJsonArray("shapes");
                for (JsonElement se : shapes) {
                    JsonArray dataArr = null;
                    double rotZDeg = 0.0;
                    if (se.isJsonArray()) {
                        dataArr = se.getAsJsonArray();
                    } else if (se.isJsonObject()) {
                        JsonObject so = se.getAsJsonObject();
                        if (so.has("data") && so.get("data").isJsonArray()) {
                            dataArr = so.getAsJsonArray("data");
                        }
                        if (so.has("rotation") && so.get("rotation").isJsonArray()) {
                            JsonArray ra = so.getAsJsonArray("rotation");
                            if (ra.size() >= 2) rotZDeg = ra.get(1).getAsDouble();
                        }
                    }
                    if (dataArr == null) continue;
                    if (isCircular && dataArr.size() >= 2) {
                        int sides = Math.max(3, Math.min(48, dataArr.get(0).getAsInt()));
                        double radius = dataArr.get(1).getAsDouble() * 0.0625;
                        double rotRad = Math.toRadians(rotZDeg);
                        for (int i = 0; i < sides; i++) {
                            double a0 = rotRad + i * Math.PI * 2.0 / sides;
                            double a1 = rotRad + (i + 1) * Math.PI * 2.0 / sides;
                            segs.add(new double[]{
                                    Math.cos(a0) * radius, Math.sin(a0) * radius, 0.0,
                                    Math.cos(a1) * radius, Math.sin(a1) * radius, 0.0
                            });
                        }
                    } else if (!isCircular && dataArr.size() >= 6) {
                        for (int i = 0; i + 5 < dataArr.size(); i += 3) {
                            double x0 = dataArr.get(i).getAsDouble() * 0.0625;
                            double y0 = dataArr.get(i + 1).getAsDouble() * 0.0625;
                            double z0 = dataArr.get(i + 2).getAsDouble() * 0.0625;
                            double x1 = dataArr.get(i + 3).getAsDouble() * 0.0625;
                            double y1 = dataArr.get(i + 4).getAsDouble() * 0.0625;
                            double z1 = dataArr.get(i + 5).getAsDouble() * 0.0625;
                            segs.add(new double[]{x0, y0, z0, x1, y1, z1});
                        }
                    }
                }
            } catch (Throwable ignored) {}
            return new ShapeData(segs, isCircular);
        });
    }

    private static void emitSimpleLineQuad(VertexConsumer vc, PoseStack.Pose pose,
                                           float x0, float y0, float z0,
                                           float x1, float y1, float z1,
                                           float hw, int r, int g, int b, int a) {
        vc.addVertex(pose, x0 - hw, y0, z0).setColor(r, g, b, a);
        vc.addVertex(pose, x0 + hw, y0, z0).setColor(r, g, b, a);
        vc.addVertex(pose, x1 + hw, y1, z1).setColor(r, g, b, a);
        vc.addVertex(pose, x1 - hw, y1, z1).setColor(r, g, b, a);
    }

    private static void renderEarsEffect(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                         ModelPart anchor, ResourceLocation earTex,
                                         JSRendererProxies.EffectSnapshot snap, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        float inset = (float) snap.inset;
        float angle = (float) snap.angle;
        poseStack.pushPose();
        anchor.translateAndRotate(poseStack);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(earTex));

        // Right ear
        poseStack.pushPose();
        poseStack.translate(-0.251F + inset, -0.5F, -0.25F);
        if (angle != 0.0F) poseStack.mulPose(Axis.YP.rotationDegrees(-angle));
        PoseStack.Pose rPose = poseStack.last();
        vc.addVertex(rPose, 0.0F, 0.0F, 0.5F).setColor(r, g, b, a).setUv(24.0F / 64.0F, 0.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(rPose, -1, 0, 0);
        vc.addVertex(rPose, 0.0F, 0.5F, 0.5F).setColor(r, g, b, a).setUv(24.0F / 64.0F, 8.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(rPose, -1, 0, 0);
        vc.addVertex(rPose, 0.0F, 0.5F, 0.0F).setColor(r, g, b, a).setUv(32.0F / 64.0F, 8.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(rPose, -1, 0, 0);
        vc.addVertex(rPose, 0.0F, 0.0F, 0.0F).setColor(r, g, b, a).setUv(32.0F / 64.0F, 0.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(rPose, -1, 0, 0);
        poseStack.popPose();

        // Left ear
        poseStack.pushPose();
        poseStack.translate(0.251F - inset, -0.5F, -0.25F);
        if (angle != 0.0F) poseStack.mulPose(Axis.YP.rotationDegrees(angle));
        PoseStack.Pose lPose = poseStack.last();
        vc.addVertex(lPose, 0.0F, 0.5F, 0.0F).setColor(r, g, b, a).setUv(32.0F / 64.0F, 8.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(lPose, 1, 0, 0);
        vc.addVertex(lPose, 0.0F, 0.5F, 0.5F).setColor(r, g, b, a).setUv(40.0F / 64.0F, 8.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(lPose, 1, 0, 0);
        vc.addVertex(lPose, 0.0F, 0.0F, 0.5F).setColor(r, g, b, a).setUv(40.0F / 64.0F, 0.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(lPose, 1, 0, 0);
        vc.addVertex(lPose, 0.0F, 0.0F, 0.0F).setColor(r, g, b, a).setUv(32.0F / 64.0F, 0.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(lPose, 1, 0, 0);
        poseStack.popPose();

        poseStack.popPose();
    }

    private static void renderChestEffect(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                          ModelPart bodyPart, ResourceLocation chestTex,
                                          JSRendererProxies.EffectSnapshot snap, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        float extrude = (float) Math.max(0.025, Math.min(0.18, snap.extrude * 0.055));
        float yOff = (float) (snap.offsetY / 16.0);
        poseStack.pushPose();
        bodyPart.translateAndRotate(poseStack);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(chestTex));
        PoseStack.Pose pose = poseStack.last();
        float x = 0.245F;
        float y0 = 0.04F + yOff;
        float y1 = 0.34F + yOff;
        float zFront = -0.135F - extrude;
        float zBack = -0.125F;
        vc.addVertex(pose, -x, y0, zFront).setColor(r, g, b, a).setUv(20.0F / 64.0F, 20.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x, y0, zFront).setColor(r, g, b, a).setUv(28.0F / 64.0F, 20.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x, y1, zFront).setColor(r, g, b, a).setUv(28.0F / 64.0F, 26.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, -x, y1, zFront).setColor(r, g, b, a).setUv(20.0F / 64.0F, 26.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, -x, y1, zFront).setColor(r, g, b, a).setUv(20.0F / 64.0F, 26.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x, y1, zFront).setColor(r, g, b, a).setUv(28.0F / 64.0F, 26.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x, y1, zBack).setColor(r, g, b, a).setUv(28.0F / 64.0F, 27.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, -x, y1, zBack).setColor(r, g, b, a).setUv(20.0F / 64.0F, 27.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 1, 0);
        poseStack.popPose();
    }

    private static void renderAntennaeEffect(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                             ModelPart anchor, ResourceLocation suitTex,
                                             JSRendererProxies.EffectSnapshot snap,
                                             int argb, float alpha, float ageInTicks) {
        int segs = Math.max(1, Math.min(16, snap.segments));
        float angleDeg = (float) (snap.angle != 0.0 ? snap.angle : 30.0);
        float segAngleRad = (float) Math.toRadians(angleDeg / segs);
        float segLen = (8.0F / segs) / 16.0F;

        poseStack.pushPose();
        anchor.translateAndRotate(poseStack);
        if (suitTex != null) {
            int a = (argb >>> 24) & 0xFF;
            int r = (argb >>> 16) & 0xFF;
            int g = (argb >>> 8) & 0xFF;
            int b = argb & 0xFF;
            // Fixed: convert pixel offset to blocks (fixes antennae floating 2 blocks in front of head!)
            poseStack.translate(-0.25F, -0.5F, -(float) (snap.offset / 16.0));
            VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(suitTex));
            float u0 = 56.0F / 64.0F;
            float u1 = 64.0F / 64.0F;
            float vStep = (8.0F / segs) / 64.0F;
            for (int i = 0; i < segs; i++) {
                poseStack.mulPose(Axis.XP.rotation(segAngleRad));
                float vBot = (8.0F - (8.0F / segs) * i) / 64.0F;
                float vTop = vBot - vStep;
                PoseStack.Pose pose = poseStack.last();
                vc.addVertex(pose, 0.5F, -segLen, 0.0F).setColor(r, g, b, a).setUv(u0, vTop).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, -1);
                vc.addVertex(pose, 0.5F, 0.0F, 0.0F).setColor(r, g, b, a).setUv(u0, vBot).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, -1);
                vc.addVertex(pose, 0.0F, 0.0F, 0.0F).setColor(r, g, b, a).setUv(u1, vBot).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, -1);
                vc.addVertex(pose, 0.0F, -segLen, 0.0F).setColor(r, g, b, a).setUv(u1, vTop).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, -1);
                poseStack.translate(0.0F, -segLen, 0.0F);
            }
        } else {
            int rgb = snap.colorSet ? snap.colorRgb : 0x2B72D6;
            int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
            int a = Math.round(Mth.clamp(alpha, 0.05F, 1.0F) * 255.0F);
            float sway = Mth.sin(ageInTicks * 0.22F) * 0.03F;
            float spreadX = (float) Math.max(0.06, snap.offset / 16.0);
            VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
            PoseStack.Pose pose = poseStack.last();
            for (int side : new int[]{-1, 1}) {
                float px = side * spreadX;
                float py = -0.50F;
                float pz = -0.10F;
                for (int i = 1; i <= segs; i++) {
                    float t = (float) i / segs;
                    float nx = side * (spreadX + t * 0.16F) + sway * t;
                    float ny = -0.50F - t * 0.26F + (t * t) * 0.08F;
                    float nz = -0.10F - t * 0.28F;
                    emitSimpleLineQuad(vc, pose, px, py, pz, nx, ny, nz, 0.018F * (1.0F - t * 0.45F), r, g, b, a);
                    px = nx;
                    py = ny;
                    pz = nz;
                }
            }
        }
        poseStack.popPose();
    }

    private void renderEquippedItems(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                     T entity, HeroIteration iter, HeroRendererSpec spec) {
        ItemStack[] weapons = HeroTracker.getEquippedWeapons(entity, iter.hero);
        if (weapons == null || weapons.length == 0) return;
        List<JSRendererProxies.JSProperty> equippedProps = spec.getPropertiesByType("fiskheroes:equipped_item");
        if (equippedProps.isEmpty()) return;

        for (int wi = 0; wi < weapons.length; wi++) {
            ItemStack weapon = weapons[wi];
            if (weapon == null || weapon.isEmpty()) continue;

            // 1. Prefer explicit prop.slotIndex == wi match (fixes 24 weapon-holster suits!)
            Object entryObj = null;
            JSRendererProxies.JSProperty matchedProp = null;
            for (JSRendererProxies.JSProperty prop : equippedProps) {
                if (prop.slotIndex == wi && !prop.items.isEmpty()) {
                    entryObj = prop.items.get(0);
                    matchedProp = prop;
                    break;
                }
            }
            // 2. Fall back to sequential slot scan for multi-item props with default slotIndex == 0
            if (matchedProp == null) {
                int idxCursor = wi;
                for (JSRendererProxies.JSProperty prop : equippedProps) {
                    if (prop.slotIndex > 0) continue;
                    if (idxCursor < prop.items.size()) {
                        entryObj = prop.items.get(idxCursor);
                        matchedProp = prop;
                        break;
                    }
                    idxCursor -= prop.items.size();
                }
            }
            if (entryObj == null || matchedProp == null) continue;

            String anchorName = "body";
            float scale = 1.0F;
            float ox = 0.0F, oy = 0.0F, oz = 0.0F;
            float rx = 0.0F, ry = 0.0F, rz = 0.0F;
            Object aVal = getScriptField(entryObj, "anchor");
            if (aVal != null) anchorName = String.valueOf(aVal);
            Object sVal = getScriptField(entryObj, "scale");
            if (sVal instanceof Number n) scale = n.floatValue();
            double[] off = readVec3(getScriptField(entryObj, "offset"));
            if (off != null) { ox = (float) off[0]; oy = (float) off[1]; oz = (float) off[2]; }
            double[] rot = readVec3(getScriptField(entryObj, "rotation"));
            if (rot != null) { rx = (float) rot[0]; ry = (float) rot[1]; rz = (float) rot[2]; }

            String itemPath = BuiltInRegistries.ITEM.getKey(weapon.getItem()).getPath().toUpperCase(Locale.ROOT);
            for (Map.Entry<String, double[]> typeOff : matchedProp.offsetsByType.entrySet()) {
                if (itemPath.contains(typeOff.getKey())) {
                    ox += (float) typeOff.getValue()[0];
                    oy += (float) typeOff.getValue()[1];
                    oz += (float) typeOff.getValue()[2];
                    break;
                }
            }

            poseStack.pushPose();
            try {
                resolveAnchorPart(anchorName).translateAndRotate(poseStack);
                poseStack.translate(ox / 16.0F, oy / 16.0F, oz / 16.0F);
                if (rx != 0.0F) poseStack.mulPose(Axis.XP.rotationDegrees(rx));
                if (ry != 0.0F) poseStack.mulPose(Axis.YP.rotationDegrees(ry));
                if (rz != 0.0F) poseStack.mulPose(Axis.ZP.rotationDegrees(rz));
                poseStack.scale(scale * 0.65F, scale * 0.65F, scale * 0.65F);
                Minecraft.getInstance().getItemRenderer().renderStatic(
                        weapon, ItemDisplayContext.FIXED, packedLight, OverlayTexture.NO_OVERLAY,
                        poseStack, buffer, entity.level(), entity.getId());
            } finally {
                poseStack.popPose();
            }
        }
    }

    private static Object getScriptField(Object container, String key) {
        if (container instanceof Map<?, ?> map) return map.get(key);
        if (container instanceof JSObject js && js.hasMember(key)) return js.getMember(key);
        return null;
    }

    private static double[] readVec3(Object obj) {
        if (obj instanceof double[] d && d.length >= 3) return d;
        if (obj instanceof List<?> list && list.size() >= 3) {
            return new double[]{
                    toDoubleVal(list.get(0)), toDoubleVal(list.get(1)), toDoubleVal(list.get(2))
            };
        }
        if (obj instanceof JSObject js && js.isArray()) {
            return new double[]{
                    toDoubleVal(js.getSlot(0)), toDoubleVal(js.getSlot(1)), toDoubleVal(js.getSlot(2))
            };
        }
        return null;
    }

    private static double toDoubleVal(Object o) {
        return o instanceof Number n ? n.doubleValue() : 0.0;
    }

    private ModelPart resolveAnchorPart(String part) {
        M parent = getParentModel();
        return resolvePart(part, parent.head, parent.body, parent.rightArm, parent.leftArm, parent.rightLeg, parent.leftLeg);
    }

    private static ModelPart resolvePart(String part, ModelPart head, ModelPart body,
                                         ModelPart rightArm, ModelPart leftArm,
                                         ModelPart rightLeg, ModelPart leftLeg) {
        if (part == null) return body;
        return switch (part) {
            case "head", "headwear" -> head;
            case "rightArm" -> rightArm;
            case "leftArm" -> leftArm;
            case "rightLeg" -> rightLeg;
            case "leftLeg" -> leftLeg;
            default -> body;
        };
    }

    private static ModelPart resolveOpposite(String part, ModelPart rightArm, ModelPart leftArm,
                                             ModelPart rightLeg, ModelPart leftLeg) {
        if (part == null) return null;
        return switch (part) {
            case "rightArm" -> leftArm;
            case "leftArm" -> rightArm;
            case "rightLeg" -> leftLeg;
            case "leftLeg" -> rightLeg;
            default -> null;
        };
    }

    private static void renderHeroCape(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                       LivingEntity entity, HeroEntityData data, ModelPart bodyPart,
                                       ResourceLocation capeTex, ResourceLocation capeLights,
                                       float ageInTicks, float alpha, float scaleX, float scaleY, float scaleZ,
                                       float widthPx, float lengthPx,
                                       float offX, float offY, float offZ,
                                       JSRendererProxies.EffectSnapshot snap) {
        if (alpha <= 0.01F || !isVisibleScale(scaleX, scaleY, scaleZ)) return;
        poseStack.pushPose();
        bodyPart.translateAndRotate(poseStack);
        poseStack.translate(offX, 0.04F + offY, 0.16F + offZ);
        if (scaleX != 1.0F || scaleY != 1.0F || scaleZ != 1.0F) {
            poseStack.scale(scaleX, scaleY, scaleZ);
        }

        float horizSpeed = 0.0F;
        if (entity != null) {
            Vec3 delta = new Vec3(entity.getX() - entity.xo, entity.getY() - entity.yo, entity.getZ() - entity.zo);
            horizSpeed = (float) Math.min(1.5, delta.horizontalDistance() * 3.0);
        }
        float physFlutter;
        float physFlare;
        if (snap != null && snap.meshHasMapData) {
            physFlutter = (float) snap.meshFlutter;
            physFlare = (float) snap.meshFlare;
        } else if (snap != null && snap.capePhysics != null && entity != null) {
            physFlutter = (float) snap.capePhysics.getFlutter(JSEntity.wrap(entity));
            physFlare = (float) snap.capePhysics.getFlare(JSEntity.wrap(entity));
        } else {
            physFlutter = 0.0F;
            physFlare = 0.0F;
        }
        float flutter = Mth.sin(ageInTicks * 0.25F) * (3.0F + horizSpeed * 7.0F) + physFlutter * 18.0F;
        float baseTilt = 8.0F + horizSpeed * 38.0F + physFlare * 28.0F;
        if (data != null && data.getBool("fiskheroes:flying")) {
            baseTilt = Math.max(baseTilt, 26.0F + data.getFloat("fiskheroes:flight_boost_timer") * 25.0F);
        }
        if (data != null && data.getBool("fiskheroes:gliding")) {
            baseTilt = 68.0F;
        }
        poseStack.mulPose(Axis.XP.rotationDegrees(Mth.clamp(baseTilt + flutter, 4.0F, 82.0F)));

        PoseStack.Pose pose = poseStack.last();
        int a = Math.round(Mth.clamp(alpha, 0.0F, 1.0F) * 255.0F);
        float halfW = 0.34F * (widthPx / 12.0F);
        float segLen = 0.39F * (lengthPx / 24.0F);
        float u0 = 0.0F, u1 = Math.min(1.0F, widthPx / 64.0F);

        VertexConsumer vc = buffer.getBuffer(alpha < 0.99F
                ? RenderType.entityTranslucent(capeTex)
                : RenderType.entityCutoutNoCull(capeTex));
        drawCapeSegments(vc, pose, halfW, segLen, u0, u1, ageInTicks, a, packedLight);
        if (capeLights != null) {
            VertexConsumer lvc = buffer.getBuffer(RenderType.eyes(capeLights));
            drawCapeSegments(lvc, pose, halfW, segLen, u0, u1, ageInTicks, a, LightTexture.FULL_BRIGHT);
        }
        poseStack.popPose();
    }

    private static void drawCapeSegments(VertexConsumer vc, PoseStack.Pose pose,
                                         float halfW, float segLen, float u0, float u1,
                                         float ageInTicks, int a, int light) {
        for (int seg = 0; seg < 3; seg++) {
            float y0 = seg * segLen;
            float y1 = (seg + 1) * segLen;
            float z0 = seg * 0.03F + Mth.sin(ageInTicks * 0.28F - seg * 0.9F) * 0.025F * seg;
            float z1 = (seg + 1) * 0.03F + Mth.sin(ageInTicks * 0.28F - (seg + 1) * 0.9F) * 0.025F * (seg + 1);
            float v0 = (seg * 8.0F) / 32.0F;
            float v1 = ((seg + 1) * 8.0F) / 32.0F;
            float w0 = halfW * (1.0F + seg * 0.06F);
            float w1 = halfW * (1.0F + (seg + 1) * 0.06F);

            vc.addVertex(pose, -w0, y0, z0).setColor(255, 255, 255, a).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, w0, y0, z0).setColor(255, 255, 255, a).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, w1, y1, z1).setColor(255, 255, 255, a).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, -w1, y1, z1).setColor(255, 255, 255, a).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
        }
    }

    /**
     * Articulated 8-panel mechanical/feathered Falcon wings (1:1 port of 1.7.10 {@code ModelFalconWings}).
     */
    public static void renderFalconWings(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                         ModelPart anchorPart, ResourceLocation wingsTex, ResourceLocation lightsTex,
                                         float wings, float shield, float yOffset, float alpha, int argb,
                                         float scaleX, float scaleY, float scaleZ, boolean glowOnly) {
        if (alpha <= 0.01F || !isVisibleScale(scaleX, scaleY, scaleZ)) return;
        float wingS = 1.0F + wings * 0.5F;
        float rightS = Math.max(wingS, 1.0F + shield * 0.5F);
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        poseStack.pushPose();
        anchorPart.translateAndRotate(poseStack);
        if (scaleX != 1.0F || scaleY != 1.0F || scaleZ != 1.0F) {
            poseStack.scale(scaleX, scaleY, scaleZ);
        }
        if (glowOnly) {
            if (wingsTex != null) {
                VertexConsumer vc = buffer.getBuffer(RenderType.eyes(wingsTex));
                renderFalconWingSide(poseStack, vc, 1, wings, 0.0F, yOffset, wingS, r, g, b, a, LightTexture.FULL_BRIGHT);
                renderFalconWingSide(poseStack, vc, 0, wings, shield, yOffset, rightS, r, g, b, a, LightTexture.FULL_BRIGHT);
            }
        } else {
            if (wingsTex != null) {
                VertexConsumer vc = buffer.getBuffer(alpha < 0.99F
                        ? RenderType.entityTranslucent(wingsTex)
                        : RenderType.entityCutoutNoCull(wingsTex));
                renderFalconWingSide(poseStack, vc, 1, wings, 0.0F, yOffset, wingS, r, g, b, a, packedLight);
                renderFalconWingSide(poseStack, vc, 0, wings, shield, yOffset, rightS, r, g, b, a, packedLight);
            }
            if (lightsTex != null) {
                VertexConsumer lvc = buffer.getBuffer(RenderType.eyes(lightsTex));
                renderFalconWingSide(poseStack, lvc, 1, wings, 0.0F, yOffset, wingS, 255, 255, 255, a, LightTexture.FULL_BRIGHT);
                renderFalconWingSide(poseStack, lvc, 0, wings, shield, yOffset, rightS, 255, 255, 255, a, LightTexture.FULL_BRIGHT);
            }
        }
        poseStack.popPose();
    }

    /**
     * First-person Falcon wing-shield view (1:1 port of 1.7.10 {@code HeroEffectWings#postRenderArm}).
     */
    public static void renderFalconWingShield1P(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                                ModelPart rightArmPart, ResourceLocation wingsTex,
                                                ResourceLocation lightsTex, float shieldUnfold, float yOffset,
                                                float alpha, int argb) {
        if (alpha <= 0.01F || shieldUnfold <= 0.1F) return;
        float shield = Mth.clamp(shieldUnfold, 0.0F, 1.0F);
        float c = shield * shield * (3.0F - 2.0F * shield);
        float wingS = 1.0F + c * 0.5F;
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        poseStack.pushPose();
        rightArmPart.translateAndRotate(poseStack);
        poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        if (wingsTex != null) {
            VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(wingsTex));
            renderFalconWingShieldSide1P(poseStack, vc, c, yOffset, wingS, r, g, b, a, packedLight);
        }
        if (lightsTex != null) {
            VertexConsumer lvc = buffer.getBuffer(RenderType.eyes(lightsTex));
            renderFalconWingShieldSide1P(poseStack, lvc, c, yOffset, wingS, 255, 255, 255, a, LightTexture.FULL_BRIGHT);
        }
        poseStack.popPose();
    }

    private static void renderFalconWingShieldSide1P(PoseStack poseStack, VertexConsumer vc,
                                                     float curvedShield, float yOffset, float wingS,
                                                     int r, int g, int b, int a, int light) {
        final float px = 0.0625F;
        float inv = 1.0F - curvedShield;
        float[] segRotX = new float[8];
        float[] segRotY = new float[8];
        float[] segRotZ = new float[8];
        float[] botY = new float[8];
        float[] botRotX = new float[8];

        for (int seg = 0; seg < 8; seg++) {
            segRotX[seg] = -0.01F * inv;
            segRotY[seg] = 0.0F;
            segRotZ[seg] = -FALCON_FOLDED_Z[seg] * inv;
            botRotX[seg] = 0.1F * inv;
            botY[seg] = (seg == 0 ? yOffset - 2.0F : 0.0F) + 4.0F * curvedShield;
        }
        segRotZ[0] += (curvedShield - curvedShield * curvedShield) * 3.0F;
        segRotY[3] -= 0.1F * curvedShield;
        segRotY[4] -= 0.3F * curvedShield;
        segRotY[5] -= 0.2F * curvedShield;
        segRotY[6] -= 0.1F * curvedShield;
        segRotY[7] -= 0.1F * curvedShield;

        float rootX = (yOffset + 2.0F) * -1.0F + 12.0F;
        float rootY = 2.0F - 3.0F;
        float rootZ = 1.8F + 2.0F;

        drawFalconSegmentChain(poseStack, vc, 0, rootX * px, rootY * px, rootZ * px,
                segRotX, segRotY, segRotZ, botRotX, botY, null, yOffset, wingS, r, g, b, a, light);
    }

    private static void renderFalconWingSide(PoseStack poseStack, VertexConsumer vc, int side,
                                             float wings, float shield, float yOffset, float wingS,
                                             int r, int g, int b, int a, int light) {
        final float px = 0.0625F;
        int i = side * 2 - 1; // -1 right, +1 left
        float unfold = wings * wings;
        float[] segRotX = new float[8];
        float[] segRotY = new float[8];
        float[] segRotZ = new float[8];
        float[] botRotX = new float[8];
        float[] botY = new float[8];
        float[] segOffX = new float[8];

        for (int seg = 0; seg < 8; seg++) {
            segRotX[seg] = -0.01F * (1.0F - unfold);
            segRotY[seg] = 0.0F;
            segRotZ[seg] = FALCON_FOLDED_Z[seg] * i * (1.0F - unfold);
            botRotX[seg] = 0.1F;
            botY[seg] = (seg == 0 ? yOffset - 2.0F : 0.0F) + 4.0F * unfold;
            segOffX[seg] = seg == 0 ? 0.0F : (seg == 1 ? 4.0F * i : 3.0F * i);
        }

        float rootX = (yOffset + 2.0F) * i + (yOffset + 1.5F) * wings * i;
        float rootY = 2.0F - 1.5F * (1.0F - wings);
        float rootZ = 1.8F + 1.5F * wings;
        segRotZ[0] = Mth.lerp(wings, (float) (Math.PI * 0.5), 0.12F) * i;
        segRotY[0] = -0.22F * unfold * i;

        if (side == 0 && shield > 0.0F) {
            float c = shield * shield * (3.0F - 2.0F * shield);
            float f = 1.0F - c;
            for (int seg = 0; seg < 8; seg++) {
                segRotZ[seg] *= f;
                segRotX[seg] *= f;
                botRotX[seg] *= f;
                float targetBotY = (seg == 0 ? 2.0F : 4.0F);
                botY[seg] += (targetBotY - botY[seg]) * (1.0F - f);
            }
            rootX -= 0.5F * c;
            rootY += 2.0F * c;
            rootZ += 1.0F * c;
            segRotZ[0] += 0.3F * c;
            segRotX[0] -= 0.1F * c;
            segRotY[0] += 0.1F * c + 0.8F * Mth.sin(c * (float) Math.PI);
            segRotY[1] -= 1.2F * c;
            segRotY[2] -= 1.1F * c;
            segRotY[3] -= 0.4F * c;
            segRotY[4] -= 0.3F * c;
            segRotY[5] -= 0.1F * c;
            segRotY[6] -= 0.1F * c;
            segRotY[7] -= 0.1F * c;
        }

        drawFalconSegmentChain(poseStack, vc, side, rootX * px, rootY * px, rootZ * px,
                segRotX, segRotY, segRotZ, botRotX, botY, segOffX, yOffset, wingS, r, g, b, a, light);
    }

    private static void drawFalconSegmentChain(PoseStack poseStack, VertexConsumer vc, int side,
                                               float rootX, float rootY, float rootZ,
                                               float[] segRotX, float[] segRotY, float[] segRotZ,
                                               float[] botRotX, float[] botY, float[] segOffX,
                                               float yOffset, float wingS, int r, int g, int b, int a, int light) {
        final float px = 0.0625F;
        int i = side * 2 - 1;
        int prog = side == 0 ? 26 : 0;

        poseStack.pushPose();
        poseStack.translate(rootX, rootY, rootZ);
        poseStack.scale(wingS, wingS, wingS);

        for (int seg = 0; seg < 8; seg++) {
            if (seg > 0) {
                float ox = segOffX != null ? segOffX[seg] : (seg == 1 ? 4.0F * i : 3.0F * i);
                float oy = seg == 1 ? (yOffset - 2.0F) : 0.0F;
                poseStack.translate(ox * px, oy * px, 0.0F);
            }
            if (segRotZ[seg] != 0.0F) poseStack.mulPose(Axis.ZP.rotation(segRotZ[seg]));
            if (segRotY[seg] != 0.0F) poseStack.mulPose(Axis.YP.rotation(segRotY[seg]));
            if (segRotX[seg] != 0.0F) poseStack.mulPose(Axis.XP.rotation(segRotX[seg]));

            int widthPx = (seg != 0 && seg != 7 ? 3 : 4) * i;
            float yTop = seg == 0 ? (yOffset - 2.0F) * px : 0.0F;
            float w = widthPx * px;
            float h = 4.0F * px;
            float u0 = prog / 32.0F;
            prog += widthPx;
            float u1 = prog / 32.0F;
            float vTop0 = (8.0F * side) / 16.0F;
            float vTop1 = (8.0F * side + 4.0F) / 16.0F;
            float vBot1 = (8.0F * side + 8.0F) / 16.0F;

            PoseStack.Pose tPose = poseStack.last();
            // Top wing panel (double-sided)
            vc.addVertex(tPose, 0.0F, yTop + h, 0.0F).setColor(r, g, b, a).setUv(u0, vTop1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(tPose, 0, 0, 1);
            vc.addVertex(tPose, w, yTop + h, 0.0F).setColor(r, g, b, a).setUv(u1, vTop1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(tPose, 0, 0, 1);
            vc.addVertex(tPose, w, yTop, 0.0F).setColor(r, g, b, a).setUv(u1, vTop0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(tPose, 0, 0, 1);
            vc.addVertex(tPose, 0.0F, yTop, 0.0F).setColor(r, g, b, a).setUv(u0, vTop0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(tPose, 0, 0, 1);

            // Hinged bottom feather flap
            poseStack.pushPose();
            float bOffX = seg == 0 ? (4.0F * i) : (seg == 7 ? (4.0F * i) : (3.0F * i));
            poseStack.translate(bOffX * px, botY[seg] * px, 0.0F);
            if (botRotX[seg] != 0.0F) poseStack.mulPose(Axis.XP.rotation(botRotX[seg]));
            PoseStack.Pose bPose = poseStack.last();
            vc.addVertex(bPose, 0.0F, h, 0.0F).setColor(r, g, b, a).setUv(u1, vBot1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(bPose, 0, 0, 1);
            vc.addVertex(bPose, -w, h, 0.0F).setColor(r, g, b, a).setUv(u0, vBot1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(bPose, 0, 0, 1);
            vc.addVertex(bPose, -w, 0.0F, 0.0F).setColor(r, g, b, a).setUv(u0, vTop1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(bPose, 0, 0, 1);
            vc.addVertex(bPose, 0.0F, 0.0F, 0.0F).setColor(r, g, b, a).setUv(u1, vTop1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(bPose, 0, 0, 1);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    /**
     * Dynamic underarm triangular membranes (Spider-Man, Spider 2099, Iron Spider, Batman Reeves, Black Bolt),
     * anchored between torso `(±4, 17, 0)` and arms with `25/64 x 32/64` UVs.
     */
    private static void renderWingsuit(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                       ModelPart bodyPart, ModelPart rightArmPart, ModelPart leftArmPart,
                                       ResourceLocation wingsTex, ResourceLocation lightsTex,
                                       float mult, float alpha, float scaleX, float scaleY, float scaleZ,
                                       float offX, float offY, float offZ) {
        if (alpha <= 0.01F || mult <= 0.005F || !isVisibleScale(scaleX, scaleY, scaleZ)) return;
        float clampedMult = Mth.clamp(mult, 0.0F, 1.0F);
        int a = Math.round(Mth.clamp(alpha, 0.0F, 1.0F) * 255.0F);

        Vector3f[] torsoPts = {
                transformPartPoint(bodyPart, -4.0F, 17.0F, 0.0F),
                transformPartPoint(bodyPart, 4.0F, 17.0F, 0.0F)
        };
        ModelPart[] arms = {rightArmPart, leftArmPart};
        float uMax = 25.0F / 64.0F;
        float vMax = 32.0F / 64.0F;

        poseStack.pushPose();
        poseStack.translate(offX, offY, offZ);
        if (scaleX != 1.0F || scaleY != 1.0F || scaleZ != 1.0F) {
            poseStack.scale(scaleX, scaleY, scaleZ);
        }
        PoseStack.Pose pose = poseStack.last();

        if (wingsTex != null) {
            VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(wingsTex));
            drawWingsuitPass(vc, pose, torsoPts, arms, clampedMult, uMax, vMax, a, packedLight);
        }
        if (lightsTex != null) {
            VertexConsumer lvc = buffer.getBuffer(RenderType.eyes(lightsTex));
            drawWingsuitPass(lvc, pose, torsoPts, arms, clampedMult, uMax, vMax, a, LightTexture.FULL_BRIGHT);
        }
        poseStack.popPose();
    }

    private static void drawWingsuitPass(VertexConsumer vc, PoseStack.Pose pose,
                                         Vector3f[] torsoPts, ModelPart[] arms,
                                         float mult, float uMax, float vMax, int a, int light) {
        for (int i = 0; i < 2; i++) {
            float j = 1.0F - i * 2.0F;
            Vector3f r1 = transformPartPoint(arms[i], j, -1.0F, 0.0F);
            Vector3f r2 = transformPartPoint(arms[i], j, 8.0F, 0.0F);
            Vector3f p = torsoPts[i];

            Vector3f e1 = new Vector3f(r2).sub(r1);
            Vector3f e2 = new Vector3f(p).sub(r1);
            Vector3f n = e1.cross(e2);
            if (n.lengthSquared() > 1e-6F) n.normalize();
            else n.set(0.0F, 0.0F, 1.0F);

            if (mult < 0.999F) {
                Vector3f avg = new Vector3f(r2).add(p).mul(0.5F);
                Vector3f rm = new Vector3f(r1).lerp(avg, mult);
                float uMid = uMax * 0.5F;
                // Triangle 1 (front & back as degenerate quads)
                emitTriQuad(vc, pose, r1, r2, rm, 0.0F, 0.0F, 0.0F, vMax, uMid, vMax, n.x, n.y, n.z, a, light);
                emitTriQuad(vc, pose, rm, r2, r1, uMid, vMax, 0.0F, vMax, 0.0F, 0.0F, -n.x, -n.y, -n.z, a, light);
                // Triangle 2 (front & back)
                emitTriQuad(vc, pose, rm, p, r1, uMid, vMax, uMax, vMax, 0.0F, 0.0F, n.x, n.y, n.z, a, light);
                emitTriQuad(vc, pose, r1, p, rm, 0.0F, 0.0F, uMax, vMax, uMid, vMax, -n.x, -n.y, -n.z, a, light);
            } else {
                emitTriQuad(vc, pose, r1, r2, p, 0.0F, 0.0F, 0.0F, vMax, uMax, vMax, n.x, n.y, n.z, a, light);
                emitTriQuad(vc, pose, p, r2, r1, uMax, vMax, 0.0F, vMax, 0.0F, 0.0F, -n.x, -n.y, -n.z, a, light);
            }
        }
    }

    private static void emitTriQuad(VertexConsumer vc, PoseStack.Pose pose,
                                    Vector3f p0, Vector3f p1, Vector3f p2,
                                    float u0, float v0, float u1, float v1, float u2, float v2,
                                    float nx, float ny, float nz, int a, int light) {
        vc.addVertex(pose, p0.x, p0.y, p0.z).setColor(255, 255, 255, a).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, p1.x, p1.y, p1.z).setColor(255, 255, 255, a).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, p2.x, p2.y, p2.z).setColor(255, 255, 255, a).setUv(u2, v2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, p2.x, p2.y, p2.z).setColor(255, 255, 255, a).setUv(u2, v2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }

    private static Vector3f transformPartPoint(ModelPart part, float px, float py, float pz) {
        PoseStack tmp = new PoseStack();
        part.translateAndRotate(tmp);
        Matrix4f m = tmp.last().pose();
        Vector4f v = new Vector4f(px / 16.0F, py / 16.0F, pz / 16.0F, 1.0F);
        m.transform(v);
        return new Vector3f(v.x, v.y, v.z);
    }
}
