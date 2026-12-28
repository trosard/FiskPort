package com.fiskmods.heroes.client.render.entity;

import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.entity.EntityEarthCrack;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TraceableEntity;
import org.joml.Matrix4f;

import java.util.Random;

/**
 * Jagged dark-void and glowing eldritch ground fissure renderer matching FiskHeroes 1.7.10
 * {@code RenderEarthCrack}.
 */
public class EarthCrackRenderer extends EntityRenderer<EntityEarthCrack> {
    private static final ResourceLocation FALLBACK_TEX =
            ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");

    public EarthCrackRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public boolean shouldRender(EntityEarthCrack entity, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public void render(EntityEarthCrack entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        float life = 60.0F;
        if (age >= life) return;

        float fadeIn = Mth.clamp(age / 6.0F, 0.0F, 1.0F);
        float fadeOut = Mth.clamp((life - age) / 14.0F, 0.0F, 1.0F);
        float alpha = fadeIn * fadeOut;
        if (alpha <= 0.01F) return;

        int hex = 0xB366FF;
        if (entity instanceof TraceableEntity te) {
            Entity owner = te.getOwner();
            if (owner instanceof LivingEntity living) {
                HeroIteration iter = HeroTracker.iter(living);
                if (iter != null) {
                    HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
                    if (spec != null) {
                        hex = spec.getSpellColor(hex);
                    }
                }
            }
        }
        int cr = (hex >> 16) & 0xFF;
        int cg = (hex >> 8) & 0xFF;
        int cb = hex & 0xFF;

        long seed = -2743867098925L + 1047228L * entity.getId();
        Random rand = new Random(seed);
        float baseR = Math.max(0.55F, entity.getBbWidth() * 0.85F) * fadeIn;

        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();

        // Pass 1: Dark abyssal ground fissure
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder darkBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int arms = 7;
        for (int i = 0; i < arms; i++) {
            float angle = (float) (i * Math.PI * 2.0 / arms) + (rand.nextFloat() - 0.5F) * 0.45F;
            float len = baseR * (0.9F + rand.nextFloat() * 0.9F);
            float w = 0.14F + rand.nextFloat() * 0.12F;
            emitJaggedArm(darkBuf, mat, angle, len, w, 0.03F, rand, 12, 6, 18, Math.round(alpha * 225.0F), 0);
        }
        MeshData darkMesh = darkBuf.build();
        if (darkMesh != null) {
            BufferUploader.drawWithShader(darkMesh);
        }

        // Pass 2: Glowing eldritch energy veins + rising energy sheet
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        BufferBuilder glowBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        rand.setSeed(seed);
        for (int i = 0; i < arms; i++) {
            float angle = (float) (i * Math.PI * 2.0 / arms) + (rand.nextFloat() - 0.5F) * 0.45F;
            float len = baseR * (0.9F + rand.nextFloat() * 0.9F);
            float w = 0.06F + rand.nextFloat() * 0.05F;
            emitJaggedArm(glowBuf, mat, angle, len, w, 0.045F, rand, cr, cg, cb, Math.round(alpha * 210.0F), 0);
            // Vertical energy curtain rising from crack
            float curtainH = (0.35F + 0.55F * fadeIn) * fadeOut;
            emitRisingCrack(glowBuf, mat, angle, len * 0.85F, curtainH, cr, cg, cb, Math.round(alpha * 115.0F));
        }
        MeshData glowMesh = glowBuf.build();
        if (glowMesh != null) {
            BufferUploader.drawWithShader(glowMesh);
        }

        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    private static void emitJaggedArm(BufferBuilder buf, Matrix4f mat, float angle, float totalLen,
                                      float baseWidth, float y, Random rand,
                                      int r, int g, int b, int a, int tipAlpha) {
        int segs = 4;
        float px = 0.0F, pz = 0.0F;
        float curAngle = angle;
        for (int s = 1; s <= segs; s++) {
            float f0 = (float) (s - 1) / segs;
            float f1 = (float) s / segs;
            float segLen = totalLen / segs;
            curAngle += (rand.nextFloat() - 0.5F) * 0.55F;
            float nx = px + Mth.cos(curAngle) * segLen;
            float nz = pz + Mth.sin(curAngle) * segLen;
            float perpX = -Mth.sin(curAngle);
            float perpZ = Mth.cos(curAngle);
            float w0 = baseWidth * (1.0F - f0 * 0.85F);
            float w1 = baseWidth * (1.0F - f1 * 0.95F);
            int a0 = Math.round(Mth.lerp(f0, a, tipAlpha));
            int a1 = Math.round(Mth.lerp(f1, a, tipAlpha));

            buf.addVertex(mat, px - perpX * w0, y, pz - perpZ * w0).setColor(r, g, b, a0);
            buf.addVertex(mat, px + perpX * w0, y, pz + perpZ * w0).setColor(r, g, b, a0);
            buf.addVertex(mat, nx + perpX * w1, y, nz + perpZ * w1).setColor(r, g, b, a1);
            buf.addVertex(mat, nx - perpX * w1, y, nz - perpZ * w1).setColor(r, g, b, a1);

            px = nx;
            pz = nz;
        }
    }

    private static void emitRisingCrack(BufferBuilder buf, Matrix4f mat, float angle, float len,
                                        float height, int r, int g, int b, int a) {
        float ex = Mth.cos(angle) * len;
        float ez = Mth.sin(angle) * len;
        buf.addVertex(mat, 0.0F, 0.03F, 0.0F).setColor(r, g, b, a);
        buf.addVertex(mat, ex, 0.03F, ez).setColor(r, g, b, 0);
        buf.addVertex(mat, ex, height, ez).setColor(r, g, b, 0);
        buf.addVertex(mat, 0.0F, height, 0.0F).setColor(r, g, b, 0);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityEarthCrack entity) {
        return FALLBACK_TEX;
    }
}
