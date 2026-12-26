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
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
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
import org.openjdk.nashorn.api.scripting.JSObject;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Replaces vanilla 64x32 armor rendering for all FiskHeroes suits:
 * renders authentic 64x64 dual-layer {@link HeroSuitModel} passes (base + emissive lights),
 * obeys per-hero JS {@code showModel(...)} masks, evaluates dynamic {@code render(...)} effects
 * (`overlay`, `glowerlay`, `arm_overlay`, `shield`, Tabula `.tbl` `model`, `booster`, `metal_heat`,
 * `opening_mask`, `vibration`, `ears`, `chest`, `lines`, `antennae`, flowing 3D `cape`,
 * `wingsuit`/`wings`, and `equipped_item`).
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

    private final HeroSuitModel innerSuitModel;
    private final HeroSuitModel outerSuitModel;
    private final HeroSuitModel overlaySuitModel;

    public HeroSuitLayer(RenderLayerParent<T, M> parent) {
        super(parent);
        this.innerSuitModel = new HeroSuitModel(0.14F, 0.50F);
        this.outerSuitModel = new HeroSuitModel(0.22F, 0.60F);
        this.overlaySuitModel = new HeroSuitModel(0.28F, 0.66F);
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

        for (int slotIdx : RENDER_SLOT_ORDER) {
            ItemStack stack = entity.getItemBySlot(EQUIP_SLOTS[slotIdx]);
            if (stack.isEmpty() || !(stack.getItem() instanceof ItemHeroArmor)) continue;
            HeroIteration iter = ItemHeroArmor.get(stack);
            if (iter == null) continue;

            HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
            float specOpacity = spec != null ? spec.resolveOpacity(entity, 1.0F) : 1.0F;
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
            if (baseTex == null) {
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
                spec.invokeRender(entity, HeroRendererSpec.SLOT_NAMES[slotIdx], false);
                renderDynamicEffects(poseStack, buffer, packedLight, entity, data, spec, baseTex,
                        visibility, effectiveAlpha, partialTick, ageInTicks);
            }
        }

        if (chestSpec != null) {
            if (!hasExplicitCapeEffect) {
                ResourceLocation capeTex = chestSpec.resolveCapeTexture(entity);
                if (capeTex != null) {
                    renderHeroCape(poseStack, buffer, packedLight, entity, data, capeTex, ageInTicks,
                            chestEffectiveAlpha, 1.0F, 0.0F, 0.0F, 0.0F, null);
                }
            }
            if (!hasExplicitWingsEffect) {
                ResourceLocation wingsTex = chestSpec.resolveWingsTexture(entity);
                if (wingsTex != null && (data.getBool("fiskheroes:gliding") || data.getFloat("fiskheroes:gliding_timer") > 0.05F || data.getBool("fiskheroes:flying"))) {
                    float unfold = Math.max(data.getFloat("fiskheroes:gliding_timer"), data.getFloat("fiskheroes:flight_timer"));
                    if (unfold < 0.1F) unfold = 1.0F;
                    renderGliderWings(poseStack, buffer, packedLight, wingsTex, unfold,
                            chestEffectiveAlpha, 1.0F, 0.0F, 0.0F, 0.0F);
                }
            }
            if (chestIter != null && chestIter.hero != null) {
                renderEquippedItems(poseStack, buffer, packedLight, entity, chestIter, chestSpec);
            }
        }
    }

    private void renderDynamicEffects(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                      T entity, HeroEntityData data, HeroRendererSpec spec, ResourceLocation suitBaseTex,
                                      boolean[] visibility, float baseAlpha, float partialTick, float ageInTicks) {
        for (JSRendererProxies.JSEffect eff : spec.effects) {
            if (!eff.rendered || eff.opacity <= 0.01) continue;
            float alpha = (float) Math.max(0.0, Math.min(1.0, eff.opacity * baseAlpha));
            int argb = (Math.round(alpha * 255.0F) << 24) | (eff.color.value & 0xFFFFFF);

            if ("fiskheroes:overlay".equals(eff.type) || "fiskheroes:glowerlay".equals(eff.type)) {
                overlaySuitModel.copyFrom(getParentModel());
                overlaySuitModel.applyVisibility(visibility);
                ResourceLocation baseTex = spec.resolveTextureKey(eff.texture.baseKey, entity);
                ResourceLocation lightsTex = spec.resolveTextureKey(eff.texture.lightsKey, entity);
                if (baseTex != null) {
                    RenderType rt = "fiskheroes:glowerlay".equals(eff.type)
                            ? RenderType.eyes(baseTex)
                            : RenderType.entityTranslucent(baseTex);
                    int light = "fiskheroes:glowerlay".equals(eff.type) ? LightTexture.FULL_BRIGHT : packedLight;
                    overlaySuitModel.renderToBuffer(poseStack, buffer.getBuffer(rt), light, OverlayTexture.NO_OVERLAY, argb);
                }
                if (lightsTex != null) {
                    overlaySuitModel.renderToBuffer(poseStack, buffer.getBuffer(RenderType.eyes(lightsTex)),
                            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
                }
            } else if ("fiskheroes:arm_overlay".equals(eff.type)) {
                overlaySuitModel.copyFrom(getParentModel());
                overlaySuitModel.applyVisibility(visibility);
                boolean doRight = "BOTH".equalsIgnoreCase(eff.side) || !"LEFT".equalsIgnoreCase(eff.side);
                boolean doLeft = "BOTH".equalsIgnoreCase(eff.side) || "LEFT".equalsIgnoreCase(eff.side);
                if (doRight) {
                    HeroFirstPersonHandRenderer.renderArmOverlay(poseStack, buffer, packedLight, entity, spec, eff,
                            getParentModel().rightArm, true, overlaySuitModel, argb);
                }
                if (doLeft) {
                    HeroFirstPersonHandRenderer.renderArmOverlay(poseStack, buffer, packedLight, entity, spec, eff,
                            getParentModel().leftArm, false, overlaySuitModel, argb);
                }
            } else if ("fiskheroes:shield".equals(eff.type)) {
                ModelPart mp = resolveAnchorPart(eff.anchor.part);
                HeroFirstPersonHandRenderer.renderShieldEffect(poseStack, buffer, packedLight, entity, spec, eff, mp, false, argb);
                if (eff.mirror) {
                    ModelPart opp = resolveOppositePart(eff.anchor.part);
                    if (opp != null) {
                        HeroFirstPersonHandRenderer.renderShieldEffect(poseStack, buffer, packedLight, entity, spec, eff, opp, true, argb);
                    }
                }
            } else if ("fiskheroes:model".equals(eff.type) && eff.modelKey != null) {
                TabulaModel tbl = TabulaModelRegistry.INSTANCE.get(eff.modelKey);
                if (tbl == null) continue;
                poseStack.pushPose();
                applyAnchor(poseStack, eff.anchor.part);
                if (eff.offsetX != 0.0 || eff.offsetY != 0.0 || eff.offsetZ != 0.0) {
                    poseStack.translate((float) (eff.offsetX / 16.0), (float) (eff.offsetY / 16.0), (float) (eff.offsetZ / 16.0));
                }
                if (eff.rotX != 0.0) poseStack.mulPose(Axis.XP.rotationDegrees((float) eff.rotX));
                if (eff.rotY != 0.0) poseStack.mulPose(Axis.YP.rotationDegrees((float) eff.rotY));
                if (eff.rotZ != 0.0) poseStack.mulPose(Axis.ZP.rotationDegrees((float) eff.rotZ));
                if (eff.scale != 1.0 && eff.scale > 0.01) {
                    float s = (float) eff.scale;
                    poseStack.scale(s, s, s);
                }
                ResourceLocation baseTex = spec.resolveTextureKey(eff.texture.baseKey, entity);
                ResourceLocation lightsTex = spec.resolveTextureKey(eff.texture.lightsKey, entity);
                if (baseTex != null) {
                    tbl.render(poseStack, buffer.getBuffer(RenderType.entityTranslucent(baseTex)),
                            packedLight, OverlayTexture.NO_OVERLAY, argb);
                }
                if (lightsTex != null) {
                    tbl.render(poseStack, buffer.getBuffer(RenderType.eyes(lightsTex)),
                            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
                }
                poseStack.popPose();
            } else if ("fiskheroes:booster".equals(eff.type)) {
                ModelPart mp = resolveAnchorPart(eff.anchor.part);
                renderBoosterEffect(poseStack, buffer, eff, mp, false, alpha, ageInTicks);
                if (eff.mirror) {
                    ModelPart opp = resolveOppositePart(eff.anchor.part);
                    if (opp != null) {
                        renderBoosterEffect(poseStack, buffer, eff, opp, true, alpha, ageInTicks);
                    } else if ("body".equals(eff.anchor.part)) {
                        renderBoosterEffect(poseStack, buffer, eff, mp, true, alpha, ageInTicks);
                    }
                }
            } else if ("fiskheroes:metal_heat".equals(eff.type)) {
                float heat = data.getInterpolatedFloat("fiskheroes:metal_heat", partialTick);
                float heatAlpha = Mth.clamp((heat > 0.01F ? heat : (float) eff.opacity) * baseAlpha, 0.0F, 1.0F);
                if (heatAlpha > 0.01F) {
                    ResourceLocation heatTex = spec.resolveTextureKey(eff.texture.baseKey, entity);
                    if (heatTex == null) heatTex = suitBaseTex;
                    if (heatTex != null) {
                        overlaySuitModel.copyFrom(getParentModel());
                        overlaySuitModel.applyVisibility(visibility);
                        int heatArgb = (Math.round(heatAlpha * 215.0F) << 24) | 0xFF5A14;
                        overlaySuitModel.renderToBuffer(poseStack, buffer.getBuffer(RenderType.eyes(heatTex)),
                                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, heatArgb);
                    }
                }
            } else if ("fiskheroes:opening_mask".equals(eff.type)) {
                ResourceLocation maskTex = spec.resolveTextureKey(eff.texture.baseKey, entity);
                if (maskTex == null) maskTex = suitBaseTex;
                if (maskTex != null) {
                    float openProgress = (float) eff.progress;
                    if (openProgress <= 0.001F) {
                        openProgress = data.getInterpolatedFloat("fiskheroes:mask_open_timer2", partialTick);
                    }
                    openProgress = Mth.clamp(openProgress, 0.0F, 1.0F);
                    poseStack.pushPose();
                    getParentModel().head.translateAndRotate(poseStack);
                    poseStack.translate(0.0F, -0.5F, -0.25F);
                    poseStack.mulPose(Axis.XP.rotationDegrees(-openProgress * 92.0F));
                    poseStack.translate(0.0F, 0.5F, 0.25F);
                    float w = 0.255F;
                    float h = 0.255F;
                    float z = -0.265F;
                    VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(maskTex));
                    PoseStack.Pose pose = poseStack.last();
                    vc.addVertex(pose, -w, -0.505F, z).setColor(255, 255, 255, Math.round(alpha * 255.0F)).setUv(8.0F / 64.0F, 8.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, -1);
                    vc.addVertex(pose, w, -0.505F, z).setColor(255, 255, 255, Math.round(alpha * 255.0F)).setUv(16.0F / 64.0F, 8.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, -1);
                    vc.addVertex(pose, w, -0.505F + h * 2.0F, z).setColor(255, 255, 255, Math.round(alpha * 255.0F)).setUv(16.0F / 64.0F, 16.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, -1);
                    vc.addVertex(pose, -w, -0.505F + h * 2.0F, z).setColor(255, 255, 255, Math.round(alpha * 255.0F)).setUv(8.0F / 64.0F, 16.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, -1);
                    poseStack.popPose();
                }
            } else if ("fiskheroes:vibration".equals(eff.type)) {
                if (suitBaseTex != null) {
                    overlaySuitModel.copyFrom(getParentModel());
                    overlaySuitModel.applyVisibility(visibility);
                    VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(suitBaseTex));
                    int vibAlpha = Math.round(Mth.clamp(alpha * 0.28F, 0.05F, 0.45F) * 255.0F);
                    int vibColor = (vibAlpha << 24) | (eff.color.value & 0xFFFFFF);
                    for (int i = 0; i < 3; i++) {
                        float phase = ageInTicks * 2.8F + i * 2.1F;
                        float dx = Mth.sin(phase * 1.9F) * 0.055F;
                        float dz = Mth.cos(phase * 2.3F) * 0.045F;
                        poseStack.pushPose();
                        poseStack.translate(dx, 0.0F, dz);
                        overlaySuitModel.renderToBuffer(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, vibColor);
                        poseStack.popPose();
                    }
                }
            } else if ("fiskheroes:ears".equals(eff.type)) {
                ResourceLocation earTex = spec.resolveTextureKey(eff.texture.baseKey, entity);
                if (earTex == null) earTex = suitBaseTex;
                if (earTex != null) {
                    renderEarsEffect(poseStack, buffer, packedLight, earTex, eff, argb);
                }
            } else if ("fiskheroes:chest".equals(eff.type)) {
                ResourceLocation chestTex = spec.resolveTextureKey(eff.texture.baseKey, entity);
                if (chestTex == null) chestTex = suitBaseTex;
                if (chestTex != null) {
                    renderChestEffect(poseStack, buffer, packedLight, chestTex, eff, argb);
                }
            } else if ("fiskheroes:lines".equals(eff.type)) {
                ModelPart mp = resolveAnchorPart(eff.anchor.part);
                renderLinesEffect(poseStack, buffer, eff, mp, alpha, ageInTicks);
            } else if ("fiskheroes:antennae".equals(eff.type)) {
                renderAntennaeEffect(poseStack, buffer, packedLight, eff, alpha, ageInTicks);
            } else if ("fiskheroes:cape".equals(eff.type)) {
                ResourceLocation capeTex = spec.resolveTextureKey(eff.texture.baseKey, entity);
                if (capeTex == null) capeTex = spec.resolveCapeTexture(entity);
                if (capeTex != null) {
                    renderHeroCape(poseStack, buffer, packedLight, entity, data, capeTex, ageInTicks,
                            alpha, (float) (eff.scale > 0.01 ? eff.scale : 1.0),
                            (float) (eff.offsetX / 16.0), (float) (eff.offsetY / 16.0), (float) (eff.offsetZ / 16.0),
                            eff.capePhysics);
                }
            } else if ("fiskheroes:wingsuit".equals(eff.type) || "fiskheroes:wings".equals(eff.type)) {
                ResourceLocation wingsTex = spec.resolveTextureKey(eff.texture.baseKey, entity);
                if (wingsTex == null) wingsTex = spec.resolveWingsTexture(entity);
                if (wingsTex != null) {
                    float unfold = (float) Math.max(eff.unfold, eff.progress);
                    if (unfold <= 0.005F) continue;
                    renderGliderWings(poseStack, buffer, packedLight, wingsTex, unfold,
                            alpha, (float) (eff.scale > 0.01 ? eff.scale : 1.0),
                            (float) (eff.offsetX / 16.0), (float) (eff.offsetY / 16.0), (float) (eff.offsetZ / 16.0));
                }
            }
        }
    }

    public static void renderBoosterEffect(PoseStack poseStack, MultiBufferSource buffer,
                                           JSRendererProxies.JSEffect eff, ModelPart anchorPart,
                                           boolean mirrored, float alpha, float ageInTicks) {
        if (eff.progress <= 0.005 || alpha <= 0.01F || eff.scale <= 0.005) return;
        float progress = (float) Mth.clamp(eff.progress, 0.0, 1.5);
        float effScale = (float) eff.scale;
        float boostStretch = 1.0F + Math.max(0.0F, (float) eff.speedScale);

        int rgb = eff.color.set ? eff.color.value : 0xFFAA44;
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int outerA = Math.round(Mth.clamp(alpha * 0.72F * Math.min(1.0F, progress), 0.05F, 1.0F) * 255.0F);
        int coreA = Math.round(Mth.clamp(alpha * 0.95F * Math.min(1.0F, progress), 0.1F, 1.0F) * 255.0F);

        float flicker = 0.88F + 0.18F * Mth.sin(ageInTicks * (1.8F + (float) eff.flutter * 0.8F));
        float radius = (float) Math.max(0.015, eff.sizeX / 32.0) * effScale * progress;
        float length = (float) Math.max(0.03, eff.sizeY / 16.0) * effScale * progress * boostStretch * flicker;

        poseStack.pushPose();
        anchorPart.translateAndRotate(poseStack);
        float mx = mirrored ? -1.0F : 1.0F;
        poseStack.translate((float) (eff.offsetX / 16.0) * mx, (float) (eff.offsetY / 16.0), (float) (eff.offsetZ / 16.0));
        if (eff.rotX != 0.0) poseStack.mulPose(Axis.XP.rotationDegrees((float) eff.rotX));
        if (eff.rotY != 0.0) poseStack.mulPose(Axis.YP.rotationDegrees((float) eff.rotY * mx));
        if (eff.rotZ != 0.0) poseStack.mulPose(Axis.ZP.rotationDegrees((float) eff.rotZ * mx));

        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        PoseStack.Pose pose = poseStack.last();
        drawFlameCone(vc, pose, radius, length, r, g, b, outerA);
        drawFlameCone(vc, pose, radius * 0.52F, length * 0.72F, 255, 250, 225, coreA);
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
        if (eff.progress <= 0.005 || alpha <= 0.01F) return;
        float prog = (float) Mth.clamp(eff.progress, 0.0, 1.0);
        int rgb = eff.color.set ? eff.color.value : 0xFF9933;
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Math.round(Mth.clamp(alpha * prog * (float) eff.alpha, 0.05F, 1.0F) * 255.0F);
        float thick = (float) Math.max(0.012, eff.thickness * 0.018) * prog;

        poseStack.pushPose();
        anchorPart.translateAndRotate(poseStack);
        poseStack.translate((float) (eff.offsetX / 16.0), (float) (eff.offsetY / 16.0), (float) (eff.offsetZ / 16.0));
        if (eff.rotX != 0.0) poseStack.mulPose(Axis.XP.rotationDegrees((float) eff.rotX));
        if (eff.rotY != 0.0) poseStack.mulPose(Axis.YP.rotationDegrees((float) eff.rotY));
        if (eff.rotZ != 0.0) poseStack.mulPose(Axis.ZP.rotationDegrees((float) eff.rotZ));
        if (eff.scale != 1.0 && eff.scale > 0.01) {
            float s = (float) eff.scale;
            poseStack.scale(s, s, s);
        }

        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        PoseStack.Pose pose = poseStack.last();

        if (eff.shapeResource != null && !eff.shapeResource.lineEntries.isEmpty()) {
            for (double[] line : eff.shapeResource.lineEntries) {
                float x0 = (float) (line[0] / 16.0), y0 = (float) (line[1] / 16.0), z0 = (float) (line[2] / 16.0);
                float x1 = (float) (line[3] / 16.0), y1 = (float) (line[4] / 16.0), z1 = (float) (line[5] / 16.0);
                float hw = (float) Math.max(0.008, line[6] * 0.012);
                emitSimpleLineQuad(vc, pose, x0, y0, z0, x1, y1, z1, hw, r, g, b, a);
            }
        } else {
            // Subtle glowing rotating energy ring/glyph fallback
            float rad = 0.24F * (float) Math.max(0.4, eff.size);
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
        poseStack.popPose();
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

    private void renderEarsEffect(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                  ResourceLocation earTex, JSRendererProxies.JSEffect eff, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        poseStack.pushPose();
        getParentModel().head.translateAndRotate(poseStack);
        poseStack.translate((float) (eff.offsetX / 16.0), (float) (eff.offsetY / 16.0), (float) (eff.offsetZ / 16.0));
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(earTex));
        PoseStack.Pose pose = poseStack.last();
        for (int side : new int[]{-1, 1}) {
            poseStack.pushPose();
            poseStack.translate(side * 0.255F, -0.22F, 0.0F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(side * 12.0F));
            pose = poseStack.last();
            float h = 0.22F;
            float w = 0.08F;
            vc.addVertex(pose, 0.0F, 0.0F, -w).setColor(r, g, b, a).setUv(0.0F, 0.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, side, 0, 0);
            vc.addVertex(pose, 0.0F, 0.0F, w).setColor(r, g, b, a).setUv(0.125F, 0.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, side, 0, 0);
            vc.addVertex(pose, side * 0.03F, -h, w * 0.45F).setColor(r, g, b, a).setUv(0.125F, 0.125F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, side, 0, 0);
            vc.addVertex(pose, side * 0.03F, -h, -w * 0.45F).setColor(r, g, b, a).setUv(0.0F, 0.125F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, side, 0, 0);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    private void renderChestEffect(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                   ResourceLocation chestTex, JSRendererProxies.JSEffect eff, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        float extrude = (float) Math.max(0.025, Math.min(0.18, eff.extrude * 0.055));
        float yOff = (float) (eff.offsetY / 16.0);
        poseStack.pushPose();
        getParentModel().body.translateAndRotate(poseStack);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(chestTex));
        PoseStack.Pose pose = poseStack.last();
        float x = 0.245F;
        float y0 = 0.04F + yOff;
        float y1 = 0.34F + yOff;
        float zFront = -0.135F - extrude;
        float zBack = -0.125F;
        // Front face
        vc.addVertex(pose, -x, y0, zFront).setColor(r, g, b, a).setUv(20.0F / 64.0F, 20.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x, y0, zFront).setColor(r, g, b, a).setUv(28.0F / 64.0F, 20.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x, y1, zFront).setColor(r, g, b, a).setUv(28.0F / 64.0F, 26.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, -x, y1, zFront).setColor(r, g, b, a).setUv(20.0F / 64.0F, 26.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, -1);
        // Bottom bevel
        vc.addVertex(pose, -x, y1, zFront).setColor(r, g, b, a).setUv(20.0F / 64.0F, 26.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x, y1, zFront).setColor(r, g, b, a).setUv(28.0F / 64.0F, 26.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x, y1, zBack).setColor(r, g, b, a).setUv(28.0F / 64.0F, 27.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, -x, y1, zBack).setColor(r, g, b, a).setUv(20.0F / 64.0F, 27.0F / 64.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 1, 0);
        poseStack.popPose();
    }

    private void renderAntennaeEffect(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                      JSRendererProxies.JSEffect eff, float alpha, float ageInTicks) {
        int segs = Math.max(3, Math.min(12, eff.segments));
        int rgb = eff.color.set ? eff.color.value : 0x2B72D6;
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Math.round(Mth.clamp(alpha, 0.05F, 1.0F) * 255.0F);
        float sway = Mth.sin(ageInTicks * 0.22F) * 0.03F;
        float spreadX = (float) Math.max(0.06, eff.offset / 16.0);

        poseStack.pushPose();
        getParentModel().head.translateAndRotate(poseStack);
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
            // Find matching slot definition across equipped_item properties
            Object entryObj = null;
            JSRendererProxies.JSProperty matchedProp = null;
            int idxCursor = wi;
            for (JSRendererProxies.JSProperty prop : equippedProps) {
                if (idxCursor < prop.items.size()) {
                    entryObj = prop.items.get(idxCursor);
                    matchedProp = prop;
                    break;
                }
                idxCursor -= prop.items.size();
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
        if (part == null) return getParentModel().body;
        return switch (part) {
            case "head", "headwear" -> getParentModel().head;
            case "rightArm" -> getParentModel().rightArm;
            case "leftArm" -> getParentModel().leftArm;
            case "rightLeg" -> getParentModel().rightLeg;
            case "leftLeg" -> getParentModel().leftLeg;
            default -> getParentModel().body;
        };
    }

    private ModelPart resolveOppositePart(String part) {
        if (part == null) return null;
        return switch (part) {
            case "rightArm" -> getParentModel().leftArm;
            case "leftArm" -> getParentModel().rightArm;
            case "rightLeg" -> getParentModel().leftLeg;
            case "leftLeg" -> getParentModel().rightLeg;
            default -> null;
        };
    }

    private void applyAnchor(PoseStack poseStack, String part) {
        resolveAnchorPart(part).translateAndRotate(poseStack);
    }

    private void renderHeroCape(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                T entity, HeroEntityData data, ResourceLocation capeTex, float ageInTicks,
                                float alpha, float scale, float offX, float offY, float offZ,
                                JSRendererProxies.JSResource physics) {
        if (alpha <= 0.01F) return;
        poseStack.pushPose();
        getParentModel().body.translateAndRotate(poseStack);
        poseStack.translate(offX, 0.04F + offY, 0.16F + offZ);
        if (scale != 1.0F && scale > 0.01F) {
            poseStack.scale(scale, scale, scale);
        }

        Vec3 delta = new Vec3(entity.getX() - entity.xo, entity.getY() - entity.yo, entity.getZ() - entity.zo);
        float horizSpeed = (float) Math.min(1.5, delta.horizontalDistance() * 3.0);
        float physFlutter = physics != null ? (float) physics.getFlutter(JSEntity.wrap(entity)) : 0.0F;
        float physFlare = physics != null ? (float) physics.getFlare(JSEntity.wrap(entity)) : 0.0F;
        float flutter = Mth.sin(ageInTicks * 0.25F) * (3.0F + horizSpeed * 7.0F) + physFlutter * 18.0F;
        float baseTilt = 8.0F + horizSpeed * 38.0F + physFlare * 28.0F;
        if (data.getBool("fiskheroes:flying")) {
            baseTilt = Math.max(baseTilt, 26.0F + data.getFloat("fiskheroes:flight_boost_timer") * 25.0F);
        }
        if (data.getBool("fiskheroes:gliding")) {
            baseTilt = 68.0F;
        }
        poseStack.mulPose(Axis.XP.rotationDegrees(Mth.clamp(baseTilt + flutter, 4.0F, 82.0F)));

        VertexConsumer vc = buffer.getBuffer(alpha < 0.99F
                ? RenderType.entityTranslucent(capeTex)
                : RenderType.entityCutoutNoCull(capeTex));
        PoseStack.Pose pose = poseStack.last();
        int a = Math.round(Mth.clamp(alpha, 0.0F, 1.0F) * 255.0F);
        float halfW = 0.34F;
        float segLen = 0.39F;
        float u0 = 0.0F, u1 = 12.0F / 64.0F;
        for (int seg = 0; seg < 3; seg++) {
            float y0 = seg * segLen;
            float y1 = (seg + 1) * segLen;
            float z0 = seg * 0.03F + Mth.sin(ageInTicks * 0.28F - seg * 0.9F) * 0.025F * seg;
            float z1 = (seg + 1) * 0.03F + Mth.sin(ageInTicks * 0.28F - (seg + 1) * 0.9F) * 0.025F * (seg + 1);
            float v0 = (seg * 8.0F) / 32.0F;
            float v1 = ((seg + 1) * 8.0F) / 32.0F;
            float w0 = halfW * (1.0F + seg * 0.06F);
            float w1 = halfW * (1.0F + (seg + 1) * 0.06F);

            vc.addVertex(pose, -w0, y0, z0).setColor(255, 255, 255, a).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, w0, y0, z0).setColor(255, 255, 255, a).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, w1, y1, z1).setColor(255, 255, 255, a).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, -w1, y1, z1).setColor(255, 255, 255, a).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, 1);
        }
        poseStack.popPose();
    }

    private void renderGliderWings(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                   ResourceLocation wingsTex, float unfold, float alpha,
                                   float scale, float offX, float offY, float offZ) {
        if (alpha <= 0.01F) return;
        poseStack.pushPose();
        getParentModel().body.translateAndRotate(poseStack);
        poseStack.translate(offX, offY, offZ);
        if (scale != 1.0F && scale > 0.01F) {
            poseStack.scale(scale, scale, scale);
        }
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(wingsTex));
        PoseStack.Pose pose = poseStack.last();
        int a = Math.round(Mth.clamp(alpha * 0.90F, 0.0F, 1.0F) * 255.0F);
        float span = 0.85F * unfold;
        float topY = 0.08F;
        float botY = 0.68F;
        float z = 0.06F;
        for (int side : new int[]{-1, 1}) {
            float xInner = side * 0.24F;
            float xOuter = side * (0.24F + span);
            vc.addVertex(pose, xInner, topY, z).setColor(255, 255, 255, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, xOuter, topY + 0.06F, z + 0.04F).setColor(255, 255, 255, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, xOuter * 0.72F, botY, z + 0.04F).setColor(255, 255, 255, a).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, xInner, botY, z).setColor(255, 255, 255, a).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, 1);
        }
        poseStack.popPose();
    }
}
