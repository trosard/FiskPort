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
        Vec3 diff = b.subtract(a);
        if (diff.lengthSqr() < 1e-8) return;
        Vec3 dir = diff.normalize();
        Vec3 ref = Math.abs(dir.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
        float hw = w * 0.78F;
        Vec3 right = dir.cross(ref).normalize().scale(hw);
        Vec3 up = right.cross(dir).normalize().scale(hw);

        float rx = (float) right.x, ry = (float) right.y, rz = (float) right.z;
        float ux = (float) up.x, uy = (float) up.y, uz = (float) up.z;

        float a0x = (float) a.x + rx + ux, a0y = (float) a.y + ry + uy, a0z = (float) a.z + rz + uz;
        float a1x = (float) a.x - rx + ux, a1y = (float) a.y - ry + uy, a1z = (float) a.z - rz + uz;
        float a2x = (float) a.x - rx - ux, a2y = (float) a.y - ry - uy, a2z = (float) a.z - rz - uz;
        float a3x = (float) a.x + rx - ux, a3y = (float) a.y + ry - uy, a3z = (float) a.z + rz - uz;

        float b0x = (float) b.x + rx + ux, b0y = (float) b.y + ry + uy, b0z = (float) b.z + rz + uz;
        float b1x = (float) b.x - rx + ux, b1y = (float) b.y - ry + uy, b1z = (float) b.z - rz + uz;
        float b2x = (float) b.x - rx - ux, b2y = (float) b.y - ry - uy, b2z = (float) b.z - rz - uz;
        float b3x = (float) b.x + rx - ux, b3y = (float) b.y + ry - uy, b3z = (float) b.z + rz - uz;

        // 4-face 3D rectangular prism segment (no crossed '+' quads)
        buf.addVertex(mat, a0x, a0y, a0z).setColor(r, g, bl, al);
        buf.addVertex(mat, a1x, a1y, a1z).setColor(r, g, bl, al);
        buf.addVertex(mat, b1x, b1y, b1z).setColor(r, g, bl, al);
        buf.addVertex(mat, b0x, b0y, b0z).setColor(r, g, bl, al);

        buf.addVertex(mat, a1x, a1y, a1z).setColor(r, g, bl, al);
        buf.addVertex(mat, a2x, a2y, a2z).setColor(r, g, bl, al);
        buf.addVertex(mat, b2x, b2y, b2z).setColor(r, g, bl, al);
        buf.addVertex(mat, b1x, b1y, b1z).setColor(r, g, bl, al);

        buf.addVertex(mat, a2x, a2y, a2z).setColor(r, g, bl, al);
        buf.addVertex(mat, a3x, a3y, a3z).setColor(r, g, bl, al);
        buf.addVertex(mat, b3x, b3y, b3z).setColor(r, g, bl, al);
        buf.addVertex(mat, b2x, b2y, b2z).setColor(r, g, bl, al);

        buf.addVertex(mat, a3x, a3y, a3z).setColor(r, g, bl, al);
        buf.addVertex(mat, a0x, a0y, a0z).setColor(r, g, bl, al);
        buf.addVertex(mat, b0x, b0y, b0z).setColor(r, g, bl, al);
        buf.addVertex(mat, b3x, b3y, b3z).setColor(r, g, bl, al);
    }

    @Override
    public ResourceLocation getTextureLocation(EntitySpellWhip entity) {
        return FALLBACK_TEX;
    }
}
