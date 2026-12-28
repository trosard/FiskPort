package com.fiskmods.heroes.client.render.entity;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.entity.EntityGrappleHook;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code ModelGrapplingHook} and {@code RenderGrapplingHook}:
 * renders the 3-prong mechanical hook head plus a 24-segment shaded 3D rope tethered to the owner.
 */
public class GrappleHookRenderer extends EntityRenderer<EntityGrappleHook> {
    public static final ResourceLocation TEXTURE = FiskHeroes.id("textures/models/grappling_hook.png");
    private static final int ROPE_SEGMENTS = 24;
    private static ModelPart hookRoot;
    private static ModelPart[] prongs;

    public GrappleHookRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public boolean shouldRender(EntityGrappleHook entity, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    private static synchronized void ensureModel() {
        if (hookRoot != null) return;
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition main = root.addOrReplaceChild("main",
                CubeListBuilder.create().texOffs(0, 0).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 5.0F, 1.0F),
                PartPose.ZERO);
        float[] yaws = {0.0F, (float) (Math.PI * 2.0 / 3.0), (float) (-Math.PI * 2.0 / 3.0)};
        for (int i = 0; i < 3; i++) {
            PartDefinition p1 = main.addOrReplaceChild("ext_" + i,
                    CubeListBuilder.create().texOffs(4, 0).addBox(-0.5F, -1.0F, -4.0F, 1.0F, 1.0F, 4.0F),
                    PartPose.offsetAndRotation(0.0F, 1.7F, 0.0F, 0.5F, yaws[i], 0.0F));
            p1.addOrReplaceChild("claw_a_" + i,
                    CubeListBuilder.create().texOffs(0, 8).addBox(-1.0F, 0.0F, 0.0F, 1.0F, 1.0F, 2.0F),
                    PartPose.offsetAndRotation(0.5F, -0.8F, -4.0F, (float) (Math.PI / 6.0), 0.61086524F, (float) (Math.PI / 6.0)));
            p1.addOrReplaceChild("claw_b_" + i,
                    CubeListBuilder.create().texOffs(0, 8).mirror().addBox(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 2.0F),
                    PartPose.offsetAndRotation(-0.5F, -0.8F, -4.0F, (float) (Math.PI / 6.0), -0.61086524F, (float) (-Math.PI / 6.0)));
        }
        ModelPart baked = LayerDefinition.create(mesh, 64, 32).bakeRoot();
        hookRoot = baked.getChild("main");
        prongs = new ModelPart[]{
                hookRoot.getChild("ext_0"),
                hookRoot.getChild("ext_1"),
                hookRoot.getChild("ext_2")
        };
    }

    @Override
    public void render(EntityGrappleHook entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        Entity owner = entity.getOwner();
        if (owner != null) {
            Vec3 hookPos = new Vec3(
                    Mth.lerp(partialTick, entity.xo, entity.getX()),
                    Mth.lerp(partialTick, entity.yo, entity.getY()),
                    Mth.lerp(partialTick, entity.zo, entity.getZ())
            );
            Vec3 ownerHand = resolveOwnerHandWorld(owner, partialTick);
            renderShadedRope(poseStack, ownerHand.subtract(hookPos), 0.015625F, ROPE_SEGMENTS);
        }

        float open = Mth.clamp((entity.tickCount + partialTick) / 4.0F, 0.0F, 1.0F);
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        renderHookHead(poseStack, buffer, yaw, pitch, open, packedLight);

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    static void renderHookHead(PoseStack poseStack, MultiBufferSource buffer,
                               float yaw, float pitch, float openAmount, int packedLight) {
        ensureModel();
        float prongPitch = 0.5F + 1.2F * (1.0F - Mth.clamp(openAmount, 0.0F, 1.0F));
        for (ModelPart prong : prongs) {
            prong.xRot = prongPitch;
        }
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(pitch + 90.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        poseStack.translate(0.0F, -0.3125F, 0.0F);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        hookRoot.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        poseStack.popPose();
    }

    static Vec3 resolveOwnerHandWorld(Entity owner, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        double ox = Mth.lerp(partialTick, owner.xo, owner.getX());
        double oy = Mth.lerp(partialTick, owner.yo, owner.getY());
        double oz = Mth.lerp(partialTick, owner.zo, owner.getZ());
        boolean firstPerson = owner == mc.player && mc.options.getCameraType().isFirstPerson();
        if (firstPerson) {
            float pitchRad = Mth.lerp(partialTick, owner.xRotO, owner.getXRot()) * Mth.DEG_TO_RAD;
            float yawRad = Mth.lerp(partialTick, owner.yRotO, owner.getYRot()) * Mth.DEG_TO_RAD;
            Vec3 handOff = new Vec3(-0.375, -0.15, 0.5).xRot(-pitchRad).yRot(-yawRad);
            return new Vec3(ox + handOff.x, oy + owner.getEyeHeight() + handOff.y, oz + handOff.z);
        }
        float bodyYaw = (owner instanceof LivingEntity le)
                ? Mth.rotLerp(partialTick, le.yBodyRotO, le.yBodyRot) * Mth.DEG_TO_RAD
                : Mth.lerp(partialTick, owner.yRotO, owner.getYRot()) * Mth.DEG_TO_RAD;
        double side = 0.4;
        double fwd = 0.3;
        double s = Mth.sin(bodyYaw);
        double c = Mth.cos(bodyYaw);
        return new Vec3(ox - c * side - s * fwd, oy + owner.getEyeHeight() - 0.35, oz - s * side + c * fwd);
    }

    static void renderShadedRope(PoseStack poseStack, Vec3 delta, float width, int segments) {
        double length = delta.length();
        if (length < 1e-4) return;
        Vector3f dir = new Vector3f((float) (delta.x / length), (float) (delta.y / length), (float) (delta.z / length));
        Quaternionf rot = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F, dir.x, dir.y, dir.z);

        poseStack.pushPose();
        poseStack.mulPose(rot);
        Matrix4f mat = poseStack.last().pose();

        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float segLen = (float) (length / segments);
        for (int i = 0; i < segments; i++) {
            float z0 = i * segLen;
            float z1 = z0 + segLen;
            int shade = (i % 2 == 0) ? 52 : 68;

            // 4 rectangular prism faces along Z
            buf.addVertex(mat, width, width, z1).setColor(shade, shade, shade + 6, 255);
            buf.addVertex(mat, width, width, z0).setColor(shade, shade, shade + 6, 255);
            buf.addVertex(mat, -width, width, z0).setColor(shade, shade, shade + 6, 255);
            buf.addVertex(mat, -width, width, z1).setColor(shade, shade, shade + 6, 255);

            buf.addVertex(mat, -width, -width, z0).setColor(shade - 10, shade - 10, shade - 6, 255);
            buf.addVertex(mat, width, -width, z0).setColor(shade - 10, shade - 10, shade - 6, 255);
            buf.addVertex(mat, width, -width, z1).setColor(shade - 10, shade - 10, shade - 6, 255);
            buf.addVertex(mat, -width, -width, z1).setColor(shade - 10, shade - 10, shade - 6, 255);

            buf.addVertex(mat, -width, width, z0).setColor(shade - 4, shade - 4, shade + 2, 255);
            buf.addVertex(mat, -width, -width, z0).setColor(shade - 4, shade - 4, shade + 2, 255);
            buf.addVertex(mat, -width, -width, z1).setColor(shade - 4, shade - 4, shade + 2, 255);
            buf.addVertex(mat, -width, width, z1).setColor(shade - 4, shade - 4, shade + 2, 255);

            buf.addVertex(mat, width, -width, z1).setColor(shade + 8, shade + 8, shade + 12, 255);
            buf.addVertex(mat, width, -width, z0).setColor(shade + 8, shade + 8, shade + 12, 255);
            buf.addVertex(mat, width, width, z0).setColor(shade + 8, shade + 8, shade + 12, 255);
            buf.addVertex(mat, width, width, z1).setColor(shade + 8, shade + 8, shade + 12, 255);

            if (i == segments - 1) {
                buf.addVertex(mat, width, -width, z1).setColor(shade, shade, shade, 255);
                buf.addVertex(mat, width, width, z1).setColor(shade, shade, shade, 255);
                buf.addVertex(mat, -width, width, z1).setColor(shade, shade, shade, 255);
                buf.addVertex(mat, -width, -width, z1).setColor(shade, shade, shade, 255);
            } else if (i == 0) {
                buf.addVertex(mat, -width, width, z0).setColor(shade, shade, shade, 255);
                buf.addVertex(mat, width, width, z0).setColor(shade, shade, shade, 255);
                buf.addVertex(mat, width, -width, z0).setColor(shade, shade, shade, 255);
                buf.addVertex(mat, -width, -width, z0).setColor(shade, shade, shade, 255);
            }
        }
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(EntityGrappleHook entity) {
        return TEXTURE;
    }
}
