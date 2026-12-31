package com.fiskmods.heroes.client.render.tile;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.render.hero.JSRendererProxies;
import com.fiskmods.heroes.client.render.model.TabulaModel;
import com.fiskmods.heroes.client.render.weapon.FiskTagWeaponRendererRegistry;
import com.fiskmods.heroes.client.render.weapon.FiskTagWeaponRendererSpec;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.item.weapon.FiskTagWeaponRegistry;
import com.fiskmods.heroes.common.item.weapon.ItemFiskTagWeapon;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.io.ByteArrayInputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Renders authentic 3D FiskTag weapon {@code .tbl} models driven by HeroPack
 * {@code renderers/fisktag/weapons/*.js} scripts (including Tabula v5 models like
 * Mj&#246;lnir, Stormbreaker, Double-Edged Sword, Wonder Woman's Sword, and guns),
 * with FSK weapon animations, emissive light overlays, glint, and crisp 2D
 * {@code /inventory/} sprites in GUI slots.
 */
public class FiskTagWeaponItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final FiskTagWeaponItemRenderer INSTANCE = new FiskTagWeaponItemRenderer();
    private static final ResourceLocation FALLBACK_ICON = FiskHeroes.id("textures/item/sword_blade_katana.png");
    private static final float[] FULL_UV = {0.0F, 0.0F, 1.0F, 1.0F};
    private static final Map<ResourceLocation, float[]> ICON_UV_CACHE = new ConcurrentHashMap<>();

    /** Optional holder override so 3rd-person callers can drive weapon animations, aiming, and scoping. */
    public static final ThreadLocal<LivingEntity> CURRENT_HOLDER = new ThreadLocal<>();

    private static final ThreadLocal<JSRendererProxies.AnimationData> ANIM_DATA_TL =
            ThreadLocal.withInitial(JSRendererProxies.AnimationData::new);

    private FiskTagWeaponItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext displayContext, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        String weaponType = ItemFiskTagWeapon.getWeaponType(stack);
        FiskTagWeaponRegistry.WeaponDef def = ItemFiskTagWeapon.getWeaponDef(stack);
        FiskTagWeaponRendererSpec spec = FiskTagWeaponRendererRegistry.INSTANCE.get(weaponType);
        ResourceLocation iconTex = (def != null && def.iconTexture() != null) ? def.iconTexture() : FALLBACK_ICON;

        boolean isGui = displayContext == ItemDisplayContext.GUI;
        if (isGui) {
            // Prefer authentic crisp 2D inventory sprite when the pack provides one
            boolean hasInventorySprite = def != null
                    && def.iconTexture() != null
                    && def.iconTexture().getPath().contains("/inventory/");
            if (hasInventorySprite || spec == null) {
                renderGuiQuad(poseStack, buffer, iconTex);
                return;
            }
            if (render3DWeapon(stack, def, spec, displayContext, poseStack, buffer, LightTexture.FULL_BRIGHT, packedOverlay)) {
                return;
            }
            renderGuiQuad(poseStack, buffer, iconTex);
            return;
        }

        if (spec != null && render3DWeapon(stack, def, spec, displayContext, poseStack, buffer, packedLight, packedOverlay)) {
            return;
        }

        renderWorldQuadFallback(poseStack, buffer, iconTex, packedLight);
    }

    private boolean render3DWeapon(ItemStack stack, FiskTagWeaponRegistry.WeaponDef def,
                                   FiskTagWeaponRendererSpec spec, ItemDisplayContext ctx,
                                   PoseStack poseStack, MultiBufferSource buffer,
                                   int packedLight, int packedOverlay) {
        Minecraft mc = Minecraft.getInstance();
        LivingEntity entity = resolveHolder(mc, stack, ctx);
        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(false);
        JSEntity.setRenderPartialTick(partialTick);

        boolean isLeft = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        float m = isLeft ? -1.0F : 1.0F;
        String holdingPose = def != null ? def.holdingPose() : "SINGLE";
        boolean isDouble = "DOUBLE".equalsIgnoreCase(holdingPose);
        boolean isDual = "DUAL".equalsIgnoreCase(holdingPose);

        String legacyRenderType = switch (ctx) {
            case FIRST_PERSON_RIGHT_HAND, FIRST_PERSON_LEFT_HAND -> "EQUIPPED_FIRST_PERSON";
            case THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND -> "EQUIPPED";
            case GUI -> "INVENTORY";
            default -> "ENTITY";
        };

        float aiming = 0.0F;
        float scope = 0.0F;
        float cs = 0.0F;
        if (entity != null) {
            try {
                HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
                float rawAim = data.getInterpolatedFloat("fiskheroes:aiming_timer", partialTick);
                aiming = rawAim * rawAim * (3.0F - 2.0F * rawAim);
                scope = data.getInterpolatedFloat("fiskheroes:scope_timer", partialTick);
                if (scope > 0.0F) {
                    cs = 1.0F - Mth.cos(scope * (float) Math.PI / 2.0F);
                    scope = Mth.sin(scope * (float) Math.PI / 2.0F);
                }
            } catch (Throwable ignored) {}
        }

        poseStack.pushPose();
        // Shift from unit item box corner [0,1]^3 to center
        poseStack.translate(0.5F, 0.5F, 0.5F);

        // Apply authentic arm-space grip position & orientation at exact 1.7.10 scale
        if (ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND) {
            if (isDouble) {
                poseStack.mulPose(Axis.YP.rotationDegrees(m * 45.0F));
                poseStack.scale(0.4F, 0.4F, 0.4F);
                poseStack.translate(
                        (0.6F + aiming * (-0.05F - scope * 1.525F)) * m,
                        0.2F + aiming * (0.1F - scope * 0.2F),
                        -0.5F + aiming * (0.1F - scope * 0.6925F)
                );
                poseStack.mulPose(Axis.XP.rotationDegrees(-10.0F + aiming * (5.0F + scope * 6.0F)));
                poseStack.mulPose(Axis.ZP.rotationDegrees(m * (200.0F + aiming * (5.0F - scope * 10.0F))));
                poseStack.mulPose(Axis.YP.rotationDegrees(m * (50.0F + aiming * (50.0F - scope * 5.0F))));
                poseStack.translate(0.0F, scope * 0.2F, -scope * 1.2F);
            } else {
                poseStack.scale(0.45F, 0.45F, 0.45F);
                poseStack.translate(
                        m * (0.1F - aiming * 0.2F - scope * 0.1F),
                        0.25F + aiming * 0.15F + scope * 0.1F,
                        -0.25F - aiming * 0.35F - scope * 0.45F
                );
                poseStack.mulPose(Axis.ZP.rotationDegrees(m * 185.0F));
                poseStack.mulPose(Axis.YP.rotationDegrees(m * (15.0F - aiming * 12.0F)));
                poseStack.mulPose(Axis.XP.rotationDegrees(-10.0F - aiming * 5.0F));
            }
        } else if (ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            // Undo 1.21.1 ItemInHandLayer back to arm ModelBase origin (-X=right/outward, +Y=down, -Z=forward)
            poseStack.translate(-m / 16.0F, -0.125F, 0.625F);
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            // Anchor dead-center in the fist (x=-1/16*m, y=+9/16, z=-1/16) at exact 1.7.10 weapon scale (0.45F)
            poseStack.translate(-0.0625F * m, 0.5625F, -0.0625F);
            poseStack.scale(0.45F, 0.45F, 0.45F);
            if (isDouble) {
                poseStack.mulPose(Axis.YP.rotationDegrees(m * 35.0F * (1.0F - aiming)));
                poseStack.mulPose(Axis.XP.rotationDegrees(80.0F + aiming * 10.0F));
            } else {
                poseStack.mulPose(Axis.XP.rotationDegrees(80.0F + (isLeft ? 10.0F * aiming : 0.0F)));
            }
        } else if (ctx == ItemDisplayContext.GUI) {
            poseStack.scale(0.52F, 0.52F, 0.52F);
            poseStack.mulPose(Axis.XP.rotationDegrees(30.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(45.0F));
            if (isDouble) {
                poseStack.translate(-0.1F, -0.5F, -0.5F);
                poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
                poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
                poseStack.scale(0.9F, 0.9F, 0.9F);
            } else {
                poseStack.translate(-0.15F, -0.45F, -0.5F);
                poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F));
                poseStack.scale(0.9F, -0.9F, -0.9F);
            }
        } else {
            // GROUND / FIXED / HEAD
            poseStack.scale(0.45F, 0.45F, 0.45F);
            if (isDouble) {
                poseStack.translate(0.0F, -0.05F, -0.5F);
                poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
            } else {
                poseStack.translate(0.0F, 0.0F, -0.2F);
                poseStack.scale(1.0F, -1.0F, -1.0F);
            }
        }

        // Invoke weapon JS render() callback (sets dynamic transforms & active model)
        FiskTagWeaponRendererSpec.PoseStackGLProxy glProxy =
                new FiskTagWeaponRendererSpec.PoseStackGLProxy(poseStack, isLeft);
        spec.invokeRender(entity, glProxy, legacyRenderType, cs, 0.0F, isLeft);

        FiskTagWeaponRendererSpec.WeaponModelResource modelRes = spec.getModelFor3D();
        if (modelRes == null) {
            poseStack.popPose();
            return false;
        }
        TabulaModel tbl = spec.resolveTabulaModel(modelRes);
        if (tbl == null || tbl.getCubeCount() <= 0) {
            poseStack.popPose();
            return false;
        }

        ResourceLocation baseTex = spec.resolveWeaponTexture(entity, modelRes.texture.baseKey);
        if (baseTex == null) {
            poseStack.popPose();
            return false;
        }
        ResourceLocation lightsTex = modelRes.texture.lightsKey != null
                ? spec.resolveWeaponTexture(entity, modelRes.texture.lightsKey)
                : null;

        float alpha = (float) Mth.clamp(spec.opacity, 0.0, 1.0);
        if (alpha <= 0.001F) {
            poseStack.popPose();
            return true;
        }

        tbl.resetPose();
        if (modelRes.boundAnimKey != null && !modelRes.boundAnimKey.isEmpty()) {
            JSRendererProxies.AnimationData animData = ANIM_DATA_TL.get();
            animData.reset();
            if (entity != null && modelRes.boundAnimDataFunc != null) {
                try {
                    modelRes.boundAnimDataFunc.call(null, JSEntity.wrap(entity), animData);
                } catch (Throwable ignored) {}
            }
            float ticks = entity != null ? (entity.tickCount + partialTick) : 0.0F;
            tbl.applyFskAnimation(modelRes.boundAnimKey, animData.slots, animData.singleValue, ticks);
        }

        int argb = FastColor.ARGB32.color((int) (alpha * 255.0F), 255, 255, 255);
        int overlay = OverlayTexture.NO_OVERLAY;

        renderModelPasses(tbl, poseStack, buffer, baseTex, lightsTex, stack.hasFoil(), packedLight, overlay, argb);

        // Dual-wielding weapons render a mirrored twin weapon when shown in inventory/world/left hand
        if (isDual && (ctx == ItemDisplayContext.GUI || ctx == ItemDisplayContext.GROUND || ctx == ItemDisplayContext.FIXED)) {
            poseStack.pushPose();
            poseStack.translate(ctx == ItemDisplayContext.GUI ? 0.35F : 0.45F, 0.0F, 0.0F);
            poseStack.scale(-1.0F, 1.0F, 1.0F);
            renderModelPasses(tbl, poseStack, buffer, baseTex, lightsTex, stack.hasFoil(), packedLight, overlay, argb);
            poseStack.popPose();
        }

        tbl.resetPose();
        poseStack.popPose();
        return true;
    }

    private static void renderModelPasses(TabulaModel tbl, PoseStack poseStack, MultiBufferSource buffer,
                                          ResourceLocation baseTex, ResourceLocation lightsTex, boolean hasFoil,
                                          int packedLight, int overlay, int argb) {
        // 1. Base textured 3D model (entityTranslucent disables backface culling for mirrored/negative scales)
        VertexConsumer baseVc = buffer.getBuffer(RenderType.entityTranslucent(baseTex));
        tbl.render(poseStack, baseVc, packedLight, overlay, argb);

        // 2. Emissive lights layer
        if (lightsTex != null) {
            VertexConsumer lightsVc = buffer.getBuffer(RenderType.eyes(lightsTex));
            tbl.render(poseStack, lightsVc, LightTexture.FULL_BRIGHT, overlay, argb);
        }

        // 3. Enchantment glint overlay
        if (hasFoil) {
            VertexConsumer glintVc = buffer.getBuffer(RenderType.armorEntityGlint());
            tbl.render(poseStack, glintVc, packedLight, overlay, 0xFFFFFFFF);
        }
    }

    private static LivingEntity resolveHolder(Minecraft mc, ItemStack stack, ItemDisplayContext ctx) {
        LivingEntity explicit = CURRENT_HOLDER.get();
        if (explicit != null) {
            return explicit;
        }
        if (ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND) {
            return mc.player;
        }
        if ((ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND)
                && mc.player != null
                && (mc.player.getMainHandItem() == stack || mc.player.getOffhandItem() == stack)) {
            return mc.player;
        }
        return null;
    }

    private static float[] resolveIconUv(ResourceLocation tex) {
        if (tex == null) return FULL_UV;
        return ICON_UV_CACHE.computeIfAbsent(tex, rl -> {
            byte[] bytes = HeroPackResourceIndex.INSTANCE.readBytes(rl.getNamespace(), rl.getPath());
            if (bytes == null || bytes.length == 0) return FULL_UV;
            try (NativeImage img = NativeImage.read(new ByteArrayInputStream(bytes))) {
                int w = img.getWidth();
                int h = img.getHeight();
                if (w >= 32 && h >= 32) {
                    int maxX = -1;
                    int maxY = -1;
                    for (int y = 0; y < h; y++) {
                        for (int x = 0; x < w; x++) {
                            int alpha = (img.getPixelRGBA(x, y) >>> 24) & 0xFF;
                            if (alpha > 10) {
                                if (x > maxX) maxX = x;
                                if (y > maxY) maxY = y;
                            }
                        }
                    }
                    if (maxX >= 0 && maxX < w / 2 && maxY < h / 2) {
                        return new float[]{0.0F, 0.0F, 0.5F, 0.5F};
                    }
                }
            } catch (Throwable ignored) {}
            return FULL_UV;
        });
    }

    private static void renderGuiQuad(PoseStack poseStack, MultiBufferSource buffer, ResourceLocation tex) {
        float[] uv = resolveIconUv(tex);
        float u0 = uv[0], v0 = uv[1], u1 = uv[2], v1 = uv[3];
        poseStack.pushPose();
        PoseStack.Pose pose = poseStack.last();
        VertexConsumer vc = buffer.getBuffer(RenderType.text(tex));
        vc.addVertex(pose, 0.0F, 0.0F, 0.50F).setColor(255, 255, 255, 255).setUv(u0, v1).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(pose, 1.0F, 0.0F, 0.50F).setColor(255, 255, 255, 255).setUv(u1, v1).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(pose, 1.0F, 1.0F, 0.50F).setColor(255, 255, 255, 255).setUv(u1, v0).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(pose, 0.0F, 1.0F, 0.50F).setColor(255, 255, 255, 255).setUv(u0, v0).setLight(LightTexture.FULL_BRIGHT);
        poseStack.popPose();
    }

    private static void renderWorldQuadFallback(PoseStack poseStack, MultiBufferSource buffer,
                                                ResourceLocation tex, int packedLight) {
        poseStack.pushPose();
        PoseStack.Pose pose = poseStack.last();
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(tex));
        vc.addVertex(pose, 0.0F, 0.0F, 0.50F).setColor(255, 255, 255, 255).setUv(0.0F, 1.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, 1.0F, 0.0F, 0.50F).setColor(255, 255, 255, 255).setUv(1.0F, 1.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, 1.0F, 1.0F, 0.50F).setColor(255, 255, 255, 255).setUv(1.0F, 0.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 1, 0);
        vc.addVertex(pose, 0.0F, 1.0F, 0.50F).setColor(255, 255, 255, 255).setUv(0.0F, 0.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0, 1, 0);
        poseStack.popPose();
    }
}
