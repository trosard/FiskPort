package com.fiskmods.heroes.client.render.entity;

import com.fiskmods.heroes.common.entity.EntityGrapplingPair;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 3D hook head + 24-segment shaded 3D rope renderer for {@link EntityGrapplingPair},
 * reusing the authentic {@link GrappleHookRenderer} model and cable helpers.
 */
public class GrapplingPairRenderer extends EntityRenderer<EntityGrapplingPair> {
    private static final int ROPE_SEGMENTS = 24;

    public GrapplingPairRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public boolean shouldRender(EntityGrapplingPair entity, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public void render(EntityGrapplingPair entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        if (entity instanceof TraceableEntity te) {
            Entity owner = te.getOwner();
            if (owner != null) {
                Vec3 hookPos = new Vec3(
                        Mth.lerp(partialTick, entity.xo, entity.getX()),
                        Mth.lerp(partialTick, entity.yo, entity.getY()),
                        Mth.lerp(partialTick, entity.zo, entity.getZ())
                );
                Vec3 handPos = GrappleHookRenderer.resolveOwnerHandWorld(owner, partialTick);
                GrappleHookRenderer.renderShadedRope(poseStack, handPos.subtract(hookPos), 0.015625F, ROPE_SEGMENTS);
            }
        }

        float open = Mth.clamp((entity.tickCount + partialTick) / 4.0F, 0.0F, 1.0F);
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        GrappleHookRenderer.renderHookHead(poseStack, buffer, yaw, pitch, open, packedLight);

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityGrapplingPair entity) {
        return GrappleHookRenderer.TEXTURE;
    }
}
