package com.fiskmods.heroes.client.model.tile;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Exact 1:1 port of decompiled 1.7.10 ModelSuitFabricator (19 parts, 128x64 texture).
 * Spans 2 blocks in length (z = -8..+24) with angled glass canopy and front/back collars.
 */
public class SuitFabricatorModel {
    private final ModelPart root;
    private final ModelPart shape1;

    public SuitFabricatorModel(ModelPart root) {
        this.root = root;
        this.shape1 = root.getChild("shape1");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // shape1: main 2-block baseplate (17 x 2 x 32)
        PartDefinition shape1 = root.addOrReplaceChild("shape1",
                CubeListBuilder.create().texOffs(0, 0).addBox(-8.5F, -2.0F, -8.0F, 17, 2, 32),
                PartPose.offset(0.0F, 24.0F, 0.0F));

        // shape19: inner bed floor panel
        shape1.addOrReplaceChild("shape19",
                CubeListBuilder.create().texOffs(38, 0).addBox(-7.0F, 0.0F, -6.0F, 14, 0, 28),
                PartPose.offset(0.0F, -4.7F, 0.0F));

        // shape2: top glass canopy panel
        PartDefinition shape2 = shape1.addOrReplaceChild("shape2",
                CubeListBuilder.create().texOffs(-28, 0).addBox(-4.5F, 0.0F, 0.0F, 9, 0, 28),
                PartPose.offset(0.0F, -13.38F, -6.0F));

        // Left angled canopy wing (shape3 -> shape4, shape5)
        PartDefinition shape3 = shape2.addOrReplaceChild("shape3",
                CubeListBuilder.create().texOffs(-10, 0).addBox(-4.0F, 0.0F, 0.0F, 4, 0, 28),
                PartPose.offsetAndRotation(-4.5F, 0.0F, 0.0F, 0.0F, 0.0F, -0.5857325F));
        shape3.addOrReplaceChild("shape4",
                CubeListBuilder.create().texOffs(0, 6).addBox(0.0F, 0.0F, 0.0F, 0, 10, 28),
                PartPose.offsetAndRotation(-4.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.5857325F));
        shape3.addOrReplaceChild("shape5",
                CubeListBuilder.create().texOffs(56, 6).addBox(0.0F, 0.0F, 0.0F, 0, 10, 28),
                PartPose.offsetAndRotation(-3.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.5857325F));

        // Right angled canopy wing (shape6 -> shape7, shape8)
        PartDefinition shape6 = shape2.addOrReplaceChild("shape6",
                CubeListBuilder.create().texOffs(-10, 0).mirror().addBox(0.0F, 0.0F, 0.0F, 4, 0, 28),
                PartPose.offsetAndRotation(4.5F, 0.0F, 0.0F, 0.0F, 0.0F, 0.5857325F));
        shape6.addOrReplaceChild("shape7",
                CubeListBuilder.create().texOffs(0, 6).mirror().addBox(0.0F, 0.0F, 0.0F, 0, 10, 28),
                PartPose.offsetAndRotation(4.0F, 0.0F, 0.0F, 0.0F, 0.0F, -0.5857325F));
        shape6.addOrReplaceChild("shape8",
                CubeListBuilder.create().texOffs(56, 6).mirror().addBox(0.0F, 0.0F, 0.0F, 0, 10, 28),
                PartPose.offsetAndRotation(3.0F, 0.0F, 0.0F, 0.0F, 0.0F, -0.5857325F));

        // Back arch collar (shape9 -> shape10->shape11, shape12->shape13)
        PartDefinition shape9 = shape1.addOrReplaceChild("shape9",
                CubeListBuilder.create().texOffs(0, 44).addBox(-5.5F, -12.0F, 0.0F, 11, 12, 2),
                PartPose.offset(0.0F, -2.0F, -8.0F));
        PartDefinition shape10 = shape9.addOrReplaceChild("shape10",
                CubeListBuilder.create().texOffs(0, 28).addBox(-4.0F, 0.0F, 0.0F, 4, 2, 2),
                PartPose.offsetAndRotation(-5.5F, -12.0F, 0.02F, 0.0F, 0.0F, -0.7330383F));
        shape10.addOrReplaceChild("shape11",
                CubeListBuilder.create().texOffs(26, 44).addBox(0.0F, 0.0F, -0.01F, 3, 10, 2),
                PartPose.offsetAndRotation(-4.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.7330383F));
        PartDefinition shape12 = shape9.addOrReplaceChild("shape12",
                CubeListBuilder.create().texOffs(0, 28).mirror().addBox(0.0F, 0.0F, 0.0F, 4, 2, 2),
                PartPose.offsetAndRotation(5.5F, -12.0F, 0.02F, 0.0F, 0.0F, 0.7330383F));
        shape12.addOrReplaceChild("shape13",
                CubeListBuilder.create().texOffs(26, 44).mirror().addBox(-3.0F, 0.0F, -0.01F, 3, 10, 2),
                PartPose.offsetAndRotation(4.0F, 0.0F, 0.0F, 0.0F, 0.0F, -0.7330383F));

        // Front arch collar (shape14 -> shape15->shape16, shape17->shape18)
        PartDefinition shape14 = shape1.addOrReplaceChild("shape14",
                CubeListBuilder.create().texOffs(36, 44).addBox(-5.5F, -12.0F, 0.0F, 11, 12, 2),
                PartPose.offset(0.0F, -2.0F, 22.0F));
        PartDefinition shape15 = shape14.addOrReplaceChild("shape15",
                CubeListBuilder.create().texOffs(12, 28).addBox(-4.0F, 0.0F, 0.0F, 4, 2, 2),
                PartPose.offsetAndRotation(-5.5F, -12.0F, -0.02F, 0.0F, 0.0F, -0.7330383F));
        shape15.addOrReplaceChild("shape16",
                CubeListBuilder.create().texOffs(62, 44).addBox(0.0F, 0.0F, 0.01F, 3, 10, 2),
                PartPose.offsetAndRotation(-4.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.7330383F));
        PartDefinition shape17 = shape14.addOrReplaceChild("shape17",
                CubeListBuilder.create().texOffs(12, 28).mirror().addBox(0.0F, 0.0F, 0.0F, 4, 2, 2),
                PartPose.offsetAndRotation(5.5F, -12.0F, -0.02F, 0.0F, 0.0F, 0.7330383F));
        shape17.addOrReplaceChild("shape18",
                CubeListBuilder.create().texOffs(62, 44).mirror().addBox(-3.0F, 0.0F, 0.01F, 3, 10, 2),
                PartPose.offsetAndRotation(4.0F, 0.0F, 0.0F, 0.0F, 0.0F, -0.7330383F));

        return LayerDefinition.create(mesh, 128, 64);
    }

    public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int packedLight, int packedOverlay, int color) {
        this.shape1.render(poseStack, consumer, packedLight, packedOverlay, color);
    }
}
