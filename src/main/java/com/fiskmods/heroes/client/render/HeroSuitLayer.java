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
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Replaces vanilla 64x32 armor rendering for all FiskHeroes suits:
 * renders authentic 64x64 dual-layer {@link HeroSuitModel} passes (base + emissive lights),
 * obeys per-hero JS {@code showModel(...)} masks, evaluates dynamic {@code render(...)} effects
 * (`overlay`, `glowerlay`, Tabula `.tbl` `model`, flowing 3D `cape`, and `wingsuit`).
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
        int baseColor = (Math.round(baseAlpha * 255.0F) << 24) | 0xFFFFFF;
        HeroRendererSpec chestSpec = null;

        for (int slotIdx : RENDER_SLOT_ORDER) {
            ItemStack stack = entity.getItemBySlot(EQUIP_SLOTS[slotIdx]);
            if (stack.isEmpty() || !(stack.getItem() instanceof ItemHeroArmor)) continue;
            HeroIteration iter = ItemHeroArmor.get(stack);
            if (iter == null) continue;

            HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
            if (slotIdx == 1) chestSpec = spec;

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

            if (baseTex != null) {
                VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(baseTex));
                model.renderToBuffer(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, baseColor);
            }
            if (lightsTex != null) {
                VertexConsumer lvc = buffer.getBuffer(RenderType.eyes(lightsTex));
                model.renderToBuffer(poseStack, lvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            }

            if (spec != null && spec.hasRenderFunc()) {
                spec.invokeRender(entity, HeroRendererSpec.SLOT_NAMES[slotIdx], false);
                renderDynamicEffects(poseStack, buffer, packedLight, entity, spec, visibility, baseAlpha);
            }
        }

        if (chestSpec != null) {
            ResourceLocation capeTex = chestSpec.resolveCapeTexture(entity);
            if (capeTex != null) {
                renderHeroCape(poseStack, buffer, packedLight, entity, data, capeTex, ageInTicks);
            }
            ResourceLocation wingsTex = chestSpec.resolveWingsTexture(entity);
            if (wingsTex != null && (data.getBool("fiskheroes:gliding") || data.getFloat("fiskheroes:gliding_timer") > 0.05F || data.getBool("fiskheroes:flying"))) {
                float unfold = Math.max(data.getFloat("fiskheroes:gliding_timer"), data.getFloat("fiskheroes:flight_timer"));
                if (unfold < 0.1F) unfold = 1.0F;
                renderGliderWings(poseStack, buffer, packedLight, wingsTex, unfold);
            }
        }
    }

    private void renderDynamicEffects(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                      T entity, HeroRendererSpec spec, boolean[] visibility, float baseAlpha) {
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
            }
        }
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
                                T entity, HeroEntityData data, ResourceLocation capeTex, float ageInTicks) {
        poseStack.pushPose();
        getParentModel().body.translateAndRotate(poseStack);
        poseStack.translate(0.0F, 0.04F, 0.16F);

        Vec3 delta = new Vec3(entity.getX() - entity.xo, entity.getY() - entity.yo, entity.getZ() - entity.zo);
        float horizSpeed = (float) Math.min(1.5, delta.horizontalDistance() * 3.0);
        float flutter = Mth.sin(ageInTicks * 0.25F) * (3.0F + horizSpeed * 7.0F);
        float baseTilt = 8.0F + horizSpeed * 38.0F;
        if (data.getBool("fiskheroes:flying")) {
            baseTilt = Math.max(baseTilt, 26.0F + data.getFloat("fiskheroes:flight_boost_timer") * 25.0F);
        }
        if (data.getBool("fiskheroes:gliding")) {
            baseTilt = 68.0F;
        }
        poseStack.mulPose(Axis.XP.rotationDegrees(Mth.clamp(baseTilt + flutter, 4.0F, 82.0F)));

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(capeTex));
        PoseStack.Pose pose = poseStack.last();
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

            vc.addVertex(pose, -w0, y0, z0).setColor(255, 255, 255, 255).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, w0, y0, z0).setColor(255, 255, 255, 255).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, w1, y1, z1).setColor(255, 255, 255, 255).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, -w1, y1, z1).setColor(255, 255, 255, 255).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, 1);
        }
        poseStack.popPose();
    }

    private void renderGliderWings(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                   ResourceLocation wingsTex, float unfold) {
        poseStack.pushPose();
        getParentModel().body.translateAndRotate(poseStack);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(wingsTex));
        PoseStack.Pose pose = poseStack.last();
        float span = 0.85F * unfold;
        float topY = 0.08F;
        float botY = 0.68F;
        float z = 0.06F;
        for (int side : new int[]{-1, 1}) {
            float xInner = side * 0.24F;
            float xOuter = side * (0.24F + span);
            vc.addVertex(pose, xInner, topY, z).setColor(255, 255, 255, 230).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, xOuter, topY + 0.06F, z + 0.04F).setColor(255, 255, 255, 230).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, xOuter * 0.72F, botY, z + 0.04F).setColor(255, 255, 255, 230).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, 1);
            vc.addVertex(pose, xInner, botY, z).setColor(255, 255, 255, 230).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 0, 1);
        }
        poseStack.popPose();
    }
}
