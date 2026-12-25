package com.fiskmods.heroes.client.render.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code ModelRetractableShield}.
 * Renders unfolding arm-mounted blades and curved energy shields (e.g. Iron Man MK85 nano blade &
 * shield, Black Manta blade, Agent Liberty blade, external HeroPack shields/blades) in both
 * first-person and third-person.
 */
public class RetractableShieldModel {
    public static final RetractableShieldModel SMALL = new RetractableShieldModel(2, 6, 2);
    public static final RetractableShieldModel LARGE = new RetractableShieldModel(3, 11, 6);

    private static final float SCALE = 0.0625F;

    private final int segments;
    private final int spineLength;
    private final int center;
    private final int width;
    private final int texWidth;
    private final int texHeight;

    public RetractableShieldModel(int sideSegments, int spineLength, int spineCenter) {
        this.segments = sideSegments;
        this.spineLength = spineLength;
        this.center = spineCenter - 1;
        this.width = this.segments * 4 + 2;

        int tw = 32;
        int th = 16;
        while (tw < this.width * 2) {
            tw *= 2;
        }
        while (th < spineLength * 2) {
            th *= 2;
        }
        this.texWidth = tw;
        this.texHeight = th;
    }

    public void render(PoseStack poseStack, VertexConsumer vc, float unfold, float curveXRad, float curveYRad,
                       int packedLight, int packedOverlay, int argb) {
        if (unfold <= 0.001F) return;

        float mult = Mth.clamp(unfold, 0.0F, 1.0F);
        float cX = curveXRad / Math.max(1, spineLength - 2);
        float cZ = curveYRad / Math.max(1, segments);
        int max = Math.max(spineLength - center, center);

        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        float[] fArr = new float[spineLength];
        for (int i = 0; i < spineLength; i++) {
            fArr[i] = Mth.clamp(
                    i < center
                            ? mult * max - center + i + 1.0F
                            : mult * max - i + center,
                    0.0F, 1.0F
            );
        }

        // Render center spine + its side wings
        poseStack.pushPose();
        renderRow(poseStack, vc, center, fArr[center], cZ, packedLight, packedOverlay, r, g, b, a);

        // Upper spine chain (center - 1 down to 0)
        poseStack.pushPose();
        for (int i = center - 1; i >= 0; i--) {
            float f = fArr[i];
            float py = (-2.0F * f + (i == center - 1 ? 2.0F : 0.0F)) * SCALE;
            poseStack.translate(0.0F, py, 0.0F);
            if (i != center - 1) {
                poseStack.mulPose(Axis.ZP.rotation(cX * f));
            }
            renderRow(poseStack, vc, i, f, cZ, packedLight, packedOverlay, r, g, b, a);
        }
        poseStack.popPose();

        // Lower spine chain (center + 1 up to spineLength - 1)
        poseStack.pushPose();
        for (int i = center + 1; i < spineLength; i++) {
            float f = fArr[i];
            float py = (2.0F * f) * SCALE;
            poseStack.translate(0.0F, py, 0.0F);
            poseStack.mulPose(Axis.ZP.rotation(-cX * f));
            renderRow(poseStack, vc, i, f, cZ, packedLight, packedOverlay, r, g, b, a);
        }
        poseStack.popPose();

        poseStack.popPose();
    }

    private void renderRow(PoseStack poseStack, VertexConsumer vc, int i, float f, float cZ,
                           int light, int overlay, int r, int g, int b, int a) {
        float y = i < center ? -2.0F : 0.0F;
        float f1 = 1.0F - f;

        // Center spine segment (x = -1, w = 2, h = 2)
        emitDoubleQuad(poseStack, vc, -1.0F, y, 2.0F, 2.0F, segments * 2, i * 2, light, overlay, r, g, b, a);

        // Left & right unfolding wing segments
        for (int side = 0; side < 2; side++) {
            int j = side * 2 - 1;
            poseStack.pushPose();
            for (int seg = 0; seg < segments; seg++) {
                float pz = ((seg == 0 ? j : 0) - 2.0F * j * f) * SCALE;
                float px = (0.1F * f1) * SCALE;
                poseStack.translate(px, 0.0F, pz);
                poseStack.mulPose(Axis.YP.rotation(-cZ * j * f));
                int u = segments * 2 + j * (seg + 1) * 2;
                emitDoubleQuad(poseStack, vc, -side * 2.0F, y, 2.0F, 2.0F, u, i * 2, light, overlay, r, g, b, a);
            }
            poseStack.popPose();
        }
    }

    private void emitDoubleQuad(PoseStack poseStack, VertexConsumer vc, float x, float y, float w, float h,
                                int uPx, int vPx, int light, int overlay, int r, int g, int b, int a) {
        PoseStack.Pose pose = poseStack.last();
        float x0 = x * SCALE;
        float x1 = (x + w) * SCALE;
        float y0 = y * SCALE;
        float y1 = (y + h) * SCALE;

        float u0 = (float) uPx / texWidth;
        float u1 = (float) (uPx + w) / texWidth;
        float v0 = (float) vPx / texHeight;
        float v1 = (float) (vPx + h) / texHeight;

        // Front face (+X normal)
        vc.addVertex(pose, 0.0F, y0, x1).setColor(r, g, b, a).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(pose, 1, 0, 0);
        vc.addVertex(pose, 0.0F, y1, x1).setColor(r, g, b, a).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(pose, 1, 0, 0);
        vc.addVertex(pose, 0.0F, y1, x0).setColor(r, g, b, a).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(pose, 1, 0, 0);
        vc.addVertex(pose, 0.0F, y0, x0).setColor(r, g, b, a).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(pose, 1, 0, 0);

        // Back face (-X normal, offset +width in texture atlas)
        float bu0 = (float) (uPx + width) / texWidth;
        float bu1 = (float) (uPx + width + w) / texWidth;
        vc.addVertex(pose, 0.0F, y1, x0).setColor(r, g, b, a).setUv(bu1, v1).setOverlay(overlay).setLight(light).setNormal(pose, -1, 0, 0);
        vc.addVertex(pose, 0.0F, y1, x1).setColor(r, g, b, a).setUv(bu0, v1).setOverlay(overlay).setLight(light).setNormal(pose, -1, 0, 0);
        vc.addVertex(pose, 0.0F, y0, x1).setColor(r, g, b, a).setUv(bu0, v0).setOverlay(overlay).setLight(light).setNormal(pose, -1, 0, 0);
        vc.addVertex(pose, 0.0F, y0, x0).setColor(r, g, b, a).setUv(bu1, v0).setOverlay(overlay).setLight(light).setNormal(pose, -1, 0, 0);
    }
}
