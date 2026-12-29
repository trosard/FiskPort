package com.fiskmods.heroes.client.render.entity;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.entity.EntityWebProjectile;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TraceableEntity;

/**
 * 3D sticky / impact / rapid / ricochet web blob &amp; splayed cone renderer matching
 * FiskHeroes 1.7.10 {@code RenderWebProjectile} using {@code textures/models/web.png}.
 */
public class WebProjectileRenderer extends EntityRenderer<EntityWebProjectile> {
    public static final ResourceLocation TEXTURE = FiskHeroes.id("textures/models/web.png");

    public WebProjectileRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.1F;
    }

    @Override
    public void render(EntityWebProjectile entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        boolean stuck = entity.onGround() || entity.getDeltaMovement().lengthSqr() < 0.0025;
        float spread = stuck ? 1.0F : Mth.clamp(age / 5.0F, 0.2F, 0.85F);
        float w = Mth.lerp(spread, 2.0F, 8.0F) / 32.0F;
        float in = Mth.lerp(spread, 8.0F, -1.5F) / 16.0F;
        float alpha = stuck ? Mth.clamp(1.0F - (age - 20.0F) / 80.0F, 0.15F, 1.0F) : 1.0F;

        int rgb = 0xFFFFFF;
        if (entity instanceof TraceableEntity te) {
            Entity owner = te.getOwner();
            if (owner instanceof LivingEntity living) {
                HeroIteration iter = HeroTracker.iter(living);
                if (iter != null) {
                    HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
                    if (spec != null) {
                        rgb = spec.resolveWebColor(living, 0xFFFFFF);
                    }
                }
            }
        }
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int a = Math.round(alpha * 255.0F);

        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());

        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getBbHeight() * 0.5F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw + 180.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        poseStack.mulPose(Axis.ZP.rotationDegrees(entity.getId() * 20.0F));
        poseStack.translate(0.0F, 0.0F, -0.05875F);

        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(TEXTURE));
        PoseStack.Pose pose = poseStack.last();

        // 4 splayed cone/splat web quadrants (exact 1.7.10 RenderWebProjectile UV layout)
        q(vc, pose, -w, 0, in, 0.0F, 0.5F, 0, 0, 0, 0.5F, 0.5F, 0, w, in, 0.5F, 0.0F, -w, w, in, 0.0F, 0.0F, r, g, b, a, packedLight);
        q(vc, pose, w, 0, in, 1.0F, 0.5F, w, w, in, 1.0F, 0.0F, 0, w, in, 0.5F, 0.0F, 0, 0, 0, 0.5F, 0.5F, r, g, b, a, packedLight);
        q(vc, pose, -w, 0, in, 0.0F, 0.5F, -w, -w, in, 0.0F, 1.0F, 0, -w, in, 0.5F, 1.0F, 0, 0, 0, 0.5F, 0.5F, r, g, b, a, packedLight);
        q(vc, pose, 0, -w, in, 0.5F, 1.0F, w, -w, in, 1.0F, 1.0F, w, 0, in, 1.0F, 0.5F, 0, 0, 0, 0.5F, 0.5F, r, g, b, a, packedLight);

        // Trailing 3D silk streak prism while flying (no crossed '+' quads)
        if (!stuck) {
            float streakLen = 0.55F;
            float sw = 0.030F;
            int sa = Math.round(a * 0.85F);
            q(vc, pose, -sw,  sw, 0, 0.45F, 0.0F,  sw,  sw, 0, 0.55F, 0.0F,  sw,  sw, streakLen, 0.55F, 1.0F, -sw,  sw, streakLen, 0.45F, 1.0F, r, g, b, sa, packedLight);
            q(vc, pose,  sw, -sw, 0, 0.45F, 0.0F, -sw, -sw, 0, 0.55F, 0.0F, -sw, -sw, streakLen, 0.55F, 1.0F,  sw, -sw, streakLen, 0.45F, 1.0F, r, g, b, sa, packedLight);
            q(vc, pose, -sw, -sw, 0, 0.45F, 0.0F, -sw,  sw, 0, 0.55F, 0.0F, -sw,  sw, streakLen, 0.55F, 1.0F, -sw, -sw, streakLen, 0.45F, 1.0F, r, g, b, sa, packedLight);
            q(vc, pose,  sw,  sw, 0, 0.45F, 0.0F,  sw, -sw, 0, 0.55F, 0.0F,  sw, -sw, streakLen, 0.55F, 1.0F,  sw,  sw, streakLen, 0.45F, 1.0F, r, g, b, sa, packedLight);
        }

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void q(VertexConsumer vc, PoseStack.Pose pose,
                          float x0, float y0, float z0, float u0, float v0,
                          float x1, float y1, float z1, float u1, float v1,
                          float x2, float y2, float z2, float u2, float v2,
                          float x3, float y3, float z3, float u3, float v3,
                          int r, int g, int b, int a, int light) {
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(u2, v2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(u3, v3).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityWebProjectile entity) {
        return TEXTURE;
    }
}
