package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.render.hero.JSRendererProxies;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.entity.EntityShadowDome;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Renders an expanding, fading translucent dome for {@link EntityShadowDome}.
 * Resolves the caster's {@code fiskheroes:shadowdome} renderer property texture (e.g. {@code reality_dome.png})
 * and shape when available, falling back to a tinted solid sphere.
 */
public class ShadowDomeRenderer extends EntityRenderer<EntityShadowDome> {
    private static final ResourceLocation DEFAULT_TEX =
            ResourceLocation.fromNamespaceAndPath("fiskheroes", "textures/entity/shadow_dome.png");
    private static final ResourceLocation FALLBACK_TEX =
            ResourceLocation.withDefaultNamespace("textures/block/black_concrete.png");

    private static final int DEFAULT_STACKS = 18;
    private static final int DEFAULT_SLICES = 36;
    private static final Map<ResourceLocation, Boolean> TEX_EXISTS_CACHE = new ConcurrentHashMap<>();

    public ShadowDomeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public boolean shouldRender(EntityShadowDome entity, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public void render(EntityShadowDome entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        float castTimer = Mth.clamp(entity.getCastTimer(partialTick), 0.0F, 1.0F);
        float expandEase = 1.0F - (1.0F - castTimer) * (1.0F - castTimer) * (1.0F - castTimer);
        float radius = entity.getRadius() * (0.12F + 0.88F * expandEase);

        // Drive dome visibility/fade from synced castTimer (supports early dissolve & custom durations)
        float lifeAlpha = Mth.clamp(castTimer, 0.0F, 1.0F);
        if (lifeAlpha <= 0.01F) return;

        int[] shape = new int[]{DEFAULT_SLICES, DEFAULT_STACKS};
        ResourceLocation customTex = resolveDomeTextureAndShape(entity, shape);
        boolean hasTexture = customTex != null && textureExists(customTex);
        boolean isCustomPackTex = hasTexture && !DEFAULT_TEX.equals(customTex);

        int slices = Mth.clamp(shape[0], 8, 48);
        int stacks = Mth.clamp(shape[1], 6, 32);

        int color = entity.getColor();
        int r = isCustomPackTex ? 255 : ((color >> 16) & 0xFF);
        int g = isCustomPackTex ? 255 : ((color >> 8) & 0xFF);
        int b = isCustomPackTex ? 255 : (color & 0xFF);

        // Subtle pulse breathing
        float pulse = 0.96F + 0.04F * Mth.sin(age * 0.15F);
        float outerR = radius * pulse;
        float innerR = outerR * 0.985F;

        int outerAlpha = Math.round(lifeAlpha * (isCustomPackTex ? 215.0F : 185.0F));
        int innerAlpha = Math.round(lifeAlpha * 115.0F);

        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        if (hasTexture) {
            RenderSystem.setShaderTexture(0, customTex);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            float uScroll = (age / 200.0F) % 1.0F;
            float vScroll = 1.0F - expandEase;

            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            emitTexturedSphere(buf, mat, outerR, stacks, slices, uScroll, vScroll, r, g, b, outerAlpha);
            MeshData mesh = buf.build();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
        } else {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            emitSphere(buf, mat, outerR, stacks, slices, r, g, b, outerAlpha);
            emitSphere(buf, mat, innerR, stacks, slices, Math.min(255, r + 28), g, Math.min(255, b + 46), innerAlpha);
            MeshData mesh = buf.build();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    private static ResourceLocation resolveDomeTextureAndShape(EntityShadowDome entity, int[] shapeOut) {
        LivingEntity caster = findCaster(entity);
        if (caster != null) {
            HeroIteration iter = HeroTracker.iter(caster);
            if (iter != null) {
                HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
                if (spec != null) {
                    List<JSRendererProxies.JSProperty> props = spec.getPropertiesByType("fiskheroes:shadowdome");
                    if (!props.isEmpty()) {
                        JSRendererProxies.JSProperty prop = props.get(props.size() - 1);
                        if (prop.shapeKey != null && prop.shapeKey.startsWith("sphere:")) {
                            String dims = prop.shapeKey.substring("sphere:".length());
                            int xIdx = dims.indexOf('x');
                            try {
                                if (xIdx > 0) {
                                    shapeOut[0] = Integer.parseInt(dims.substring(0, xIdx));
                                    shapeOut[1] = Integer.parseInt(dims.substring(xIdx + 1));
                                } else {
                                    shapeOut[0] = Integer.parseInt(dims);
                                }
                            } catch (NumberFormatException ignored) {}
                        }
                        String texKey = prop.texture.baseKey != null ? prop.texture.baseKey : prop.liveryKey;
                        if (texKey != null && !texKey.isEmpty()) {
                            ResourceLocation resolved = spec.resolveTextureKey(texKey, caster);
                            if (resolved != null) {
                                return resolved;
                            }
                        }
                    }
                }
            }
        }
        return textureExists(DEFAULT_TEX) ? DEFAULT_TEX : null;
    }

    private static LivingEntity findCaster(EntityShadowDome entity) {
        if (entity.level() == null) return null;
        int ownerId = entity.getOwnerId();
        if (ownerId >= 0) {
            net.minecraft.world.entity.Entity e = entity.level().getEntity(ownerId);
            if (e instanceof LivingEntity le) {
                return le;
            }
        }
        UUID ownerUuid = entity.getOwnerUuid();
        if (ownerUuid != null) {
            for (Player p : entity.level().players()) {
                if (ownerUuid.equals(p.getUUID())) {
                    return p;
                }
            }
        }
        // Fallback when ownerUuid isn't synced to client: match player's lightsout_id data var
        int domeId = entity.getId();
        for (Player p : entity.level().players()) {
            HeroEntityData data = p.getData(ModAttachments.HERO_DATA);
            if (data.getInt("fiskheroes:lightsout_id") == domeId) {
                return p;
            }
        }
        return null;
    }

    private static boolean textureExists(ResourceLocation rl) {
        if (rl == null) return false;
        return TEX_EXISTS_CACHE.computeIfAbsent(rl, loc -> {
            try {
                if (HeroPackResourceIndex.INSTANCE.exists(loc.getNamespace(), loc.getPath())) {
                    return true;
                }
                return Minecraft.getInstance().getResourceManager().getResource(loc).isPresent();
            } catch (Throwable ignored) {
                return false;
            }
        });
    }

    private static void emitTexturedSphere(BufferBuilder buf, Matrix4f mat, float radius, int stacks, int slices,
                                           float uScroll, float vScroll, int r, int g, int b, int a) {
        if (a <= 0) return;
        for (int i = 0; i < stacks; i++) {
            float phi0 = (float) (-Math.PI * 0.5 + Math.PI * i / stacks);
            float phi1 = (float) (-Math.PI * 0.5 + Math.PI * (i + 1) / stacks);
            float y0 = Mth.sin(phi0) * radius;
            float y1 = Mth.sin(phi1) * radius;
            float cosPhi0 = Mth.cos(phi0) * radius;
            float cosPhi1 = Mth.cos(phi1) * radius;
            float v0 = ((float) i / stacks) * 0.5F + vScroll;
            float v1 = ((float) (i + 1) / stacks) * 0.5F + vScroll;

            for (int j = 0; j < slices; j++) {
                float theta0 = (float) (Math.PI * 2.0 * j / slices);
                float theta1 = (float) (Math.PI * 2.0 * (j + 1) / slices);
                float u0 = ((float) j / slices) + uScroll;
                float u1 = ((float) (j + 1) / slices) + uScroll;

                float x00 = Mth.cos(theta0) * cosPhi0;
                float z00 = Mth.sin(theta0) * cosPhi0;
                float x01 = Mth.cos(theta1) * cosPhi0;
                float z01 = Mth.sin(theta1) * cosPhi0;
                float x11 = Mth.cos(theta1) * cosPhi1;
                float z11 = Mth.sin(theta1) * cosPhi1;
                float x10 = Mth.cos(theta0) * cosPhi1;
                float z10 = Mth.sin(theta0) * cosPhi1;

                buf.addVertex(mat, x00, y0, z00).setUv(u0, v0).setColor(r, g, b, a);
                buf.addVertex(mat, x01, y0, z01).setUv(u1, v0).setColor(r, g, b, a);
                buf.addVertex(mat, x11, y1, z11).setUv(u1, v1).setColor(r, g, b, a);
                buf.addVertex(mat, x10, y1, z10).setUv(u0, v1).setColor(r, g, b, a);
            }
        }
    }

    private static void emitSphere(BufferBuilder buf, Matrix4f mat, float radius, int stacks, int slices,
                                   int r, int g, int b, int a) {
        if (a <= 0) return;
        for (int i = 0; i < stacks; i++) {
            float phi0 = (float) (-Math.PI * 0.5 + Math.PI * i / stacks);
            float phi1 = (float) (-Math.PI * 0.5 + Math.PI * (i + 1) / stacks);
            float y0 = Mth.sin(phi0) * radius;
            float y1 = Mth.sin(phi1) * radius;
            float cosPhi0 = Mth.cos(phi0) * radius;
            float cosPhi1 = Mth.cos(phi1) * radius;

            for (int j = 0; j < slices; j++) {
                float theta0 = (float) (Math.PI * 2.0 * j / slices);
                float theta1 = (float) (Math.PI * 2.0 * (j + 1) / slices);

                float x00 = Mth.cos(theta0) * cosPhi0;
                float z00 = Mth.sin(theta0) * cosPhi0;
                float x01 = Mth.cos(theta1) * cosPhi0;
                float z01 = Mth.sin(theta1) * cosPhi0;
                float x11 = Mth.cos(theta1) * cosPhi1;
                float z11 = Mth.sin(theta1) * cosPhi1;
                float x10 = Mth.cos(theta0) * cosPhi1;
                float z10 = Mth.sin(theta0) * cosPhi1;

                buf.addVertex(mat, x00, y0, z00).setColor(r, g, b, a);
                buf.addVertex(mat, x01, y0, z01).setColor(r, g, b, a);
                buf.addVertex(mat, x11, y1, z11).setColor(r, g, b, a);
                buf.addVertex(mat, x10, y1, z10).setColor(r, g, b, a);
            }
        }
    }

    @Override
    public ResourceLocation getTextureLocation(EntityShadowDome entity) {
        ResourceLocation resolved = resolveDomeTextureAndShape(entity, new int[]{DEFAULT_SLICES, DEFAULT_STACKS});
        return resolved != null ? resolved : FALLBACK_TEX;
    }
}
