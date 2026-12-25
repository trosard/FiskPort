package com.fiskmods.heroes.common.event;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.entity.*;
import com.fiskmods.heroes.common.hero.*;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.network.AbilityActionPayload;
import com.fiskmods.heroes.common.network.ModNetworking;
import com.fiskmods.heroes.common.sound.ModSounds;
import com.fiskmods.heroes.common.world.ModDimensions;
import com.google.gson.JsonObject;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.function.Predicate;

/**
 * Core 1.21.1 execution engine for FiskHeroes Suit Attributes, Keybind & Right-Click Interactions,
 * Transformations, Cooldowns, Controlled Flight, Charged Beams, Web Swinging, and JS Hero tick handlers.
 */
public class HeroPowerEngine {
    private static final ResourceLocation ATTR_HEALTH = FiskHeroes.id("suit_max_health");
    private static final ResourceLocation ATTR_SPEED = FiskHeroes.id("suit_move_speed");
    private static final ResourceLocation ATTR_JUMP = FiskHeroes.id("suit_jump_strength");
    private static final ResourceLocation ATTR_SAFE_FALL = FiskHeroes.id("suit_safe_fall");
    private static final ResourceLocation ATTR_STEP = FiskHeroes.id("suit_step_height");
    private static final ResourceLocation ATTR_REACH_ENTITY = FiskHeroes.id("suit_entity_reach");
    private static final ResourceLocation ATTR_REACH_BLOCK = FiskHeroes.id("suit_block_reach");
    private static final ResourceLocation ATTR_KNOCKBACK = FiskHeroes.id("suit_knockback");
    private static final ResourceLocation ATTR_SCALE = FiskHeroes.id("suit_scale");
    private static final ResourceLocation ATTR_ATTACK = FiskHeroes.id("suit_attack_damage");
    private static final ResourceLocation ATTR_MOON_GRAVITY = FiskHeroes.id("moon_gravity");

    public static void tickPlayer(Player player) {
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        data.snapshotPrevValues();
        data.tickCooldowns();

        HeroIteration iter = HeroTracker.iter(player);
        Hero hero = iter != null ? iter.hero : null;

        if (data.getBool("fiskheroes:slow_motion")
                && (hero == null || !hero.hasEnabledModifier(player, Modifier.SLOW_MOTION) || !player.isAlive())) {
            data.setBool("fiskheroes:slow_motion", false);
            if (!player.level().isClientSide && player instanceof ServerPlayer sp) {
                ModNetworking.syncToTracking(sp);
                SlowMotionHandler.updateTickRate(sp.server);
            }
        }

        String curHeroId = hero != null ? hero.getName() : "";
        if (!curHeroId.equals(data.getLastHeroId())) {
            if (!data.getLastHeroId().isEmpty()) {
                data.resetSuitVars();
            }
            data.setLastHeroId(curHeroId);
        }

        // Low gravity & space breathing on The Moon dimension
        if (player.level().dimension() == ModDimensions.MOON) {
            setModifier(player, Attributes.GRAVITY, ATTR_MOON_GRAVITY, -0.75, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
            if (!player.level().isClientSide && !player.getAbilities().instabuild && !player.isSpectator()) {
                boolean canBreatheSpace = hero != null && hero.hasProperty(player, Hero.Property.BREATHE_SPACE);
                if (!canBreatheSpace && player.tickCount % 40 == 0) {
                    player.hurt(player.damageSources().drown(), 2.0F);
                }
            }
        } else {
            removeModifier(player, Attributes.GRAVITY, ATTR_MOON_GRAVITY);
        }

        boolean moving = player.getDeltaMovement().horizontalDistanceSqr() > 0.0025;
        data.setBool("fiskheroes:moving", moving);
        boolean speedSprinting = data.getBool("fiskheroes:speeding") && moving && player.isSprinting();
        boolean prevSpeedSprinting = data.getBool("fiskheroes:speed_sprinting");
        data.setBool("fiskheroes:speed_sprinting", speedSprinting);
        if (!player.level().isClientSide && hero != null && speedSprinting != prevSpeedSprinting) {
            ModifierEntry ss = hero.getEnabledModifier(player, Modifier.SUPER_SPEED);
            if (ss != null) {
                ModNetworking.dispatchModifierSound(player, ss, speedSprinting ? "SPRINT" : "STOP", false);
            }
        }

        int sinceDamaged = data.getInt("fiskheroes:time_since_damaged");
        if (sinceDamaged < 32767) {
            data.set("fiskheroes:time_since_damaged", (short) Math.min(32767, sinceDamaged + 1));
        }

        if (hero == null) {
            data.resetSuitVars();
            clearSuitAttributes(player);
            if (!player.getAbilities().instabuild && !player.isSpectator() && player.getAbilities().mayfly) {
                player.getAbilities().mayfly = false;
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
            if (data.getVelocity9Ticks() > 0) {
                applyVelocity9Only(player, data);
            }
        } else {
            // 1. Run hero JS tick handler (increments dyn/* timers like booster_timer, superhero_landing_timer, speed_sprint_timer)
            hero.onTick(player);

            // 2. Sync suit attributes
            applySuitAttributes(player, hero, data);

            // 3. Tick all Transformations & Cooldowns declared in powers JSON (e.g. MK85 Nanites, Steel, Pym, Antimatter)
            tickTransformationsAndCooldowns(player, hero, data);

            // 3b. Original hero footstep (STEP) & landing (LAND) sounds
            if (!player.level().isClientSide) {
                boolean wasOnGround = data.getBool("fiskheroes:prev_on_ground");
                boolean nowOnGround = player.onGround();
                if (!wasOnGround && nowOnGround && player.fallDistance > 1.5F) {
                    ModNetworking.dispatchHeroSound(player, hero, "LAND");
                } else if (nowOnGround && moving && player.tickCount % (player.isSprinting() ? 8 : 11) == 0) {
                    ModNetworking.dispatchHeroSound(player, hero, "STEP");
                }
                data.setBool("fiskheroes:prev_on_ground", nowOnGround);
            }

            // 4. Update core FiskHeroes interpolated timers (exact durations from 1.7.10 SHConstants!)
            boolean maskOpen = data.getBool("fiskheroes:mask_open");
            data.incrementFloat("fiskheroes:mask_open_timer2", iter.maskToggleTicks, iter.maskToggleTicks, maskOpen, !maskOpen);
            byte mTimer = data.getByte("fiskheroes:mask_open_timer");
            if (maskOpen && mTimer < 5) data.setByte("fiskheroes:mask_open_timer", (byte) (mTimer + 1));
            else if (!maskOpen && mTimer > 0) data.setByte("fiskheroes:mask_open_timer", (byte) (mTimer - 1));

            boolean flying = data.getBool("fiskheroes:flying");
            boolean hovering = flying && !player.isSprinting();
            boolean boosting = flying && player.isSprinting();
            data.incrementFloat("fiskheroes:flight_timer", 10.0F, 10.0F, flying, !flying);
            data.incrementFloat("fiskheroes:flight_boost_timer", 8.0F, 8.0F, boosting, !boosting);
            data.incrementFloat("fiskheroes:levitate_timer", 6.0F, 6.0F, hovering || data.getBool("fiskheroes:hovering"), !(hovering || data.getBool("fiskheroes:hovering")));
            boolean propFlying = flying && hero.hasEnabledModifier(player, Modifier.PROPELLED_FLIGHT)
                    && !hero.hasEnabledModifier(player, Modifier.CONTROLLED_FLIGHT);
            data.setByte("fiskheroes:flight_animation", (byte) (propFlying ? 1 : 0));

            data.incrementFloat("fiskheroes:heat_vision_timer", 4.0F, 4.0F, data.getBool("fiskheroes:heat_vision"), !data.getBool("fiskheroes:heat_vision"));
            data.incrementFloat("fiskheroes:energy_projection_timer", 4.0F, 4.0F, data.getBool("fiskheroes:energy_projection"), !data.getBool("fiskheroes:energy_projection"));
            data.incrementFloat("fiskheroes:invisibility_timer", 10.0F, 10.0F, data.getBool("fiskheroes:invisible"), !data.getBool("fiskheroes:invisible"));
            data.incrementFloat("fiskheroes:intangibility_timer", 10.0F, 10.0F, data.getBool("fiskheroes:intangible"), !data.getBool("fiskheroes:intangible"));
            data.incrementFloat("fiskheroes:shadowform_timer", 5.0F, 5.0F, data.getBool("fiskheroes:shadowform"), !data.getBool("fiskheroes:shadowform"));
            data.incrementFloat("fiskheroes:shield_timer", 10.0F, 10.0F, data.getBool("fiskheroes:shield"), !data.getBool("fiskheroes:shield"));
            data.incrementFloat("fiskheroes:shield_blocking_timer", 5.0F, 5.0F, data.getBool("fiskheroes:shield_blocking"), !data.getBool("fiskheroes:shield_blocking"));
            data.incrementFloat("fiskheroes:blade_timer", 8.0F, 8.0F, data.getBool("fiskheroes:blade"), !data.getBool("fiskheroes:blade"));
            data.incrementFloat("fiskheroes:gliding_timer", 10.0F, 6.0F, data.getBool("fiskheroes:gliding"), !data.getBool("fiskheroes:gliding"));
            data.incrementFloat("fiskheroes:wing_animation_timer", 6.0F, 6.0F, data.getBool("fiskheroes:gliding") || flying, !(data.getBool("fiskheroes:gliding") || flying));

            boolean aiming = data.getBool("fiskheroes:aiming");
            data.incrementFloat("fiskheroes:aiming_timer", 4.0F, 4.0F, aiming, !aiming);
            data.incrementFloat("fiskheroes:aimed_timer", 10.0F, 10.0F, data.getFloat("fiskheroes:aiming_timer") >= 1.0F, data.getFloat("fiskheroes:aiming_timer") < 1.0F);
            data.incrementFloat("fiskheroes:wall_crawling_timer", 6.0F, 6.0F, data.getBool("fiskheroes:wall_crawling"), !data.getBool("fiskheroes:wall_crawling"));
            data.incrementFloat("fiskheroes:speed_sprinting_timer", 6.0F, 6.0F, speedSprinting, !speedSprinting);
            data.incrementFloat("fiskheroes:dyn/speed_sprint_timer", 6.0F, 6.0F, speedSprinting, !speedSprinting);
            boolean hasActiveRope = data.getInt("fiskheroes:web_rope_id") >= 0;
            boolean isSwinging = data.getBool("fiskheroes:web_swinging") && hasActiveRope && !player.onGround();
            data.incrementFloat("fiskheroes:web_swinging_timer", 6.0F, 6.0F, isSwinging, !isSwinging);
            data.incrementFloat("fiskheroes:web_rappel_timer", 6.0F, 6.0F, isSwinging && player.isShiftKeyDown(), !(isSwinging && player.isShiftKeyDown()));
            if (isSwinging) {
                data.set("fiskheroes:ticks_since_swinging", (short) 0);
            } else {
                int sinceSwing = data.getInt("fiskheroes:ticks_since_swinging");
                if (sinceSwing < 32767) {
                    data.set("fiskheroes:ticks_since_swinging", (short) Math.min(32767, sinceSwing + 1));
                }
            }
            if (!player.level().isClientSide && hasActiveRope) {
                Entity rope = player.level().getEntity(data.getInt("fiskheroes:web_rope_id"));
                if (!(rope instanceof EntityWebRope) || !rope.isAlive()) {
                    data.setInt("fiskheroes:web_rope_id", -1);
                }
            }

            // 5. Execute all active & passive modifiers
            tickModifiers(player, hero, data);
        }

        if (!player.level().isClientSide && data.isDirty()) {
            ModNetworking.syncToTracking(player);
            data.clearDirty();
        }
    }

    private static void tickTransformationsAndCooldowns(Player player, Hero hero, HeroEntityData data) {
        for (ModifierEntry entry : hero.getEnabledModifiers(player)) {
            if (entry.modifier == Modifier.TRANSFORMATION) {
                JsonObject t = entry.getObject("transformation");
                if (t != null && t.has("toggleData") && t.has("timerData")) {
                    String toggleKey = t.get("toggleData").getAsString();
                    String timerKey = t.get("timerData").getAsString();
                    float time = t.has("time") ? Math.max(1.0F, t.get("time").getAsFloat()) : 10.0F;
                    boolean on = data.getBool(toggleKey);
                    data.incrementFloat(timerKey, time, time, on, !on);
                }
            } else if (entry.modifier == Modifier.COOLDOWN) {
                JsonObject c = entry.getObject("cooldown");
                if (c != null && c.has("toggleData") && c.has("cooldownData")) {
                    String toggleKey = c.get("toggleData").getAsString();
                    String cdKey = c.get("cooldownData").getAsString();
                    int duration = c.has("duration") ? c.get("duration").getAsInt() : 200;
                    float recovery = c.has("recovery") ? c.get("recovery").getAsFloat() : 1.0F;
                    if (duration < 0) {
                        data.setFloat(cdKey, 0.0F);
                    } else if (duration > 0) {
                        boolean active = data.getBool(toggleKey);
                        float cur = data.getFloat(cdKey);
                        if (active && cur < 1.0F) {
                            cur = Math.min(1.0F, cur + 1.0F / duration);
                            if (cur >= 1.0F) {
                                data.setBool(toggleKey, false);
                                if (!player.level().isClientSide) {
                                    ModNetworking.dispatchModifierSound(player, entry, "TIMEOUT", false);
                                }
                            }
                            data.setFloat(cdKey, cur);
                        } else if (!active && cur > 0.0F) {
                            cur = Math.max(0.0F, cur - recovery / duration);
                            data.setFloat(cdKey, cur);
                        }
                    }
                }
            }
        }
    }

    private static void applyVelocity9Only(Player player, HeroEntityData data) {
        setModifier(player, Attributes.MOVEMENT_SPEED, ATTR_SPEED, 1.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        setModifier(player, Attributes.STEP_HEIGHT, ATTR_STEP, 0.5, AttributeModifier.Operation.ADD_VALUE);
        if (player.level() instanceof ServerLevel sl && player.getDeltaMovement().horizontalDistanceSqr() > 0.01 && player.tickCount % 2 == 0) {
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 0.8, player.getZ(), 3, 0.3, 0.5, 0.3, 0.02);
        }
    }

    private static void tickModifiers(Player player, Hero hero, HeroEntityData data) {
        Level level = player.level();
        boolean server = !level.isClientSide;

        // --- CONTROLLED FLIGHT / FLIGHT / PROPELLED FLIGHT / HOVER / GLIDING ---
        ModifierEntry ctrlFlight = hero.getEnabledModifier(player, Modifier.CONTROLLED_FLIGHT);
        ModifierEntry stdFlight = hero.getEnabledModifier(player, Modifier.FLIGHT);
        ModifierEntry propFlight = hero.getEnabledModifier(player, Modifier.PROPELLED_FLIGHT);
        ModifierEntry hoverMod = hero.getEnabledModifier(player, Modifier.HOVER);
        ModifierEntry glideMod = hero.getEnabledModifier(player, Modifier.GLIDING);

        boolean hasFlightMod = ctrlFlight != null || stdFlight != null || propFlight != null || (hoverMod != null && data.getBool("fiskheroes:hovering"));
        if (!player.getAbilities().instabuild && !player.isSpectator()) {
            if (hasFlightMod) {
                if (!player.getAbilities().mayfly) {
                    player.getAbilities().mayfly = true;
                    player.onUpdateAbilities();
                }
            } else if (player.getAbilities().mayfly) {
                player.getAbilities().mayfly = false;
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
        }

        if (!hasFlightMod && data.getBool("fiskheroes:flying")) {
            data.setBool("fiskheroes:flying", false);
        }

        boolean isIntangibleNow = hero.hasEnabledModifier(player, Modifier.INTANGIBILITY) && data.getBool("fiskheroes:intangible");
        if (isIntangibleNow && hasFlightMod && data.getBool("fiskheroes:flying") && !player.getAbilities().flying) {
            if (!player.getAbilities().mayfly) player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        }

        boolean isFlyingNow = data.getBool("fiskheroes:flying") || (hasFlightMod && player.getAbilities().flying);
        if (hasFlightMod) {
            ModifierEntry activeFlightMod = ctrlFlight != null ? ctrlFlight : (stdFlight != null ? stdFlight : propFlight);
            if (player.onGround() && data.getBool("fiskheroes:flying") && !isIntangibleNow) {
                data.setBool("fiskheroes:flying", false);
                data.setBool("fiskheroes:flight_diving", false);
                if (!player.getAbilities().instabuild && player.getAbilities().flying) {
                    player.getAbilities().flying = false;
                    player.onUpdateAbilities();
                }
                if (server) {
                    ModNetworking.dispatchModifierSound(player, activeFlightMod, "DISABLE", false);
                }
                isFlyingNow = false;
            } else if (player.getAbilities().flying && !data.getBool("fiskheroes:flying")) {
                data.setBool("fiskheroes:flying", true);
                if (server && !ModNetworking.dispatchModifierSound(player, activeFlightMod, "ENABLE", false)) {
                    level.playSound(null, player.blockPosition(), ModSounds.ABILITY_FLIGHT_START.get(), SoundSource.PLAYERS, 0.85F, 1.0F);
                }
                isFlyingNow = true;
            }
        }

        if (isFlyingNow) {
            ModifierEntry activeFlightMod = ctrlFlight != null ? ctrlFlight : (stdFlight != null ? stdFlight : propFlight);
            player.resetFallDistance();
            float baseSpeed = ctrlFlight != null ? ctrlFlight.getFloat("speed", 0.1F)
                    : (stdFlight != null ? stdFlight.getFloat("speed", 0.1F) : 0.1F);
            float boostSpeed = ctrlFlight != null ? ctrlFlight.getFloat("boostSpeed", 0.25F) : 0.22F;
            boolean canBoost = ctrlFlight == null || ctrlFlight.getBoolean("canBoost", true);

            // Detect dive flight (Iron Man / Superman diving downward fast)
            boolean shouldDive = !player.onGround() && player.getDeltaMovement().y < -0.55 && player.getXRot() > 35.0F;
            boolean wasDiving = data.getBool("fiskheroes:flight_diving");
            if (shouldDive != wasDiving) {
                data.setBool("fiskheroes:flight_diving", shouldDive);
                if (shouldDive && server) {
                    ModNetworking.dispatchModifierSound(player, activeFlightMod, "DIVE", false);
                    ModNetworking.playHeroAnimation(player, "FLIGHT_DIVE", -1, "", 0);
                }
            }

            if (canBoost && player.isSprinting()) {
                // Authentic FiskHeroes supersonic look-directed boost flight!
                Vec3 look = player.getLookAngle();
                double targetSpeed = Math.min(2.4, boostSpeed * 5.2);
                Vec3 next = player.getDeltaMovement().scale(0.68).add(look.scale(targetSpeed * 0.32));
                player.setDeltaMovement(next);
                player.hurtMarked = true;
                if (server && level instanceof ServerLevel sl && player.tickCount % 2 == 0) {
                    sl.sendParticles(ParticleTypes.FLAME, player.getX() - look.x * 0.4, player.getY() + 0.5, player.getZ() - look.z * 0.4,
                            2, 0.12, 0.12, 0.12, 0.02);
                }
                if (server && data.getFloat("fiskheroes:flight_boost_timer") <= 0.15F) {
                    if (!ModNetworking.dispatchModifierSound(player, activeFlightMod, "BOOST", false)) {
                        level.playSound(null, player.blockPosition(), ModSounds.ABILITY_FLIGHT_BOOST.get(), SoundSource.PLAYERS, 0.6F, 1.15F);
                    }
                }
            } else {
                // Smooth hovering speed scaled by hero's flight speed
                player.getAbilities().setFlyingSpeed(Math.max(0.055F, baseSpeed * 0.85F));
                if (!player.getAbilities().flying && !player.onGround()) {
                    // Hover stabilization when using non-creative FiskHeroes flight toggle
                    Vec3 m = player.getDeltaMovement();
                    double bobY = Math.sin(player.tickCount / 10.0) * 0.02;
                    player.setDeltaMovement(m.x * 0.91, m.y < -0.05 ? m.y * 0.5 : bobY, m.z * 0.91);
                }
            }
        } else if (data.getBool("fiskheroes:flight_diving")) {
            data.setBool("fiskheroes:flight_diving", false);
        }

        // Gliding (Batman cape glider / Spider-Man Web Wings / Kite Man powered kite)
        if (glideMod != null && data.getBool("fiskheroes:gliding") && !player.onGround() && !isFlyingNow) {
            boolean isPowered = glideMod.getBoolean("isPowered", false);
            Vec3 vel = player.getDeltaMovement();
            Vec3 look = player.getLookAngle();
            if (isPowered) {
                double fwdSpeed = player.isSprinting() ? 0.95 : 0.65;
                double targetY = look.y > 0.15 ? Math.min(0.22, look.y * 0.35) : -0.04;
                double nextY = vel.y < targetY ? Mth.lerp(0.35, vel.y, targetY) : vel.y * 0.92;
                player.setDeltaMovement(vel.x * 0.72 + look.x * fwdSpeed * 0.28, nextY, vel.z * 0.72 + look.z * fwdSpeed * 0.28);
                player.resetFallDistance();
                player.hurtMarked = true;
            } else if (vel.y < -0.10) {
                double fwdSpeed = player.isSprinting() ? 0.72 : 0.48;
                player.setDeltaMovement(vel.x * 0.72 + look.x * fwdSpeed * 0.28, -0.09, vel.z * 0.72 + look.z * fwdSpeed * 0.28);
                player.resetFallDistance();
            }
        } else if (data.getBool("fiskheroes:gliding") && player.onGround()) {
            data.setBool("fiskheroes:gliding", false);
        }

        // --- SENTRY MODE 5-TICK SUIT-OPEN ANIMATION (exact port of ModifierSentryMode!) ---
        if (hero.hasEnabledModifier(player, Modifier.SENTRY_MODE)) {
            byte openTimer = data.getByte("fiskheroes:suit_open_timer");
            boolean isOpen = data.getBool("fiskheroes:suit_open");
            if (data.getByte("fiskheroes:mask_open_timer") == 0) {
                if (openTimer < 5 && isOpen) {
                    openTimer = (byte) (openTimer + 1);
                    data.setByte("fiskheroes:suit_open_timer", openTimer);
                } else if (openTimer > 0 && !isOpen) {
                    openTimer = (byte) (openTimer - 1);
                    data.setByte("fiskheroes:suit_open_timer", openTimer);
                }
            } else if (isOpen) {
                data.setBool("fiskheroes:mask_open", false);
            }
            if (openTimer >= 5 && isOpen && server && player instanceof ServerPlayer sp) {
                data.setBool("fiskheroes:suit_open", false);
                data.setByte("fiskheroes:suit_open_timer", (byte) 0);
                deployIronManSentry(sp, data);
                return;
            }
        }

        // --- CHARGED BEAM (exact port of ModifierChargedBeam: charge -> shoot -> cooldown!) ---
        ModifierEntry cbMod = hero.getEnabledModifier(player, Modifier.CHARGED_BEAM);
        if (cbMod != null) {
            boolean charging = data.getBool("fiskheroes:beam_charging");
            float charge = data.getFloat("fiskheroes:beam_charge");
            int chargeTime = Math.max(4, cbMod.getInt("chargeTime", 20));
            int duration = Math.max(10, cbMod.getInt("duration", 40));
            int cooldownTime = Math.max(10, cbMod.getInt("cooldownTime", 40));

            boolean shootingNow = false;
            if (charging && charge >= 1.0F) {
                float shot = data.getFloat("fiskheroes:beam_shooting");
                if (shot < 1.0F) {
                    if (server && shot <= 0.0F) {
                        boolean played = ModNetworking.dispatchModifierSound(player, cbMod, "SHOOT", true);
                        played |= ModNetworking.dispatchModifierSound(player, cbMod, "BEAM_AMBIENT", true);
                        if (!played) {
                            level.playSound(null, player.blockPosition(), ModSounds.ABILITY_BEAM_FIRE.get(), SoundSource.PLAYERS, 1.0F, 1.1F);
                        }
                    } else if (server && cbMod.getSoundEvents("BEAM_AMBIENT").isEmpty() && player.tickCount % 8 == 0) {
                        level.playSound(null, player.blockPosition(), ModSounds.ABILITY_BEAM_LOOP.get(), SoundSource.PLAYERS, 0.85F, 1.25F);
                    }
                    data.setFloat("fiskheroes:beam_shooting", Math.min(1.0F, shot + 1.0F / duration));
                    shootingNow = true;
                    if (server && level instanceof ServerLevel sl) {
                        fireBeamTick(sl, player, cbMod, ParticleTypes.ELECTRIC_SPARK, 7.0F, true);
                    }
                } else {
                    charging = false;
                    data.setBool("fiskheroes:beam_charging", false);
                    data.setFloat("fiskheroes:beam_shooting", 0.0F);
                    if (server) {
                        ModNetworking.dispatchModifierSound(player, cbMod, "SHOOT_STOP", false);
                    }
                }
            } else {
                if (server && charging && charge <= 0.001F) {
                    if (!ModNetworking.dispatchModifierSound(player, cbMod, "CHARGE", false)) {
                        level.playSound(null, player.blockPosition(), ModSounds.ABILITY_BEAM_CHARGE.get(), SoundSource.PLAYERS, 0.7F, 0.75F);
                    }
                }
                if (!charging) {
                    data.setFloat("fiskheroes:beam_shooting", 0.0F);
                }
            }
            data.incrementFloat("fiskheroes:beam_charge", chargeTime, cooldownTime, charging, !charging);
            data.incrementFloat("fiskheroes:beam_shooting_timer", 4.0F, 4.0F, shootingNow, !shootingNow);
        } else {
            data.incrementFloat("fiskheroes:beam_shooting_timer", 4.0F, 4.0F, false, true);
        }

        // --- ENERGY MANIPULATION (CHARGE_ENERGY) & CRYO CHARGE (CHARGE_ICE) ---
        ModifierEntry emMod = hero.getEnabledModifier(player, Modifier.ENERGY_MANIPULATION);
        if (emMod != null) {
            int ticks = Math.max(5, emMod.getInt("chargeTime", 30));
            boolean chg = data.getBool("fiskheroes:energy_charging");
            data.incrementFloat("fiskheroes:energy_charge", ticks, ticks * 4.0F, chg, !chg);
            if (server && chg && level instanceof ServerLevel sl && player.tickCount % 3 == 0) {
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1.0, player.getZ(), 3, 0.35, 0.5, 0.35, 0.02);
            }
        }
        ModifierEntry cryoMod = hero.getEnabledModifier(player, Modifier.CRYO_CHARGE);
        if (cryoMod != null) {
            boolean chg = data.getBool("fiskheroes:cryo_charging");
            data.incrementFloat("fiskheroes:cryo_charge", 20.0F, 40.0F, chg, !chg);
            if (server && chg && level instanceof ServerLevel sl && player.tickCount % 3 == 0) {
                sl.sendParticles(ParticleTypes.SNOWFLAKE, player.getX(), player.getY() + 1.0, player.getZ(), 3, 0.35, 0.5, 0.35, 0.02);
            }
        }

        // --- SUPER SPEED ---
        ModifierEntry superSpeed = hero.getEnabledModifier(player, Modifier.SUPER_SPEED);
        if (superSpeed != null && data.getBool("fiskheroes:speeding")) {
            int maxLvl = getMaxSpeedLevel(player, hero, data);
            int curLvl = Mth.clamp(data.getByte("fiskheroes:speed"), 1, Math.max(1, maxLvl));
            if (curLvl != data.getByte("fiskheroes:speed")) {
                data.setByte("fiskheroes:speed", (byte) curLvl);
            }
            if (curLvl >= 3 && player.getDeltaMovement().horizontalDistanceSqr() > 0.04) {
                BlockPos below = BlockPos.containing(player.getX(), player.getY() - 0.1, player.getZ());
                if (level.getFluidState(below).isSource() && !player.isShiftKeyDown()) {
                    Vec3 m = player.getDeltaMovement();
                    if (m.y < 0.0) {
                        player.setDeltaMovement(m.x, 0.02, m.z);
                        player.setOnGround(true);
                    }
                }
            }
            if (server && level instanceof ServerLevel sl && player.getDeltaMovement().horizontalDistanceSqr() > 0.02) {
                if (player.tickCount % 2 == 0) {
                    sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 0.9, player.getZ(),
                            Math.min(6, 1 + curLvl / 2), 0.3, 0.6, 0.3, 0.05);
                }
                if (superSpeed.getBoolean("canUseTreadmill", true) && player.tickCount % 100 == 0) {
                    int xpLvl = data.getByte("fiskheroes:speed_experience_level");
                    if (xpLvl < 30) {
                        int total = data.getInt("fiskheroes:speed_experience_total") + 1;
                        data.setInt("fiskheroes:speed_experience_total", total);
                        if (total % 20 == 0) {
                            data.setByte("fiskheroes:speed_experience_level", (byte) (xpLvl + 1));
                            player.displayClientMessage(Component.literal("Speed Level Up! (" + (xpLvl + 1) + ")").withStyle(ChatFormatting.YELLOW), true);
                        }
                    }
                }
            }
        }

        // --- SLOW MOTION ---
        if (hero.hasEnabledModifier(player, Modifier.SLOW_MOTION) && data.getBool("fiskheroes:slow_motion")) {
            if (server && !SlowMotionHandler.isSlowMoActive()) {
                AABB area = player.getBoundingBox().inflate(18.0);
                for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, area, e -> e != player && e.isAlive())) {
                    other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 4, false, false));
                }
            }
        }

        // --- WATER BREATHING & FIRE IMMUNITY ---
        if (hero.hasEnabledModifier(player, Modifier.WATER_BREATHING)) {
            player.setAirSupply(player.getMaxAirSupply());
        }
        if (hero.hasEnabledModifier(player, Modifier.FIRE_IMMUNITY) && player.isOnFire()) {
            player.clearFire();
        }

        // --- HEALING FACTOR & REGENERATION ---
        if (server) {
            ModifierEntry healFactor = hero.getEnabledModifier(player, Modifier.HEALING_FACTOR);
            if (healFactor != null) {
                int delay = healFactor.getInt("delay", 80);
                if (data.getInt("fiskheroes:time_since_damaged") >= delay && player.getHealth() < player.getMaxHealth() && player.tickCount % 10 == 0) {
                    player.heal(1.0F);
                }
            }
            ModifierEntry regen = hero.getEnabledModifier(player, Modifier.REGENERATION);
            if (regen != null) {
                float factor = Math.max(1.0F, regen.getFloat("factor", 4.0F));
                int interval = Math.max(5, (int) (80.0F / factor));
                if (player.getHealth() < player.getMaxHealth() && player.tickCount % interval == 0) {
                    player.heal(1.0F);
                }
            }
        }

        // --- POTION IMMUNITY ---
        if (server) {
            ModifierEntry potImm = hero.getEnabledModifier(player, Modifier.POTION_IMMUNITY);
            if (potImm != null) {
                for (String effId : potImm.getStringList("potionEffects")) {
                    ResourceLocation rl = ResourceLocation.tryParse(effId);
                    if (rl != null) {
                        BuiltInRegistries.MOB_EFFECT.getHolder(rl).ifPresent(player::removeEffect);
                    }
                }
            }
        }

        // --- INVISIBILITY & SHADOWFORM ---
        if (server) {
            boolean invis = (hero.hasEnabledModifier(player, Modifier.INVISIBILITY) && data.getBool("fiskheroes:invisible"))
                    || (hero.hasEnabledModifier(player, Modifier.SHADOWFORM) && data.getBool("fiskheroes:shadowform"));
            if (invis) {
                player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 15, 0, false, false));
                if (data.getBool("fiskheroes:shadowform") && level instanceof ServerLevel sl && player.tickCount % 3 == 0) {
                    sl.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 1.0, player.getZ(), 2, 0.3, 0.5, 0.3, 0.01);
                }
            }
        }

        // --- INTANGIBILITY ---
        if (data.getBool("fiskheroes:intangible")) {
            if (!hero.hasEnabledModifier(player, Modifier.INTANGIBILITY)) {
                data.setBool("fiskheroes:intangible", false);
            } else {
                player.resetFallDistance();
                player.setAirSupply(player.getMaxAirSupply());
            }
        }

        // --- FROST WALKING ---
        if (server) {
            ModifierEntry frost = hero.getEnabledModifier(player, Modifier.FROST_WALKING);
            if (frost != null && player.onGround()) {
                int r = Mth.clamp((int) Math.ceil(frost.getFloat("radius", 2.0F)), 1, 5);
                BlockPos center = player.blockPosition().below();
                for (BlockPos p : BlockPos.betweenClosed(center.offset(-r, 0, -r), center.offset(r, 0, r))) {
                    if (p.closerToCenterThan(player.position(), r + 0.5)) {
                        BlockState bs = level.getBlockState(p);
                        if (bs.is(Blocks.WATER) && bs.getFluidState().isSource() && level.isEmptyBlock(p.above())) {
                            level.setBlockAndUpdate(p, Blocks.FROSTED_ICE.defaultBlockState());
                        }
                    }
                }
            }
        }

        // --- WALL CRAWLING ---
        boolean wallCrawling = hero.hasEnabledModifier(player, Modifier.WALL_CRAWLING) && player.horizontalCollision && !player.onGround();
        data.setBool("fiskheroes:wall_crawling", wallCrawling);
        if (wallCrawling) {
            Vec3 m = player.getDeltaMovement();
            double y = player.isShiftKeyDown() ? 0.0 : 0.22;
            player.setDeltaMovement(m.x, y, m.z);
            player.resetFallDistance();
        }

        // --- SIZE MANIPULATION ---
        ModifierEntry sizeMod = hero.getEnabledModifier(player, Modifier.SIZE_MANIPULATION);
        if (sizeMod != null) {
            float min = Math.max(0.0625F, sizeMod.getFloat("minSize", 0.5F));
            float max = Math.min(16.0F, sizeMod.getFloat("maxSize", 1.0F));
            boolean instant = sizeMod.getBoolean("isInstant", true);
            float step = instant ? (max - min) / 7.0F : (max - min) / 60.0F;
            float curScale = data.getFloat("fiskheroes:scale");
            if (curScale <= 0.0F) curScale = 1.0F;
            byte state = data.getByte("fiskheroes:size_state");
            if (state > 0) {
                curScale = Math.min(max, curScale + step);
                if (curScale >= max - 1e-4F) {
                    curScale = max;
                    data.setByte("fiskheroes:size_state", (byte) 0);
                }
            } else if (state < 0) {
                curScale = Math.max(min, curScale - step);
                if (curScale <= min + 1e-4F) {
                    curScale = min;
                    data.setByte("fiskheroes:size_state", (byte) 0);
                }
            }
            curScale = Mth.clamp(curScale, min, max);
            data.setFloat("fiskheroes:scale", curScale);
        } else {
            float defScale = Mth.clamp(hero.getDefaultScale(player), 0.1F, 8.0F);
            data.setFloat("fiskheroes:scale", defScale);
        }

        // --- TELEKINESIS / GRAVITY MANIPULATION ---
        if (server && (data.getBool("fiskheroes:telekinesis") || data.getBool("fiskheroes:gravity_manip"))) {
            int grabId = data.getInt("fiskheroes:grab_id");
            Entity grabbed = grabId >= 0 ? level.getEntity(grabId) : null;
            if (grabbed == null || !grabbed.isAlive()) {
                Vec3 start = player.getEyePosition();
                Vec3 look = player.getLookAngle();
                AABB search = player.getBoundingBox().expandTowards(look.scale(16.0)).inflate(1.5);
                for (LivingEntity cand : level.getEntitiesOfClass(LivingEntity.class, search, e -> e != player && e.isAlive())) {
                    if (cand.getBoundingBox().inflate(0.8).clip(start, start.add(look.scale(16.0))).isPresent()) {
                        grabbed = cand;
                        data.setInt("fiskheroes:grab_id", cand.getId());
                        data.setFloat("fiskheroes:grab_distance", (float) Math.max(3.5, Math.min(12.0, start.distanceTo(cand.position()))));
                        break;
                    }
                }
            }
            if (grabbed != null && grabbed.isAlive()) {
                float dist = Math.max(3.5F, data.getFloat("fiskheroes:grab_distance"));
                Vec3 targetPos = player.getEyePosition().add(player.getLookAngle().scale(dist));
                Vec3 pull = targetPos.subtract(grabbed.position().add(0, grabbed.getBbHeight() * 0.5, 0)).scale(0.35);
                grabbed.setDeltaMovement(pull);
                grabbed.hurtMarked = true;
                grabbed.resetFallDistance();
            }
        } else if (data.getInt("fiskheroes:grab_id") >= 0) {
            data.setInt("fiskheroes:grab_id", -1);
        }

        // --- CONTINUOUS BEAM POWERS (HEAT VISION / ENERGY PROJECTION / SONIC WAVES / FLAME BLAST) ---
        if (server && level instanceof ServerLevel sl) {
            ModifierEntry hv = hero.getEnabledModifier(player, Modifier.HEAT_VISION);
            if (hv != null && data.getBool("fiskheroes:heat_vision")) {
                fireBeamTick(sl, player, hv, ParticleTypes.SMOKE, 7.0F, true);
                if (hv.getSoundEvents("BEAM_AMBIENT").isEmpty() && hv.getSoundEvents("ENABLE").isEmpty() && player.tickCount % 8 == 0) {
                    sl.playSound(null, player.blockPosition(), ModSounds.ABILITY_HEAT_VISION.get(), SoundSource.PLAYERS, 0.65F, 1.35F);
                }
            }
            ModifierEntry ep = hero.getEnabledModifier(player, Modifier.ENERGY_PROJECTION);
            if (ep != null && data.getBool("fiskheroes:energy_projection")) {
                fireBeamTick(sl, player, ep, ParticleTypes.ELECTRIC_SPARK, 4.5F, false);
                if (ep.getSoundEvents("BEAM_AMBIENT").isEmpty() && ep.getSoundEvents("ENABLE").isEmpty() && player.tickCount % 8 == 0) {
                    sl.playSound(null, player.blockPosition(), ModSounds.ABILITY_BEAM_LOOP.get(), SoundSource.PLAYERS, 0.75F, 1.35F);
                }
            }
            ModifierEntry sw = hero.getEnabledModifier(player, Modifier.SONIC_WAVES);
            if (sw != null && data.getBool("fiskheroes:sonic_waves")) {
                fireBeamTick(sl, player, sw, ParticleTypes.SONIC_BOOM, 7.0F, false);
                if (sw.getSoundEvents("ENABLE").isEmpty() && sw.getSoundEvents("BEAM_AMBIENT").isEmpty() && player.tickCount % 12 == 0) {
                    sl.playSound(null, player.blockPosition(), ModSounds.ABILITY_SONIC_WAVE.get(), SoundSource.PLAYERS, 0.85F, 1.15F);
                }
            }
            ModifierEntry fb = hero.getEnabledModifier(player, Modifier.FLAME_BLAST);
            if (fb != null && data.getBool("fiskheroes:aiming")) {
                fireBeamTick(sl, player, fb, ParticleTypes.SMOKE, 5.0F, true);
                if (fb.getSoundEvents("SHOOT").isEmpty() && player.tickCount % 8 == 0) {
                    sl.playSound(null, player.blockPosition(), ModSounds.ABILITY_HEAT_VISION.get(), SoundSource.PLAYERS, 0.65F, 0.9F);
                }
            }
        }
    }

    private static void fireBeamTick(ServerLevel level, Player player, ModifierEntry entry, ParticleOptions particle, float defaultDmg, boolean igniteBlock) {
        double range = entry.getFloat("range", 24.0F);
        Vec3 start = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = start.add(look.scale(range));

        BlockHitResult bhr = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 hitPos = bhr.getType() != HitResult.Type.MISS ? bhr.getLocation() : end;
        double dist = start.distanceTo(hitPos);

        // Actual glowing 3D beam geometry is rendered client-side by HeroWorldEffectsRenderer;
        // emit only subtle impact sparks/smoke at the hit point instead of filling the ray with flame particles.
        if (bhr.getType() != HitResult.Type.MISS && player.tickCount % 2 == 0) {
            level.sendParticles(particle, hitPos.x, hitPos.y, hitPos.z, 2, 0.08, 0.08, 0.08, 0.02);
        }

        AABB search = player.getBoundingBox().expandTowards(look.scale(dist)).inflate(1.2);
        DamageProfile profile = entry.getDamageProfile(defaultDmg);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, search, e -> e != player && e.isAlive())) {
            if (target.getBoundingBox().inflate(0.55).clip(start, hitPos).isPresent()) {
                if (player.tickCount % 4 == 0) {
                    DamageSource src = igniteBlock ? player.damageSources().onFire() : player.damageSources().magic();
                    profile.apply(target, player, src, 0.5F);
                    if (igniteBlock) target.igniteForSeconds(3);
                }
            }
        }
    }

    public static void handleAbilityAction(ServerPlayer player, byte actionType, int param, boolean pressed) {
        HeroIteration iter = HeroTracker.iter(player);
        if (iter == null) return;
        Hero hero = iter.hero;
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);

        switch (actionType) {
            case AbilityActionPayload.ACTION_TOGGLE_MASK -> {
                if (!iter.disableMask && hero.hasProperty(player, Hero.Property.MASK_TOGGLE)) {
                    boolean next = !data.getBool("fiskheroes:mask_open");
                    data.setBool("fiskheroes:mask_open", next);
                    hero.onToggleMask(player, next);
                    if (!ModNetworking.dispatchHeroSound(player, hero, next ? "MASK_OPEN" : "MASK_CLOSE")) {
                        player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.PLAYERS, 0.8F, next ? 1.2F : 0.85F);
                    }
                    ModNetworking.syncToTracking(player);
                }
            }
            case AbilityActionPayload.ACTION_TOGGLE_FLIGHT -> {
                if (hero.hasEnabledModifier(player, Modifier.CONTROLLED_FLIGHT)
                        || hero.hasEnabledModifier(player, Modifier.FLIGHT)
                        || hero.hasEnabledModifier(player, Modifier.PROPELLED_FLIGHT)) {
                    boolean next = !data.getBool("fiskheroes:flying");
                    data.setBool("fiskheroes:flying", next);
                    if (!player.getAbilities().instabuild && !player.isSpectator()) {
                        player.getAbilities().mayfly = true;
                        player.getAbilities().flying = next;
                        player.onUpdateAbilities();
                    }
                    ModifierEntry fm = firstEnabled(player, hero, Modifier.CONTROLLED_FLIGHT, Modifier.FLIGHT, Modifier.PROPELLED_FLIGHT);
                    if (next) {
                        Vec3 m = player.getDeltaMovement();
                        player.setDeltaMovement(m.x, Math.max(0.28, m.y), m.z);
                        player.hurtMarked = true;
                        if (!ModNetworking.dispatchModifierSound(player, fm, "ENABLE", false)) {
                            player.level().playSound(null, player.blockPosition(), ModSounds.ABILITY_FLIGHT_START.get(), SoundSource.PLAYERS, 0.85F, 1.0F);
                        }
                    } else {
                        ModNetworking.dispatchModifierSound(player, fm, "DISABLE", false);
                    }
                    ModNetworking.syncToTracking(player);
                }
            }
            case AbilityActionPayload.ACTION_SCROLL_ABILITY -> {
                int delta = Integer.signum(param);
                if (delta == 0) return;
                if (hero.hasEnabledModifier(player, Modifier.SUPER_SPEED) && data.getBool("fiskheroes:speeding")) {
                    int max = Math.max(1, getMaxSpeedLevel(player, hero, data));
                    int next = Mth.clamp(data.getByte("fiskheroes:speed") + delta, 1, max);
                    data.setByte("fiskheroes:speed", (byte) next);
                    player.displayClientMessage(Component.literal("Speed Level: " + next + " / " + max).withStyle(ChatFormatting.YELLOW), true);
                    ModNetworking.syncToTracking(player);
                } else if (hero.hasEnabledModifier(player, Modifier.SIZE_MANIPULATION)) {
                    data.setByte("fiskheroes:size_state", (byte) delta);
                    ModNetworking.syncToTracking(player);
                } else if (hero.hasEnabledModifier(player, Modifier.EQUIPMENT)) {
                    ModifierEntry eq = hero.getEnabledModifier(player, Modifier.EQUIPMENT);
                    List<String> items = getEquipmentNames(eq);
                    if (!items.isEmpty()) {
                        int cur = data.getByte("fiskheroes:utility_belt_type");
                        int next = Math.floorMod(cur + delta, items.size());
                        data.setByte("fiskheroes:utility_belt_type", (byte) next);
                        player.displayClientMessage(Component.literal("Gadget: " + formatGadgetName(items.get(next))).withStyle(ChatFormatting.AQUA), true);
                        ModNetworking.syncToTracking(player);
                    }
                }
            }
            case AbilityActionPayload.ACTION_SHIELD_BLOCK -> {
                ModifierEntry sh = hero.getEnabledModifier(player, Modifier.SHIELD);
                if (sh != null && data.getBool("fiskheroes:shield")) {
                    boolean prev = data.getBool("fiskheroes:shield_blocking");
                    data.setBool("fiskheroes:shield_blocking", pressed);
                    if (prev != pressed) {
                        ModNetworking.dispatchModifierSound(player, sh, pressed ? "BLOCK_START" : "BLOCK_STOP", false);
                    }
                    ModNetworking.syncToTracking(player);
                }
            }
            case AbilityActionPayload.ACTION_RIGHT_CLICK -> {
                handleHeroRightClick(player, hero, data);
                ModNetworking.syncToTracking(player);
            }
            case AbilityActionPayload.ACTION_ABILITY_KEY -> {
                Set<String> keyIds = hero.getKeyBindsMatching(param);
                for (String keyId : keyIds) {
                    if (!hero.isKeyBindActive(player, keyId)) continue;
                    executeKeyBind(player, hero, data, keyId, pressed);
                }
                ModNetworking.syncToTracking(player);
            }
            case AbilityActionPayload.ACTION_WEB_RELEASE -> {
                EntityWebRope active = EntityWebRope.findActiveForPlayer(player);
                if (active != null) {
                    if (param != 0) {
                        active.setRappelDir(Integer.signum(param));
                    } else {
                        active.disconnect(true);
                    }
                    ModNetworking.syncToTracking(player);
                } else {
                    data.setInt("fiskheroes:web_rope_id", -1);
                }
            }
            case AbilityActionPayload.ACTION_EQUIP_WEAPON -> {
                ItemStack coreStack = HeroTracker.getHeroCore(player, hero);
                List<Hero.WeaponEntry> entries = hero.getWeaponEntries();
                if (!coreStack.isEmpty() && !entries.isEmpty()) {
                    ItemStack[] weapons = ItemHeroArmor.getWeapons(coreStack);
                    if (weapons != null && weapons.length > 0) {
                        ItemStack held = player.getMainHandItem();
                        int idx = Mth.clamp(param, 0, weapons.length - 1);
                        Hero.WeaponEntry entry = entries.get(idx);
                        ItemStack stored = weapons[idx] != null ? weapons[idx] : ItemStack.EMPTY;

                        if (held.isEmpty() && !stored.isEmpty()) {
                            // Draw stored weapon/item from suit Equipment NBT into main hand
                            player.setItemInHand(InteractionHand.MAIN_HAND, stored.copy());
                            weapons[idx] = ItemStack.EMPTY;
                            ItemHeroArmor.setWeapons(coreStack, weapons);
                            ModNetworking.dispatchHeroSound(player, hero, "WEAPON_EQUIP");
                            player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.PLAYERS, 0.7F, 1.15F);
                            hero.onTick(player);
                            ModNetworking.syncToTracking(player);
                        } else if (!held.isEmpty() && stored.isEmpty() && entry.matches(held)) {
                            // Store held weapon / Infinity Stone INTO suit Equipment NBT
                            weapons[idx] = held.copy();
                            ItemHeroArmor.setWeapons(coreStack, weapons);
                            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                            ModNetworking.dispatchHeroSound(player, hero, "WEAPON_UNEQUIP");
                            player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.PLAYERS, 0.7F, 0.85F);
                            hero.onTick(player);
                            ModNetworking.syncToTracking(player);
                        } else if (!held.isEmpty()) {
                            // Auto-match fallback for multi-slot suits (e.g. Thanos Infinity Stones)
                            int matchIdx = hero.findMatchingWeaponSlot(held, weapons);
                            if (matchIdx >= 0) {
                                weapons[matchIdx] = held.copy();
                                ItemHeroArmor.setWeapons(coreStack, weapons);
                                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                                ModNetworking.dispatchHeroSound(player, hero, "WEAPON_UNEQUIP");
                                player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.PLAYERS, 0.7F, 0.85F);
                                hero.onTick(player);
                                ModNetworking.syncToTracking(player);
                            }
                        }
                    }
                }
            }
            case AbilityActionPayload.ACTION_TOGGLE_GLIDE -> {
                ModifierEntry gl = hero.getEnabledModifier(player, Modifier.GLIDING);
                if (gl != null && !player.onGround() && !data.getBool("fiskheroes:flying")) {
                    boolean next = !data.getBool("fiskheroes:gliding");
                    data.setBool("fiskheroes:gliding", next);
                    ModNetworking.dispatchModifierSound(player, gl, next ? "ENABLE" : "DISABLE", false);
                    ModNetworking.syncToTracking(player);
                }
            }
            case AbilityActionPayload.ACTION_SELECT_BELT -> {
                ModifierEntry eq = hero.getEnabledModifier(player, Modifier.EQUIPMENT);
                if (eq != null) {
                    List<HeroSpellEquipment.EquipmentEntry> eqList = HeroSpellEquipment.getEquipment(player, hero);
                    if (!eqList.isEmpty()) {
                        byte cur = data.getByte("fiskheroes:utility_belt_type");
                        byte next = param < 0 ? (byte) -1 : (byte) Mth.clamp(param, 0, eqList.size() - 1);
                        if (cur >= 0 && next < 0) {
                            data.setByte("fiskheroes:prev_utility_belt_type", cur);
                        } else if (next >= 0) {
                            data.setByte("fiskheroes:prev_utility_belt_type", next);
                        }
                        data.setByte("fiskheroes:utility_belt_type", next);
                        ModNetworking.dispatchModifierSound(player, eq, "SWITCH", false);
                        ModNetworking.syncToTracking(player);
                    }
                }
            }
            case AbilityActionPayload.ACTION_CAST_SPELL -> {
                executeCastSpell(player, hero, data, param);
                ModNetworking.syncToTracking(player);
            }
            default -> {}
        }
    }

    private static void handleHeroRightClick(ServerPlayer player, Hero hero, HeroEntityData data) {
        // 1. Web Swinging right-click launch!
        if (hero.hasEnabledModifier(player, Modifier.WEB_SWINGING) && data.getBool("fiskheroes:web_swinging")) {
            triggerWebSwing(player, hero, data);
            return;
        }
        // 2. Aimed ranged attacks (Repulsor Blast, Energy Bolt, Energy Blast, Fireball, Cryoball, Icicles, Lightning)!
        if (data.getBool("fiskheroes:aiming")) {
            triggerRangedAttack(player, hero, data);
            return;
        }
        // 3. Utility Belt / Web Shooters gadget use!
        ModifierEntry eq = hero.getEnabledModifier(player, Modifier.EQUIPMENT);
        if (eq != null && data.getByte("fiskheroes:utility_belt_type") >= 0) {
            triggerUtilityBeltGadget(player, eq, data);
            return;
        }
        // 4. Ground Smash / Earthquake right-click!
        if (hero.hasEnabledModifier(player, Modifier.GROUND_SMASH) || hero.hasEnabledModifier(player, Modifier.EARTHQUAKE)) {
            triggerGroundSmash(player, hero, data);
        }
    }

    private static void executeKeyBind(ServerPlayer player, Hero hero, HeroEntityData data, String keyId, boolean pressed) {
        // 1. Check custom JS keyBindFunc first (e.g. Spider-Man func_WEB_SWINGING, func_WEB_WINGS)
        if (pressed) {
            Predicate<Player> jsFunc = hero.getKeyBindFuncs().get(keyId);
            if (jsFunc != null) {
                jsFunc.test(player);
                return;
            }
        }

        // 2. Check dynamic TRANSFORMATION modifiers matching this keyId (NANITE_TRANSFORM, STEEL_TRANSFORM, etc.!)
        for (ModifierEntry entry : hero.getEnabledModifiers(player)) {
            if (entry.modifier == Modifier.TRANSFORMATION && keyId.equals(entry.getString("key", ""))) {
                JsonObject t = entry.getObject("transformation");
                if (t != null && t.has("toggleData")) {
                    String toggleKey = t.get("toggleData").getAsString();
                    boolean isToggle = entry.getBoolean("isToggle", true);
                    if (isToggle) {
                        if (pressed) {
                            boolean next = !data.getBool(toggleKey);
                            data.setBool(toggleKey, next);
                            if (!ModNetworking.dispatchModifierSound(player, entry, next ? "ENABLE" : "DISABLE", false)) {
                                player.level().playSound(null, player.blockPosition(),
                                        next ? ModSounds.ABILITY_TRANSFORM_ON.get() : ModSounds.ABILITY_TRANSFORM_OFF.get(),
                                        SoundSource.PLAYERS, 0.9F, next ? 1.35F : 0.7F);
                            }
                            player.displayClientMessage(Component.literal("Transformation: " + (next ? "ON" : "OFF"))
                                    .withStyle(next ? ChatFormatting.GOLD : ChatFormatting.GRAY), true);
                        }
                    } else {
                        data.setBool(toggleKey, pressed);
                    }
                    return;
                }
            }
        }

        switch (keyId) {
            case "SUPER_SPEED" -> {
                ModifierEntry ss = hero.getEnabledModifier(player, Modifier.SUPER_SPEED);
                if (pressed && ss != null) {
                    boolean next = !data.getBool("fiskheroes:speeding");
                    data.setBool("fiskheroes:speeding", next);
                    if (!ModNetworking.dispatchModifierSound(player, ss, next ? "ENABLE" : "DISABLE", false)) {
                        player.level().playSound(null, player.blockPosition(),
                                next ? ModSounds.ABILITY_SPEED_START.get() : ModSounds.ABILITY_SPEED_STOP.get(),
                                SoundSource.PLAYERS, 0.8F, next ? 1.3F : 0.85F);
                    }
                    player.displayClientMessage(Component.literal("Super-Speed: " + (next ? "ON" : "OFF"))
                            .withStyle(next ? ChatFormatting.YELLOW : ChatFormatting.GRAY), true);
                }
            }
            case "SLOW_MOTION" -> {
                ModifierEntry sm = hero.getEnabledModifier(player, Modifier.SLOW_MOTION);
                if (sm != null) {
                    boolean prev = data.getBool("fiskheroes:slow_motion");
                    boolean next = sm.getBoolean("isToggle", true) ? (pressed ? !prev : prev) : pressed;
                    data.setBool("fiskheroes:slow_motion", next);
                    if (prev != next) {
                        ModNetworking.dispatchModifierSound(player, sm, next ? "ENABLE" : "DISABLE", false);
                        ModNetworking.syncToTracking(player);
                        SlowMotionHandler.updateTickRate(player.server);
                        if (sm.getBoolean("isToggle", true)) {
                            player.displayClientMessage(Component.literal("Slow-Motion: " + (next ? "ON" : "OFF"))
                                    .withStyle(next ? ChatFormatting.AQUA : ChatFormatting.GRAY), true);
                        }
                    }
                }
            }
            case "INTANGIBILITY" -> {
                ModifierEntry intang = hero.getEnabledModifier(player, Modifier.INTANGIBILITY);
                if (intang != null) {
                    boolean isToggle = intang.getBoolean("isToggle", true);
                    boolean prev = data.getBool("fiskheroes:intangible");
                    boolean next = isToggle ? (pressed ? !prev : prev) : pressed;
                    if (prev != next) {
                        data.setBool("fiskheroes:intangible", next);
                        if (!ModNetworking.dispatchModifierSound(player, intang, next ? "ENABLE" : "DISABLE", false)) {
                            player.level().playSound(null, player.blockPosition(), ModSounds.ABILITY_PHASE_TOGGLE.get(), SoundSource.PLAYERS, 0.8F, next ? 1.25F : 0.75F);
                        }
                        if (isToggle) {
                            player.displayClientMessage(Component.literal("Intangibility: " + (next ? "ON" : "OFF"))
                                    .withStyle(next ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GRAY), true);
                        }
                        ModNetworking.syncToTracking(player);
                    }
                }
            }
            case "INVISIBILITY" -> {
                ModifierEntry invis = hero.getEnabledModifier(player, Modifier.INVISIBILITY);
                if (pressed && invis != null) {
                    boolean next = !data.getBool("fiskheroes:invisible");
                    data.setBool("fiskheroes:invisible", next);
                    if (!ModNetworking.dispatchModifierSound(player, invis, next ? "ENABLE" : "DISABLE", false)) {
                        player.level().playSound(null, player.blockPosition(), ModSounds.ABILITY_PHASE_TOGGLE.get(), SoundSource.PLAYERS, 0.8F, next ? 1.4F : 0.7F);
                    }
                    player.displayClientMessage(Component.literal("Invisibility: " + (next ? "ON" : "OFF"))
                            .withStyle(next ? ChatFormatting.AQUA : ChatFormatting.GRAY), true);
                }
            }
            case "SHADOWFORM" -> {
                ModifierEntry sf = hero.getEnabledModifier(player, Modifier.SHADOWFORM);
                if (pressed && sf != null) {
                    boolean next = !data.getBool("fiskheroes:shadowform");
                    data.setBool("fiskheroes:shadowform", next);
                    ModNetworking.dispatchModifierSound(player, sf, next ? "ENABLE" : "DISABLE", false);
                }
            }
            case "SHADOWDOME" -> {
                if (pressed && hero.hasEnabledModifier(player, Modifier.SHADOWDOME)) {
                    triggerShadowDome(player, data);
                }
            }
            case "HOVER" -> {
                if (pressed && hero.hasEnabledModifier(player, Modifier.HOVER)) {
                    data.setBool("fiskheroes:hovering", !data.getBool("fiskheroes:hovering"));
                }
            }
            case "GLIDING" -> {
                ModifierEntry gl = hero.getEnabledModifier(player, Modifier.GLIDING);
                if (pressed && gl != null) {
                    boolean next = !data.getBool("fiskheroes:gliding");
                    data.setBool("fiskheroes:gliding", next);
                    ModNetworking.dispatchModifierSound(player, gl, next ? "ENABLE" : "DISABLE", false);
                }
            }
            case "SHIELD" -> {
                ModifierEntry sh = hero.getEnabledModifier(player, Modifier.SHIELD);
                if (sh != null) {
                    if (sh.getBoolean("isToggle", true)) {
                        if (pressed) {
                            boolean next = !data.getBool("fiskheroes:shield");
                            data.setBool("fiskheroes:shield", next);
                            if (!next) data.setBool("fiskheroes:shield_blocking", false);
                            if (!ModNetworking.dispatchModifierSound(player, sh, next ? "ENABLE" : "DISABLE", false)) {
                                player.level().playSound(null, player.blockPosition(), ModSounds.ABILITY_SHIELD_TOGGLE.get(), SoundSource.PLAYERS, 0.85F, next ? 1.2F : 0.85F);
                            }
                        }
                    } else {
                        boolean prev = data.getBool("fiskheroes:shield");
                        data.setBool("fiskheroes:shield", pressed);
                        data.setBool("fiskheroes:shield_blocking", pressed);
                        if (prev != pressed && !ModNetworking.dispatchModifierSound(player, sh, pressed ? "ENABLE" : "DISABLE", false)) {
                            player.level().playSound(null, player.blockPosition(), ModSounds.ABILITY_SHIELD_TOGGLE.get(), SoundSource.PLAYERS, 0.85F, pressed ? 1.2F : 0.85F);
                        }
                    }
                }
            }
            case "BLADE" -> {
                ModifierEntry bl = hero.getEnabledModifier(player, Modifier.BLADE);
                if (bl != null) {
                    if (bl.getBoolean("isToggle", true)) {
                        if (pressed) {
                            boolean next = !data.getBool("fiskheroes:blade");
                            data.setBool("fiskheroes:blade", next);
                            if (!ModNetworking.dispatchModifierSound(player, bl, next ? "ENABLE" : "DISABLE", false)) {
                                player.level().playSound(null, player.blockPosition(), ModSounds.ABILITY_BLADE_TOGGLE.get(), SoundSource.PLAYERS, 0.85F, next ? 1.3F : 0.8F);
                            }
                        }
                    } else {
                        boolean prev = data.getBool("fiskheroes:blade");
                        data.setBool("fiskheroes:blade", pressed);
                        if (prev != pressed && !ModNetworking.dispatchModifierSound(player, bl, pressed ? "ENABLE" : "DISABLE", false)) {
                            player.level().playSound(null, player.blockPosition(), ModSounds.ABILITY_BLADE_TOGGLE.get(), SoundSource.PLAYERS, 0.85F, pressed ? 1.3F : 0.8F);
                        }
                    }
                }
            }
            case "CHARGED_PUNCH" -> {
                if (pressed && hero.hasEnabledModifier(player, Modifier.CHARGED_PUNCH)) {
                    data.setBool("fiskheroes:punchmode", !data.getBool("fiskheroes:punchmode"));
                }
            }
            case "HEAT_VISION" -> {
                ModifierEntry e = hero.getEnabledModifier(player, Modifier.HEAT_VISION);
                if (e != null) {
                    boolean prev = data.getBool("fiskheroes:heat_vision");
                    boolean next = e.getBoolean("isToggle", false) ? (pressed ? !prev : prev) : pressed;
                    data.setBool("fiskheroes:heat_vision", next);
                    if (prev != next) {
                        ModNetworking.dispatchModifierSound(player, e, next ? "ENABLE" : "DISABLE", next);
                        if (next) ModNetworking.dispatchModifierSound(player, e, "BEAM_AMBIENT", true);
                    }
                }
            }
            case "ENERGY_PROJECTION" -> {
                ModifierEntry e = hero.getEnabledModifier(player, Modifier.ENERGY_PROJECTION);
                if (e != null) {
                    boolean prev = data.getBool("fiskheroes:energy_projection");
                    boolean next = e.getBoolean("isToggle", false) ? (pressed ? !prev : prev) : pressed;
                    data.setBool("fiskheroes:energy_projection", next);
                    if (prev != next) {
                        ModNetworking.dispatchModifierSound(player, e, next ? "ENABLE" : "DISABLE", next);
                        if (next) ModNetworking.dispatchModifierSound(player, e, "BEAM_AMBIENT", true);
                    }
                }
            }
            case "CHARGED_BEAM" -> {
                ModifierEntry e = hero.getEnabledModifier(player, Modifier.CHARGED_BEAM);
                if (e != null) {
                    boolean prev = data.getBool("fiskheroes:beam_charging");
                    boolean next = e.getBoolean("isToggle", false) ? (pressed ? !prev : prev) : pressed;
                    data.setBool("fiskheroes:beam_charging", next);
                    if (prev && !next && data.getFloat("fiskheroes:beam_shooting") > 0.0F) {
                        ModNetworking.dispatchModifierSound(player, e, "SHOOT_STOP", false);
                    }
                }
            }
            case "CHARGE_ENERGY" -> {
                if (hero.hasEnabledModifier(player, Modifier.ENERGY_MANIPULATION)) {
                    data.setBool("fiskheroes:energy_charging", pressed);
                }
            }
            case "CHARGE_ICE" -> {
                if (hero.hasEnabledModifier(player, Modifier.CRYO_CHARGE)) {
                    data.setBool("fiskheroes:cryo_charging", pressed);
                }
            }
            case "SONIC_WAVES" -> {
                ModifierEntry sw = hero.getEnabledModifier(player, Modifier.SONIC_WAVES);
                if (sw != null) {
                    boolean prev = data.getBool("fiskheroes:sonic_waves");
                    data.setBool("fiskheroes:sonic_waves", pressed);
                    if (prev != pressed) {
                        ModNetworking.dispatchModifierSound(player, sw, pressed ? "ENABLE" : "DISABLE", pressed);
                    }
                }
            }
            case "TELEKINESIS" -> {
                if (hero.hasEnabledModifier(player, Modifier.TELEKINESIS)) {
                    data.setBool("fiskheroes:telekinesis", pressed);
                }
            }
            case "GRAVITY_MANIPULATION" -> {
                if (hero.hasEnabledModifier(player, Modifier.GRAVITY_MANIPULATION)) {
                    data.setBool("fiskheroes:gravity_manip", pressed);
                }
            }
            case "AIM" -> {
                // Authentic FiskHeroes: holding AIM raises arm; Right-Click fires!
                boolean prev = data.getBool("fiskheroes:aiming");
                data.setBool("fiskheroes:aiming", pressed);
                if (prev != pressed) {
                    ModNetworking.dispatchHeroSound(player, hero, pressed ? "AIM_START" : "AIM_STOP");
                }
            }
            case "UTILITY_BELT" -> {
                ModifierEntry eq = hero.getEnabledModifier(player, Modifier.EQUIPMENT);
                if (pressed && eq != null) {
                    List<String> items = getEquipmentNames(eq);
                    if (!items.isEmpty()) {
                        byte cur = data.getByte("fiskheroes:utility_belt_type");
                        byte next = cur < 0 ? 0 : (byte) -1;
                        data.setByte("fiskheroes:utility_belt_type", next);
                        String msg = next >= 0 ? "Equipped: " + formatGadgetName(items.get(next)) + " (Right-Click to use, Scroll to switch)" : "Utility Belt holstered";
                        player.displayClientMessage(Component.literal(msg).withStyle(next >= 0 ? ChatFormatting.AQUA : ChatFormatting.GRAY), true);
                    }
                }
            }
            case "TELEPORT" -> {
                if (pressed) triggerTeleport(player, hero, data);
            }
            case "WEB_ZIP" -> {
                if (pressed) triggerWebZip(player, hero, data);
            }
            case "WEB_SWINGING" -> {
                if (pressed && hero.hasEnabledModifier(player, Modifier.WEB_SWINGING)) {
                    boolean next = !data.getBool("fiskheroes:web_swinging");
                    data.setBool("fiskheroes:web_swinging", next);
                    if (!next) {
                        EntityWebRope active = EntityWebRope.findActiveForPlayer(player);
                        if (active != null) {
                            active.disconnect(false);
                        }
                    }
                    player.displayClientMessage(Component.literal("Web-Swinging: " + (next ? "ON (Right-Click to swing, Space to release)" : "OFF"))
                            .withStyle(next ? ChatFormatting.AQUA : ChatFormatting.GRAY), true);
                }
            }
            case "GROUND_SMASH", "EARTHQUAKE" -> {
                if (pressed) triggerGroundSmash(player, hero, data);
            }
            case "SIZE_MANIPULATION" -> {
                if (pressed) {
                    ModifierEntry sizeMod = hero.getEnabledModifier(player, Modifier.SIZE_MANIPULATION);
                    if (sizeMod != null) {
                        float cur = data.getFloat("fiskheroes:scale");
                        float min = sizeMod.getFloat("minSize", 0.5F);
                        float max = sizeMod.getFloat("maxSize", 1.0F);
                        float mid = (min + max) * 0.5F;
                        byte dir = (byte) (cur > mid ? -1 : 1);
                        data.setByte("fiskheroes:size_state", dir);
                        if (!ModNetworking.dispatchModifierSound(player, sizeMod, dir > 0 ? "GROW" : "SHRINK", false)) {
                            player.level().playSound(null, player.blockPosition(), ModSounds.ABILITY_SIZE_CHANGE.get(), SoundSource.PLAYERS, 0.85F, dir > 0 ? 0.7F : 1.5F);
                        }
                    }
                }
            }
            case "LIGHTNING_CAST" -> {
                if (pressed) triggerLightningCast(player, hero, data);
            }
            case "SENTRY_MODE" -> {
                if (pressed && hero.hasEnabledModifier(player, Modifier.SENTRY_MODE)) {
                    // Authentic 5-tick suit open sequence (spawns Sentry at tick 5)
                    data.setBool("fiskheroes:suit_open", !data.getBool("fiskheroes:suit_open"));
                }
            }
            case "SHIELD_THROW", "SHIELD_THROWING" -> {
                if (pressed && hero.hasEnabledModifier(player, Modifier.SHIELD_THROWING)) {
                    triggerShieldThrow(player, data);
                }
            }
            case "SHOOT_SPIKES" -> {
                if (pressed) triggerRangedAttack(player, hero, data);
            }
            default -> {
                if (pressed) {
                    triggerRangedAttack(player, hero, data);
                }
            }
        }
    }

    private static List<String> getEquipmentNames(ModifierEntry eq) {
        if (eq == null) return List.of();
        JsonObject obj = eq.getObject("equipment");
        if (obj == null) return List.of();
        return new ArrayList<>(obj.keySet());
    }

    private static String formatGadgetName(String raw) {
        String s = raw.contains(":") ? raw.substring(raw.indexOf(':') + 1) : raw;
        return s.replace('_', ' ');
    }

    private static void executeCastSpell(ServerPlayer player, Hero hero, HeroEntityData data, int spellOrdinal) {
        HeroSpellEquipment.SpellType type = HeroSpellEquipment.SpellType.byOrdinal(spellOrdinal);
        if (type == null) return;
        List<HeroSpellEquipment.SpellEntry> spells = HeroSpellEquipment.getSpells(player, hero);
        HeroSpellEquipment.SpellEntry entry = null;
        for (HeroSpellEquipment.SpellEntry s : spells) {
            if (s.type() == type) {
                entry = s;
                break;
            }
        }
        if (entry == null) return;

        String cdKey = "spell_" + type.ordinalIdx;
        if (data.getCooldown(cdKey) > 0) return;
        data.setCooldown(cdKey, entry.maxCooldown());

        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        ModifierEntry spellMod = hero.getEnabledModifier(player, Modifier.SPELLCASTING);
        if (spellMod != null) {
            ModNetworking.dispatchModifierSound(player, spellMod, "CAST", false);
        }

        switch (type) {
            case EARTH_SWALLOWING -> {
                Vec3 target = eye.add(look.scale(14.0));
                BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(32.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                if (hit.getType() != HitResult.Type.MISS) target = hit.getLocation();
                level.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, target.x, target.y + 0.3, target.z, 55, 3.0, 0.5, 3.0, 0.04);
                AABB area = AABB.ofSize(target, 10.0, 6.0, 10.0);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area, t -> t != player && t.isAlive())) {
                    e.hurt(player.damageSources().magic(), Math.max(6.0F, entry.damage()));
                    e.setDeltaMovement(0.0, -0.7, 0.0);
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 3));
                    e.hurtMarked = true;
                }
                level.playSound(null, BlockPos.containing(target), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.0F, 0.5F);
            }
            case ATMOSPHERIC -> {
                level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 1.0, player.getZ(), 45, 2.5, 1.2, 2.5, 0.15);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(7.5), t -> t != player && t.isAlive())) {
                    Vec3 push = e.position().subtract(player.position()).normalize().scale(1.6).add(0.0, 0.55, 0.0);
                    e.setDeltaMovement(push);
                    e.hurt(player.damageSources().magic(), Math.max(2.0F, entry.damage()));
                    e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 20, 0));
                    e.hurtMarked = true;
                }
                level.playSound(null, player.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 1.0F, 1.2F);
            }
            case DUPLICATION -> {
                level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 60, 2.5, 1.5, 2.5, 0.2);
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200, 1));
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 1));
                player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 120, 0, false, false));
                level.playSound(null, player.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1.0F, 1.0F);
            }
            case WHIP -> {
                double maxLen = 11.0;
                for (double d = 1.0; d <= maxLen; d += 0.65) {
                    Vec3 p = eye.add(look.scale(d));
                    level.sendParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 2, 0.06, 0.06, 0.06, 0.01);
                }
                AABB sweep = player.getBoundingBox().expandTowards(look.scale(maxLen)).inflate(1.25);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, sweep, t -> t != player && t.isAlive())) {
                    if (e.getBoundingBox().inflate(0.75).clip(eye, eye.add(look.scale(maxLen))).isPresent()) {
                        e.hurt(player.damageSources().magic(), Math.max(5.0F, entry.damage()));
                        e.igniteForSeconds(3);
                        Vec3 pull = player.position().subtract(e.position()).normalize().scale(0.85).add(0.0, 0.3, 0.0);
                        e.setDeltaMovement(pull);
                        e.hurtMarked = true;
                    }
                }
                level.playSound(null, player.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.9F, 1.35F);
            }
            case BLINDNESS -> {
                level.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 1.0, player.getZ(), 50, 3.5, 1.5, 3.5, 0.05);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(9.0), t -> t != player && t.isAlive())) {
                    e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 140, 0));
                    e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 140, 0));
                }
                level.playSound(null, player.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 0.8F, 1.6F);
            }
            case DRONES -> {
                int count = 5;
                for (int i = 0; i < count; i++) {
                    float yawOff = (i - 2) * 14.0F;
                    EntityEnergyBolt bolt = new EntityEnergyBolt(level, player, Math.max(4.0F, entry.damage()), 0xFF8800, false);
                    bolt.setPos(player.getX(), player.getEyeY() + 0.3, player.getZ());
                    bolt.shootFromRotation(player, player.getXRot() - 4.0F, player.getYRot() + yawOff, 0.0F, 2.2F, 0.8F);
                    level.addFreshEntity(bolt);
                }
                level.playSound(null, player.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.0F, 1.15F);
            }
        }
    }

    private static void triggerUtilityBeltGadget(ServerPlayer player, ModifierEntry eq, HeroEntityData data) {
        if (data.getCooldown("gadget") > 0) return;
        Hero hero = HeroTracker.get(player);
        List<HeroSpellEquipment.EquipmentEntry> items = HeroSpellEquipment.getEquipment(player, hero);
        int idx = data.getByte("fiskheroes:utility_belt_type");
        if (idx < 0 || idx >= items.size()) return;
        HeroSpellEquipment.EquipmentType type = items.get(idx).type();
        data.setCooldown("gadget", 12);

        ServerLevel level = player.serverLevel();
        switch (type) {
            case SMOKE_PELLET -> {
                level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, player.getX(), player.getY() + 0.5, player.getZ(), 45, 2.5, 1.2, 2.5, 0.02);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(5.0), t -> t != player)) {
                    e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 0));
                }
                level.playSound(null, player.blockPosition(), ModSounds.ENTITY_SMOKEBOMB_FIZZ.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
            }
            case FREEZE_GRENADE -> {
                EntityColdBall cold = new EntityColdBall(level, player, 4.0F);
                cold.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                cold.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.8F, 0.5F);
                level.addFreshEntity(cold);
                level.playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.9F, 1.4F);
            }
            case GRENADE -> {
                EntityFireBlast bomb = new EntityFireBlast(level, player, 8.0F, 3.0F);
                bomb.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                bomb.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.6F, 0.5F);
                level.addFreshEntity(bomb);
                level.playSound(null, player.blockPosition(), SoundEvents.TNT_PRIMED, SoundSource.PLAYERS, 0.9F, 1.2F);
            }
            case STICKY_WEB, IMPACT_WEB, RAPID_WEBS, RICOCHET_WEB -> {
                int shots = type == HeroSpellEquipment.EquipmentType.RAPID_WEBS ? 3 : 1;
                float dmg = type == HeroSpellEquipment.EquipmentType.IMPACT_WEB ? 6.0F : 4.0F;
                for (int i = 0; i < shots; i++) {
                    EntityEnergyBolt web = new EntityEnergyBolt(level, player, dmg, 0xEEEEEE, false);
                    web.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                    web.shootFromRotation(player, player.getXRot(), player.getYRot() + (i - (shots - 1) * 0.5F) * 5.0F, 0.0F, 2.7F, 0.5F);
                    level.addFreshEntity(web);
                }
                level.playSound(null, player.blockPosition(), SoundEvents.FISHING_BOBBER_THROW, SoundSource.PLAYERS, 0.9F, 1.5F);
            }
            default -> {
                EntityBullet proj = new EntityBullet(level, player, 7.0F);
                proj.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                proj.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 2.8F, 0.4F);
                level.addFreshEntity(proj);
                level.playSound(null, player.blockPosition(), ModSounds.ITEM_BOW_SHOOT.get(), SoundSource.PLAYERS, 0.9F, 1.2F);
            }
        }
    }

    private static void triggerShadowDome(ServerPlayer player, HeroEntityData data) {
        if (data.getCooldown("shadowdome") > 0) return;
        data.setCooldown("shadowdome", 60);
        ServerLevel level = player.serverLevel();
        level.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 1.0, player.getZ(), 60, 4.0, 2.0, 4.0, 0.03);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(9.0), t -> t != player)) {
            e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 140, 0));
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1));
        }
        level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_STARE, SoundSource.PLAYERS, 0.8F, 0.6F);
    }

    private static void deployIronManSentry(ServerPlayer player, HeroEntityData data) {
        ServerLevel level = player.serverLevel();
        EntityIronManSentry sentry = ModEntities.IRON_MAN_SENTRY.get().create(level);
        if (sentry == null) return;

        sentry.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        sentry.setOwner(player);

        for (EquipmentSlot slot : HeroTracker.ARMOR_SLOTS) {
            ItemStack worn = player.getItemBySlot(slot);
            if (!worn.isEmpty()) {
                sentry.setItemSlot(slot, worn.copy());
                player.setItemSlot(slot, ItemStack.EMPTY);
            }
        }

        // Step player cleanly backwards out of the suit (matches original ModifierSentryMode!)
        Vec3 back = player.getLookAngle().multiply(1, 0, 1).normalize().scale(-0.55);
        player.setDeltaMovement(back.x, 0.15, back.z);
        player.hurtMarked = true;

        level.addFreshEntity(sentry);
        level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.PLAYERS, 1.0F, 0.9F);
        player.displayClientMessage(Component.literal("Sentry Mode deployed! Right-click suit to re-enter.")
                .withStyle(ChatFormatting.GOLD), true);
    }

    private static void triggerShieldThrow(ServerPlayer player, HeroEntityData data) {
        if (data.getCooldown("shield_throw") > 0) return;
        data.setCooldown("shield_throw", 20);
        ServerLevel level = player.serverLevel();

        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        ItemStack toThrow;
        if (main.is(ModItems.CAPTAIN_AMERICAS_SHIELD.get())) {
            toThrow = main.copy();
            if (!player.getAbilities().instabuild) player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        } else if (off.is(ModItems.CAPTAIN_AMERICAS_SHIELD.get())) {
            toThrow = off.copy();
            if (!player.getAbilities().instabuild) player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        } else {
            toThrow = new ItemStack(ModItems.CAPTAIN_AMERICAS_SHIELD.get());
        }

        EntityThrownShield shield = new EntityThrownShield(level, player, toThrow);
        shield.setPos(player.getX(), player.getEyeY() - 0.15, player.getZ());
        shield.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 2.0F, 0.4F);
        level.addFreshEntity(shield);
        level.playSound(null, player.blockPosition(), ModSounds.ITEM_SHIELD_THROW.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    private static void triggerRangedAttack(ServerPlayer player, Hero hero, HeroEntityData data) {
        if (data.getCooldown("ranged_attack") > 0) return;
        ModifierEntry entry = firstEnabled(player, hero,
                Modifier.REPULSOR_BLAST, Modifier.ENERGY_BLAST, Modifier.ENERGY_BOLT,
                Modifier.FIREBALL, Modifier.LIGHTNING_CAST, Modifier.CRYOBALL, Modifier.ICICLES, Modifier.SPIKE_BURST);
        if (entry == null) return;

        if (entry.modifier == Modifier.LIGHTNING_CAST) {
            triggerLightningCast(player, hero, data);
            return;
        }

        int cooldown = Math.max(5, entry.getInt("cooldownTime", 18));
        data.setCooldown("ranged_attack", cooldown);

        ServerLevel level = player.serverLevel();
        DamageProfile profile = entry.getDamageProfile(10.0F);
        float dmg = Math.max(4.0F, profile.getDamage());

        if (entry.modifier == Modifier.FIREBALL) {
            float radius = entry.getFloat("radius", 2.0F);
            EntityFireBlast fire = new EntityFireBlast(level, player, dmg, radius);
            fire.setPos(player.getX(), player.getEyeY() - 0.12, player.getZ());
            fire.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 2.3F, 0.5F);
            level.addFreshEntity(fire);
            if (!ModNetworking.dispatchModifierSound(player, entry, "SHOOT", false)) {
                level.playSound(null, player.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.9F, 1.0F);
            }
        } else if (entry.modifier == Modifier.CRYOBALL || entry.modifier == Modifier.ICICLES) {
            EntityColdBall cold = new EntityColdBall(level, player, dmg);
            cold.setPos(player.getX(), player.getEyeY() - 0.12, player.getZ());
            cold.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 2.4F, 0.4F);
            level.addFreshEntity(cold);
            if (!ModNetworking.dispatchModifierSound(player, entry, "SHOOT", false)) {
                level.playSound(null, player.blockPosition(), ModSounds.ENTITY_ICICLE_IMPACT.get(), SoundSource.PLAYERS, 0.85F, 1.2F);
            }
        } else {
            boolean explosive = entry.modifier == Modifier.ENERGY_BLAST;
            int color = entry.modifier == Modifier.REPULSOR_BLAST ? 0xFFC462
                    : entry.modifier == Modifier.SPIKE_BURST ? 0xDDCCAA
                    : 0x55DDFF;
            EntityEnergyBolt bolt = new EntityEnergyBolt(level, player, dmg, color, explosive);
            bolt.setPos(player.getX(), player.getEyeY() - 0.12, player.getZ());
            bolt.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 2.9F, 0.35F);
            level.addFreshEntity(bolt);
            if (!ModNetworking.dispatchModifierSound(player, entry, "SHOOT", false)) {
                level.playSound(null, player.blockPosition(), ModSounds.ABILITY_REPULSOR.get(), SoundSource.PLAYERS, 0.9F, entry.modifier == Modifier.REPULSOR_BLAST ? 1.25F : 1.45F);
            }
        }
    }

    private static void triggerLightningCast(ServerPlayer player, Hero hero, HeroEntityData data) {
        ModifierEntry entry = hero.getEnabledModifier(player, Modifier.LIGHTNING_CAST);
        if (entry == null || data.getCooldown("lightning_cast") > 0) return;
        data.setCooldown("lightning_cast", Math.max(10, entry.getInt("cooldownTime", 20)));
        ServerLevel level = player.serverLevel();
        double range = entry.getFloat("range", 48.0F);
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().scale(range));
        BlockHitResult bhr = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 targetPos = bhr.getLocation();
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(targetPos);
            bolt.setCause(player);
            level.addFreshEntity(bolt);
            ModNetworking.dispatchModifierSound(player, entry, "CAST", false);
        }
    }

    private static void triggerTeleport(ServerPlayer player, Hero hero, HeroEntityData data) {
        ModifierEntry entry = hero.getEnabledModifier(player, Modifier.TELEPORTATION);
        if (entry == null || data.getCooldown("teleport") > 0) return;
        data.setCooldown("teleport", 15);
        if (entry.getBoolean("canReachMoon", false) && player.getXRot() < -75.0F) {
            var targetDim = player.level().dimension() == ModDimensions.MOON ? Level.OVERWORLD : ModDimensions.MOON;
            if (ModDimensions.teleportToDimension(player, targetDim)) {
                player.displayClientMessage(Component.literal(targetDim == ModDimensions.MOON
                        ? "Teleported to The Moon!" : "Returned to the Overworld!").withStyle(ChatFormatting.AQUA), true);
                return;
            }
        }
        ServerLevel level = player.serverLevel();
        double range = Math.min(128.0, entry.getFloat("range", 64.0F));
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().scale(range));
        BlockHitResult bhr = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 dest = bhr.getType() != HitResult.Type.MISS
                ? bhr.getLocation().add(Vec3.atLowerCornerOf(bhr.getDirection().getNormal()).scale(0.8))
                : end;
        level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 20, 0.4, 0.8, 0.4, 0.1);
        player.teleportTo(dest.x, dest.y, dest.z);
        player.resetFallDistance();
        level.sendParticles(ParticleTypes.PORTAL, dest.x, dest.y + 1.0, dest.z, 20, 0.4, 0.8, 0.4, 0.1);
        if (!ModNetworking.dispatchModifierSound(player, entry, "TELEPORT", false)) {
            level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
        }
    }

    private static void triggerWebSwing(ServerPlayer player, Hero hero, HeroEntityData data) {
        if (data.getCooldown("web_swing") > 0) return;
        data.setCooldown("web_swing", 6);
        ServerLevel level = player.serverLevel();

        // If already attached to a rope, release with slingshot before firing the next web!
        EntityWebRope existing = EntityWebRope.findActiveForPlayer(player);
        if (existing != null) {
            existing.disconnect(true);
        }

        EntityWebRope rope = new EntityWebRope(level, player, false);
        rope.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 4.5F, 0.02F);
        level.addFreshEntity(rope);
        data.setInt("fiskheroes:web_rope_id", rope.getId());
        ModifierEntry ws = hero.getEnabledModifier(player, Modifier.WEB_SWINGING);
        if (ws == null || !ModNetworking.dispatchModifierSound(player, ws, "SHOOT", false)) {
            level.playSound(null, player.blockPosition(), ModSounds.ABILITY_WEB_SHOOT.get(), SoundSource.PLAYERS, 0.9F, 1.45F);
        }
    }

    private static void triggerWebZip(ServerPlayer player, Hero hero, HeroEntityData data) {
        ModifierEntry entry = firstEnabled(player, hero, Modifier.WEB_ZIP, Modifier.WEB_SWINGING);
        if (entry == null || data.getCooldown("web_zip") > 0) return;
        data.setCooldown("web_zip", Math.max(8, entry.getInt("cooldownTime", 15)));
        ServerLevel level = player.serverLevel();

        EntityWebRope rope = new EntityWebRope(level, player, true);
        rope.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 4.5F, 0.02F);
        level.addFreshEntity(rope);
        data.setInt("fiskheroes:web_rope_id", rope.getId());
        if (!ModNetworking.dispatchModifierSound(player, entry, "SHOOT", false)) {
            level.playSound(null, player.blockPosition(), ModSounds.ABILITY_WEB_SHOOT.get(), SoundSource.PLAYERS, 0.9F, 1.65F);
        }
    }

    private static void triggerGroundSmash(ServerPlayer player, Hero hero, HeroEntityData data) {
        ModifierEntry entry = firstEnabled(player, hero, Modifier.GROUND_SMASH, Modifier.EARTHQUAKE);
        if (entry == null || data.getCooldown("ground_smash") > 0) return;
        data.setCooldown("ground_smash", Math.max(20, entry.getInt("cooldownTime", 40)));
        ServerLevel level = player.serverLevel();
        float radius = Math.min(16.0F, entry.getFloat("radius", 5.0F));
        float kb = entry.getFloat("knockback", 2.0F);
        DamageProfile profile = entry.getDamageProfile(12.0F);
        AABB box = player.getBoundingBox().inflate(radius);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box, e -> e != player && e.isAlive())) {
            profile.apply(target, player, player.damageSources().playerAttack(player), 1.0F);
            Vec3 dir = target.position().subtract(player.position()).normalize();
            target.push(dir.x * kb * 0.6, 0.45 * kb * 0.4, dir.z * kb * 0.6);
            target.hurtMarked = true;
        }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, player.getX(), player.getY() + 0.2, player.getZ(), 2, radius * 0.2, 0.2, radius * 0.2, 0.0);
        level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.2F, 0.8F);
    }

    private static ModifierEntry firstEnabled(LivingEntity entity, Hero hero, Modifier... mods) {
        for (Modifier m : mods) {
            ModifierEntry e = hero.getEnabledModifier(entity, m);
            if (e != null) return e;
        }
        return null;
    }

    public static int getMaxSpeedLevel(LivingEntity entity, Hero hero, HeroEntityData data) {
        AttributeProfile prof = hero.getAttributeProfile(entity);
        int baseLevels = (int) Math.floor(prof.compute(ArmorAttribute.BASE_SPEED_LEVELS, 0.0, hero.getEffectiveTier(entity)));
        int naturalLevels = data.getByte("fiskheroes:speed_experience_level");
        int vel9Bonus = data.getVelocity9Ticks() > 0 ? 3 : 0;
        return Math.max(1, baseLevels + naturalLevels + vel9Bonus);
    }

    private static void applySuitAttributes(Player player, Hero hero, HeroEntityData data) {
        AttributeProfile prof = hero.getAttributeProfile(player);
        Tier tier = hero.getEffectiveTier(player);

        double bonusHealth = prof.compute(ArmorAttribute.MAX_HEALTH, 0.0, tier);
        setModifier(player, Attributes.MAX_HEALTH, ATTR_HEALTH, bonusHealth, AttributeModifier.Operation.ADD_VALUE);

        double baseSpeedBonus = prof.compute(ArmorAttribute.BASE_SPEED, 1.0, tier) - 1.0;
        double sprintBonus = player.isSprinting() ? (prof.compute(ArmorAttribute.SPRINT_SPEED, 1.0, tier) - 1.0) : 0.0;
        double speedsterBonus = 0.0;
        if (hero.hasEnabledModifier(player, Modifier.SUPER_SPEED) && data.getBool("fiskheroes:speeding")) {
            int speedLvl = Math.max(1, data.getByte("fiskheroes:speed"));
            speedsterBonus = speedLvl * 0.45;
        } else if (data.getVelocity9Ticks() > 0) {
            speedsterBonus = 1.5;
        }
        setModifier(player, Attributes.MOVEMENT_SPEED, ATTR_SPEED, baseSpeedBonus + sprintBonus + speedsterBonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

        double jumpBonus = prof.compute(ArmorAttribute.JUMP_HEIGHT, 0.0, tier);
        setModifier(player, Attributes.JUMP_STRENGTH, ATTR_JUMP, jumpBonus * 0.14, AttributeModifier.Operation.ADD_VALUE);

        double fallRes = prof.compute(ArmorAttribute.FALL_RESISTANCE, 0.0, tier);
        setModifier(player, Attributes.SAFE_FALL_DISTANCE, ATTR_SAFE_FALL, fallRes * 2.0, AttributeModifier.Operation.ADD_VALUE);

        double stepBonus = prof.compute(ArmorAttribute.STEP_HEIGHT, 0.0, tier);
        if (data.getBool("fiskheroes:speeding")) stepBonus = Math.max(stepBonus, 0.6);
        setModifier(player, Attributes.STEP_HEIGHT, ATTR_STEP, stepBonus, AttributeModifier.Operation.ADD_VALUE);

        double reachBonus = prof.compute(ArmorAttribute.REACH_DISTANCE, 0.0, tier);
        setModifier(player, Attributes.ENTITY_INTERACTION_RANGE, ATTR_REACH_ENTITY, reachBonus, AttributeModifier.Operation.ADD_VALUE);
        setModifier(player, Attributes.BLOCK_INTERACTION_RANGE, ATTR_REACH_BLOCK, reachBonus, AttributeModifier.Operation.ADD_VALUE);

        double kbBonus = prof.compute(ArmorAttribute.KNOCKBACK, 0.0, tier);
        setModifier(player, Attributes.ATTACK_KNOCKBACK, ATTR_KNOCKBACK, kbBonus, AttributeModifier.Operation.ADD_VALUE);

        boolean emptyHand = player.getMainHandItem().isEmpty();
        double attackBonus = emptyHand
                ? prof.compute(ArmorAttribute.PUNCH_DAMAGE, 0.0, tier)
                : prof.compute(ArmorAttribute.WEAPON_DAMAGE, 0.0, tier);
        if (data.getBool("fiskheroes:punchmode")) attackBonus += 6.0;
        if (data.getBool("fiskheroes:blade")) attackBonus += 5.0;
        if (data.getFloat("fiskheroes:energy_charge") > 0.1F) attackBonus += data.getFloat("fiskheroes:energy_charge") * 8.0;
        setModifier(player, Attributes.ATTACK_DAMAGE, ATTR_ATTACK, attackBonus, AttributeModifier.Operation.ADD_VALUE);

        float scale = data.getFloat("fiskheroes:scale");
        if (scale <= 0.0F) scale = 1.0F;
        setModifier(player, Attributes.SCALE, ATTR_SCALE, scale - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }

    private static void clearSuitAttributes(Player player) {
        removeModifier(player, Attributes.MAX_HEALTH, ATTR_HEALTH);
        removeModifier(player, Attributes.MOVEMENT_SPEED, ATTR_SPEED);
        removeModifier(player, Attributes.JUMP_STRENGTH, ATTR_JUMP);
        removeModifier(player, Attributes.SAFE_FALL_DISTANCE, ATTR_SAFE_FALL);
        removeModifier(player, Attributes.STEP_HEIGHT, ATTR_STEP);
        removeModifier(player, Attributes.ENTITY_INTERACTION_RANGE, ATTR_REACH_ENTITY);
        removeModifier(player, Attributes.BLOCK_INTERACTION_RANGE, ATTR_REACH_BLOCK);
        removeModifier(player, Attributes.ATTACK_KNOCKBACK, ATTR_KNOCKBACK);
        removeModifier(player, Attributes.ATTACK_DAMAGE, ATTR_ATTACK);
        removeModifier(player, Attributes.SCALE, ATTR_SCALE);
    }

    private static void setModifier(LivingEntity entity, Holder<Attribute> attr, ResourceLocation id, double amount, AttributeModifier.Operation op) {
        AttributeInstance inst = entity.getAttribute(attr);
        if (inst == null) return;
        if (Math.abs(amount) < 1e-5) {
            inst.removeModifier(id);
            return;
        }
        AttributeModifier existing = inst.getModifier(id);
        if (existing != null && Math.abs(existing.amount() - amount) < 1e-5 && existing.operation() == op) {
            return;
        }
        inst.removeModifier(id);
        inst.addTransientModifier(new AttributeModifier(id, amount, op));
    }

    private static void removeModifier(LivingEntity entity, Holder<Attribute> attr, ResourceLocation id) {
        AttributeInstance inst = entity.getAttribute(attr);
        if (inst != null) inst.removeModifier(id);
    }
}
