package com.fiskmods.heroes.client.render.tile;

import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTextureResolver;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Renders authentic 16x16 pixel-art superhero armor item icons from {@code textures/items/heroes/*.png}
 * (honoring {@code renderer.setItemIcons(...)} / {@code renderer.setItemIcon(...)}).
 * Uses unlit {@link RenderType#text(ResourceLocation)} in GUI so icons match vanilla
 * {@code minecraft:item/generated} brightness and true colors without directional diffuse dimming,
 * and a cached vanilla-accurate 1/16-block-thick ({@code 7.5/16..8.5/16}) 3D pixel-extruded mesh
 * in non-GUI contexts (third-person, first-person, ground, fixed, head).
 */
public class HeroArmorItemRenderer extends BlockEntityWithoutLevelRenderer {
    private static volatile HeroArmorItemRenderer instance;

    public static HeroArmorItemRenderer getInstance() {
        HeroArmorItemRenderer cur = instance;
        if (cur == null) {
            synchronized (HeroArmorItemRenderer.class) {
                cur = instance;
                if (cur == null) {
                    cur = new HeroArmorItemRenderer();
                    instance = cur;
                }
            }
        }
        return cur;
    }

    public static final float Z_BACK = 7.5F / 16.0F;
    public static final float Z_FRONT = 8.5F / 16.0F;

    public record EdgeQuad(
            float x0, float y0, float z0, float u0, float v0,
            float x1, float y1, float z1, float u1, float v1,
            float x2, float y2, float z2, float u2, float v2,
            float x3, float y3, float z3, float u3, float v3,
            float nx, float ny, float nz
    ) {}

    private static final Map<String, List<EdgeQuad>> EXTRUDED_CACHE = new ConcurrentHashMap<>();

    private static final EquipmentSlot[] EQUIP_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private HeroArmorItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static void clearCache() {
        EXTRUDED_CACHE.clear();
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext displayContext, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (!(stack.getItem() instanceof ItemHeroArmor armor)) return;
        HeroIteration iter = ItemHeroArmor.get(stack);
        if (iter == null) return;

        int slotIdx = Math.max(0, Math.min(3, armor.armorSlotIndex));
        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
        boolean isGui = displayContext == ItemDisplayContext.GUI;

        ResourceLocation itemIcon = HeroRendererSpec.resolveItemIcon(iter, spec, slotIdx);
        if (itemIcon != null) {
            float[] uv = HeroRendererSpec.resolveItemIconUv(itemIcon);
            float v0 = uv[0];
            float v1 = uv[1];
            poseStack.pushPose();
            PoseStack.Pose pose = poseStack.last();
            if (isGui) {
                VertexConsumer vc = buffer.getBuffer(RenderType.text(itemIcon));
                unlitQuad(vc, pose, 0.0F, 0.0F, 0.50F, 1.0F, 1.0F, 0.0F, v0, 1.0F, v1);
            } else {
                VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(itemIcon));
                litQuadFront(vc, pose, 0.0F, 0.0F, Z_FRONT, 1.0F, 1.0F, 0.0F, v0, 1.0F, v1, packedLight, packedOverlay);
                litQuadBack(vc, pose, 0.0F, 0.0F, Z_BACK, 1.0F, 1.0F, 0.0F, v0, 1.0F, v1, packedLight, packedOverlay);
                for (EdgeQuad eq : getEdgeQuads(itemIcon, v0, v1)) {
                    emitEdgeQuad(vc, pose, eq, packedLight, packedOverlay);
                }
            }
            poseStack.popPose();
            return;
        }

        // Fallback: crop front-facing silhouette from 64x64 suit skin texture
        ResourceLocation baseTex = spec != null ? spec.resolveBaseTexture(null, slotIdx) : null;
        if (baseTex == null) {
            baseTex = HeroTextureResolver.resolveArmorTexture(iter, EQUIP_SLOTS[slotIdx]);
        }
        ResourceLocation lightsTex = spec != null ? spec.resolveLightsTexture(null, slotIdx) : null;
        if (lightsTex == null) {
            lightsTex = HeroTextureResolver.resolveEmissiveArmorTexture(iter, EQUIP_SLOTS[slotIdx]);
        }

        poseStack.pushPose();
        if (isGui) {
            VertexConsumer vc = buffer.getBuffer(RenderType.text(baseTex));
            drawArmorIcon(poseStack, vc, slotIdx, LightTexture.FULL_BRIGHT, packedOverlay, true);
            if (lightsTex != null) {
                VertexConsumer lvc = buffer.getBuffer(RenderType.text(lightsTex));
                drawArmorIcon(poseStack, lvc, slotIdx, LightTexture.FULL_BRIGHT, packedOverlay, true);
            }
        } else {
            VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(baseTex));
            drawArmorIcon(poseStack, vc, slotIdx, packedLight, packedOverlay, false);
            if (lightsTex != null) {
                VertexConsumer lvc = buffer.getBuffer(RenderType.eyes(lightsTex));
                drawArmorIcon(poseStack, lvc, slotIdx, LightTexture.FULL_BRIGHT, packedOverlay, false);
            }
        }
        poseStack.popPose();
    }

    private static List<EdgeQuad> getEdgeQuads(ResourceLocation iconTex, float v0, float v1) {
        String key = iconTex + "|" + Float.floatToRawIntBits(v0) + "|" + Float.floatToRawIntBits(v1);
        return EXTRUDED_CACHE.computeIfAbsent(key, k -> computeEdgeQuads(iconTex, v0, v1));
    }

    private static List<EdgeQuad> computeEdgeQuads(ResourceLocation iconTex, float v0, float v1) {
        byte[] bytes = loadIconBytes(iconTex);
        if (bytes == null || bytes.length == 0) {
            return Collections.emptyList();
        }
        try (NativeImage img = NativeImage.read(new ByteArrayInputStream(bytes))) {
            int imgW = img.getWidth();
            int imgH = img.getHeight();
            if (imgW <= 0 || imgH <= 0) {
                return Collections.emptyList();
            }
            int frameY = Math.max(0, Math.min(imgH - 1, Math.round(v0 * imgH)));
            int frameH = Math.max(1, Math.min(imgH - frameY, Math.round((v1 - v0) * imgH)));
            boolean[] opaque = new boolean[imgW * frameH];
            for (int py = 0; py < frameH; py++) {
                int iy = frameY + py;
                int rowOff = py * imgW;
                for (int px = 0; px < imgW; px++) {
                    int alpha = (img.getPixelRGBA(px, iy) >>> 24) & 0xFF;
                    opaque[rowOff + px] = alpha > 0;
                }
            }
            return buildEdgeQuads(imgW, frameH, frameY, imgH, opaque);
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    private static byte[] loadIconBytes(ResourceLocation iconTex) {
        String ns = iconTex.getNamespace().toLowerCase(Locale.ROOT);
        String path = iconTex.getPath().toLowerCase(Locale.ROOT);
        byte[] bytes = HeroPackResourceIndex.INSTANCE.readBytes(ns, path);
        if (bytes != null) {
            return bytes;
        }
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getResourceManager() != null) {
                var resOpt = mc.getResourceManager().getResource(iconTex);
                if (resOpt.isPresent()) {
                    try (var is = resOpt.get().open()) {
                        return is.readAllBytes();
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /**
     * Builds merged, outward-normal side edge quads spanning {@link #Z_BACK}..{@link #Z_FRONT}
     * along every opaque-to-transparent boundary of the active frame slice.
     * Exposed statically so JUnit tests can verify extrusion geometry without a GL context.
     */
    public static List<EdgeQuad> buildEdgeQuads(int frameW, int frameH, int frameY, int imgH, boolean[] opaque) {
        if (frameW <= 0 || frameH <= 0 || imgH <= 0 || opaque == null || opaque.length < frameW * frameH) {
            return Collections.emptyList();
        }
        List<EdgeQuad> out = new ArrayList<>();

        // TOP (+Y) and BOTTOM (-Y) horizontal runs
        for (int py = 0; py < frameH; py++) {
            float yTop = 1.0F - (float) py / (float) frameH;
            float yBot = 1.0F - (float) (py + 1) / (float) frameH;
            float vMid = (frameY + py + 0.5F) / (float) imgH;

            int topStart = -1;
            int botStart = -1;
            for (int px = 0; px <= frameW; px++) {
                boolean sol = px < frameW && opaque[py * frameW + px];
                boolean needTop = sol && (py == 0 || !opaque[(py - 1) * frameW + px]);
                boolean needBot = sol && (py == frameH - 1 || !opaque[(py + 1) * frameW + px]);

                if (needTop && topStart == -1) {
                    topStart = px;
                } else if (!needTop && topStart != -1) {
                    float x0 = (float) topStart / (float) frameW;
                    float x1 = (float) px / (float) frameW;
                    out.add(new EdgeQuad(
                            x0, yTop, Z_FRONT, x0, vMid,
                            x1, yTop, Z_FRONT, x1, vMid,
                            x1, yTop, Z_BACK, x1, vMid,
                            x0, yTop, Z_BACK, x0, vMid,
                            0.0F, 1.0F, 0.0F
                    ));
                    topStart = -1;
                }

                if (needBot && botStart == -1) {
                    botStart = px;
                } else if (!needBot && botStart != -1) {
                    float x0 = (float) botStart / (float) frameW;
                    float x1 = (float) px / (float) frameW;
                    out.add(new EdgeQuad(
                            x0, yBot, Z_BACK, x0, vMid,
                            x1, yBot, Z_BACK, x1, vMid,
                            x1, yBot, Z_FRONT, x1, vMid,
                            x0, yBot, Z_FRONT, x0, vMid,
                            0.0F, -1.0F, 0.0F
                    ));
                    botStart = -1;
                }
            }
        }

        // LEFT (-X) and RIGHT (+X) vertical runs
        for (int px = 0; px < frameW; px++) {
            float xLeft = (float) px / (float) frameW;
            float xRight = (float) (px + 1) / (float) frameW;
            float uMid = (px + 0.5F) / (float) frameW;

            int leftStart = -1;
            int rightStart = -1;
            for (int py = 0; py <= frameH; py++) {
                boolean sol = py < frameH && opaque[py * frameW + px];
                boolean needLeft = sol && (px == 0 || !opaque[py * frameW + (px - 1)]);
                boolean needRight = sol && (px == frameW - 1 || !opaque[py * frameW + (px + 1)]);

                if (needLeft && leftStart == -1) {
                    leftStart = py;
                } else if (!needLeft && leftStart != -1) {
                    float yTop = 1.0F - (float) leftStart / (float) frameH;
                    float yBot = 1.0F - (float) py / (float) frameH;
                    float vTop = (frameY + leftStart) / (float) imgH;
                    float vBot = (frameY + py) / (float) imgH;
                    out.add(new EdgeQuad(
                            xLeft, yBot, Z_BACK, uMid, vBot,
                            xLeft, yBot, Z_FRONT, uMid, vBot,
                            xLeft, yTop, Z_FRONT, uMid, vTop,
                            xLeft, yTop, Z_BACK, uMid, vTop,
                            -1.0F, 0.0F, 0.0F
                    ));
                    leftStart = -1;
                }

                if (needRight && rightStart == -1) {
                    rightStart = py;
                } else if (!needRight && rightStart != -1) {
                    float yTop = 1.0F - (float) rightStart / (float) frameH;
                    float yBot = 1.0F - (float) py / (float) frameH;
                    float vTop = (frameY + rightStart) / (float) imgH;
                    float vBot = (frameY + py) / (float) imgH;
                    out.add(new EdgeQuad(
                            xRight, yBot, Z_FRONT, uMid, vBot,
                            xRight, yBot, Z_BACK, uMid, vBot,
                            xRight, yTop, Z_BACK, uMid, vTop,
                            xRight, yTop, Z_FRONT, uMid, vTop,
                            1.0F, 0.0F, 0.0F
                    ));
                    rightStart = -1;
                }
            }
        }

        return out;
    }

    private void drawArmorIcon(PoseStack poseStack, VertexConsumer vc, int slotIdx, int light, int overlay, boolean unlit) {
        PoseStack.Pose pose = poseStack.last();
        switch (slotIdx) {
            case 0 -> {
                boxPart(vc, pose, 0.14F, 0.14F, 0.86F, 0.86F, 8 / 64F, 8 / 64F, 16 / 64F, 16 / 64F, light, overlay, unlit, 0.0F);
                boxPart(vc, pose, 0.12F, 0.12F, 0.88F, 0.88F, 40 / 64F, 8 / 64F, 48 / 64F, 16 / 64F, light, overlay, unlit, 0.005F);
            }
            case 1 -> {
                boxPart(vc, pose, 0.28F, 0.12F, 0.72F, 0.88F, 20 / 64F, 20 / 64F, 28 / 64F, 32 / 64F, light, overlay, unlit, 0.0F);
                boxPart(vc, pose, 0.06F, 0.14F, 0.28F, 0.86F, 44 / 64F, 20 / 64F, 48 / 64F, 32 / 64F, light, overlay, unlit, -0.004F);
                boxPart(vc, pose, 0.72F, 0.14F, 0.94F, 0.86F, 36 / 64F, 52 / 64F, 40 / 64F, 64 / 64F, light, overlay, unlit, -0.004F);
            }
            case 2 -> {
                boxPart(vc, pose, 0.24F, 0.68F, 0.76F, 0.88F, 20 / 64F, 28 / 64F, 28 / 64F, 32 / 64F, light, overlay, unlit, 0.0F);
                boxPart(vc, pose, 0.24F, 0.12F, 0.48F, 0.68F, 4 / 64F, 20 / 64F, 8 / 64F, 30 / 64F, light, overlay, unlit, -0.004F);
                boxPart(vc, pose, 0.52F, 0.12F, 0.76F, 0.68F, 20 / 64F, 52 / 64F, 24 / 64F, 62 / 64F, light, overlay, unlit, -0.004F);
            }
            default -> {
                boxPart(vc, pose, 0.18F, 0.18F, 0.46F, 0.54F, 4 / 64F, 27 / 64F, 8 / 64F, 32 / 64F, light, overlay, unlit, 0.0F);
                boxPart(vc, pose, 0.54F, 0.18F, 0.82F, 0.54F, 20 / 64F, 59 / 64F, 24 / 64F, 64 / 64F, light, overlay, unlit, 0.0F);
            }
        }
    }

    private static void boxPart(VertexConsumer vc, PoseStack.Pose pose,
                                float x0, float y0, float x1, float y1,
                                float u0, float v0, float u1, float v1,
                                int light, int overlay, boolean unlit, float zOffset) {
        if (unlit) {
            unlitQuad(vc, pose, x0, y0, 0.50F + zOffset, x1, y1, u0, v0, u1, v1);
            return;
        }
        float zF = Z_FRONT + zOffset;
        float zB = Z_BACK - zOffset;
        litQuadFront(vc, pose, x0, y0, zF, x1, y1, u0, v0, u1, v1, light, overlay);
        litQuadBack(vc, pose, x0, y0, zB, x1, y1, u0, v0, u1, v1, light, overlay);
        // 4 side walls
        float vMid = (v0 + v1) * 0.5F;
        float uMid = (u0 + u1) * 0.5F;
        emitEdgeQuad(vc, pose, new EdgeQuad(
                x0, y1, zF, u0, v0, x1, y1, zF, u1, v0, x1, y1, zB, u1, v0, x0, y1, zB, u0, v0, 0, 1, 0), light, overlay);
        emitEdgeQuad(vc, pose, new EdgeQuad(
                x0, y0, zB, u0, v1, x1, y0, zB, u1, v1, x1, y0, zF, u1, v1, x0, y0, zF, u0, v1, 0, -1, 0), light, overlay);
        emitEdgeQuad(vc, pose, new EdgeQuad(
                x0, y0, zB, u0, v1, x0, y0, zF, u0, v1, x0, y1, zF, u0, v0, x0, y1, zB, u0, v0, -1, 0, 0), light, overlay);
        emitEdgeQuad(vc, pose, new EdgeQuad(
                x1, y0, zF, u1, v1, x1, y0, zB, u1, v1, x1, y1, zB, u1, v0, x1, y1, zF, u1, v0, 1, 0, 0), light, overlay);
        // keep locals referenced harmlessly
        if (Float.isNaN(uMid + vMid)) return;
    }

    private static void emitEdgeQuad(VertexConsumer vc, PoseStack.Pose pose, EdgeQuad q, int light, int overlay) {
        vc.addVertex(pose, q.x0, q.y0, q.z0).setColor(255, 255, 255, 255).setUv(q.u0, q.v0).setOverlay(overlay).setLight(light).setNormal(pose, q.nx, q.ny, q.nz);
        vc.addVertex(pose, q.x1, q.y1, q.z1).setColor(255, 255, 255, 255).setUv(q.u1, q.v1).setOverlay(overlay).setLight(light).setNormal(pose, q.nx, q.ny, q.nz);
        vc.addVertex(pose, q.x2, q.y2, q.z2).setColor(255, 255, 255, 255).setUv(q.u2, q.v2).setOverlay(overlay).setLight(light).setNormal(pose, q.nx, q.ny, q.nz);
        vc.addVertex(pose, q.x3, q.y3, q.z3).setColor(255, 255, 255, 255).setUv(q.u3, q.v3).setOverlay(overlay).setLight(light).setNormal(pose, q.nx, q.ny, q.nz);
    }

    private static void unlitQuad(VertexConsumer vc, PoseStack.Pose pose,
                                  float x0, float y0, float z, float x1, float y1,
                                  float u0, float v0, float u1, float v1) {
        vc.addVertex(pose, x0, y0, z).setColor(255, 255, 255, 255).setUv(u0, v1).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(pose, x1, y0, z).setColor(255, 255, 255, 255).setUv(u1, v1).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(pose, x1, y1, z).setColor(255, 255, 255, 255).setUv(u1, v0).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(pose, x0, y1, z).setColor(255, 255, 255, 255).setUv(u0, v0).setLight(LightTexture.FULL_BRIGHT);
    }

    private static void litQuadFront(VertexConsumer vc, PoseStack.Pose pose,
                                     float x0, float y0, float z, float x1, float y1,
                                     float u0, float v0, float u1, float v1,
                                     int light, int overlay) {
        vc.addVertex(pose, x0, y0, z).setColor(255, 255, 255, 255).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, 1);
        vc.addVertex(pose, x1, y0, z).setColor(255, 255, 255, 255).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, 1);
        vc.addVertex(pose, x1, y1, z).setColor(255, 255, 255, 255).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, 1);
        vc.addVertex(pose, x0, y1, z).setColor(255, 255, 255, 255).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, 1);
    }

    private static void litQuadBack(VertexConsumer vc, PoseStack.Pose pose,
                                    float x0, float y0, float z, float x1, float y1,
                                    float u0, float v0, float u1, float v1,
                                    int light, int overlay) {
        vc.addVertex(pose, x1, y0, z).setColor(255, 255, 255, 255).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x0, y0, z).setColor(255, 255, 255, 255).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x0, y1, z).setColor(255, 255, 255, 255).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
        vc.addVertex(pose, x1, y1, z).setColor(255, 255, 255, 255).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
    }
}
