package com.fiskmods.heroes.client.render.entity;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.entity.EntityIllusionDrone;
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
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

/**
 * Sleek metallic Stark/Mysterio illusion drone renderer using FiskHeroes 1.7.10
 * {@code textures/entity/illusion_drone.png} and emissive {@code illusion_drone_lights.png}.
 */
public class IllusionDroneRenderer extends EntityRenderer<EntityIllusionDrone> {
    public static final ResourceLocation TEXTURE = FiskHeroes.id("textures/entity/illusion_drone.png");
    public static final ResourceLocation LIGHTS_TEXTURE = FiskHeroes.id("textures/entity/illusion_drone_lights.png");
    private static ModelPart droneRoot;
    private static ModelPart lensPart;

    public IllusionDroneRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.55F;
    }

    private static synchronized void ensureModel() {
        if (droneRoot != null) return;
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-2.5F, -3.0F, -2.5F, 5.0F, 6.0F, 14.0F)
                        .texOffs(18, 0).addBox(-6.0F, -1.5F, -1.0F, 12.0F, 4.0F, 7.0F)
                        .texOffs(0, 20).addBox(-9.0F, -0.5F, 0.0F, 18.0F, 2.0F, 5.0F),
                PartPose.ZERO);

        // Swept left & right side armor plates + wing struts
        body.addOrReplaceChild("wing_l",
                CubeListBuilder.create().texOffs(40, 1).addBox(0.0F, -2.5F, -4.0F, 1.0F, 5.0F, 8.0F),
                PartPose.offsetAndRotation(6.0F, 0.0F, 2.0F, 0.0F, -0.22F, 0.14F));
        body.addOrReplaceChild("wing_r",
                CubeListBuilder.create().texOffs(40, 1).mirror().addBox(-1.0F, -2.5F, -4.0F, 1.0F, 5.0F, 8.0F),
                PartPose.offsetAndRotation(-6.0F, 0.0F, 2.0F, 0.0F, 0.22F, -0.14F));

        // Twin forward thruster/gun nacelles
        body.addOrReplaceChild("nacelle_l",
                CubeListBuilder.create().texOffs(23, 54).addBox(2.5F, 1.5F, -6.5F, 3.0F, 3.0F, 8.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("nacelle_r",
                CubeListBuilder.create().texOffs(23, 54).mirror().addBox(-5.5F, 1.5F, -6.5F, 3.0F, 3.0F, 8.0F),
                PartPose.ZERO);

        // Rear stabilizer fins
        body.addOrReplaceChild("fin_l",
                CubeListBuilder.create().texOffs(0, 41).addBox(1.5F, -2.0F, 8.0F, 2.0F, 1.0F, 6.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.18F, 0.35F, 0.0F));
        body.addOrReplaceChild("fin_r",
                CubeListBuilder.create().texOffs(0, 41).mirror().addBox(-3.5F, -2.0F, 8.0F, 2.0F, 1.0F, 6.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.18F, -0.35F, 0.0F));

        // Forward optical projector lens
        root.addOrReplaceChild("lens",
                CubeListBuilder.create().texOffs(24, 24).addBox(-1.6F, -1.6F, -3.2F, 3.2F, 3.2F, 1.2F),
                PartPose.ZERO);

        ModelPart baked = LayerDefinition.create(mesh, 128, 64).bakeRoot();
        droneRoot = baked.getChild("body");
        lensPart = baked.getChild("lens");
    }

    @Override
    public void render(EntityIllusionDrone entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        ensureModel();
        float age = entity.tickCount + partialTick;
        float fadeIn = Mth.clamp(age / 10.0F, 0.0F, 1.0F);
        float hover = Mth.sin(age * 0.14F) * 0.08F;
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        int argb = FastColor.ARGB32.color(Math.round(fadeIn * 255.0F), 255, 255, 255);

        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getBbHeight() * 0.5F + hover, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        poseStack.scale(1.05F, -1.05F, 1.05F);

        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(TEXTURE));
        droneRoot.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, argb);

        VertexConsumer lvc = buffer.getBuffer(RenderType.eyes(LIGHTS_TEXTURE));
        droneRoot.render(poseStack, lvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);

        // Pulsing glowing projector lens
        int pulse = Math.round(Mth.lerp(0.5F + 0.5F * Mth.sin(age * 0.35F), 160.0F, 255.0F));
        lensPart.render(poseStack, lvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                FastColor.ARGB32.color(Math.round(fadeIn * 255.0F), pulse, 230, 255));
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityIllusionDrone entity) {
        return TEXTURE;
    }
}
