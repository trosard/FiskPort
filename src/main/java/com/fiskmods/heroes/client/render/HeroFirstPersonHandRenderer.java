package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.render.hero.JSRendererProxies;
import com.fiskmods.heroes.client.render.model.RetractableShieldModel;
import com.fiskmods.heroes.client.render.model.TabulaModel;
import com.fiskmods.heroes.client.render.model.TabulaModelRegistry;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTextureResolver;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code RenderPlayerHand}.
 * Replaces the vanilla bare-skin first-person arm with each worn hero's 64x64 dual-layer suit arm,
 * emissive lights pass, enchantment glint pass, recoil offset, and dynamic arm effects
 * (`overlay`, `glowerlay`, `arm_overlay`, Tabula `.tbl` `model`, retractable `shield`/`blade`,
 * and first-person Falcon wing-shield view).
 */
public class HeroFirstPersonHandRenderer {
    private static final EquipmentSlot[] EQUIP_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final boolean[][] DEFAULT_SHOW = {
            {true, true, false, false, false, false, false},  // HELMET
            {false, false, true, true, true, false, false},   // CHESTPLATE
            {false, false, true, false, false, true, true},   // LEGGINGS
            {false, false, false, false, false, true, true}   // BOOTS
    };

    private final HeroSuitModel innerArmModel = new HeroSuitModel(0.10F, 0.42F);
    private final HeroSuitModel outerArmModel = new HeroSuitModel(0.16F, 0.50F);
    private final HeroSuitModel overlayArmModel = new HeroSuitModel(0.22F, 0.56F);

    private record ArmEntry(HeroIteration iter, HeroRendererSpec spec, ItemStack stack, int slotIdx, boolean coversArm) {}

    @SubscribeEvent
    public void onRenderArm(RenderArmEvent event) {
        AbstractClientPlayer player = event.getPlayer();
        if (player == null || player.isInvisible()) return;

        boolean isRight = event.getArm() == HumanoidArm.RIGHT;
        int partIdx = isRight ? HeroRendererSpec.PART_RIGHT_ARM : HeroRendererSpec.PART_LEFT_ARM;

        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);

        List<ArmEntry> entries = new ArrayList<>(4);
        boolean anyHeroArmor = false;
        boolean anyCoversArm = false;
        boolean renderDefaultSkin = true;

        for (int slotIdx = 0; slotIdx < EQUIP_SLOTS.length; slotIdx++) {
            ItemStack stack = player.getItemBySlot(EQUIP_SLOTS[slotIdx]);
            if (stack.isEmpty() || !(stack.getItem() instanceof ItemHeroArmor)) continue;
            HeroIteration iter = ItemHeroArmor.get(stack);
            if (iter == null) continue;

            anyHeroArmor = true;
            HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
            boolean[] vis = spec != null ? spec.showModel[slotIdx] : DEFAULT_SHOW[slotIdx];
            boolean covers = vis[partIdx];

            String slotName = HeroRendererSpec.SLOT_NAMES[slotIdx];
            ResourceLocation resolvedBase = spec != null ? spec.resolveBaseTexture(player, slotIdx) : null;
            float specOp = spec != null ? spec.resolveOpacity(player, slotName, 1.0F) : 1.0F;
            boolean isReactorOrAlpha = resolvedBase != null
                    && resolvedBase.getPath().toLowerCase(Locale.ROOT).contains("reactor");
            boolean isRetracted = spec != null
                    && (resolvedBase == null || specOp < 0.05F || isReactorOrAlpha);

            if (covers && !isRetracted) {
                anyCoversArm = true;
                renderDefaultSkin = false;
            }
            entries.add(new ArmEntry(iter, spec, stack, slotIdx, covers && !(spec != null && (resolvedBase == null || specOp < 0.05F))));
        }

        if (!anyHeroArmor) return;

        Minecraft mc = Minecraft.getInstance();
        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(true);
        JSEntity.setRenderPartialTick(partialTick);

        if (!(mc.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer playerRenderer)) {
            return;
        }

        event.setCanceled(true);

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        int packedLight = event.getPackedLight();

        PlayerModel<AbstractClientPlayer> playerModel = playerRenderer.getModel();
        playerModel.attackTime = 0.0F;
        playerModel.crouching = false;
        playerModel.swimAmount = 0.0F;
        playerModel.setupAnim(player, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        ModelPart srcArm = isRight ? playerModel.rightArm : playerModel.leftArm;
        ModelPart srcSleeve = isRight ? playerModel.rightSleeve : playerModel.leftSleeve;
        srcArm.resetPose();
        srcSleeve.resetPose();

        poseStack.pushPose();

        float recoil = 1.0F - Math.min((1.0F - data.getInterpolatedFloat("fiskheroes:recoil", partialTick)) * 4.0F, 1.0F);
        if (recoil > 0.0F) {
            poseStack.translate(0.0F, -recoil * 0.1F, 0.0F);
        }

        ResourceLocation skinTex = player.getSkin().texture();
        srcArm.render(poseStack, buffer.getBuffer(RenderType.entitySolid(skinTex)), packedLight, OverlayTexture.NO_OVERLAY);
        if (renderDefaultSkin || !anyCoversArm) {
            srcSleeve.render(poseStack, buffer.getBuffer(RenderType.entityTranslucent(skinTex)), packedLight, OverlayTexture.NO_OVERLAY);
        }

        float intangTimer = data.getInterpolatedFloat("fiskheroes:intangibility_timer", partialTick);
        float baseAlpha = 1.0F - 0.55F * intangTimer;
        float ageInTicks = player.tickCount + partialTick;
        Set<String> renderedFrameEffects = new HashSet<>();

        for (ArmEntry e : entries) {
            HeroSuitModel armModel = (e.slotIdx == 2) ? innerArmModel : outerArmModel;
            armModel.copyArmFrom(srcArm, isRight);

            String slotName = HeroRendererSpec.SLOT_NAMES[e.slotIdx];
            float specOpacity = e.spec != null ? e.spec.resolveOpacity(player, slotName, 1.0F) : 1.0F;
            float entryAlpha = Mth.clamp(baseAlpha * specOpacity, 0.0F, 1.0F);
            int entryColor = (Math.round(entryAlpha * 255.0F) << 24) | 0xFFFFFF;
            ResourceLocation baseTex = null;

            if (e.coversArm) {
                baseTex = e.spec != null
                        ? e.spec.resolveBaseTexture(player, e.slotIdx)
                        : HeroTextureResolver.resolveArmorTexture(e.iter, EQUIP_SLOTS[e.slotIdx]);
                if (baseTex == null && (e.spec == null || !e.spec.hasTextureFunc())) {
                    baseTex = HeroTextureResolver.resolveArmorTexture(e.iter, EQUIP_SLOTS[e.slotIdx]);
                }
                ResourceLocation lightsTex = e.spec != null
                        ? e.spec.resolveLightsTexture(player, e.slotIdx)
                        : HeroTextureResolver.resolveEmissiveArmorTexture(e.iter, EQUIP_SLOTS[e.slotIdx]);

                if (baseTex != null && entryAlpha > 0.01F) {
                    armModel.renderArm(isRight, poseStack, buffer.getBuffer(RenderType.entityTranslucent(baseTex)),
                            packedLight, OverlayTexture.NO_OVERLAY, entryColor);
                }

                if (lightsTex != null && entryAlpha > 0.01F) {
                    armModel.renderArm(isRight, poseStack, buffer.getBuffer(RenderType.eyes(lightsTex)),
                            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, entryColor);
                }

                if (e.stack.isEnchanted() && entryAlpha > 0.01F) {
                    armModel.renderArm(isRight, poseStack, buffer.getBuffer(RenderType.armorEntityGlint()),
                            packedLight, OverlayTexture.NO_OVERLAY, entryColor);
                }
            }

            if (e.spec != null && e.spec.hasRenderFunc() && (e.coversArm || e.slotIdx == 1)) {
                e.spec.invokeRender(player, slotName, true);
                renderArmEffects(poseStack, buffer, packedLight, player, data, e.spec, baseTex,
                        srcArm, isRight, e.coversArm, entryAlpha, partialTick, ageInTicks, renderedFrameEffects);
            }
        }

        poseStack.popPose();
    }

    private void renderArmEffects(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                  LivingEntity entity, HeroEntityData data, HeroRendererSpec spec,
                                  ResourceLocation suitBaseTex, ModelPart srcArm,
                                  boolean isRight, boolean coversArm, float baseAlpha,
                                  float partialTick, float ageInTicks, Set<String> renderedFrameEffects) {
        String targetPart = isRight ? "rightArm" : "leftArm";
        String oppositePart = isRight ? "leftArm" : "rightArm";
        List<JSRendererProxies.EffectSnapshot> queue = spec.renderQueue;
        Set<String> renderedThisPass = new HashSet<>();

        for (JSRendererProxies.EffectSnapshot snap : queue) {
            if (snap.opacity <= 0.01) continue;
            float alpha = (float) Math.max(0.0, Math.min(1.0, snap.opacity * baseAlpha));
            int argb = (Math.round(alpha * 255.0F) << 24) | (snap.colorRgb & 0xFFFFFF);

            if ("fiskheroes:shield".equals(snap.type) || "fiskheroes:model".equals(snap.type)
                    || "fiskheroes:booster".equals(snap.type) || "fiskheroes:lines".equals(snap.type)
                    || "fiskheroes:wings".equals(snap.type)) {
                String dedupKey = System.identityHashCode(snap.source) + "|" + snap.anchorPart
                        + "|" + snap.offsetX + "|" + snap.offsetY + "|" + snap.offsetZ
                        + "|" + snap.rotX + "|" + snap.rotY + "|" + snap.rotZ
                        + "|" + snap.scaleX + "|" + snap.scaleY + "|" + snap.scaleZ
                        + "|" + snap.modelKey + "|" + snap.baseTexKey + "|" + snap.lightsTexKey;
                if (!renderedThisPass.contains(dedupKey) && !renderedFrameEffects.add(dedupKey)) {
                    continue;
                }
                renderedThisPass.add(dedupKey);
            }

            switch (snap.type) {
                case "fiskheroes:overlay" -> {
                    if (!coversArm) continue;
                    overlayArmModel.copyArmFrom(srcArm, isRight);
                    ResourceLocation baseTex = spec.resolveTextureKey(snap.baseTexKey, entity);
                    ResourceLocation lightsTex = spec.resolveTextureKey(snap.lightsTexKey, entity);
                    if (baseTex != null) {
                        overlayArmModel.renderArm(isRight, poseStack, buffer.getBuffer(RenderType.entityTranslucent(baseTex)),
                                packedLight, OverlayTexture.NO_OVERLAY, argb);
                    }
                    if (lightsTex != null) {
                        overlayArmModel.renderArm(isRight, poseStack, buffer.getBuffer(RenderType.eyes(lightsTex)),
                                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
                    }
                }
                case "fiskheroes:glowerlay" -> {
                    if (!coversArm) continue;
                    overlayArmModel.copyArmFrom(srcArm, isRight);
                    ResourceLocation glowBaseTex = spec.resolveTextureKey(snap.baseTexKey, entity);
                    if (glowBaseTex == null) glowBaseTex = suitBaseTex;
                    ResourceLocation glowLightsTex = spec.resolveTextureKey(snap.lightsTexKey, entity);
                    int glowRgb = snap.colorSet ? (snap.colorRgb & 0xFFFFFF) : 0xFFFFFF;
                    int glowArgb = (Math.round(alpha * 255.0F) << 24) | glowRgb;
                    if (glowBaseTex != null) {
                        overlayArmModel.renderArm(isRight, poseStack, buffer.getBuffer(RenderType.eyes(glowBaseTex)),
                                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowArgb);
                    }
                    if (glowLightsTex != null) {
                        overlayArmModel.renderArm(isRight, poseStack, buffer.getBuffer(RenderType.eyes(glowLightsTex)),
                                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowArgb);
                    }
                    if (!snap.source.includedEffects.isEmpty()) {
                        renderArmIncludedEffectsGlow(poseStack, buffer, entity, spec, queue, snap.source.includedEffects,
                                srcArm, targetPart, oppositePart, glowArgb, partialTick, ageInTicks);
                    }
                }
                case "fiskheroes:arm_overlay" -> {
                    boolean matchesSide = "BOTH".equalsIgnoreCase(snap.side)
                            || (isRight && !"LEFT".equalsIgnoreCase(snap.side))
                            || (!isRight && "LEFT".equalsIgnoreCase(snap.side));
                    if (!matchesSide) continue;
                    renderArmOverlay(poseStack, buffer, packedLight, entity, spec, snap, srcArm, isRight, overlayArmModel, argb);
                }
                case "fiskheroes:model" -> {
                    if (snap.modelKey == null) continue;
                    boolean matchesAnchor = targetPart.equals(snap.anchorPart)
                            || (snap.mirror && oppositePart.equals(snap.anchorPart));
                    if (!matchesAnchor) continue;
                    TabulaModel tbl = TabulaModelRegistry.INSTANCE.get(snap.modelKey);
                    if (tbl == null) continue;
                    boolean mirrored = !targetPart.equals(snap.anchorPart);
                    renderPositionedArmModel(poseStack, buffer, packedLight, entity, spec, snap, srcArm, mirrored, tbl, argb,
                            partialTick, ageInTicks);
                }
                case "fiskheroes:shield" -> {
                    boolean matchesAnchor = targetPart.equals(snap.anchorPart)
                            || (snap.mirror && oppositePart.equals(snap.anchorPart));
                    if (!matchesAnchor) continue;
                    boolean mirrored = !targetPart.equals(snap.anchorPart);
                    renderShieldEffect(poseStack, buffer, packedLight, entity, spec, snap, srcArm, mirrored, argb);
                }
                case "fiskheroes:wings" -> {
                    if (!isRight || snap.shieldUnfold <= 0.1) continue;
                    ResourceLocation wingsTex = spec.resolveTextureKey(snap.baseTexKey, entity);
                    if (wingsTex == null) wingsTex = spec.resolveWingsTexture(entity);
                    ResourceLocation wingsLights = spec.resolveTextureKey(snap.lightsTexKey, entity);
                    HeroSuitLayer.renderFalconWingShield1P(poseStack, buffer, packedLight, srcArm,
                            wingsTex, wingsLights, (float) snap.shieldUnfold, (float) snap.offsetY, alpha, argb);
                }
                case "fiskheroes:booster" -> {
                    boolean matchesAnchor = targetPart.equals(snap.anchorPart)
                            || (snap.mirror && oppositePart.equals(snap.anchorPart));
                    if (!matchesAnchor) continue;
                    boolean mirrored = !targetPart.equals(snap.anchorPart);
                    HeroSuitLayer.renderBoosterEffect(poseStack, buffer, entity, spec, snap, srcArm, mirrored, alpha, ageInTicks);
                }
                case "fiskheroes:metal_heat" -> {
                    if (!coversArm) continue;
                    float heat = data.getInterpolatedFloat("fiskheroes:metal_heat", partialTick);
                    float heatAlpha = Mth.clamp((float) snap.opacity * baseAlpha, 0.0F, 1.0F);
                    // Do NOT multiply heat * snap.opacity (avoid squared dimming)!
                    if (heat > 0.01F && heatAlpha > 0.01F) {
                        int heatRgb = snap.colorSet ? (snap.colorRgb & 0xFFFFFF) : 0xFFBFFF;
                        int heatArgb = (Math.round(heatAlpha * 215.0F) << 24) | heatRgb;
                        ResourceLocation heatTex = spec.resolveTextureKey(snap.baseTexKey, entity);
                        if (heatTex == null) heatTex = suitBaseTex;
                        if (heatTex != null) {
                            overlayArmModel.copyArmFrom(srcArm, isRight);
                            overlayArmModel.renderArm(isRight, poseStack, buffer.getBuffer(RenderType.eyes(heatTex)),
                                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, heatArgb);
                        }
                        if (!snap.source.includedEffects.isEmpty()) {
                            renderArmIncludedEffectsGlow(poseStack, buffer, entity, spec, queue, snap.source.includedEffects,
                                    srcArm, targetPart, oppositePart, heatArgb, partialTick, ageInTicks);
                        }
                    }
                }
                case "fiskheroes:lines" -> {
                    boolean matchesAnchor = targetPart.equals(snap.anchorPart)
                            || (snap.mirror && oppositePart.equals(snap.anchorPart));
                    if (!matchesAnchor) continue;
                    boolean mirrored = !targetPart.equals(snap.anchorPart);
                    HeroSuitLayer.renderLinesEffect(poseStack, buffer, snap, srcArm, mirrored, alpha, ageInTicks);
                }
                default -> {}
            }
        }
    }

    private static void renderArmIncludedEffectsGlow(PoseStack poseStack, MultiBufferSource buffer,
                                                     LivingEntity entity, HeroRendererSpec spec,
                                                     List<JSRendererProxies.EffectSnapshot> queue,
                                                     List<JSRendererProxies.JSEffect> included,
                                                     ModelPart srcArm, String targetPart, String oppositePart,
                                                     int glowArgb, float partialTick, float ageInTicks) {
        for (JSRendererProxies.EffectSnapshot inc : queue) {
            if (!included.contains(inc.source)) continue;
            if ("fiskheroes:shield".equals(inc.type)) {
                boolean matches = targetPart.equals(inc.anchorPart)
                        || (inc.mirror && oppositePart.equals(inc.anchorPart));
                if (matches) {
                    boolean mirrored = !targetPart.equals(inc.anchorPart);
                    renderShieldEffectGlow(poseStack, buffer, entity, spec, inc, srcArm, mirrored, glowArgb);
                }
            } else if ("fiskheroes:model".equals(inc.type) && inc.modelKey != null) {
                boolean matches = targetPart.equals(inc.anchorPart)
                        || (inc.mirror && oppositePart.equals(inc.anchorPart));
                if (matches) {
                    TabulaModel tbl = TabulaModelRegistry.INSTANCE.get(inc.modelKey);
                    if (tbl != null) {
                        boolean mirrored = !targetPart.equals(inc.anchorPart);
                        renderPositionedArmModelGlow(poseStack, buffer, entity, spec, inc, srcArm, mirrored, tbl, glowArgb,
                                partialTick, ageInTicks);
                    }
                }
            }
        }
    }

    public static void renderArmOverlay(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                        LivingEntity entity, HeroRendererSpec spec, JSRendererProxies.JSEffect eff,
                                        ModelPart armPart, boolean isRight, HeroSuitModel overlayModel, int argb) {
        renderArmOverlay(poseStack, buffer, packedLight, entity, spec, new JSRendererProxies.EffectSnapshot(eff),
                armPart, isRight, overlayModel, argb);
    }

    public static void renderArmOverlay(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                        LivingEntity entity, HeroRendererSpec spec, JSRendererProxies.EffectSnapshot snap,
                                        ModelPart armPart, boolean isRight, HeroSuitModel overlayModel, int argb) {
        ResourceLocation baseTex = spec.resolveTextureKey(snap.baseTexKey, entity);
        ResourceLocation lightsTex = spec.resolveTextureKey(snap.lightsTexKey, entity);
        if (baseTex == null && lightsTex == null) return;

        float mult = Mth.clamp((float) snap.progress, 0.0F, 1.0F);
        mult = mult * mult * (3.0F - 2.0F * mult);
        int mirrorX = isRight ? -1 : 1;
        float scale = 0.0625F;

        poseStack.pushPose();
        armPart.translateAndRotate(poseStack);
        if (mult > 0.0F) {
            poseStack.translate(
                    (float) snap.offsetX * mult * scale * mirrorX,
                    (float) snap.offsetY * mult * scale,
                    (float) snap.offsetZ * mult * scale
            );
            poseStack.mulPose(Axis.ZP.rotationDegrees(mult * (float) snap.rotZ));
            poseStack.mulPose(Axis.YP.rotationDegrees(mult * (float) snap.rotY));
            poseStack.mulPose(Axis.XP.rotationDegrees(mult * (float) snap.rotX));
            float s = 1.0F + mult * 0.01F;
            poseStack.translate(2.0F * scale * mirrorX, 4.0F * scale, 0.0F);
            poseStack.scale(s, s, s);
            poseStack.translate(-2.0F * scale * mirrorX, -4.0F * scale, 0.0F);
        }

        ModelPart inner = isRight ? overlayModel.rightArm : overlayModel.leftArm;
        ModelPart outer = isRight ? overlayModel.rightSleeve : overlayModel.leftSleeve;
        float ox = inner.x, oy = inner.y, oz = inner.z;
        float rx = inner.xRot, ry = inner.yRot, rz = inner.zRot;
        inner.setPos(0, 0, 0);
        inner.setRotation(0, 0, 0);
        outer.setPos(0, 0, 0);
        outer.setRotation(0, 0, 0);

        if (baseTex != null) {
            VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(baseTex));
            inner.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, argb);
            outer.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, argb);
        }
        if (lightsTex != null) {
            VertexConsumer vc = buffer.getBuffer(RenderType.eyes(lightsTex));
            inner.render(poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
            outer.render(poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
        }

        inner.setPos(ox, oy, oz);
        inner.setRotation(rx, ry, rz);
        outer.setPos(ox, oy, oz);
        outer.setRotation(rx, ry, rz);
        poseStack.popPose();
    }

    public static void renderPositionedArmModel(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                                LivingEntity entity, HeroRendererSpec spec, JSRendererProxies.JSEffect eff,
                                                ModelPart anchorPart, boolean mirrored, TabulaModel tbl, int argb) {
        renderPositionedArmModel(poseStack, buffer, packedLight, entity, spec, new JSRendererProxies.EffectSnapshot(eff),
                anchorPart, mirrored, tbl, argb, JSEntity.getRenderPartialTick(),
                entity != null ? entity.tickCount + JSEntity.getRenderPartialTick() : 0.0F);
    }

    public static void renderPositionedArmModel(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                                LivingEntity entity, HeroRendererSpec spec, JSRendererProxies.EffectSnapshot snap,
                                                ModelPart anchorPart, boolean mirrored, TabulaModel tbl, int argb) {
        renderPositionedArmModel(poseStack, buffer, packedLight, entity, spec, snap, anchorPart, mirrored, tbl, argb,
                JSEntity.getRenderPartialTick(),
                entity != null ? entity.tickCount + JSEntity.getRenderPartialTick() : 0.0F);
    }

    private static void renderPositionedArmModel(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                                 LivingEntity entity, HeroRendererSpec spec, JSRendererProxies.EffectSnapshot snap,
                                                 ModelPart anchorPart, boolean mirrored, TabulaModel tbl, int argb,
                                                 float partialTick, float ageInTicks) {
        if (!HeroSuitLayer.isVisibleScale(snap.scaleX, snap.scaleY, snap.scaleZ)) return;
        ResourceLocation baseTex = spec.resolveTextureKey(snap.baseTexKey, entity);
        ResourceLocation lightsTex = spec.resolveTextureKey(snap.lightsTexKey, entity);
        if (baseTex == null && lightsTex == null) return;

        poseStack.pushPose();
        anchorPart.translateAndRotate(poseStack);
        HeroSuitLayer.applyPositionAndRotation(poseStack, snap, mirrored);
        if (snap.scaleX != 1.0 || snap.scaleY != 1.0 || snap.scaleZ != 1.0) {
            poseStack.scale((float) snap.scaleX, (float) snap.scaleY, (float) snap.scaleZ);
        }
        HeroSuitLayer.applyModelAnimation(tbl, snap.modelResource, entity, partialTick, 0.0F, 0.0F, ageInTicks, poseStack);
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

    private static void renderPositionedArmModelGlow(PoseStack poseStack, MultiBufferSource buffer,
                                                     LivingEntity entity, HeroRendererSpec spec,
                                                     JSRendererProxies.EffectSnapshot snap,
                                                     ModelPart anchorPart, boolean mirrored, TabulaModel tbl,
                                                     int glowArgb, float partialTick, float ageInTicks) {
        if (!HeroSuitLayer.isVisibleScale(snap.scaleX, snap.scaleY, snap.scaleZ)) return;
        ResourceLocation baseTex = spec.resolveTextureKey(snap.baseTexKey, entity);
        if (baseTex == null) return;

        poseStack.pushPose();
        anchorPart.translateAndRotate(poseStack);
        HeroSuitLayer.applyPositionAndRotation(poseStack, snap, mirrored);
        if (snap.scaleX != 1.0 || snap.scaleY != 1.0 || snap.scaleZ != 1.0) {
            poseStack.scale((float) snap.scaleX, (float) snap.scaleY, (float) snap.scaleZ);
        }
        HeroSuitLayer.applyModelAnimation(tbl, snap.modelResource, entity, partialTick, 0.0F, 0.0F, ageInTicks, poseStack);
        tbl.render(poseStack, buffer.getBuffer(RenderType.eyes(baseTex)),
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowArgb);
        poseStack.popPose();
    }

    public static void renderShieldEffect(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                          LivingEntity entity, HeroRendererSpec spec, JSRendererProxies.JSEffect eff,
                                          ModelPart anchorPart, boolean mirrored, int argb) {
        renderShieldEffect(poseStack, buffer, packedLight, entity, spec, new JSRendererProxies.EffectSnapshot(eff),
                anchorPart, mirrored, argb);
    }

    public static void renderShieldEffect(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                          LivingEntity entity, HeroRendererSpec spec, JSRendererProxies.EffectSnapshot snap,
                                          ModelPart anchorPart, boolean mirrored, int argb) {
        if (snap.unfold <= 0.005 || !HeroSuitLayer.isVisibleScale(snap.scaleX, snap.scaleY, snap.scaleZ)) return;
        ResourceLocation baseTex = spec.resolveTextureKey(snap.baseTexKey, entity);
        ResourceLocation lightsTex = spec.resolveTextureKey(snap.lightsTexKey, entity);
        if (baseTex == null && lightsTex == null) return;

        RetractableShieldModel model = snap.large ? RetractableShieldModel.LARGE : RetractableShieldModel.SMALL;
        float unfold = (float) Mth.clamp(snap.unfold, 0.0, 1.0);
        float curveXRad = (float) Math.toRadians(snap.curveX);
        float curveYRad = (float) Math.toRadians(snap.curveY);

        poseStack.pushPose();
        anchorPart.translateAndRotate(poseStack);
        HeroSuitLayer.applyPositionAndRotation(poseStack, snap, mirrored);
        if (snap.scaleX != 1.0 || snap.scaleY != 1.0 || snap.scaleZ != 1.0) {
            poseStack.scale((float) snap.scaleX, (float) snap.scaleY, (float) snap.scaleZ);
        }

        if (baseTex != null) {
            model.render(poseStack, buffer.getBuffer(RenderType.entityTranslucent(baseTex)),
                    unfold, curveXRad, curveYRad, packedLight, OverlayTexture.NO_OVERLAY, argb);
        }
        if (lightsTex != null) {
            model.render(poseStack, buffer.getBuffer(RenderType.eyes(lightsTex)),
                    unfold, curveXRad, curveYRad, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
        }
        poseStack.popPose();
    }

    public static void renderShieldEffectGlow(PoseStack poseStack, MultiBufferSource buffer,
                                              LivingEntity entity, HeroRendererSpec spec,
                                              JSRendererProxies.EffectSnapshot snap,
                                              ModelPart anchorPart, boolean mirrored, int glowArgb) {
        if (snap.unfold <= 0.005 || !HeroSuitLayer.isVisibleScale(snap.scaleX, snap.scaleY, snap.scaleZ)) return;
        ResourceLocation baseTex = spec.resolveTextureKey(snap.baseTexKey, entity);
        if (baseTex == null) return;

        RetractableShieldModel model = snap.large ? RetractableShieldModel.LARGE : RetractableShieldModel.SMALL;
        float unfold = (float) Mth.clamp(snap.unfold, 0.0, 1.0);
        float curveXRad = (float) Math.toRadians(snap.curveX);
        float curveYRad = (float) Math.toRadians(snap.curveY);

        poseStack.pushPose();
        anchorPart.translateAndRotate(poseStack);
        HeroSuitLayer.applyPositionAndRotation(poseStack, snap, mirrored);
        if (snap.scaleX != 1.0 || snap.scaleY != 1.0 || snap.scaleZ != 1.0) {
            poseStack.scale((float) snap.scaleX, (float) snap.scaleY, (float) snap.scaleZ);
        }

        model.render(poseStack, buffer.getBuffer(RenderType.eyes(baseTex)),
                unfold, curveXRad, curveYRad, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowArgb);
        poseStack.popPose();
    }
}
