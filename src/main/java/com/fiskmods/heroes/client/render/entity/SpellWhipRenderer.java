package com.fiskmods.heroes.client.render.entity;

import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.entity.EntitySpellWhip;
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
import net.minecraft.client.Minecraft;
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
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.Random;

/**
 * Curved glowing eldritch orange/gold energy whip renderer matching FiskHeroes 1.7.10
 * {@code RenderSpellWhip}, tethered from caster hand to hooked target (or projectile tip).
 */
public class SpellWhipRenderer extends EntityRenderer<EntitySpellWhip> {
    private static final ResourceLocation FALLBACK_TEX =
            ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");
    private static final int SEGMENTS = 16;

    public SpellWhipRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public boolean shouldRender(EntitySpellWhip entity, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public void render(EntitySpellWhip entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        Entity owner = (entity instanceof TraceableEntity te) ? te.getOwner() : null;
        if (owner == null) {
            return;
        }

        int hex = 0xFF4500;
        if (owner instanceof LivingEntity living) {
            HeroIteration iter = HeroTracker.iter(living);
            if (iter != null) {
                HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
                if (spec != null) {
                    hex = spec.getSpellColor(hex);
                }
            }
        }
        int r = (hex >> 16) & 0xFF;
        int g = (hex >> 8) & 0xFF;
        int b = hex & 0xFF;

        double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
        double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
        double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());

        Vec3 casterHand = resolveHandOffset(owner, partialTick);
        double sx = Mth.lerp(partialTick, owner.xo, owner.getX()) + casterHand.x - ex;
        double sy = Mth.lerp(partialTick, owner.yo, owner.getY()) + casterHand.y - ey;
        double sz = Mth.lerp(partialTick, owner.zo, owner.getZ()) + casterHand.z - ez;

        float dx = (float) sx;
        float dy = (float) sy;
        float dz = (float) sz;
        float age = entity.tickCount + partialTick;
        float stretch = Mth.clamp(age / 6.0F, 0.25F, 1.0F);

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Matrix4f mat = poseStack.last().pose();
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Random rand = new Random();
        Random randPrev = new Random();

        // 3 intertwined eldritch ribbons: thick glowing core + 2 crackling outer strands
        for (int strand = 0; strand < 3; strand++) {
            float halfW = strand == 0 ? 0.045F : 0.025F;
            int cr = strand == 0 ? Math.min(255, r + 60) : r;
            int cg = strand == 0 ? Math.min(255, g + 80) : g;
            int cb = strand == 0 ? Math.min(255, b + 50) : b;
            int ca = strand == 0 ? 245 : 180;

            rand.setSeed(16430735L * strand + entity.tickCount * 20L);
            randPrev.setSeed(16430735L * strand + (entity.tickCount - 1) * 20L);

            Vec3 prev = new Vec3(0.0, 0.0, 0.0);
            for (int j = 1; j <= SEGMENTS; j++) {
                float f = (float) j / SEGMENTS;
                float curveY = Mth.lerp(stretch, (f * f * f + f) * 0.5F, f);
                float jx = 0.0F, jy = 0.0F, jz = 0.0F;
                if (strand != 0 && j < SEGMENTS) {
                    float env = Mth.sin(f * (float) Math.PI) * 0.22F;
                    jx = (Mth.lerp(partialTick, randPrev.nextFloat(), rand.nextFloat()) - 0.5F) * env;
                    jy = (Mth.lerp(partialTick, randPrev.nextFloat(), rand.nextFloat()) - 0.5F) * env;
                    jz = (Mth.lerp(partialTick, randPrev.nextFloat(), rand.nextFloat()) - 0.5F) * env;
                }
                Vec3 next = new Vec3(dx * f + jx, dy * curveY + jy, dz * f + jz);
                emitRibbonSegment(buf, mat, prev, next, halfW, cr, cg, cb, ca);
                prev = next;
            }
        }

        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static Vec3 resolveHandOffset(Entity owner, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        boolean isFirstPerson = owner == mc.player && mc.options.getCameraType().isFirstPerson();
        float yawRad = Mth.lerp(partialTick, owner.yRotO, owner.getYRot()) * Mth.DEG_TO_RAD;
        if (isFirstPerson) {
            float pitchRad = Mth.lerp(partialTick, owner.xRotO, owner.getXRot()) * Mth.DEG_TO_RAD;
            Vec3 base = new Vec3(-0.32, -0.18, 0.45).xRot(-pitchRad).yRot(-yawRad);
            return base.add(0.0, owner.getEyeHeight(), 0.0);
        }
        float bodyYaw = (owner instanceof LivingEntity le)
                ? Mth.rotLerp(partialTick, le.yBodyRotO, le.yBodyRot) * Mth.DEG_TO_RAD
                : yawRad;
        double side = -0.38;
        double fwd = 0.25;
        return new Vec3(
                Mth.cos(bodyYaw) * side - Mth.sin(bodyYaw) * fwd,
                owner.getEyeHeight() * 0.72,
                Mth.sin(bodyYaw) * side + Mth.cos(bodyYaw) * fwd
        );
    }

    private static void emitRibbonSegment(BufferBuilder buf, Matrix4f mat, Vec3 a, Vec3 b, float w,
                                          int r, int g, int bl, int al) {
        // Crossed quad ribbon so the glowing energy whip is visible from every camera angle
        buf.addVertex(mat, (float) a.x - w, (float) a.y, (float) a.z).setColor(r, g, bl, al);
        buf.addVertex(mat, (float) a.x + w, (float) a.y, (float) a.z).setColor(r, g, bl, al);
        buf.addVertex(mat, (float) b.x + w, (float) b.y, (float) b.z).setColor(r, g, bl, al);
        buf.addVertex(mat, (float) b.x - w, (float) b.y, (float) b.z).setColor(r, g, bl, al);

        buf.addVertex(mat, (float) a.x, (float) a.y - w, (float) a.z).setColor(r, g, bl, al);
        buf.addVertex(mat, (float) a.x, (float) a.y + w, (float) a.z).setColor(r, g, bl, al);
        buf.addVertex(mat, (float) b.x, (float) b.y + w, (float) b.z).setColor(r, g, bl, al);
        buf.addVertex(mat, (float) b.x, (float) b.y - w, (float) b.z).setColor(r, g, bl, al);
    }

    @Override
    public ResourceLocation getTextureLocation(EntitySpellWhip entity) {
        return FALLBACK_TEX;
    }
}
