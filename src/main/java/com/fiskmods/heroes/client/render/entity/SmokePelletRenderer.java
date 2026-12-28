package com.fiskmods.heroes.client.render.entity;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.entity.EntitySmokePellet;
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
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code ModelSmokePellet} and {@code RenderSmokePellet}.
 */
public class SmokePelletRenderer extends EntityRenderer<EntitySmokePellet> {
    public static final ResourceLocation TEXTURE = FiskHeroes.id("textures/models/smoke_pellet.png");
    private static ModelPart pelletRoot;

    public SmokePelletRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.1F;
    }

    private static synchronized void ensureModel() {
        if (pelletRoot != null) return;
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition s1 = root.addOrReplaceChild("shape1",
                CubeListBuilder.create().texOffs(0, 4).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F),
                PartPose.ZERO);
        s1.addOrReplaceChild("shape2",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, -1.5F, -2.5F, 3.0F, 3.0F, 1.0F),
                PartPose.ZERO);
        s1.addOrReplaceChild("shape3",
                CubeListBuilder.create().texOffs(24, 0).addBox(-1.5F, -1.5F, -2.5F, 3.0F, 3.0F, 1.0F),
                PartPose.rotation(0.0F, (float) (Math.PI / 2.0), 0.0F));
        s1.addOrReplaceChild("shape4",
                CubeListBuilder.create().texOffs(8, 0).addBox(-1.5F, -1.5F, -2.5F, 3.0F, 3.0F, 1.0F),
                PartPose.rotation(0.0F, (float) (-Math.PI / 2.0), 0.0F));
        s1.addOrReplaceChild("shape5",
                CubeListBuilder.create().texOffs(16, 0).addBox(-1.5F, -1.5F, -2.5F, 3.0F, 3.0F, 1.0F),
                PartPose.rotation(0.0F, (float) Math.PI, 0.0F));
        s1.addOrReplaceChild("shape6",
                CubeListBuilder.create().texOffs(12, 4).addBox(-1.5F, -1.5F, -2.5F, 3.0F, 3.0F, 1.0F),
                PartPose.rotation((float) (-Math.PI / 2.0), 0.0F, 0.0F));
        s1.addOrReplaceChild("shape7",
                CubeListBuilder.create().texOffs(20, 4).addBox(-1.5F, -1.5F, -2.5F, 3.0F, 3.0F, 1.0F),
                PartPose.rotation((float) (Math.PI / 2.0), 0.0F, 0.0F));
        pelletRoot = LayerDefinition.create(mesh, 64, 32).bakeRoot().getChild("shape1");
    }

    @Override
    public void render(EntitySmokePellet entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        ensureModel();
        float t = entity.tickCount + partialTick;
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());

        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getBbHeight() * 0.5F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F + yaw));
        poseStack.mulPose(Axis.ZP.rotationDegrees(pitch - t * 20.0F));
        poseStack.scale(0.3F, -0.3F, -0.3F);

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        pelletRoot.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(EntitySmokePellet entity) {
        return TEXTURE;
    }
}
