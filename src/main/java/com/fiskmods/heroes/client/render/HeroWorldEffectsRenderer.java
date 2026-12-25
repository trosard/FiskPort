package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.client.animation.FskModelRunner;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.render.trail.SpeedsterTrailRenderer;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.entity.EntityWebRope;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.IntangibilityHelper;
import com.fiskmods.heroes.common.hero.Modifier;
import com.fiskmods.heroes.common.hero.ModifierEntry;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Renders glowing world-space 3D superpower beams (1st & 3rd person) and Spider-Man web ropes
 * during {@link RenderLevelStageEvent.Stage#AFTER_PARTICLES}.
 */
public class HeroWorldEffectsRenderer {
    // Exact 6 shoulder-pod offsets from iron_man_mk85.js converted to blocks (1px = 1/16 block)
    private static final float[][] MK85_POD_OFFSETS = {
            { 6.75F / 16.0F, 10.0F / 16.0F, 3.0F / 16.0F},
            {10.00F / 16.0F,  0.5F / 16.0F, 3.0F / 16.0F},
            { 6.50F / 16.0F, -4.5F / 16.0F, 3.0F / 16.0F},
            {-6.75F / 16.0F, 10.0F / 16.0F, 3.0F / 16.0F},
            {-10.0F / 16.0F,  0.5F / 16.0F, 3.0F / 16.0F},
            {-6.50F / 16.0F, -4.5F / 16.0F, 3.0F / 16.0F}
    };

    @SubscribeEvent
    public void onRenderBlockOverlay(RenderBlockScreenEffectEvent event) {
        if (event.getOverlayType() == RenderBlockScreenEffectEvent.OverlayType.BLOCK
                && IntangibilityHelper.isIntangible(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        if (HeroTracker.get(mc.player) == null) return;
        FskModelRunner.applyFirstPersonTransforms(mc.player, event.getPoseStack(), event.getPartialTick());
    }

    @SubscribeEvent
    public void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Vec3 camPos = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();

        poseStack.pushPose();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);
        Matrix4f mat = poseStack.last().pose();

        // --- Pass 1: Additive glowing beams, cones, and sonic rings ---
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder beamBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean hasBeamVerts = false;

        for (Player player : mc.level.players()) {
            if (!player.isAlive()) continue;
            HeroIteration iter = HeroTracker.iter(player);
            if (iter == null) continue;
            Hero hero = iter.hero;
            HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
            HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);

            boolean isFirstPerson = player == mc.player && mc.options.getCameraType().isFirstPerson();
            float ageInTicks = player.tickCount + partialTick;
            Vec3 eyePos = player.getEyePosition(partialTick);
            Vec3 look = player.getViewVector(partialTick).normalize();
            Vec3 right = look.cross(new Vec3(0, 1, 0));
            if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0);
            else right = right.normalize();
            Vec3 up = right.cross(look).normalize();

            // 1. Charged Beam (with 6 converging golden shoulder-pod beams for MK85!)
            float chargedTimer = data.getInterpolatedFloat("fiskheroes:beam_shooting_timer", partialTick);
            boolean isShootingBeam = data.getFloat("fiskheroes:beam_shooting") > 0.001F || chargedTimer > 0.02F;
            if (isShootingBeam) {
                float strength = Math.max(chargedTimer, 0.35F);
                ModifierEntry cb = hero.getEnabledModifier(player, Modifier.CHARGED_BEAM);
                double range = cb != null ? cb.getFloat("range", 28.0F) : 28.0F;
                Vec3 target = raycastEnd(mc, player, eyePos, look, range);
                int rgb = spec != null ? spec.getBeamColor("fiskheroes:charged_beam", 0xFFC462) : 0xFFC462;
                float pulse = 1.0F + 0.16F * Mth.sin(ageInTicks * 0.95F);

                String heroName = hero.getName();
                boolean isMk85 = heroName.contains("iron_man_mk85");
                Vec3 origin = isFirstPerson
                        ? eyePos.add(look.scale(0.35)).add(up.scale(-0.22))
                        : eyePos.add(look.scale(0.28)).add(up.scale(-0.35));

                if (isMk85) {
                    // 6 converging golden shoulder-pod beams -> central focus -> main beam
                    float yawRad = (float) Math.toRadians(Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot));
                    Vec3 bodyRight = new Vec3(Math.cos(yawRad), 0, Math.sin(yawRad));
                    Vec3 bodyBack = new Vec3(-Math.sin(yawRad), 0, Math.cos(yawRad));
                    Vec3 bodyBase = new Vec3(
                            Mth.lerp(partialTick, player.xo, player.getX()),
                            Mth.lerp(partialTick, player.yo, player.getY()) + 1.25,
                            Mth.lerp(partialTick, player.zo, player.getZ())
                    );
                    Vec3 focus = eyePos.add(look.scale(isFirstPerson ? 0.95 : 1.05)).add(up.scale(isFirstPerson ? -0.14 : -0.22));
                    for (float[] off : MK85_POD_OFFSETS) {
                        Vec3 podPos = isFirstPerson
                                ? eyePos.add(right.scale(off[0] * 0.85)).add(up.scale(off[1] * 0.45 - 0.15)).add(look.scale(0.05))
                                : bodyBase.add(bodyRight.scale(off[0])).add(0, off[1] * 0.65, 0).add(bodyBack.scale(off[2]));
                        drawRibbonBeam(beamBuf, mat, camPos, podPos, focus, 0.055F * pulse * strength, rgb, 190);
                        drawRibbonBeam(beamBuf, mat, camPos, podPos, focus, 0.022F * strength, 0xFFFFFF, 255);
                    }
                    origin = focus;
                }

                // Main outer glow + inner bright core + impact flare
                drawRibbonBeam(beamBuf, mat, camPos, origin, target, 0.18F * pulse * strength, rgb, 165);
                drawRibbonBeam(beamBuf, mat, camPos, origin, target, 0.075F * pulse * strength, 0xFFF7E0, 255);
                drawImpactFlare(beamBuf, mat, target, camPos, 0.42F * pulse * strength, rgb, 210);
                hasBeamVerts = true;
            }

            // 2. Heat Vision (dual eye lasers converging on target)
            float hv = data.getBool("fiskheroes:heat_vision")
                    ? Math.max(0.25F, data.getInterpolatedFloat("fiskheroes:heat_vision_timer", partialTick))
                    : data.getInterpolatedFloat("fiskheroes:heat_vision_timer", partialTick);
            if (hv > 0.02F) {
                ModifierEntry hvMod = hero.getEnabledModifier(player, Modifier.HEAT_VISION);
                double range = hvMod != null ? hvMod.getFloat("range", 28.0F) : 28.0F;
                Vec3 target = raycastEnd(mc, player, eyePos, look, range);
                int rgb = spec != null ? spec.getBeamColor("fiskheroes:heat_vision", 0xFF3311) : 0xFF3311;
                float eyeYOff = isFirstPerson ? -0.08F : -0.02F;
                float pulse = 1.0F + 0.12F * Mth.sin(ageInTicks * 1.4F);
                for (float side : new float[]{-0.11F, 0.11F}) {
                    Vec3 eyeOrigin = eyePos.add(right.scale(side)).add(up.scale(eyeYOff)).add(look.scale(0.18));
                    drawRibbonBeam(beamBuf, mat, camPos, eyeOrigin, target, 0.042F * pulse * hv, rgb, 210);
                    drawRibbonBeam(beamBuf, mat, camPos, eyeOrigin, target, 0.018F * hv, 0xFFF0DD, 255);
                }
                drawImpactFlare(beamBuf, mat, target, camPos, 0.25F * hv, rgb, 220);
                hasBeamVerts = true;
            }

            // 3. Energy Projection (twin hand beams)
            float ep = data.getBool("fiskheroes:energy_projection")
                    ? Math.max(0.25F, data.getInterpolatedFloat("fiskheroes:energy_projection_timer", partialTick))
                    : data.getInterpolatedFloat("fiskheroes:energy_projection_timer", partialTick);
            if (ep > 0.02F) {
                ModifierEntry epMod = hero.getEnabledModifier(player, Modifier.ENERGY_PROJECTION);
                double range = epMod != null ? epMod.getFloat("range", 24.0F) : 24.0F;
                Vec3 target = raycastEnd(mc, player, eyePos, look, range);
                int rgb = spec != null ? spec.getBeamColor("fiskheroes:energy_projection", 0x33D2FF) : 0x33D2FF;
                float pulse = 1.0F + 0.15F * Mth.sin(ageInTicks * 1.2F);
                for (float side : new float[]{-0.32F, 0.32F}) {
                    Vec3 hand = eyePos.add(right.scale(side)).add(up.scale(isFirstPerson ? -0.22 : -0.32)).add(look.scale(0.45));
                    drawRibbonBeam(beamBuf, mat, camPos, hand, target, 0.085F * pulse * ep, rgb, 185);
                    drawRibbonBeam(beamBuf, mat, camPos, hand, target, 0.036F * ep, 0xFFFFFF, 255);
                }
                drawImpactFlare(beamBuf, mat, target, camPos, 0.30F * ep, rgb, 210);
                hasBeamVerts = true;
            }

            // 4. Flame Blast (tapered orange-gold cone)
            if (hero.hasEnabledModifier(player, Modifier.FLAME_BLAST) && data.getBool("fiskheroes:aiming")) {
                ModifierEntry fbMod = hero.getEnabledModifier(player, Modifier.FLAME_BLAST);
                double range = fbMod != null ? Math.min(18.0, fbMod.getFloat("range", 14.0F)) : 14.0F;
                Vec3 target = raycastEnd(mc, player, eyePos, look, range);
                Vec3 origin = eyePos.add(right.scale(0.24)).add(up.scale(-0.2)).add(look.scale(0.45));
                float pulse = 1.0F + 0.2F * Mth.sin(ageInTicks * 1.5F);
                drawTaperedBeam(beamBuf, mat, camPos, origin, target, 0.08F, 0.42F * pulse, 0xFF6611, 160);
                drawTaperedBeam(beamBuf, mat, camPos, origin, target, 0.04F, 0.22F * pulse, 0xFFDD55, 220);
                hasBeamVerts = true;
            }

            // 5. Sonic Waves (5 expanding cyan rings along look direction)
            if (data.getBool("fiskheroes:sonic_waves")) {
                for (int i = 0; i < 5; i++) {
                    float progress = ((ageInTicks * 0.16F) + i * 0.2F) % 1.0F;
                    Vec3 center = eyePos.add(look.scale(0.8 + progress * 12.0));
                    float outerR = 0.22F + progress * 1.05F;
                    float innerR = outerR * 0.82F;
                    int alpha = (int) ((1.0F - progress) * 195.0F);
                    drawSonicRing(beamBuf, mat, center, right, up, innerR, outerR, 0x77DDFF, alpha);
                }
                hasBeamVerts = true;
            }
        }

        if (hasBeamVerts) {
            MeshData mesh = beamBuf.build();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
        } else {
            // Discard empty buffer cleanly
            MeshData mesh = beamBuf.build();
            if (mesh != null) mesh.close();
        }

        // --- Pass 2: Standard alpha blend for Spider-Man 3D Web Ropes ---
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);

        List<EntityWebRope> ropes = mc.level.getEntitiesOfClass(
                EntityWebRope.class,
                mc.player.getBoundingBox().inflate(96.0),
                EntityWebRope::isAlive
        );
        if (!ropes.isEmpty()) {
            BufferBuilder webBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            boolean hasWebVerts = false;
            for (EntityWebRope rope : ropes) {
                Player owner = rope.resolveOwnerPlayer();
                if (owner == null) continue;
                Vec3 end = new Vec3(
                        Mth.lerp(partialTick, rope.xo, rope.getX()),
                        Mth.lerp(partialTick, rope.yo, rope.getY()),
                        Mth.lerp(partialTick, rope.zo, rope.getZ())
                );
                Vec3 start;
                if (owner == mc.player && mc.options.getCameraType().isFirstPerson()) {
                    Vec3 eye = owner.getEyePosition(partialTick);
                    Vec3 look = owner.getViewVector(partialTick).normalize();
                    Vec3 right = look.cross(new Vec3(0, 1, 0));
                    if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0);
                    else right = right.normalize();
                    Vec3 up = right.cross(look).normalize();
                    start = eye.add(right.scale(0.28)).add(up.scale(-0.24)).add(look.scale(0.35));
                } else {
                    float yawRad = (float) Math.toRadians(Mth.rotLerp(partialTick, owner.yBodyRotO, owner.yBodyRot));
                    Vec3 right = new Vec3(-Math.cos(yawRad), 0, -Math.sin(yawRad));
                    start = new Vec3(
                            Mth.lerp(partialTick, owner.xo, owner.getX()),
                            Mth.lerp(partialTick, owner.yo, owner.getY()) + owner.getBbHeight() * 0.62,
                            Mth.lerp(partialTick, owner.zo, owner.getZ())
                    ).add(right.scale(0.34));
                }

                int segments = rope.isAttached() ? 6 : 10;
                float sag = rope.isAttached() ? 0.0F : 0.35F;
                Vec3 prev = start;
                for (int s = 1; s <= segments; s++) {
                    float t = (float) s / segments;
                    Vec3 cur = start.lerp(end, t).add(0, -Math.sin(t * Math.PI) * sag, 0);
                    drawRibbonBeam(webBuf, mat, camPos, prev, cur, 0.022F, 0xF2F5F8, 235);
                    prev = cur;
                }
                hasWebVerts = true;
            }
            if (hasWebVerts) {
                MeshData webMesh = webBuf.build();
                if (webMesh != null) {
                    BufferUploader.drawWithShader(webMesh);
                }
            } else {
                MeshData webMesh = webBuf.build();
                if (webMesh != null) webMesh.close();
            }
        }

        // Restore GL / RenderSystem state
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();

        // --- Pass 3: Speedster Volumetric Lightning Trails, Flicker Arcs, Blur Afterimages & Heart Particles ---
        SpeedsterTrailRenderer.renderAll(poseStack, camPos, partialTick);

        poseStack.popPose();
    }

    private static Vec3 raycastEnd(Minecraft mc, Player player, Vec3 start, Vec3 look, double range) {
        Vec3 end = start.add(look.scale(range));
        if (mc.level == null) return end;
        BlockHitResult bhr = mc.level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return bhr.getType() != HitResult.Type.MISS ? bhr.getLocation() : end;
    }

    private static void drawRibbonBeam(BufferBuilder buf, Matrix4f mat, Vec3 camPos,
                                       Vec3 start, Vec3 end, float halfWidth, int rgb, int alpha) {
        drawTaperedBeam(buf, mat, camPos, start, end, halfWidth, halfWidth, rgb, alpha);
    }

    private static void drawTaperedBeam(BufferBuilder buf, Matrix4f mat, Vec3 camPos,
                                        Vec3 start, Vec3 end, float startR, float endR, int rgb, int alpha) {
        Vec3 dir = end.subtract(start);
        if (dir.lengthSqr() < 1e-6) return;
        Vec3 dirN = dir.normalize();
        Vec3 mid = start.add(end).scale(0.5);
        Vec3 toCam = camPos.subtract(mid);
        Vec3 side1 = dirN.cross(toCam);
        if (side1.lengthSqr() < 1e-6) side1 = dirN.cross(new Vec3(0, 1, 0));
        if (side1.lengthSqr() < 1e-6) side1 = dirN.cross(new Vec3(1, 0, 0));
        side1 = side1.normalize();
        Vec3 side2 = dirN.cross(side1).normalize();

        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;

        // Crossed billboard ribbons so beam stays volumetric from every angle
        emitBeamQuad(buf, mat, start, end, side1.scale(startR), side1.scale(endR), r, g, b, alpha);
        emitBeamQuad(buf, mat, start, end, side2.scale(startR), side2.scale(endR), r, g, b, alpha);
    }

    private static void emitBeamQuad(BufferBuilder buf, Matrix4f mat, Vec3 start, Vec3 end,
                                     Vec3 sOff, Vec3 eOff, int r, int g, int b, int a) {
        buf.addVertex(mat, (float) (start.x - sOff.x), (float) (start.y - sOff.y), (float) (start.z - sOff.z)).setColor(r, g, b, a);
        buf.addVertex(mat, (float) (start.x + sOff.x), (float) (start.y + sOff.y), (float) (start.z + sOff.z)).setColor(r, g, b, a);
        buf.addVertex(mat, (float) (end.x + eOff.x), (float) (end.y + eOff.y), (float) (end.z + eOff.z)).setColor(r, g, b, a);
        buf.addVertex(mat, (float) (end.x - eOff.x), (float) (end.y - eOff.y), (float) (end.z - eOff.z)).setColor(r, g, b, a);
    }

    private static void drawImpactFlare(BufferBuilder buf, Matrix4f mat, Vec3 pos, Vec3 camPos,
                                        float radius, int rgb, int alpha) {
        Vec3 toCam = camPos.subtract(pos).normalize();
        Vec3 right = toCam.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0);
        else right = right.normalize();
        Vec3 up = right.cross(toCam).normalize();

        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        Vec3 rx = right.scale(radius), ry = up.scale(radius);
        buf.addVertex(mat, (float) (pos.x - rx.x - ry.x), (float) (pos.y - rx.y - ry.y), (float) (pos.z - rx.z - ry.z)).setColor(r, g, b, alpha);
        buf.addVertex(mat, (float) (pos.x + rx.x - ry.x), (float) (pos.y + rx.y - ry.y), (float) (pos.z + rx.z - ry.z)).setColor(r, g, b, alpha);
        buf.addVertex(mat, (float) (pos.x + rx.x + ry.x), (float) (pos.y + rx.y + ry.y), (float) (pos.z + rx.z + ry.z)).setColor(r, g, b, alpha);
        buf.addVertex(mat, (float) (pos.x - rx.x + ry.x), (float) (pos.y - rx.y + ry.y), (float) (pos.z - rx.z + ry.z)).setColor(r, g, b, alpha);

        // White hot center core
        Vec3 crx = right.scale(radius * 0.45F), cry = up.scale(radius * 0.45F);
        buf.addVertex(mat, (float) (pos.x - crx.x - cry.x), (float) (pos.y - crx.y - cry.y), (float) (pos.z - crx.z - cry.z)).setColor(255, 255, 255, 255);
        buf.addVertex(mat, (float) (pos.x + crx.x - cry.x), (float) (pos.y + crx.y - cry.y), (float) (pos.z + crx.z - cry.z)).setColor(255, 255, 255, 255);
        buf.addVertex(mat, (float) (pos.x + crx.x + cry.x), (float) (pos.y + crx.y + cry.y), (float) (pos.z + crx.z + cry.z)).setColor(255, 255, 255, 255);
        buf.addVertex(mat, (float) (pos.x - crx.x + cry.x), (float) (pos.y - crx.y + cry.y), (float) (pos.z - crx.z + cry.z)).setColor(255, 255, 255, 255);
    }

    private static void drawSonicRing(BufferBuilder buf, Matrix4f mat, Vec3 center, Vec3 right, Vec3 up,
                                      float innerR, float outerR, int rgb, int alpha) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int segs = 18;
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            Vec3 p0i = center.add(right.scale(c0 * innerR)).add(up.scale(s0 * innerR));
            Vec3 p0o = center.add(right.scale(c0 * outerR)).add(up.scale(s0 * outerR));
            Vec3 p1o = center.add(right.scale(c1 * outerR)).add(up.scale(s1 * outerR));
            Vec3 p1i = center.add(right.scale(c1 * innerR)).add(up.scale(s1 * innerR));
            buf.addVertex(mat, (float) p0i.x, (float) p0i.y, (float) p0i.z).setColor(r, g, b, alpha);
            buf.addVertex(mat, (float) p0o.x, (float) p0o.y, (float) p0o.z).setColor(r, g, b, alpha);
            buf.addVertex(mat, (float) p1o.x, (float) p1o.y, (float) p1o.z).setColor(r, g, b, alpha);
            buf.addVertex(mat, (float) p1i.x, (float) p1i.y, (float) p1i.z).setColor(r, g, b, alpha);
        }
    }
}
