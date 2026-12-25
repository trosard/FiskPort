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
import java.util.List;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code RenderPlayerHand}.
 * Replaces the vanilla bare-skin first-person arm with each worn hero's 64x64 dual-layer suit arm,
 * emissive lights pass, enchantment glint pass, recoil offset, and dynamic arm effects
 * (`overlay`, `glowerlay`, `arm_overlay`, Tabula `.tbl` `model`, and retractable `shield`/`blade`).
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

            boolean isRetracted = spec != null
                    && (spec.resolveBaseTexture(player, slotIdx) == null || spec.resolveOpacity(player, 1.0F) < 0.05F);

            if (covers && !isRetracted) {
                anyCoversArm = true;
                renderDefaultSkin = false;
            }
            entries.add(new ArmEntry(iter, spec, stack, slotIdx, covers && !isRetracted));
        }

        if (!anyHeroArmor) return;

        Minecraft mc = Minecraft.getInstance();
        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(true);
        JSEntity.setRenderPartialTick(partialTick);

        if (!(mc.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer playerRenderer)) {
            return;
        }

        // Cancel vanilla rendering so we control exact base skin -> suit layers -> lights -> glint -> effects order
        event.setCanceled(true);

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        int packedLight = event.getPackedLight();

        // Prepare player model arm pose identically to PlayerRenderer#renderHand
        PlayerModel<AbstractClientPlayer> playerModel = playerRenderer.getModel();
        playerModel.attackTime = 0.0F;
        playerModel.crouching = false;
        playerModel.swimAmount = 0.0F;
        playerModel.setupAnim(player, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        ModelPart srcArm = isRight ? playerModel.rightArm : playerModel.leftArm;
        ModelPart srcSleeve = isRight ? playerModel.rightSleeve : playerModel.leftSleeve;
        srcArm.xRot = 0.0F;
        srcSleeve.xRot = 0.0F;

        poseStack.pushPose();

        // Authentic 1.7.10 RenderPlayerHand recoil translation
        float recoil = 1.0F - Math.min((1.0F - data.getInterpolatedFloat("fiskheroes:recoil", partialTick)) * 4.0F, 1.0F);
        if (recoil > 0.0F) {
            poseStack.translate(0.0F, -recoil * 0.1F, 0.0F);
        }

        // Render bare vanilla skin underneath when no armor piece covers the arm (or nanites are retracted)
        if (renderDefaultSkin || !anyCoversArm) {
            ResourceLocation skinTex = player.getSkin().texture();
            srcArm.render(poseStack, buffer.getBuffer(RenderType.entitySolid(skinTex)), packedLight, OverlayTexture.NO_OVERLAY);
            srcSleeve.render(poseStack, buffer.getBuffer(RenderType.entityTranslucent(skinTex)), packedLight, OverlayTexture.NO_OVERLAY);
        }

        float intangTimer = data.getInterpolatedFloat("fiskheroes:intangibility_timer", partialTick);
        float baseAlpha = 1.0F - 0.55F * intangTimer;
        float ageInTicks = player.tickCount + partialTick;

        for (ArmEntry e : entries) {
            HeroSuitModel armModel = (e.slotIdx == 2) ? innerArmModel : outerArmModel;
            armModel.copyArmFrom(srcArm, isRight);

            float specOpacity = e.spec != null ? e.spec.resolveOpacity(player, 1.0F) : 1.0F;
            float entryAlpha = Mth.clamp(baseAlpha * specOpacity, 0.0F, 1.0F);
            int entryColor = (Math.round(entryAlpha * 255.0F) << 24) | 0xFFFFFF;
            ResourceLocation baseTex = null;

            if (e.coversArm) {
                baseTex = e.spec != null
                        ? e.spec.resolveBaseTexture(player, e.slotIdx)
                        : HeroTextureResolver.resolveArmorTexture(e.iter, EQUIP_SLOTS[e.slotIdx]);
                if (baseTex == null) {
                    baseTex = HeroTextureResolver.resolveArmorTexture(e.iter, EQUIP_SLOTS[e.slotIdx]);
                }
                ResourceLocation lightsTex = e.spec != null
                        ? e.spec.resolveLightsTexture(player, e.slotIdx)
                        : HeroTextureResolver.resolveEmissiveArmorTexture(e.iter, EQUIP_SLOTS[e.slotIdx]);

                // Pass 0: Base 64x64 suit arm + sleeve
                if (baseTex != null && entryAlpha > 0.01F) {
                    armModel.renderArm(isRight, poseStack, buffer.getBuffer(RenderType.entityTranslucent(baseTex)),
                            packedLight, OverlayTexture.NO_OVERLAY, entryColor);
                }

                // Pass 1: Emissive lights layer (e.g. repulsor palm, glowing trim)
                if (lightsTex != null && entryAlpha > 0.01F) {
                    armModel.renderArm(isRight, poseStack, buffer.getBuffer(RenderType.eyes(lightsTex)),
                            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, entryColor);
                }

                // Pass 2: Enchantment glint
                if (e.stack.isEnchanted() && entryAlpha > 0.01F) {
                    armModel.renderArm(isRight, poseStack, buffer.getBuffer(RenderType.armorEntityGlint()),
                            packedLight, OverlayTexture.NO_OVERLAY, entryColor);
                }
            }

            // Dynamic per-hero JS effects evaluated with isFirstPersonArm = true
            if (e.spec != null && e.spec.hasRenderFunc()) {
                e.spec.invokeRender(player, HeroRendererSpec.SLOT_NAMES[e.slotIdx], true);
                renderArmEffects(poseStack, buffer, packedLight, player, data, e.spec, baseTex,
                        srcArm, isRight, e.coversArm, entryAlpha, partialTick, ageInTicks);
            }
        }

        poseStack.popPose();
    }

    private void renderArmEffects(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                  LivingEntity entity, HeroEntityData data, HeroRendererSpec spec,
                                  ResourceLocation suitBaseTex, ModelPart srcArm,
                                  boolean isRight, boolean coversArm, float baseAlpha,
                                  float partialTick, float ageInTicks) {
        String targetPart = isRight ? "rightArm" : "leftArm";
        String oppositePart = isRight ? "leftArm" : "rightArm";
        for (JSRendererProxies.JSEffect eff : spec.effects) {
            if (!eff.rendered || eff.opacity <= 0.01) continue;
            float alpha = (float) Math.max(0.0, Math.min(1.0, eff.opacity * baseAlpha));
            int argb = (Math.round(alpha * 255.0F) << 24) | (eff.color.value & 0xFFFFFF);

            switch (eff.type) {
                case "fiskheroes:overlay", "fiskheroes:glowerlay" -> {
                    if (!coversArm) continue;
                    overlayArmModel.copyArmFrom(srcArm, isRight);
                    ResourceLocation baseTex = spec.resolveTextureKey(eff.texture.baseKey, entity);
                    ResourceLocation lightsTex = spec.resolveTextureKey(eff.texture.lightsKey, entity);
                    if (baseTex != null) {
                        RenderType rt = "fiskheroes:glowerlay".equals(eff.type)
                                ? RenderType.eyes(baseTex)
                                : RenderType.entityTranslucent(baseTex);
                        int light = "fiskheroes:glowerlay".equals(eff.type) ? LightTexture.FULL_BRIGHT : packedLight;
                        overlayArmModel.renderArm(isRight, poseStack, buffer.getBuffer(rt), light, OverlayTexture.NO_OVERLAY, argb);
                    }
                    if (lightsTex != null) {
                        overlayArmModel.renderArm(isRight, poseStack, buffer.getBuffer(RenderType.eyes(lightsTex)),
                                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
                    }
                }
                case "fiskheroes:arm_overlay" -> {
                    boolean matchesSide = "BOTH".equalsIgnoreCase(eff.side)
                            || (isRight && !"LEFT".equalsIgnoreCase(eff.side))
                            || (!isRight && "LEFT".equalsIgnoreCase(eff.side));
                    if (!matchesSide) continue;
                    renderArmOverlay(poseStack, buffer, packedLight, entity, spec, eff, srcArm, isRight, overlayArmModel, argb);
                }
                case "fiskheroes:model" -> {
                    if (eff.modelKey == null) continue;
                    boolean matchesAnchor = targetPart.equals(eff.anchor.part)
                            || (eff.mirror && oppositePart.equals(eff.anchor.part));
                    if (!matchesAnchor) continue;
                    TabulaModel tbl = TabulaModelRegistry.INSTANCE.get(eff.modelKey);
                    if (tbl == null) continue;
                    boolean mirrored = !targetPart.equals(eff.anchor.part);
                    renderPositionedArmModel(poseStack, buffer, packedLight, entity, spec, eff, srcArm, mirrored, tbl, argb);
                }
                case "fiskheroes:shield" -> {
                    boolean matchesAnchor = targetPart.equals(eff.anchor.part)
                            || (eff.mirror && oppositePart.equals(eff.anchor.part));
                    if (!matchesAnchor) continue;
                    boolean mirrored = !targetPart.equals(eff.anchor.part);
                    renderShieldEffect(poseStack, buffer, packedLight, entity, spec, eff, srcArm, mirrored, argb);
                }
                case "fiskheroes:booster" -> {
                    boolean matchesAnchor = targetPart.equals(eff.anchor.part)
                            || (eff.mirror && oppositePart.equals(eff.anchor.part));
                    if (!matchesAnchor) continue;
                    boolean mirrored = !targetPart.equals(eff.anchor.part);
                    HeroSuitLayer.renderBoosterEffect(poseStack, buffer, eff, srcArm, mirrored, alpha, ageInTicks);
                }
                case "fiskheroes:metal_heat" -> {
                    if (!coversArm) continue;
                    float heat = data.getInterpolatedFloat("fiskheroes:metal_heat", partialTick);
                    float heatAlpha = Mth.clamp((heat > 0.01F ? heat : (float) eff.opacity) * baseAlpha, 0.0F, 1.0F);
                    if (heatAlpha > 0.01F) {
                        ResourceLocation heatTex = spec.resolveTextureKey(eff.texture.baseKey, entity);
                        if (heatTex == null) heatTex = suitBaseTex;
                        if (heatTex != null) {
                            overlayArmModel.copyArmFrom(srcArm, isRight);
                            int heatArgb = (Math.round(heatAlpha * 215.0F) << 24) | 0xFF5A14;
                            overlayArmModel.renderArm(isRight, poseStack, buffer.getBuffer(RenderType.eyes(heatTex)),
                                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, heatArgb);
                        }
                    }
                }
                case "fiskheroes:lines" -> {
                    boolean matchesAnchor = targetPart.equals(eff.anchor.part)
                            || (eff.mirror && oppositePart.equals(eff.anchor.part));
                    if (!matchesAnchor) continue;
                    HeroSuitLayer.renderLinesEffect(poseStack, buffer, eff, srcArm, alpha, ageInTicks);
                }
                default -> {}
            }
        }
    }

    public static void renderArmOverlay(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                        LivingEntity entity, HeroRendererSpec spec, JSRendererProxies.JSEffect eff,
                                        ModelPart armPart, boolean isRight, HeroSuitModel overlayModel, int argb) {
        ResourceLocation baseTex = spec.resolveTextureKey(eff.texture.baseKey, entity);
        ResourceLocation lightsTex = spec.resolveTextureKey(eff.texture.lightsKey, entity);
        if (baseTex == null && lightsTex == null) return;

        float mult = Mth.clamp((float) eff.progress, 0.0F, 1.0F);
        // Curve easing matching 1.7.10 FiskMath.curve
        mult = mult * mult * (3.0F - 2.0F * mult);
        int mirrorX = isRight ? -1 : 1;
        float scale = 0.0625F;

        poseStack.pushPose();
        armPart.translateAndRotate(poseStack);
        if (mult > 0.0F) {
            poseStack.translate(
                    (float) eff.offsetX * mult * scale * mirrorX,
                    (float) eff.offsetY * mult * scale,
                    (float) eff.offsetZ * mult * scale
            );
            poseStack.mulPose(Axis.ZP.rotationDegrees(mult * (float) eff.rotZ));
            poseStack.mulPose(Axis.YP.rotationDegrees(mult * (float) eff.rotY));
            poseStack.mulPose(Axis.XP.rotationDegrees(mult * (float) eff.rotX));
            float s = 1.0F + mult * 0.01F;
            poseStack.translate(2.0F * scale * mirrorX, 4.0F * scale, 0.0F);
            poseStack.scale(s, s, s);
            poseStack.translate(-2.0F * scale * mirrorX, -4.0F * scale, 0.0F);
        }

        // Render centered at local origin because armPart.translateAndRotate already moved us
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
        ResourceLocation baseTex = spec.resolveTextureKey(eff.texture.baseKey, entity);
        ResourceLocation lightsTex = spec.resolveTextureKey(eff.texture.lightsKey, entity);
        if (baseTex == null && lightsTex == null) return;

        poseStack.pushPose();
        anchorPart.translateAndRotate(poseStack);
        float mx = mirrored ? 1.0F : -1.0F;
        float myRot = mirrored ? -1.0F : 1.0F;
        poseStack.translate(
                (float) (eff.offsetX / 16.0) * mx,
                (float) (eff.offsetY / 16.0),
                (float) (eff.offsetZ / 16.0)
        );
        if (eff.rotX != 0.0) poseStack.mulPose(Axis.XP.rotationDegrees((float) eff.rotX));
        if (eff.rotY != 0.0) poseStack.mulPose(Axis.YP.rotationDegrees((float) eff.rotY * myRot));
        if (eff.rotZ != 0.0) poseStack.mulPose(Axis.ZP.rotationDegrees((float) eff.rotZ * myRot));
        if (mirrored) poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        if (eff.scale != 1.0 && eff.scale > 0.01) {
            float s = (float) eff.scale;
            poseStack.scale(s, s, s);
        }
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

    public static void renderShieldEffect(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                          LivingEntity entity, HeroRendererSpec spec, JSRendererProxies.JSEffect eff,
                                          ModelPart anchorPart, boolean mirrored, int argb) {
        if (eff.unfold <= 0.005) return;
        ResourceLocation baseTex = spec.resolveTextureKey(eff.texture.baseKey, entity);
        ResourceLocation lightsTex = spec.resolveTextureKey(eff.texture.lightsKey, entity);
        if (baseTex == null && lightsTex == null) return;

        RetractableShieldModel model = eff.large ? RetractableShieldModel.LARGE : RetractableShieldModel.SMALL;
        float unfold = (float) Mth.clamp(eff.unfold, 0.0, 1.0);
        float curveXRad = (float) Math.toRadians(eff.curveX);
        float curveYRad = (float) Math.toRadians(eff.curveY);

        poseStack.pushPose();
        anchorPart.translateAndRotate(poseStack);
        float mx = mirrored ? 1.0F : -1.0F;
        float myRot = mirrored ? -1.0F : 1.0F;
        poseStack.translate(
                (float) (eff.offsetX / 16.0) * mx,
                (float) (eff.offsetY / 16.0),
                (float) (eff.offsetZ / 16.0)
        );
        if (eff.rotX != 0.0) poseStack.mulPose(Axis.XP.rotationDegrees((float) eff.rotX));
        if (eff.rotY != 0.0) poseStack.mulPose(Axis.YP.rotationDegrees((float) eff.rotY * myRot));
        if (eff.rotZ != 0.0) poseStack.mulPose(Axis.ZP.rotationDegrees((float) eff.rotZ * myRot));
        if (mirrored) poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        if (eff.scale != 1.0 && eff.scale > 0.01) {
            float s = (float) eff.scale;
            poseStack.scale(s, s, s);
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
}
