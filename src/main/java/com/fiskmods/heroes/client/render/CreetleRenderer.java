package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.entity.EntityCreetle;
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
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code ModelCreetle} and {@code RenderCreetle},
 * rendering the full lunar beetle anatomy (carapace, head, horn, elytra shells, fluttering
 * wings when airborne, and 6 skittering legs) with {@code textures/entity/creetle.png}
 * and bioluminescent {@code textures/entity/creetle_eyes.png}.
 */
public class CreetleRenderer extends EntityRenderer<EntityCreetle> {
    public static final ResourceLocation TEXTURE = FiskHeroes.id("textures/entity/creetle.png");
    public static final ResourceLocation TEXTURE_EYES = FiskHeroes.id("textures/entity/creetle_eyes.png");

    private static ModelPart body;
    private static ModelPart head;
    private static ModelPart shellL;
    private static ModelPart shellR;
    private static ModelPart wingL1;
    private static ModelPart wingL2;
    private static ModelPart wingR1;
    private static ModelPart wingR2;
    private static ModelPart legL1;
    private static ModelPart legL2;
    private static ModelPart legL3;
    private static ModelPart legR1;
    private static ModelPart legR2;
    private static ModelPart legR3;

    public CreetleRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.35F;
    }

    private static synchronized void ensureModel() {
        if (body != null) return;
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition bodyDef = root.addOrReplaceChild("body",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.5F, -3.0F, -4.0F, 5.0F, 3.0F, 9.0F),
                PartPose.offset(0.0F, 22.5F, 0.0F));
        PartDefinition headDef = bodyDef.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(19, 0).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 2.0F, 2.0F),
                PartPose.offset(0.0F, -1.5F, -4.0F));
        headDef.addOrReplaceChild("horn",
                CubeListBuilder.create().texOffs(19, 0).addBox(0.0F, -5.0F, -2.0F, 0.0F, 5.0F, 4.0F),
                PartPose.offset(0.0F, 0.5F, -1.5F));

        bodyDef.addOrReplaceChild("shellL",
                CubeListBuilder.create().texOffs(0, 22).addBox(-2.5F, -1.0F, 0.0F, 3.0F, 3.0F, 7.0F),
                PartPose.offsetAndRotation(2.4F, -2.3F, -1.6F, 0.08726646F, 0.01745329F, 0.08726646F));
        bodyDef.addOrReplaceChild("shellR",
                CubeListBuilder.create().texOffs(0, 12).addBox(-0.5F, -1.0F, 0.0F, 3.0F, 3.0F, 7.0F),
                PartPose.offsetAndRotation(-2.4F, -2.3F, -1.6F, 0.08726646F, -0.01745329F, -0.08726646F));

        PartDefinition wL1 = bodyDef.addOrReplaceChild("wingL1",
                CubeListBuilder.create().texOffs(-5, 4).mirror().addBox(-3.0F, -0.5F, 0.0F, 4.0F, 0.0F, 5.0F),
                PartPose.offsetAndRotation(1.9F, -2.5F, -1.3F, 0.08726646F, 0.0F, 0.08726646F));
        wL1.addOrReplaceChild("wingL2",
                CubeListBuilder.create().texOffs(-4, 0).mirror().addBox(-4.0F, 0.0F, 0.0F, 4.0F, 0.0F, 4.0F),
                PartPose.offsetAndRotation(1.0F, -0.5F, 5.0F, 0.0F, (float) (-Math.PI * 5.0 / 12.0), -0.01745329F));
        PartDefinition wR1 = bodyDef.addOrReplaceChild("wingR1",
                CubeListBuilder.create().texOffs(-5, 4).addBox(-1.0F, -0.5F, 0.0F, 4.0F, 0.0F, 5.0F),
                PartPose.offsetAndRotation(-1.9F, -2.5F, -1.3F, 0.08726646F, 0.0F, -0.08726646F));
        wR1.addOrReplaceChild("wingR2",
                CubeListBuilder.create().texOffs(-4, 0).addBox(0.0F, 0.0F, 0.0F, 4.0F, 0.0F, 4.0F),
                PartPose.offsetAndRotation(-1.0F, -0.5F, 5.0F, 0.0F, (float) (Math.PI * 5.0 / 12.0), 0.01745329F));

        bodyDef.addOrReplaceChild("legL1",
                CubeListBuilder.create().texOffs(13, 12).mirror().addBox(-1.0F, -0.5F, -0.5F, 7.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(1.5F, -0.5F, 2.0F, 0.0F, -1.134464F, 0.6632251F));
        bodyDef.addOrReplaceChild("legL2",
                CubeListBuilder.create().texOffs(13, 14).mirror().addBox(-1.0F, -0.5F, -0.5F, 6.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(2.0F, -0.5F, -0.5F, 0.0F, (float) (-Math.PI * 2.0 / 9.0), 0.4537856F));
        bodyDef.addOrReplaceChild("legL3",
                CubeListBuilder.create().texOffs(13, 14).mirror().addBox(-1.0F, -0.5F, -0.5F, 6.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(1.5F, -0.5F, -2.0F, 0.0F, 0.87266463F, (float) (Math.PI / 6.0)));

        bodyDef.addOrReplaceChild("legR1",
                CubeListBuilder.create().texOffs(13, 12).addBox(-6.0F, -0.5F, -0.5F, 7.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(-1.5F, -0.5F, 2.0F, 0.0F, 1.134464F, -0.6632251F));
        bodyDef.addOrReplaceChild("legR2",
                CubeListBuilder.create().texOffs(13, 14).addBox(-5.0F, -0.5F, -0.5F, 6.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(-2.0F, -0.5F, -0.5F, 0.0F, (float) (Math.PI * 2.0 / 9.0), -0.4537856F));
        bodyDef.addOrReplaceChild("legR3",
                CubeListBuilder.create().texOffs(13, 14).addBox(-5.0F, -0.5F, -0.5F, 6.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(-1.5F, -0.5F, -2.0F, 0.0F, -0.87266463F, (float) (-Math.PI / 6.0)));

        ModelPart baked = LayerDefinition.create(mesh, 32, 32).bakeRoot();
        body = baked.getChild("body");
        head = body.getChild("head");
        shellL = body.getChild("shellL");
        shellR = body.getChild("shellR");
        wingL1 = body.getChild("wingL1");
        wingL2 = wingL1.getChild("wingL2");
        wingR1 = body.getChild("wingR1");
        wingR2 = wingR1.getChild("wingR2");
        legL1 = body.getChild("legL1");
        legL2 = body.getChild("legL2");
        legL3 = body.getChild("legL3");
        legR1 = body.getChild("legR1");
        legR2 = body.getChild("legR2");
        legR3 = body.getChild("legR3");
    }

    @Override
    public void render(EntityCreetle entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        ensureModel();
        float walkPos = entity.walkAnimation.position(partialTick) * 2.0F;
        float walkSpeed = entity.walkAnimation.speed(partialTick);
        float age = entity.tickCount + partialTick;
        float yaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        float headYaw = Mth.rotLerp(partialTick, entity.yHeadRotO, entity.yHeadRot) - yaw;
        float headPitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        float flightT = Mth.clamp(Mth.lerp(partialTick, entity.prevFlightTimer, entity.flightTimer), 0.0F, 1.0F);
        int size = Math.max(1, entity.getSize());
        this.shadowRadius = 0.35F * size;
        int overlay = entity.hurtTime > 0
                ? OverlayTexture.pack(OverlayTexture.u(0.0F), OverlayTexture.v(true))
                : OverlayTexture.NO_OVERLAY;

        // Animate legs, head, shells, and wings
        float bob = Mth.cos(age * 0.15F) * flightT;
        body.y = 22.5F + Mth.sin(age * 0.15F) * flightT;
        body.xRot = bob * 0.05F;
        head.yRot = headYaw * Mth.DEG_TO_RAD;
        head.xRot = headPitch * Mth.DEG_TO_RAD;

        float f9 = -(Mth.cos(walkPos * 1.3324F) * 0.4F + 0.2F) * walkSpeed;
        float f10 = -(Mth.cos(walkPos * 1.3324F + (float) (Math.PI * 0.75)) * 0.4F + 0.2F) * walkSpeed;
        float f11 = -(Mth.cos(walkPos * 1.3324F + (float) (Math.PI * 1.5)) * 0.4F + 0.2F) * walkSpeed;
        float f13 = Math.abs(Mth.sin(walkPos * 0.6662F) * 0.4F) * walkSpeed;
        float f14 = Math.abs(Mth.sin(walkPos * 0.6662F + (float) (Math.PI * 0.75)) * 0.4F) * walkSpeed;
        float f15 = Math.abs(Mth.sin(walkPos * 0.6662F + (float) (Math.PI * 1.5)) * 0.4F) * walkSpeed;

        legR1.setRotation(0.0F, 1.134464F + f9, -0.6632251F + f13);
        legR2.setRotation(0.0F, (float) (Math.PI * 2.0 / 9.0) + f10, -0.4537856F + f14);
        legR3.setRotation(0.0F, -0.87266463F + f11, (float) (-Math.PI / 6.0) + f15);
        legL1.setRotation(0.0F, -1.134464F - f9, 0.6632251F - f13);
        legL2.setRotation(0.0F, (float) (-Math.PI * 2.0 / 9.0) - f10, 0.4537856F - f14);
        legL3.setRotation(0.0F, 0.87266463F - f11, (float) (Math.PI / 6.0) - f15);

        float open = 1.3F * flightT + bob * 0.1F;
        shellR.setRotation(0.08726646F + open, -0.01745329F - 0.2F * flightT, -0.08726646F - flightT);
        shellL.setRotation(0.08726646F + open, 0.01745329F + 0.2F * flightT, 0.08726646F + flightT);

        float wf = age * 3.0F;
        float wRotX = (Mth.cos(wf) * 0.4F + 0.6F) * flightT;
        float wRotY = (Mth.sin(wf) * 0.6F + 0.2F) * flightT;
        float wRotZ = (-Mth.sin(wf + 1.0F) * 0.3F + 0.3F) * flightT;
        wingR2.yRot = (float) (Math.PI * 5.0 / 12.0) * (1.0F - flightT);
        wingL2.yRot = (float) (-Math.PI * 5.0 / 12.0) * (1.0F - flightT);
        wingR2.x = -1.0F - flightT;
        wingL2.x = 1.0F + flightT;
        wingR1.setRotation(0.08726646F + wRotX, -wRotY, -0.08726646F - wRotZ);
        wingL1.setRotation(0.08726646F + wRotX, wRotY, 0.08726646F + wRotZ);
        wingL1.visible = flightT > 0.05F;
        wingR1.visible = flightT > 0.05F;

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
        poseStack.scale(-size, -size, size);
        poseStack.translate(0.0F, -1.501F, 0.0F);

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        body.render(poseStack, vc, packedLight, overlay, 0xFFFFFFFF);

        // Full-bright bioluminescent eyes overlay (only when angry, matching 1.7.10 RenderCreetle)
        if (entity.isAngry()) {
            VertexConsumer eyeVc = buffer.getBuffer(RenderType.eyes(TEXTURE_EYES));
            body.render(poseStack, eyeVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        }

        // Render carried Desert Eagle when Creetle has picked up a gun
        if (entity.hasGun()) {
            poseStack.pushPose();
            poseStack.translate(0.0F, 1.28F, -0.35F);
            poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            poseStack.scale(0.55F, 0.55F, 0.55F);
            Minecraft.getInstance().getItemRenderer().renderStatic(
                    entity.getMainHandItem(),
                    ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                    packedLight,
                    OverlayTexture.NO_OVERLAY,
                    poseStack,
                    buffer,
                    entity.level(),
                    entity.getId()
            );
            poseStack.popPose();
        }
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityCreetle entity) {
        return TEXTURE;
    }
}
