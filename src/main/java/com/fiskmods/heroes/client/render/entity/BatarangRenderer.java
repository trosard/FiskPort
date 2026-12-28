package com.fiskmods.heroes.client.render.entity;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.entity.EntityBatarang;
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
 * 3D spinning Batarang renderer using FiskHeroes 1.7.10 {@code textures/models/batarang_bvs.png}
 * with beveled central body, bat ears, and swept-wing blades.
 */
public class BatarangRenderer extends EntityRenderer<EntityBatarang> {
    public static final ResourceLocation TEXTURE = FiskHeroes.id("textures/models/batarang_bvs.png");
    private static ModelPart modelRoot;
    private static ModelPart edgeRoot;

    public BatarangRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.12F;
    }

    private static synchronized void ensureModel() {
        if (modelRoot != null) return;
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Central spine and bat ears
        PartDefinition body = root.addOrReplaceChild("body",
                CubeListBuilder.create().texOffs(0, 25).addBox(-0.5F, -11.0F, -0.5F, 1.0F, 11.0F, 1.0F),
                PartPose.offset(0.0F, -1.8F, 0.0F));
        body.addOrReplaceChild("ear_l",
                CubeListBuilder.create().texOffs(0, 25).addBox(0.0F, -3.0F, -0.5F, 1.0F, 3.0F, 1.0F),
                PartPose.offsetAndRotation(-0.5F, 0.0F, 0.0F, 0.0F, 0.0F, -0.2617994F));
        body.addOrReplaceChild("ear_r",
                CubeListBuilder.create().texOffs(0, 25).mirror().addBox(-1.0F, -3.0F, -0.5F, 1.0F, 3.0F, 1.0F),
                PartPose.offsetAndRotation(0.5F, 0.0F, 0.0F, 0.0F, 0.0F, 0.2617994F));

        // Left & right swept bat wings
        addWing(body, "wing_l", false);
        addWing(body, "wing_r", true);

        // Thinner sharpened perimeter blade edges
        PartDefinition edges = root.addOrReplaceChild("edges",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.5F, -1.0F, -0.5F, 1.0F, 1.0F, 1.0F),
                PartPose.ZERO);
        addWingEdge(edges, "edge_l", false);
        addWingEdge(edges, "edge_r", true);

        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        modelRoot = baked.getChild("body");
        edgeRoot = baked.getChild("edges");
    }

    private static void addWing(PartDefinition parent, String name, boolean mirror) {
        float s = mirror ? -1.0F : 1.0F;
        CubeListBuilder b = CubeListBuilder.create().texOffs(0, 25);
        if (mirror) b.mirror();
        PartDefinition inner = parent.addOrReplaceChild(name + "_inner",
                b.addBox(mirror ? 0.0F : -5.0F, -2.0F, -0.5F, 5.0F, 3.0F, 1.0F),
                PartPose.offsetAndRotation(s * 1.0F, -3.0F, 0.0F, 0.0F, 0.0F, s * 0.9599311F));
        CubeListBuilder b2 = CubeListBuilder.create().texOffs(0, 25);
        if (mirror) b2.mirror();
        PartDefinition mid = inner.addOrReplaceChild(name + "_mid",
                b2.addBox(mirror ? 0.0F : -5.0F, 0.0F, -0.5F, 5.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(s * -5.0F, 0.0F, 0.0F, 0.0F, 0.0F, s * -0.4537856F));
        CubeListBuilder b3 = CubeListBuilder.create().texOffs(0, 25);
        if (mirror) b3.mirror();
        PartDefinition outer = mid.addOrReplaceChild(name + "_outer",
                b3.addBox(mirror ? 0.0F : -10.0F, 0.0F, -0.5F, 10.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(s * -5.0F, 0.0F, 0.0F, 0.0F, 0.0F, s * -0.2617994F));
        CubeListBuilder b4 = CubeListBuilder.create().texOffs(0, 25);
        if (mirror) b4.mirror();
        outer.addOrReplaceChild(name + "_tip",
                b4.addBox(mirror ? 0.0F : -3.0F, 0.0F, -0.5F, 3.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(s * -9.1F, 0.0F, 0.0F, 0.0F, 0.0F, s * -0.89011794F));
        CubeListBuilder b5 = CubeListBuilder.create().texOffs(0, 25);
        if (mirror) b5.mirror();
        outer.addOrReplaceChild(name + "_plate",
                b5.addBox(mirror ? -5.0F : 0.0F, 0.0F, -0.5F, 5.0F, 4.0F, 1.0F),
                PartPose.offsetAndRotation(s * -3.0F, 0.0F, 0.0F, 0.0F, 0.0F, s * 0.33161256F));
    }

    private static void addWingEdge(PartDefinition parent, String name, boolean mirror) {
        float s = mirror ? -1.0F : 1.0F;
        CubeListBuilder e1 = CubeListBuilder.create().texOffs(4, 0);
        if (mirror) e1.mirror();
        PartDefinition p1 = parent.addOrReplaceChild(name + "_1",
                e1.addBox(mirror ? 0.0F : -5.0F, 0.0F, -0.5F, 5.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(s * 1.0F, -4.0F, 0.0F, 0.0F, 0.0F, s * 0.9599311F));
        CubeListBuilder e2 = CubeListBuilder.create().texOffs(16, 0);
        if (mirror) e2.mirror();
        p1.addOrReplaceChild(name + "_2",
                e2.addBox(mirror ? 0.0F : -9.0F, 0.0F, -0.5F, 9.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(s * -5.0F, 0.0F, 0.0F, 0.0F, 0.0F, s * -0.2617994F));
        CubeListBuilder e3 = CubeListBuilder.create().texOffs(0, 7);
        if (mirror) e3.mirror();
        parent.addOrReplaceChild(name + "_tail",
                e3.addBox(mirror ? -1.0F : 0.0F, 0.0F, -0.5F, 1.0F, 7.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 3.0F, 0.0F, 0.0F, 0.0F, s * -0.61086524F));
    }

    @Override
    public void render(EntityBatarang entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        ensureModel();
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        boolean moving = !entity.onGround() && entity.getDeltaMovement().lengthSqr() > 0.0025;
        float spin = moving ? (entity.tickCount + partialTick) * 32.0F : 18.0F;

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 90.0F));
        poseStack.translate(0.0F, 0.1F, 0.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
        poseStack.scale(0.25F, 0.25F, 0.25F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(spin));
        poseStack.translate(0.0F, 0.56F, 0.0F);

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        poseStack.pushPose();
        poseStack.scale(1.0F, 1.0F, 0.5F);
        edgeRoot.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        poseStack.popPose();
        modelRoot.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityBatarang entity) {
        return TEXTURE;
    }
}
