package com.fiskmods.heroes.client.render.tile;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.item.BulletRegistry;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Renders all 540 {@code ItemBullet} variants by compositing the authentic 1.7.10
 * {@code bullet_casing_<name>.png} and {@code bullet_tip_<name>.png} layers,
 * including full animated spritesheet frame slicing (e.g. {@code bullet_tip_eternium.png} 16x256).
 */
public class BulletItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final BulletItemRenderer INSTANCE = new BulletItemRenderer();

    private static final Map<String, ResourceLocation> CASING_TEX = new ConcurrentHashMap<>();
    private static final Map<String, ResourceLocation> TIP_TEX = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, SpriteAnimInfo> ANIM_CACHE = new ConcurrentHashMap<>();

    public record SpriteAnimInfo(int frameCount, int frametime, int[] frameOrder) {
        public static final SpriteAnimInfo STATIC = new SpriteAnimInfo(1, 1, null);

        public float[] computeVRange(long gameTicks) {
            if (frameCount <= 1) {
                return new float[]{0.0F, 1.0F};
            }
            int step = (int) (Math.max(0L, gameTicks) / Math.max(1, frametime));
            int frameIdx;
            if (frameOrder != null && frameOrder.length > 0) {
                frameIdx = Math.floorMod(frameOrder[Math.floorMod(step, frameOrder.length)], frameCount);
            } else {
                frameIdx = Math.floorMod(step, frameCount);
            }
            float v0 = (float) frameIdx / (float) frameCount;
            float v1 = (float) (frameIdx + 1) / (float) frameCount;
            return new float[]{v0, v1};
        }
    }

    private BulletItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static void clearCache() {
        ANIM_CACHE.clear();
    }

    private static ResourceLocation casingTex(String key) {
        return CASING_TEX.computeIfAbsent(key, k -> FiskHeroes.id("textures/item/bullets/bullet_casing_" + k + ".png"));
    }

    private static ResourceLocation tipTex(String key) {
        return TIP_TEX.computeIfAbsent(key, k -> FiskHeroes.id("textures/item/bullets/bullet_tip_" + k + ".png"));
    }

    private static SpriteAnimInfo getAnimInfo(ResourceLocation tex) {
        return ANIM_CACHE.computeIfAbsent(tex, BulletItemRenderer::loadAnimInfo);
    }

    private static SpriteAnimInfo loadAnimInfo(ResourceLocation tex) {
        try {
            var rm = Minecraft.getInstance().getResourceManager();
            Optional<Resource> resOpt = rm.getResource(tex);
            if (resOpt.isEmpty()) return SpriteAnimInfo.STATIC;
            int width;
            int height;
            try (InputStream in = resOpt.get().open()) {
                byte[] hdr = in.readNBytes(24);
                if (hdr.length < 24 || (hdr[0] & 0xFF) != 0x89 || hdr[1] != 'P' || hdr[2] != 'N' || hdr[3] != 'G') {
                    return SpriteAnimInfo.STATIC;
                }
                width = ((hdr[16] & 0xFF) << 24) | ((hdr[17] & 0xFF) << 16) | ((hdr[18] & 0xFF) << 8) | (hdr[19] & 0xFF);
                height = ((hdr[20] & 0xFF) << 24) | ((hdr[21] & 0xFF) << 16) | ((hdr[22] & 0xFF) << 8) | (hdr[23] & 0xFF);
            }
            if (width <= 0 || height <= width) {
                return SpriteAnimInfo.STATIC;
            }
            int frameCount = Math.max(1, height / width);
            int frametime = 1;
            int[] frameOrder = null;

            ResourceLocation metaLoc = ResourceLocation.fromNamespaceAndPath(tex.getNamespace(), tex.getPath() + ".mcmeta");
            Optional<Resource> metaOpt = rm.getResource(metaLoc);
            if (metaOpt.isPresent()) {
                try (InputStreamReader reader = new InputStreamReader(metaOpt.get().open(), StandardCharsets.UTF_8)) {
                    JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                    if (root.has("animation") && root.get("animation").isJsonObject()) {
                        JsonObject anim = root.getAsJsonObject("animation");
                        if (anim.has("frametime") && anim.get("frametime").isJsonPrimitive()) {
                            frametime = Math.max(1, anim.get("frametime").getAsInt());
                        }
                        if (anim.has("frames") && anim.get("frames").isJsonArray()) {
                            JsonArray arr = anim.getAsJsonArray("frames");
                            int[] parsed = new int[arr.size()];
                            int count = 0;
                            for (JsonElement el : arr) {
                                if (el.isJsonPrimitive()) {
                                    parsed[count++] = el.getAsInt();
                                } else if (el.isJsonObject() && el.getAsJsonObject().has("index")) {
                                    parsed[count++] = el.getAsJsonObject().get("index").getAsInt();
                                }
                            }
                            if (count > 0) {
                                frameOrder = (count == parsed.length) ? parsed : java.util.Arrays.copyOf(parsed, count);
                            }
                        }
                    }
                } catch (Throwable ignored) {}
            }
            return new SpriteAnimInfo(frameCount, frametime, frameOrder);
        } catch (Throwable ignored) {
            return SpriteAnimInfo.STATIC;
        }
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        ModDataComponents.BulletData data = BulletRegistry.getData(stack);
        ResourceLocation casing = casingTex(BulletRegistry.Casing.byId(data.casing()).key);
        ResourceLocation tip = tipTex(BulletRegistry.Tip.byId(data.tip()).key);
        boolean isGui = ctx == ItemDisplayContext.GUI;

        long ticks = Util.getMillis() / 50L;
        float[] casingV = getAnimInfo(casing).computeVRange(ticks);
        float[] tipV = getAnimInfo(tip).computeVRange(ticks);

        poseStack.pushPose();
        PoseStack.Pose pose = poseStack.last();
        if (isGui) {
            // Render casing then tip on top with zero diffuse dimming
            drawUnlitQuad(buffer.getBuffer(RenderType.text(casing)), pose, 0.50F, casingV[0], casingV[1]);
            drawUnlitQuad(buffer.getBuffer(RenderType.text(tip)), pose, 0.51F, tipV[0], tipV[1]);
        } else {
            drawLitQuad(buffer.getBuffer(RenderType.entityCutoutNoCull(casing)), pose, 0.50F, packedLight, OverlayTexture.NO_OVERLAY, casingV[0], casingV[1]);
            drawLitQuad(buffer.getBuffer(RenderType.entityCutoutNoCull(tip)), pose, 0.505F, packedLight, OverlayTexture.NO_OVERLAY, tipV[0], tipV[1]);
        }
        poseStack.popPose();
    }

    private static void drawUnlitQuad(VertexConsumer vc, PoseStack.Pose pose, float z, float v0, float v1) {
        vc.addVertex(pose, 0.0F, 0.0F, z).setColor(255, 255, 255, 255).setUv(0.0F, v1).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(pose, 1.0F, 0.0F, z).setColor(255, 255, 255, 255).setUv(1.0F, v1).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(pose, 1.0F, 1.0F, z).setColor(255, 255, 255, 255).setUv(1.0F, v0).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(pose, 0.0F, 1.0F, z).setColor(255, 255, 255, 255).setUv(0.0F, v0).setLight(LightTexture.FULL_BRIGHT);
    }

    private static void drawLitQuad(VertexConsumer vc, PoseStack.Pose pose, float z, int light, int overlay, float v0, float v1) {
        vc.addVertex(pose, 0.0F, 0.0F, z).setColor(255, 255, 255, 255).setUv(0.0F, v1).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, 1);
        vc.addVertex(pose, 1.0F, 0.0F, z).setColor(255, 255, 255, 255).setUv(1.0F, v1).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, 1);
        vc.addVertex(pose, 1.0F, 1.0F, z).setColor(255, 255, 255, 255).setUv(1.0F, v0).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, 1);
        vc.addVertex(pose, 0.0F, 1.0F, z).setColor(255, 255, 255, 255).setUv(0.0F, v0).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, 1);
    }
}
