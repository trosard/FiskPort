package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.client.animation.FskModelRunner;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.render.hero.JSRendererProxies;
import com.fiskmods.heroes.client.render.model.TabulaModel;
import com.fiskmods.heroes.client.render.model.TabulaModelRegistry;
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
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.item.weapon.ItemColdGun;
import com.fiskmods.heroes.common.item.weapon.ItemFiskTagWeapon;
import com.fiskmods.heroes.common.item.weapon.ItemLaserGun;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Renders glowing world-space 3D superpower beams (1st & 3rd person), jagged lightning arcs,
 * energy manipulation discharges, cold gun cryo beams, geodesic forcefields, articulated
 * tentacles (Tabula models when present), Spider-Man web ropes, camera shake, scope zoom,
 * and client-side ambient particles / night vision during world & viewport events.
 */
public class HeroWorldEffectsRenderer {
    public enum BeamAspect {
        LASER, LINE, LIGHTNING, RING
    }

    private static final Map<String, BeamAspect> BEAM_ASPECT_CACHE = new ConcurrentHashMap<>();

    // Fallback 6 shoulder-pod offsets from iron_man_mk85.js converted to blocks (1px = 1/16 block)
    private static final float[][] MK85_POD_OFFSETS = {
            { 6.75F / 16.0F, 10.0F / 16.0F, 3.0F / 16.0F},
            {10.00F / 16.0F,  0.5F / 16.0F, 3.0F / 16.0F},
            { 6.50F / 16.0F, -4.5F / 16.0F, 3.0F / 16.0F},
            {-6.75F / 16.0F, 10.0F / 16.0F, 3.0F / 16.0F},
            {-10.0F / 16.0F,  0.5F / 16.0F, 3.0F / 16.0F},
            {-6.50F / 16.0F, -4.5F / 16.0F, 3.0F / 16.0F}
    };

    private static final float[][] DEFAULT_TENTACLE_OFFSETS = {
            { 0.125F, -0.28F, -0.125F,  0.80F,  0.60F, -0.60F},
            {-0.125F, -0.28F, -0.125F, -0.80F,  0.60F, -0.60F},
            { 0.125F, -0.46F, -0.125F,  0.80F, -0.45F, -0.60F},
            {-0.125F, -0.46F, -0.125F, -0.80F, -0.45F, -0.60F}
    };

    private boolean appliedNightVision = false;

    public static void clearBeamAspectCache() {
        BEAM_ASPECT_CACHE.clear();
    }

    @SubscribeEvent
    public void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.isPaused()) return;
        HeroIteration iter = HeroTracker.iter(mc.player);
        if (iter == null) return;
        float pt = (float) event.getPartialTick();
        JSEntity.setRenderPartialTick(pt);
        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
        float shake = spec != null ? spec.resolveCameraShake(mc.player) : 0.0F;
        HeroEntityData data = mc.player.getData(ModAttachments.HERO_DATA);
        float beamTimer = data.getInterpolatedFloat("fiskheroes:beam_shooting_timer", pt);
        if (beamTimer > 0.05F) {
            shake = Math.max(shake, beamTimer * 0.22F);
        }
        if (shake > 0.001F) {
            float t = mc.player.tickCount + pt;
            float clamped = Math.min(shake, 1.5F);
            event.setYaw(event.getYaw() + Mth.sin(t * 2.9F) * clamped * 1.4F);
            event.setPitch(event.getPitch() + Mth.cos(t * 3.4F) * clamped * 1.1F);
            event.setRoll(event.getRoll() + Mth.sin(t * 2.2F) * clamped * 0.8F);
        }

        float rollTimer = data.getInterpolatedFloat("fiskheroes:flight_roll_timer", pt);
        int rollDir = data.getByte("fiskheroes:flight_roll_dir");
        if (rollTimer > 0.001F) {
            event.setRoll(event.getRoll() + (rollDir == 0 ? 1 : rollDir) * (1.0F - rollTimer) * 360.0F);
        }
    }

    @SubscribeEvent
    public void onComputeFov(ViewportEvent.ComputeFov event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (ItemLaserGun.isScopingChronos(mc.player)) {
            event.setFOV(event.getFOV() * 0.35D);
        } else if (mc.player.getMainHandItem().getItem() instanceof ItemFiskTagWeapon) {
            HeroEntityData data = mc.player.getData(ModAttachments.HERO_DATA);
            if (data.getBool("fiskheroes:scoping")) {
                com.fiskmods.heroes.common.item.weapon.FiskTagWeaponRegistry.WeaponDef def =
                        ItemFiskTagWeapon.getWeaponDef(mc.player.getMainHandItem());
                if (def != null && def.canScope()) {
                    double zoom = (def.scopeZoom() > 0.05F && def.scopeZoom() < 1.0F) ? def.scopeZoom() : 0.32D;
                    event.setFOV(event.getFOV() * zoom);
                }
            }
        }
    }

    @SubscribeEvent
    public void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            appliedNightVision = false;
            return;
        }
        HeroIteration iter = HeroTracker.iter(mc.player);
        HeroRendererSpec spec = iter != null ? HeroRendererRegistry.INSTANCE.get(iter) : null;

        boolean wantNightVision = spec != null && spec.hasNightVision(mc.player);
        if (wantNightVision) {
            MobEffectInstance current = mc.player.getEffect(MobEffects.NIGHT_VISION);
            if (current == null || (appliedNightVision && current.getDuration() < 240)) {
                mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, false, false, false));
                appliedNightVision = true;
            }
        } else if (appliedNightVision) {
            mc.player.removeEffect(MobEffects.NIGHT_VISION);
            appliedNightVision = false;
        }

        if (mc.isPaused() || spec == null) return;
        HeroEntityData data = mc.player.getData(ModAttachments.HERO_DATA);

        List<JSRendererProxies.JSProperty> particleProps = spec.getPropertiesByType("fiskheroes:particles");
        for (JSRendererProxies.JSProperty prop : particleProps) {
            if (prop.particlesKey == null) continue;
            boolean active = true;
            if (prop.conditionFunc != null) {
                try {
                    active = Boolean.TRUE.equals(prop.conditionFunc.call(null, JSEntity.wrap(mc.player)));
                } catch (Throwable ignored) {
                    active = false;
                }
            }
            if (!active) continue;
            if (mc.level.random.nextFloat() < 0.35F) {
                double px = mc.player.getX() + (mc.level.random.nextDouble() - 0.5) * 0.8;
                double py = mc.player.getY() + 0.3 + mc.level.random.nextDouble() * 1.4;
                double pz = mc.player.getZ() + (mc.level.random.nextDouble() - 0.5) * 0.8;
                if (data.getBool("fiskheroes:flying")) {
                    mc.level.addParticle(ParticleTypes.FLAME, px, mc.player.getY() + 0.1, pz, 0.0, -0.08, 0.0);
                } else if (prop.particlesKey.contains("shadow") || data.getBool("fiskheroes:shadowform")) {
                    mc.level.addParticle(ParticleTypes.LARGE_SMOKE, px, py, pz, 0.0, 0.02, 0.0);
                } else {
                    mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, px, py, pz, 0.0, 0.03, 0.0);
                }
            }
        }
        if (data.getBool("fiskheroes:shadowform") && mc.level.random.nextFloat() < 0.45F) {
            double px = mc.player.getX() + (mc.level.random.nextDouble() - 0.5) * 0.9;
            double py = mc.player.getY() + mc.level.random.nextDouble() * 1.7;
            double pz = mc.player.getZ() + (mc.level.random.nextDouble() - 0.5) * 0.9;
            mc.level.addParticle(ParticleTypes.LARGE_SMOKE, px, py, pz, 0.0, 0.015, 0.0);
        }
    }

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
        if (mc.player == null) return;
        if (HeroTracker.get(mc.player) == null) return;
        // Support both MAIN_HAND and OFF_HAND FSK transforms (fixes left-hand infinity_gauntlet!)
        if (!mc.player.getItemInHand(event.getHand()).isEmpty()) return;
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

        // --- Pass 1: Additive glowing beams, lightning arcs, cones, and sonic rings ---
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
            HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
            boolean isFirstPerson = player == mc.player && mc.options.getCameraType().isFirstPerson();
            float ageInTicks = player.tickCount + partialTick;
            Vec3 eyePos = player.getEyePosition(partialTick);
            Vec3 look = player.getViewVector(partialTick).normalize();
            Vec3 right = look.cross(new Vec3(0, 1, 0));
            if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0);
            else right = right.normalize();
            Vec3 up = right.cross(look).normalize();

            HeroIteration iter = HeroTracker.iter(player);
            HeroRendererSpec spec = iter != null ? HeroRendererRegistry.INSTANCE.get(iter) : null;

            // 0. Cold Gun Cryo Beam (works with or without a hero suit!)
            ItemStack mainHand = player.getMainHandItem();
            ItemStack offHand = player.getOffhandItem();
            boolean holdingMainColdGun = mainHand.is(ModItems.COLD_GUN.get());
            boolean holdingOffColdGun = offHand.is(ModItems.COLD_GUN.get());
            if (holdingMainColdGun || holdingOffColdGun) {
                ItemStack cgStack = holdingMainColdGun ? mainHand : offHand;
                boolean cryoMode = ItemColdGun.getFireMode(cgStack) == ItemColdGun.MODE_CRYO_BEAM;
                boolean firingColdGun = cryoMode && (player.getCooldowns().isOnCooldown(ModItems.COLD_GUN.get())
                        || player.isUsingItem()
                        || data.getBool("fiskheroes:aiming"));
                if (firingColdGun) {
                    double range = 20.0;
                    Vec3 target = raycastEnd(mc, player, eyePos, look, range);
                    int rgb = spec != null ? spec.getBeamColor("fiskheroes:cold_gun", 0x66EEFF) : 0x66EEFF;
                    float sideSign = holdingMainColdGun ? 1.0F : -1.0F;
                    Vec3 origin = isFirstPerson
                            ? eyePos.add(right.scale(sideSign * 0.26)).add(up.scale(-0.18)).add(look.scale(0.55))
                            : eyePos.add(right.scale(sideSign * 0.34)).add(up.scale(-0.28)).add(look.scale(0.50));
                    BeamAspect aspect = resolveBeamAspect(spec, "fiskheroes:cold_gun", BeamAspect.LASER);
                    float pulse = 1.0F + 0.14F * Mth.sin(ageInTicks * 1.4F);
                    drawBeamByAspect(beamBuf, mat, camPos, origin, target, 0.065F * pulse, rgb, 195, aspect, ageInTicks, player.getId() * 17);
                    drawImpactFlare(beamBuf, mat, target, camPos, 0.24F * pulse, rgb, 210);
                    hasBeamVerts = true;
                }
            }

            if (iter == null) continue;
            Hero hero = iter.hero;

            // 1. Charged Beam (with 6 converging golden shoulder-pod beams for MK85!)
            float chargedTimer = data.getInterpolatedFloat("fiskheroes:beam_shooting_timer", partialTick);
            boolean isShootingBeam = data.getFloat("fiskheroes:beam_shooting") > 0.001F || chargedTimer > 0.02F;
            if (isShootingBeam) {
                float strength = Math.max(chargedTimer, 0.35F);
                ModifierEntry cb = hero.getEnabledModifier(player, Modifier.CHARGED_BEAM);
                double range = cb != null ? cb.getFloat("range", 28.0F) : 28.0F;
                Vec3 target = raycastEnd(mc, player, eyePos, look, range);
                int rgb = spec != null ? spec.getBeamColor("fiskheroes:charged_beam", 0xFFC462) : 0xFFC462;
                BeamAspect cbAspect = resolveBeamAspect(spec, "fiskheroes:charged_beam", BeamAspect.LASER);
                float pulse = 1.0F + 0.16F * Mth.sin(ageInTicks * 0.95F);

                String heroName = hero.getName();
                Vec3 origin = isFirstPerson
                        ? eyePos.add(look.scale(0.35)).add(up.scale(-0.22))
                        : eyePos.add(look.scale(0.28)).add(up.scale(-0.35));

                List<HeroRendererSpec.BeamOriginSpecEx> constellationEx = spec != null
                        ? spec.getBeamConstellationEx("fiskheroes:charged_beam")
                        : List.of();
                String cbAnchor = spec != null ? spec.getBeamAnchor("fiskheroes:charged_beam", "body") : "body";
                boolean isBodyAnchor = "body".equalsIgnoreCase(cbAnchor);
                boolean useMk85Fallback = constellationEx.isEmpty()
                        && (heroName.contains("iron_man_mk85") || heroName.contains("mark85"));

                float yawRadCb = (float) Math.toRadians(Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot));
                Vec3 bodyRightCb = new Vec3(-Math.cos(yawRadCb), 0, -Math.sin(yawRadCb));
                Vec3 bodyBackCb = new Vec3(Math.sin(yawRadCb), 0, -Math.cos(yawRadCb));
                Vec3 bodyBaseCb = new Vec3(
                        Mth.lerp(partialTick, player.xo, player.getX()),
                        Mth.lerp(partialTick, player.yo, player.getY()) + 1.25,
                        Mth.lerp(partialTick, player.zo, player.getZ())
                );

                if (useMk85Fallback || (isBodyAnchor && constellationEx.size() > 1)) {
                    Vec3 focus = eyePos.add(look.scale(isFirstPerson ? 0.95 : 1.05)).add(up.scale(isFirstPerson ? -0.14 : -0.22));
                    if (!constellationEx.isEmpty()) {
                        for (HeroRendererSpec.BeamOriginSpecEx pod : constellationEx) {
                            Vec3 podPos;
                            if (isFirstPerson) {
                                double fx = pod.hasFirstPerson() ? pod.fpX() : pod.x() * 0.85;
                                double fy = pod.hasFirstPerson() ? -pod.fpY() : -pod.y() * 0.45 - 0.15;
                                double fz = pod.hasFirstPerson() ? -pod.fpZ() : 0.05;
                                podPos = eyePos.add(right.scale(fx)).add(up.scale(fy)).add(look.scale(fz));
                            } else {
                                podPos = bodyBaseCb.add(bodyRightCb.scale(pod.x())).add(0, -pod.y() * 0.65, 0).add(bodyBackCb.scale(pod.z()));
                            }
                            drawBeamByAspect(beamBuf, mat, camPos, podPos, focus, pod.radius() * pulse * strength, pod.color(), 190, cbAspect, ageInTicks, player.getId());
                        }
                    } else {
                        for (float[] off : MK85_POD_OFFSETS) {
                            Vec3 podPos = isFirstPerson
                                    ? eyePos.add(right.scale(off[0] * 0.85)).add(up.scale(-off[1] * 0.45 - 0.15)).add(look.scale(0.05))
                                    : bodyBaseCb.add(bodyRightCb.scale(off[0])).add(0, -off[1] * 0.65, 0).add(bodyBackCb.scale(off[2]));
                            drawRibbonBeam(beamBuf, mat, camPos, podPos, focus, 0.055F * pulse * strength, rgb, 190);
                            drawRibbonBeam(beamBuf, mat, camPos, podPos, focus, 0.022F * strength, 0xFFFFFF, 255);
                        }
                    }
                    origin = focus;
                } else if (!constellationEx.isEmpty()) {
                    for (HeroRendererSpec.BeamOriginSpecEx b : constellationEx) {
                        String anc = b.anchor() != null ? b.anchor() : cbAnchor;
                        Vec3 bOrigin = resolveBeamOrigin(anc, b, isFirstPerson, eyePos, right, up, look, bodyBaseCb, bodyRightCb, bodyBackCb);
                        drawBeamByAspect(beamBuf, mat, camPos, bOrigin, target, Math.max(0.06F, b.radius() * 1.4F) * pulse * strength, b.color(), 175, cbAspect, ageInTicks, player.getId());
                    }
                    drawImpactFlare(beamBuf, mat, target, camPos, 0.42F * pulse * strength, rgb, 210);
                    hasBeamVerts = true;
                    origin = null;
                }

                if (origin != null) {
                    drawBeamByAspect(beamBuf, mat, camPos, origin, target, 0.18F * pulse * strength, rgb, 165, cbAspect, ageInTicks, player.getId());
                    drawImpactFlare(beamBuf, mat, target, camPos, 0.42F * pulse * strength, rgb, 210);
                    hasBeamVerts = true;
                }
            }

            // 2. Heat Vision
            float hv = data.getBool("fiskheroes:heat_vision")
                    ? Math.max(0.25F, data.getInterpolatedFloat("fiskheroes:heat_vision_timer", partialTick))
                    : data.getInterpolatedFloat("fiskheroes:heat_vision_timer", partialTick);
            if (hv > 0.02F) {
                ModifierEntry hvMod = hero.getEnabledModifier(player, Modifier.HEAT_VISION);
                double range = hvMod != null ? hvMod.getFloat("range", 28.0F) : 28.0F;
                Vec3 target = raycastEnd(mc, player, eyePos, look, range);
                int rgb = spec != null ? spec.getBeamColor("fiskheroes:heat_vision", 0xFF3311) : 0xFF3311;
                BeamAspect hvAspect = resolveBeamAspect(spec, "fiskheroes:heat_vision", BeamAspect.LASER);
                float pulse = 1.0F + 0.12F * Mth.sin(ageInTicks * 1.4F);
                List<HeroRendererSpec.BeamOriginSpecEx> hvConst = spec != null
                        ? spec.getBeamConstellationEx("fiskheroes:heat_vision")
                        : List.of();
                if (!hvConst.isEmpty()) {
                    String hvAnchor = spec.getBeamAnchor("fiskheroes:heat_vision", "head");
                    float yawRadHv = (float) Math.toRadians(Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot));
                    Vec3 bRight = new Vec3(-Math.cos(yawRadHv), 0, -Math.sin(yawRadHv));
                    Vec3 bBack = new Vec3(Math.sin(yawRadHv), 0, -Math.cos(yawRadHv));
                    Vec3 bBase = new Vec3(
                            Mth.lerp(partialTick, player.xo, player.getX()),
                            Mth.lerp(partialTick, player.yo, player.getY()) + 1.25,
                            Mth.lerp(partialTick, player.zo, player.getZ())
                    );
                    for (HeroRendererSpec.BeamOriginSpecEx b : hvConst) {
                        String anc = b.anchor() != null ? b.anchor() : hvAnchor;
                        Vec3 eyeOrigin = resolveBeamOrigin(anc, b, isFirstPerson, eyePos, right, up, look, bBase, bRight, bBack);
                        drawBeamByAspect(beamBuf, mat, camPos, eyeOrigin, target, Math.max(0.032F, b.radius() * 0.9F) * pulse * hv, b.color(), 210, hvAspect, ageInTicks, player.getId());
                    }
                } else {
                    float eyeYOff = isFirstPerson ? -0.08F : -0.02F;
                    for (float side : new float[]{-0.11F, 0.11F}) {
                        Vec3 eyeOrigin = eyePos.add(right.scale(side)).add(up.scale(eyeYOff)).add(look.scale(0.18));
                        drawBeamByAspect(beamBuf, mat, camPos, eyeOrigin, target, 0.042F * pulse * hv, rgb, 210, hvAspect, ageInTicks, player.getId() + (side > 0 ? 1 : 0));
                    }
                }
                drawImpactFlare(beamBuf, mat, target, camPos, 0.25F * hv, rgb, 220);
                hasBeamVerts = true;
            }

            // 3. Energy Projection
            float ep = data.getBool("fiskheroes:energy_projection")
                    ? Math.max(0.25F, data.getInterpolatedFloat("fiskheroes:energy_projection_timer", partialTick))
                    : data.getInterpolatedFloat("fiskheroes:energy_projection_timer", partialTick);
            if (ep > 0.02F) {
                ModifierEntry epMod = hero.getEnabledModifier(player, Modifier.ENERGY_PROJECTION);
                double range = epMod != null ? epMod.getFloat("range", 24.0F) : 24.0F;
                Vec3 target = raycastEnd(mc, player, eyePos, look, range);
                int rgb = spec != null ? spec.getBeamColor("fiskheroes:energy_projection", 0x33D2FF) : 0x33D2FF;
                BeamAspect epAspect = resolveBeamAspect(spec, "fiskheroes:energy_projection", BeamAspect.LASER);
                float pulse = 1.0F + 0.15F * Mth.sin(ageInTicks * 1.2F);
                List<HeroRendererSpec.BeamOriginSpecEx> epConst = spec != null
                        ? spec.getBeamConstellationEx("fiskheroes:energy_projection")
                        : List.of();
                if (!epConst.isEmpty()) {
                    String epAnchor = spec.getBeamAnchor("fiskheroes:energy_projection", "rightArm");
                    float yawRadEp = (float) Math.toRadians(Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot));
                    Vec3 bRight = new Vec3(-Math.cos(yawRadEp), 0, -Math.sin(yawRadEp));
                    Vec3 bBack = new Vec3(Math.sin(yawRadEp), 0, -Math.cos(yawRadEp));
                    Vec3 bBase = new Vec3(
                            Mth.lerp(partialTick, player.xo, player.getX()),
                            Mth.lerp(partialTick, player.yo, player.getY()) + 1.25,
                            Mth.lerp(partialTick, player.zo, player.getZ())
                    );
                    for (HeroRendererSpec.BeamOriginSpecEx b : epConst) {
                        String anc = b.anchor() != null ? b.anchor() : epAnchor;
                        Vec3 bOrigin = resolveBeamOrigin(anc, b, isFirstPerson, eyePos, right, up, look, bBase, bRight, bBack);
                        drawBeamByAspect(beamBuf, mat, camPos, bOrigin, target, Math.max(0.065F, b.radius() * 1.5F) * pulse * ep, b.color(), 185, epAspect, ageInTicks, player.getId());
                    }
                } else {
                    for (float side : new float[]{-0.32F, 0.32F}) {
                        Vec3 hand = eyePos.add(right.scale(side)).add(up.scale(isFirstPerson ? -0.22 : -0.32)).add(look.scale(0.45));
                        drawBeamByAspect(beamBuf, mat, camPos, hand, target, 0.085F * pulse * ep, rgb, 185, epAspect, ageInTicks, player.getId() + (side > 0 ? 3 : 7));
                    }
                }
                drawImpactFlare(beamBuf, mat, target, camPos, 0.30F * ep, rgb, 210);
                hasBeamVerts = true;
            }

            // 3b. Lightning Cast (jagged lightning arc!)
            ModifierEntry lcMod = hero.getEnabledModifier(player, Modifier.LIGHTNING_CAST);
            if (lcMod != null) {
                int maxCd = Math.max(10, lcMod.getInt("cooldownTime", 20));
                int lcCd = data.getCooldown("lightning_cast");
                boolean castActive = lcCd > Math.max(0, maxCd - 8)
                        || data.getBool("fiskheroes:aiming")
                        || data.getBool("fiskheroes:beam_charging");
                if (castActive) {
                    double range = lcMod.getFloat("range", 48.0F);
                    Vec3 target = raycastEnd(mc, player, eyePos, look, range);
                    int rgb = spec != null ? spec.getBeamColor("fiskheroes:lightning_cast", 0x66CCFF) : 0x66CCFF;
                    float arcStrength = lcCd > Math.max(0, maxCd - 8) ? 1.0F : 0.65F;
                    Vec3 origin = eyePos.add(right.scale(isFirstPerson ? 0.25 : 0.32))
                            .add(up.scale(isFirstPerson ? -0.20 : -0.28))
                            .add(look.scale(0.42));
                    drawJaggedLightningBeam(beamBuf, mat, camPos, origin, target, 0.085F * arcStrength, rgb, Math.round(220 * arcStrength), ageInTicks, player.getId() * 31);
                    drawJaggedLightningBeam(beamBuf, mat, camPos, origin, target, 0.045F * arcStrength, rgb, Math.round(140 * arcStrength), ageInTicks, player.getId() * 31 + 13);
                    drawImpactFlare(beamBuf, mat, target, camPos, 0.38F * arcStrength, rgb, Math.round(220 * arcStrength));
                    hasBeamVerts = true;
                }
            }

            // 3c. Energy Manipulation (charging arcs + discharge beam!)
            ModifierEntry emMod = hero.getEnabledModifier(player, Modifier.ENERGY_MANIPULATION);
            if (emMod != null) {
                float eCharge = data.getInterpolatedFloat("fiskheroes:energy_charge", partialTick);
                boolean charging = data.getBool("fiskheroes:energy_charging");
                int rgb = spec != null ? spec.getBeamColor("fiskheroes:energy_manipulation", 0x55DDFF) : 0x55DDFF;
                BeamAspect emAspect = resolveBeamAspect(spec, "fiskheroes:energy_manipulation", BeamAspect.LIGHTNING);
                if (charging || eCharge > 0.05F) {
                    Vec3 leftHand = eyePos.add(right.scale(-0.32)).add(up.scale(isFirstPerson ? -0.22 : -0.32)).add(look.scale(0.45));
                    Vec3 rightHand = eyePos.add(right.scale(0.32)).add(up.scale(isFirstPerson ? -0.22 : -0.32)).add(look.scale(0.45));
                    float intensity = Mth.clamp(eCharge, 0.2F, 1.0F);
                    drawImpactFlare(beamBuf, mat, leftHand, camPos, 0.14F * intensity, rgb, Math.round(190 * intensity));
                    drawImpactFlare(beamBuf, mat, rightHand, camPos, 0.14F * intensity, rgb, Math.round(190 * intensity));
                    if (eCharge > 0.25F) {
                        drawJaggedLightningBeam(beamBuf, mat, camPos, leftHand, rightHand, 0.032F * intensity, rgb, Math.round(180 * intensity), ageInTicks, player.getId() * 7 + 5);
                    }
                    hasBeamVerts = true;
                }
                int rangedCd = data.getCooldown("ranged_attack");
                boolean discharging = (eCharge >= 1.0F && data.getBool("fiskheroes:aiming"))
                        || (rangedCd > 0 && eCharge > 0.1F)
                        || data.getInterpolatedFloat("fiskheroes:beam_shooting_timer", partialTick) > 0.02F;
                if (discharging) {
                    double range = emMod.getFloat("range", 24.0F);
                    Vec3 target = raycastEnd(mc, player, eyePos, look, range);
                    Vec3 origin = eyePos.add(look.scale(0.45)).add(up.scale(isFirstPerson ? -0.18 : -0.28));
                    float pulse = 1.0F + 0.18F * Mth.sin(ageInTicks * 1.5F);
                    drawBeamByAspect(beamBuf, mat, camPos, origin, target, 0.12F * pulse, rgb, 210, emAspect, ageInTicks, player.getId() * 19);
                    drawImpactFlare(beamBuf, mat, target, camPos, 0.36F * pulse, rgb, 225);
                    hasBeamVerts = true;
                }
            }

            // 3d. Energy Blast beam
            ModifierEntry ebMod = hero.getEnabledModifier(player, Modifier.ENERGY_BLAST);
            if (ebMod != null) {
                int ebMaxCd = Math.max(5, ebMod.getInt("cooldownTime", 18));
                int rangedCd = data.getCooldown("ranged_attack");
                boolean ebActive = data.getBool("fiskheroes:aiming")
                        || data.getInterpolatedFloat("fiskheroes:beam_shooting_timer", partialTick) > 0.02F
                        || data.getInterpolatedFloat("fiskheroes:gun_shooting_timer", partialTick) > 0.02F
                        || rangedCd > Math.max(0, ebMaxCd - 6);
                if (ebActive) {
                    double range = ebMod.getFloat("range", 26.0F);
                    Vec3 target = raycastEnd(mc, player, eyePos, look, range);
                    int rgb = spec != null ? spec.getBeamColor("fiskheroes:energy_blast", 0x55DDFF) : 0x55DDFF;
                    BeamAspect ebAspect = resolveBeamAspect(spec, "fiskheroes:energy_blast", BeamAspect.LASER);
                    float pulse = 1.0F + 0.15F * Mth.sin(ageInTicks * 1.3F);
                    Vec3 origin = eyePos.add(right.scale(isFirstPerson ? 0.28 : 0.34))
                            .add(up.scale(isFirstPerson ? -0.20 : -0.28))
                            .add(look.scale(0.45));
                    drawBeamByAspect(beamBuf, mat, camPos, origin, target, 0.095F * pulse, rgb, 200, ebAspect, ageInTicks, player.getId() * 23);
                    drawImpactFlare(beamBuf, mat, target, camPos, 0.28F * pulse, rgb, 220);
                    hasBeamVerts = true;
                }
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

            // 6. Geodesic additive forcefield sphere
            if (spec != null && spec.hasForcefield(player)) {
                float ffOpRaw = spec.resolveForcefieldOpacity(player);
                if (ffOpRaw > 0.004F) {
                    int ffRgb = spec.resolveForcefieldColor(player, 0x88CCFF);
                    float ffOp = Math.min(0.65F, ffOpRaw * 2.2F);
                    int ffAlpha = Math.round(ffOp * 255.0F);
                    JSRendererProxies.JSProperty ffProp = spec.getForcefieldProperty();
                    float offX = ffProp != null ? (float) (ffProp.offsetX / 16.0) : 0.0F;
                    float offY = ffProp != null ? (float) (ffProp.offsetY / 16.0) : 0.0F;
                    float offZ = ffProp != null ? (float) (ffProp.offsetZ / 16.0) : 0.0F;
                    float ffScale = (ffProp != null && Math.abs(ffProp.scale) > 0.01) ? (float) Math.abs(ffProp.scale) : 1.0F;
                    int slices = 14;
                    int stacks = 8;
                    if (ffProp != null && ffProp.shapeKey != null && ffProp.shapeKey.startsWith("sphere:")) {
                        String dims = ffProp.shapeKey.substring("sphere:".length());
                        int xIdx = dims.indexOf('x');
                        try {
                            if (xIdx > 0) {
                                slices = Mth.clamp(Integer.parseInt(dims.substring(0, xIdx)), 6, 36);
                                stacks = Mth.clamp(Integer.parseInt(dims.substring(xIdx + 1)), 4, 24);
                            } else {
                                slices = Mth.clamp(Integer.parseInt(dims), 6, 36);
                            }
                        } catch (NumberFormatException ignored) {}
                    }
                    Vec3 center = new Vec3(
                            Mth.lerp(partialTick, player.xo, player.getX()) + offX,
                            Mth.lerp(partialTick, player.yo, player.getY()) + player.getBbHeight() * 0.55 - offY * 0.5,
                            Mth.lerp(partialTick, player.zo, player.getZ()) + offZ
                    );
                    drawForcefieldSphere(beamBuf, mat, center, 1.32F * ffScale, ffRgb, ffAlpha, ageInTicks, stacks, slices);
                    hasBeamVerts = true;
                }
            }
        }

        if (hasBeamVerts) {
            MeshData mesh = beamBuf.build();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
        } else {
            MeshData mesh = beamBuf.build();
            if (mesh != null) mesh.close();
        }

        // --- Pass 2: Standard alpha blend for Spider-Man 3D Web Ropes & Articulated Tentacles ---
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
                HeroIteration ownerIter = HeroTracker.iter(owner);
                HeroRendererSpec ownerSpec = ownerIter != null ? HeroRendererRegistry.INSTANCE.get(ownerIter) : null;
                int webColor = ownerSpec != null ? ownerSpec.resolveWebColor(owner, 0xF2F5F8) : 0xF2F5F8;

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
                    drawRibbonBeam(webBuf, mat, camPos, prev, cur, 0.022F, webColor, 235);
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

        // Articulated 3D Tentacles (uses Tabula headModel/segmentModel if available, ribbon fallback otherwise)
        BufferBuilder tentBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean hasTentVerts = false;
        MultiBufferSource.BufferSource tblBufSrc = null;
        boolean usedTblBuf = false;

        for (Player player : mc.level.players()) {
            if (!player.isAlive()) continue;
            HeroIteration iter = HeroTracker.iter(player);
            if (iter == null) continue;
            Hero hero = iter.hero;
            if (!hero.hasEnabledModifier(player, Modifier.TENTACLES)) continue;
            HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
            float extend = data.getInterpolatedFloat("fiskheroes:tentacle_extend_timer", partialTick);
            if (extend <= 0.05F) continue;

            HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
            float ageInTicks = player.tickCount + partialTick;
            float yawRad = (float) Math.toRadians(Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot));
            Vec3 bodyRight = new Vec3(-Math.cos(yawRad), 0, -Math.sin(yawRad));
            Vec3 bodyBack = new Vec3(Math.sin(yawRad), 0, -Math.cos(yawRad));
            Vec3 bodyFwd = new Vec3(-Math.sin(yawRad), 0, Math.cos(yawRad));
            Vec3 anchorBase = new Vec3(
                    Mth.lerp(partialTick, player.xo, player.getX()),
                    Mth.lerp(partialTick, player.yo, player.getY()) + 1.35,
                    Mth.lerp(partialTick, player.zo, player.getZ())
            );
            Vec3 look = player.getViewVector(partialTick).normalize();
            int count = DEFAULT_TENTACLE_OFFSETS.length;
            List<JSRendererProxies.JSProperty> tProps = spec != null ? spec.getPropertiesByType("fiskheroes:tentacles") : List.of();
            JSRendererProxies.JSProperty tProp = tProps.isEmpty() ? null : tProps.get(0);
            if (tProp != null && !tProp.tentacles.isEmpty()) {
                count = Math.min(6, tProp.tentacles.size());
            }

            TabulaModel headModel = (tProp != null && tProp.headModelKey != null)
                    ? TabulaModelRegistry.INSTANCE.get(tProp.headModelKey) : null;
            TabulaModel segModel = (tProp != null && tProp.segmentModelKey != null)
                    ? TabulaModelRegistry.INSTANCE.get(tProp.segmentModelKey) : null;
            ResourceLocation tentTex = null;
            if (spec != null && (headModel != null || segModel != null)) {
                if (tProp.texture.baseKey != null) {
                    tentTex = spec.resolveTextureKey(tProp.texture.baseKey, player);
                }
                if (tentTex == null) tentTex = spec.resolveTextureKey("tentacles", player);
                if (tentTex == null) tentTex = spec.resolveTextureKey("tentacle", player);
            }
            boolean useTabula = tentTex != null && (headModel != null || segModel != null);
            if (useTabula && tblBufSrc == null) {
                tblBufSrc = mc.renderBuffers().bufferSource();
            }

            for (int ti = 0; ti < count; ti++) {
                float ox, oy, oz, dx, dy;
                if (tProp != null && ti < tProp.tentacles.size()) {
                    double[] td = tProp.tentacles.get(ti);
                    ox = (float) (td[0] / 16.0);
                    oy = (float) (-td[1] / 16.0);
                    oz = (float) (-td[2] / 16.0);
                    dx = (float) (td[3] / 12.0);
                    dy = (float) (td[4] / 12.0);
                } else {
                    float[] td = DEFAULT_TENTACLE_OFFSETS[ti % DEFAULT_TENTACLE_OFFSETS.length];
                    ox = td[0]; oy = td[1]; oz = td[2]; dx = td[3]; dy = td[4];
                }
                float swayX = Mth.sin(ageInTicks * 0.09F + ti * 1.7F) * 0.22F;
                float swayY = Mth.cos(ageInTicks * 0.11F + ti * 1.3F) * 0.18F;
                Vec3 start = anchorBase.add(bodyRight.scale(ox)).add(0, oy, 0).add(bodyBack.scale(0.18 - oz * 0.5));
                Vec3 ctrl = start.add(bodyRight.scale(dx * 1.45 * extend)).add(0, dy * 1.1 * extend + swayY, 0).add(bodyBack.scale(0.55 * extend));
                Vec3 end = anchorBase.add(bodyRight.scale(dx * 0.95 * extend + swayX))
                        .add(0, dy * 0.45 * extend + swayY, 0)
                        .add(look.scale(1.65 * extend)).add(bodyFwd.scale(0.4 * extend));

                int segs = 10;
                Vec3 prev = start;
                for (int s = 1; s <= segs; s++) {
                    float t = (float) s / segs;
                    float inv = 1.0F - t;
                    Vec3 cur = start.scale(inv * inv).add(ctrl.scale(2.0F * inv * t)).add(end.scale(t * t));
                    if (useTabula) {
                        TabulaModel modelToDraw = (s == segs && headModel != null) ? headModel : segModel;
                        if (modelToDraw != null) {
                            Vec3 dir = cur.subtract(prev);
                            if (dir.lengthSqr() > 1e-6) {
                                Vector3f dirN = new Vector3f((float) dir.x, (float) dir.y, (float) dir.z).normalize();
                                Quaternionf orient = new Quaternionf().rotationTo(new Vector3f(0.0F, 0.0F, -1.0F), dirN);
                                Vec3 mid = prev.add(cur).scale(0.5);
                                poseStack.pushPose();
                                poseStack.translate(mid.x, mid.y, mid.z);
                                poseStack.mulPose(orient);
                                VertexConsumer tvc = tblBufSrc.getBuffer(RenderType.entityCutoutNoCull(tentTex));
                                int light = mc.getEntityRenderDispatcher().getPackedLightCoords(player, partialTick);
                                modelToDraw.render(poseStack, tvc, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
                                poseStack.popPose();
                                usedTblBuf = true;
                            }
                        } else {
                            float width = Mth.lerp(t, 0.068F, 0.036F);
                            drawRibbonBeam(tentBuf, mat, camPos, prev, cur, width, s == segs ? 0xD94520 : 0x3D424A, 250);
                            hasTentVerts = true;
                        }
                    } else {
                        float width = Mth.lerp(t, 0.068F, 0.036F);
                        drawRibbonBeam(tentBuf, mat, camPos, prev, cur, width, s == segs ? 0xD94520 : 0x3D424A, 250);
                        hasTentVerts = true;
                    }
                    prev = cur;
                }
            }
        }
        if (hasTentVerts) {
            MeshData tentMesh = tentBuf.build();
            if (tentMesh != null) {
                BufferUploader.drawWithShader(tentMesh);
            }
        } else {
            MeshData tentMesh = tentBuf.build();
            if (tentMesh != null) tentMesh.close();
        }
        if (usedTblBuf && tblBufSrc != null) {
            tblBufSrc.endBatch();
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();

        // --- Pass 3: Speedster Volumetric Lightning Trails, Flicker Arcs, Blur Afterimages & Heart Particles ---
        SpeedsterTrailRenderer.renderAll(poseStack, camPos, partialTick);

        poseStack.popPose();
    }

    private static BeamAspect resolveBeamAspect(HeroRendererSpec spec, String propName, BeamAspect fallback) {
        if (spec == null || propName == null) return fallback;
        List<JSRendererProxies.JSProperty> props = spec.getPropertiesByType(propName);
        for (int i = props.size() - 1; i >= 0; i--) {
            JSRendererProxies.JSProperty prop = props.get(i);
            if (prop.rendererKey != null && !prop.rendererKey.isEmpty()) {
                BeamAspect a = loadBeamAspect(prop.rendererKey);
                if (a != null) return a;
            }
            if (prop.constellationKey != null && !prop.constellationKey.isEmpty()) {
                BeamAspect a = loadBeamAspect(prop.constellationKey);
                if (a != null) return a;
            }
        }
        return fallback;
    }

    private static BeamAspect loadBeamAspect(String rawKey) {
        if (rawKey == null || rawKey.isEmpty()) return null;
        return BEAM_ASPECT_CACHE.computeIfAbsent(rawKey.toLowerCase(Locale.ROOT), key -> {
            try {
                int colon = key.indexOf(':');
                String domain = colon > 0 ? key.substring(0, colon) : "fiskheroes";
                String p = colon > 0 ? key.substring(colon + 1) : key;
                if (p.endsWith(".json")) p = p.substring(0, p.length() - 5);
                String json = HeroPackResourceIndex.INSTANCE.readString(domain, "models/beams/" + p + ".json");
                if (json == null) json = HeroPackResourceIndex.INSTANCE.readString("fiskheroes", "models/beams/" + p + ".json");
                if (json == null) json = HeroPackResourceIndex.INSTANCE.readString(domain, "renderers/beams/" + p + ".json");
                if (json == null) {
                    if (p.contains("lightning") || p.contains("electro") || p.contains("storm")) {
                        return BeamAspect.LIGHTNING;
                    }
                    return BeamAspect.LASER;
                }
                JsonObject obj = JsonParser.parseString(HeroPackResourceIndex.stripBom(json)).getAsJsonObject();
                if (obj.has("aspects") && obj.get("aspects").isJsonArray()) {
                    JsonArray arr = obj.getAsJsonArray("aspects");
                    for (JsonElement el : arr) {
                        if (!el.isJsonObject()) continue;
                        JsonObject ao = el.getAsJsonObject();
                        if (ao.has("type") && ao.get("type").isJsonPrimitive()) {
                            String t = ao.get("type").getAsString().toUpperCase(Locale.ROOT);
                            if (t.contains("LIGHTNING")) return BeamAspect.LIGHTNING;
                            if (t.contains("LINE")) return BeamAspect.LINE;
                            if (t.contains("RING")) return BeamAspect.RING;
                        }
                    }
                }
                for (String field : new String[]{"aspect", "type", "renderer"}) {
                    if (obj.has(field) && obj.get(field).isJsonPrimitive()) {
                        String t = obj.get(field).getAsString().toUpperCase(Locale.ROOT);
                        if (t.contains("LIGHTNING")) return BeamAspect.LIGHTNING;
                        if (t.contains("LINE")) return BeamAspect.LINE;
                        if (t.contains("RING")) return BeamAspect.RING;
                    }
                }
            } catch (Throwable ignored) {}
            return BeamAspect.LASER;
        });
    }

    private static void drawBeamByAspect(BufferBuilder buf, Matrix4f mat, Vec3 camPos,
                                         Vec3 start, Vec3 end, float halfWidth, int rgb, int alpha,
                                         BeamAspect aspect, float ageInTicks, int seed) {
        if (aspect == BeamAspect.LIGHTNING) {
            drawJaggedLightningBeam(buf, mat, camPos, start, end, halfWidth, rgb, alpha, ageInTicks, seed);
        } else if (aspect == BeamAspect.LINE) {
            drawRibbonBeam(buf, mat, camPos, start, end, halfWidth * 0.55F, rgb, alpha);
            drawRibbonBeam(buf, mat, camPos, start, end, halfWidth * 0.22F, 0xFFFFFF, 255);
        } else {
            drawRibbonBeam(buf, mat, camPos, start, end, halfWidth, rgb, alpha);
            drawRibbonBeam(buf, mat, camPos, start, end, halfWidth * 0.42F, 0xFFF7E0, 255);
        }
    }

    private static void drawJaggedLightningBeam(BufferBuilder buf, Matrix4f mat, Vec3 camPos,
                                                Vec3 start, Vec3 end, float halfWidth, int rgb, int alpha,
                                                float ageInTicks, int seed) {
        Vec3 dir = end.subtract(start);
        double dist = dir.length();
        if (dist < 0.05) return;
        Vec3 dirN = dir.scale(1.0 / dist);
        Vec3 perp1 = dirN.cross(new Vec3(0, 1, 0));
        if (perp1.lengthSqr() < 1e-4) perp1 = dirN.cross(new Vec3(1, 0, 0));
        perp1 = perp1.normalize();
        Vec3 perp2 = dirN.cross(perp1).normalize();

        int segments = Mth.clamp((int) Math.ceil(dist * 1.4), 6, 22);
        int tickBucket = (int) (ageInTicks * 0.75F);
        Vec3 prev = start;
        for (int i = 1; i <= segments; i++) {
            float t = (float) i / segments;
            Vec3 cur = start.lerp(end, t);
            if (i < segments) {
                float env = Mth.sin(t * (float) Math.PI);
                float j1 = hashSigned(seed + i * 73 + tickBucket * 197) * 0.45F * env;
                float j2 = hashSigned(seed + i * 131 + tickBucket * 251) * 0.45F * env;
                cur = cur.add(perp1.scale(j1)).add(perp2.scale(j2));
            }
            drawRibbonBeam(buf, mat, camPos, prev, cur, halfWidth, rgb, alpha);
            drawRibbonBeam(buf, mat, camPos, prev, cur, halfWidth * 0.42F, 0xFFFFFF, Math.min(255, alpha + 35));
            prev = cur;
        }
    }

    private static float hashSigned(int x) {
        x = (x ^ 61) ^ (x >>> 16);
        x += (x << 3);
        x ^= (x >>> 4);
        x *= 0x27d4eb2d;
        x ^= (x >>> 15);
        return ((x & 0xFFFF) / 32767.5F) - 1.0F;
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

    private static Vec3 resolveBeamOrigin(String anchor, HeroRendererSpec.BeamOriginSpecEx b,
                                          boolean isFirstPerson, Vec3 eyePos, Vec3 right, Vec3 up, Vec3 look,
                                          Vec3 bodyBase, Vec3 bodyRight, Vec3 bodyBack) {
        if (isFirstPerson) {
            if (b.hasFirstPerson()) {
                return eyePos.add(right.scale(-b.fpX())).add(up.scale(-b.fpY())).add(look.scale(-b.fpZ()));
            }
            if ("leftArm".equalsIgnoreCase(anchor)) {
                return eyePos.add(right.scale(-0.30 + b.x())).add(up.scale(-0.22 - b.y() * 0.25)).add(look.scale(0.35 - b.z()));
            } else if ("rightArm".equalsIgnoreCase(anchor)) {
                return eyePos.add(right.scale(0.30 + b.x())).add(up.scale(-0.22 - b.y() * 0.25)).add(look.scale(0.35 - b.z()));
            } else if ("body".equalsIgnoreCase(anchor)) {
                return eyePos.add(right.scale(b.x())).add(up.scale(-0.35 - b.y() * 0.25)).add(look.scale(0.28 - b.z()));
            }
            return eyePos.add(right.scale(-b.x())).add(up.scale(-b.y() * 0.35)).add(look.scale(0.20 - b.z()));
        }
        if ("leftArm".equalsIgnoreCase(anchor)) {
            return bodyBase.add(bodyRight.scale(-0.32 - b.x())).add(0, 0.1 - b.y() * 0.45, 0).add(bodyBack.scale(-0.35 + b.z()));
        } else if ("rightArm".equalsIgnoreCase(anchor)) {
            return bodyBase.add(bodyRight.scale(0.32 - b.x())).add(0, 0.1 - b.y() * 0.45, 0).add(bodyBack.scale(-0.35 + b.z()));
        } else if ("head".equalsIgnoreCase(anchor) || "headwear".equalsIgnoreCase(anchor)) {
            return eyePos.add(right.scale(-b.x())).add(up.scale(-b.y())).add(look.scale(-b.z()));
        }
        return bodyBase.add(bodyRight.scale(-b.x())).add(0, -b.y() * 0.65, 0).add(bodyBack.scale(b.z()));
    }

    private static void drawForcefieldSphere(BufferBuilder buf, Matrix4f mat, Vec3 center,
                                             float radius, int rgb, int alpha, float ageInTicks,
                                             int stacks, int slices) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        float pulse = 1.0F + 0.02F * Mth.sin(ageInTicks * 0.25F);
        float rad = radius * pulse;
        for (int i = 0; i < stacks; i++) {
            float lat0 = (float) (-Math.PI * 0.5 + Math.PI * i / stacks);
            float lat1 = (float) (-Math.PI * 0.5 + Math.PI * (i + 1) / stacks);
            float y0 = Mth.sin(lat0) * rad, r0 = Mth.cos(lat0) * rad;
            float y1 = Mth.sin(lat1) * rad, r1 = Mth.cos(lat1) * rad;
            for (int j = 0; j < slices; j++) {
                float lon0 = (float) (2.0 * Math.PI * j / slices);
                float lon1 = (float) (2.0 * Math.PI * (j + 1) / slices);
                float x00 = Mth.cos(lon0) * r0, z00 = Mth.sin(lon0) * r0;
                float x01 = Mth.cos(lon1) * r0, z01 = Mth.sin(lon1) * r0;
                float x11 = Mth.cos(lon1) * r1, z11 = Mth.sin(lon1) * r1;
                float x10 = Mth.cos(lon0) * r1, z10 = Mth.sin(lon0) * r1;
                buf.addVertex(mat, (float) center.x + x00, (float) center.y + y0, (float) center.z + z00).setColor(r, g, b, alpha);
                buf.addVertex(mat, (float) center.x + x01, (float) center.y + y0, (float) center.z + z01).setColor(r, g, b, alpha);
                buf.addVertex(mat, (float) center.x + x11, (float) center.y + y1, (float) center.z + z11).setColor(r, g, b, alpha);
                buf.addVertex(mat, (float) center.x + x10, (float) center.y + y1, (float) center.z + z10).setColor(r, g, b, alpha);
            }
        }
    }
}
