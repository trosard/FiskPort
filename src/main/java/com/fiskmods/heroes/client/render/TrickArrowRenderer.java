package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.entity.EntityTrickArrow;
import com.fiskmods.heroes.common.item.TrickArrowType;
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
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;

/**
 * Renders all 28 {@link TrickArrowType} variants with distinct 3D arrow head geometries and
 * attachments (Boxing Glove, Cactus, Torch, Vial, Pufferfish, Grappling Hook, Excessive,
 * Firework, Explosive, Smoke Bomb, Freeze, Fireball/Fire Charge, Ender Pearl, Slime, Carrot,
 * Vine, Vibranium, Tutridium, Blaze, Pulse, etc.).
 */
public class TrickArrowRenderer extends ArrowRenderer<EntityTrickArrow> {
    private static final ResourceLocation NORMAL_TEX = ResourceLocation.withDefaultNamespace("textures/entity/projectiles/arrow.png");
    private static final ResourceLocation SPECIAL_TEX = ResourceLocation.withDefaultNamespace("textures/entity/projectiles/spectral_arrow.png");
    private static final ResourceLocation TIPPED_TEX = ResourceLocation.withDefaultNamespace("textures/entity/projectiles/tipped_arrow.png");
    private static final ResourceLocation ARROW_TEX = FiskHeroes.id("textures/heroes/arrow/arrow.png");
    private static final ResourceLocation GRAPPLE_TEX = FiskHeroes.id("textures/models/grappling_hook.png");
    private static final ResourceLocation SMOKE_TEX = FiskHeroes.id("textures/models/smoke_pellet.png");
    private static final ResourceLocation HEAD_VIBRANIUM = FiskHeroes.id("textures/models/arrow_head_vibranium.png");
    private static final ResourceLocation HEAD_TUTRIDIUM = FiskHeroes.id("textures/models/arrow_head_tutridium.png");
    private static final ResourceLocation HEAD_BLAZE = FiskHeroes.id("textures/models/arrow_head_blaze.png");
    private static final ResourceLocation RED_GLOW_TEX = ResourceLocation.withDefaultNamespace("textures/block/red_concrete.png");

    private static ModelPart boxingGloveModel;
    private static ModelPart grappleHeadModel;
    private static ModelPart bombCanisterModel;
    private static ModelPart broadheadModel;

    public TrickArrowRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    private static synchronized void ensureModels() {
        if (boxingGloveModel != null) return;

        // Exact 1:1 port of 1.7.10 ModelBoxingGlove
        MeshDefinition gloveMesh = new MeshDefinition();
        PartDefinition gRoot = gloveMesh.getRoot();
        PartDefinition s1 = gRoot.addOrReplaceChild("shape1",
                CubeListBuilder.create().texOffs(50, 9).addBox(-1.5F, -3.0F, -2.0F, 3.0F, 3.0F, 4.0F),
                PartPose.ZERO);
        PartDefinition s2 = s1.addOrReplaceChild("shape2",
                CubeListBuilder.create().texOffs(46, 0).addBox(-2.0F, -4.0F, -2.5F, 4.0F, 4.0F, 5.0F),
                PartPose.offset(0.0F, -3.0F, 0.0F));
        PartDefinition s3 = s2.addOrReplaceChild("shape3",
                CubeListBuilder.create().texOffs(50, 16).addBox(-2.0F, -2.0F, -2.5F, 2.0F, 2.0F, 5.0F),
                PartPose.offsetAndRotation(2.0F, -4.0F, 0.0F, 0.0F, 0.0F, (float) (-Math.PI * 2.0 / 9.0)));
        PartDefinition s4 = s3.addOrReplaceChild("shape4",
                CubeListBuilder.create().texOffs(43, 13).addBox(-1.0F, -2.0F, -2.5F, 1.0F, 2.0F, 5.0F),
                PartPose.offsetAndRotation(0.0F, -2.0F, 0.0F, 0.0F, 0.0F, (float) (-Math.PI / 4.0)));
        s4.addOrReplaceChild("shape5",
                CubeListBuilder.create().texOffs(50, 23).addBox(-2.0F, -2.0F, -2.5F, 2.0F, 2.0F, 5.0F),
                PartPose.offsetAndRotation(0.0F, -2.0F, 0.0F, 0.0F, 0.0F, -0.80285144F));
        PartDefinition s6 = s2.addOrReplaceChild("shape6",
                CubeListBuilder.create().texOffs(46, 9).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(-1.0F, 0.0F, -1.5F, (float) (Math.PI * 2.0 / 9.0), (float) (Math.PI / 9.0), (float) (-Math.PI / 9.0)));
        s6.addOrReplaceChild("shape7",
                CubeListBuilder.create().texOffs(43, 0).addBox(-1.0F, -3.0F, 0.0F, 2.0F, 3.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, -2.0F, -1.0F, (float) (-Math.PI / 4.0), 0.0F, 0.0F));
        boxingGloveModel = LayerDefinition.create(gloveMesh, 64, 32).bakeRoot().getChild("shape1");

        // Compact 3-prong grappling claw head
        MeshDefinition hookMesh = new MeshDefinition();
        PartDefinition hRoot = hookMesh.getRoot();
        PartDefinition hMain = hRoot.addOrReplaceChild("main",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 4.0F, 1.0F),
                PartPose.ZERO);
        float[] yaws = {0.0F, (float) (Math.PI * 2.0 / 3.0), (float) (-Math.PI * 2.0 / 3.0)};
        for (int i = 0; i < 3; i++) {
            PartDefinition p = hMain.addOrReplaceChild("prong_" + i,
                    CubeListBuilder.create().texOffs(4, 0).addBox(-0.5F, -1.0F, -3.5F, 1.0F, 1.0F, 3.5F),
                    PartPose.offsetAndRotation(0.0F, 1.5F, 0.0F, 0.75F, yaws[i], 0.0F));
            p.addOrReplaceChild("tip_" + i,
                    CubeListBuilder.create().texOffs(0, 8).addBox(-0.5F, 0.0F, 0.0F, 1.0F, 1.0F, 1.8F),
                    PartPose.offsetAndRotation(0.0F, -0.7F, -3.4F, 0.65F, 0.0F, 0.0F));
        }
        grappleHeadModel = LayerDefinition.create(hookMesh, 64, 32).bakeRoot().getChild("main");

        // Explosive/Smoke cylindrical canister head
        MeshDefinition canMesh = new MeshDefinition();
        PartDefinition cRoot = canMesh.getRoot();
        cRoot.addOrReplaceChild("can",
                CubeListBuilder.create()
                        .texOffs(0, 4).addBox(-1.6F, -2.2F, -1.6F, 3.2F, 4.4F, 3.2F)
                        .texOffs(0, 0).addBox(-1.1F, -2.8F, -1.1F, 2.2F, 0.6F, 2.2F)
                        .texOffs(0, 0).addBox(-1.1F, 2.2F, -1.1F, 2.2F, 0.6F, 2.2F),
                PartPose.ZERO);
        bombCanisterModel = LayerDefinition.create(canMesh, 64, 32).bakeRoot().getChild("can");

        // Heavy reinforced metallic broadhead (Vibranium / Tutridium / Blaze)
        MeshDefinition bhMesh = new MeshDefinition();
        PartDefinition bRoot = bhMesh.getRoot();
        bRoot.addOrReplaceChild("bh",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-1.8F, -1.0F, -0.45F, 3.6F, 3.5F, 0.9F)
                        .texOffs(0, 4).addBox(-1.0F, 2.5F, -0.4F, 2.0F, 2.2F, 0.8F)
                        .texOffs(0, 7).addBox(-0.45F, 4.7F, -0.35F, 0.9F, 1.5F, 0.7F),
                PartPose.ZERO);
        broadheadModel = LayerDefinition.create(bhMesh, 16, 16).bakeRoot().getChild("bh");
    }

    @Override
    public ResourceLocation getTextureLocation(EntityTrickArrow entity) {
        TrickArrowType type = entity.getArrowType();
        if (type == TrickArrowType.NORMAL && entity.getMode() == EntityTrickArrow.Mode.NORMAL) {
            return NORMAL_TEX;
        }
        if (type == TrickArrowType.VIAL) {
            return TIPPED_TEX;
        }
        return SPECIAL_TEX;
    }

    @Override
    public void render(EntityTrickArrow entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        TrickArrowType type = entity.getArrowType();
        EntityTrickArrow.Mode mode = entity.getMode();
        if (type == TrickArrowType.NORMAL && mode == EntityTrickArrow.Mode.NORMAL) {
            super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
            return;
        }

        ensureModels();
        int color = FastColor.ARGB32.opaque(getVariantTint(type, entity));
        int r = FastColor.ARGB32.red(color);
        int g = FastColor.ARGB32.green(color);
        int b = FastColor.ARGB32.blue(color);

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTick, entity.yRotO, entity.getYRot()) - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partialTick, entity.xRotO, entity.getXRot())));
        float shake = (float) entity.shakeTime - partialTick;
        if (shake > 0.0F) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(-Mth.sin(shake * 3.0F) * shake));
        }

        // Base tinted arrow shaft + fletching
        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees(45.0F));
        poseStack.scale(0.05625F, 0.05625F, 0.05625F);
        poseStack.translate(-4.0F, 0.0F, 0.0F);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutout(getTextureLocation(entity)));
        PoseStack.Pose pose = poseStack.last();

        emitArrowVertex(pose, vc, -7, -2, -2, 0.0F, 0.15625F, -1, 0, 0, packedLight, r, g, b);
        emitArrowVertex(pose, vc, -7, -2, 2, 0.15625F, 0.15625F, -1, 0, 0, packedLight, r, g, b);
        emitArrowVertex(pose, vc, -7, 2, 2, 0.15625F, 0.3125F, -1, 0, 0, packedLight, r, g, b);
        emitArrowVertex(pose, vc, -7, 2, -2, 0.0F, 0.3125F, -1, 0, 0, packedLight, r, g, b);

        emitArrowVertex(pose, vc, -7, 2, -2, 0.0F, 0.15625F, 1, 0, 0, packedLight, r, g, b);
        emitArrowVertex(pose, vc, -7, 2, 2, 0.15625F, 0.15625F, 1, 0, 0, packedLight, r, g, b);
        emitArrowVertex(pose, vc, -7, -2, 2, 0.15625F, 0.3125F, 1, 0, 0, packedLight, r, g, b);
        emitArrowVertex(pose, vc, -7, -2, -2, 0.0F, 0.3125F, 1, 0, 0, packedLight, r, g, b);

        for (int i = 0; i < 4; i++) {
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            pose = poseStack.last();
            emitArrowVertex(pose, vc, -8, -2, 0, 0.0F, 0.0F, 0, 1, 0, packedLight, r, g, b);
            emitArrowVertex(pose, vc, 8, -2, 0, 0.5F, 0.0F, 0, 1, 0, packedLight, r, g, b);
            emitArrowVertex(pose, vc, 8, 2, 0, 0.5F, 0.15625F, 0, 1, 0, packedLight, r, g, b);
            emitArrowVertex(pose, vc, -8, 2, 0, 0.0F, 0.15625F, 0, 1, 0, packedLight, r, g, b);
        }
        poseStack.popPose();

        // Distinct 3D arrow head attachment positioned at +X arrow tip
        renderArrowHead(entity, type, mode, partialTick, poseStack, buffer, packedLight);

        poseStack.popPose();

        // Rope/vine tether back to owner when grappling hook or vine arrow is actively pulling
        if (entity.isGrappleActive() && (type == TrickArrowType.GRAPPLING_HOOK || type == TrickArrowType.VINE)) {
            net.minecraft.world.entity.Entity owner = entity.getOwner();
            if (owner != null) {
                double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
                double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
                double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());
                double ox = Mth.lerp(partialTick, owner.xo, owner.getX());
                double oy = Mth.lerp(partialTick, owner.yo, owner.getY()) + owner.getBbHeight() * 0.55;
                double oz = Mth.lerp(partialTick, owner.zo, owner.getZ());
                float dx = (float) (ox - ex);
                float dy = (float) (oy - ey);
                float dz = (float) (oz - ez);
                float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (len > 0.05F) {
                    VertexConsumer lvc = buffer.getBuffer(RenderType.lines());
                    PoseStack.Pose p = poseStack.last();
                    int cr = type == TrickArrowType.VINE ? 58 : 195;
                    int cg = type == TrickArrowType.VINE ? 148 : 205;
                    int cb = type == TrickArrowType.VINE ? 48 : 220;
                    lvc.addVertex(p, 0.0F, 0.0F, 0.0F).setColor(cr, cg, cb, 255).setNormal(p, dx / len, dy / len, dz / len);
                    lvc.addVertex(p, dx, dy, dz).setColor(cr, cg, cb, 255).setNormal(p, dx / len, dy / len, dz / len);
                }
            }
        }
    }

    private static void renderArrowHead(EntityTrickArrow entity, TrickArrowType type, EntityTrickArrow.Mode mode,
                                        float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        ItemRenderer ir = Minecraft.getInstance().getItemRenderer();
        poseStack.pushPose();
        poseStack.translate(0.28F, 0.0F, 0.0F);

        if (mode == EntityTrickArrow.Mode.FREEZE && type == TrickArrowType.NORMAL) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0F));
            poseStack.scale(0.32F, 0.32F, 0.32F);
            ir.renderStatic(new ItemStack(Items.PACKED_ICE), ItemDisplayContext.FIXED, packedLight,
                    OverlayTexture.NO_OVERLAY, poseStack, buffer, entity.level(), entity.getId());
            poseStack.popPose();
            return;
        }

        switch (type) {
            case BOXING_GLOVE -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0F));
                poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
                poseStack.scale(0.75F, 0.75F, 0.75F);
                poseStack.translate(0.0F, -0.05F, 0.0F);
                VertexConsumer gvc = buffer.getBuffer(RenderType.entityCutoutNoCull(ARROW_TEX));
                boxingGloveModel.render(poseStack, gvc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFE63030);
            }
            case CACTUS -> {
                poseStack.scale(0.34F, 0.34F, 0.34F);
                ir.renderStatic(new ItemStack(Items.CACTUS), ItemDisplayContext.FIXED, packedLight,
                        OverlayTexture.NO_OVERLAY, poseStack, buffer, entity.level(), entity.getId());
            }
            case TORCH -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0F));
                poseStack.scale(0.55F, 0.55F, 0.55F);
                ir.renderStatic(new ItemStack(Items.TORCH), ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, poseStack, buffer, entity.level(), entity.getId());
            }
            case VIAL -> {
                ItemStack potion = new ItemStack(Items.SPLASH_POTION);
                PotionContents pc = entity.getPickupItemStackOrigin().get(DataComponents.POTION_CONTENTS);
                if (pc != null) {
                    potion.set(DataComponents.POTION_CONTENTS, pc);
                }
                poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0F));
                poseStack.scale(0.36F, 0.36F, 0.36F);
                ir.renderStatic(potion, ItemDisplayContext.FIXED, packedLight,
                        OverlayTexture.NO_OVERLAY, poseStack, buffer, entity.level(), entity.getId());
            }
            case PUFFERFISH, EXPLOSIVE_PUFFERFISH -> {
                poseStack.scale(0.42F, 0.42F, 0.42F);
                ir.renderStatic(new ItemStack(Items.PUFFERFISH), ItemDisplayContext.FIXED, packedLight,
                        OverlayTexture.NO_OVERLAY, poseStack, buffer, entity.level(), entity.getId());
                if (type == TrickArrowType.EXPLOSIVE_PUFFERFISH && Mth.sin((entity.tickCount + partialTick) * 0.9F) > 0.0F) {
                    VertexConsumer glow = buffer.getBuffer(RenderType.eyes(RED_GLOW_TEX));
                    poseStack.scale(0.28F, 0.28F, 0.28F);
                    bombCanisterModel.render(poseStack, glow, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFF3322);
                }
            }
            case GRAPPLING_HOOK -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0F));
                poseStack.scale(0.85F, 0.85F, 0.85F);
                poseStack.translate(0.0F, -0.05F, 0.0F);
                VertexConsumer hvc = buffer.getBuffer(RenderType.entityCutoutNoCull(GRAPPLE_TEX));
                grappleHeadModel.render(poseStack, hvc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            }
            case EXCESSIVE -> {
                // Comically oversized TNT warhead cluster
                poseStack.scale(0.55F, 0.55F, 0.55F);
                ir.renderStatic(new ItemStack(Items.TNT), ItemDisplayContext.FIXED, packedLight,
                        OverlayTexture.NO_OVERLAY, poseStack, buffer, entity.level(), entity.getId());
                poseStack.translate(0.0F, 0.28F, 0.28F);
                poseStack.scale(0.65F, 0.65F, 0.65F);
                ir.renderStatic(new ItemStack(Items.TNT), ItemDisplayContext.FIXED, packedLight,
                        OverlayTexture.NO_OVERLAY, poseStack, buffer, entity.level(), entity.getId());
            }
            case FIREWORK -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0F));
                poseStack.scale(0.58F, 0.58F, 0.58F);
                ir.renderStatic(new ItemStack(Items.FIREWORK_ROCKET), ItemDisplayContext.FIXED, packedLight,
                        OverlayTexture.NO_OVERLAY, poseStack, buffer, entity.level(), entity.getId());
            }
            case EXPLOSIVE, TRIPLE_EXPLOSIVE, DETONATOR -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0F));
                poseStack.scale(0.62F, 0.62F, 0.62F);
                VertexConsumer cvc = buffer.getBuffer(RenderType.entityCutoutNoCull(SMOKE_TEX));
                int tint = type == TrickArrowType.DETONATOR ? 0xFFFF7733 : 0xFFEE3333;
                bombCanisterModel.render(poseStack, cvc, packedLight, OverlayTexture.NO_OVERLAY, tint);
                if (Mth.sin((entity.tickCount + partialTick) * 1.1F) > 0.0F) {
                    VertexConsumer lvc = buffer.getBuffer(RenderType.eyes(RED_GLOW_TEX));
                    poseStack.scale(0.42F, 0.42F, 0.42F);
                    poseStack.translate(0.0F, 4.5F, 0.0F);
                    bombCanisterModel.render(poseStack, lvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFF2211);
                }
            }
            case SMOKE_BOMB -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0F));
                poseStack.scale(0.62F, 0.62F, 0.62F);
                VertexConsumer cvc = buffer.getBuffer(RenderType.entityCutoutNoCull(SMOKE_TEX));
                bombCanisterModel.render(poseStack, cvc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            }
            case FIREBALL, FIRE_CHARGE -> {
                poseStack.scale(0.38F, 0.38F, 0.38F);
                ir.renderStatic(new ItemStack(Items.FIRE_CHARGE), ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, poseStack, buffer, entity.level(), entity.getId());
            }
            case BLAZE -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0F));
                poseStack.scale(0.62F, 0.62F, 0.62F);
                VertexConsumer bvc = buffer.getBuffer(RenderType.entityCutoutNoCull(HEAD_BLAZE));
                broadheadModel.render(poseStack, bvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            }
            case VIBRANIUM -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0F));
                poseStack.scale(0.62F, 0.62F, 0.62F);
                VertexConsumer bvc = buffer.getBuffer(RenderType.entityCutoutNoCull(HEAD_VIBRANIUM));
                broadheadModel.render(poseStack, bvc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            }
            case TUTRIDIUM -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0F));
                poseStack.scale(0.62F, 0.62F, 0.62F);
                VertexConsumer bvc = buffer.getBuffer(RenderType.entityCutoutNoCull(HEAD_TUTRIDIUM));
                broadheadModel.render(poseStack, bvc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            }
            case ENDER_PEARL -> {
                poseStack.scale(0.35F, 0.35F, 0.35F);
                ir.renderStatic(new ItemStack(Items.ENDER_PEARL), ItemDisplayContext.FIXED, packedLight,
                        OverlayTexture.NO_OVERLAY, poseStack, buffer, entity.level(), entity.getId());
            }
            case SLIME -> {
                poseStack.scale(0.36F, 0.36F, 0.36F);
                ir.renderStatic(new ItemStack(Items.SLIME_BALL), ItemDisplayContext.FIXED, packedLight,
                        OverlayTexture.NO_OVERLAY, poseStack, buffer, entity.level(), entity.getId());
            }
            case CARROT -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0F));
                poseStack.scale(0.42F, 0.42F, 0.42F);
                ir.renderStatic(new ItemStack(Items.CARROT), ItemDisplayContext.FIXED, packedLight,
                        OverlayTexture.NO_OVERLAY, poseStack, buffer, entity.level(), entity.getId());
            }
            case VINE -> {
                poseStack.scale(0.40F, 0.40F, 0.40F);
                ir.renderStatic(new ItemStack(Items.VINE), ItemDisplayContext.FIXED, packedLight,
                        OverlayTexture.NO_OVERLAY, poseStack, buffer, entity.level(), entity.getId());
            }
            case PULSE -> {
                poseStack.mulPose(Axis.ZP.rotationDegrees(-90.0F));
                poseStack.scale(0.55F, 0.55F, 0.55F);
                VertexConsumer lvc = buffer.getBuffer(RenderType.eyes(HEAD_VIBRANIUM));
                broadheadModel.render(poseStack, lvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFF66EEFF);
            }
            default -> {
                // Keep tinted shaft tip clean for NORMAL/TRIPLE/PHANTOM/GROSS/GLITCH
            }
        }
        poseStack.popPose();
    }

    private static void emitArrowVertex(PoseStack.Pose pose, VertexConsumer vc, int x, int y, int z,
                                        float u, float v, int nx, int ny, int nz,
                                        int light, int r, int g, int b) {
        vc.addVertex(pose, x, y, z)
                .setColor(r, g, b, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, nx, nz, ny);
    }

    private static int getVariantTint(TrickArrowType type, EntityTrickArrow entity) {
        if (type == TrickArrowType.VIAL) {
            PotionContents pc = entity.getPickupItemStackOrigin().get(DataComponents.POTION_CONTENTS);
            return pc != null ? pc.getColor() : 0x385DC6;
        }
        return switch (type) {
            case EXPLOSIVE, TRIPLE_EXPLOSIVE, DETONATOR -> 0xFF5544;
            case EXPLOSIVE_PUFFERFISH -> 0xFFB044;
            case PUFFERFISH -> 0xD4D966;
            case FIREBALL, FIRE_CHARGE, BLAZE -> 0xFF8822;
            case ENDER_PEARL -> 0x22BBA8;
            case SMOKE_BOMB -> 0x666E78;
            case TORCH -> 0xFFEE77;
            case PULSE -> 0x66EEFF;
            case VIBRANIUM -> 0xAA88FF;
            case TUTRIDIUM -> 0x55FFAA;
            case PHANTOM -> 0xCC99FF;
            case GRAPPLING_HOOK -> 0xBBCCDD;
            case BOXING_GLOVE -> 0xE03A3A;
            case CACTUS -> 0x4E9E3C;
            case VINE -> 0x3B8C2F;
            case SLIME -> 0x7CE05E;
            case CARROT -> 0xFF9922;
            case FIREWORK -> 0xFF66CC;
            case GROSS -> 0x7C8F3D;
            case GLITCH -> (entity.tickCount % 4 < 2) ? 0xFF44FF : 0x44FFFF;
            case TRIPLE -> 0xFFD966;
            case EXCESSIVE -> 0xFFDD44;
            default -> switch (entity.getMode()) {
                case FREEZE -> 0x66EEFF;
                case EXPLOSIVE -> 0xFF5544;
                case FIREBALL -> 0xFF8822;
                case ENDER_PEARL -> 0x22BBA8;
                case SMOKE_BOMB -> 0x666E78;
                case TORCH -> 0xFFEE77;
                case LIGHTNING -> 0x66EEFF;
                default -> 0xFFFFFF;
            };
        };
    }
}
