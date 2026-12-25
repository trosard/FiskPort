package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.FiskHeroes;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import org.joml.Matrix4f;

import java.util.Random;

/**
 * Custom 1.21.1 dimension sky/fog/cloud renderers faithfully porting FiskHeroes 1.7.10
 * {@code SkyRendererMoon} / {@code WorldProviderMoon} and {@code WorldProviderQR}.
 */
public final class ModDimensionEffects {
    public static final ResourceLocation MOON_EFFECTS = FiskHeroes.id("moon");
    public static final ResourceLocation QUANTUM_REALM_EFFECTS = FiskHeroes.id("quantum_realm");

    private static final ResourceLocation SUN_TEXTURE = FiskHeroes.id("textures/environment/sun.png");
    private static final ResourceLocation EARTH_TEXTURE = FiskHeroes.id("textures/environment/earth.png");
    private static final ResourceLocation EARTH_SHADOW_TEXTURE = FiskHeroes.id("textures/environment/earth_shadow.png");

    private ModDimensionEffects() {
    }

    public static void register(RegisterDimensionSpecialEffectsEvent event) {
        event.register(MOON_EFFECTS, new MoonEffects());
        event.register(QUANTUM_REALM_EFFECTS, new QuantumRealmEffects());
    }

    /**
     * Exact 1.7.10 {@code WorldProviderMoon.cycle(long time, float partialTicks)}.
     */
    private static float moonCycle(long time, float partialTick) {
        return ((float) time + partialTick - 6000.0F) / 24000.0F - 0.5F;
    }

    private static float positiveMod(float value, float modulus) {
        float r = value % modulus;
        return r < 0.0F ? r + modulus : r;
    }

    private static void drawColoredSkyboxCube(Matrix4f mat,
                                              float topR, float topG, float topB,
                                              float midR, float midG, float midB,
                                              float botR, float botG, float botB) {
        final float s = 100.0F;
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buf = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        // +Y (zenith)
        buf.addVertex(mat, -s, s, -s).setColor(topR, topG, topB, 1.0F);
        buf.addVertex(mat,  s, s, -s).setColor(topR, topG, topB, 1.0F);
        buf.addVertex(mat,  s, s,  s).setColor(topR, topG, topB, 1.0F);
        buf.addVertex(mat, -s, s,  s).setColor(topR, topG, topB, 1.0F);

        // -Y (nadir)
        buf.addVertex(mat, -s, -s,  s).setColor(botR, botG, botB, 1.0F);
        buf.addVertex(mat,  s, -s,  s).setColor(botR, botG, botB, 1.0F);
        buf.addVertex(mat,  s, -s, -s).setColor(botR, botG, botB, 1.0F);
        buf.addVertex(mat, -s, -s, -s).setColor(botR, botG, botB, 1.0F);

        // -Z (north)
        buf.addVertex(mat, -s, -s, -s).setColor(botR, botG, botB, 1.0F);
        buf.addVertex(mat,  s, -s, -s).setColor(botR, botG, botB, 1.0F);
        buf.addVertex(mat,  s,  s, -s).setColor(topR, topG, topB, 1.0F);
        buf.addVertex(mat, -s,  s, -s).setColor(topR, topG, topB, 1.0F);

        // +Z (south)
        buf.addVertex(mat,  s, -s,  s).setColor(botR, botG, botB, 1.0F);
        buf.addVertex(mat, -s, -s,  s).setColor(botR, botG, botB, 1.0F);
        buf.addVertex(mat, -s,  s,  s).setColor(topR, topG, topB, 1.0F);
        buf.addVertex(mat,  s,  s,  s).setColor(topR, topG, topB, 1.0F);

        // -X (west)
        buf.addVertex(mat, -s, -s,  s).setColor(midR, midG, midB, 1.0F);
        buf.addVertex(mat, -s, -s, -s).setColor(botR, botG, botB, 1.0F);
        buf.addVertex(mat, -s,  s, -s).setColor(topR, topG, topB, 1.0F);
        buf.addVertex(mat, -s,  s,  s).setColor(midR, midG, midB, 1.0F);

        // +X (east)
        buf.addVertex(mat,  s, -s, -s).setColor(botR, botG, botB, 1.0F);
        buf.addVertex(mat,  s, -s,  s).setColor(midR, midG, midB, 1.0F);
        buf.addVertex(mat,  s,  s,  s).setColor(midR, midG, midB, 1.0F);
        buf.addVertex(mat,  s,  s, -s).setColor(topR, topG, topB, 1.0F);

        BufferUploader.drawWithShader(buf.buildOrThrow());
    }

    public static class MoonEffects extends DimensionSpecialEffects {
        private VertexBuffer staticStarsBuffer;
        private VertexBuffer twinkleStarsBufferA;
        private VertexBuffer twinkleStarsBufferB;

        public MoonEffects() {
            super(Float.NaN, true, SkyType.NONE, false, false);
        }

        @Override
        public float[] getSunriseColor(float timeOfDay, float partialTicks) {
            return null;
        }

        @Override
        public Vec3 getBrightnessDependentFogColor(Vec3 fogColor, float brightness) {
            return Vec3.ZERO;
        }

        @Override
        public boolean isFoggyAt(int x, int y) {
            return false;
        }

        @Override
        public boolean renderClouds(ClientLevel level, int ticks, float partialTick, PoseStack poseStack,
                                    double camX, double camY, double camZ,
                                    Matrix4f modelViewMatrix, Matrix4f projectionMatrix) {
            return true;
        }

        @Override
        public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick,
                                         net.minecraft.client.renderer.LightTexture lightTexture,
                                         double camX, double camY, double camZ) {
            return true;
        }

        private void ensureStarBuffers() {
            if (staticStarsBuffer != null) return;
            staticStarsBuffer = buildStarsBuffer(10842L, 4500, 0.14F, 0.12F, 0.45F, 1.0F);
            twinkleStarsBufferA = buildStarsBuffer(20491L, 1400, 0.16F, 0.14F, 0.55F, 1.0F);
            twinkleStarsBufferB = buildStarsBuffer(31847L, 1400, 0.15F, 0.13F, 0.50F, 1.0F);
        }

        private static VertexBuffer buildStarsBuffer(long seed, int attempts,
                                                     float baseSize, float sizeSpread,
                                                     float minAlpha, float maxAlpha) {
            Random rand = new Random(seed);
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i < attempts; i++) {
                double d0 = rand.nextFloat() * 2.0F - 1.0F;
                double d1 = rand.nextFloat() * 2.0F - 1.0F;
                double d2 = rand.nextFloat() * 2.0F - 1.0F;
                double size = baseSize + rand.nextFloat() * sizeSpread;
                double lenSq = d0 * d0 + d1 * d1 + d2 * d2;
                if (lenSq < 1.0 && lenSq > 0.01) {
                    double invLen = 1.0 / Math.sqrt(lenSq);
                    d0 *= invLen;
                    d1 *= invLen;
                    d2 *= invLen;
                    double px = d0 * 100.0;
                    double py = d1 * 100.0;
                    double pz = d2 * 100.0;
                    double yaw = Math.atan2(d0, d2);
                    double sinY = Math.sin(yaw);
                    double cosY = Math.cos(yaw);
                    double pitch = Math.atan2(Math.sqrt(d0 * d0 + d2 * d2), d1);
                    double sinP = Math.sin(pitch);
                    double cosP = Math.cos(pitch);
                    double spin = rand.nextDouble() * Math.PI * 2.0;
                    double sinS = Math.sin(spin);
                    double cosS = Math.cos(spin);
                    float alpha = minAlpha + rand.nextFloat() * (maxAlpha - minAlpha);
                    float tint = 0.88F + rand.nextFloat() * 0.12F;

                    for (int j = 0; j < 4; j++) {
                        double lx = ((j & 2) - 1) * size;
                        double ly = (((j + 1) & 2) - 1) * size;
                        double rx = lx * cosS - ly * sinS;
                        double ry = ly * cosS + lx * sinS;
                        double ty = rx * sinP;
                        double tz = -rx * cosP;
                        double vx = tz * sinY - ry * cosY;
                        double vz = ry * sinY + tz * cosY;
                        buf.addVertex((float) (px + vx), (float) (py + ty), (float) (pz + vz))
                                .setColor(tint, tint, 1.0F, alpha);
                    }
                }
            }
            VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
            vbo.bind();
            vbo.upload(buf.buildOrThrow());
            VertexBuffer.unbind();
            return vbo;
        }

        @Override
        public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f modelViewMatrix,
                                 Camera camera, Matrix4f projectionMatrix, boolean isFoggy, Runnable setupFog) {
            ensureStarBuffers();
            setupFog.run();
            FogRenderer.setupNoFog();

            PoseStack poseStack = new PoseStack();
            poseStack.mulPose(modelViewMatrix);

            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            // 1. Pitch-black deep space backdrop
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            drawColoredSkyboxCube(poseStack.last().pose(),
                    0.0F, 0.0F, 0.0F,
                    0.0F, 0.0F, 0.0F,
                    0.0F, 0.0F, 0.0F);

            float cycle = moonCycle(level.getDayTime(), partialTick);
            float angle = 1.0F - positiveMod(cycle / 8.0F, 1.0F);
            float timeSec = (ticks + partialTick) * 0.05F;

            // Tilt orbital plane to match 1.7.10 SkyRendererMoon
            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotationDegrees(250.0F));

            // 2. Crisp twinkling starfield + Sun
            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotationDegrees(-25.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F + angle * 360.0F));

            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
            );
            var posColorShader = GameRenderer.getPositionColorShader();
            if (posColorShader != null) {
                Matrix4f starMat = poseStack.last().pose();
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 0.92F);
                staticStarsBuffer.bind();
                staticStarsBuffer.drawWithShader(starMat, projectionMatrix, posColorShader);

                float twinkleA = 0.55F + 0.45F * Mth.sin(timeSec * 1.3F);
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, twinkleA);
                twinkleStarsBufferA.bind();
                twinkleStarsBufferA.drawWithShader(starMat, projectionMatrix, posColorShader);

                float twinkleB = 0.55F + 0.45F * Mth.cos(timeSec * 1.9F + 1.1F);
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, twinkleB);
                twinkleStarsBufferB.bind();
                twinkleStarsBufferB.drawWithShader(starMat, projectionMatrix, posColorShader);
                VertexBuffer.unbind();
            }

            // Bright Sun
            float sunSize = 30.0F;
            Matrix4f sunMat = poseStack.last().pose();
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.setShaderTexture(0, SUN_TEXTURE);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            BufferBuilder sunBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            sunBuf.addVertex(sunMat, -sunSize, 100.0F, -sunSize).setUv(0.0F, 0.0F);
            sunBuf.addVertex(sunMat,  sunSize, 100.0F, -sunSize).setUv(1.0F, 0.0F);
            sunBuf.addVertex(sunMat,  sunSize, 100.0F,  sunSize).setUv(1.0F, 1.0F);
            sunBuf.addVertex(sunMat, -sunSize, 100.0F,  sunSize).setUv(0.0F, 1.0F);
            BufferUploader.drawWithShader(sunBuf.buildOrThrow());

            poseStack.popPose();

            // 3. Rotating textured Earth (4 atlas layers from earth.png + rim earth_shadow.png)
            RenderSystem.defaultBlendFunc();
            float rotation = positiveMod(cycle / 8.0F - cycle, 1.0F);
            float clouds = positiveMod(cycle / 8.0F - cycle - cycle / 6.0F, 1.0F);
            float shadow = positiveMod(cycle / 8.0F * 2.0F + 1.0F, 2.0F);
            float res = 0.375F;
            float w = 15.0F;
            Matrix4f earthMat = poseStack.last().pose();

            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.setShaderTexture(0, EARTH_TEXTURE);

            // Band 0 (v = 0.00..0.25): Earth surface map
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            drawEarthQuad(earthMat, -w, w, rotation, rotation + res, 0.0F, 0.25F);

            // Band 2 (v = 0.50..0.75): Drifting cloud layer
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 0.8F);
            drawEarthQuad(earthMat, -w, w, clouds, clouds + res, 0.50F, 0.75F);

            // Band 1 (v = 0.25..0.50): Night-side terminator shadow
            float minX = Math.max(1.0F - shadow, 0.0F);
            float maxX = 1.0F - Math.min(2.0F - shadow, 1.0F);
            float shadowMinU = rotation + minX * res;
            float shadowMaxU = rotation + res - maxX * res;
            if (shadowMaxU > shadowMinU) {
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 0.9F);
                drawEarthQuad(earthMat, -w + w * maxX * 2.0F, w - w * minX * 2.0F,
                        shadowMinU, shadowMaxU, 0.25F, 0.50F);
            }

            // Band 3 (v = 0.75..1.00): Spherical rim darkening embedded in earth.png
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            drawEarthQuad(earthMat, -w, w, 0.0F, res, 0.75F, 1.00F);

            // Crisp soft shadow edge from earth_shadow.png
            RenderSystem.setShaderTexture(0, EARTH_SHADOW_TEXTURE);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 0.55F);
            drawEarthQuad(earthMat, -w, w, 0.0F, 1.0F, 0.0F, 1.0F);

            poseStack.popPose();

            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            return true;
        }

        private static void drawEarthQuad(Matrix4f mat, float leftX, float rightX,
                                          float minU, float maxU, float minV, float maxV) {
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            buf.addVertex(mat, leftX,  -100.0F,  15.0F).setUv(maxU, minV);
            buf.addVertex(mat, rightX, -100.0F,  15.0F).setUv(minU, minV);
            buf.addVertex(mat, rightX, -100.0F, -15.0F).setUv(minU, maxV);
            buf.addVertex(mat, leftX,  -100.0F, -15.0F).setUv(maxU, maxV);
            BufferUploader.drawWithShader(buf.buildOrThrow());
        }
    }

    public static class QuantumRealmEffects extends DimensionSpecialEffects {
        public QuantumRealmEffects() {
            super(Float.NaN, false, SkyType.NONE, false, true);
        }

        @Override
        public float[] getSunriseColor(float timeOfDay, float partialTicks) {
            return null;
        }

        @Override
        public Vec3 getBrightnessDependentFogColor(Vec3 fogColor, float brightness) {
            // Exact 1.7.10 WorldProviderQR teal-green fog color
            return new Vec3(0.2, 0.5, 0.3);
        }

        @Override
        public boolean isFoggyAt(int x, int y) {
            return true;
        }

        @Override
        public boolean renderClouds(ClientLevel level, int ticks, float partialTick, PoseStack poseStack,
                                    double camX, double camY, double camZ,
                                    Matrix4f modelViewMatrix, Matrix4f projectionMatrix) {
            return true;
        }

        @Override
        public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick,
                                         net.minecraft.client.renderer.LightTexture lightTexture,
                                         double camX, double camY, double camZ) {
            return true;
        }

        @Override
        public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f modelViewMatrix,
                                 Camera camera, Matrix4f projectionMatrix, boolean isFoggy, Runnable setupFog) {
            setupFog.run();
            PoseStack poseStack = new PoseStack();
            poseStack.mulPose(modelViewMatrix);

            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            // Deep emerald-teal void backdrop matching 1.7.10 WorldProviderQR sky (0.2, 0.25, 0.2) & fog (0.2, 0.5, 0.3)
            drawColoredSkyboxCube(poseStack.last().pose(),
                    0.06F, 0.16F, 0.12F,
                    0.12F, 0.30F, 0.20F,
                    0.04F, 0.12F, 0.09F);

            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            return true;
        }
    }
}
