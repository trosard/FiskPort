package com.fiskmods.heroes.client.render.entity;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.entity.EntityFreezeGrenade;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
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
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code ModelFreezeGrenade} and {@code RenderFreezeGrenade},
 * complete with full-bright emissive {@code freeze_grenade_lights.png} overlay.
 */
public class FreezeGrenadeRenderer extends EntityRenderer<EntityFreezeGrenade> {
    public static final ResourceLocation TEXTURE = FiskHeroes.id("textures/models/freeze_grenade.png");
    public static final ResourceLocation LIGHTS_TEXTURE = FiskHeroes.id("textures/models/freeze_grenade_lights.png");
    private static ModelPart grenadeRoot;

    public FreezeGrenadeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.14F;
    }

    private static synchronized void ensureModel() {
        if (grenadeRoot != null) return;
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition s1 = root.addOrReplaceChild("shape1",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 8.0F, 3.0F),
                PartPose.ZERO);
        PartDefinition s2 = s1.addOrReplaceChild("shape2",
                CubeListBuilder.create().texOffs(0, 11).addBox(-0.8F, -5.5F, -1.0F, 1.0F, 12.0F, 2.0F),
                PartPose.offset(-1.5F, 0.0F, 0.0F));
        PartDefinition s3 = s2.addOrReplaceChild("shape3",
                CubeListBuilder.create().texOffs(6, 11).addBox(-1.0F, -3.0F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offset(-0.5F, -0.5F, 0.0F));
        s3.addOrReplaceChild("shape4",
                CubeListBuilder.create().texOffs(9, 0).addBox(0.0F, -1.0F, -1.0F, 1.0F, 1.0F, 2.0F),
                PartPose.offsetAndRotation(-1.0F, -3.0F, 0.0F, 0.0F, 0.0F, (float) (Math.PI / 4.0)));
        s3.addOrReplaceChild("shape5",
                CubeListBuilder.create().texOffs(9, 0).addBox(0.0F, 0.0F, -1.0F, 1.0F, 1.0F, 2.0F),
                PartPose.offsetAndRotation(-1.0F, 3.0F, 0.0F, 0.0F, 0.0F, (float) (-Math.PI / 4.0)));
        PartDefinition s6 = s1.addOrReplaceChild("shape6",
                CubeListBuilder.create().texOffs(12, 4).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 2.0F),
                PartPose.ZERO);
        s6.addOrReplaceChild("shape7",
                CubeListBuilder.create().texOffs(12, 0).addBox(-1.5F, -0.5F, -1.5F, 3.0F, 1.0F, 3.0F),
                PartPose.offset(0.0F, -1.2F, 0.0F));
        PartDefinition s8 = s6.addOrReplaceChild("shape8",
                CubeListBuilder.create().texOffs(10, 9).addBox(-1.5F, -3.0F, -1.5F, 3.0F, 3.0F, 3.0F),
                PartPose.offset(0.0F, -2.0F, 0.0F));
        s8.addOrReplaceChild("shape9",
                CubeListBuilder.create().texOffs(10, 15).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 1.0F, 2.0F),
                PartPose.offset(0.0F, -2.7F, 0.0F));
        s1.addOrReplaceChild("shape10",
                CubeListBuilder.create().texOffs(6, 18).addBox(-1.0F, 0.0F, -2.0F, 2.0F, 3.0F, 4.0F),
                PartPose.offset(0.0F, -0.4F, 0.0F));
        s1.addOrReplaceChild("shape11",
                CubeListBuilder.create().texOffs(0, 25).addBox(0.0F, 0.0F, -1.0F, 2.0F, 3.0F, 2.0F),
                PartPose.offset(0.0F, -0.4F, 0.0F));
        grenadeRoot = LayerDefinition.create(mesh, 64, 32).bakeRoot().getChild("shape1");
    }

    @Override
    public void render(EntityFreezeGrenade entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        ensureModel();
        float t = entity.tickCount + partialTick;
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());

        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getBbHeight() * 0.5F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F + yaw));
        poseStack.mulPose(Axis.ZP.rotationDegrees(pitch - t * 20.0F));
        poseStack.translate(0.0F, 0.025F, 0.0F);
        poseStack.scale(0.5F, -0.5F, -0.5F);

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        grenadeRoot.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        VertexConsumer lvc = buffer.getBuffer(RenderType.eyes(LIGHTS_TEXTURE));
        grenadeRoot.render(poseStack, lvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityFreezeGrenade entity) {
        return TEXTURE;
    }
}
