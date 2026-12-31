package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.client.animation.FskModelRunner;
import com.fiskmods.heroes.client.gui.DisguiseScreen;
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

    private record ShapeEntry(List<double[]> segments, double[] rotationDeg, int rotIndex,
                              double maxAngleDeg, boolean wireframe, boolean isCircular) {}
    private record ShapeData(List<ShapeEntry> entries, boolean isCircular) {}
    private record CapeMeshQuad(float[][] pos, float[][] uv, float nx, float ny, float nz) {}
    private record CapeMeshData(List<CapeMeshQuad> quads, float maxU) {}
    private static final Map<String, ShapeData> SHAPE_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, CapeMeshData> CAPE_MESH_CACHE = new ConcurrentHashMap<>();

    private record DeferredEffectEntry(HeroRendererSpec spec, ResourceLocation suitBaseTex,
                                       ResourceLocation suitLightsTex, boolean[] visibility,
                                       float baseAlpha, JSRendererProxies.EffectSnapshot snap,
                                       List<JSRendererProxies.EffectSnapshot> queue) {}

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

    /**
     * Computes viewer-relative opacity from {@code invisibility_timer}, {@code shadowform_timer},
     * and {@code intangibility_timer}. Local players see themselves translucently (~0.25F),
     * and viewers with {@code fiskheroes:penetrate_martian_invis} (Martian Vision) see through
     * invisibility/shadowform.
     */
    public static float computeViewerOpacity(LivingEntity entity, float partialTick) {
        if (entity == null) return 1.0F;
        HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
        float invisTimer = data.getInterpolatedFloat("fiskheroes:invisibility_timer", partialTick);
        float shadowTimer = data.getInterpolatedFloat("fiskheroes:shadowform_timer", partialTick);
        float intangTimer = data.getInterpolatedFloat("fiskheroes:intangibility_timer", partialTick);
        boolean invisBool = data.getBool("fiskheroes:invisible");
        if (invisBool && invisTimer < 0.01F) invisTimer = 1.0F;

        if (invisTimer <= 0.01F && shadowTimer <= 0.01F && intangTimer <= 0.01F) {
            return 1.0F;
        }

        Minecraft mc = Minecraft.getInstance();
        LivingEntity viewer = mc != null ? mc.player : null;
        boolean isSelf = viewer != null && viewer == entity;
        boolean martianVision = false;
        if (viewer != null && !isSelf) {
            try {
                martianVision = viewer.getData(ModAttachments.HERO_DATA).getBool("fiskheroes:penetrate_martian_invis");
            } catch (Throwable ignored) {}
        }

        float opacity = 1.0F;
        if (invisTimer > 0.01F) {
            float target = isSelf ? 0.25F : (martianVision ? 0.55F : 0.0F);
            opacity *= Mth.lerp(Mth.clamp(invisTimer, 0.0F, 1.0F), 1.0F, target);
        }
        if (shadowTimer > 0.01F) {
            float target = isSelf ? 0.28F : (martianVision ? 0.60F : 0.0F);
            opacity *= Mth.lerp(Mth.clamp(shadowTimer, 0.0F, 1.0F), 1.0F, target);
        }
        if (intangTimer > 0.01F) {
            opacity *= (1.0F - 0.55F * Mth.clamp(intangTimer, 0.0F, 1.0F));
        }
        return Mth.clamp(opacity, 0.0F, 1.0F);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity,
                       float limbSwing, float limbSwingAmount, float partialTick,
                       float ageInTicks, float netHeadYaw, float headPitch) {
        JSEntity.setRenderPartialTick(partialTick);

        HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
        float invisTimer = data.getInterpolatedFloat("fiskheroes:invisibility_timer", partialTick);
        float shadowTimer = data.getInterpolatedFloat("fiskheroes:shadowform_timer", partialTick);
        float intangTimer = data.getInterpolatedFloat("fiskheroes:intangibility_timer", partialTick);
        boolean hasHeroInvisState = invisTimer > 0.01F || shadowTimer > 0.01F || intangTimer > 0.01F
                || data.getBool("fiskheroes:invisible");

        // Do NOT bail out on entity.isInvisible() while hero invisibility/shadowform timers are active.
        if (entity.isInvisible() && !hasHeroInvisState) return;

        float disguiseVis = DisguiseScreen.getSuitVisibilityForDisguise(entity, partialTick);
        if (disguiseVis <= 0.01F) return;

        float baseAlpha = computeViewerOpacity(entity, partialTick) * disguiseVis;
        if (baseAlpha <= 0.01F) return;

        HeroRendererSpec chestSpec = null;
        HeroIteration chestIter = null;
        boolean hasExplicitCapeEffect = false;
        boolean hasExplicitWingsEffect = false;
        float chestEffectiveAlpha = baseAlpha;
        Set<String> renderedFrameEffects = new HashSet<>();
        List<DeferredEffectEntry> deferredEffects = new ArrayList<>();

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
                    VertexConsumer lvc = buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(lightsTex));
                    model.renderToBuffer(poseStack, lvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, lightsColor);
                }
                if (stack.hasFoil()) {
                    VertexConsumer gvc = buffer.getBuffer(RenderType.armorEntityGlint());
                    model.renderToBuffer(poseStack, gvc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
                }
            }

            if (spec != null && spec.hasRenderFunc()) {
                spec.invokeRender(entity, slotName, false);
                List<JSRendererProxies.EffectSnapshot> queueCopy = new ArrayList<>(spec.renderQueue);
                renderDynamicEffectsInternal(poseStack, buffer, packedLight, entity, data, spec, baseTex, lightsTex,
                        visibility, effectiveAlpha, partialTick, limbSwing, limbSwingAmount, ageInTicks,
                        renderedFrameEffects,
                        getParentModel().head, getParentModel().body, getParentModel().rightArm,
                        getParentModel().leftArm, getParentModel().rightLeg, getParentModel().leftLeg,
                        overlaySuitModel, maskSuitModel, getParentModel(), false, queueCopy, deferredEffects);
            }
        }

        // Render deferred translucent / glowing effects AFTER all 4 armor slots have written depth.
        if (!deferredEffects.isEmpty()) {
            M parent = getParentModel();
            for (DeferredEffectEntry de : deferredEffects) {
                renderSingleEffect(poseStack, buffer, packedLight, entity, data, de.spec(),
                        de.suitBaseTex(), de.suitLightsTex(), de.visibility(), de.baseAlpha(),
                        partialTick, limbSwing, limbSwingAmount, ageInTicks,
                        parent.head, parent.body, parent.rightArm, parent.leftArm,
                        parent.rightLeg, parent.leftLeg,
                        overlaySuitModel, maskSuitModel, parent, false, de.queue(), de.snap());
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
                previewOverlayModel, previewMaskModel, baseModel, true, spec.renderQueue, null);
    }

    private static boolean shouldRenderLast(String type) {
        return "fiskheroes:glowerlay".equals(type)
                || "fiskheroes:metal_heat".equals(type)
                || "fiskheroes:vibration".equals(type)
                || "fiskheroes:lines".equals(type)
                || "fiskheroes:booster".equals(type)
                || "fiskheroes:wingsuit".equals(type);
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
                                                     Object copySource, boolean isPreview,
                                                     List<JSRendererProxies.EffectSnapshot> queue,
                                                     List<DeferredEffectEntry> deferredEffects) {
        Set<String> renderedThisPass = new HashSet<>();

        for (JSRendererProxies.EffectSnapshot snap : queue) {
            if (snap.opacity <= 0.01) continue;

            if (isNonSlotEffect(snap.type)) {
                String dedupKey = System.identityHashCode(snap.source) + "|" + snap.anchorPart
                        + "|" + snap.offsetX + "|" + snap.offsetY + "|" + snap.offsetZ
                        + "|" + snap.rotX + "|" + snap.rotY + "|" + snap.rotZ
                        + "|" + snap.scaleX + "|" + snap.scaleY + "|" + snap.scaleZ
                        + "|" + snap.modelKey + "|" + snap.shapeKey + "|" + snap.rendererKey
                        + "|" + snap.baseTexKey + "|" + snap.lightsTexKey;
                if ("fiskheroes:cape".equals(snap.type) || "fiskheroes:ears".equals(snap.type)
                        || "fiskheroes:chest".equals(snap.type) || "fiskheroes:antennae".equals(snap.type)) {
                    dedupKey = String.valueOf(System.identityHashCode(snap.source));
                }
                if (!renderedThisPass.contains(dedupKey) && !renderedFrameEffects.add(dedupKey)) {
                    continue;
                }
                renderedThisPass.add(dedupKey);
            }

            if (deferredEffects != null && shouldRenderLast(snap.type)) {
                deferredEffects.add(new DeferredEffectEntry(spec, suitBaseTex, suitLightsTex,
                        visibility.clone(), baseAlpha, snap, queue));
                continue;
            }

            renderSingleEffect(poseStack, buffer, packedLight, entity, data, spec, suitBaseTex, suitLightsTex,
                    visibility, baseAlpha, partialTick, limbSwing, limbSwingAmount, ageInTicks,
                    headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart,
                    overlayModel, maskModel, copySource, isPreview, queue, snap);
        }
    }

    private static void renderSingleEffect(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                           LivingEntity entity, HeroEntityData data, HeroRendererSpec spec,
                                           ResourceLocation suitBaseTex, ResourceLocation suitLightsTex,
                                           boolean[] visibility, float baseAlpha, float partialTick,
                                           float limbSwing, float limbSwingAmount, float ageInTicks,
                                           ModelPart headPart, ModelPart bodyPart,
                                           ModelPart rightArmPart, ModelPart leftArmPart,
                                           ModelPart rightLegPart, ModelPart leftLegPart,
                                           HeroSuitModel overlayModel, HeroSuitModel maskModel,
                                           Object copySource, boolean isPreview,
                                           List<JSRendererProxies.EffectSnapshot> queue,
                                           JSRendererProxies.EffectSnapshot snap) {
        if (snap.opacity <= 0.01) return;
        float alpha = (float) Math.max(0.0, Math.min(1.0, snap.opacity * baseAlpha));
        int argb = (Math.round(alpha * 255.0F) << 24) | (snap.colorRgb & 0xFFFFFF);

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
                overlayModel.renderToBuffer(poseStack, buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(lightsTex)),
                        LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
            }
        } else if ("fiskheroes:glowerlay".equals(snap.type)) {
            int glowRgb = snap.colorSet ? (snap.colorRgb & 0xFFFFFF) : 0xFFFFFF;
            int glowArgb = (Math.round(alpha * 255.0F) << 24) | glowRgb;
            VertexConsumer solidVc = buffer.getBuffer(HeroRenderTypes.emissiveSolidColorLequal());
            // 1. Suit geometry untextured fullbright overlay
            copyOverlayFrom(overlayModel, copySource);
            overlayModel.applyVisibility(visibility);
            overlayModel.renderToBuffer(poseStack, solidVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowArgb);
            // 2. Bare player model untextured fullbright overlay (1.7.10 HeroEffectGlowerlay parity)
            if (copySource instanceof HumanoidModel<?> hm) {
                renderHumanoidPartsVisibility(hm, visibility, poseStack,
                        buffer.getBuffer(HeroRenderTypes.emissiveSolidColorLequal()),
                        LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowArgb);
            }
            // Optional textured glow overlays if explicitly supplied
            ResourceLocation glowBaseTex = spec.resolveTextureKey(snap.baseTexKey, entity);
            ResourceLocation glowLightsTex = spec.resolveTextureKey(snap.lightsTexKey, entity);
            if (glowBaseTex != null) {
                overlayModel.renderToBuffer(poseStack, buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(glowBaseTex)),
                        LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowArgb);
            }
            if (glowLightsTex != null) {
                overlayModel.renderToBuffer(poseStack, buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(glowLightsTex)),
                        LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowArgb);
            }
            if (!snap.source.includedEffects.isEmpty()) {
                renderIncludedEffectsGlow(poseStack, buffer, entity, spec, queue, snap.source.includedEffects,
                        glowArgb, partialTick, limbSwing, limbSwingAmount, ageInTicks,
                        headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
            }
        } else if ("fiskheroes:arm_overlay".equals(snap.type)) {
            if (isPreview) return;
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
            if (tbl == null) return;
            ModelPart mp = resolvePart(snap.anchorPart, headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
            renderPositionedModel3P(poseStack, buffer, packedLight, entity, spec, snap, mp, false, tbl, argb,
                    partialTick, limbSwing, limbSwingAmount, ageInTicks);
            if (snap.mirror) {
                ModelPart opp = resolveOpposite(snap.anchorPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                renderPositionedModel3P(poseStack, buffer, packedLight, entity, spec, snap,
                        opp != null ? opp : mp, true, tbl, argb, partialTick, limbSwing, limbSwingAmount, ageInTicks);
            }
        } else if ("fiskheroes:booster".equals(snap.type)) {
            if (isPreview) return;
            ModelPart mp = resolvePart(snap.anchorPart, headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
            renderBoosterEffect(poseStack, buffer, entity, spec, snap, mp, false, alpha, ageInTicks, partialTick);
            if (snap.mirror) {
                ModelPart opp = resolveOpposite(snap.anchorPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                renderBoosterEffect(poseStack, buffer, entity, spec, snap, opp != null ? opp : mp, true, alpha, ageInTicks, partialTick);
            }
        } else if ("fiskheroes:metal_heat".equals(snap.type)) {
            if (isPreview) return;
            // Gate ONLY on snap.opacity > 0.01F (do NOT hardcode fiskheroes:metal_heat data var).
            float heatAlpha = Mth.clamp((float) snap.opacity * baseAlpha, 0.0F, 1.0F);
            if (heatAlpha > 0.01F) {
                int heatRgb = snap.colorSet ? (snap.colorRgb & 0xFFFFFF) : 0xFFBFFF;
                int heatArgb = (Math.round(heatAlpha * 215.0F) << 24) | heatRgb;
                ResourceLocation heatTex = spec.resolveTextureKey(snap.baseTexKey, entity);
                if (heatTex == null) heatTex = suitBaseTex;
                if (heatTex != null) {
                    copyOverlayFrom(overlayModel, copySource);
                    overlayModel.applyVisibility(visibility);
                    overlayModel.renderToBuffer(poseStack, buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(heatTex)),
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
                    maskModel.renderToBuffer(poseStack, buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(maskLights)),
                            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
                }
                poseStack.popPose();
            }
        } else if ("fiskheroes:vibration".equals(snap.type)) {
            if (isPreview) return;
            if (suitBaseTex != null || suitLightsTex != null || !snap.source.includedEffects.isEmpty()) {
                copyOverlayFrom(overlayModel, copySource);
                overlayModel.applyVisibility(visibility);
                final int baseLayers = 16;
                final int emissiveLayers = 24;
                final float smearBase = 0.015F;
                final float smearEmissive = 0.0075F;
                final float spread = 0.075F;
                final float freq = 18.0F;
                if (suitBaseTex != null) {
                    int baseA = Math.round(Mth.clamp(alpha * (1.2F / baseLayers), 0.02F, 0.25F) * 255.0F);
                    int baseVibCol = (baseA << 24) | (snap.colorRgb & 0xFFFFFF);
                    VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(suitBaseTex));
                    for (int i = 0; i < baseLayers; i++) {
                        double dx = Math.sin((ageInTicks - i * smearBase) * freq) * spread;
                        double dz = Math.cos((ageInTicks - i * smearBase) * freq * 2.0F) * spread * 0.5;
                        poseStack.pushPose();
                        poseStack.translate(dx, 0.0, -dz);
                        overlayModel.renderToBuffer(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, baseVibCol);
                        poseStack.popPose();
                    }
                }
                if (suitLightsTex != null) {
                    int emA = Math.round(Mth.clamp(alpha * (1.4F / emissiveLayers), 0.02F, 0.25F) * 255.0F);
                    int emVibCol = (emA << 24) | (snap.colorRgb & 0xFFFFFF);
                    VertexConsumer lvc = buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(suitLightsTex));
                    for (int i = 0; i < emissiveLayers; i++) {
                        double dx = Math.sin((ageInTicks - i * smearEmissive) * freq) * spread * 1.5;
                        double dz = Math.cos((ageInTicks - i * smearEmissive) * freq * 2.0F) * spread * 0.5;
                        poseStack.pushPose();
                        poseStack.translate(dx, 0.0, -dz);
                        overlayModel.renderToBuffer(poseStack, lvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, emVibCol);
                        poseStack.popPose();
                    }
                }
                if (!snap.source.includedEffects.isEmpty()) {
                    int incA = Math.round(Mth.clamp(alpha * 0.22F, 0.04F, 0.45F) * 255.0F);
                    int incCol = (incA << 24) | (snap.colorRgb & 0xFFFFFF);
                    for (int i = 0; i < 6; i++) {
                        double dx = Math.sin((ageInTicks - i * 0.02F) * freq) * spread * 1.2;
                        double dz = Math.cos((ageInTicks - i * 0.02F) * freq * 2.0F) * spread * 0.5;
                        poseStack.pushPose();
                        poseStack.translate(dx, 0.0, -dz);
                        renderIncludedEffectsGlow(poseStack, buffer, entity, spec, queue, snap.source.includedEffects,
                                incCol, partialTick, limbSwing, limbSwingAmount, ageInTicks,
                                headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                        poseStack.popPose();
                    }
                }
            }
        } else if ("fiskheroes:ears".equals(snap.type)) {
            ResourceLocation earTex = spec.resolveTextureKey(snap.baseTexKey, entity);
            if (earTex == null) earTex = suitBaseTex;
            ResourceLocation earLights = spec.resolveTextureKey(snap.lightsTexKey, entity);
            if (earLights == null) earLights = suitLightsTex;
            if (earTex != null || earLights != null) {
                ModelPart anchor = resolvePart(snap.anchorPart, headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                if (earTex != null) {
                    renderEarsEffect(poseStack, buffer, packedLight, anchor, earTex, snap, argb, false);
                }
                if (earLights != null) {
                    renderEarsEffect(poseStack, buffer, LightTexture.FULL_BRIGHT, anchor, earLights, snap, argb, true);
                }
            }
        } else if ("fiskheroes:chest".equals(snap.type)) {
            ResourceLocation chestTex = spec.resolveTextureKey(snap.baseTexKey, entity);
            if (chestTex == null) chestTex = suitBaseTex;
            ResourceLocation chestLights = spec.resolveTextureKey(snap.lightsTexKey, entity);
            if (chestLights == null) chestLights = suitLightsTex;
            if (chestTex != null) {
                renderChestEffect(poseStack, buffer, packedLight, bodyPart, chestTex, snap, argb, false);
            }
            if (chestLights != null) {
                renderChestEffect(poseStack, buffer, LightTexture.FULL_BRIGHT, bodyPart, chestLights, snap, argb, true);
            }
        } else if ("fiskheroes:lines".equals(snap.type)) {
            if (isPreview) return;
            ModelPart mp = resolvePart(snap.anchorPart, headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
            renderLinesEffect(poseStack, buffer, snap, mp, false, alpha, ageInTicks, entity, partialTick);
            if (snap.mirror && !snap.ignoreAnchor) {
                ModelPart opp = resolveOpposite(snap.anchorPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                renderLinesEffect(poseStack, buffer, snap, opp != null ? opp : mp, true, alpha, ageInTicks, entity, partialTick);
            }
        } else if ("fiskheroes:antennae".equals(snap.type)) {
            ModelPart anchor = resolvePart(snap.anchorPart, headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
            renderAntennaeEffect(poseStack, buffer, packedLight, anchor, suitBaseTex, suitLightsTex, snap, argb, alpha, ageInTicks);
        } else if ("fiskheroes:cape".equals(snap.type)) {
            ResourceLocation capeTex = spec.resolveTextureKey(snap.baseTexKey, entity);
            if (capeTex == null) capeTex = spec.resolveCapeTexture(entity);
            ResourceLocation capeLights = spec.resolveTextureKey(snap.lightsTexKey, entity);
            if (capeTex != null && isVisibleScale(snap.scaleX, snap.scaleY, snap.scaleZ)) {
                ModelPart capeAnchor = resolvePart(snap.anchorPart, headPart, bodyPart, rightArmPart, leftArmPart, rightLegPart, leftLegPart);
                renderHeroCape(poseStack, buffer, packedLight, entity, data, capeAnchor, capeTex, capeLights, ageInTicks,
                        alpha, (float) snap.scaleX, (float) snap.scaleY, (float) snap.scaleZ,
                        (float) (snap.width > 1.0 ? snap.width : 14.0),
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
                renderFalconWings(poseStack, buffer, packedLight, entity, partialTick, snap, anchor, wingsTex, wingsLights,
                        unfold, shieldUnfold, (float) snap.offsetY, alpha, argb,
                        (float) snap.scaleX, (float) snap.scaleY, (float) snap.scaleZ, false);
            }
        } else if ("fiskheroes:wingsuit".equals(snap.type)) {
            ResourceLocation wingsTex = spec.resolveTextureKey(snap.baseTexKey, entity);
            if (wingsTex == null) wingsTex = spec.resolveWingsTexture(entity);
            ResourceLocation wingsLights = spec.resolveTextureKey(snap.lightsTexKey, entity);
            if ((wingsTex != null || wingsLights != null) && isVisibleScale(snap.scaleX, snap.scaleY, snap.scaleZ)) {
                float unfold = (float) Mth.clamp(Math.max(snap.unfold, snap.progress), 0.0, 1.0);
                if (unfold <= 0.005F) return;
                renderWingsuit(poseStack, buffer, packedLight, bodyPart, rightArmPart, leftArmPart,
                        wingsTex, wingsLights, unfold, alpha,
                        (float) snap.scaleX, (float) snap.scaleY, (float) snap.scaleZ,
                        (float) (snap.offsetX / 16.0), (float) (snap.offsetY / 16.0), (float) (snap.offsetZ / 16.0));
            }
        }
    }

    private static void renderHumanoidPartsVisibility(HumanoidModel<?> hm, boolean[] visibility,
                                                      PoseStack poseStack, VertexConsumer vc,
                                                      int packedLight, int packedOverlay, int color) {
        if (visibility[HeroRendererSpec.PART_HEAD]) hm.head.render(poseStack, vc, packedLight, packedOverlay, color);
        if (visibility[HeroRendererSpec.PART_HEADWEAR]) hm.hat.render(poseStack, vc, packedLight, packedOverlay, color);
        if (visibility[HeroRendererSpec.PART_BODY]) hm.body.render(poseStack, vc, packedLight, packedOverlay, color);
        if (visibility[HeroRendererSpec.PART_RIGHT_ARM]) hm.rightArm.render(poseStack, vc, packedLight, packedOverlay, color);
        if (visibility[HeroRendererSpec.PART_LEFT_ARM]) hm.leftArm.render(poseStack, vc, packedLight, packedOverlay, color);
        if (visibility[HeroRendererSpec.PART_RIGHT_LEG]) hm.rightLeg.render(poseStack, vc, packedLight, packedOverlay, color);
        if (visibility[HeroRendererSpec.PART_LEFT_LEG]) hm.leftLeg.render(poseStack, vc, packedLight, packedOverlay, color);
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
        applyPositionAndRotation(poseStack, snap, mirrored, null, JSEntity.getRenderPartialTick(), 0.0F);
    }

    public static void applyPositionAndRotation(PoseStack poseStack, JSRendererProxies.EffectSnapshot snap, boolean mirrored,
                                                LivingEntity entity, float partialTick, float ageInTicks) {
        float mx = mirrored ? 1.0F : -1.0F;
        float mr = mirrored ? -1.0F : 1.0F;
        boolean usedAnimatedCube = false;

        if (snap.anchorCubeModelKey != null && snap.anchorCubeName != null) {
            String cubeName = (mirrored && snap.anchorMirrorCubeName != null)
                    ? snap.anchorMirrorCubeName
                    : snap.anchorCubeName;
            TabulaModel tbl = TabulaModelRegistry.INSTANCE.get(snap.anchorCubeModelKey);
            if (tbl != null) {
                if (snap.anchorCubeModelResource != null && entity != null) {
                    applyModelAnimation(tbl, snap.anchorCubeModelResource, entity, partialTick, 0.0F, 0.0F, ageInTicks, null);
                }
                List<ModelPart> parts = tbl.getPartsByName(cubeName);
                if (!parts.isEmpty()) {
                    parts.get(0).translateAndRotate(poseStack);
                    usedAnimatedCube = true;
                }
            }
        }

        if (!usedAnimatedCube && snap.anchorHasOffset) {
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
        if (mirrored && !snap.generateMirror && !usedAnimatedCube) {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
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
        applyPositionAndRotation(poseStack, snap, mirrored, entity, partialTick, ageInTicks);
        if (snap.scaleX != 1.0 || snap.scaleY != 1.0 || snap.scaleZ != 1.0) {
            poseStack.scale((float) snap.scaleX, (float) snap.scaleY, (float) snap.scaleZ);
        }
        applyModelAnimation(tbl, snap.modelResource, entity, partialTick, limbSwing, limbSwingAmount, ageInTicks, poseStack);
        boolean useMirroredMesh = mirrored && snap.generateMirror;
        if (baseTex != null) {
            VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(baseTex));
            if (useMirroredMesh) tbl.renderMirrored(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, argb);
            else tbl.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, argb);
        }
        if (lightsTex != null) {
            VertexConsumer lvc = buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(lightsTex));
            if (useMirroredMesh) tbl.renderMirrored(poseStack, lvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
            else tbl.render(poseStack, lvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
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
        applyPositionAndRotation(poseStack, snap, mirrored, entity, partialTick, ageInTicks);
        if (snap.scaleX != 1.0 || snap.scaleY != 1.0 || snap.scaleZ != 1.0) {
            poseStack.scale((float) snap.scaleX, (float) snap.scaleY, (float) snap.scaleZ);
        }
        applyModelAnimation(tbl, snap.modelResource, entity, partialTick, limbSwing, limbSwingAmount, ageInTicks, poseStack);
        VertexConsumer lvc = buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(baseTex));
        if (mirrored && snap.generateMirror) {
            tbl.renderMirrored(poseStack, lvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowArgb);
        } else {
            tbl.render(poseStack, lvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowArgb);
        }
        poseStack.popPose();
    }

    public static void renderBoosterEffect(PoseStack poseStack, MultiBufferSource buffer,
                                           JSRendererProxies.JSEffect eff, ModelPart anchorPart,
                                           boolean mirrored, float alpha, float ageInTicks) {
        renderBoosterEffect(poseStack, buffer, null, null, new JSRendererProxies.EffectSnapshot(eff),
                anchorPart, mirrored, alpha, ageInTicks, JSEntity.getRenderPartialTick());
    }

    public static void renderBoosterEffect(PoseStack poseStack, MultiBufferSource buffer,
                                           JSRendererProxies.EffectSnapshot snap, ModelPart anchorPart,
                                           boolean mirrored, float alpha, float ageInTicks) {
        renderBoosterEffect(poseStack, buffer, null, null, snap, anchorPart, mirrored, alpha, ageInTicks, JSEntity.getRenderPartialTick());
    }

    public static void renderBoosterEffect(PoseStack poseStack, MultiBufferSource buffer,
                                           LivingEntity entity, HeroRendererSpec spec,
                                           JSRendererProxies.EffectSnapshot snap, ModelPart anchorPart,
                                           boolean mirrored, float alpha, float ageInTicks) {
        renderBoosterEffect(poseStack, buffer, entity, spec, snap, anchorPart, mirrored, alpha, ageInTicks, JSEntity.getRenderPartialTick());
    }

    public static void renderBoosterEffect(PoseStack poseStack, MultiBufferSource buffer,
                                           LivingEntity entity, HeroRendererSpec spec,
                                           JSRendererProxies.EffectSnapshot snap, ModelPart anchorPart,
                                           boolean mirrored, float alpha, float ageInTicks, float partialTick) {
        // KEEP r32 safety: hide inactive thrusters when progress <= 0.01F
        if (snap.progress <= 0.01F || alpha <= 0.01F || !isVisibleScale(snap.scaleX, snap.scaleY, snap.scaleZ)) return;
        float progress = (float) Mth.clamp(snap.progress, 0.0, 1.5);
        float curved = progress * progress * (3.0F - 2.0F * Math.min(1.0F, progress));
        double vel = 0.0;
        if (entity != null) {
            double dx = entity.xo - entity.getX();
            double dy = entity.yo - entity.getY();
            double dz = entity.zo - entity.getZ();
            vel = Mth.clamp(Math.sqrt(dx * dx + dy * dy + dz * dz), 0.0, 8.0);
        }
        double d = Math.sin(ageInTicks * 3.0F) / 15.0;
        float length = (float) (curved * (vel * 2.0 + Math.max(0.5, snap.sizeY)) - d / 3.0) * 0.0625F * (1.0F + Math.max(0.0F, (float) snap.speedScale));
        float widthScale = (float) ((1.0 + d) * Math.max(0.25, snap.sizeX) * 0.0625);
        float effAlpha = Mth.clamp(alpha * Math.max(0.6F, 1.0F - (float) vel / 5.0F), 0.05F, 1.0F);
        int a = Math.round(effAlpha * 255.0F);
        int rgb = snap.colorSet ? snap.colorRgb : 0xFFFFFF;
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;

        poseStack.pushPose();
        anchorPart.translateAndRotate(poseStack);
        applyPositionAndRotation(poseStack, snap, mirrored, entity, partialTick, ageInTicks);
        if (snap.scaleX != 1.0 || snap.scaleY != 1.0 || snap.scaleZ != 1.0) {
            poseStack.scale((float) snap.scaleX, (float) snap.scaleY, (float) snap.scaleZ);
        }

        HeroRendererSpec.AnimatedIconSlice[] icons = (spec != null && snap.iconKey != null && !snap.iconKey.isEmpty())
                ? spec.resolveBoosterIcons(snap.iconKey, entity, ageInTicks)
                : null;
        if (icons != null) {
            // Exact 1.7.10 SHRenderHooks.renderFire 2-layer animated sprite cross-planes
            poseStack.scale(widthScale, 1.0F, widthScale);
            PoseStack.Pose pose = poseStack.last();
            float sy = Math.max(0.02F, length / Math.max(0.001F, 1.0F));
            HeroRendererSpec.AnimatedIconSlice s0 = icons[0];
            HeroRendererSpec.AnimatedIconSlice s1 = icons[1];
            VertexConsumer vc0 = buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(s0.texture()));
            emitFireLayerPlanes(vc0, pose, sy, s0.v0(), s0.v1(), r, g, b, a, false);
            VertexConsumer vc1 = buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(s1.texture()));
            emitFireLayerPlanes(vc1, pose, sy, s1.v0(), s1.v1(), r, g, b, a, true);
        } else {
            int coneRgb = snap.colorSet ? snap.colorRgb : 0xFFAA44;
            int cr = (coneRgb >> 16) & 0xFF, cg = (coneRgb >> 8) & 0xFF, cb = coneRgb & 0xFF;
            int outerA = Math.round(Mth.clamp(effAlpha * 0.72F * Math.min(1.0F, progress), 0.05F, 1.0F) * 255.0F);
            int coreA = Math.round(Mth.clamp(effAlpha * 0.95F * Math.min(1.0F, progress), 0.1F, 1.0F) * 255.0F);
            float flicker = 0.88F + 0.18F * Mth.sin(ageInTicks * (1.8F + (float) snap.flutter * 0.8F));
            float radius = (float) Math.max(0.015, snap.sizeX / 32.0) * progress;
            float coneLen = (float) Math.max(0.03, snap.sizeY / 16.0) * progress * (1.0F + Math.max(0.0F, (float) snap.speedScale)) * flicker;
            VertexConsumer vc = buffer.getBuffer(HeroRenderTypes.emissiveColorQuads());
            PoseStack.Pose pose = poseStack.last();
            drawFlameCone(vc, pose, radius, coneLen, cr, cg, cb, outerA);
            drawFlameCone(vc, pose, radius * 0.52F, coneLen * 0.72F, 255, 250, 225, coreA);
        }
        poseStack.popPose();
    }

    private static void emitFireLayerPlanes(VertexConsumer vc, PoseStack.Pose pose, float scaleY,
                                            float v0, float v1, int r, int g, int b, int a, boolean isLayer1) {
        final float u0 = 0.0F, u1 = 1.0F;
        final float min = -0.5F, max = 0.5F;
        if (!isLayer1) {
            // Outer X-leaning planes (0.2 / 0.3) and inner Z-leaning planes (0.5 / 0.4)
            emitFireQuad(vc, pose, -0.3F, scaleY, max,  0.2F, 0.0F, max,  0.2F, 0.0F, min, -0.3F, scaleY, min, u1, v0, u0, v1, r, g, b, a);
            emitFireQuad(vc, pose,  0.3F, scaleY, min, -0.2F, 0.0F, min, -0.2F, 0.0F, max,  0.3F, scaleY, max, u1, v0, u0, v1, r, g, b, a);
            emitFireQuad(vc, pose, min, scaleY,  0.4F, min, 0.0F,  0.5F, max, 0.0F,  0.5F, max, scaleY,  0.4F, u0, v0, u1, v1, r, g, b, a);
            emitFireQuad(vc, pose, max, scaleY, -0.4F, max, 0.0F, -0.5F, min, 0.0F, -0.5F, min, scaleY, -0.4F, u0, v0, u1, v1, r, g, b, a);
        } else {
            // Outer Z-leaning planes (0.2 / 0.3) and inner X-leaning planes (0.5 / 0.4)
            emitFireQuad(vc, pose, max, scaleY,  0.3F, max, 0.0F, -0.2F, min, 0.0F, -0.2F, min, scaleY,  0.3F, u1, v0, u0, v1, r, g, b, a);
            emitFireQuad(vc, pose, min, scaleY, -0.3F, min, 0.0F,  0.2F, max, 0.0F,  0.2F, max, scaleY, -0.3F, u1, v0, u0, v1, r, g, b, a);
            emitFireQuad(vc, pose, -0.4F, scaleY, min, -0.5F, 0.0F, min, -0.5F, 0.0F, max, -0.4F, scaleY, max, u0, v0, u1, v1, r, g, b, a);
            emitFireQuad(vc, pose,  0.4F, scaleY, max,  0.5F, 0.0F, max,  0.5F, 0.0F, min,  0.4F, scaleY, min, u0, v0, u1, v1, r, g, b, a);
        }
    }

    private static void emitFireQuad(VertexConsumer vc, PoseStack.Pose pose,
                                     float x0, float y0, float z0,
                                     float x1, float y1, float z1,
                                     float x2, float y2, float z2,
                                     float x3, float y3, float z3,
                                     float uLeft, float vTop, float uRight, float vBottom,
                                     int r, int g, int b, int a) {
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(uLeft, vTop).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(uLeft, vBottom).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(uRight, vBottom).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(uRight, vTop).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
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
        renderLinesEffect(poseStack, buffer, snap, anchorPart, mirrored, alpha, ageInTicks, null, JSEntity.getRenderPartialTick());
    }

    public static void renderLinesEffect(PoseStack poseStack, MultiBufferSource buffer,
                                         JSRendererProxies.EffectSnapshot snap, ModelPart anchorPart,
                                         boolean mirrored, float alpha, float ageInTicks,
                                         LivingEntity entity, float partialTick) {
        // KEEP r32 safety: hide inactive energy lines when progress <= 0.01F
        if (snap.progress <= 0.01F || alpha <= 0.01F || !isVisibleScale(snap.scaleX, snap.scaleY, snap.scaleZ)) return;
        float prog = (float) Mth.clamp(snap.progress, 0.0, 1.0);
        int rgb = snap.colorSet ? snap.colorRgb : 0xFF9933;
        float effectOpacity = Mth.clamp(alpha * (float) snap.alpha, 0.0F, 1.0F);
        if (effectOpacity <= 0.002F) return;

        // Exact 1.7.10 HeroEffectLines MirrorScalingMode.SCALED (NO 180-deg Y rotation!)
        poseStack.pushPose();
        if (!snap.ignoreAnchor && anchorPart != null) {
            anchorPart.translateAndRotate(poseStack);
        }
        float mx = mirrored ? 1.0F : -1.0F;
        float mr = mirrored ? -1.0F : 1.0F;
        boolean usedAnimatedCube = false;
        if (snap.anchorCubeModelKey != null && snap.anchorCubeName != null) {
            String cubeName = (mirrored && snap.anchorMirrorCubeName != null)
                    ? snap.anchorMirrorCubeName
                    : snap.anchorCubeName;
            TabulaModel tbl = TabulaModelRegistry.INSTANCE.get(snap.anchorCubeModelKey);
            if (tbl != null) {
                if (snap.anchorCubeModelResource != null && entity != null) {
                    applyModelAnimation(tbl, snap.anchorCubeModelResource, entity, partialTick, 0.0F, 0.0F, ageInTicks, null);
                }
                List<ModelPart> parts = tbl.getPartsByName(cubeName);
                if (!parts.isEmpty()) {
                    parts.get(0).translateAndRotate(poseStack);
                    usedAnimatedCube = true;
                }
            }
        }
        if (!usedAnimatedCube && snap.anchorHasOffset) {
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
        poseStack.scale(
                mirrored ? -(float) snap.scaleX : (float) snap.scaleX,
                (float) snap.scaleY,
                (float) snap.scaleZ
        );

        com.fiskmods.heroes.client.render.hero.BeamModelRenderer.BeamModelDef beamModel =
                com.fiskmods.heroes.client.render.hero.BeamModelRenderer.load(snap.rendererKey);
        final float renderScale = com.fiskmods.heroes.client.render.hero.BeamModelRenderer.HERO_LINES_RENDER_SCALE;

        if (snap.shapeResource != null && !snap.shapeResource.boundLines.isEmpty()) {
            for (JSRendererProxies.LineEntry line : snap.shapeResource.boundLines) {
                double sx = line.x0() * 0.0625;
                double sy = line.y0() * 0.0625;
                double sz = line.z0() * 0.0625;
                double ex = line.x1() * 0.0625;
                double ey = line.y1() * 0.0625;
                double ez = line.z1() * 0.0625;
                ex = Mth.lerp(prog, sx, ex);
                ey = Mth.lerp(prog, sy, ey);
                ez = Mth.lerp(prog, sz, ez);
                com.fiskmods.heroes.client.render.hero.BeamModelRenderer.renderBeam(
                        poseStack, buffer, beamModel,
                        line.sx(), line.sy(), line.seed(),
                        sx, sy, sz, ex, ey, ez,
                        rgb, effectOpacity, ageInTicks, renderScale
                );
            }
        } else {
            ShapeData loadedShape = snap.shapeKey != null ? loadShapeSegments(snap.shapeKey) : null;
            if (loadedShape != null && !loadedShape.entries().isEmpty()) {
                float shapeSize = (float) Math.max(0.75, snap.thickness * 1.5);
                int idx = 0;
                for (ShapeEntry entry : loadedShape.entries()) {
                    if (entry.segments().isEmpty()) { idx++; continue; }
                    poseStack.pushPose();
                    if (entry.isCircular()) {
                        float dir = (idx % 2 == 0) ? 1.0F : -1.0F;
                        float spinDeg = (ageInTicks * 1.4F * (float) Math.max(0.25, snap.speed) * dir) % 360.0F;
                        poseStack.mulPose(Axis.YP.rotationDegrees(spinDeg));
                    }
                    double[] rot = entry.rotationDeg();
                    if (rot != null) {
                        if (rot[0] != 0.0) poseStack.mulPose(Axis.XP.rotationDegrees((float) rot[0]));
                        if (rot[1] != 0.0) poseStack.mulPose(Axis.YP.rotationDegrees((float) rot[1]));
                        if (rot[2] != 0.0) poseStack.mulPose(Axis.ZP.rotationDegrees((float) rot[2]));
                    }
                    int segCount = entry.segments().size();
                    int limit = entry.isCircular()
                            ? Math.max(1, Math.round(segCount * prog))
                            : segCount;
                    for (int si = 0; si < limit; si++) {
                        double[] seg = entry.segments().get(si);
                        double sx = seg[0], sy = seg[1], sz = seg[2];
                        double ex = entry.isCircular() ? seg[3] : Mth.lerp(prog, sx, seg[3]);
                        double ey = entry.isCircular() ? seg[4] : Mth.lerp(prog, sy, seg[4]);
                        double ez = entry.isCircular() ? seg[5] : Mth.lerp(prog, sz, seg[5]);
                        com.fiskmods.heroes.client.render.hero.BeamModelRenderer.renderBeam(
                                poseStack, buffer, beamModel,
                                shapeSize, shapeSize, (long) (idx * 31 + si),
                                sx, sy, sz, ex, ey, ez,
                                rgb, effectOpacity, ageInTicks, renderScale
                        );
                    }
                    poseStack.popPose();
                    idx++;
                }
            } else {
                // Fallback mandala ring in XZ plane using 3D beam prisms
                float rad = 0.24F * (float) Math.max(0.4, snap.size);
                float spin = ageInTicks * 0.08F;
                float ringSize = (float) Math.max(0.75, snap.thickness * 1.5);
                int segs = 16;
                for (int i = 0; i < segs; i++) {
                    float a0 = spin + (float) (i * Math.PI * 2.0 / segs);
                    float a1 = spin + (float) ((i + 1) * Math.PI * 2.0 / segs);
                    com.fiskmods.heroes.client.render.hero.BeamModelRenderer.renderBeam(
                            poseStack, buffer, beamModel,
                            ringSize, ringSize, (long) i,
                            Mth.cos(a0) * rad, 0.0, Mth.sin(a0) * rad,
                            Mth.cos(a1) * rad, 0.0, Mth.sin(a1) * rad,
                            rgb, effectOpacity, ageInTicks, renderScale
                    );
                }
            }
        }
        poseStack.popPose();
    }

    private static ShapeData loadShapeSegments(String rawKey) {
        if (rawKey == null || rawKey.isEmpty()) return new ShapeData(List.of(), false);
        return SHAPE_CACHE.computeIfAbsent(rawKey.toLowerCase(Locale.ROOT), key -> {
            List<ShapeEntry> entries = new ArrayList<>();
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
                boolean isWireframe = "WIREFRAME".equals(fmt);
                double globalMaxAngle = (obj.has("maxAngle") && obj.get("maxAngle").isJsonPrimitive())
                        ? Mth.clamp(obj.get("maxAngle").getAsDouble(), 1.0, 360.0) : 360.0;
                if (!obj.has("shapes") || !obj.get("shapes").isJsonArray()) return new ShapeData(List.of(), isCircular);
                JsonArray shapes = obj.getAsJsonArray("shapes");
                for (JsonElement se : shapes) {
                    JsonArray dataArr = null;
                    double[] rotDeg = new double[]{0.0, 0.0, 0.0};
                    int rotIndex = -1;
                    double maxAngleDeg = globalMaxAngle;
                    if (se.isJsonArray()) {
                        dataArr = se.getAsJsonArray();
                    } else if (se.isJsonObject()) {
                        JsonObject so = se.getAsJsonObject();
                        if (so.has("data") && so.get("data").isJsonArray()) {
                            dataArr = so.getAsJsonArray("data");
                        }
                        if (so.has("rotation") && so.get("rotation").isJsonArray()) {
                            JsonArray ra = so.getAsJsonArray("rotation");
                            if (ra.size() >= 1) rotDeg[0] = ra.get(0).getAsDouble();
                            if (ra.size() >= 2) rotDeg[1] = ra.get(1).getAsDouble();
                            if (ra.size() >= 3) rotDeg[2] = ra.get(2).getAsDouble();
                        }
                        if (so.has("rotIndex") && so.get("rotIndex").isJsonPrimitive()) {
                            rotIndex = so.get("rotIndex").getAsInt();
                        }
                        if (so.has("maxAngle") && so.get("maxAngle").isJsonPrimitive()) {
                            maxAngleDeg = Mth.clamp(so.get("maxAngle").getAsDouble(), 1.0, 360.0);
                        }
                    }
                    if (dataArr == null) continue;
                    List<double[]> segs = new ArrayList<>();
                    if (isCircular && dataArr.size() >= 2) {
                        int sides = Math.max(3, Math.min(64, dataArr.get(0).getAsInt()));
                        double radius = dataArr.get(1).getAsDouble() * 0.0625;
                        double bobY = dataArr.size() >= 3 ? dataArr.get(2).getAsDouble() * 0.0625 : 0.0;
                        double maxRad = Math.toRadians(maxAngleDeg);
                        int steps = maxAngleDeg >= 359.9 ? sides : Math.max(1, (int) Math.round(sides * (maxAngleDeg / 360.0)));
                        for (int i = 0; i < steps; i++) {
                            double a0 = (i * maxRad) / steps;
                            double a1 = ((i + 1) * maxRad) / steps;
                            // XZ plane (matching 1.7.10 Tao Mandala / Mysterio glyph orientation!)
                            segs.add(new double[]{
                                    Math.cos(a0) * radius, bobY, Math.sin(a0) * radius,
                                    Math.cos(a1) * radius, bobY, Math.sin(a1) * radius
                            });
                        }
                    } else if (isWireframe && dataArr.size() >= 6) {
                        int pts = dataArr.size() / 3;
                        for (int i = 0; i < pts; i++) {
                            int j = (i + 1) % pts;
                            double x0 = dataArr.get(i * 3).getAsDouble() * 0.0625;
                            double y0 = dataArr.get(i * 3 + 1).getAsDouble() * 0.0625;
                            double z0 = dataArr.get(i * 3 + 2).getAsDouble() * 0.0625;
                            double x1 = dataArr.get(j * 3).getAsDouble() * 0.0625;
                            double y1 = dataArr.get(j * 3 + 1).getAsDouble() * 0.0625;
                            double z1 = dataArr.get(j * 3 + 2).getAsDouble() * 0.0625;
                            segs.add(new double[]{x0, y0, z0, x1, y1, z1});
                        }
                    } else if (dataArr.size() >= 6) {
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
                    entries.add(new ShapeEntry(segs, rotDeg, rotIndex, maxAngleDeg, isWireframe, isCircular));
                }
            } catch (Throwable ignored) {}
            return new ShapeData(entries, isCircular);
        });
    }

    /**
     * Emits a true 3D 4-face rectangular prism for a line segment (replacing crossed flat '+' quads)
     * so lines have uniform volumetric thickness from every viewing angle.
     */
    private static void emitRibbonLineQuad(VertexConsumer vc, PoseStack.Pose pose,
                                           float x0, float y0, float z0,
                                           float x1, float y1, float z1,
                                           float hw, int r, int g, int b, int a) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float lenSq = dx * dx + dy * dy + dz * dz;
        if (lenSq < 1e-8F) return;
        float invLen = Mth.invSqrt(lenSq);
        dx *= invLen; dy *= invLen; dz *= invLen;

        // Pick a stable up reference not parallel to segment direction
        float ux = 0.0F, uy = 1.0F, uz = 0.0F;
        if (Math.abs(dy) > 0.9F) {
            ux = 0.0F; uy = 0.0F; uz = 1.0F;
        }
        float w = hw * 0.78F;
        // side1 = dir x up
        float s1x = dy * uz - dz * uy;
        float s1y = dz * ux - dx * uz;
        float s1z = dx * uy - dy * ux;
        float s1LenSq = s1x * s1x + s1y * s1y + s1z * s1z;
        if (s1LenSq < 1e-6F) {
            s1x = w; s1y = 0.0F; s1z = 0.0F;
        } else {
            float s1Inv = w * Mth.invSqrt(s1LenSq);
            s1x *= s1Inv; s1y *= s1Inv; s1z *= s1Inv;
        }
        // side2 = dir x side1
        float s2x = dy * s1z - dz * s1y;
        float s2y = dz * s1x - dx * s1z;
        float s2z = dx * s1y - dy * s1x;
        float s2LenSq = s2x * s2x + s2y * s2y + s2z * s2z;
        if (s2LenSq > 1e-6F) {
            float s2Inv = w * Mth.invSqrt(s2LenSq);
            s2x *= s2Inv; s2y *= s2Inv; s2z *= s2Inv;
        }

        float a0x = x0 + s1x + s2x, a0y = y0 + s1y + s2y, a0z = z0 + s1z + s2z;
        float a1x = x0 - s1x + s2x, a1y = y0 - s1y + s2y, a1z = z0 - s1z + s2z;
        float a2x = x0 - s1x - s2x, a2y = y0 - s1y - s2y, a2z = z0 - s1z - s2z;
        float a3x = x0 + s1x - s2x, a3y = y0 + s1y - s2y, a3z = z0 + s1z - s2z;

        float b0x = x1 + s1x + s2x, b0y = y1 + s1y + s2y, b0z = z1 + s1z + s2z;
        float b1x = x1 - s1x + s2x, b1y = y1 - s1y + s2y, b1z = z1 - s1z + s2z;
        float b2x = x1 - s1x - s2x, b2y = y1 - s1y - s2y, b2z = z1 - s1z - s2z;
        float b3x = x1 + s1x - s2x, b3y = y1 + s1y - s2y, b3z = z1 + s1z - s2z;

        vc.addVertex(pose, a0x, a0y, a0z).setColor(r, g, b, a);
        vc.addVertex(pose, a1x, a1y, a1z).setColor(r, g, b, a);
        vc.addVertex(pose, b1x, b1y, b1z).setColor(r, g, b, a);
        vc.addVertex(pose, b0x, b0y, b0z).setColor(r, g, b, a);

        vc.addVertex(pose, a1x, a1y, a1z).setColor(r, g, b, a);
        vc.addVertex(pose, a2x, a2y, a2z).setColor(r, g, b, a);
        vc.addVertex(pose, b2x, b2y, b2z).setColor(r, g, b, a);
        vc.addVertex(pose, b1x, b1y, b1z).setColor(r, g, b, a);

        vc.addVertex(pose, a2x, a2y, a2z).setColor(r, g, b, a);
        vc.addVertex(pose, a3x, a3y, a3z).setColor(r, g, b, a);
        vc.addVertex(pose, b3x, b3y, b3z).setColor(r, g, b, a);
        vc.addVertex(pose, b2x, b2y, b2z).setColor(r, g, b, a);

        vc.addVertex(pose, a3x, a3y, a3z).setColor(r, g, b, a);
        vc.addVertex(pose, a0x, a0y, a0z).setColor(r, g, b, a);
        vc.addVertex(pose, b0x, b0y, b0z).setColor(r, g, b, a);
        vc.addVertex(pose, b3x, b3y, b3z).setColor(r, g, b, a);
    }

    private static void emitSimpleLineQuad(VertexConsumer vc, PoseStack.Pose pose,
                                           float x0, float y0, float z0,
                                           float x1, float y1, float z1,
                                           float hw, int r, int g, int b, int a) {
        emitRibbonLineQuad(vc, pose, x0, y0, z0, x1, y1, z1, hw, r, g, b, a);
    }

    private static void renderEarsEffect(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                         ModelPart anchor, ResourceLocation earTex,
                                         JSRendererProxies.EffectSnapshot snap, int argb, boolean emissive) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        float inset = (float) snap.inset;
        float angle = (float) snap.angle;
        poseStack.pushPose();
        anchor.translateAndRotate(poseStack);
        VertexConsumer vc = buffer.getBuffer(emissive
                ? HeroRenderTypes.emissiveTranslucent(earTex)
                : RenderType.entityCutoutNoCull(earTex));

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

    /**
     * Exact 1.7.10 {@code HeroEffectChest}: 9-quad 3-tier bevelled bust + 1.1F outer jacket layer
     * with {@code yOffset + 20} (base) / {@code + 16} (jacket) UVs on a 64x64 texture atlas.
     */
    private static void renderChestEffect(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                          ModelPart bodyPart, ResourceLocation chestTex,
                                          JSRendererProxies.EffectSnapshot snap, int argb, boolean emissive) {
        float extrude = (float) snap.extrude;
        if (Math.abs(extrude) < 1e-4F) return;
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        float yOffset = (float) snap.offsetY;

        poseStack.pushPose();
        bodyPart.translateAndRotate(poseStack);
        VertexConsumer vc = buffer.getBuffer(emissive
                ? HeroRenderTypes.emissiveTranslucent(chestTex)
                : RenderType.entityTranslucent(chestTex));

        // Base 9-quad 3-tier bevelled bust
        emitChestLayer(vc, poseStack.last(), yOffset, extrude, yOffset + 20.0F, r, g, b, a, packedLight);

        // Outer jacket layer (scaled 1.1F around body pivot, shifted -0.5px Y, texY + 16)
        poseStack.translate(bodyPart.x * 0.0625F, bodyPart.y * 0.0625F, bodyPart.z * 0.0625F);
        poseStack.scale(1.1F, 1.1F, 1.1F);
        poseStack.translate(-bodyPart.x * 0.0625F, -bodyPart.y * 0.0625F, -bodyPart.z * 0.0625F);
        poseStack.translate(0.0F, -0.5F * 0.0625F, 0.0F);
        emitChestLayer(vc, poseStack.last(), yOffset, extrude, yOffset + 20.0F + 16.0F, r, g, b, a, packedLight);

        poseStack.popPose();
    }

    private static void emitChestLayer(VertexConsumer vc, PoseStack.Pose pose,
                                       float yOffset, float extrude, float defTexY,
                                       int r, int g, int b, int a, int light) {
        final float defTexWidth = 6.0F;
        final float defTexX = 20.0F + (8.0F - defTexWidth) / 2.0F;
        final float sideTexW = 4.0F - defTexWidth / 2.0F;
        final float leftX = -(sideTexW + defTexWidth) / 2.0F;
        final float rightX = (sideTexW + defTexWidth) / 2.0F;
        final float rightTexX = 28.0F - (8.0F - defTexWidth) / 2.0F;
        final float h = 2.0F;

        // Tier 1 (top bevel)
        float y = yOffset;
        float ty = defTexY;
        emitChestQuad(vc, pose,  defTexWidth / 2.0F, y, -2.0F,          defTexX + defTexWidth, ty,
                                -defTexWidth / 2.0F, y, -2.0F,          defTexX, ty,
                                -defTexWidth / 2.0F, y + h, -2.0F - extrude, defTexX, ty + h,
                                 defTexWidth / 2.0F, y + h, -2.0F - extrude, defTexX + defTexWidth, ty + h, r, g, b, a, light);
        emitChestQuad(vc, pose,  sideTexW / 2.0F + leftX, y, -2.0F,          20.0F + sideTexW, ty,
                                -sideTexW / 2.0F + leftX, y, -2.0F,          20.0F, ty,
                                -sideTexW / 2.0F + leftX, y + h, -2.0F,      20.0F, ty + h,
                                 sideTexW / 2.0F + leftX, y + h, -2.0F - extrude, 20.0F + sideTexW, ty + h, r, g, b, a, light);
        emitChestQuad(vc, pose, -sideTexW / 2.0F + rightX, y, -2.0F,         rightTexX, ty,
                                -sideTexW / 2.0F + rightX, y + h, -2.0F - extrude, rightTexX, ty + h,
                                 sideTexW / 2.0F + rightX, y + h, -2.0F,     rightTexX + sideTexW, ty + h,
                                 sideTexW / 2.0F + rightX, y, -2.0F,         rightTexX + sideTexW, ty, r, g, b, a, light);

        // Tier 2 (middle front plateau)
        y += 2.0F;
        ty += 2.0F;
        emitChestQuad(vc, pose,  defTexWidth / 2.0F, y, -2.0F - extrude,     defTexX + defTexWidth, ty,
                                -defTexWidth / 2.0F, y, -2.0F - extrude,     defTexX, ty,
                                -defTexWidth / 2.0F, y + h, -2.0F - extrude, defTexX, ty + h,
                                 defTexWidth / 2.0F, y + h, -2.0F - extrude, defTexX + defTexWidth, ty + h, r, g, b, a, light);
        emitChestQuad(vc, pose,  sideTexW / 2.0F + leftX, y, -2.0F - extrude,     20.0F + sideTexW, ty,
                                -sideTexW / 2.0F + leftX, y, -2.0F,               20.0F, ty,
                                -sideTexW / 2.0F + leftX, y + h, -2.0F,           20.0F, ty + h,
                                 sideTexW / 2.0F + leftX, y + h, -2.0F - extrude, 20.0F + sideTexW, ty + h, r, g, b, a, light);
        emitChestQuad(vc, pose, -sideTexW / 2.0F + rightX, y, -2.0F - extrude,    rightTexX, ty,
                                -sideTexW / 2.0F + rightX, y + h, -2.0F - extrude, rightTexX, ty + h,
                                 sideTexW / 2.0F + rightX, y + h, -2.0F,          rightTexX + sideTexW, ty + h,
                                 sideTexW / 2.0F + rightX, y, -2.0F,              rightTexX + sideTexW, ty, r, g, b, a, light);

        // Tier 3 (bottom bevel)
        y += 2.0F;
        ty += 2.0F;
        emitChestQuad(vc, pose,  defTexWidth / 2.0F, y, -2.0F - extrude, defTexX + defTexWidth, ty,
                                -defTexWidth / 2.0F, y, -2.0F - extrude, defTexX, ty,
                                -defTexWidth / 2.0F, y + h, -2.0F,       defTexX, ty + h,
                                 defTexWidth / 2.0F, y + h, -2.0F,       defTexX + defTexWidth, ty + h, r, g, b, a, light);
        emitChestQuad(vc, pose, -sideTexW / 2.0F + leftX, y, -2.0F,               20.0F, ty,
                                -sideTexW / 2.0F + leftX, y + h, -2.0F,           20.0F, ty + h,
                                 sideTexW / 2.0F + leftX, y + h, -2.0F,           20.0F + sideTexW, ty + h,
                                 sideTexW / 2.0F + leftX, y, -2.0F - extrude,     20.0F + sideTexW, ty, r, g, b, a, light);
        emitChestQuad(vc, pose,  sideTexW / 2.0F + rightX, y, -2.0F,              rightTexX + sideTexW, ty,
                                -sideTexW / 2.0F + rightX, y, -2.0F - extrude,    rightTexX, ty,
                                -sideTexW / 2.0F + rightX, y + h, -2.0F,          rightTexX, ty + h,
                                 sideTexW / 2.0F + rightX, y + h, -2.0F,          rightTexX + sideTexW, ty + h, r, g, b, a, light);
    }

    private static void emitChestQuad(VertexConsumer vc, PoseStack.Pose pose,
                                      float x0, float y0, float z0, float u0, float v0,
                                      float x1, float y1, float z1, float u1, float v1,
                                      float x2, float y2, float z2, float u2, float v2,
                                      float x3, float y3, float z3, float u3, float v3,
                                      int r, int g, int b, int a, int light) {
        final float s = 0.0625F;
        final float inv = 1.0F / 64.0F;
        vc.addVertex(pose, x0 * s, y0 * s, z0 * s).setColor(r, g, b, a).setUv(u0 * inv, v0 * inv).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x1 * s, y1 * s, z1 * s).setColor(r, g, b, a).setUv(u1 * inv, v1 * inv).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x2 * s, y2 * s, z2 * s).setColor(r, g, b, a).setUv(u2 * inv, v2 * inv).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x3 * s, y3 * s, z3 * s).setColor(r, g, b, a).setUv(u3 * inv, v3 * inv).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
    }

    private static void renderAntennaeEffect(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                             ModelPart anchor, ResourceLocation suitTex, ResourceLocation suitLightsTex,
                                             JSRendererProxies.EffectSnapshot snap,
                                             int argb, float alpha, float ageInTicks) {
        int segs = Math.max(1, Math.min(16, snap.segments));
        float angleDeg = (float) snap.angle;
        float segAngleRad = (float) Math.toRadians(angleDeg / segs);
        float segLen = (8.0F / segs) / 16.0F;

        poseStack.pushPose();
        anchor.translateAndRotate(poseStack);
        if (suitTex != null || suitLightsTex != null) {
            int a = (argb >>> 24) & 0xFF;
            int r = (argb >>> 16) & 0xFF;
            int g = (argb >>> 8) & 0xFF;
            int b = argb & 0xFF;
            poseStack.translate(-0.25F, -0.5F, -(float) (snap.offset / 16.0));
            if (suitTex != null) {
                poseStack.pushPose();
                drawAntennaeSegments(buffer.getBuffer(RenderType.entityCutoutNoCull(suitTex)), poseStack, segs, segAngleRad, segLen, r, g, b, a, packedLight);
                poseStack.popPose();
            }
            if (suitLightsTex != null) {
                poseStack.pushPose();
                drawAntennaeSegments(buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(suitLightsTex)), poseStack, segs, segAngleRad, segLen, r, g, b, a, LightTexture.FULL_BRIGHT);
                poseStack.popPose();
            }
        } else {
            int rgb = snap.colorSet ? snap.colorRgb : 0x2B72D6;
            int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
            int a = Math.round(Mth.clamp(alpha, 0.05F, 1.0F) * 255.0F);
            float sway = Mth.sin(ageInTicks * 0.22F) * 0.03F;
            float spreadX = (float) Math.max(0.06, snap.offset / 16.0);
            VertexConsumer vc = buffer.getBuffer(HeroRenderTypes.emissiveColorQuads());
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
                    emitRibbonLineQuad(vc, pose, px, py, pz, nx, ny, nz, 0.018F * (1.0F - t * 0.45F), r, g, b, a);
                    px = nx;
                    py = ny;
                    pz = nz;
                }
            }
        }
        poseStack.popPose();
    }

    private static void drawAntennaeSegments(VertexConsumer vc, PoseStack poseStack,
                                             int segs, float segAngleRad, float segLen,
                                             int r, int g, int b, int a, int light) {
        float u0 = 56.0F / 64.0F;
        float u1 = 64.0F / 64.0F;
        float vStep = (8.0F / segs) / 64.0F;
        for (int i = 0; i < segs; i++) {
            poseStack.mulPose(Axis.XP.rotation(segAngleRad));
            float vBot = (8.0F - (8.0F / segs) * i) / 64.0F;
            float vTop = vBot - vStep;
            PoseStack.Pose pose = poseStack.last();
            vc.addVertex(pose, 0.5F, -segLen, 0.0F).setColor(r, g, b, a).setUv(u0, vTop).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
            vc.addVertex(pose, 0.5F, 0.0F, 0.0F).setColor(r, g, b, a).setUv(u0, vBot).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
            vc.addVertex(pose, 0.0F, 0.0F, 0.0F).setColor(r, g, b, a).setUv(u1, vBot).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
            vc.addVertex(pose, 0.0F, -segLen, 0.0F).setColor(r, g, b, a).setUv(u1, vTop).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
            poseStack.translate(0.0F, -segLen, 0.0F);
        }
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
        poseStack.translate(offX, -0.02F + offY, 0.1575F + offZ);
        if (scaleX != 1.0F || scaleY != 1.0F || scaleZ != 1.0F) {
            poseStack.scale(scaleX, scaleY, scaleZ);
        }

        int rgb = (snap != null && snap.colorSet) ? (snap.colorRgb & 0xFFFFFF) : 0xFFFFFF;
        int cr = (rgb >> 16) & 0xFF, cg = (rgb >> 8) & 0xFF, cb = rgb & 0xFF;
        int a = Math.round(Mth.clamp(alpha, 0.0F, 1.0F) * 255.0F);
        float maxU = Math.min(0.5F, widthPx / 64.0F);
        float maxV = Math.min(1.0F, lengthPx / 32.0F);

        // Try loading explicit .mesh.json if provided (e.g. external heropacks)
        CapeMeshData meshData = null;
        if (snap != null && snap.mesh instanceof JSRendererProxies.JSResource mr && mr.key != null && !mr.key.isEmpty()) {
            meshData = loadCapeMeshJson(mr.key, maxU);
        }

        float horizSpeed = 0.0F;
        if (entity != null) {
            Vec3 delta = new Vec3(entity.getX() - entity.xo, entity.getY() - entity.yo, entity.getZ() - entity.zo);
            horizSpeed = (float) Math.min(1.5, delta.horizontalDistance() * 3.0);
        }
        float physFlutter = 0.0F;
        float physFlare = 0.0F;
        float unfold = 0.0F;
        if (snap != null && snap.meshHasMapData) {
            physFlutter = (float) snap.meshFlutter;
            physFlare = (float) snap.meshFlare;
            unfold = (float) Mth.clamp(snap.meshUnfold, 0.0, 1.0);
        } else if (snap != null && snap.capePhysics != null && entity != null) {
            physFlutter = (float) snap.capePhysics.getFlutter(JSEntity.wrap(entity));
            physFlare = (float) snap.capePhysics.getFlare(JSEntity.wrap(entity));
        }
        if (snap != null && snap.rigid > unfold) {
            unfold = (float) Mth.clamp(snap.rigid, 0.0, 1.0);
        }

        float gliderFold = 1.0F - Math.min(unfold * 2.0F, 1.0F);
        float gliderSpread = Mth.clamp((unfold - 0.5F) * 2.0F, 0.0F, 1.0F);

        float flutter = Mth.sin(ageInTicks * 0.25F) * (3.0F + horizSpeed * 7.0F) + physFlutter * 18.0F;
        float baseTilt = 6.0F + horizSpeed * 38.0F + physFlare * 28.0F;
        if (data != null && data.getBool("fiskheroes:flying")) {
            baseTilt = Math.max(baseTilt, 26.0F + data.getFloat("fiskheroes:flight_boost_timer") * 25.0F);
        }
        if (data != null && data.getBool("fiskheroes:gliding")) {
            baseTilt = 68.0F;
        }
        float finalTilt = Mth.clamp((baseTilt + flutter) * gliderFold + 6.0F * gliderSpread, 4.0F, 82.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(finalTilt));

        VertexConsumer vc = buffer.getBuffer(alpha < 0.99F
                ? RenderType.entityTranslucent(capeTex)
                : RenderType.entityCutoutNoCull(capeTex));
        if (meshData != null && !meshData.quads().isEmpty()) {
            drawCapeMesh(vc, poseStack.last(), meshData, cr, cg, cb, a, packedLight);
            if (capeLights != null) {
                drawCapeMesh(buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(capeLights)), poseStack.last(),
                        meshData, cr, cg, cb, a, LightTexture.FULL_BRIGHT);
            }
        } else {
            drawCapeGeometry(vc, poseStack.last(), widthPx, lengthPx, maxU, maxV,
                    gliderFold, gliderSpread, ageInTicks, cr, cg, cb, a, packedLight);
            if (capeLights != null) {
                drawCapeGeometry(buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(capeLights)), poseStack.last(),
                        widthPx, lengthPx, maxU, maxV,
                        gliderFold, gliderSpread, ageInTicks, cr, cg, cb, a, LightTexture.FULL_BRIGHT);
            }
        }
        poseStack.popPose();
    }

    private static CapeMeshData loadCapeMeshJson(String rawKey, float fallbackMaxU) {
        if (rawKey == null || rawKey.isEmpty()) return new CapeMeshData(List.of(), fallbackMaxU);
        return CAPE_MESH_CACHE.computeIfAbsent(rawKey.toLowerCase(Locale.ROOT), key -> {
            List<CapeMeshQuad> quads = new ArrayList<>();
            float maxU = fallbackMaxU;
            try {
                int colon = key.indexOf(':');
                String domain = colon > 0 ? key.substring(0, colon) : "fiskheroes";
                String p = colon > 0 ? key.substring(colon + 1) : key;
                String json = null;
                String[] candidates = {
                        "models/meshes/" + p,
                        "models/meshes/" + p + ".json",
                        "models/capes/" + p,
                        "models/capes/" + p + ".json",
                        p
                };
                for (String c : candidates) {
                    json = HeroPackResourceIndex.INSTANCE.readString(domain, c);
                    if (json != null) break;
                }
                if (json == null) return new CapeMeshData(List.of(), fallbackMaxU);
                JsonObject obj = JsonParser.parseString(HeroPackResourceIndex.stripBom(json)).getAsJsonObject();
                if (obj.has("maxU") && obj.get("maxU").isJsonPrimitive()) {
                    maxU = obj.get("maxU").getAsFloat();
                }
                if (obj.has("quads") && obj.get("quads").isJsonArray()) {
                    for (JsonElement qe : obj.getAsJsonArray("quads")) {
                        if (!qe.isJsonObject()) continue;
                        JsonObject qo = qe.getAsJsonObject();
                        if (!qo.has("pos") || !qo.has("uv")) continue;
                        JsonArray pa = qo.getAsJsonArray("pos");
                        JsonArray ua = qo.getAsJsonArray("uv");
                        if (pa.size() < 4 || ua.size() < 4) continue;
                        float[][] pos = new float[4][3];
                        float[][] uv = new float[4][2];
                        for (int i = 0; i < 4; i++) {
                            JsonArray p3 = pa.get(i).getAsJsonArray();
                            JsonArray u2 = ua.get(i).getAsJsonArray();
                            pos[i][0] = p3.get(0).getAsFloat() * 0.0625F;
                            pos[i][1] = p3.get(1).getAsFloat() * 0.0625F;
                            pos[i][2] = p3.get(2).getAsFloat() * 0.0625F;
                            uv[i][0] = u2.get(0).getAsFloat();
                            uv[i][1] = u2.get(1).getAsFloat();
                        }
                        quads.add(new CapeMeshQuad(pos, uv, 0, 0, 1));
                    }
                }
            } catch (Throwable ignored) {}
            return new CapeMeshData(quads, maxU);
        });
    }

    private static void drawCapeMesh(VertexConsumer vc, PoseStack.Pose pose, CapeMeshData mesh,
                                     int r, int g, int b, int a, int light) {
        float maxU = mesh.maxU();
        for (CapeMeshQuad q : mesh.quads()) {
            // Front face
            for (int i = 0; i < 4; i++) {
                vc.addVertex(pose, q.pos[i][0], q.pos[i][1], q.pos[i][2])
                        .setColor(r, g, b, a).setUv(q.uv[i][0], q.uv[i][1])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, q.nx, q.ny, q.nz);
            }
            // Back face (reversed winding, UV shifted +maxU for two-tone inner lining)
            for (int i = 3; i >= 0; i--) {
                vc.addVertex(pose, q.pos[i][0], q.pos[i][1], q.pos[i][2])
                        .setColor(r, g, b, a).setUv(q.uv[i][0] + maxU, q.uv[i][1])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, -q.nx, -q.ny, -q.nz);
            }
        }
    }

    private static void drawCapeGeometry(VertexConsumer vc, PoseStack.Pose pose,
                                         float widthPx, float lengthPx, float maxU, float maxV,
                                         float gliderFold, float gliderSpread, float ageInTicks,
                                         int r, int g, int b, int a, int light) {
        final float s = 0.0625F;
        if (gliderSpread <= 0.01F) {
            // Flowing curved cape (6 smooth segments with front + back lining UV offset +maxU)
            float halfW = (widthPx * s) * 0.5F;
            float segLen = (lengthPx * s) / 6.0F;
            for (int seg = 0; seg < 6; seg++) {
                float y0 = seg * segLen;
                float y1 = (seg + 1) * segLen;
                float z0 = seg * 0.014F + Mth.sin(ageInTicks * 0.28F - seg * 0.55F) * 0.016F * seg;
                float z1 = (seg + 1) * 0.014F + Mth.sin(ageInTicks * 0.28F - (seg + 1) * 0.55F) * 0.016F * (seg + 1);
                float v0 = (maxV / 6.0F) * seg;
                float v1 = (maxV / 6.0F) * (seg + 1);
                float w0 = halfW * (1.0F + seg * 0.03F);
                float w1 = halfW * (1.0F + (seg + 1) * 0.03F);

                // Front face
                vc.addVertex(pose,  w0, y0, z0).setColor(r, g, b, a).setUv(0.0F, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
                vc.addVertex(pose,  w1, y1, z1).setColor(r, g, b, a).setUv(0.0F, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
                vc.addVertex(pose, -w1, y1, z1).setColor(r, g, b, a).setUv(maxU, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
                vc.addVertex(pose, -w0, y0, z0).setColor(r, g, b, a).setUv(maxU, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);

                // Back face (inner lining UV shifted by +maxU)
                vc.addVertex(pose, -w1, y1, z1).setColor(r, g, b, a).setUv(maxU, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
                vc.addVertex(pose,  w1, y1, z1).setColor(r, g, b, a).setUv(maxU * 2.0F, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
                vc.addVertex(pose,  w0, y0, z0).setColor(r, g, b, a).setUv(maxU * 2.0F, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
                vc.addVertex(pose, -w0, y0, z0).setColor(r, g, b, a).setUv(maxU, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
            }
        } else {
            // Exact 1.7.10 HeroEffectCape Batman glider wing unfold with front + back +maxU lining
            float width = widthPx * s;
            float fn = 1.0F - gliderSpread;
            float fm = gliderSpread;
            float[] yRow = {0.0F, lengthPx * 0.3F * s, lengthPx * (1.0F - 0.4F * fm) * s, lengthPx * (1.0F - 0.1F * fm) * s, lengthPx * (1.0F + 0.4F * fm) * s};
            float[] xRow = {
                    width * 0.5F * fn + width * 2.75F * fm,
                    width * 0.5F * fn + width * 2.25F * fm,
                    width * 0.5F * fn + width * 0.9F * fm,
                    width * 0.5F * fn + width * 0.25F * fm,
                    width * 0.5F * fn
            };
            float[] vRow = {0.0F, maxV * 0.3F, maxV * (1.0F - 0.4F * fm), maxV * (1.0F - 0.1F * fm), maxV};
            float yTopOuter = -0.4F * fm;
            float uHalf = maxU * 0.5F;

            for (int seg = 0; seg < 4; seg++) {
                float ytOut = seg == 0 ? yTopOuter : yRow[seg];
                float ybOut = yRow[seg + 1];
                float ytIn = yRow[seg];
                float ybIn = yRow[seg + 1];
                float xtOut = xRow[seg];
                float xbOut = xRow[seg + 1];

                // Right wing front
                vc.addVertex(pose, xtOut, ytOut, 0.0F).setColor(r, g, b, a).setUv(0.0F, vRow[seg]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
                vc.addVertex(pose, xbOut, ybOut, 0.0F).setColor(r, g, b, a).setUv(0.0F, vRow[seg + 1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
                vc.addVertex(pose, 0.0F,  ybIn,  0.0F).setColor(r, g, b, a).setUv(uHalf, vRow[seg + 1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
                vc.addVertex(pose, 0.0F,  ytIn,  0.0F).setColor(r, g, b, a).setUv(uHalf, vRow[seg]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
                // Left wing front
                vc.addVertex(pose, 0.0F,   ytIn,  0.0F).setColor(r, g, b, a).setUv(uHalf, vRow[seg]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
                vc.addVertex(pose, 0.0F,   ybIn,  0.0F).setColor(r, g, b, a).setUv(uHalf, vRow[seg + 1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
                vc.addVertex(pose, -xbOut, ybOut, 0.0F).setColor(r, g, b, a).setUv(maxU, vRow[seg + 1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);
                vc.addVertex(pose, -xtOut, ytOut, 0.0F).setColor(r, g, b, a).setUv(maxU, vRow[seg]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, 1);

                // Right wing back (+maxU inner lining)
                vc.addVertex(pose, 0.0F,  ybIn,  0.0F).setColor(r, g, b, a).setUv(maxU + uHalf, vRow[seg + 1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
                vc.addVertex(pose, xbOut, ybOut, 0.0F).setColor(r, g, b, a).setUv(maxU, vRow[seg + 1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
                vc.addVertex(pose, xtOut, ytOut, 0.0F).setColor(r, g, b, a).setUv(maxU, vRow[seg]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
                vc.addVertex(pose, 0.0F,  ytIn,  0.0F).setColor(r, g, b, a).setUv(maxU + uHalf, vRow[seg]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
                // Left wing back (+maxU inner lining)
                vc.addVertex(pose, -xtOut, ytOut, 0.0F).setColor(r, g, b, a).setUv(maxU * 2.0F, vRow[seg]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
                vc.addVertex(pose, -xbOut, ybOut, 0.0F).setColor(r, g, b, a).setUv(maxU * 2.0F, vRow[seg + 1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
                vc.addVertex(pose, 0.0F,   ybIn,  0.0F).setColor(r, g, b, a).setUv(maxU + uHalf, vRow[seg + 1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
                vc.addVertex(pose, 0.0F,   ytIn,  0.0F).setColor(r, g, b, a).setUv(maxU + uHalf, vRow[seg]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
            }
        }
    }

    /**
     * Articulated 8-panel mechanical/feathered Falcon wings (1:1 port of 1.7.10 {@code ModelFalconWings}),
     * with optional {@code .fsk} wing animation via {@link FskModelRunner#runWingAnimation}.
     */
    public static void renderFalconWings(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                         ModelPart anchorPart, ResourceLocation wingsTex, ResourceLocation lightsTex,
                                         float wings, float shield, float yOffset, float alpha, int argb,
                                         float scaleX, float scaleY, float scaleZ, boolean glowOnly) {
        renderFalconWings(poseStack, buffer, packedLight, null, 0.0F, null, anchorPart, wingsTex, lightsTex,
                wings, shield, yOffset, alpha, argb, scaleX, scaleY, scaleZ, glowOnly);
    }

    public static void renderFalconWings(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                         LivingEntity entity, float partialTick, JSRendererProxies.EffectSnapshot snap,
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

        // H4 fix: evaluate bound .fsk wing animation when present
        float[] wingVars = null;
        if (snap != null && snap.boundAnimation != null && snap.boundAnimation.key != null && !snap.boundAnimation.key.isEmpty() && entity != null) {
            wingVars = new float[12];
            JSRendererProxies.AnimationData animData = new JSRendererProxies.AnimationData();
            if (snap.boundAnimation.dataFunc != null) {
                try {
                    snap.boundAnimation.dataFunc.call(null, JSEntity.wrap(entity), animData);
                } catch (Throwable ignored) {}
            } else {
                animData.load(wings);
            }
            FskModelRunner.runWingAnimation(snap.boundAnimation.key, entity, partialTick, animData, wingVars);
        }

        poseStack.pushPose();
        anchorPart.translateAndRotate(poseStack);
        if (scaleX != 1.0F || scaleY != 1.0F || scaleZ != 1.0F) {
            poseStack.scale(scaleX, scaleY, scaleZ);
        }
        if (glowOnly) {
            if (wingsTex != null) {
                VertexConsumer vc = buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(wingsTex));
                renderFalconWingSide(poseStack, vc, 1, wings, 0.0F, yOffset, wingS, r, g, b, a, LightTexture.FULL_BRIGHT, wingVars);
                renderFalconWingSide(poseStack, vc, 0, wings, shield, yOffset, rightS, r, g, b, a, LightTexture.FULL_BRIGHT, wingVars);
            }
        } else {
            if (wingsTex != null) {
                VertexConsumer vc = buffer.getBuffer(alpha < 0.99F
                        ? RenderType.entityTranslucent(wingsTex)
                        : RenderType.entityCutoutNoCull(wingsTex));
                renderFalconWingSide(poseStack, vc, 1, wings, 0.0F, yOffset, wingS, r, g, b, a, packedLight, wingVars);
                renderFalconWingSide(poseStack, vc, 0, wings, shield, yOffset, rightS, r, g, b, a, packedLight, wingVars);
            }
            if (lightsTex != null) {
                VertexConsumer lvc = buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(lightsTex));
                renderFalconWingSide(poseStack, lvc, 1, wings, 0.0F, yOffset, wingS, 255, 255, 255, a, LightTexture.FULL_BRIGHT, wingVars);
                renderFalconWingSide(poseStack, lvc, 0, wings, shield, yOffset, rightS, 255, 255, 255, a, LightTexture.FULL_BRIGHT, wingVars);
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
            VertexConsumer lvc = buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(lightsTex));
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
                                             int r, int g, int b, int a, int light, float[] wingVars) {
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

        if (wingVars != null && wingVars.length >= 10) {
            int base = (side == 0) ? 0 : 5;
            float flexY = wingVars[base];
            float flexZ = wingVars[base + 1];
            float rotX = wingVars[base + 2];
            float rotY = wingVars[base + 3];
            float rotZ = wingVars[base + 4];
            segRotX[0] += rotX;
            segRotY[0] += rotY;
            segRotZ[0] += rotZ;
            for (int seg = 1; seg < 8; seg++) {
                segRotY[seg] += flexY * 0.25F;
                segRotZ[seg] += flexZ * 0.25F;
            }
        }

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
            VertexConsumer lvc = buffer.getBuffer(HeroRenderTypes.emissiveTranslucent(lightsTex));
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
                // Triangle 1 front & back (back face UV shifted +uMax for inner surface)
                emitTriQuad(vc, pose, r1, r2, rm, 0.0F, 0.0F, 0.0F, vMax, uMid, vMax, n.x, n.y, n.z, a, light);
                emitTriQuad(vc, pose, rm, r2, r1, uMid + uMax, vMax, uMax, vMax, uMax, 0.0F, -n.x, -n.y, -n.z, a, light);
                // Triangle 2 front & back (back face UV shifted +uMax)
                emitTriQuad(vc, pose, rm, p, r1, uMid, vMax, uMax, vMax, 0.0F, 0.0F, n.x, n.y, n.z, a, light);
                emitTriQuad(vc, pose, r1, p, rm, uMax, 0.0F, uMax + uMax, vMax, uMid + uMax, vMax, -n.x, -n.y, -n.z, a, light);
            } else {
                emitTriQuad(vc, pose, r1, r2, p, 0.0F, 0.0F, 0.0F, vMax, uMax, vMax, n.x, n.y, n.z, a, light);
                emitTriQuad(vc, pose, p, r2, r1, uMax + uMax, vMax, uMax, vMax, uMax, 0.0F, -n.x, -n.y, -n.z, a, light);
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
