package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.common.entity.EntityTrickArrow;
import com.fiskmods.heroes.common.item.TrickArrowType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.item.alchemy.PotionContents;

public class TrickArrowRenderer extends ArrowRenderer<EntityTrickArrow> {
    private static final ResourceLocation NORMAL_TEX = ResourceLocation.withDefaultNamespace("textures/entity/projectiles/arrow.png");
    private static final ResourceLocation SPECIAL_TEX = ResourceLocation.withDefaultNamespace("textures/entity/projectiles/spectral_arrow.png");
    private static final ResourceLocation TIPPED_TEX = ResourceLocation.withDefaultNamespace("textures/entity/projectiles/tipped_arrow.png");

    public TrickArrowRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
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
        if (type == TrickArrowType.NORMAL && entity.getMode() == EntityTrickArrow.Mode.NORMAL) {
            super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
            return;
        }

        int color = FastColor.ARGB32.opaque(getVariantTint(type, entity));
        int r = FastColor.ARGB32.red(color);
        int g = FastColor.ARGB32.green(color);
        int b = FastColor.ARGB32.blue(color);

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTick, entity.yRotO, entity.getYRot()) - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partialTick, entity.xRotO, entity.getXRot())));
        float shake = (float) entity.shakeTime - partialTick;
        if (shake > 0.0F) {
            float f10 = -Mth.sin(shake * 3.0F) * shake;
            poseStack.mulPose(Axis.ZP.rotationDegrees(f10));
        }

        poseStack.mulPose(Axis.XP.rotationDegrees(45.0F));
        poseStack.scale(0.05625F, 0.05625F, 0.05625F);
        poseStack.translate(-4.0F, 0.0F, 0.0F);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutout(getTextureLocation(entity)));
        PoseStack.Pose pose = poseStack.last();

        // Back fletching cross-caps
        emitArrowVertex(pose, vc, -7, -2, -2, 0.0F, 0.15625F, -1, 0, 0, packedLight, r, g, b);
        emitArrowVertex(pose, vc, -7, -2, 2, 0.15625F, 0.15625F, -1, 0, 0, packedLight, r, g, b);
        emitArrowVertex(pose, vc, -7, 2, 2, 0.15625F, 0.3125F, -1, 0, 0, packedLight, r, g, b);
        emitArrowVertex(pose, vc, -7, 2, -2, 0.0F, 0.3125F, -1, 0, 0, packedLight, r, g, b);

        emitArrowVertex(pose, vc, -7, 2, -2, 0.0F, 0.15625F, 1, 0, 0, packedLight, r, g, b);
        emitArrowVertex(pose, vc, -7, 2, 2, 0.15625F, 0.15625F, 1, 0, 0, packedLight, r, g, b);
        emitArrowVertex(pose, vc, -7, -2, 2, 0.15625F, 0.3125F, 1, 0, 0, packedLight, r, g, b);
        emitArrowVertex(pose, vc, -7, -2, -2, 0.0F, 0.3125F, 1, 0, 0, packedLight, r, g, b);

        // Four axial shaft + arrowhead fins
        for (int i = 0; i < 4; i++) {
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            pose = poseStack.last();
            emitArrowVertex(pose, vc, -8, -2, 0, 0.0F, 0.0F, 0, 1, 0, packedLight, r, g, b);
            emitArrowVertex(pose, vc, 8, -2, 0, 0.5F, 0.0F, 0, 1, 0, packedLight, r, g, b);
            emitArrowVertex(pose, vc, 8, 2, 0, 0.5F, 0.15625F, 0, 1, 0, packedLight, r, g, b);
            emitArrowVertex(pose, vc, -8, 2, 0, 0.0F, 0.15625F, 0, 1, 0, packedLight, r, g, b);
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
