package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Blaze3D 3D superpower effects layer for players:
 * renders hero-colored Heat Vision eye beams, Charged Beams, Energy Projection beams, and Sonic Waves.
 */
public class HeroEffectsLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation BEAM_TEX = ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");

    public HeroEffectsLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTick,
                       float ageInTicks, float netHeadYaw, float headPitch) {
        HeroIteration iter = HeroTracker.iter(player);
        if (iter == null) return;
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);

        float heatVision = data.getBool("fiskheroes:heat_vision")
                ? Math.max(0.25F, data.getInterpolatedFloat("fiskheroes:heat_vision_timer", partialTick))
                : data.getInterpolatedFloat("fiskheroes:heat_vision_timer", partialTick);
        if (heatVision > 0.02F) {
            int color = spec != null ? spec.getBeamColor("fiskheroes:heat_vision", 0xFF3311) : 0xFF3311;
            renderEyeBeams(poseStack, buffer, heatVision, color);
        }

        float chargedBeam = data.getInterpolatedFloat("fiskheroes:beam_shooting_timer", partialTick);
        if (chargedBeam > 0.02F) {
            int color = spec != null ? spec.getBeamColor("fiskheroes:charged_beam", 0xFFC462) : 0xFFC462;
            renderChestOrHandBeam(poseStack, buffer, chargedBeam, ageInTicks, color, true);
        }

        float energyBeam = data.getBool("fiskheroes:energy_projection")
                ? Math.max(0.25F, data.getInterpolatedFloat("fiskheroes:energy_projection_timer", partialTick))
                : data.getInterpolatedFloat("fiskheroes:energy_projection_timer", partialTick);
        if (energyBeam > 0.02F) {
            int color = spec != null ? spec.getBeamColor("fiskheroes:energy_projection", 0x33D2FF) : 0x33D2FF;
            renderChestOrHandBeam(poseStack, buffer, energyBeam, ageInTicks, color, false);
        }

        if (data.getBool("fiskheroes:sonic_waves")) {
            renderSonicWaves(poseStack, buffer, ageInTicks);
        }
    }

    private void renderEyeBeams(PoseStack poseStack, MultiBufferSource buffer, float strength, int rgb) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        poseStack.pushPose();
        getParentModel().head.translateAndRotate(poseStack);
        float length = 24.0F * strength;
        float radius = 0.036F * (0.5F + 0.5F * strength);
        VertexConsumer vc = buffer.getBuffer(RenderType.beaconBeam(BEAM_TEX, true));

        for (float eyeX : new float[]{-0.11F, 0.11F}) {
            poseStack.pushPose();
            poseStack.translate(eyeX, -0.25F, -0.22F);
            drawBeamPrism(poseStack, vc, radius, length, r, g, b, 220);
            drawBeamPrism(poseStack, vc, radius * 0.45F, length, 255, 245, 220, 255);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    private void renderChestOrHandBeam(PoseStack poseStack, MultiBufferSource buffer, float strength, float ageInTicks, int rgb, boolean wide) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        poseStack.pushPose();
        getParentModel().rightArm.translateAndRotate(poseStack);
        poseStack.translate(-0.06F, 0.62F, 0.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
        float pulse = 1.0F + 0.14F * Mth.sin(ageInTicks * 0.9F);
        float length = (wide ? 28.0F : 22.0F) * strength;
        float radius = (wide ? 0.15F : 0.095F) * pulse * strength;

        VertexConsumer vc = buffer.getBuffer(RenderType.beaconBeam(BEAM_TEX, true));
        drawBeamPrism(poseStack, vc, radius, length, r, g, b, 195);
        drawBeamPrism(poseStack, vc, radius * 0.45F, length, 255, 255, 255, 255);
        poseStack.popPose();
    }

    private void renderSonicWaves(PoseStack poseStack, MultiBufferSource buffer, float ageInTicks) {
        poseStack.pushPose();
        getParentModel().head.translateAndRotate(poseStack);
        poseStack.translate(0.0F, -0.15F, -0.25F);
        VertexConsumer vc = buffer.getBuffer(RenderType.beaconBeam(BEAM_TEX, true));

        for (int i = 0; i < 4; i++) {
            float progress = ((ageInTicks * 0.18F) + i * 0.25F) % 1.0F;
            float z = -progress * 10.0F;
            float r = 0.18F + progress * 0.85F;
            int alpha = (int) ((1.0F - progress) * 180.0F);
            drawRing(poseStack, vc, z, r, r * 0.82F, 140, 220, 255, alpha);
        }
        poseStack.popPose();
    }

    private static void drawBeamPrism(PoseStack poseStack, VertexConsumer vc, float r, float length, int red, int green, int blue, int alpha) {
        PoseStack.Pose pose = poseStack.last();
        quad(vc, pose, -r, 0, 0, r, 0, 0, r, 0, -length, -r, 0, -length, red, green, blue, alpha);
        quad(vc, pose, r, 0, 0, -r, 0, 0, -r, 0, -length, r, 0, -length, red, green, blue, alpha);
        quad(vc, pose, 0, -r, 0, 0, r, 0, 0, r, -length, 0, -r, -length, red, green, blue, alpha);
        quad(vc, pose, 0, r, 0, 0, -r, 0, 0, -r, -length, 0, r, -length, red, green, blue, alpha);
    }

    private static void drawRing(PoseStack poseStack, VertexConsumer vc, float z, float outerR, float innerR, int r, int g, int b, int a) {
        PoseStack.Pose pose = poseStack.last();
        int segs = 12;
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * 2.0 * Math.PI / segs);
            float a1 = (float) ((i + 1) * 2.0 * Math.PI / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            quad(vc, pose,
                    c0 * innerR, s0 * innerR, z,
                    c0 * outerR, s0 * outerR, z,
                    c1 * outerR, s1 * outerR, z,
                    c1 * innerR, s1 * innerR, z,
                    r, g, b, a);
        }
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             int r, int g, int b, int a) {
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }
}
