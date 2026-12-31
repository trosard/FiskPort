package com.fiskmods.heroes.client.render.trail;

import com.fiskmods.heroes.client.render.HeroSuitModel;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTextureResolver;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code EffectTrail} + {@code SHRenderHooks.drawLightningLine}
 * + {@code SHRenderHooks.renderLightning}.
 * Renders:
 * <ul>
 *   <li>Multi-layer volumetric additive lightning trail ribbons with crisp white inner core</li>
 *   <li>Fractal branching body flicker lightning arcs (Zoom, Zoom Pink, Trajectory, Comics, Anti-Monitor)</li>
 *   <li>Translucent color-tinted speed-blur afterimages (Shazam, Flash Test Suit)</li>
 *   <li>Billboarded trail particles (Zoom Pink floating hearts)</li>
 * </ul>
 */
public final class SpeedsterTrailRenderer {
    private static final int GLOW_LAYERS = 6;
    private static HeroSuitModel blurModel;

    private SpeedsterTrailRenderer() {}

    public static void renderAll(PoseStack poseStack, Vec3 camPos, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Map<Integer, SpeedsterTrailManager.PlayerTrailState> states = SpeedsterTrailManager.getStates();
        if (states.isEmpty()) return;

        // --- Pass 1: Volumetric Additive Lightning Trails & Body Flicker Arcs ---
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        // Collect all lightning segments first so glow and white-core run in TWO sequential Tesselator passes.
        // MC 1.21.1 Tesselator shares a single ByteBufferBuilder; two concurrent begin() calls corrupt both passes!
        List<LineCmd> lineCmds = new ArrayList<>();
        Matrix4f mat = poseStack.last().pose();

        for (Map.Entry<Integer, SpeedsterTrailManager.PlayerTrailState> entry : states.entrySet()) {
            SpeedsterTrailManager.PlayerTrailState state = entry.getValue();
            if (state.isEmpty()) continue;

            Entity ent = mc.level.getEntity(entry.getKey());
            if (!(ent instanceof Player player)) continue;
            boolean isFirstPerson = player == mc.player && mc.options.getCameraType().isFirstPerson();
            float scale = Math.max(0.0625F, player.getBbHeight() / 1.8F);
            float age = player.tickCount + partialTick;
            float yLift = (isFirstPerson ? 0.0F : 0.21F) * scale;
            Vec3 playerPos = new Vec3(
                    Mth.lerp(partialTick, player.xo, player.getX()),
                    Mth.lerp(partialTick, player.yo, player.getY()) + yLift,
                    Mth.lerp(partialTick, player.zo, player.getZ())
            );

            // 1. Continuous zig-zagging lightning strands across trail nodes
            if (!state.nodes.isEmpty()) {
                List<SpeedsterTrailManager.TrailNode> list = new ArrayList<>(state.nodes);
                SpeedsterTrailManager.TrailNode latest = list.get(list.size() - 1);
                SpeedsterTrailManager.TrailNode oldest = list.get(0);
                TrailSpec trail = state.currentTrail != null ? state.currentTrail : latest.trail;
                if (trail != null && trail.lightning != null) {
                    TrailSpec.LightningSpec ls = trail.lightning;
                    int rgb = TrailSpec.resolveColor(ls.color, ls.isRgb, age);
                    float space = player.getBbHeight() / ls.density;
                    float differ = ls.differ * scale;
                    float baseOpacity = ls.opacity;

                    for (int i = 0; i < ls.density; i++) {
                        float yOff = i * space;
                        // Connect latest node straight to live player position (3rd person)
                        if (!isFirstPerson && latest.lightningFactor != null) {
                            Vec3 s = latest.getLightningPos(i).add(0.0, yLift + yOff + latest.getLightningOffsetY(i) * differ, 0.0);
                            Vec3 e = playerPos.add(0.0, yOff + latest.getLightningOffsetY(i) * differ, 0.0);
                            float aStart = Mth.clamp(1.0F - (latest.progress + partialTick) / latest.trail.fade, 0.0F, 1.0F);
                            float aEnd = Mth.clamp(1.0F - ((latest.progress - 1) + partialTick) / latest.trail.fade, 0.0F, 1.0F);
                            lineCmds.add(new LineCmd(s, e, 5.0F, 1.0F, rgb, scale,
                                    Mth.clamp(aStart * baseOpacity, 0.0F, 1.0F),
                                    Mth.clamp(aEnd * baseOpacity, 0.0F, 1.0F)));
                        }

                        // Connect consecutive trail nodes (oldest -> newest)
                        for (int j = 0; j < list.size() - 1; j++) {
                            SpeedsterTrailManager.TrailNode prev = list.get(j);
                            SpeedsterTrailManager.TrailNode next = list.get(j + 1);
                            if (prev.lightningFactor == null || next.lightningFactor == null) continue;
                            Vec3 s = prev.getLightningPos(i).add(0.0, yLift + yOff + prev.getLightningOffsetY(i) * differ, 0.0);
                            Vec3 e = next.getLightningPos(i).add(0.0, yLift + yOff + next.getLightningOffsetY(i) * differ, 0.0);
                            float aStart = Mth.clamp(1.0F - (prev.progress + partialTick) / prev.trail.fade, 0.0F, 1.0F);
                            float aEnd = Mth.clamp(1.0F - (next.progress + partialTick) / next.trail.fade, 0.0F, 1.0F);
                            if (aStart <= 0.005F && aEnd <= 0.005F) continue;
                            int segRgb = ls.isRgb ? TrailSpec.resolveColor(ls.color, true, age + j * 1.4F) : rgb;
                            lineCmds.add(new LineCmd(s, e, 5.0F, 1.0F, segRgb, scale,
                                    Mth.clamp(aStart * baseOpacity, 0.0F, 1.0F),
                                    Mth.clamp(aEnd * baseOpacity, 0.0F, 1.0F)));
                        }
                    }
                }
            }

            // 2. Fractal body flicker lightning arcs (Zoom, Zoom Pink, Trajectory, Comics, Anti-Monitor)
            if (!isFirstPerson && !state.flickerArcs.isEmpty()) {
                Vec3 bodyBase = new Vec3(
                        Mth.lerp(partialTick, player.xo, player.getX()),
                        Mth.lerp(partialTick, player.yo, player.getY()),
                        Mth.lerp(partialTick, player.zo, player.getZ())
                );
                for (SpeedsterTrailManager.FlickerArc arc : state.flickerArcs) {
                    float alpha = Math.max(0.0F, (1.0F - (arc.progress + partialTick) / 4.0F) * arc.opacity);
                    if (alpha <= 0.01F) continue;
                    Vec3 origin = bodyBase.add(arc.offX, arc.offY, arc.offZ);
                    collectBranchRecursive(lineCmds, origin, new Quaternionf(), arc.root, alpha, age);
                }
            }
        }

        if (!lineCmds.isEmpty()) {
            Tesselator tesselator = Tesselator.getInstance();

            // Sequential Pass 1A: 6-layer additive outer glow (depthMask false)
            RenderSystem.depthMask(false);
            BufferBuilder glowBuf = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            boolean hasGlow = false;
            for (LineCmd cmd : lineCmds) {
                hasGlow |= drawGlowLayers(glowBuf, mat, cmd);
            }
            if (hasGlow) {
                BufferUploader.drawWithShader(glowBuf.buildOrThrow());
            } else {
                MeshData mesh = glowBuf.build();
                if (mesh != null) mesh.close();
            }

            // Sequential Pass 1B: Crisp white inner core (depthMask true)
            RenderSystem.depthMask(true);
            BufferBuilder coreBuf = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            boolean hasCore = false;
            for (LineCmd cmd : lineCmds) {
                hasCore |= drawCoreLayer(coreBuf, mat, cmd);
            }
            if (hasCore) {
                BufferUploader.drawWithShader(coreBuf.buildOrThrow());
            } else {
                MeshData mesh = coreBuf.build();
                if (mesh != null) mesh.close();
            }
        }

        // --- Pass 2: Billboarded Trail Particles (e.g. Zoom Pink hearts) ---
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        renderTrailParticles(mc, poseStack, camPos, states, partialTick);

        // --- Pass 3: Translucent Color-Tinted Blur Afterimages (Shazam, Flash Test Suit) ---
        renderBlurAfterimages(mc, poseStack, camPos, states, partialTick);

        // Restore GL / RenderSystem state
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private record LineCmd(Vec3 start, Vec3 end, float lineWidth, float innerLineWidth,
                           int rgb, float scale, float alphaStart, float alphaEnd) {}

    private static void collectBranchRecursive(List<LineCmd> out,
                                               Vec3 origin, Quaternionf parentRot,
                                               SpeedsterTrailManager.LightningBranch branch,
                                               float opacity, float age) {
        Quaternionf rot = new Quaternionf(parentRot);
        if (branch.rotZ != 0.0F) rot.rotateZ((float) Math.toRadians(branch.rotZ));
        if (branch.rotY != 0.0F) rot.rotateY((float) Math.toRadians(branch.rotY));
        if (branch.rotX != 0.0F) rot.rotateX((float) Math.toRadians(branch.rotX));

        Vector3f dir = new Vector3f(0.0F, branch.length, 0.0F).rotate(rot);
        Vec3 end = origin.add(dir.x, dir.y, dir.z);
        int rgb = TrailSpec.resolveColor(branch.color, branch.isRgb, age);
        out.add(new LineCmd(origin, end, 5.0F, 1.0F, rgb, branch.scale, opacity, opacity));

        for (SpeedsterTrailManager.LightningBranch child : branch.children) {
            collectBranchRecursive(out, end, rot, child, opacity, age);
        }
    }

    /**
     * Exact 1:1 geometric port of 1.7.10 {@code SHRenderHooks.drawLightningLine} glow layers (6 expanding box prisms).
     */
    private static boolean drawGlowLayers(BufferBuilder glowBuf, Matrix4f mat, LineCmd cmd) {
        Vec3 diff = cmd.end.subtract(cmd.start);
        float length = (float) diff.length();
        if (length < 1e-4F) return false;

        Vec3 dir = diff.scale(1.0 / length);
        Vec3 ref = Math.abs(dir.y) < 0.99 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
        Vec3 right = dir.cross(ref).normalize();
        Vec3 up = right.cross(dir).normalize();

        float cr = ((cmd.rgb >> 16) & 0xFF) / 255.0F;
        float cg = ((cmd.rgb >> 8) & 0xFF) / 255.0F;
        float cb = (cmd.rgb & 0xFF) / 255.0F;

        for (int layer = 0; layer < GLOW_LAYERS; layer++) {
            float size = (float) ((cmd.innerLineWidth * 0.6 + cmd.lineWidth * layer * layer * (0.125 / GLOW_LAYERS)) * cmd.scale);
            float w = size / 48.0F;
            float a0 = Mth.clamp(cmd.alphaStart * 0.5F / GLOW_LAYERS, 0.0F, 1.0F);
            float a1 = Mth.clamp(cmd.alphaEnd * 0.5F / GLOW_LAYERS, 0.0F, 1.0F);
            emitPrism(glowBuf, mat, cmd.start, cmd.end, right, up, w, cr, cg, cb, a0, a1);
        }
        return true;
    }

    /**
     * Crisp pure-white inner core prism matching 1.7.10 {@code SHRenderHooks.drawLightningLine}.
     */
    private static boolean drawCoreLayer(BufferBuilder coreBuf, Matrix4f mat, LineCmd cmd) {
        float c0 = Mth.clamp(cmd.alphaStart - 0.2F, 0.0F, 1.0F);
        float c1 = Mth.clamp(cmd.alphaEnd - 0.2F, 0.0F, 1.0F);
        if (c0 <= 0.005F && c1 <= 0.005F) return false;

        Vec3 diff = cmd.end.subtract(cmd.start);
        float length = (float) diff.length();
        if (length < 1e-4F) return false;

        Vec3 dir = diff.scale(1.0 / length);
        Vec3 ref = Math.abs(dir.y) < 0.99 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
        Vec3 right = dir.cross(ref).normalize();
        Vec3 up = right.cross(dir).normalize();

        float coreW = (cmd.innerLineWidth * 0.6F * cmd.scale) / 48.0F;
        emitPrism(coreBuf, mat, cmd.start, cmd.end, right, up, coreW, 1.0F, 1.0F, 1.0F, c0, c1);
        return true;
    }

    private static void emitPrism(BufferBuilder buf, Matrix4f mat, Vec3 s, Vec3 e,
                                  Vec3 right, Vec3 up, float w,
                                  float r, float g, float b, float a0, float a1) {
        float rx = (float) (right.x * w), ry = (float) (right.y * w), rz = (float) (right.z * w);
        float ux = (float) (up.x * w), uy = (float) (up.y * w), uz = (float) (up.z * w);

        float s0x = (float) s.x + rx + ux, s0y = (float) s.y + ry + uy, s0z = (float) s.z + rz + uz;
        float s1x = (float) s.x - rx + ux, s1y = (float) s.y - ry + uy, s1z = (float) s.z - rz + uz;
        float s2x = (float) s.x - rx - ux, s2y = (float) s.y - ry - uy, s2z = (float) s.z - rz - uz;
        float s3x = (float) s.x + rx - ux, s3y = (float) s.y + ry - uy, s3z = (float) s.z + rz - uz;

        float e0x = (float) e.x + rx + ux, e0y = (float) e.y + ry + uy, e0z = (float) e.z + rz + uz;
        float e1x = (float) e.x - rx + ux, e1y = (float) e.y - ry + uy, e1z = (float) e.z - rz + uz;
        float e2x = (float) e.x - rx - ux, e2y = (float) e.y - ry - uy, e2z = (float) e.z - rz - uz;
        float e3x = (float) e.x + rx - ux, e3y = (float) e.y + ry - uy, e3z = (float) e.z + rz - uz;

        // 4 longitudinal faces
        buf.addVertex(mat, s0x, s0y, s0z).setColor(r, g, b, a0);
        buf.addVertex(mat, s1x, s1y, s1z).setColor(r, g, b, a0);
        buf.addVertex(mat, e1x, e1y, e1z).setColor(r, g, b, a1);
        buf.addVertex(mat, e0x, e0y, e0z).setColor(r, g, b, a1);

        buf.addVertex(mat, s1x, s1y, s1z).setColor(r, g, b, a0);
        buf.addVertex(mat, s2x, s2y, s2z).setColor(r, g, b, a0);
        buf.addVertex(mat, e2x, e2y, e2z).setColor(r, g, b, a1);
        buf.addVertex(mat, e1x, e1y, e1z).setColor(r, g, b, a1);

        buf.addVertex(mat, s2x, s2y, s2z).setColor(r, g, b, a0);
        buf.addVertex(mat, s3x, s3y, s3z).setColor(r, g, b, a0);
        buf.addVertex(mat, e3x, e3y, e3z).setColor(r, g, b, a1);
        buf.addVertex(mat, e2x, e2y, e2z).setColor(r, g, b, a1);

        buf.addVertex(mat, s3x, s3y, s3z).setColor(r, g, b, a0);
        buf.addVertex(mat, s0x, s0y, s0z).setColor(r, g, b, a0);
        buf.addVertex(mat, e0x, e0y, e0z).setColor(r, g, b, a1);
        buf.addVertex(mat, e3x, e3y, e3z).setColor(r, g, b, a1);
    }

    private static void renderTrailParticles(Minecraft mc, PoseStack poseStack, Vec3 camPos,
                                             Map<Integer, SpeedsterTrailManager.PlayerTrailState> states,
                                             float partialTick) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        for (Map.Entry<Integer, SpeedsterTrailManager.PlayerTrailState> entry : states.entrySet()) {
            SpeedsterTrailManager.PlayerTrailState state = entry.getValue();
            if (state.nodes.isEmpty()) continue;
            TrailSpec trail = state.currentTrail;
            if (trail == null || trail.particles == null || trail.particles.texture == null) continue;

            TrailSpec.ParticleSpec ps = trail.particles;
            RenderSystem.setShaderTexture(0, ps.texture);
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            boolean any = false;

            for (SpeedsterTrailManager.TrailNode node : state.nodes) {
                if (node.particleFactor == null) continue;
                float scale = node.height / 1.8F;
                float size = ps.scale * scale * 2.0F;
                float space = node.height / ps.density;
                int maxFade = Math.max(node.trail.fade, ps.fade);
                float alpha = Mth.clamp((1.0F - (node.progress + partialTick) / maxFade) * ps.opacity, 0.0F, 1.0F);
                if (alpha <= 0.01F) continue;

                for (int i = 0; i < ps.density; i++) {
                    Vec3 p = node.getParticlePos(i, partialTick).add(0.0, i * space + node.height * 0.5, 0.0);
                    Vec3 toCam = camPos.subtract(p).normalize();
                    Vec3 right = toCam.cross(new Vec3(0, 1, 0));
                    if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0);
                    else right = right.normalize();
                    Vec3 up = right.cross(toCam).normalize();
                    Vec3 rx = right.scale(size), ry = up.scale(size);
                    Matrix4f mat = poseStack.last().pose();

                    buf.addVertex(mat, (float) (p.x - rx.x - ry.x), (float) (p.y - rx.y - ry.y), (float) (p.z - rx.z - ry.z)).setUv(0, 1).setColor(1, 1, 1, alpha);
                    buf.addVertex(mat, (float) (p.x + rx.x - ry.x), (float) (p.y + rx.y - ry.y), (float) (p.z + rx.z - ry.z)).setUv(1, 1).setColor(1, 1, 1, alpha);
                    buf.addVertex(mat, (float) (p.x + rx.x + ry.x), (float) (p.y + rx.y + ry.y), (float) (p.z + rx.z + ry.z)).setUv(1, 0).setColor(1, 1, 1, alpha);
                    buf.addVertex(mat, (float) (p.x - rx.x + ry.x), (float) (p.y - rx.y + ry.y), (float) (p.z - rx.z + ry.z)).setUv(0, 0).setColor(1, 1, 1, alpha);
                    any = true;
                }
            }

            if (any) {
                MeshData mesh = buf.build();
                if (mesh != null) BufferUploader.drawWithShader(mesh);
            } else {
                MeshData mesh = buf.build();
                if (mesh != null) mesh.close();
            }
        }
    }

    private static final int[] BLUR_SLOT_ORDER = {2, 3, 1, 0};
    private static final EquipmentSlot[] EQUIP_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final boolean[][] DEFAULT_SHOW = {
            {true, true, false, false, false, false, false},  // HELMET
            {false, false, true, true, true, false, false},   // CHESTPLATE
            {false, false, true, false, false, true, true},   // LEGGINGS
            {false, false, false, false, false, true, true}   // BOOTS
    };

    private static void renderBlurAfterimages(Minecraft mc, PoseStack poseStack, Vec3 camPos,
                                              Map<Integer, SpeedsterTrailManager.PlayerTrailState> states,
                                              float partialTick) {
        if (mc.level == null) return;
        if (blurModel == null) {
            blurModel = new HeroSuitModel(0.18F, 0.55F);
        }
        var bufferSource = mc.renderBuffers().bufferSource();
        boolean drewAny = false;

        for (Map.Entry<Integer, SpeedsterTrailManager.PlayerTrailState> entry : states.entrySet()) {
            SpeedsterTrailManager.PlayerTrailState state = entry.getValue();
            if (state.nodes.isEmpty() || state.currentIter == null) continue;
            TrailSpec trail = state.currentTrail;
            if (trail == null || trail.blur == null) continue;

            Entity ent = mc.level.getEntity(entry.getKey());
            if (!(ent instanceof Player player)) continue;

            HeroIteration iter = state.currentIter;
            HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);

            net.minecraft.client.renderer.entity.EntityRenderer<?> er = mc.getEntityRenderDispatcher().getRenderer(player);
            if (er instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer pr) {
                blurModel.copyFrom(pr.getModel());
            }

            ResourceLocation[] slotTextures = new ResourceLocation[4];
            boolean anyTex = false;
            for (int slotIdx : BLUR_SLOT_ORDER) {
                if (player.getItemBySlot(EQUIP_SLOTS[slotIdx]).isEmpty()) continue;
                ResourceLocation tex = spec != null ? spec.resolveBaseTexture(player, slotIdx)
                        : HeroTextureResolver.resolveArmorTexture(iter, EQUIP_SLOTS[slotIdx]);
                slotTextures[slotIdx] = tex;
                if (tex != null) anyTex = true;
            }
            if (!anyTex) continue;

            int rgb = trail.blur.color;
            for (SpeedsterTrailManager.TrailNode node : state.nodes) {
                float alpha = Math.max(0.0F, (1.0F - (node.progress + partialTick) / node.trail.fade) * trail.blur.opacity);
                if (alpha <= 0.02F) continue;
                int argb = ((int) (alpha * 255.0F) << 24) | (rgb & 0xFFFFFF);

                poseStack.pushPose();
                poseStack.translate(node.pos.x, node.pos.y, node.pos.z);
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - node.yBodyRot));
                poseStack.scale(-0.9375F, -0.9375F, 0.9375F);
                poseStack.translate(0.0F, -1.501F, 0.0F);
                for (int slotIdx : BLUR_SLOT_ORDER) {
                    ResourceLocation tex = slotTextures[slotIdx];
                    if (tex == null) continue;
                    boolean[] vis = spec != null ? spec.showModel[slotIdx] : DEFAULT_SHOW[slotIdx];
                    blurModel.applyVisibility(vis);
                    VertexConsumer vc = bufferSource.getBuffer(net.minecraft.client.renderer.RenderType.entityTranslucent(tex));
                    blurModel.renderToBuffer(poseStack, vc, 0xF000F0,
                            net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, argb);
                    drewAny = true;
                }
                poseStack.popPose();
            }
        }
        if (drewAny) {
            bufferSource.endBatch();
        }
    }
}
