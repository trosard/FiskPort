package com.fiskmods.heroes.client.render.entity;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.entity.EntityGrenade;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code ModelGrenade} and {@code RenderGrenade},
 * with a flashing armed-fuse beacon pulse as the fuse burns down.
 */
public class GrenadeRenderer extends EntityRenderer<EntityGrenade> {
    public static final ResourceLocation TEXTURE = FiskHeroes.id("textures/models/grenade.png");
    private static final ResourceLocation GLOW_TEX = ResourceLocation.withDefaultNamespace("textures/block/red_concrete.png");
    private static ModelPart grenadeRoot;
    private static ModelPart ledPart;

    public GrenadeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.12F;
    }

    private static synchronized void ensureModel() {
        if (grenadeRoot != null) return;
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition main = root.addOrReplaceChild("bb_main",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-0.5F, -3.0F, -0.5F, 1.0F, 3.0F, 1.0F)
                        .texOffs(0, 4).addBox(-0.5039F, -1.8F, -0.5039F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.1F)),
                PartPose.offset(0.0F, 24.0F, 0.0F));
        main.addOrReplaceChild("cube_r1",
                CubeListBuilder.create().texOffs(2, 1).addBox(-0.5F, 0.0F, 0.0F, 1.0F, 0.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, -3.3834F, 0.6725F, -1.3963F, 0.0F, 0.0F));
        main.addOrReplaceChild("cube_r2",
                CubeListBuilder.create().texOffs(2, 0).addBox(-0.5F, 0.0F, 0.0F, 1.0F, 0.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, -3.0F, -0.25F, 0.3927F, 0.0F, 0.0F));
        main.addOrReplaceChild("cube_r3",
                CubeListBuilder.create().texOffs(0, 4).addBox(-0.5F, -0.8F, -0.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.1F)),
                PartPose.offsetAndRotation(0.0F, -2.0F, 0.0F, 0.0F, 0.0F, -3.1416F));
        root.addOrReplaceChild("led",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.28F, -3.35F, -0.28F, 0.56F, 0.35F, 0.56F),
                PartPose.offset(0.0F, 24.0F, 0.0F));
        ModelPart baked = LayerDefinition.create(mesh, 8, 8).bakeRoot();
        grenadeRoot = baked.getChild("bb_main");
        ledPart = baked.getChild("led");
    }

    @Override
    public void render(EntityGrenade entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        ensureModel();
        float t = entity.tickCount + partialTick;
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        boolean moving = !entity.onGround() && entity.getDeltaMovement().lengthSqr() > 0.002;
        float spin = moving ? t * 20.0F : 0.0F;

        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getBbHeight() * 0.5F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F + yaw + spin * 0.65F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(pitch + spin));
        poseStack.translate(0.0F, 2.8F, 0.0F);
        poseStack.scale(2.0F, -2.0F, -2.0F);

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        grenadeRoot.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);

        // Flashing armed red LED pulse speeding up over fuse time
        float blinkFreq = 0.5F + Math.min(2.0F, entity.tickCount * 0.035F);
        if (Mth.sin(t * blinkFreq) > 0.1F) {
            VertexConsumer ledVc = buffer.getBuffer(RenderType.eyes(GLOW_TEX));
            ledPart.render(poseStack, ledVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFF3322);
        }
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityGrenade entity) {
        return TEXTURE;
    }
}
