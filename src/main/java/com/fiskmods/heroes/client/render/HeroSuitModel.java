package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Authentic 64x64 dual-layer FiskHeroes suit model (1:1 Blaze3D port of 1.7.10 {@code ModelBipedMultiLayer}).
 * Vanilla Minecraft armor models use 64x32 UV sheets, which scramble 64x64 FiskHeroes textures.
 * This model maps all 6 inner body parts + all 6 outer overlay parts cleanly on a 64x64 texture atlas.
 */
public class HeroSuitModel {
    public final ModelPart root;
    public final ModelPart head;
    public final ModelPart hat;
    public final ModelPart body;
    public final ModelPart jacket;
    public final ModelPart rightArm;
    public final ModelPart rightSleeve;
    public final ModelPart leftArm;
    public final ModelPart leftSleeve;
    public final ModelPart rightLeg;
    public final ModelPart rightPants;
    public final ModelPart leftLeg;
    public final ModelPart leftPants;

    public HeroSuitModel(float innerInflation, float outerInflation) {
        this.root = createLayer(innerInflation, outerInflation).bakeRoot();
        this.head = root.getChild("head");
        this.hat = root.getChild("hat");
        this.body = root.getChild("body");
        this.jacket = root.getChild("jacket");
        this.rightArm = root.getChild("right_arm");
        this.rightSleeve = root.getChild("right_sleeve");
        this.leftArm = root.getChild("left_arm");
        this.leftSleeve = root.getChild("left_sleeve");
        this.rightLeg = root.getChild("right_leg");
        this.rightPants = root.getChild("right_pants");
        this.leftLeg = root.getChild("left_leg");
        this.leftPants = root.getChild("left_pants");
    }

    public static LayerDefinition createLayer(float inner, float outer) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        CubeDeformation innerDef = new CubeDeformation(inner);
        CubeDeformation innerArmDef = new CubeDeformation(inner * 0.75F);
        CubeDeformation outerDef = new CubeDeformation(outer);
        CubeDeformation outerArmDef = new CubeDeformation(outer - 0.03F);

        // Layer 1 (Base 64x64 player-skin UV layout, matching ModelBipedMultiLayer)
        root.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, innerDef),
                PartPose.ZERO);
        root.addOrReplaceChild("body",
                CubeListBuilder.create().texOffs(16, 16).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, innerDef),
                PartPose.ZERO);
        root.addOrReplaceChild("right_arm",
                CubeListBuilder.create().texOffs(40, 16).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, innerArmDef),
                PartPose.offset(-5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("left_arm",
                CubeListBuilder.create().texOffs(32, 48).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, innerArmDef),
                PartPose.offset(5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("right_leg",
                CubeListBuilder.create().texOffs(0, 16).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, innerDef),
                PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg",
                CubeListBuilder.create().texOffs(16, 48).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, innerDef),
                PartPose.offset(1.9F, 12.0F, 0.0F));

        // Layer 2 (Overlay 64x64 player-skin UV layout: hat, jacket, sleeves, pants)
        root.addOrReplaceChild("hat",
                CubeListBuilder.create().texOffs(32, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, outerDef),
                PartPose.ZERO);
        root.addOrReplaceChild("jacket",
                CubeListBuilder.create().texOffs(16, 32).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, outerDef),
                PartPose.ZERO);
        root.addOrReplaceChild("right_sleeve",
                CubeListBuilder.create().texOffs(40, 32).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, outerArmDef),
                PartPose.offset(-5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("left_sleeve",
                CubeListBuilder.create().texOffs(48, 48).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, outerArmDef),
                PartPose.offset(5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("right_pants",
                CubeListBuilder.create().texOffs(0, 32).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, outerDef),
                PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_pants",
                CubeListBuilder.create().texOffs(0, 48).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, outerDef),
                PartPose.offset(1.9F, 12.0F, 0.0F));

        return LayerDefinition.create(mesh, 64, 64);
    }

    public void copyFrom(HumanoidModel<?> parent) {
        copyPart(parent.head, head);
        copyPart(parent.head, hat);
        copyPart(parent.body, body);
        copyPart(parent.body, jacket);
        copyPart(parent.rightArm, rightArm);
        copyPart(parent.rightArm, rightSleeve);
        copyPart(parent.leftArm, leftArm);
        copyPart(parent.leftArm, leftSleeve);
        copyPart(parent.rightLeg, rightLeg);
        copyPart(parent.rightLeg, rightPants);
        copyPart(parent.leftLeg, leftLeg);
        copyPart(parent.leftLeg, leftPants);
    }

    private static void copyPart(ModelPart src, ModelPart dst) {
        dst.x = src.x;
        dst.y = src.y;
        dst.z = src.z;
        dst.xRot = src.xRot;
        dst.yRot = src.yRot;
        dst.zRot = src.zRot;
        dst.xScale = src.xScale;
        dst.yScale = src.yScale;
        dst.zScale = src.zScale;
    }

    public void applyVisibility(boolean[] parts) {
        boolean showHead = parts[HeroRendererSpec.PART_HEAD];
        boolean showHat = parts[HeroRendererSpec.PART_HEADWEAR];
        boolean showBody = parts[HeroRendererSpec.PART_BODY];
        boolean showRightArm = parts[HeroRendererSpec.PART_RIGHT_ARM];
        boolean showLeftArm = parts[HeroRendererSpec.PART_LEFT_ARM];
        boolean showRightLeg = parts[HeroRendererSpec.PART_RIGHT_LEG];
        boolean showLeftLeg = parts[HeroRendererSpec.PART_LEFT_LEG];

        head.visible = showHead;
        hat.visible = showHat;
        body.visible = showBody;
        jacket.visible = showBody;
        rightArm.visible = showRightArm;
        rightSleeve.visible = showRightArm;
        leftArm.visible = showLeftArm;
        leftSleeve.visible = showLeftArm;
        rightLeg.visible = showRightLeg;
        rightPants.visible = showRightLeg;
        leftLeg.visible = showLeftLeg;
        leftPants.visible = showLeftLeg;
    }

    public void renderToBuffer(PoseStack poseStack, VertexConsumer vc, int packedLight, int packedOverlay, int color) {
        root.render(poseStack, vc, packedLight, packedOverlay, color);
    }

    public void copyArmFrom(ModelPart src, boolean isRight) {
        if (isRight) {
            copyPart(src, rightArm);
            copyPart(src, rightSleeve);
        } else {
            copyPart(src, leftArm);
            copyPart(src, leftSleeve);
        }
    }

    public void renderArm(boolean isRight, PoseStack poseStack, VertexConsumer vc, int packedLight, int packedOverlay, int color) {
        if (isRight) {
            rightArm.render(poseStack, vc, packedLight, packedOverlay, color);
            rightSleeve.render(poseStack, vc, packedLight, packedOverlay, color);
        } else {
            leftArm.render(poseStack, vc, packedLight, packedOverlay, color);
            leftSleeve.render(poseStack, vc, packedLight, packedOverlay, color);
        }
    }
}
