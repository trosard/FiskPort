package com.fiskmods.heroes.client.render.entity;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.entity.EntityThrowingStar;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 3D spinning shuriken renderer using FiskHeroes 1.7.10 {@code textures/models/throwing_star.png}.
 */
public class ThrowingStarRenderer extends EntityRenderer<EntityThrowingStar> {
    public static final ResourceLocation TEXTURE = FiskHeroes.id("textures/models/throwing_star.png");
    private static ModelPart starRoot;

    public ThrowingStarRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.08F;
    }

    private static synchronized void ensureModel() {
        if (starRoot != null) return;
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition center = root.addOrReplaceChild("center",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, -1.5F, -0.5F, 3.0F, 3.0F, 1.0F),
                PartPose.ZERO);
        for (int i = 0; i < 4; i++) {
            float rot = (float) (i * Math.PI * 0.5);
            PartDefinition blade = center.addOrReplaceChild("blade_" + i,
                    CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, 0.5F, -0.5F, 2.0F, 7.0F, 1.0F),
                    PartPose.rotation(0.0F, 0.0F, rot));
            blade.addOrReplaceChild("blade_tip_" + i,
                    CubeListBuilder.create().texOffs(0, 0).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 4.0F, 1.0F),
                    PartPose.offsetAndRotation(0.4F, 6.2F, 0.0F, 0.0F, 0.0F, -0.35F));
            blade.addOrReplaceChild("blade_edge_" + i,
                    CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, -0.5F, -0.5F, 2.0F, 3.5F, 1.0F),
                    PartPose.offsetAndRotation(-0.6F, 2.4F, 0.0F, 0.0F, 0.0F, 0.42F));
        }
        starRoot = LayerDefinition.create(mesh, 16, 16).bakeRoot().getChild("center");
    }

    @Override
    public void render(EntityThrowingStar entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        ensureModel();
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        boolean moving = !entity.onGround() && entity.getDeltaMovement().lengthSqr() > 0.0025;
        float spin = moving ? (entity.tickCount + partialTick) * 64.0F : 0.0F;

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 90.0F));
        poseStack.translate(0.0F, 0.1F, 0.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
        poseStack.scale(0.25F, 0.25F, 0.25F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(spin));
        poseStack.translate(0.0F, 0.16F, 0.0F);

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        starRoot.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityThrowingStar entity) {
        return TEXTURE;
    }
}
