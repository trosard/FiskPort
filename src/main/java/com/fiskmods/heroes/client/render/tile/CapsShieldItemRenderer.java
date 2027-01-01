package com.fiskmods.heroes.client.render.tile;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.item.weapon.ItemCapsShield;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.List;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code ModelCapsShield} and {@code RenderItemCapsShield},
 * rendering Captain America's curved 3D vibranium shield with raised 5-point star and leather straps
 * using {@code fiskheroes:textures/models/captain_americas_shield.png}.
 */
public class CapsShieldItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final CapsShieldItemRenderer INSTANCE = new CapsShieldItemRenderer();
    public static final ResourceLocation TEXTURE = FiskHeroes.id("textures/models/captain_americas_shield.png");

    /**
     * Authoritative third-person blocking arm pose (radians), shared between {@code HumanoidModelMixin}
     * and {@link #renderByItem} so the shield aligns squarely upright in front of the player's chest.
     */
    public static final float BLOCK_ARM_X_ROT = -1.35F;
    public static final float BLOCK_ARM_Y_ROT_ABS = 0.80F;
    private static final float BLOCK_ARM_X_DEG = (float) Math.toDegrees(-BLOCK_ARM_X_ROT);
    private static final float BLOCK_ARM_Y_DEG = (float) Math.toDegrees(BLOCK_ARM_Y_ROT_ABS);

    private static final float PIXEL_SCALE = 0.0625F;
    private static final float DISC_SCALE = 3.0874999F;
    private static final float TEX_W = 32.0F;
    private static final float TEX_H = 32.0F;

    private record Quad(
            float x0, float y0, float z0, float u0, float v0,
            float x1, float y1, float z1, float u1, float v1,
            float x2, float y2, float z2, float u2, float v2,
            float x3, float y3, float z3, float u3, float v3,
            float nx, float ny, float nz
    ) {}

    private static List<Quad> shapeQuads;
    private static List<Quad> strapQuads;
    private static ModelPart strapWrist;
    private static ModelPart strapGrip;

    private CapsShieldItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    private static synchronized void ensureBuilt() {
        if (shapeQuads != null) return;
        shapeQuads = new ArrayList<>();
        strapQuads = new ArrayList<>();

        // --- Raised 5-point star ---
        float scale = 0.33749998F;
        float length = 0.88593745F;
        float offsetY = -0.4F;
        float res = 0.59259266F;
        float thickness = 0.033749998F;
        float angle = 72.0F;
        float minU = 4.0F;
        float minV = 16.0F;
        float[] vec0 = {scale, offsetY - thickness, 0.0F};

        for (int i = 0; i < 5; i++) {
            float[] v30 = rotY(length, vec0[1] + thickness * 0.75F, 0.0F, Math.toRadians(angle * i - 90.0F));
            float[] v31 = rotY(vec0[0], vec0[1], vec0[2], Math.toRadians(angle * (i - 0.5F) - 90.0F));
            float[] v32 = rotY(vec0[0], vec0[1], vec0[2], Math.toRadians(angle * (i + 0.5F) - 90.0F));
            addTri(shapeQuads,
                    v31[0], v31[1], v31[2], v31[0] * res * 8.0F + minU, -v31[2] * res * 8.0F + minV + 0.5F,
                    0.0F, vec0[1], 0.0F, minU, minV + 0.5F,
                    v32[0], v32[1], v32[2], v32[0] * res * 8.0F + minU, -v32[2] * res * 8.0F + minV + 0.5F);
            addTri(shapeQuads,
                    v30[0], v30[1], v30[2], v30[0] * res * 8.0F + minU, -v30[2] * res * 8.0F + minV + 0.5F,
                    v31[0], v31[1], v31[2], v31[0] * res * 8.0F + minU, -v31[2] * res * 8.0F + minV + 0.5F,
                    v32[0], v32[1], v32[2], v32[0] * res * 8.0F + minU, -v32[2] * res * 8.0F + minV + 0.5F);

            float[] v33 = {v30[0], v30[1] + thickness * 0.5F, v30[2]};
            addQuad(shapeQuads,
                    v33[0], v33[1], v33[2], v33[0] * res * 8.0F + minU, -v33[2] * res * 8.0F + minV + 0.5F,
                    v31[0], v31[1] + thickness, v31[2], v31[0] * res * 8.0F + minU, -v31[2] * res * 8.0F + minV + 0.5F,
                    v31[0], v31[1], v31[2], v31[0] * res * 8.0F + minU, -v31[2] * res * 8.0F + minV + 0.5F,
                    v30[0], v30[1], v30[2], v30[0] * res * 8.0F + minU, -v30[2] * res * 8.0F + minV + 0.5F);
            addQuad(shapeQuads,
                    v32[0], v32[1], v32[2], v32[0] * res * 8.0F + minU, -v32[2] * res * 8.0F + minV + 0.5F,
                    v32[0], v32[1] + thickness, v32[2], v32[0] * res * 8.0F + minU, -v32[2] * res * 8.0F + minV + 0.5F,
                    v33[0], v33[1], v33[2], v33[0] * res * 8.0F + minU, -v33[2] * res * 8.0F + minV + 0.5F,
                    v30[0], v30[1], v30[2], v30[0] * res * 8.0F + minU, -v30[2] * res * 8.0F + minV + 0.5F);
        }

        // --- 48-segment curved disc (front, back, inner & outer curved rim) ---
        vec0 = new float[]{0.9F, -0.4F, 0.0F};
        angle = 7.5F;
        thickness = 0.5F;
        res = 0.5F;
        float f = thickness * 0.5F;

        for (int i = 0; i < 48; i++) {
            double a0 = Math.toRadians(angle * i - 90.0F);
            double a1 = Math.toRadians(angle * (i + 1) - 90.0F);
            float[] v30 = rotY(vec0[0], vec0[1], vec0[2], a0);
            float[] v31 = rotY(vec0[0], vec0[1], vec0[2], a1);
            addTri(shapeQuads,
                    v30[0], v30[1], v30[2], v30[0] * res * 8.0F + 12.0F, -v30[2] * res * 8.0F + 16.0F,
                    0.0F, -0.4F, 0.0F, 12.0F, 16.0F,
                    v31[0], v31[1], v31[2], v31[0] * res * 8.0F + 12.0F, -v31[2] * res * 8.0F + 16.0F);
            addTri(shapeQuads,
                    v30[0], v30[1] + f, v30[2], -v30[0] * res * 8.0F + 20.0F, -v30[2] * res * 8.0F + 16.0F,
                    v31[0], v31[1] + f, v31[2], -v31[0] * res * 8.0F + 20.0F, -v31[2] * res * 8.0F + 16.0F,
                    0.0F, -0.4F + f, 0.0F, 20.0F, 16.0F);
        }

        float texW = 24.0F;
        float texH = 6.0F;
        for (int i = 0; i < 48; i++) {
            double a0 = Math.toRadians(angle * i - 90.0F);
            double a1 = Math.toRadians(angle * (i + 1) - 90.0F);
            float u0 = texW * i / 48.0F;
            float u1 = texW * (i + 1) / 48.0F;

            // Inner back curve
            float[] v30 = rotY(vec0[0], vec0[1] + f, vec0[2], a0);
            float[] v31 = rotY(vec0[0], vec0[1] + f, vec0[2], a1);
            float texY = 1.0F;
            for (int j = 1; j <= 6; j++) {
                float f1 = j / 6.0F;
                float prevY = texY;
                texY -= (j + 1) / 6.0F - f1;
                float r = 0.9F + (float) Math.sin(f1) * 1.5F / 0.9F;
                float yy = -0.4F + f1 * f + f;
                float[] n31 = rotY(r, yy, 0.0F, a1);
                float[] n30 = rotY(r, yy, 0.0F, a0);
                // Mirrored winding matching ModelCapsShield.mirrorFace()
                addQuad(shapeQuads,
                        n31[0], n31[1], n31[2], u1, 6.0F + texY * texH,
                        v31[0], v31[1], v31[2], u1, 6.0F + prevY * texH,
                        v30[0], v30[1], v30[2], u0, 6.0F + prevY * texH,
                        n30[0], n30[1], n30[2], u0, 6.0F + texY * texH);
                v30 = n30;
                v31 = n31;
            }

            // Outer painted curve
            v30 = rotY(vec0[0], vec0[1], vec0[2], a0);
            v31 = rotY(vec0[0], vec0[1], vec0[2], a1);
            texY = 1.0F;
            for (int j = 1; j <= 6; j++) {
                float f1 = j / 6.0F;
                float prevY = texY;
                texY -= (j + 1) / 6.0F - f1;
                float r = 0.9F + (float) Math.sin(f1) * 1.5F / 0.9F;
                float yy = -0.4F + f1 * thickness;
                float[] n31 = rotY(r, yy, 0.0F, a1);
                float[] n30 = rotY(r, yy, 0.0F, a0);
                addQuad(shapeQuads,
                        v30[0], v30[1], v30[2], u0, prevY * texH,
                        v31[0], v31[1], v31[2], u1, prevY * texH,
                        n31[0], n31[1], n31[2], u1, texY * texH,
                        n30[0], n30[1], n30[2], u0, texY * texH);
                v30 = n30;
                v31 = n31;
            }
        }

        // --- Leather back straps ---
        float edg = 7.0F;
        float w = 4.5F;
        float indent = 0.1396F;
        float yOff = 0.3F;
        for (int i = 0; i < 2; i++) {
            for (int j = 0; j < 2; j++) {
                float rot = (float) Math.toRadians(90 + (j * 2 - 1) * 40 + i * 180);
                float x = edg * Mth.sin(rot);
                float z = edg * Mth.cos(rot);
                float[] p0 = rotY(rotZ(w, 0.0F, -0.5F, indent), rot + 1.0F);
                float[] p1 = rotY(0.0F, 0.0F, -0.5F, rot + 1.0F);
                float[] p2 = rotY(0.0F, 0.0F, 0.5F, rot + 1.0F);
                float[] p3 = rotY(rotZ(w, 0.0F, 0.5F, indent), rot + 1.0F);
                addQuad(strapQuads,
                        p0[0] + x, p0[1] + yOff, p0[2] + z, 0.0F, 20.5F,
                        p1[0] + x, p1[1] + yOff, p1[2] + z, 0.0F, 20.5F + w,
                        p2[0] + x, p2[1] + yOff, p2[2] + z, 1.0F, 20.5F + w,
                        p3[0] + x, p3[1] + yOff, p3[2] + z, 1.0F, 20.5F);
            }
        }
        float sx = -2.625F;
        addQuad(strapQuads, sx, -0.37F, 2.0F, 1.0F, 20.0F, sx + 1.0F, -0.37F, 2.0F, 1.0F, 21.0F,
                sx + 1.0F, -0.37F, -2.0F, 5.0F, 21.0F, sx, -0.37F, -2.0F, 5.0F, 20.0F);
        float sx2 = -sx - 1.0F;
        addQuad(strapQuads, sx2, -0.37F, 2.0F, 1.0F, 20.0F, sx2 + 1.0F, -0.37F, 2.0F, 1.0F, 21.0F,
                sx2 + 1.0F, -0.37F, -2.0F, 5.0F, 21.0F, sx2, -0.37F, -2.0F, 5.0F, 20.0F);

        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("wrist",
                CubeListBuilder.create().texOffs(12, 20).addBox(-0.5F, 0.0F, -2.5F, 1, 3, 5),
                PartPose.offsetAndRotation(sx2 + 0.55F, -0.5F, 0.0F, 0.0F, 0.0F, 0.0873F));
        root.addOrReplaceChild("grip",
                CubeListBuilder.create().texOffs(0, 20).addBox(-0.5F, 0.0F, -2.5F, 1, 5, 5),
                PartPose.offsetAndRotation(-sx2 - 0.55F, -0.5F, 0.0F, 0.0F, 0.0F, -0.1396F));
        ModelPart baked = LayerDefinition.create(mesh, 32, 32).bakeRoot();
        strapWrist = baked.getChild("wrist");
        strapGrip = baked.getChild("grip");
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        ensureBuilt();
        Minecraft mc = Minecraft.getInstance();
        boolean isFirstPerson = ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        boolean isThirdPerson = ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        LivingEntity holder = isFirstPerson ? mc.player : CURRENT_HOLDER.get();
        if (holder == null && isThirdPerson && mc.player != null
                && (mc.player.getMainHandItem() == stack || mc.player.getOffhandItem() == stack)) {
            holder = mc.player;
        }
        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(false);
        boolean blocking = isBlockingWithStack(holder, stack, ctx);
        int light = (ctx == ItemDisplayContext.GUI) ? LightTexture.FULL_BRIGHT : packedLight;

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        switch (ctx) {
            case FIRST_PERSON_RIGHT_HAND, FIRST_PERSON_LEFT_HAND -> {
                float m = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND ? -1.0F : 1.0F;
                float swing = holder != null ? Mth.sin(holder.getAttackAnim(partialTick) * (float) Math.PI) : 0.0F;
                if (blocking) {
                    poseStack.translate(m * -0.28F, 0.14F, -0.04F);
                    poseStack.mulPose(Axis.YP.rotationDegrees(m * 14.0F));
                    poseStack.mulPose(Axis.XP.rotationDegrees(82.0F));
                } else {
                    poseStack.translate(m * (0.14F - 0.15F * swing), -0.10F + 0.12F * swing, -0.14F - 0.25F * swing);
                    poseStack.mulPose(Axis.YP.rotationDegrees(m * (-32.0F - 15.0F * swing)));
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0F - 18.0F * swing));
                }
                poseStack.scale(0.95F, 0.95F, 0.95F);
            }
            case THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND -> {
                float m = ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND ? -1.0F : 1.0F;
                if (blocking) {
                    // Undo ItemInHandLayer rotation (XP(-90) * YP(180)) back to Arm Model Space
                    poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                    // Undo the blocking arm pose (RY(-0.80*m) * RX(-1.35)) back to Player Body Space
                    // (+X = player left, +Y = down, -Z = forward)
                    poseStack.mulPose(Axis.XP.rotationDegrees(BLOCK_ARM_X_DEG));
                    poseStack.mulPose(Axis.YP.rotationDegrees(BLOCK_ARM_Y_DEG * m));
                    // Center squarely in front of chest/shoulders with star upright and facing straight forward
                    poseStack.translate(-0.10F * m, 0.18F, -0.02F);
                    poseStack.mulPose(Axis.YP.rotationDegrees(-8.0F * m));
                    poseStack.mulPose(Axis.XP.rotationDegrees(84.0F));
                } else {
                    poseStack.translate(m * 0.08F, -0.04F, -0.08F);
                    poseStack.mulPose(Axis.ZP.rotationDegrees(m * 105.0F));
                    poseStack.mulPose(Axis.XP.rotationDegrees(6.0F));
                    poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
                }
                poseStack.scale(1.12F, 1.12F, 1.12F);
            }
            case GUI -> {
                poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            }
            default -> {
                poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            }
        }

        boolean showArmStraps = isThirdPerson && !blocking;
        renderShieldModel(stack, poseStack, buffer, light, OverlayTexture.NO_OVERLAY, showArmStraps, ctx, holder);
        poseStack.popPose();
    }

    public static boolean isBlockingWithStack(LivingEntity holder, ItemStack stack, ItemDisplayContext ctx) {
        if (holder == null || stack == null || stack.isEmpty() || !holder.isUsingItem()) {
            return false;
        }
        boolean handIsRight = ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        boolean handIsLeft = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        if (handIsRight || handIsLeft) {
            HumanoidArm useArm = holder.getUsedItemHand() == InteractionHand.MAIN_HAND
                    ? holder.getMainArm()
                    : holder.getMainArm().getOpposite();
            if (handIsRight && useArm != HumanoidArm.RIGHT) return false;
            if (handIsLeft && useArm != HumanoidArm.LEFT) return false;
        }
        ItemStack useItem = holder.getUseItem();
        return useItem == stack || (!useItem.isEmpty() && ItemStack.isSameItemSameComponents(useItem, stack));
    }

    public static void renderShieldModel(ItemStack stack, PoseStack poseStack, MultiBufferSource buffer,
                                         int packedLight, int packedOverlay, boolean showArmStraps) {
        renderShieldModel(stack, poseStack, buffer, packedLight, packedOverlay, showArmStraps, ItemDisplayContext.NONE);
    }

    public static void renderShieldModel(ItemStack stack, PoseStack poseStack, MultiBufferSource buffer,
                                         int packedLight, int packedOverlay, boolean showArmStraps,
                                         ItemDisplayContext ctx) {
        renderShieldModel(stack, poseStack, buffer, packedLight, packedOverlay, showArmStraps, ctx, null);
    }

    public static void renderShieldModel(ItemStack stack, PoseStack poseStack, MultiBufferSource buffer,
                                         int packedLight, int packedOverlay, boolean showArmStraps,
                                         ItemDisplayContext ctx, LivingEntity holder) {
        ensureBuilt();
        ResourceLocation shieldTex = resolveShieldTexture(stack, holder, ctx);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(shieldTex));
        boolean electromagnetic = ItemCapsShield.isElectromagnetic(stack);
        poseStack.pushPose();
        poseStack.scale(DISC_SCALE, DISC_SCALE, DISC_SCALE);
        emitQuads(poseStack.last(), vc, shapeQuads, packedLight, packedOverlay);
        poseStack.popPose();

        if (!electromagnetic) {
            emitQuads(poseStack.last(), vc, strapQuads, packedLight, packedOverlay);
            if (showArmStraps) {
                strapWrist.render(poseStack, vc, packedLight, packedOverlay, 0xFFFFFFFF);
                strapGrip.render(poseStack, vc, packedLight, packedOverlay, 0xFFFFFFFF);
            }
        }
        if (stack != null && stack.hasFoil()) {
            VertexConsumer glint = buffer.getBuffer(RenderType.armorEntityGlint());
            poseStack.pushPose();
            poseStack.scale(DISC_SCALE, DISC_SCALE, DISC_SCALE);
            emitQuads(poseStack.last(), glint, shapeQuads, packedLight, packedOverlay);
            poseStack.popPose();
        }
    }

    /**
     * Thread-local holder override so 3rd-person {@code ItemInHandLayer} or external callers
     * can pass the exact rendering entity without leaking local-player livery onto others.
     */
    public static final ThreadLocal<LivingEntity> CURRENT_HOLDER = new ThreadLocal<>();

    public static ResourceLocation resolveShieldTexture(ItemStack stack, ItemDisplayContext ctx) {
        return resolveShieldTexture(stack, CURRENT_HOLDER.get(), ctx);
    }

    public static ResourceLocation resolveShieldTexture(ItemStack stack, LivingEntity explicitHolder, ItemDisplayContext ctx) {
        // 1. Prefer the item's own STORED_HERO or CustomData HeroType/Suit so display stands, thrown shields, GUI, and other players render independently
        if (stack != null && !stack.isEmpty()) {
            String storedHero = stack.get(com.fiskmods.heroes.common.component.ModDataComponents.STORED_HERO.get());
            CustomData cd = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
            CompoundTag tag = cd.copyTag();
            String heroType = (storedHero != null && !storedHero.isEmpty())
                    ? storedHero
                    : (tag.contains("HeroType") ? tag.getString("HeroType") : tag.getString("Suit"));
            if (heroType != null && !heroType.isEmpty()) {
                HeroIteration iter = HeroIteration.lookup(heroType);
                if (iter != null) {
                    HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
                    if (spec != null) {
                        ResourceLocation liveryTex = spec.resolveShieldLivery(explicitHolder, stack);
                        if (liveryTex != null) {
                            return liveryTex;
                        }
                    }
                }
            }
        }
        // 2. Explicit holder (thrower on EntityThrownShield, or third-person bearer via CURRENT_HOLDER)
        if (explicitHolder != null) {
            HeroIteration iter = HeroTracker.iter(explicitHolder);
            if (iter != null) {
                HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
                if (spec != null) {
                    ResourceLocation liveryTex = spec.resolveShieldLivery(explicitHolder, stack);
                    if (liveryTex != null) {
                        return liveryTex;
                    }
                }
            }
        }
        // 3. Fallback to local player's suit livery when rendering in hands or thrown/FIXED local view
        if (ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || ctx == ItemDisplayContext.FIXED) {
            Player player = Minecraft.getInstance().player;
            if (player != null && (ctx == ItemDisplayContext.FIXED
                    || player.getMainHandItem() == stack
                    || player.getOffhandItem() == stack)) {
                HeroIteration iter = HeroTracker.iter(player);
                if (iter != null) {
                    HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
                    if (spec != null) {
                        ResourceLocation liveryTex = spec.resolveShieldLivery(player, stack);
                        if (liveryTex != null) {
                            return liveryTex;
                        }
                    }
                }
            }
        }
        return TEXTURE;
    }

    private static void emitQuads(PoseStack.Pose pose, VertexConsumer vc, List<Quad> quads, int light, int overlay) {
        for (Quad q : quads) {
            vc.addVertex(pose, q.x0, q.y0, q.z0).setColor(255, 255, 255, 255).setUv(q.u0, q.v0).setOverlay(overlay).setLight(light).setNormal(pose, q.nx, q.ny, q.nz);
            vc.addVertex(pose, q.x1, q.y1, q.z1).setColor(255, 255, 255, 255).setUv(q.u1, q.v1).setOverlay(overlay).setLight(light).setNormal(pose, q.nx, q.ny, q.nz);
            vc.addVertex(pose, q.x2, q.y2, q.z2).setColor(255, 255, 255, 255).setUv(q.u2, q.v2).setOverlay(overlay).setLight(light).setNormal(pose, q.nx, q.ny, q.nz);
            vc.addVertex(pose, q.x3, q.y3, q.z3).setColor(255, 255, 255, 255).setUv(q.u3, q.v3).setOverlay(overlay).setLight(light).setNormal(pose, q.nx, q.ny, q.nz);
        }
    }

    private static void addTri(List<Quad> out,
                               float x0, float y0, float z0, float u0, float v0,
                               float x1, float y1, float z1, float u1, float v1,
                               float x2, float y2, float z2, float u2, float v2) {
        addQuad(out, x0, y0, z0, u0, v0, x1, y1, z1, u1, v1, x2, y2, z2, u2, v2, x2, y2, z2, u2, v2);
    }

    private static void addQuad(List<Quad> out,
                                float x0, float y0, float z0, float u0, float v0,
                                float x1, float y1, float z1, float u1, float v1,
                                float x2, float y2, float z2, float u2, float v2,
                                float x3, float y3, float z3, float u3, float v3) {
        float ax = x1 - x0, ay = y1 - y0, az = z1 - z0;
        float bx = x2 - x0, by = y2 - y0, bz = z2 - z0;
        float nx = ay * bz - az * by;
        float ny = az * bx - ax * bz;
        float nz = ax * by - ay * bx;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len > 1e-6F) { nx /= len; ny /= len; nz /= len; } else { nx = 0; ny = 1; nz = 0; }
        out.add(new Quad(
                x0 * PIXEL_SCALE, y0 * PIXEL_SCALE, z0 * PIXEL_SCALE, u0 / TEX_W, v0 / TEX_H,
                x1 * PIXEL_SCALE, y1 * PIXEL_SCALE, z1 * PIXEL_SCALE, u1 / TEX_W, v1 / TEX_H,
                x2 * PIXEL_SCALE, y2 * PIXEL_SCALE, z2 * PIXEL_SCALE, u2 / TEX_W, v2 / TEX_H,
                x3 * PIXEL_SCALE, y3 * PIXEL_SCALE, z3 * PIXEL_SCALE, u3 / TEX_W, v3 / TEX_H,
                nx, ny, nz
        ));
    }

    private static float[] rotY(float x, float y, float z, double rad) {
        float c = (float) Math.cos(rad), s = (float) Math.sin(rad);
        return new float[]{x * c + z * s, y, -x * s + z * c};
    }

    private static float[] rotY(float[] p, double rad) {
        return rotY(p[0], p[1], p[2], rad);
    }

    private static float[] rotZ(float x, float y, float z, float rad) {
        float c = (float) Math.cos(rad), s = (float) Math.sin(rad);
        return new float[]{x * c - y * s, x * s + y * c, z};
    }
}
