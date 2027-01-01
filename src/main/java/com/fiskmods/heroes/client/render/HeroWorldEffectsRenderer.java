package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.client.animation.FskModelRunner;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.render.hero.JSRendererProxies;
import com.fiskmods.heroes.client.render.model.TabulaModel;
import com.fiskmods.heroes.client.render.model.TabulaModelRegistry;
import com.fiskmods.heroes.client.render.trail.SpeedsterTrailRenderer;
import com.fiskmods.heroes.common.block.ModBlocks;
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
import com.fiskmods.heroes.common.item.weapon.ItemFirearm;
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
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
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
    private static final Map<String, List<ParticleEmitterSpec>> PARTICLE_EMITTER_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Integer> CLOUD_COLOR_CACHE = new ConcurrentHashMap<>();

    private record ParticleEmitterSpec(
            String type,
            String anchor,
            int amount,
            double offX, double offY, double offZ,
            double motX, double motY, double motZ,
            double randOffX, double randOffY, double randOffZ,
            double randMotX, double randMotY, double randMotZ,
            boolean mirror,
            int rgb
    ) {}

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
    private float activeNightVisionFog = 0.0F;
    private float wallInvertTimer = 0.0F;
    private float prevWallInvertTimer = 0.0F;
    private float smoothScopeFov = 0.0F;
    private float lastScopeZoomMult = 1.0F;

    public static void clearBeamAspectCache() {
        BEAM_ASPECT_CACHE.clear();
        PARTICLE_EMITTER_CACHE.clear();
        CLOUD_COLOR_CACHE.clear();
    }

    @SubscribeEvent
    public void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.isPaused()) return;
        float pt = (float) event.getPartialTick();
        JSEntity.setRenderPartialTick(pt);
        HeroEntityData data = mc.player.getData(ModAttachments.HERO_DATA);

        // Gun recoil camera kick (1.7.10 GunEffectManager.rotateCamera)
        float recoil = data.getInterpolatedFloat("fiskheroes:recoil", pt);
        float scopeTimer = data.getInterpolatedFloat("fiskheroes:scope_timer", pt);
        if (mc.options.getCameraType().isFirstPerson() && Math.abs(recoil) > 0.001F) {
            event.setPitch(event.getPitch() - recoil * 1.5F * (1.0F - scopeTimer * 0.4F));
        }

        // Ceiling wall-crawling & upside-down web rappel 180-deg Z-roll inversion (1.7.10 CameraHandler.orient)
        float invert = Mth.lerp(pt, prevWallInvertTimer, wallInvertTimer);
        if (invert != 0.0F) {
            event.setRoll(event.getRoll() + invert * 180.0F);
        }
        float webRappel = data.getInterpolatedFloat("fiskheroes:web_rappel_timer", pt);
        if (webRappel != 0.0F) {
            event.setRoll(event.getRoll() + webRappel * 180.0F);
        }

        HeroIteration iter = HeroTracker.iter(mc.player);
        if (iter == null) return;
        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);

        // Velocity-scaled camera_shake: factor * Math.pow(vel, intensity) (zero shake when stationary!)
        double vel = mc.player.getDeltaMovement().length();
        float shake = 0.0F;
        if (spec != null && vel > 1.0E-4) {
            JSEntity jsPlayer = JSEntity.wrap(mc.player);
            for (JSRendererProxies.JSProperty prop : spec.getPropertiesByType("fiskheroes:camera_shake")) {
                boolean active = true;
                if (prop.conditionFunc != null) {
                    try {
                        active = Boolean.TRUE.equals(prop.conditionFunc.call(null, jsPlayer));
                    } catch (Throwable ignored) {
                        active = false;
                    }
                }
                if (!active || prop.factor <= 0.0) continue;
                double f = prop.factor * Math.pow(vel, Math.max(0.0, prop.intensity));
                if (Double.isFinite(f) && f > 0.0) {
                    shake = Math.max(shake, (float) f);
                }
            }
        }
        float beamTimer = data.getInterpolatedFloat("fiskheroes:beam_shooting_timer", pt);
        if (beamTimer > 0.05F) {
            shake = Math.max(shake, beamTimer * 0.22F);
        }
        if (shake > 0.001F) {
            int ticks = mc.player.tickCount;
            float clamped = Math.min(shake, 1.5F);
            float rx = hashSigned(ticks * 131 + 17);
            float ry = hashSigned(ticks * 257 + 31);
            float rz = hashSigned(ticks * 389 + 53);
            event.setRoll(event.getRoll() + rz * clamped * 0.85F);
            event.setYaw(event.getYaw() + ry * clamped * 1.25F);
            event.setPitch(event.getPitch() + rx * clamped * 1.05F);
        }

        float rollTimer = data.getInterpolatedFloat("fiskheroes:flight_roll_timer", pt);
        int rollDir = data.getByte("fiskheroes:flight_roll_dir");
        if (rollTimer > 0.001F) {
            event.setRoll(event.getRoll() + (rollDir == 0 ? 1 : rollDir) * (1.0F - rollTimer) * 360.0F);
        }
    }

    @SubscribeEvent
    public void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        float f = activeNightVisionFog;
        if (f <= 0.001F) return;
        float r = Math.max(event.getRed(), 0.001F);
        float g = Math.max(event.getGreen(), 0.001F);
        float b = Math.max(event.getBlue(), 0.001F);
        float invMin = Math.min(1.0F / r, Math.min(1.0F / g, 1.0F / b));
        float clampedF = Mth.clamp(f, 0.0F, 1.0F);
        event.setRed(r * (1.0F - clampedF) + r * invMin * clampedF);
        event.setGreen(g * (1.0F - clampedF) + g * invMin * clampedF);
        event.setBlue(b * (1.0F - clampedF) + b * invMin * clampedF);
    }

    /** Safe FOV bounds so extreme movement speeds never reach >= 180 deg and invert the camera. */
    public static final double MIN_SAFE_FOV = 5.0;
    public static final double MAX_SAFE_FOV = 140.0;
    public static final float MAX_SAFE_FOV_MODIFIER = 1.35F;

    public static float clampFovModifier(float modifier) {
        if (!Float.isFinite(modifier)) return 1.0F;
        return Mth.clamp(modifier, 0.1F, MAX_SAFE_FOV_MODIFIER);
    }

    public static double clampSafeFov(double fov) {
        if (!Double.isFinite(fov)) return 70.0;
        return Mth.clamp(fov, MIN_SAFE_FOV, MAX_SAFE_FOV);
    }

    @SubscribeEvent
    public void onComputeFovModifier(ComputeFovModifierEvent event) {
        float mod = event.getNewFovModifier();
        float clamped = clampFovModifier(mod);
        if (clamped != mod) {
            event.setNewFovModifier(clamped);
        }
    }

    @SubscribeEvent
    public void onComputeFov(ViewportEvent.ComputeFov event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null) return;
        float pt = (float) event.getPartialTick();
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        double fov = event.getFOV();

        // 1. Dynamic Speedster FOV (scales with vel / topSpeed up to +0.5)
        double fovMult = 1.0;
        if (data.getBool("fiskheroes:speeding")) {
            double vel = player.getDeltaMovement().length();
            int speedLvl = Math.max(1, data.getByte("fiskheroes:speed"));
            double topSpeed = Math.max(20.0, speedLvl * 50.0) * 50.0 / 60.0 / 60.0;
            fovMult += 0.5 * Math.min(vel / topSpeed, 1.0);
        }

        // 2. Treadmill FOV
        BlockPos pos = player.blockPosition();
        if (mc.level.getBlockState(pos).is(ModBlocks.TREADMILL.get())
                || mc.level.getBlockState(pos.below()).is(ModBlocks.TREADMILL.get())) {
            fovMult += 0.5;
        }

        // 3. Web-Swinging FOV (+0.5 * web_swinging_timer * (1 - web_rappel_timer))
        float webSwing = data.getInterpolatedFloat("fiskheroes:web_swinging_timer", pt);
        float webRappel = data.getInterpolatedFloat("fiskheroes:web_rappel_timer", pt);
        if (webSwing > 0.001F) {
            fovMult += 0.5 * webSwing * (1.0F - webRappel);
        }

        // 4. Compound Bow draw FOV
        if (player.isUsingItem() && player.getUseItem().is(ModItems.COMPOUND_BOW.get())) {
            float draw = Mth.clamp(player.getTicksUsingItem() / 30.0F, 0.0F, 1.0F);
            draw *= draw;
            fovMult *= (1.0F - draw * 0.15F);
        }

        if (Double.isFinite(fovMult) && fovMult > 0.05) {
            fov *= Math.min(fovMult, 1.55);
        }

        // 5. Smooth lerped Scope zoom (Chronos Rifle, Rip's Gun, FiskTag weapons, Firearms)
        ItemStack held = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        ItemStack scopeStack = ItemStack.EMPTY;
        if (!held.isEmpty() && (ItemLaserGun.getScopeZoom(held) > 0.0F || ItemFirearm.isScopingWeapon(held))) {
            scopeStack = held;
        } else if (!off.isEmpty() && (ItemLaserGun.getScopeZoom(off) > 0.0F || ItemFirearm.isScopingWeapon(off))) {
            scopeStack = off;
        }

        boolean isScoping = false;
        float targetZoomMult = 1.0F;
        if (mc.options.getCameraType().isFirstPerson() && !scopeStack.isEmpty()) {
            float scopeTimer = data.getInterpolatedFloat("fiskheroes:scope_timer", pt);
            boolean scopeBool = data.getBool("fiskheroes:scoping");
            if (scopeBool || scopeTimer > 0.01F) {
                float recoil = data.getInterpolatedFloat("fiskheroes:recoil", pt);
                float laserZoom = ItemLaserGun.getScopeZoom(scopeStack);
                if (laserZoom > 0.0F) {
                    float zoom = laserZoom * 0.8F - 0.1F * recoil;
                    targetZoomMult = Mth.clamp(1.0F - 0.9F * zoom, 0.1F, 1.0F);
                    isScoping = true;
                } else if (scopeStack.getItem() instanceof ItemFiskTagWeapon) {
                    com.fiskmods.heroes.common.item.weapon.FiskTagWeaponRegistry.WeaponDef def =
                            ItemFiskTagWeapon.getWeaponDef(scopeStack);
                    if (def != null && def.canScope()) {
                        float raw = (def.scopeZoom() > 0.05F && def.scopeZoom() < 1.0F) ? def.scopeZoom() : 0.32F;
                        targetZoomMult = Mth.clamp(raw + 0.05F * recoil, 0.1F, 1.0F);
                        isScoping = true;
                    }
                } else if (scopeStack.getItem() instanceof ItemFirearm && scopeBool) {
                    targetZoomMult = Mth.clamp(0.72F + 0.04F * recoil, 0.1F, 1.0F);
                    isScoping = true;
                }
            }
        }

        float targetBlend = isScoping ? Math.max(data.getInterpolatedFloat("fiskheroes:scope_timer", pt), data.getBool("fiskheroes:scoping") ? 1.0F : 0.0F) : 0.0F;
        if (isScoping) {
            lastScopeZoomMult = targetZoomMult;
        }
        smoothScopeFov = Mth.lerp(0.28F, smoothScopeFov, targetBlend);
        if (Math.abs(smoothScopeFov - targetBlend) < 0.002F) {
            smoothScopeFov = targetBlend;
        }
        if (smoothScopeFov > 0.001F) {
            fov = Mth.lerp(smoothScopeFov, fov, fov * lastScopeZoomMult);
        }

        event.setFOV(clampSafeFov(fov));
    }

    @SubscribeEvent
    public void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            appliedNightVision = false;
            activeNightVisionFog = 0.0F;
            wallInvertTimer = 0.0F;
            prevWallInvertTimer = 0.0F;
            smoothScopeFov = 0.0F;
            lastScopeZoomMult = 1.0F;
            return;
        }

        // Update smooth ceiling wall-crawl inversion timer (1.7.10 WallCrawling.onUpdate)
        prevWallInvertTimer = wallInvertTimer;
        HeroEntityData localData = mc.player.getData(ModAttachments.HERO_DATA);
        boolean ceilingCrawl = localData.getBool("fiskheroes:wall_crawling")
                && (localData.getBool("fiskheroes:wall_crawling_inverted")
                || isUnderSolidCeiling(mc, mc.player));
        if (ceilingCrawl && wallInvertTimer < 1.0F) {
            wallInvertTimer = Math.min(1.0F, wallInvertTimer + (1.0F / 6.0F));
        } else if (!ceilingCrawl && wallInvertTimer > 0.0F) {
            wallInvertTimer = Math.max(0.0F, wallInvertTimer - (1.0F / 6.0F));
        }

        HeroIteration localIter = HeroTracker.iter(mc.player);
        HeroRendererSpec localSpec = localIter != null ? HeroRendererRegistry.INSTANCE.get(localIter) : null;

        // Enforce night_vision firstPersonOnly, underwaterOnly, factor, and fogStrength
        float nvFactor = 0.0F;
        float nvFog = 0.0F;
        if (localSpec != null) {
            JSEntity jsLocal = JSEntity.wrap(mc.player);
            boolean isFirstPerson = mc.options.getCameraType().isFirstPerson();
            boolean underwater = mc.player.isEyeInFluid(FluidTags.WATER);
            for (JSRendererProxies.JSProperty prop : localSpec.getPropertiesByType("fiskheroes:night_vision")) {
                if (prop.firstPersonOnly && !isFirstPerson) continue;
                if (prop.underwaterOnly && !underwater) continue;
                boolean active = true;
                if (prop.conditionFunc != null) {
                    try {
                        Object res = prop.conditionFunc.call(null, jsLocal);
                        active = Boolean.TRUE.equals(res) || (res instanceof Number n && n.doubleValue() > 0.0);
                    } catch (Throwable ignored) {
                        active = false;
                    }
                }
                if (!active) continue;
                float fac = prop.factor > 0.0 ? (float) prop.factor : 1.0F;
                float fog = prop.fogStrength > 0.0 ? (float) prop.fogStrength : 1.0F;
                nvFactor = Math.max(nvFactor, fac);
                nvFog = Math.max(nvFog, fac * fog);
            }
        }
        activeNightVisionFog = Mth.clamp(nvFog, 0.0F, 1.0F);
        if (nvFactor > 0.01F) {
            MobEffectInstance current = mc.player.getEffect(MobEffects.NIGHT_VISION);
            if (current == null || (appliedNightVision && current.getDuration() < 240)) {
                mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, false, false, false));
                appliedNightVision = true;
            }
        } else if (appliedNightVision) {
            mc.player.removeEffect(MobEffects.NIGHT_VISION);
            appliedNightVision = false;
        }

        if (mc.isPaused()) return;

        // RenderProps particles, clouds, telekinesis aura/chains & teleportation breaches for ALL players (local & remote!)
        for (Player player : mc.level.players()) {
            if (!player.isAlive() || player.distanceToSqr(mc.player) > 64.0 * 64.0) continue;
            HeroIteration iter = HeroTracker.iter(player);
            HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
            HeroRendererSpec spec = iter != null ? HeroRendererRegistry.INSTANCE.get(iter) : null;
            boolean isLocalFP = player == mc.player && mc.options.getCameraType().isFirstPerson();

            if (spec != null) {
                JSEntity jsPlayer = JSEntity.wrap(player);
                // 1. JSON-driven PARTICLE_EMITTERs (with themed fallback)
                tickParticleEmitters(mc, player, data, spec, jsPlayer, isLocalFP);
                // 2. particle_cloud (shadow_smoke / breach / custom cloud)
                tickParticleClouds(mc, player, spec, jsPlayer, isLocalFP);
                // 3. telekinesis aura & telekinesis_chain particle chains
                tickTelekinesisClouds(mc, player, data, spec, jsPlayer, isLocalFP);
                // 4. teleportation breach cloud
                tickTeleportationClouds(mc, player, data, spec, jsPlayer);
            }

            if (data.getBool("fiskheroes:shadowform") && mc.level.random.nextFloat() < 0.45F) {
                double px = player.getX() + (mc.level.random.nextDouble() - 0.5) * 0.9;
                double py = player.getY() + mc.level.random.nextDouble() * 1.7;
                double pz = player.getZ() + (mc.level.random.nextDouble() - 0.5) * 0.9;
                mc.level.addParticle(ParticleTypes.LARGE_SMOKE, px, py, pz, 0.0, 0.015, 0.0);
            }
        }
    }

    private static boolean isUnderSolidCeiling(Minecraft mc, Player player) {
        BlockPos above = BlockPos.containing(player.getX(), player.getBoundingBox().maxY + 0.25, player.getZ());
        return !mc.level.getBlockState(above).getCollisionShape(mc.level, above).isEmpty();
    }

    private static void tickParticleEmitters(Minecraft mc, Player player, HeroEntityData data,
                                             HeroRendererSpec spec, JSEntity jsPlayer, boolean isLocalFP) {
        List<JSRendererProxies.JSProperty> particleProps = spec.getPropertiesByType("fiskheroes:particles");
        for (JSRendererProxies.JSProperty prop : particleProps) {
            if (prop.particlesKey == null) continue;
            if (!isPropConditionActive(prop, jsPlayer)) continue;

            List<ParticleEmitterSpec> emitters = loadParticleEmitters(prop.particlesKey);
            if (!emitters.isEmpty()) {
                float yawRad = (float) Math.toRadians(-player.yBodyRot);
                for (ParticleEmitterSpec em : emitters) {
                    ParticleOptions opts = resolveEmitterParticle(em);
                    if (opts == null) continue;
                    int sides = em.mirror ? 2 : 1;
                    for (int s = 0; s < sides; s++) {
                        double sign = (s == 0) ? 1.0 : -1.0;
                        Vec3 localOff = new Vec3(em.offX * sign, em.offY, em.offZ);
                        Vec3 worldPos = player.position().add(0, player.getBbHeight() * 0.5, 0).add(localOff.yRot(yawRad));
                        Vec3 worldMot = new Vec3(em.motX * sign, em.motY, em.motZ).yRot(yawRad);
                        int count = Math.min(em.amount, isLocalFP ? 2 : 4);
                        for (int i = 0; i < count; i++) {
                            double px = worldPos.x + (mc.level.random.nextDouble() * 2.0 - 1.0) * em.randOffX;
                            double py = worldPos.y + (mc.level.random.nextDouble() * 2.0 - 1.0) * em.randOffY;
                            double pz = worldPos.z + (mc.level.random.nextDouble() * 2.0 - 1.0) * em.randOffZ;
                            double mx = worldMot.x + (mc.level.random.nextDouble() * 2.0 - 1.0) * em.randMotX;
                            double my = worldMot.y + (mc.level.random.nextDouble() * 2.0 - 1.0) * em.randMotY;
                            double mz = worldMot.z + (mc.level.random.nextDouble() * 2.0 - 1.0) * em.randMotZ;
                            mc.level.addParticle(opts, px, py, pz, mx, my, mz);
                        }
                    }
                }
            } else if (mc.level.random.nextFloat() < (isLocalFP ? 0.25F : 0.45F)) {
                double px = player.getX() + (mc.level.random.nextDouble() - 0.5) * 0.8;
                double py = player.getY() + 0.3 + mc.level.random.nextDouble() * 1.4;
                double pz = player.getZ() + (mc.level.random.nextDouble() - 0.5) * 0.8;
                String lowerKey = prop.particlesKey.toLowerCase(Locale.ROOT);
                if (data.getBool("fiskheroes:flying")) {
                    mc.level.addParticle(ParticleTypes.FLAME, px, player.getY() + 0.1, pz, 0.0, -0.08, 0.0);
                } else if (lowerKey.contains("shadow") || data.getBool("fiskheroes:shadowform")) {
                    mc.level.addParticle(ParticleTypes.LARGE_SMOKE, px, py, pz, 0.0, 0.02, 0.0);
                } else if (lowerKey.contains("breach") || lowerKey.contains("portal")) {
                    mc.level.addParticle(ParticleTypes.PORTAL, px, py, pz, 0.0, 0.03, 0.0);
                } else if (lowerKey.contains("ice") || lowerKey.contains("cryo") || lowerKey.contains("cold")) {
                    mc.level.addParticle(ParticleTypes.SNOWFLAKE, px, py, pz, 0.0, 0.01, 0.0);
                } else {
                    mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, px, py, pz, 0.0, 0.03, 0.0);
                }
            }
        }
    }

    private static void tickParticleClouds(Minecraft mc, Player player, HeroRendererSpec spec,
                                           JSEntity jsPlayer, boolean isLocalFP) {
        List<JSRendererProxies.JSProperty> cloudProps = spec.getPropertiesByType("fiskheroes:particle_cloud");
        for (JSRendererProxies.JSProperty prop : cloudProps) {
            if (!isPropConditionActive(prop, jsPlayer)) continue;
            String cloudKey = prop.cloudKey != null ? prop.cloudKey.toLowerCase(Locale.ROOT) : "shadow_smoke";
            double spread = isLocalFP ? 1.2 : 0.25;
            double m = isLocalFP ? -0.5 : 0.25;
            int thickness = isLocalFP ? 1 : 4;
            double cx = player.getX();
            double cy = player.getY() + player.getBbHeight() * 0.5;
            double cz = player.getZ();
            Vec3 vel = player.getDeltaMovement();

            int cloudRgb = resolveCloudColor(cloudKey);
            ParticleOptions opt = resolveCloudParticle(cloudKey, cloudRgb);
            for (int i = 0; i < thickness; i++) {
                double px = cx + (mc.level.random.nextDouble() * 2.0 - 1.0) * spread;
                double py = cy + (mc.level.random.nextDouble() * 2.0 - 1.0) * spread;
                double pz = cz + (mc.level.random.nextDouble() * 2.0 - 1.0) * spread;
                mc.level.addParticle(opt, px, py, pz, vel.x * m, vel.y * m, vel.z * m);
            }
        }
    }

    private static void tickTelekinesisClouds(Minecraft mc, Player player, HeroEntityData data,
                                              HeroRendererSpec spec, JSEntity jsPlayer, boolean isLocalFP) {
        if (!data.getBool("fiskheroes:telekinesis")) return;
        int grabId = data.getInt("fiskheroes:grab_id");
        Entity grabbed = grabId >= 0 ? mc.level.getEntity(grabId) : null;

        // Aura around player hands and grabbed entity
        List<JSRendererProxies.JSProperty> tkProps = spec.getPropertiesByType("fiskheroes:telekinesis");
        for (JSRendererProxies.JSProperty prop : tkProps) {
            if (!isPropConditionActive(prop, jsPlayer)) continue;
            String cloudKey = prop.cloudKey != null ? prop.cloudKey.toLowerCase(Locale.ROOT) : "telekinesis_monitor";
            int rgb = resolveCloudColor(cloudKey);
            ParticleOptions opt = resolveCloudParticle(cloudKey, rgb);
            if (grabbed != null && grabbed.isAlive()) {
                double r = Math.max(0.35, grabbed.getBbWidth() * 0.65);
                for (int i = 0; i < 3; i++) {
                    double px = grabbed.getX() + (mc.level.random.nextDouble() * 2.0 - 1.0) * r;
                    double py = grabbed.getY() + mc.level.random.nextDouble() * grabbed.getBbHeight();
                    double pz = grabbed.getZ() + (mc.level.random.nextDouble() * 2.0 - 1.0) * r;
                    mc.level.addParticle(opt, px, py, pz, 0.0, 0.02, 0.0);
                }
            }
            if (!isLocalFP) {
                double px = player.getX() + (mc.level.random.nextDouble() * 2.0 - 1.0) * 0.45;
                double py = player.getY() + player.getBbHeight() * 0.6 + (mc.level.random.nextDouble() - 0.5) * 0.35;
                double pz = player.getZ() + (mc.level.random.nextDouble() * 2.0 - 1.0) * 0.45;
                mc.level.addParticle(opt, px, py, pz, 0.0, 0.015, 0.0);
            }
        }

        // Particle chain between caster anchor and grabbed entity (1.7.10 EntitySHChainFX bezier curve)
        if (grabbed != null && grabbed.isAlive()) {
            List<JSRendererProxies.JSProperty> chainProps = spec.getPropertiesByType("fiskheroes:telekinesis_chain");
            for (JSRendererProxies.JSProperty prop : chainProps) {
                if (!isPropConditionActive(prop, jsPlayer)) continue;
                String cloudKey = prop.cloudKey != null ? prop.cloudKey.toLowerCase(Locale.ROOT) : "shadow_smoke";
                int rgb = resolveCloudColor(cloudKey);
                ParticleOptions opt = resolveCloudParticle(cloudKey, rgb);

                Vec3 look = player.getViewVector(1.0F).normalize();
                Vec3 right = look.cross(new Vec3(0, 1, 0));
                if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0);
                else right = right.normalize();
                Vec3 up = right.cross(look).normalize();

                Vec3 src;
                if (isLocalFP) {
                    src = player.getEyePosition().add(right.scale(0.32)).add(up.scale(-0.22)).add(look.scale(0.55));
                } else {
                    float yawRad = (float) Math.toRadians(-player.yBodyRot);
                    double ox = (-prop.offsetX / 16.0);
                    double oy = (1.35 - prop.offsetY / 16.0);
                    double oz = (-prop.offsetZ / 16.0);
                    if (Math.abs(prop.offsetX) < 1e-4 && Math.abs(prop.offsetY) < 1e-4) {
                        ox = -0.35;
                    }
                    src = player.position().add(new Vec3(ox, 0, oz).yRot(yawRad)).add(0, oy, 0);
                }

                Vec3 dst = grabbed.position().add(0, grabbed.getBbHeight() * 0.5, 0);
                double dist = src.distanceTo(dst);
                Vec3 mid = player.getEyePosition().add(look.scale(Math.max(1.0, dist * 0.65)));

                int steps = Mth.clamp((int) Math.ceil(dist * 2.5), 6, 20);
                for (int i = 0; i <= steps; i++) {
                    float t = (float) i / steps;
                    Vec3 p = quadBez(src, mid, dst, t);
                    mc.level.addParticle(opt,
                            p.x + (mc.level.random.nextDouble() - 0.5) * 0.08,
                            p.y + (mc.level.random.nextDouble() - 0.5) * 0.08,
                            p.z + (mc.level.random.nextDouble() - 0.5) * 0.08,
                            0.0, 0.01, 0.0);
                }
            }
        }
    }

    private static void tickTeleportationClouds(Minecraft mc, Player player, HeroEntityData data,
                                                HeroRendererSpec spec, JSEntity jsPlayer) {
        float tpTimer = data.getFloat("fiskheroes:teleport_timer");
        byte tpDelay = data.getByte("fiskheroes:teleport_delay");
        if (tpTimer <= 0.02F && tpDelay <= 0) return;

        List<JSRendererProxies.JSProperty> tpProps = spec.getPropertiesByType("fiskheroes:teleportation");
        for (JSRendererProxies.JSProperty prop : tpProps) {
            if (!isPropConditionActive(prop, jsPlayer)) continue;
            String cloudKey = prop.cloudKey != null ? prop.cloudKey.toLowerCase(Locale.ROOT) : "breach";
            int rgb = resolveCloudColor(cloudKey);
            ParticleOptions opt = resolveCloudParticle(cloudKey, rgb);
            double r = 0.55 + tpTimer * 0.65;
            double cy = player.getY() + player.getBbHeight() * 0.5;
            for (int i = 0; i < 6; i++) {
                double ang = (player.tickCount * 0.35) + (i * Math.PI * 2.0 / 6.0);
                double px = player.getX() + Math.cos(ang) * r;
                double py = cy + (mc.level.random.nextDouble() - 0.5) * player.getBbHeight();
                double pz = player.getZ() + Math.sin(ang) * r;
                mc.level.addParticle(opt, px, py, pz, Math.cos(ang) * 0.04, 0.02, Math.sin(ang) * 0.04);
            }
        }
    }

    private static boolean isPropConditionActive(JSRendererProxies.JSProperty prop, JSEntity jsPlayer) {
        if (prop.conditionFunc == null) return true;
        try {
            Object res = prop.conditionFunc.call(null, jsPlayer);
            return Boolean.TRUE.equals(res);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static int resolveCloudColor(String rawKey) {
        if (rawKey == null || rawKey.isEmpty()) return 0x33D2FF;
        String key = rawKey.toLowerCase(Locale.ROOT);
        return CLOUD_COLOR_CACHE.computeIfAbsent(key, k -> {
            try {
                int colon = k.indexOf(':');
                String domain = colon > 0 ? k.substring(0, colon) : "fiskheroes";
                String p = colon > 0 ? k.substring(colon + 1) : k;
                if (p.endsWith(".json")) p = p.substring(0, p.length() - 5);
                String json = HeroPackResourceIndex.INSTANCE.readString(domain, "models/clouds/" + p + ".json");
                if (json == null) json = HeroPackResourceIndex.INSTANCE.readString(domain, "renderers/clouds/" + p + ".json");
                if (json != null) {
                    JsonObject obj = JsonParser.parseString(HeroPackResourceIndex.stripBom(json)).getAsJsonObject();
                    if (obj.has("color") && obj.get("color").isJsonPrimitive()) {
                        String hex = obj.get("color").getAsString().trim();
                        if (hex.startsWith("#")) hex = hex.substring(1);
                        else if (hex.startsWith("0x") || hex.startsWith("0X")) hex = hex.substring(2);
                        return Integer.parseInt(hex, 16) & 0xFFFFFF;
                    }
                    if (obj.has("colors") && obj.get("colors").isJsonArray() && obj.getAsJsonArray("colors").size() > 0) {
                        JsonElement first = obj.getAsJsonArray("colors").get(0);
                        if (first.isJsonPrimitive()) {
                            String hex = first.getAsString().trim();
                            if (hex.startsWith("#")) hex = hex.substring(1);
                            else if (hex.startsWith("0x") || hex.startsWith("0X")) hex = hex.substring(2);
                            return Integer.parseInt(hex, 16) & 0xFFFFFF;
                        }
                    }
                }
            } catch (Throwable ignored) {}
            if (k.contains("shadow")) return 0x1A1A22;
            if (k.contains("breach")) return 0x2299FF;
            if (k.contains("monitor")) return 0x44CCFF;
            if (k.contains("antimatter") || k.contains("anti_monitor")) return 0xFF3322;
            return 0x66BBFF;
        });
    }

    private static ParticleOptions resolveCloudParticle(String cloudKey, int rgb) {
        if (cloudKey != null) {
            if (cloudKey.contains("shadow")) {
                return ParticleTypes.LARGE_SMOKE;
            }
            if (cloudKey.contains("breach")) {
                float r = ((rgb >> 16) & 0xFF) / 255.0F;
                float g = ((rgb >> 8) & 0xFF) / 255.0F;
                float b = (rgb & 0xFF) / 255.0F;
                return new DustParticleOptions(new Vector3f(r, g, b), 1.35F);
            }
        }
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        return new DustParticleOptions(new Vector3f(r, g, b), 1.05F);
    }

    private static List<ParticleEmitterSpec> loadParticleEmitters(String rawKey) {
        if (rawKey == null || rawKey.isEmpty()) return Collections.emptyList();
        return PARTICLE_EMITTER_CACHE.computeIfAbsent(rawKey.toLowerCase(Locale.ROOT), key -> {
            try {
                int colon = key.indexOf(':');
                String domain = colon > 0 ? key.substring(0, colon) : "fiskheroes";
                String p = colon > 0 ? key.substring(colon + 1) : key;
                if (p.endsWith(".json")) p = p.substring(0, p.length() - 5);
                String json = HeroPackResourceIndex.INSTANCE.readString(domain, "models/particles/" + p + ".json");
                if (json == null) json = HeroPackResourceIndex.INSTANCE.readString(domain, "models/particles/emitters/" + p + ".json");
                if (json == null) json = HeroPackResourceIndex.INSTANCE.readString("fiskheroes", "models/particles/" + p + ".json");
                if (json == null) return Collections.emptyList();

                JsonObject root = JsonParser.parseString(HeroPackResourceIndex.stripBom(json)).getAsJsonObject();
                if (!root.has("emitters") || !root.get("emitters").isJsonArray()) return Collections.emptyList();
                List<ParticleEmitterSpec> list = new ArrayList<>();
                for (JsonElement el : root.getAsJsonArray("emitters")) {
                    if (!el.isJsonObject()) continue;
                    JsonObject eo = el.getAsJsonObject();
                    String type = eo.has("type") && eo.get("type").isJsonPrimitive()
                            ? eo.get("type").getAsString().toLowerCase(Locale.ROOT) : "spark";
                    String anchor = eo.has("anchor") && eo.get("anchor").isJsonPrimitive()
                            ? eo.get("anchor").getAsString() : "body";
                    int amount = eo.has("amount") && eo.get("amount").isJsonPrimitive()
                            ? Math.max(1, eo.get("amount").getAsInt()) : 1;
                    boolean mirror = eo.has("mirror") && eo.get("mirror").isJsonPrimitive() && eo.get("mirror").getAsBoolean();
                    double[] off = readJsonVec3(eo, "offset");
                    double[] mot = readJsonVec3(eo, "motion");
                    double[] roff = readJsonVec3(eo, "randOffset");
                    double[] rmot = readJsonVec3(eo, "randMotion");
                    int rgb = 0xFFFFFF;
                    if (eo.has("color") && eo.get("color").isJsonPrimitive()) {
                        String hex = eo.get("color").getAsString().trim();
                        if (hex.startsWith("#")) hex = hex.substring(1);
                        else if (hex.startsWith("0x") || hex.startsWith("0X")) hex = hex.substring(2);
                        try {
                            rgb = Integer.parseInt(hex, 16) & 0xFFFFFF;
                        } catch (NumberFormatException ignored) {}
                    }
                    list.add(new ParticleEmitterSpec(type, anchor, amount,
                            off[0] / 16.0, off[1] / 16.0, off[2] / 16.0,
                            mot[0], mot[1], mot[2],
                            roff[0] / 16.0, roff[1] / 16.0, roff[2] / 16.0,
                            rmot[0], rmot[1], rmot[2],
                            mirror, rgb));
                }
                return list;
            } catch (Throwable ignored) {
                return Collections.emptyList();
            }
        });
    }

    private static double[] readJsonVec3(JsonObject obj, String field) {
        double[] out = new double[]{0.0, 0.0, 0.0};
        if (obj.has(field) && obj.get(field).isJsonArray()) {
            JsonArray arr = obj.getAsJsonArray(field);
            for (int i = 0; i < Math.min(3, arr.size()); i++) {
                if (arr.get(i).isJsonPrimitive()) out[i] = arr.get(i).getAsDouble();
            }
        }
        return out;
    }

    private static ParticleOptions resolveEmitterParticle(ParticleEmitterSpec em) {
        String t = em.type;
        if (t.contains("flame") || t.contains("fire")) return ParticleTypes.FLAME;
        if (t.contains("shadow") || t.contains("smoke")) return ParticleTypes.LARGE_SMOKE;
        if (t.contains("cryo") || t.contains("freeze") || t.contains("ice")) return ParticleTypes.SNOWFLAKE;
        if (t.contains("breach") || t.contains("portal")) return ParticleTypes.PORTAL;
        if (t.contains("spark")) return ParticleTypes.ELECTRIC_SPARK;
        if (em.rgb != 0xFFFFFF) {
            return new DustParticleOptions(new Vector3f(
                    ((em.rgb >> 16) & 0xFF) / 255.0F,
                    ((em.rgb >> 8) & 0xFF) / 255.0F,
                    (em.rgb & 0xFF) / 255.0F
            ), 1.0F);
        }
        return ParticleTypes.ELECTRIC_SPARK;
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
        // Support both MAIN_HAND and OFF_HAND FSK transforms, including when holding items!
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
                boolean firingColdGun = cryoMode
                        && player.isUsingItem()
                        && player.getUseItem().is(ModItems.COLD_GUN.get());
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
                boolean castActive = lcCd > Math.max(0, maxCd - 8);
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
                boolean ebActive = data.getInterpolatedFloat("fiskheroes:beam_shooting_timer", partialTick) > 0.02F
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

        // Restore opaque/cutout 3D state before rendering real Tabula Tentacle models (exact 1.7.10 EffectTentacles port)
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();

        renderArticulatedTentacles(mc, poseStack, mat, camPos, partialTick);

        // --- Pass 3: Speedster Volumetric Lightning Trails, Flicker Arcs, Blur Afterimages & Heart Particles ---
        SpeedsterTrailRenderer.renderAll(poseStack, camPos, partialTick);

        poseStack.popPose();
    }

    private static void renderArticulatedTentacles(Minecraft mc, PoseStack poseStack, Matrix4f mat, Vec3 camPos, float partialTick) {
        MultiBufferSource.BufferSource tblBufSrc = mc.renderBuffers().bufferSource();
        boolean usedTblBuf = false;
        BufferBuilder fallbackBuf = null;
        boolean hasFallbackVerts = false;

        for (Player player : mc.level.players()) {
            if (!player.isAlive()) continue;
            HeroIteration iter = HeroTracker.iter(player);
            if (iter == null) continue;
            Hero hero = iter.hero;
            if (!hero.hasEnabledModifier(player, Modifier.TENTACLES)) continue;
            HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
            Object rawList = data.getRaw("fiskheroes:tentacles");
            if (!(rawList instanceof com.fiskmods.heroes.pack.accessor.JSDataManager.JSTagList idList) || idList.isEmpty()) continue;

            float rawExtend = data.getInterpolatedFloat("fiskheroes:tentacle_extend_timer", partialTick);
            float timer = (float) Math.sin(Mth.clamp(rawExtend, 0.0F, 1.0F) * (Math.PI * 0.5));
            if (timer <= 0.01F) continue;

            HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
            if (spec == null) continue;
            List<JSRendererProxies.JSProperty> tProps = spec.getPropertiesByType("fiskheroes:tentacles");
            JSRendererProxies.JSProperty tProp = tProps.isEmpty() ? null : tProps.get(0);
            if (tProp == null) continue;

            JSRendererProxies.JSResource segRes = tProp.segmentModelResource;
            JSRendererProxies.JSResource headRes = tProp.headModelResource;
            String segKey = segRes != null ? segRes.key : tProp.segmentModelKey;
            String headKey = headRes != null ? headRes.key : tProp.headModelKey;
            TabulaModel segModel = segKey != null ? TabulaModelRegistry.INSTANCE.get(segKey) : null;
            TabulaModel headModel = headKey != null ? TabulaModelRegistry.INSTANCE.get(headKey) : null;

            ResourceLocation segTex = resolveTentacleTexture(spec, segRes, tProp, player, 0);
            ResourceLocation segLights = resolveTentacleTexture(spec, segRes, tProp, player, 1);
            ResourceLocation headTex = resolveTentacleTexture(spec, headRes, tProp, player, 0);
            ResourceLocation headLights = resolveTentacleTexture(spec, headRes, tProp, player, 1);

            boolean isFirstPerson = (player == mc.player && mc.options.getCameraType().isFirstPerson());
            float entityScale = Math.max(0.05F, data.getInterpolatedFloat("fiskheroes:scale", partialTick));
            float scale = (isFirstPerson ? 1.0F : entityScale) / 16.0F;
            float yawDeg = isFirstPerson
                    ? Mth.rotLerp(partialTick, player.yRotO, player.getYRot())
                    : Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
            float yawRad = (float) Math.toRadians(-yawDeg);

            double px = Mth.lerp(partialTick, player.xo, player.getX());
            double py = Mth.lerp(partialTick, player.yo, player.getY())
                    + (isFirstPerson ? player.getEyeHeight() : player.getBbHeight() * 0.72)
                    - (isFirstPerson ? 0.0 : 0.21 * entityScale);
            double pz = Mth.lerp(partialTick, player.zo, player.getZ());
            Vec3 playerOrigin = new Vec3(px, py, pz);

            float segLength = (float) (tProp.segmentLength > 0.0 ? tProp.segmentLength : 1.8) / 16.0F;
            int segments = Mth.clamp(tProp.segments > 0 ? tProp.segments : 16, 2, 32);
            int light = mc.getEntityRenderDispatcher().getPackedLightCoords(player, partialTick);
            boolean hasAnyTabula = (segModel != null && segTex != null) || (headModel != null && headTex != null);

            JSEntity.setRenderPartialTick(partialTick);
            for (int i = 0; i < idList.size(); i++) {
                int entityId = -1;
                Object rawId = idList.get(i);
                if (rawId instanceof Number n) {
                    entityId = n.intValue();
                } else if (rawId instanceof String s) {
                    try { entityId = Integer.parseInt(s.trim()); } catch (NumberFormatException ignored) {}
                }
                if (entityId < 0) continue;
                net.minecraft.world.entity.Entity e1 = mc.level.getEntity(entityId);
                if (!(e1 instanceof com.fiskmods.heroes.common.entity.EntityTentacle tent)) continue;
                if (tent.distanceToSqr(player) > 65536.0) continue;

                int idx = tent.getIndex();
                double ox, oy, oz, dx, dy, dz;
                if (idx < tProp.tentacleSpecs.size()) {
                    JSRendererProxies.JSProperty.TentacleSpec ts = tProp.tentacleSpecs.get(idx);
                    double[] o = (isFirstPerson && ts.firstPerson != null) ? ts.firstPerson : ts.offset;
                    ox = o[0]; oy = o[1]; oz = o[2];
                    dx = ts.direction[0]; dy = ts.direction[1]; dz = ts.direction[2];
                } else if (idx < tProp.tentacles.size()) {
                    double[] td = tProp.tentacles.get(idx);
                    ox = td[0]; oy = td[1]; oz = td[2];
                    dx = td[3]; dy = td[4]; dz = td[5];
                } else {
                    float[] td = DEFAULT_TENTACLE_OFFSETS[idx % DEFAULT_TENTACLE_OFFSETS.length];
                    ox = td[0] * 16.0; oy = -td[1] * 16.0; oz = -td[2] * 16.0;
                    dx = td[3] * 12.0; dy = td[4] * 12.0; dz = -10.0;
                }

                // 1.7.10 src offset (model-space +Y down -> negate Y for world-space +Y up)
                Vec3 srcLocal = isFirstPerson
                        ? new Vec3(ox * scale, oy * scale - 0.2, oz * scale - 0.2)
                        : new Vec3(-ox * scale, -oy * scale + (player.isShiftKeyDown() ? -0.125 : 0.0), oz * scale);
                Vec3 src = playerOrigin.add(srcLocal.yRot(yawRad));

                Vec3 dst = new Vec3(
                        Mth.lerp(partialTick, tent.xo, tent.getX()),
                        Mth.lerp(partialTick, tent.yo, tent.getY()),
                        Mth.lerp(partialTick, tent.zo, tent.getZ())
                );
                net.minecraft.world.entity.Entity hooked = tent.getHookedEntity();
                float anchorTimer = Mth.lerp(partialTick, tent.prevAnchorTimer, tent.anchorTimer);
                if (hooked != null) {
                    float back = (Math.min(hooked.getBbWidth(), hooked.getBbHeight()) + tent.getBbWidth()) * 0.5F;
                    Vec3 faceOff = new Vec3(0, 0, -back)
                            .xRot((float) Math.toRadians(-player.getXRot()))
                            .yRot((float) Math.toRadians(-player.getYRot()));
                    dst = new Vec3(
                            Mth.lerp(partialTick, hooked.xo, hooked.getX()),
                            Mth.lerp(partialTick, hooked.yo, hooked.getY()) + hooked.getBbHeight() * 0.5,
                            Mth.lerp(partialTick, hooked.zo, hooked.getZ())
                    ).add(faceOff);
                } else if (anchorTimer > 0.0F) {
                    dst = dst.add(tent.anchorDir.scale(-3.0 * scale));
                }

                double dist = Math.max(0.05, src.distanceTo(dst));
                double curveScale = Math.max(Math.log(dist * 2.5), 1.5);
                Vec3 midLocal = new Vec3(dx * scale * curveScale, -dy * scale * curveScale, dz * scale * curveScale);
                Vec3 mid = src.add(midLocal.yRot(yawRad));

                if (timer < 1.0F) {
                    dst = quadBez(src, mid, dst, timer);
                    double mLerp = Math.min(timer * 1.25, 1.0);
                    mid = new Vec3(
                            Mth.lerp(mLerp, src.x, mid.x),
                            Mth.lerp(mLerp, src.y, mid.y),
                            Mth.lerp(mLerp, src.z, mid.z)
                    );
                }

                if (!hasAnyTabula) {
                    if (fallbackBuf == null) {
                        RenderSystem.enableBlend();
                        RenderSystem.defaultBlendFunc();
                        RenderSystem.disableCull();
                        RenderSystem.setShader(GameRenderer::getPositionColorShader);
                        fallbackBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                    }
                    Vec3 prev = src;
                    for (int s = 1; s <= segments; s++) {
                        float t = (float) s / segments;
                        Vec3 cur = quadBez(src, mid, dst, t);
                        float width = Mth.lerp(t, 0.068F, 0.036F);
                        drawRibbonBeam(fallbackBuf, mat, camPos, prev, cur, width, s == segments ? 0xD94520 : 0x3D424A, 250);
                        hasFallbackVerts = true;
                        prev = cur;
                    }
                    continue;
                }

                // Animate segment & head Tabula models for this specific EntityTentacle (ock_claw.fsk!)
                JSEntity jsTent = JSEntity.wrap(tent);
                if (segModel != null && segTex != null) {
                    applyTentacleModelAnimations(segModel, segRes, jsTent, tent, partialTick);
                    Vec3 prev = src;
                    for (int s = 1; s <= segments; s++) {
                        Vec3 cur = quadBez(src, mid, dst, (float) s / segments);
                        double segDist = prev.distanceTo(cur);
                        if (segDist > 1e-4) {
                            poseStack.pushPose();
                            poseStack.translate(prev.x, prev.y, prev.z);
                            applyFaceVec(poseStack, prev, cur);
                            poseStack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-90.0F));
                            renderTentacleTbl(segModel, poseStack, tblBufSrc, segTex, segLights, light);
                            float f = 0.0F;
                            while ((f += segLength) <= segDist) {
                                poseStack.translate(0.0F, -Math.min(segLength, (float) segDist - f), 0.0F);
                                renderTentacleTbl(segModel, poseStack, tblBufSrc, segTex, segLights, light);
                            }
                            poseStack.popPose();
                            usedTblBuf = true;
                        }
                        prev = cur;
                    }
                }

                if (headModel != null && headTex != null) {
                    applyTentacleModelAnimations(headModel, headRes, jsTent, tent, partialTick);
                    Vec3 v0 = mid;
                    Vec3 v1 = dst;
                    if (hooked != null) {
                        v0 = playerOrigin;
                    } else if (anchorTimer > 0.0F) {
                        float f = anchorTimer * timer;
                        v0 = mid.scale(1.0 - f);
                        v1 = new Vec3(
                                Mth.lerp(f, dst.x, tent.anchorDir.x),
                                Mth.lerp(f, dst.y, tent.anchorDir.y),
                                Mth.lerp(f, dst.z, tent.anchorDir.z)
                        );
                    }
                    poseStack.pushPose();
                    poseStack.translate(dst.x, dst.y, dst.z);
                    applyFaceVec(poseStack, v0, v1);
                    poseStack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-90.0F));
                    renderTentacleTbl(headModel, poseStack, tblBufSrc, headTex, headLights, light);
                    poseStack.popPose();
                    usedTblBuf = true;
                }
            }
        }

        if (usedTblBuf) {
            tblBufSrc.endBatch();
        }
        if (fallbackBuf != null) {
            MeshData m = fallbackBuf.build();
            if (hasFallbackVerts && m != null) {
                BufferUploader.drawWithShader(m);
            } else if (m != null) {
                m.close();
            }
        }
    }

    private static Vec3 quadBez(Vec3 a, Vec3 b, Vec3 c, float t) {
        float inv = 1.0F - t;
        return new Vec3(
                inv * inv * a.x + 2.0 * inv * t * b.x + t * t * c.x,
                inv * inv * a.y + 2.0 * inv * t * b.y + t * t * c.y,
                inv * inv * a.z + 2.0 * inv * t * b.z + t * t * c.z
        );
    }

    private static void applyFaceVec(PoseStack poseStack, Vec3 src, Vec3 dst) {
        double x = dst.x - src.x;
        double y = dst.y - src.y;
        double z = dst.z - src.z;
        double diff = Math.sqrt(x * x + z * z);
        float yaw = (float) (Math.atan2(z, x) * 180.0 / Math.PI) - 90.0F;
        float pitch = (float) (-(Math.atan2(y, diff) * 180.0 / Math.PI));
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-yaw));
        poseStack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(pitch));
    }

    private static ResourceLocation resolveTentacleTexture(HeroRendererSpec spec, JSRendererProxies.JSResource modelRes,
                                                           JSRendererProxies.JSProperty prop, Player player, int layer) {
        if (spec == null) return null;
        String key = null;
        if (modelRes != null && modelRes.texture != null) {
            key = layer == 0 ? modelRes.texture.baseKey : modelRes.texture.lightsKey;
        }
        if (key == null && layer == 0 && prop != null && prop.texture != null) {
            key = prop.texture.baseKey;
        }
        if (key == null && layer == 1 && prop != null && prop.texture != null) {
            key = prop.texture.lightsKey;
        }
        if (key == null || key.isEmpty()) return null;
        return spec.resolveTextureKey(key, player);
    }

    private static void applyTentacleModelAnimations(TabulaModel model, JSRendererProxies.JSResource modelRes,
                                                     JSEntity jsTent, com.fiskmods.heroes.common.entity.EntityTentacle tent,
                                                     float partialTick) {
        model.resetPose();
        if (modelRes == null || modelRes.boundAnimations.isEmpty()) return;
        float ticks = tent.tickCount + partialTick;
        for (JSRendererProxies.JSResource anim : modelRes.boundAnimations) {
            if (anim == null || anim.key == null) continue;
            if (anim.conditionFunc != null) {
                try {
                    Object res = anim.conditionFunc.call(null, jsTent);
                    if (res instanceof Boolean b && !b) continue;
                    if (res == null) continue;
                } catch (Throwable ignored) {
                    continue;
                }
            }
            JSRendererProxies.AnimationData animData = new JSRendererProxies.AnimationData();
            if (anim.dataFunc != null) {
                try {
                    anim.dataFunc.call(null, jsTent, animData);
                } catch (Throwable ignored) {}
            }
            model.applyFskAnimation(anim.key, animData.slots, animData.singleValue, ticks);
        }
    }

    private static void renderTentacleTbl(TabulaModel model, PoseStack poseStack, MultiBufferSource.BufferSource bufSrc,
                                          ResourceLocation baseTex, ResourceLocation lightsTex, int light) {
        VertexConsumer vc = bufSrc.getBuffer(RenderType.entityCutoutNoCull(baseTex));
        model.render(poseStack, vc, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        if (lightsTex != null) {
            VertexConsumer lvc = bufSrc.getBuffer(RenderType.eyes(lightsTex));
            model.render(poseStack, lvc, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        }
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
            drawRibbonBeam(buf, mat, camPos, start, end, halfWidth * 0.72F, rgb, Math.round(alpha * 0.45F));
            drawRibbonBeam(buf, mat, camPos, start, end, halfWidth * 0.45F, rgb, Math.round(alpha * 0.75F));
            drawRibbonBeam(buf, mat, camPos, start, end, halfWidth * 0.22F, 0xFFFFFF, 255);
        } else {
            // 3 nested additive 3D bloom prism shells + bright inner core (1.7.10 volumetric look, zero '+' cross)
            drawRibbonBeam(buf, mat, camPos, start, end, halfWidth * 1.35F, rgb, Math.round(alpha * 0.35F));
            drawRibbonBeam(buf, mat, camPos, start, end, halfWidth, rgb, Math.round(alpha * 0.55F));
            drawRibbonBeam(buf, mat, camPos, start, end, halfWidth * 0.68F, rgb, Math.round(alpha * 0.75F));
            drawRibbonBeam(buf, mat, camPos, start, end, halfWidth * 0.38F, 0xFFF7E0, 255);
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
        if (alpha <= 1) return;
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

        // 3D 4-sided rectangular prism frustum (+ start/end caps) matching 1.7.10 volumetric beams
        float sr = startR * 0.78F;
        float er = endR * 0.78F;
        float s1x = (float) side1.x, s1y = (float) side1.y, s1z = (float) side1.z;
        float s2x = (float) side2.x, s2y = (float) side2.y, s2z = (float) side2.z;

        float sx = (float) start.x, sy = (float) start.y, sz = (float) start.z;
        float ex = (float) end.x, ey = (float) end.y, ez = (float) end.z;

        float s0x = sx + (s1x + s2x) * sr, s0y = sy + (s1y + s2y) * sr, s0z = sz + (s1z + s2z) * sr;
        float s1px = sx + (-s1x + s2x) * sr, s1py = sy + (-s1y + s2y) * sr, s1pz = sz + (-s1z + s2z) * sr;
        float s2px = sx + (-s1x - s2x) * sr, s2py = sy + (-s1y - s2y) * sr, s2pz = sz + (-s1z - s2z) * sr;
        float s3x = sx + (s1x - s2x) * sr, s3y = sy + (s1y - s2y) * sr, s3z = sz + (s1z - s2z) * sr;

        float e0x = ex + (s1x + s2x) * er, e0y = ey + (s1y + s2y) * er, e0z = ez + (s1z + s2z) * er;
        float e1x = ex + (-s1x + s2x) * er, e1y = ey + (-s1y + s2y) * er, e1z = ez + (-s1z + s2z) * er;
        float e2x = ex + (-s1x - s2x) * er, e2y = ey + (-s1y - s2y) * er, e2z = ez + (-s1z - s2z) * er;
        float e3x = ex + (s1x - s2x) * er, e3y = ey + (s1y - s2y) * er, e3z = ez + (s1z - s2z) * er;

        // 4 longitudinal side faces
        buf.addVertex(mat, s0x, s0y, s0z).setColor(r, g, b, alpha);
        buf.addVertex(mat, s1px, s1py, s1pz).setColor(r, g, b, alpha);
        buf.addVertex(mat, e1x, e1y, e1z).setColor(r, g, b, alpha);
        buf.addVertex(mat, e0x, e0y, e0z).setColor(r, g, b, alpha);

        buf.addVertex(mat, s1px, s1py, s1pz).setColor(r, g, b, alpha);
        buf.addVertex(mat, s2px, s2py, s2pz).setColor(r, g, b, alpha);
        buf.addVertex(mat, e2x, e2y, e2z).setColor(r, g, b, alpha);
        buf.addVertex(mat, e1x, e1y, e1z).setColor(r, g, b, alpha);

        buf.addVertex(mat, s2px, s2py, s2pz).setColor(r, g, b, alpha);
        buf.addVertex(mat, s3x, s3y, s3z).setColor(r, g, b, alpha);
        buf.addVertex(mat, e3x, e3y, e3z).setColor(r, g, b, alpha);
        buf.addVertex(mat, e2x, e2y, e2z).setColor(r, g, b, alpha);

        buf.addVertex(mat, s3x, s3y, s3z).setColor(r, g, b, alpha);
        buf.addVertex(mat, s0x, s0y, s0z).setColor(r, g, b, alpha);
        buf.addVertex(mat, e0x, e0y, e0z).setColor(r, g, b, alpha);
        buf.addVertex(mat, e3x, e3y, e3z).setColor(r, g, b, alpha);

        if (sr > 0.005F) {
            buf.addVertex(mat, s0x, s0y, s0z).setColor(r, g, b, alpha);
            buf.addVertex(mat, s3x, s3y, s3z).setColor(r, g, b, alpha);
            buf.addVertex(mat, s2px, s2py, s2pz).setColor(r, g, b, alpha);
            buf.addVertex(mat, s1px, s1py, s1pz).setColor(r, g, b, alpha);
        }
        if (er > 0.005F) {
            buf.addVertex(mat, e0x, e0y, e0z).setColor(r, g, b, alpha);
            buf.addVertex(mat, e1x, e1y, e1z).setColor(r, g, b, alpha);
            buf.addVertex(mat, e2x, e2y, e2z).setColor(r, g, b, alpha);
            buf.addVertex(mat, e3x, e3y, e3z).setColor(r, g, b, alpha);
        }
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
