package com.fiskmods.heroes.common.event;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.config.Rule;
import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.entity.*;
import com.fiskmods.heroes.common.hero.*;
import com.fiskmods.heroes.common.item.ItemAmmoBag;
import com.fiskmods.heroes.common.item.ItemMiniSuit;
import com.fiskmods.heroes.common.item.ItemQuiver;
import com.fiskmods.heroes.common.item.ItemTachyonDevice;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.item.weapon.FiskTagWeaponRegistry;
import com.fiskmods.heroes.common.item.weapon.ItemCompoundBow;
import com.fiskmods.heroes.common.item.weapon.ItemFirearm;
import com.fiskmods.heroes.common.item.weapon.ItemFiskTagWeapon;
import com.fiskmods.heroes.common.item.weapon.ItemLaserGun;
import com.fiskmods.heroes.common.network.AbilityActionPayload;
import com.fiskmods.heroes.common.network.ModNetworking;
import com.fiskmods.heroes.common.sound.ModSounds;
import com.fiskmods.heroes.common.world.ModDimensions;
import com.fiskmods.heroes.pack.accessor.JSDataManager;
import com.google.gson.JsonObject;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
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
    private static final ResourceLocation ATTR_FISKTAG_HEALTH = FiskHeroes.id("suit_fisktag_health");
    private static final ResourceLocation ATTR_ARMOR = FiskHeroes.id("suit_armor");
    private static final ResourceLocation ATTR_MOON_GRAVITY = FiskHeroes.id("moon_gravity");
    private static final ResourceLocation ATTR_SCALE_SPEED = FiskHeroes.id("suit_scale_speed");
    private static final ResourceLocation ATTR_SCALE_JUMP = FiskHeroes.id("suit_scale_jump");
    private static final ResourceLocation ATTR_SCALE_STEP = FiskHeroes.id("suit_scale_step");
    private static final ResourceLocation ATTR_SCALE_REACH_E = FiskHeroes.id("suit_scale_entity_reach");
    private static final ResourceLocation ATTR_SCALE_REACH_B = FiskHeroes.id("suit_scale_block_reach");
    private static final ResourceLocation ATTR_SCALE_ATTACK = FiskHeroes.id("suit_scale_attack");
    private static final Map<UUID, Vec3> SERVER_PREV_POS = new ConcurrentHashMap<>();
    private static final Map<UUID, Vec3> SERVER_ACTUAL_VELOCITIES = new ConcurrentHashMap<>();
    private static final Map<UUID, Vec3> CLIENT_ACTUAL_VELOCITIES = new ConcurrentHashMap<>();
    private static final Map<UUID, Set<Integer>> HELD_SLOTS = new ConcurrentHashMap<>();
    private static final Map<UUID, Vec3> SPEED_DISINTEGRATION_PREV_POS = new WeakHashMap<>();
    private static final Map<UUID, Float> SPEED_DISINTEGRATION_DIST = new WeakHashMap<>();

    public static void onPlayerLeave(UUID uuid) {
        if (uuid == null) return;
        SERVER_PREV_POS.remove(uuid);
        SERVER_ACTUAL_VELOCITIES.remove(uuid);
        CLIENT_ACTUAL_VELOCITIES.remove(uuid);
        HELD_SLOTS.remove(uuid);
        SPEED_DISINTEGRATION_PREV_POS.remove(uuid);
        SPEED_DISINTEGRATION_DIST.remove(uuid);
    }

    public static Vec3 getActualVelocity(Entity entity) {
        if (entity == null) return Vec3.ZERO;
        Map<UUID, Vec3> map = entity.level().isClientSide ? CLIENT_ACTUAL_VELOCITIES : SERVER_ACTUAL_VELOCITIES;
        Vec3 cached = map.get(entity.getUUID());
        return cached != null ? cached : entity.getDeltaMovement();
    }

    private static Vec3 computeActualVelocity(LivingEntity entity, boolean server) {
        UUID uid = entity.getUUID();
        if (!server) {
            Vec3 dm = entity.getDeltaMovement();
            CLIENT_ACTUAL_VELOCITIES.put(uid, dm);
            return dm;
        }
        Vec3 cur = entity.position();
        Vec3 prev = SERVER_PREV_POS.put(uid, cur);
        Vec3 dm = entity.getDeltaMovement();
        if (prev == null) {
            SERVER_ACTUAL_VELOCITIES.put(uid, dm);
            return dm;
        }
        Vec3 diff = cur.subtract(prev);
        // Ignore teleports > 10 blocks
        if (diff.lengthSqr() > 100.0) {
            SERVER_ACTUAL_VELOCITIES.put(uid, dm);
            return dm;
        }
        Vec3 result = dm;
        if (dm.horizontalDistanceSqr() < 1e-6 || diff.horizontalDistanceSqr() > dm.horizontalDistanceSqr()) {
            result = new Vec3(diff.x, Math.abs(dm.y) > 1e-6 ? dm.y : diff.y, diff.z);
        }
        SERVER_ACTUAL_VELOCITIES.put(uid, result);
        return result;
    }

    private static boolean hasHorizontalBlockCollision(LivingEntity entity) {
        if (entity.horizontalCollision) return true;
        return !entity.level().noCollision(entity, entity.getBoundingBox().inflate(0.08, -0.1, 0.08));
    }

    private static void decrementStatusTimer(LivingEntity entity, String tagKey) {
        CompoundTag tag = entity.getPersistentData();
        if (tag.contains(tagKey)) {
            int left = tag.getInt(tagKey) - 1;
            if (left <= 0) {
                tag.remove(tagKey);
            } else {
                tag.putInt(tagKey, left);
            }
        }
    }

    public static void tickLivingEntity(LivingEntity entity) {
        if (entity == null || !entity.isAlive()) return;
        HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
        data.snapshotPrevValues();
        data.tickCooldowns();

        boolean server = !entity.level().isClientSide;
        computeActualVelocity(entity, server);
        if (server) {
            decrementStatusTimer(entity, "fiskheroes_effect_eternium");
            decrementStatusTimer(entity, "fiskheroes_effect_speed_sickness");
            decrementStatusTimer(entity, "fiskheroes_effect_stealth");
            decrementStatusTimer(entity, "fiskheroes_effect_phase_suppressant");
            decrementStatusTimer(entity, "fiskheroes_effect_speed_dampener");
            decrementStatusTimer(entity, "fiskheroes_effect_tutridium");
            data.tickStatusEffects();
        }

        HeroIteration iter = HeroTracker.iter(entity);
        Hero hero = iter != null ? iter.hero : null;
        if (hero == null) {
            clearSuitAttributes(entity);
            return;
        }
        hero.onTick(entity);
        applySuitAttributes(entity, hero, data);
        tickTransformationsAndCooldowns(entity, hero, data);

        // Tick core timers on non-player suit wearers (Iron Man Sentry, armor-wearing mobs)
        boolean maskOpen = data.getBool("fiskheroes:mask_open");
        data.incrementFloat("fiskheroes:mask_open_timer2", iter.maskToggleTicks, iter.maskToggleTicks, maskOpen, !maskOpen);
        byte mTimer = data.getByte("fiskheroes:mask_open_timer");
        if (maskOpen && mTimer < 5) data.setByte("fiskheroes:mask_open_timer", (byte) (mTimer + 1));
        else if (!maskOpen && mTimer > 0) data.setByte("fiskheroes:mask_open_timer", (byte) (mTimer - 1));
        boolean flying = data.getBool("fiskheroes:flying");
        data.incrementFloat("fiskheroes:flight_timer", 10.0F, 10.0F, flying, !flying);
        data.incrementFloat("fiskheroes:aiming_timer", 4.0F, 4.0F, data.getBool("fiskheroes:aiming"), !data.getBool("fiskheroes:aiming"));
        data.incrementFloat("fiskheroes:heat_vision_timer", 4.0F, 4.0F, data.getBool("fiskheroes:heat_vision"), !data.getBool("fiskheroes:heat_vision"));
        data.incrementFloat("fiskheroes:blade_timer", 6.0F, 6.0F, data.getBool("fiskheroes:blade"), !data.getBool("fiskheroes:blade"));
        data.incrementFloat("fiskheroes:shield_timer", 10.0F, 10.0F, data.getBool("fiskheroes:shield"), !data.getBool("fiskheroes:shield"));
        data.incrementFloat("fiskheroes:shadowform_timer", 5.0F, 5.0F, data.getBool("fiskheroes:shadowform"), !data.getBool("fiskheroes:shadowform"));
        data.incrementFloat("fiskheroes:invisibility_timer", 10.0F, 10.0F, data.getBool("fiskheroes:invisible"), !data.getBool("fiskheroes:invisible"));
        data.incrementFloat("fiskheroes:intangibility_timer", 10.0F, 10.0F, data.getBool("fiskheroes:intangible"), !data.getBool("fiskheroes:intangible"));

        if (server) {
            tickFireWeakness(entity, hero, data);
            if (hero.hasEnabledModifier(entity, Modifier.WATER_BREATHING)) {
                entity.setAirSupply(entity.getMaxAirSupply());
            }
            if (hero.hasEnabledModifier(entity, Modifier.FIRE_IMMUNITY)
                    && data.getInt("fiskheroes:metal_heat_cooldown") <= 0
                    && entity.isOnFire()) {
                entity.clearFire();
            }
            if (hero.hasEnabledModifier(entity, Modifier.SHADOWFORM) && data.getBool("fiskheroes:shadowform")) {
                entity.clearFire();
            }
            ModifierEntry potImm = hero.getEnabledModifier(entity, Modifier.POTION_IMMUNITY);
            if (potImm != null) {
                for (String effId : potImm.getStringList("potionEffects")) {
                    Holder<net.minecraft.world.effect.MobEffect> holder = DamageProfile.resolveMobEffect(effId);
                    if (holder != null) entity.removeEffect(holder);
                }
            }
            if (data.isDirty()) {
                ModNetworking.syncToTracking(entity);
                data.clearDirty();
            }
        }
    }

    static void tickFireWeakness(LivingEntity entity, Hero hero, HeroEntityData data) {
        ModifierEntry fw = hero.getEnabledModifier(entity, Modifier.FIRE_WEAKNESS);
        if (fw == null || entity.tickCount % 10 != 0) return;
        Level level = entity.level();
        boolean nearFire = entity.isOnFire() || entity.isInLava();
        if (!nearFire) {
            int r = Mth.clamp((int) Math.ceil(fw.getFloat("radius", 3.0F)), 1, 5);
            BlockPos center = entity.blockPosition();
            outer:
            for (BlockPos bp : BlockPos.betweenClosed(center.offset(-r, -1, -r), center.offset(r, 2, r))) {
                BlockState bs = level.getBlockState(bp);
                if (bs.is(Blocks.FIRE) || bs.is(Blocks.SOUL_FIRE) || bs.is(Blocks.LAVA) || bs.is(Blocks.CAMPFIRE) || bs.is(Blocks.SOUL_CAMPFIRE)) {
                    nearFire = true;
                    break outer;
                }
            }
            if (!nearFire) {
                for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(r), e -> e != entity && e.isOnFire())) {
                    nearFire = true;
                    break;
                }
            }
        }
        if (nearFire) {
            int dur = Math.max(40, fw.getInt("duration", 100));
            if (!entity.hasEffect(MobEffects.CONFUSION)) {
                ModNetworking.dispatchModifierSound(entity, fw, "INFLICT", false);
            }
            entity.addEffect(new MobEffectInstance(MobEffects.CONFUSION, dur, 0, false, true));
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, dur, 3, false, true));
            entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, dur, 2, false, true));
        }
    }

    public static void tickPlayer(Player player) {
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        data.snapshotPrevValues();
        data.tickCooldowns();
        boolean server = !player.level().isClientSide;
        if (server) {
            decrementStatusTimer(player, "fiskheroes_effect_eternium");
            decrementStatusTimer(player, "fiskheroes_effect_speed_sickness");
            decrementStatusTimer(player, "fiskheroes_effect_stealth");
            decrementStatusTimer(player, "fiskheroes_effect_phase_suppressant");
            decrementStatusTimer(player, "fiskheroes_effect_speed_dampener");
            decrementStatusTimer(player, "fiskheroes_effect_tutridium");
            data.tickStatusEffects();
        }

        // Scan inventory for ItemQuiver and update equipped_quiver / equipped_quiver_slot
        if (server) {
            updateEquippedQuiver(player, data);
        }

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
                Hero prevHero = HeroRegistry.INSTANCE.getHero(data.getLastHeroId());
                if (prevHero != null) {
                    for (ModifierEntry me : prevHero.getModifierEntries().toList()) {
                        if (me.modifier == Modifier.TRANSFORMATION) {
                            JsonObject t = me.getObject("transformation");
                            if (t != null && t.has("toggleData")) {
                                data.setBool(t.get("toggleData").getAsString(), false);
                            }
                        }
                    }
                }
                data.resetSuitVars();
            }
            data.setLastHeroId(curHeroId);
            if (server && hero != null) {
                ModNetworking.dispatchHeroSound(player, hero, "EQUIP");
            }
        }

        // Low gravity & space breathing on The Moon dimension
        if (player.level().dimension() == ModDimensions.MOON) {
            setModifier(player, Attributes.GRAVITY, ATTR_MOON_GRAVITY, -0.75, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
            if (server && !player.getAbilities().instabuild && !player.isSpectator()) {
                boolean canBreatheSpace = hero != null && hero.hasProperty(player, Hero.Property.BREATHE_SPACE);
                if (!canBreatheSpace && player.tickCount % 40 == 0) {
                    player.hurt(player.damageSources().drown(), 2.0F);
                }
            }
        } else {
            removeModifier(player, Attributes.GRAVITY, ATTR_MOON_GRAVITY);
        }

        Vec3 actualVel = computeActualVelocity(player, server);
        boolean moving = actualVel.horizontalDistanceSqr() > 0.0025;
        data.setBool("fiskheroes:moving", moving);
        boolean speedingNow = data.getBool("fiskheroes:speeding");
        boolean speedSprinting = speedingNow && moving && player.isSprinting();
        boolean prevSpeedSprinting = data.getBool("fiskheroes:speed_sprinting");
        boolean speedMoving = speedingNow && moving;
        boolean prevSpeedMoving = data.getBool("fiskheroes:speed_moving");
        data.setBool("fiskheroes:speed_sprinting", speedSprinting);
        data.setBool("fiskheroes:speed_moving", speedMoving);
        if (server && hero != null) {
            ModifierEntry ss = hero.getEnabledModifier(player, Modifier.SUPER_SPEED);
            if (ss != null) {
                if (speedSprinting && !prevSpeedSprinting) {
                    ModNetworking.dispatchModifierSound(player, ss, "SPRINT", false);
                }
                if (speedMoving != prevSpeedMoving) {
                    ModNetworking.dispatchModifierSound(player, ss, speedMoving ? "MOVE" : "STOP", false);
                }
            }
        }

        int sinceDamaged = data.getInt("fiskheroes:time_since_damaged");
        if (sinceDamaged < 32767) {
            data.set("fiskheroes:time_since_damaged", (short) Math.min(32767, sinceDamaged + 1));
        }
        int sinceShieldDmg = data.getInt("fiskheroes:ticks_since_shield_damaged");
        if (sinceShieldDmg < 32767) {
            data.set("fiskheroes:ticks_since_shield_damaged", (short) Math.min(32767, sinceShieldDmg + 1));
        }
        int sinceGunshot = data.getInt("fiskheroes:ticks_since_gunshot");
        if (sinceGunshot < 32767) {
            data.set("fiskheroes:ticks_since_gunshot", (short) Math.min(32767, sinceGunshot + 1));
        }
        int sinceWebshoot = data.getInt("fiskheroes:ticks_since_webshoot");
        if (sinceWebshoot < 32767) {
            data.set("fiskheroes:ticks_since_webshoot", (short) Math.min(32767, sinceWebshoot + 1));
        }
        if (player.isSprinting()) {
            data.set("fiskheroes:ticks_since_sprinting", (short) 0);
        } else {
            int sinceSprint = data.getInt("fiskheroes:ticks_since_sprinting");
            if (sinceSprint < 32767) {
                data.set("fiskheroes:ticks_since_sprinting", (short) Math.min(32767, sinceSprint + 1));
            }
        }
        data.setBool("fiskheroes:is_swing_in_progress", player.swinging);
        data.incrementFloat("fiskheroes:web_aim_left_timer", 4.0F, 4.0F, false, true);
        data.incrementFloat("fiskheroes:web_aim_right_timer", 4.0F, 4.0F, false, true);
        data.incrementFloat("fiskheroes:gun_shooting_timer", 4.0F, 4.0F, false, true);
        if (server) {
            int shieldCd = data.getInt("fiskheroes:shield_cooldown");
            if (shieldCd > 0) {
                data.set("fiskheroes:shield_cooldown", (short) Math.max(0, shieldCd - 1));
                if (data.getBool("fiskheroes:shield_blocking")) {
                    data.setBool("fiskheroes:shield_blocking", false);
                }
            }
        }

        if (hero == null) {
            data.resetSuitVars();
            clearSuitAttributes(player);
            if (!player.getAbilities().instabuild && !player.isSpectator() && player.getAbilities().mayfly) {
                player.getAbilities().mayfly = false;
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
            if (data.getVelocity9Ticks() > 0 || data.hasStatusEffect("velocity_nine")) {
                applyVelocity9Only(player, data, actualVel);
            }
            if (server && data.getVelocity9Ticks() == 1) {
                data.setStatusEffect("speed_sickness", 600);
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
            data.incrementFloat("fiskheroes:horizontal_bow_timer", 6.0F, 6.0F, data.getBool("fiskheroes:horizontal_bow"), !data.getBool("fiskheroes:horizontal_bow"));
            float reloadTimer = data.getFloat("fiskheroes:reload_timer");
            if (reloadTimer > 0.0F) {
                float nextReload = reloadTimer + 1.0F / 18.0F;
                data.setFloat("fiskheroes:reload_timer", nextReload >= 1.0F ? 0.0F : nextReload);
            }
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
            tickModifiers(player, hero, data, actualVel);
        }

        if (!player.level().isClientSide && data.isDirty()) {
            ModNetworking.syncToTracking(player);
            data.clearDirty();
        }
    }

    private static void tickTransformationsAndCooldowns(LivingEntity player, Hero hero, HeroEntityData data) {
        for (ModifierEntry entry : hero.getModifierEntries().toList()) {
            if (entry.modifier == Modifier.TRANSFORMATION) {
                // Exact 1.7.10 ModifierTransformation.java: timer ALWAYS ticks regardless of enabled state
                JsonObject t = entry.getObject("transformation");
                if (t != null && t.has("toggleData") && t.has("timerData")) {
                    String toggleKey = t.get("toggleData").getAsString();
                    String timerKey = t.get("timerData").getAsString();
                    float time = t.has("time") ? Math.max(1.0F, t.get("time").getAsFloat()) : 10.0F;
                    boolean on = data.getBool(toggleKey);
                    data.incrementFloat(timerKey, time, time, on, !on);
                }
            } else if (entry.modifier == Modifier.COOLDOWN && hero.isModifierEnabled(player, entry)) {
                JsonObject c = entry.getObject("cooldown");
                if (c != null && c.has("toggleData") && c.has("cooldownData")) {
                    String toggleRaw = c.get("toggleData").getAsString();
                    String cdKey = c.get("cooldownData").getAsString();
                    int duration = c.has("duration") ? c.get("duration").getAsInt() : 200;
                    float recovery = c.has("recovery") ? c.get("recovery").getAsFloat() : 1.0F;
                    if (duration < 0) {
                        data.setFloat(cdKey, 0.0F);
                    } else if (duration > 0) {
                        boolean isVar = ModifierEntry.isCooldownToggleDataVar(toggleRaw);
                        boolean active = entry.evaluateCooldownToggle(player, toggleRaw);
                        float prev = data.getFloat(cdKey);
                        float cur = prev;
                        if (active && cur < 1.0F) {
                            if (prev <= 0.0F && !player.level().isClientSide) {
                                ModNetworking.dispatchModifierSound(player, entry, "START", false);
                            }
                            cur = Math.min(1.0F, cur + 1.0F / duration);
                            if (cur >= 1.0F) {
                                if (isVar) {
                                    data.setBool(toggleRaw, false);
                                }
                                if (!player.level().isClientSide) {
                                    ModNetworking.dispatchModifierSound(player, entry, "TIMEOUT", false);
                                }
                            }
                            data.setFloat(cdKey, cur);
                        } else if (!active && cur > 0.0F) {
                            cur = Math.max(0.0F, cur - recovery / duration);
                            if (cur <= 0.0F && !player.level().isClientSide) {
                                ModNetworking.dispatchModifierSound(player, entry, "RECOVER", false);
                            }
                            data.setFloat(cdKey, cur);
                        }
                    }
                }
            }
        }
    }

    private static void applyVelocity9Only(Player player, HeroEntityData data, Vec3 actualVel) {
        setModifier(player, Attributes.MOVEMENT_SPEED, ATTR_SPEED, 1.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        setModifier(player, Attributes.STEP_HEIGHT, ATTR_STEP, 0.5, AttributeModifier.Operation.ADD_VALUE);
        if (player.level() instanceof ServerLevel sl && actualVel.horizontalDistanceSqr() > 0.01 && player.tickCount % 2 == 0) {
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 0.8, player.getZ(), 3, 0.3, 0.5, 0.3, 0.02);
        }
    }

    private static void tickModifiers(Player player, Hero hero, HeroEntityData data, Vec3 actualVel) {
        Level level = player.level();
        boolean server = !level.isClientSide;
        boolean horizColl = player.horizontalCollision || (server && hasHorizontalBlockCollision(player));

        if (server) {
            tickFireWeakness(player, hero, data);
        }
        // Sync non-toggle hold modifiers & enforce WO_PRED auto-resets
        syncHoldModifiersAndAutoResets(player, hero, data, server);

        // Tick spellcast_timer decay
        float spellTimer = data.getFloat("fiskheroes:spellcast_timer");
        if (spellTimer > 0.0F) {
            data.incrementFloat("fiskheroes:spellcast_timer", 10.0F, 12.0F, false, true);
        }

        // Tick active shadow dome lightsout state
        int loId = data.getInt("fiskheroes:lightsout_id");
        if (loId >= 0) {
            Entity domeEnt = level.getEntity(loId);
            boolean domeAlive = domeEnt instanceof EntityShadowDome && domeEnt.isAlive();
            data.setBool("fiskheroes:lightsout", domeAlive);
            data.incrementFloat("fiskheroes:lightsout_timer", 8.0F, 10.0F, domeAlive, !domeAlive);
            if (!domeAlive && data.getFloat("fiskheroes:lightsout_timer") <= 0.001F) {
                data.setInt("fiskheroes:lightsout_id", -1);
            }
        } else {
            data.incrementFloat("fiskheroes:lightsout_timer", 8.0F, 10.0F, false, true);
        }

        // Tick delayed teleportation
        byte tpDelay = data.getByte("fiskheroes:teleport_delay");
        if (tpDelay > 0) {
            data.incrementFloat("fiskheroes:teleport_timer", 10.0F, 10.0F, true, false);
            if (server && player instanceof ServerPlayer sp) {
                tpDelay = (byte) (tpDelay - 1);
                data.setByte("fiskheroes:teleport_delay", tpDelay);
                if (tpDelay <= 0) {
                    Object destObj = data.getRaw("fiskheroes:teleport_dest");
                    data.set("fiskheroes:teleport_dest", null);
                    data.setFloat("fiskheroes:teleport_timer", 0.0F);
                    if (destObj instanceof JSDataManager.JSCoords coords) {
                        int curDim = getDimensionInt(sp.level().dimension());
                        ServerLevel destLevel = sp.serverLevel();
                        destLevel.sendParticles(ParticleTypes.PORTAL, sp.getX(), sp.getY() + 1.0, sp.getZ(), 20, 0.4, 0.8, 0.4, 0.1);
                        if (coords.dimension != curDim) {
                            ResourceKey<Level> targetKey = resolveDimensionKey(coords.dimension);
                            if (targetKey != null && ModDimensions.teleportToDimension(sp, targetKey)) {
                                destLevel = sp.serverLevel();
                            }
                        }
                        sp.teleportTo(destLevel, coords.posX + 0.5, coords.posY, coords.posZ + 0.5, Set.of(), sp.getYRot(), sp.getXRot());
                        sp.resetFallDistance();
                        destLevel.sendParticles(ParticleTypes.PORTAL, sp.getX(), sp.getY() + 1.0, sp.getZ(), 20, 0.4, 0.8, 0.4, 0.1);
                        ModifierEntry tpMod = hero.getEnabledModifier(sp, Modifier.TELEPORTATION);
                        if (tpMod == null || !ModNetworking.dispatchModifierSound(sp, tpMod, "TELEPORT", false)) {
                            destLevel.playSound(null, sp.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
                        }
                    }
                }
            }
        } else {
            data.incrementFloat("fiskheroes:teleport_timer", 10.0F, 10.0F, false, true);
        }

        // --- CONTROLLED FLIGHT / FLIGHT / PROPELLED FLIGHT / HOVER / GLIDING ---
        ModifierEntry ctrlFlight = hero.getEnabledModifier(player, Modifier.CONTROLLED_FLIGHT);
        ModifierEntry stdFlight = hero.getEnabledModifier(player, Modifier.FLIGHT);
        ModifierEntry propFlight = hero.getEnabledModifier(player, Modifier.PROPELLED_FLIGHT);
        ModifierEntry hoverMod = hero.getEnabledModifier(player, Modifier.HOVER);
        ModifierEntry glideMod = hero.getEnabledModifier(player, Modifier.GLIDING);

        // Clear HOVER on landing to avoid permanent creative flight
        if (hoverMod != null && data.getBool("fiskheroes:hovering") && player.onGround()) {
            data.setBool("fiskheroes:hovering", false);
        }

        boolean hasFlightMod = ctrlFlight != null || stdFlight != null || (hoverMod != null && data.getBool("fiskheroes:hovering"));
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

        if (!hasFlightMod && propFlight == null && data.getBool("fiskheroes:flying")) {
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

        boolean prevJetpacking = data.getBool("fiskheroes:jetpacking");
        boolean isJetpackingNow = propFlight != null && !player.onGround() && !player.getAbilities().flying
                && (actualVel.y > 0.02 || prevJetpacking)
                && !data.getBool("fiskheroes:hovering");
        if (propFlight != null && !player.onGround() && !player.getAbilities().flying && !player.isShiftKeyDown()) {
            // Subtle upward thrust tracking (client applies real jump-held thrust)
            isJetpackingNow = actualVel.y > -0.1 && player.zza >= 0;
            if (isJetpackingNow) player.resetFallDistance();
        }
        data.setBool("fiskheroes:jetpacking", isJetpackingNow);
        if (server && propFlight != null && isJetpackingNow && !prevJetpacking) {
            ModNetworking.dispatchModifierSound(player, propFlight, "BOOST", false);
        }
        data.incrementFloat("fiskheroes:jetpacking_timer", 6.0F, 6.0F, isJetpackingNow, !isJetpackingNow);

        boolean prevBoost = data.getFloat("fiskheroes:flight_boost_timer") > 0.15F;
        if (isFlyingNow) {
            ModifierEntry activeFlightMod = ctrlFlight != null ? ctrlFlight : (stdFlight != null ? stdFlight : propFlight);
            player.resetFallDistance();
            float baseSpeed = ctrlFlight != null ? ctrlFlight.getFloat("speed", 0.1F)
                    : (stdFlight != null ? stdFlight.getFloat("speed", 0.1F) : 0.1F);
            float boostSpeed = ctrlFlight != null ? ctrlFlight.getFloat("boostSpeed", 0.25F) : 0.22F;
            boolean canBoost = ctrlFlight == null || ctrlFlight.getBoolean("canBoost", true);

            // Detect dive flight (Iron Man / Superman diving downward fast)
            boolean shouldDive = !player.onGround() && actualVel.y < -0.55 && player.getXRot() > 35.0F;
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
                if (server && !prevBoost) {
                    if (!ModNetworking.dispatchModifierSound(player, activeFlightMod, "BOOST", false)) {
                        level.playSound(null, player.blockPosition(), ModSounds.ABILITY_FLIGHT_BOOST.get(), SoundSource.PLAYERS, 0.6F, 1.15F);
                    }
                }
            } else {
                if (server && prevBoost && activeFlightMod != null) {
                    ModNetworking.dispatchModifierSound(player, activeFlightMod, "BOOST_STOP", false);
                }
                // Respect boostSpeed while sprinting even when canBoost is false
                float effSpeed = (!canBoost && player.isSprinting()) ? boostSpeed : baseSpeed;
                player.getAbilities().setFlyingSpeed(Math.max(0.055F, effSpeed * 0.85F));
                if (!player.getAbilities().flying && !player.onGround()) {
                    Vec3 m = player.getDeltaMovement();
                    double bobY = Math.sin(player.tickCount / 10.0) * 0.02;
                    player.setDeltaMovement(m.x * 0.91, m.y < -0.05 ? m.y * 0.5 : bobY, m.z * 0.91);
                }
            }
        } else if (data.getBool("fiskheroes:flight_diving")) {
            data.setBool("fiskheroes:flight_diving", false);
        }

        // --- SHIELD COOLDOWN LOCKOUT & REGENERATION ---
        ModifierEntry shieldMod = hero.getEnabledModifier(player, Modifier.SHIELD);
        if (shieldMod != null) {
            int shieldCdNow = data.getInt("fiskheroes:shield_cooldown");
            if (shieldCdNow > 0) {
                // Only lock blocking during cooldown; leave shield state intact
                data.setBool("fiskheroes:shield_blocking", false);
            } else {
                float curShieldDmg = data.getFloat("fiskheroes:shield_damage");
                if (curShieldDmg > 0.0F) {
                    JsonObject shieldObj = shieldMod.getObject("shield");
                    float shieldHealth = shieldObj != null && shieldObj.has("health") ? Math.max(1.0F, shieldObj.get("health").getAsFloat()) : 70.0F;
                    int recoveryDelay = shieldObj != null && shieldObj.has("recoveryDelay") ? Math.max(0, shieldObj.get("recoveryDelay").getAsInt()) : 30;
                    float regenRate = shieldObj != null && shieldObj.has("regeneration") ? Math.max(0.0F, shieldObj.get("regeneration").getAsFloat()) : 10.0F;
                    if (regenRate > 0.0F && data.getInt("fiskheroes:ticks_since_shield_damaged") >= recoveryDelay) {
                        float step = (regenRate / shieldHealth) / 20.0F;
                        data.setFloat("fiskheroes:shield_damage", Math.max(0.0F, curShieldDmg - step));
                    }
                }
            }
        }

        // --- CONTROLLED FLIGHT BARREL ROLL DECAY (server-authoritative to avoid jitter!) ---
        if (server) {
            float rollTimer = data.getFloat("fiskheroes:flight_roll_timer");
            if (rollTimer > 0.0F) {
                int rollDuration = 10;
                float rollDrag = 0.06F;
                if (ctrlFlight != null) {
                    JsonObject rollObj = ctrlFlight.getObject("barrelRoll");
                    if (rollObj != null) {
                        if (rollObj.has("duration")) rollDuration = Math.max(1, rollObj.get("duration").getAsInt());
                        if (rollObj.has("drag")) rollDrag = Math.max(0.0F, Math.min(0.95F, rollObj.get("drag").getAsFloat()));
                    }
                }
                float nextRoll = rollTimer - 1.0F / rollDuration;
                if (nextRoll <= 0.0F) {
                    data.setFloat("fiskheroes:flight_roll_timer", 0.0F);
                    data.setByte("fiskheroes:flight_roll_dir", (byte) 0);
                    data.setFloat("fiskheroes:barrel_roll_timer", 0.0F);
                } else {
                    data.setFloat("fiskheroes:flight_roll_timer", nextRoll);
                    data.setFloat("fiskheroes:barrel_roll_timer", data.getByte("fiskheroes:flight_roll_dir") * nextRoll);
                    if (rollDrag > 0.0F) {
                        Vec3 vm = player.getDeltaMovement();
                        double keep = 1.0 - rollDrag;
                        player.setDeltaMovement(vm.x * keep, vm.y, vm.z * keep);
                        player.hurtMarked = true;
                    }
                }
            }
        }

        // --- HIGH-SPEED FLIGHT / GLIDING / SUPER-SPEED IMPACT DAMAGE ---
        boolean isGlidingNow = glideMod != null && data.getBool("fiskheroes:gliding") && !player.onGround() && !isFlyingNow;
        if (server && (isFlyingNow || isGlidingNow || data.getBool("fiskheroes:speeding"))) {
            double horizSpeed = Math.sqrt(actualVel.x * actualVel.x + actualVel.z * actualVel.z);
            if (horizSpeed > 0.65) {
                double impactAttr = hero.getAttributeProfile(player).compute(ArmorAttribute.IMPACT_DAMAGE, 0.0, hero.getEffectiveTier(player));
                boolean dealEntityDmg = impactAttr > 0.0;
                boolean takeBlockDmg = false;
                ModifierEntry impactMod = isFlyingNow
                        ? (ctrlFlight != null ? ctrlFlight : (stdFlight != null ? stdFlight : propFlight))
                        : (isGlidingNow ? glideMod : null);
                if (impactMod != null) {
                    JsonObject coll = impactMod.getObject("collision");
                    if (coll != null) {
                        if (coll.has("entities") && coll.get("entities").isJsonObject()) {
                            JsonObject ents = coll.getAsJsonObject("entities");
                            if (ents.has("dealDamage") && ents.get("dealDamage").getAsBoolean()) {
                                dealEntityDmg = true;
                            }
                        }
                        if (coll.has("blocks") && coll.get("blocks").isJsonObject()) {
                            JsonObject blks = coll.getAsJsonObject("blocks");
                            if (blks.has("takeDamage") && blks.get("takeDamage").getAsBoolean()) {
                                takeBlockDmg = true;
                            }
                        }
                    }
                }
                if (dealEntityDmg) {
                    float speedScale = Mth.clamp((float) (horizSpeed / 0.65), 1.0F, 3.0F);
                    float dmg = (float) Math.max(2.0, impactAttr * speedScale);
                    Vec3 dir = horizSpeed > 1e-4 ? new Vec3(actualVel.x / horizSpeed, 0.25, actualVel.z / horizSpeed) : player.getLookAngle();
                    for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(0.8),
                            e -> e != player && e.isAlive() && e.invulnerableTime <= 10 && !player.isAlliedTo(e))) {
                        target.hurt(player.damageSources().playerAttack(player), dmg);
                        target.push(dir.x * 0.9, 0.3, dir.z * 0.9);
                        target.hurtMarked = true;
                        if (impactMod != null) {
                            ModNetworking.dispatchModifierSound(player, impactMod, "IMPACT_ENTITY", false);
                        }
                    }
                }
                if (takeBlockDmg && (isFlyingNow || isGlidingNow) && horizColl && player.invulnerableTime <= 10) {
                    float wallDmg = (float) Math.max(1.0, (horizSpeed - 0.5) * 4.0);
                    player.hurt(player.damageSources().flyIntoWall(), wallDmg);
                    player.setDeltaMovement(actualVel.x * -0.35, Math.max(0.1, actualVel.y * 0.25), actualVel.z * -0.35);
                    player.hurtMarked = true;
                    if (impactMod != null) {
                        ModNetworking.dispatchModifierSound(player, impactMod, "IMPACT_BLOCK", false);
                    }
                }
            }
        }

        // Gliding (Batman cape glider / Spider-Man Web Wings / Falcon / Vulture / Kite Man aerodynamic glide)
        if (glideMod != null && data.getBool("fiskheroes:gliding") && !player.onGround() && !isFlyingNow) {
            boolean isPowered = glideMod.getBoolean("isPowered", false);
            boolean isControlled = glideMod.getBoolean("isControlled", false);
            JsonObject gObj = glideMod.getObject("gliding");
            float gSpeed = (gObj != null && gObj.has("speed") && gObj.get("speed").isJsonPrimitive())
                    ? gObj.get("speed").getAsFloat()
                    : glideMod.getFloat("speed", isPowered ? 0.95F : 0.72F);
            float gLift = (gObj != null && gObj.has("lift") && gObj.get("lift").isJsonPrimitive())
                    ? gObj.get("lift").getAsFloat()
                    : glideMod.getFloat("lift", 0.05F);
            float gGrav = (gObj != null && gObj.has("gravity") && gObj.get("gravity").isJsonPrimitive())
                    ? gObj.get("gravity").getAsFloat()
                    : glideMod.getFloat("gravity", 0.04F);
            float gStall = (gObj != null && gObj.has("stall") && gObj.get("stall").isJsonPrimitive())
                    ? gObj.get("stall").getAsFloat()
                    : glideMod.getFloat("stall", 0.0F);
            // Scale 1.7.10 JSON multipliers (~1.0-1.5) into per-tick physics constants cleanly when nested
            if (gObj != null) {
                gSpeed = Math.min(1.5F, gSpeed * 0.65F);
                gLift = gLift * 0.045F;
                gGrav = gGrav * 0.036F;
            }
            boolean prevGlideFlying = data.getBool("fiskheroes:glide_flying");
            boolean glideFlying = isControlled && (player.isSprinting() || player.getXRot() > 10.0F);
            data.setBool("fiskheroes:glide_flying", glideFlying);
            if (server && glideFlying && !prevGlideFlying) {
                ModNetworking.dispatchModifierSound(player, glideMod, "BOOST", false);
            }
            Vec3 vel = player.getDeltaMovement();
            Vec3 look = player.getLookAngle();
            if (isPowered || glideFlying) {
                boolean hasThrust = player.isSprinting() || actualVel.horizontalDistanceSqr() > 0.04;
                double fwdSpeed = player.isSprinting() ? Math.max(0.85, gSpeed) : Math.max(0.55, gSpeed * 0.7);
                double targetY = (hasThrust && look.y > 0.05) ? Math.min(0.28, look.y * (0.35 + gLift * 2.0)) : -Math.max(0.03, gGrav);
                double nextY = vel.y < targetY ? Mth.lerp(0.35, vel.y, targetY) : vel.y * 0.92;
                player.setDeltaMovement(vel.x * 0.72 + look.x * fwdSpeed * 0.28, nextY, vel.z * 0.72 + look.z * fwdSpeed * 0.28);
                player.resetFallDistance();
                player.hurtMarked = true;
            } else {
                // True dive-to-accelerate / pull-up-to-climb aerodynamic gliding
                float pitchRad = player.getXRot() * Mth.DEG_TO_RAD;
                double horiz = vel.horizontalDistance();
                double diveBoost = Math.max(0.0, Math.sin(pitchRad)) * 0.08 * Math.max(0.5, gSpeed);
                double stallFactor = pitchRad < -0.2 ? Math.max(0.0, -Math.sin(pitchRad)) * Math.min(horiz, 1.0) * (0.09 + gLift) * Math.max(0.25, 1.0 - gStall * 0.2) : 0.0;
                double fwd = Math.min(Math.max(0.42, gSpeed * 1.15), Math.max(0.32, horiz + diveBoost));
                double nextY = vel.y + stallFactor - gGrav;
                if (nextY < -0.09 - Math.max(0.0, Math.sin(pitchRad)) * 0.35) {
                    nextY = -0.09 - Math.max(0.0, Math.sin(pitchRad)) * 0.35;
                }
                player.setDeltaMovement(vel.x * 0.68 + look.x * fwd * 0.32, nextY, vel.z * 0.68 + look.z * fwd * 0.32);
                player.resetFallDistance();
            }
        } else if (data.getBool("fiskheroes:gliding") && player.onGround()) {
            data.setBool("fiskheroes:gliding", false);
            data.setBool("fiskheroes:glide_flying", false);
            if (server && glideMod != null) {
                ModNetworking.dispatchModifierSound(player, glideMod, "DISABLE", false);
            }
        } else if (data.getBool("fiskheroes:glide_flying")) {
            data.setBool("fiskheroes:glide_flying", false);
        }

        // --- SENTRY MODE 5-TICK SUIT-OPEN ANIMATION (exact port of ModifierSentryMode!) ---
        if (hero.hasEnabledModifier(player, Modifier.SENTRY_MODE) && Rule.ALLOW_SENTRYMODE.get(player, hero)) {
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
            int chargeTime = Math.max(0, cbMod.getInt("chargeTime", 20));
            int duration = Math.max(1, cbMod.getInt("duration", 40));
            int cooldownTime = Math.max(0, cbMod.getInt("cooldownTime", 40));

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
                        for (ModifierEntry cbEntry : hero.getEnabledModifiers(player)) {
                            if (cbEntry.modifier == Modifier.CHARGED_BEAM) {
                                fireBeamTick(sl, player, cbEntry, ParticleTypes.ELECTRIC_SPARK, 7.0F, 32.0F, true, 6, true);
                            }
                        }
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
            // Keep cryo_charge persistent until consumed (decr = false)
            data.incrementFloat("fiskheroes:cryo_charge", 20.0F, 40.0F, chg, false);
            if (cryoMod.getBoolean("isToggle", false) && chg && data.getFloat("fiskheroes:cryo_charge") >= 1.0F) {
                data.setBool("fiskheroes:cryo_charging", false);
            }
            if (server && chg && level instanceof ServerLevel sl && player.tickCount % 3 == 0) {
                sl.sendParticles(ParticleTypes.SNOWFLAKE, player.getX(), player.getY() + 1.0, player.getZ(), 3, 0.35, 0.5, 0.35, 0.02);
            }
        }

        // --- CHARGED PUNCH (exact port of ModifierChargedPunch.java) ---
        ModifierEntry cpMod = hero.getEnabledModifier(player, Modifier.CHARGED_PUNCH);
        if (cpMod != null) {
            boolean pm = data.getBool("fiskheroes:punchmode");
            boolean chargingPunch = player.isShiftKeyDown();
            data.incrementFloat("fiskheroes:punchmode_timer", 5.0F, 5.0F, pm, !pm);
            int chargeTicks = Math.max(5, cpMod.getInt("chargeTime", 40));
            boolean charged = data.getBool("fiskheroes:punch_charged");
            data.incrementFloat("fiskheroes:punch_charge", chargeTicks, chargeTicks, pm && (chargingPunch || charged), !(pm && (chargingPunch || charged)));
            if (!pm) {
                data.setBool("fiskheroes:punch_charged", false);
            } else if (chargingPunch && data.getFloat("fiskheroes:punch_charge") >= 1.0F) {
                data.setBool("fiskheroes:punch_charged", true);
            }
        } else {
            data.incrementFloat("fiskheroes:punchmode_timer", 5.0F, 5.0F, false, true);
        }

        // --- METAL SKIN (exact port of ModifierMetalSkin.java) ---
        float prevMetalHeat = data.getFloat("fiskheroes:metal_heat");
        if (hero.hasEnabledModifier(player, Modifier.METAL_SKIN)) {
            if (player.isInWater()) {
                if (prevMetalHeat > 0.0F) {
                    if (server && player.tickCount % 2 == 0) {
                        level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS,
                                0.7F, 0.8F + 0.6F * (1.0F - prevMetalHeat));
                    }
                    data.setFloat("fiskheroes:metal_heat", Math.max(0.0F, prevMetalHeat - 1.0F / 30.0F));
                    if (server && level instanceof ServerLevel sl) {
                        sl.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 0.9, player.getZ(), 2, 0.25, 0.4, 0.25, 0.01);
                    }
                }
            } else if (player.isInLava() || player.isOnFire()) {
                float lavaTicks = Math.max(1.0F, Rule.TICKS_METALSKIN_LAVA.get(player, hero));
                data.setFloat("fiskheroes:metal_heat", Math.min(1.0F, prevMetalHeat + 1.0F / lavaTicks));
            }
        }
        float curMetalHeat = data.getFloat("fiskheroes:metal_heat");
        short heatCd = data.getRaw("fiskheroes:metal_heat_cooldown") instanceof Number n ? n.shortValue() : 0;
        if (curMetalHeat >= 1.0F && heatCd <= 0) {
            heatCd = 200;
            data.set("fiskheroes:metal_heat_cooldown", heatCd);
        }
        if (heatCd > 0) {
            heatCd = (short) (heatCd - 1);
            data.set("fiskheroes:metal_heat_cooldown", heatCd);
        }
        if (prevMetalHeat == curMetalHeat && curMetalHeat > 0.0F && heatCd <= 0) {
            data.setFloat("fiskheroes:metal_heat", Math.max(0.0F, curMetalHeat - 1.0F / 300.0F));
        }

        // --- FIRE RESISTANCE ---
        ModifierEntry fireRes = hero.getEnabledModifier(player, Modifier.FIRE_RESISTANCE);
        if (fireRes != null) {
            int maxFire = Math.max(1, fireRes.getInt("duration", 60));
            if (player.getRemainingFireTicks() > maxFire) {
                player.setRemainingFireTicks(maxFire);
            }
        }

        // --- SPEED DISINTEGRATION ---
        if (server) {
            ModifierEntry disint = hero.getEnabledModifier(player, Modifier.SPEED_DISINTEGRATION);
            Vec3 curPos = player.position();
            UUID uid = player.getUUID();
            Vec3 prevPos = SPEED_DISINTEGRATION_PREV_POS.put(uid, curPos);
            float distAcc = SPEED_DISINTEGRATION_DIST.getOrDefault(uid, 0.0F);
            if (disint != null && prevPos != null) {
                float step = (float) curPos.distanceTo(prevPos);
                distAcc += step;
                float factor = Math.max(0.1F, disint.getFloat("factor", 0.25F));
                if (step > 0.25F && distAcc >= factor) {
                    int ticks = Math.min(4, (int) (distAcc / factor));
                    distAcc -= ticks * factor;
                    Vec3 saved = player.getDeltaMovement();
                    player.invulnerableTime = 0;
                    player.hurt(player.damageSources().magic(), 1.0F * ticks);
                    player.setDeltaMovement(saved);
                }
            }
            SPEED_DISINTEGRATION_DIST.put(uid, Math.max(0.0F, distAcc - 1.0F));
        }

        // --- ETERNIUM WEAKNESS ---
        if (server && player.tickCount % 10 == 0) {
            ModifierEntry etWeak = hero.getEnabledModifier(player, Modifier.ETERNIUM_WEAKNESS);
            if (etWeak != null) {
                boolean exposed = false;
                for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                    ItemStack s = player.getInventory().getItem(i);
                    if (!s.isEmpty() && isPoisonEterniumId(BuiltInRegistries.ITEM.getKey(s.getItem()))) {
                        exposed = true;
                        break;
                    }
                }
                if (!exposed) {
                    int r = Mth.clamp((int) Math.ceil(etWeak.getFloat("radius", 3.0F)), 1, 6);
                    BlockPos center = player.blockPosition();
                    outer:
                    for (BlockPos bp : BlockPos.betweenClosed(center.offset(-r, -r, -r), center.offset(r, r, r))) {
                        if (isPoisonEterniumId(BuiltInRegistries.BLOCK.getKey(level.getBlockState(bp).getBlock()))) {
                            exposed = true;
                            break outer;
                        }
                    }
                }
                if (exposed) {
                    int dur = Math.max(20, etWeak.getInt("duration", 120));
                    if (!player.getPersistentData().contains("fiskheroes_effect_eternium")) {
                        ModNetworking.dispatchModifierSound(player, etWeak, "INFLICT", false);
                    }
                    player.getPersistentData().putInt("fiskheroes_effect_eternium", dur);
                    player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, dur, 1, false, true));
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, dur, 0, false, true));
                }
            }
        }

        // --- POTION RETENTION ---
        if (server && player.tickCount % 2 == 1) {
            ModifierEntry potRet = hero.getEnabledModifier(player, Modifier.POTION_RETENTION);
            if (potRet != null) {
                for (String effId : potRet.getStringList("potionEffects")) {
                    Holder<net.minecraft.world.effect.MobEffect> holder = DamageProfile.resolveMobEffect(effId);
                    if (holder != null) {
                        MobEffectInstance cur = player.getEffect(holder);
                        if (cur != null && !cur.isInfiniteDuration()) {
                            player.addEffect(new MobEffectInstance(holder, cur.getDuration() + 1, cur.getAmplifier(),
                                    cur.isAmbient(), cur.isVisible(), cur.showIcon()));
                        }
                    }
                }
            }
        }

        // --- TENTACLES (1:1 port of 1.7.10 ModifierTentacles) ---
        ModifierEntry tentMod = hero.getEnabledModifier(player, Modifier.TENTACLES);
        if (tentMod != null) {
            Object rawTent = data.getRaw("fiskheroes:tentacles");
            boolean hasTentacles = rawTent instanceof JSDataManager.JSTagList tl && !tl.isEmpty();
            boolean retracting = data.getBool("fiskheroes:tentacles_retracting");
            if (hasTentacles) {
                data.incrementFloat("fiskheroes:tentacle_extend_timer", 10.0F, 10.0F, !retracting, retracting);
                if (retracting && data.getFloat("fiskheroes:tentacle_extend_timer") <= 0.0F) {
                    discardOwnedTentacles(player, data);
                } else {
                    float extend = data.getFloat("fiskheroes:tentacle_extend_timer");
                    float climbRange = 0.0F;
                    int minAnchors = 2;
                    JsonObject props = tentMod.getRawProperties();
                    if (props != null && props.has("climbing") && props.get("climbing").isJsonObject()) {
                        JsonObject c = props.getAsJsonObject("climbing");
                        climbRange = c.has("range") && c.get("range").isJsonPrimitive() ? c.get("range").getAsFloat() : 0.0F;
                        minAnchors = c.has("minAnchorPoints") && c.get("minAnchorPoints").isJsonPrimitive() ? c.get("minAnchorPoints").getAsInt() : 2;
                    }
                    int anchoredCount = 0;
                    for (EntityTentacle t : getOwnedTentacles(player, data)) {
                        if (t.isAnchored()) anchoredCount++;
                    }
                    boolean climbing = climbRange > 0.0F && extend >= 1.0F && anchoredCount >= minAnchors
                            && !(player instanceof Player pl && pl.getAbilities().flying);
                    if (data.getBool("fiskheroes:tentacle_lift") && climbing) {
                        player.resetFallDistance();
                    }
                    int tGrabId = data.getInt("fiskheroes:grab_id");
                    if (tGrabId >= 0) {
                        Entity grabbed = level.getEntity(tGrabId);
                        if (grabbed != null && grabbed.isAlive()) {
                            float scale = Math.max(0.1F, data.getFloat("fiskheroes:scale"));
                            float range = tentMod.getFloat("range", 8.0F);
                            double d = (grabbed instanceof ItemEntity ? 1.0 : Mth.lerp(Mth.clamp(data.getFloat("fiskheroes:grab_distance"), 0.0F, 1.0F), 2.0F, range)) * scale;
                            Vec3 target = player.getEyePosition().add(player.getLookAngle().scale(d));
                            Vec3 center = grabbed.position().add(0, grabbed.getBbHeight() * 0.5, 0);
                            Vec3 diff = target.subtract(center);
                            grabbed.setDeltaMovement(grabbed.getDeltaMovement().scale(0.2).add(diff.scale(0.2)));
                            grabbed.hurtMarked = true;
                            grabbed.resetFallDistance();
                        } else {
                            for (EntityTentacle t : getOwnedTentacles(player, data)) {
                                if (t.getHookedEntity() != null) t.hook(null);
                            }
                            data.setInt("fiskheroes:grab_id", -1);
                        }
                    }
                }
            } else {
                data.setFloat("fiskheroes:tentacle_extend_timer", 0.0F);
                data.setBool("fiskheroes:tentacle_lift", false);
                data.setBool("fiskheroes:tentacles_retracting", false);
            }
        } else {
            data.incrementFloat("fiskheroes:tentacle_extend_timer", 10.0F, 10.0F, false, true);
            if (data.getRaw("fiskheroes:tentacles") != null) {
                discardOwnedTentacles(player, data);
            }
        }

        // --- SHAPE SHIFTING (exact port of ModifierShapeShifting.java) ---
        if (hero.hasEnabledModifier(player, Modifier.SHAPE_SHIFTING)) {
            boolean shifting = data.getBool("fiskheroes:shape_shifting");
            float sst = data.getFloat("fiskheroes:shape_shift_timer");
            if (shifting && sst >= 0.48F && sst <= 0.54F) {
                String to = data.getString("fiskheroes:shape_shifting_to");
                data.set("fiskheroes:disguise", to);
            }
            data.incrementFloat("fiskheroes:shape_shift_timer", 50.0F, 50.0F, shifting, false);
            if (shifting && data.getFloat("fiskheroes:shape_shift_timer") >= 1.0F) {
                data.setBool("fiskheroes:shape_shifting", false);
                data.setFloat("fiskheroes:shape_shift_timer", 0.0F);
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
            if (curLvl >= 4 && player.isSprinting() && !player.isShiftKeyDown() && actualVel.horizontalDistanceSqr() > 0.04) {
                BlockPos below = BlockPos.containing(player.getX(), player.getY() - 0.1, player.getZ());
                if (level.getFluidState(below).is(net.minecraft.tags.FluidTags.WATER)) {
                    Vec3 m = player.getDeltaMovement();
                    if (m.y < 0.0) {
                        player.setDeltaMovement(m.x, 0.02, m.z);
                        player.setOnGround(true);
                    }
                }
            }
            // Super Speed Wall Running (speed >= 4)
            if (curLvl >= 4 && player.isSprinting() && horizColl) {
                Vec3 m = player.getDeltaMovement();
                double vy = Mth.clamp(0.32 + curLvl * 0.04, 0.32, 0.65);
                player.setDeltaMovement(m.x, Math.max(m.y, vy), m.z);
                player.resetFallDistance();
                player.hurtMarked = true;
                if (server && level instanceof ServerLevel sl && player.tickCount % 2 == 0) {
                    sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 0.5, player.getZ(),
                            3, 0.25, 0.35, 0.25, 0.06);
                }
            }
            if (server && superSpeed.getBoolean("canUseTachyons", true)) {
                ItemTachyonDevice.tickTachyonDrain(player);
            }
            if (server && level instanceof ServerLevel sl && actualVel.horizontalDistanceSqr() > 0.02) {
                if (player.tickCount % 2 == 0) {
                    sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 0.9, player.getZ(),
                            Math.min(6, 1 + curLvl / 2), 0.3, 0.6, 0.3, 0.05);
                }
                if (superSpeed.getBoolean("canUseTreadmill", true) && player.tickCount % 100 == 0) {
                    int xpLvl = data.getByte("fiskheroes:speed_experience_level");
                    if (xpLvl < 30) {
                        int total = data.getInt("fiskheroes:speed_experience_total") + 1;
                        data.setInt("fiskheroes:speed_experience_total", total);
                        data.setFloat("fiskheroes:speed_experience_bar", (total % 20) / 20.0F);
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
            if (server && SlowMotionHandler.isSlowMoActive()) {
                // Keep speedster agile during global 4-TPS slow-motion
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 10, 1, false, false));
                player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 10, 1, false, false));
            }
        }

        // --- WATER BREATHING & FIRE IMMUNITY ---
        if (hero.hasEnabledModifier(player, Modifier.WATER_BREATHING)) {
            player.setAirSupply(player.getMaxAirSupply());
        }
        if (hero.hasEnabledModifier(player, Modifier.FIRE_IMMUNITY)
                && data.getInt("fiskheroes:metal_heat_cooldown") <= 0
                && player.isOnFire()) {
            player.clearFire();
        }

        // --- HEALING FACTOR & REGENERATION ---
        if (server) {
            ModifierEntry healFactor = hero.getEnabledModifier(player, Modifier.HEALING_FACTOR);
            if (healFactor != null) {
                int delay = healFactor.getInt("delay", 80);
                float healAmt = Math.max(0.5F, healFactor.getFloat("healAmount", 1.0F));
                int tsd = data.getInt("fiskheroes:time_since_damaged");
                if (tsd >= delay && player.getHealth() < player.getMaxHealth()) {
                    player.heal(healAmt);
                    if (tsd == delay) {
                        ModNetworking.dispatchModifierSound(player, healFactor, "HEAL", false);
                    }
                }
            }
            ModifierEntry regen = hero.getEnabledModifier(player, Modifier.REGENERATION);
            if (regen != null) {
                float factor = Math.max(1.0F, regen.getFloat("factor", 4.0F));
                int interval = Math.max(5, (int) (80.0F / factor));
                if (player.getFoodData().getFoodLevel() >= 18 && player.getHealth() < player.getMaxHealth() && player.tickCount % interval == 0) {
                    player.heal(1.0F);
                    ModNetworking.dispatchModifierSound(player, regen, "HEAL", false);
                }
            }
        }

        // --- POTION IMMUNITY ---
        if (server) {
            ModifierEntry potImm = hero.getEnabledModifier(player, Modifier.POTION_IMMUNITY);
            if (potImm != null) {
                for (String effId : potImm.getStringList("potionEffects")) {
                    Holder<net.minecraft.world.effect.MobEffect> holder = DamageProfile.resolveMobEffect(effId);
                    if (holder != null) {
                        player.removeEffect(holder);
                    }
                }
            }
        }

        // --- INVISIBILITY & SHADOWFORM ---
        // Do NOT apply instant vanilla MobEffects.INVISIBILITY so HeroSuitLayer's smooth opacity fade & Martian Vision work!
        if (server) {
            boolean shadowOn = hero.hasEnabledModifier(player, Modifier.SHADOWFORM) && data.getBool("fiskheroes:shadowform");
            if (shadowOn) {
                player.clearFire();
            }
            boolean invis = (hero.hasEnabledModifier(player, Modifier.INVISIBILITY) && data.getBool("fiskheroes:invisible")) || shadowOn;
            if (invis) {
                // Drop hostile mob aggro while invisible/shadowform (replacing vanilla invisibility aggro suppression)
                if (player.tickCount % 10 == 0) {
                    for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(24.0), m -> m.getTarget() == player)) {
                        mob.setTarget(null);
                    }
                }
                if (shadowOn && level instanceof ServerLevel sl && player.tickCount % 3 == 0) {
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

        // --- WALL CRAWLING (walls + ceiling adhesion via pitch-directed motion & jump+sneak ceiling stick) ---
        boolean hasWallCrawl = hero.hasEnabledModifier(player, Modifier.WALL_CRAWLING);
        boolean ceilAbove = !level.isEmptyBlock(BlockPos.containing(player.getX(), player.getY() + player.getBbHeight() + 0.15, player.getZ()));
        boolean stickCeiling = hasWallCrawl && ceilAbove && !player.onGround() && (player.isShiftKeyDown() || data.getBool("fiskheroes:wall_crawling")) && player.getXRot() < -25.0F;
        boolean wallCrawling = hasWallCrawl && !player.onGround() && (horizColl || stickCeiling);
        data.setBool("fiskheroes:wall_crawling", wallCrawling);
        if (wallCrawling) {
            Vec3 m = player.getDeltaMovement();
            double y;
            if (stickCeiling) {
                y = player.isShiftKeyDown() ? 0.08 : 0.04;
            } else if (player.isShiftKeyDown()) {
                y = 0.0;
            } else if (player.zza < -0.05F || player.getXRot() > 35.0F) {
                y = -0.20;
            } else {
                y = 0.22;
            }
            player.setDeltaMovement(m.x, y, m.z);
            player.resetFallDistance();
        }

        // --- SIZE MANIPULATION (with ceiling/wall collision check before growing!) ---
        byte sizeStateBeforeTick = data.getByte("fiskheroes:size_state");
        ModifierEntry sizeMod = hero.getEnabledModifier(player, Modifier.SIZE_MANIPULATION);
        if (sizeMod != null) {
            float min = Math.max(0.0625F, sizeMod.getFloat("minSize", 0.5F));
            float max = Math.min(16.0F, sizeMod.getFloat("maxSize", 1.0F));
            boolean instant = sizeMod.getBoolean("isInstant", true);
            float step = instant ? (max - min) / 7.0F : (max - min) / 60.0F;
            float curScale = data.getFloat("fiskheroes:scale");
            if (curScale <= 0.0F) curScale = 1.0F;
            float prevScale = curScale;
            byte state = data.getByte("fiskheroes:size_state");
            if (state > 0) {
                float nextScale = Math.min(max, curScale + step);
                boolean canGrow = !Rule.ALLOW_QR.get(player, hero) && data.getFloat("fiskheroes:qr_timer") >= 0.9F;
                if (!canGrow) {
                    double ratio = nextScale / curScale;
                    double w = player.getBbWidth() * ratio;
                    double h = player.getBbHeight() * ratio;
                    double dw = (w - player.getBbWidth()) * 0.5;
                    double dh = h - player.getBbHeight();
                    AABB grown = player.getBoundingBox().inflate(dw, 0.0, dw).expandTowards(0.0, dh, 0.0);
                    if (level.noCollision(player, grown) || level.noCollision(player, grown.move(0.0, -dh * 0.5, 0.0))) {
                        canGrow = true;
                    }
                }
                if (canGrow) {
                    curScale = nextScale;
                    if (curScale >= max - 1e-4F) {
                        curScale = max;
                        data.setByte("fiskheroes:size_state", (byte) 0);
                        if (server) {
                            ModNetworking.dispatchModifierSound(player, sizeMod, "GROW_STOP", false);
                        }
                    }
                } else {
                    data.setByte("fiskheroes:size_state", (byte) 0);
                    if (server) {
                        ModNetworking.dispatchModifierSound(player, sizeMod, "GROW_STOP", false);
                    }
                }
            } else if (state < 0) {
                curScale = Math.max(min, curScale - step);
                if (curScale <= min + 1e-4F) {
                    curScale = min;
                    data.setByte("fiskheroes:size_state", (byte) 0);
                    if (server) {
                        ModNetworking.dispatchModifierSound(player, sizeMod, "SHRINK_STOP", false);
                    }
                }
            }
            curScale = Mth.clamp(curScale, min, max);
            data.setFloat("fiskheroes:scale", curScale);

            if (server && Math.abs(curScale - prevScale) > 1e-4F && player.isAlive()) {
                float hpRatio = (float) (Math.cbrt(curScale) / Math.cbrt(prevScale));
                player.setHealth(Mth.clamp(player.getHealth() * hpRatio, 1.0F, player.getMaxHealth()));
            }

            // Tiny mob-targeting immunity when scale <= 0.125
            if (server && curScale <= 0.125F && curScale < max) {
                for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(16.0), m -> m.getTarget() == player)) {
                    mob.setTarget(null);
                }
            }
        } else {
            float defScale = Mth.clamp(hero.getDefaultScale(player), 0.1F, 8.0F);
            data.setFloat("fiskheroes:scale", defScale);
        }

        // --- QUANTUM REALM ENTRY & EXIT TIMER (with qr_origin dim save/restore) ---
        float curScaleForQR = data.getFloat("fiskheroes:scale");
        boolean inQuantumRealm = level.dimension() == ModDimensions.QUANTUM_REALM;
        float qrMaxSize = sizeMod != null ? Math.min(1.0F, sizeMod.getFloat("maxSize", 1.0F)) : 1.0F;
        boolean canQREnter = !inQuantumRealm && Rule.ALLOW_QR.get(player, hero) && curScaleForQR > 0.0F && curScaleForQR <= 0.12F;
        boolean canQRExit = inQuantumRealm && sizeMod != null && curScaleForQR >= qrMaxSize - 1e-3F && (sizeStateBeforeTick > 0 || data.getFloat("fiskheroes:qr_timer") >= 1.0F);
        int qrTicks = Math.max(20, Rule.TICKS_QRTIMER.get(player, hero));
        float qrTimer = data.getFloat("fiskheroes:qr_timer");
        if (canQRExit) {
            data.setFloat("fiskheroes:qr_timer", 1.0F);
            if (server && player instanceof ServerPlayer sp) {
                data.setFloat("fiskheroes:qr_timer", 0.0F);
                data.setByte("fiskheroes:size_state", (byte) 0);
                Object origObj = data.getRaw("fiskheroes:qr_origin");
                net.minecraft.resources.ResourceKey<Level> targetDim = Level.OVERWORLD;
                if (origObj instanceof JSDataManager.JSCoords coords) {
                    if (coords.dimension == -1) targetDim = Level.NETHER;
                    else if (coords.dimension == 1) targetDim = Level.END;
                    else if (coords.dimension == 2) targetDim = ModDimensions.MOON;
                    else targetDim = Level.OVERWORLD;
                }
                if (ModDimensions.teleportToDimension(sp, targetDim)) {
                    if (origObj instanceof JSDataManager.JSCoords coords) {
                        sp.teleportTo(coords.posX + 0.5, coords.posY, coords.posZ + 0.5);
                    }
                    sp.displayClientMessage(Component.literal("Exited the Quantum Realm!")
                            .withStyle(ChatFormatting.AQUA), true);
                }
            }
        } else if (canQREnter) {
            qrTimer += 1.0F / qrTicks;
            if (qrTimer >= 1.0F) {
                data.setFloat("fiskheroes:qr_timer", 0.0F);
                if (server && player instanceof ServerPlayer sp) {
                    BlockPos bp = sp.blockPosition();
                    net.minecraft.resources.ResourceKey<Level> dim = sp.level().dimension();
                    int dimInt = dim == Level.NETHER ? -1 : (dim == Level.END ? 1 : (dim == ModDimensions.MOON ? 2 : 0));
                    data.set("fiskheroes:qr_origin", new JSDataManager.JSCoords(bp.getX(), bp.getY(), bp.getZ(), dimInt));
                    if (ModDimensions.teleportToDimension(sp, ModDimensions.QUANTUM_REALM)) {
                        sp.displayClientMessage(Component.literal("Entered the Quantum Realm!")
                                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                    }
                }
            } else {
                data.setFloat("fiskheroes:qr_timer", qrTimer);
            }
        } else if (qrTimer > 0.0F) {
            data.setFloat("fiskheroes:qr_timer", Math.max(0.0F, qrTimer - 1.0F / 40.0F));
        }

        // --- TELEKINESIS ---
        ModifierEntry tkMod = hero.getEnabledModifier(player, Modifier.TELEKINESIS);
        if (server && tkMod != null && data.getBool("fiskheroes:telekinesis")) {
            float tkRange = Math.max(3.5F, tkMod.getFloat("range", 10.0F));
            JsonObject canGrab = tkMod.getObject("canGrab");
            JsonObject tkPerms = tkMod.getObject("telekinesis");
            int grabId = data.getInt("fiskheroes:grab_id");
            Entity grabbed = grabId >= 0 ? level.getEntity(grabId) : null;
            if (grabbed != null && !grabbed.isAlive()) {
                grabbed.getData(ModAttachments.HERO_DATA).setInt("fiskheroes:grabbed_by", -1);
                data.setInt("fiskheroes:grab_id", -1);
                grabbed = null;
            }
            if (grabbed == null) {
                Vec3 start = player.getEyePosition();
                Vec3 look = player.getLookAngle();
                AABB search = player.getBoundingBox().expandTowards(look.scale(tkRange)).inflate(1.5);
                Entity bestCand = null;
                double bestDist = Double.MAX_VALUE;
                for (Entity cand : level.getEntities(player, search, e -> canTelekinesisGrab(e, player, canGrab))) {
                    var hit = cand.getBoundingBox().inflate(0.6).clip(start, start.add(look.scale(tkRange)));
                    if (hit.isPresent()) {
                        double d = hit.get().distanceToSqr(start);
                        if (d < bestDist) {
                            bestDist = d;
                            bestCand = cand;
                        }
                    }
                }
                if (bestCand != null) {
                    grabbed = bestCand;
                    data.setInt("fiskheroes:grab_id", grabbed.getId());
                    float normDist = Mth.clamp((float) ((start.distanceTo(grabbed.position()) - 2.0) / Math.max(0.5, tkRange - 2.0)), 0.0F, 1.0F);
                    data.setFloat("fiskheroes:grab_distance", normDist);
                    grabbed.getData(ModAttachments.HERO_DATA).setInt("fiskheroes:grabbed_by", player.getId());
                    ModNetworking.dispatchModifierSound(player, tkMod, "GRAB", false);
                }
            }
            if (grabbed != null && grabbed.isAlive()) {
                float grabNorm = Mth.clamp(data.getFloat("fiskheroes:grab_distance"), 0.0F, 1.0F);
                float dist = Mth.lerp(grabNorm, 2.0F, tkRange) * Math.max(0.25F, data.getFloat("fiskheroes:scale"));
                Vec3 targetPos = player.getEyePosition().add(player.getLookAngle().scale(dist));
                Vec3 pull = targetPos.subtract(grabbed.position().add(0, grabbed.getBbHeight() * 0.5, 0)).scale(0.35);
                grabbed.setDeltaMovement(pull);
                if (player.isShiftKeyDown()) {
                    boolean explodeCreepers = tkPerms == null || !tkPerms.has("explodeCreepers") || tkPerms.get("explodeCreepers").getAsBoolean();
                    if (explodeCreepers && grabbed instanceof Creeper creeper) {
                        creeper.setDeltaMovement(creeper.getDeltaMovement().add(
                                (level.random.nextDouble() - 0.5) * 0.4,
                                (level.random.nextDouble() - 0.5) * 0.4,
                                (level.random.nextDouble() - 0.5) * 0.4
                        ));
                        creeper.ignite();
                    }
                }
                grabbed.hurtMarked = true;
                grabbed.resetFallDistance();
            }
        } else if (!hero.hasEnabledModifier(player, Modifier.TENTACLES) && data.getInt("fiskheroes:grab_id") >= 0) {
            if (server) {
                Entity prevGrab = level.getEntity(data.getInt("fiskheroes:grab_id"));
                if (prevGrab != null) {
                    prevGrab.getData(ModAttachments.HERO_DATA).setInt("fiskheroes:grabbed_by", -1);
                }
                if (tkMod != null) {
                    ModNetworking.dispatchModifierSound(player, tkMod, "RELEASE", false);
                }
            }
            data.setInt("fiskheroes:grab_id", -1);
        }

        // Update scope_timer, weapon_animation_timer & spodermen
        boolean scoping = data.getBool("fiskheroes:scoping") || ItemLaserGun.isScoping(player);
        data.incrementFloat("fiskheroes:scope_timer", 4.0F, 4.0F, scoping, !scoping);
        float weaponAnim = data.getFloat("fiskheroes:weapon_animation_timer");
        if (weaponAnim > 0.0F) {
            data.incrementFloat("fiskheroes:weapon_animation_timer", 6.0F, 6.0F, false, true);
        }
        if (server && hero.getRegistryName() != null && hero.getRegistryName().toString().contains("spodermen") && !data.getBool("fiskheroes:spodermen")) {
            data.setBool("fiskheroes:spodermen", true);
        }
        if (server && data.getBool("fiskheroes:penetrate_martian_invis") && hero.getEnabledModifier(player, Modifier.HEAT_VISION) == null && !data.getBool("fiskheroes:heat_vision")) {
            // Left driven by hero tick / suit if set
        }
        if (server && data.getVelocity9Ticks() > 0) {
            data.setFloat("fiskheroes:vel9_convert", Math.min(1.0F, data.getFloat("fiskheroes:vel9_convert") + 0.05F));
            if (data.getVelocity9Ticks() == 1) {
                data.setStatusEffect("speed_sickness", 600);
            }
        } else if (data.getFloat("fiskheroes:vel9_convert") > 0.0F) {
            data.setFloat("fiskheroes:vel9_convert", Math.max(0.0F, data.getFloat("fiskheroes:vel9_convert") - 0.05F));
        }

        // --- GRAVITY MANIPULATION (exact port of ModifierGravityManipulation.java with persistent timed gravity) ---
        ModifierEntry gravMod = hero.getEnabledModifier(player, Modifier.GRAVITY_MANIPULATION);
        if (server && gravMod != null && data.getBool("fiskheroes:gravity_manip") && player.tickCount % 8 == 0 && level instanceof ServerLevel sl) {
            float radius = gravMod.getFloat("radius", 16.0F);
            float range = gravMod.getFloat("range", 24.0F);
            if (radius > 0.0F && range > 0.0F) {
                float minG = gravMod.getFloat("minGravity", 0.0F);
                float maxG = gravMod.getFloat("maxGravity", 2.0F);
                boolean affectsUser = gravMod.getBoolean("affectsUser", false);
                float f = data.getFloat("fiskheroes:gravity_amount");
                float gAmt = f > 0.0F ? Mth.lerp(f, 1.0F, maxG) : (f < 0.0F ? Mth.lerp(-f, 1.0F, minG) : 1.0F);

                Vec3 start = player.getEyePosition();
                Vec3 end = start.add(player.getLookAngle().scale(range));
                BlockHitResult bhr = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                Vec3 center = bhr.getType() != HitResult.Type.MISS ? bhr.getLocation() : end;

                int gravColor = 0xAA33FF;
                EntityGravityWave wave = new EntityGravityWave(level, player, center.x, center.y + 0.1, center.z,
                        radius, gAmt, gravColor, affectsUser, 60);
                level.addFreshEntity(wave);
                sl.sendParticles(ParticleTypes.REVERSE_PORTAL, center.x, center.y + 0.5, center.z, 24, radius * 0.25, 0.4, radius * 0.25, 0.05);
                ModNetworking.dispatchModifierSound(player, gravMod, "WAVE", false);
            }
        }

        // --- CONTINUOUS BEAM POWERS (HEAT VISION / ENERGY PROJECTION / SONIC WAVES / FLAME BLAST) ---
        if (server && level instanceof ServerLevel sl) {
            boolean hvActive = data.getBool("fiskheroes:heat_vision");
            boolean epActive = data.getBool("fiskheroes:energy_projection");
            boolean swActive = data.getBool("fiskheroes:sonic_waves");
            boolean fbActive = data.getBool("fiskheroes:aiming");
            boolean playedHvFallback = false;
            boolean playedEpFallback = false;
            boolean playedSwFallback = false;
            boolean playedFbFallback = false;

            for (ModifierEntry entry : hero.getEnabledModifiers(player)) {
                if (entry.modifier == Modifier.HEAT_VISION && hvActive) {
                    double beamLen = fireBeamTick(sl, player, entry, ParticleTypes.SMOKE, 7.0F, 32.0F, true, 0, false, 0.0F);
                    data.set("fiskheroes:heat_vision_length", beamLen);
                    if (!playedHvFallback && entry.getSoundEvents("BEAM_AMBIENT").isEmpty() && entry.getSoundEvents("SHOOT").isEmpty() && player.tickCount % 8 == 0) {
                        sl.playSound(null, player.blockPosition(), ModSounds.ABILITY_HEAT_VISION.get(), SoundSource.PLAYERS, 0.65F, 1.35F);
                        playedHvFallback = true;
                    }
                } else if (entry.modifier == Modifier.ENERGY_PROJECTION && epActive) {
                    fireBeamTick(sl, player, entry, ParticleTypes.ELECTRIC_SPARK, 3.0F, 10.0F, false, 4, false, 0.0F);
                    if (!playedEpFallback && entry.getSoundEvents("BEAM_AMBIENT").isEmpty() && entry.getSoundEvents("SHOOT").isEmpty() && player.tickCount % 8 == 0) {
                        sl.playSound(null, player.blockPosition(), ModSounds.ABILITY_BEAM_LOOP.get(), SoundSource.PLAYERS, 0.75F, 1.35F);
                        playedEpFallback = true;
                    }
                } else if (entry.modifier == Modifier.SONIC_WAVES && swActive) {
                    float kb = entry.getFloat("knockback", 0.025F);
                    boolean breakGlass = entry.getBoolean("canBreakGlass", true);
                    DamageProfile swProfile = entry.getDamageProfile(7.0F);
                    if (player.tickCount % 3 == 0) {
                        EntitySonicWave wave = new EntitySonicWave(sl, player, swProfile, Math.max(0.25F, kb * 12.0F), breakGlass);
                        wave.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                        wave.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.6F, 0.0F);
                        sl.addFreshEntity(wave);
                    }
                    if (!playedSwFallback && entry.getSoundEvents("SHOOT").isEmpty() && entry.getSoundEvents("ENABLE").isEmpty() && entry.getSoundEvents("BEAM_AMBIENT").isEmpty() && player.tickCount % 12 == 0) {
                        sl.playSound(null, player.blockPosition(), ModSounds.ABILITY_SONIC_WAVE.get(), SoundSource.PLAYERS, 0.85F, 1.15F);
                        playedSwFallback = true;
                    }
                } else if (entry.modifier == Modifier.FLAME_BLAST && fbActive) {
                    fireBeamTick(sl, player, entry, ParticleTypes.SMOKE, 5.0F, 10.0F, true, 0, true, 0.18F);
                    if (!playedFbFallback && entry.getSoundEvents("SHOOT").isEmpty() && player.tickCount % 8 == 0) {
                        sl.playSound(null, player.blockPosition(), ModSounds.ABILITY_HEAT_VISION.get(), SoundSource.PLAYERS, 0.65F, 0.9F);
                        playedFbFallback = true;
                    }
                }
            }
            if (!hvActive && data.getDouble("fiskheroes:heat_vision_length") > 0.0) {
                data.set("fiskheroes:heat_vision_length", 0.0);
            }
        }
        // Sonic Waves downward-pitch hover lift / fall reduction (runs both sides smoothly)
        if (data.getBool("fiskheroes:sonic_waves") && hero.hasEnabledModifier(player, Modifier.SONIC_WAVES)) {
            if (!player.getAbilities().flying && player.getXRot() > 45.0F) {
                float f = Math.max(player.getXRot() - 45.0F, 0.0F) / 45.0F;
                player.fallDistance = Math.max(player.fallDistance - 0.4F * f, 0.0F);
                Vec3 m = player.getDeltaMovement();
                player.setDeltaMovement(m.x, m.y + 0.05 * f, m.z);
                if (server) player.hurtMarked = true;
            }
        }
    }

    private static double fireBeamTick(ServerLevel level, Player player, ModifierEntry entry, ParticleOptions particle, float defaultDmg, float defaultRange, boolean igniteBlock, int resetHitInterval, boolean applyKnockback) {
        return fireBeamTick(level, player, entry, particle, defaultDmg, defaultRange, igniteBlock, resetHitInterval, applyKnockback, 0.2F);
    }

    private static double fireBeamTick(ServerLevel level, Player player, ModifierEntry entry, ParticleOptions particle, float defaultDmg, float defaultRange, boolean igniteBlock, int resetHitInterval, boolean applyKnockback, float knockbackStrength) {
        double range = entry.getFloat("range", defaultRange);
        double radius = Math.max(0.35, entry.getFloat("radius", 0.1F));
        Vec3 start = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = start.add(look.scale(range));

        BlockHitResult bhr = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 hitPos = bhr.getType() != HitResult.Type.MISS ? bhr.getLocation() : end;

        if (bhr.getType() != HitResult.Type.MISS) {
            if (player.tickCount % 2 == 0) {
                level.sendParticles(particle, hitPos.x, hitPos.y, hitPos.z, 2, 0.08, 0.08, 0.08, 0.02);
            }
            // Beam block griefing (melting ice/snow, igniting flammables) when allowed
            boolean canGrief = entry.getBoolean("canDoGriefing", igniteBlock)
                    && level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING);
            if (canGrief && igniteBlock && player.tickCount % 6 == 0) {
                BlockPos bp = bhr.getBlockPos();
                BlockState bs = level.getBlockState(bp);
                if (bs.is(Blocks.ICE) || bs.is(Blocks.FROSTED_ICE)) {
                    level.setBlockAndUpdate(bp, Blocks.WATER.defaultBlockState());
                } else if (bs.is(Blocks.SNOW) || bs.is(Blocks.SNOW_BLOCK) || bs.is(ModBlocks.ICE_LAYER.get())) {
                    level.removeBlock(bp, false);
                } else {
                    BlockPos place = bp.relative(bhr.getDirection());
                    if (level.isEmptyBlock(place) && bs.isFlammable(level, bp, bhr.getDirection())) {
                        level.setBlockAndUpdate(place, Blocks.FIRE.defaultBlockState());
                    }
                }
            }
        }

        Vec3 delta = hitPos.subtract(start);
        AABB search = player.getBoundingBox().expandTowards(delta).inflate(radius + 0.65);
        DamageProfile profile = entry.getDamageProfile(defaultDmg);
        float masteryMult = 1.0F + 0.08F * getAugmentTrackLevel(player, 5);
        float scale = Math.max(0.1F, player.getData(ModAttachments.HERO_DATA).getFloat("fiskheroes:scale"));
        Vec3 beamDir = delta.lengthSqr() > 1e-6 ? delta.normalize() : look;

        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, search, e -> e != player && e.isAlive())) {
            if (target.getBoundingBox().inflate(radius).clip(start, hitPos).isPresent()) {
                if (resetHitInterval > 0 && player.tickCount % resetHitInterval == 0) {
                    target.invulnerableTime = 0;
                }
                if (player.tickCount % 4 == 0 || (resetHitInterval > 0 && player.tickCount % resetHitInterval == 0)) {
                    DamageSource src = igniteBlock ? player.damageSources().onFire() : player.damageSources().magic();
                    profile.apply(target, player, src, 1.0F * masteryMult);
                    if (igniteBlock) target.igniteForSeconds(3);
                }
                if (applyKnockback && knockbackStrength > 0.0F) {
                    float kb = knockbackStrength * Mth.sqrt(scale);
                    target.setDeltaMovement(target.getDeltaMovement().add(
                            beamDir.x * kb,
                            beamDir.y * kb + 0.01 * scale,
                            beamDir.z * kb
                    ));
                    target.hurtMarked = true;
                }
            }
        }
        return start.distanceTo(hitPos);
    }

    public static void handleAbilityAction(ServerPlayer player, byte actionType, int param, boolean pressed) {
        if (actionType == AbilityActionPayload.ACTION_GUN_RELOAD) {
            if (pressed) {
                HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
                handleGunReload(player, data);
                ModNetworking.syncToTracking(player);
            }
            return;
        }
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
                        float retention = fm != null ? fm.getFloat("diveSpeedRetention", 0.0F) : 0.0F;
                        if (player.isSprinting() && retention > 0.0F) {
                            Vec3 m = player.getDeltaMovement();
                            player.setDeltaMovement(m.x * retention, m.y, m.z * retention);
                            player.hurtMarked = true;
                            data.setBool("fiskheroes:flight_diving", true);
                            ModNetworking.dispatchModifierSound(player, fm, "DIVE", false);
                        } else {
                            ModNetworking.dispatchModifierSound(player, fm, "DISABLE", false);
                        }
                    }
                    ModNetworking.syncToTracking(player);
                }
            }
            case AbilityActionPayload.ACTION_TOGGLE_TENTACLE_LIFT -> {
                ModifierEntry tm = hero.getEnabledModifier(player, Modifier.TENTACLES);
                if (tm != null && data.getRaw("fiskheroes:tentacles") instanceof JSDataManager.JSTagList tl && !tl.isEmpty()) {
                    boolean next = !data.getBool("fiskheroes:tentacle_lift");
                    data.setBool("fiskheroes:tentacle_lift", next);
                    if (next && player.getAbilities().flying && !player.isSpectator()) {
                        player.getAbilities().flying = false;
                        player.onUpdateAbilities();
                    }
                    ModNetworking.syncToTracking(player);
                }
            }
            case AbilityActionPayload.ACTION_BARREL_ROLL -> {
                ModifierEntry cf = hero.getEnabledModifier(player, Modifier.CONTROLLED_FLIGHT);
                boolean canBoost = cf != null && cf.getBoolean("canBoost", true);
                if (cf != null
                        && data.getBool("fiskheroes:flying")
                        && canBoost
                        && player.isSprinting()
                        && data.getFloat("fiskheroes:flight_roll_timer") <= 0.0F) {
                    JsonObject rollObj = cf.getObject("barrelRoll");
                    boolean canRoll = rollObj != null || cf.getBoolean("canRoll", false);
                    if (canRoll) {
                        int duration = (rollObj != null && rollObj.has("duration")) ? Math.max(1, rollObj.get("duration").getAsInt()) : 10;
                        float rollSpeed = (rollObj != null && rollObj.has("speed")) ? rollObj.get("speed").getAsFloat() : 0.15F;
                        if (duration > 0) {
                            byte dir = (byte) (param < 0 ? -1 : 1);
                            float yawRad = (player.getYRot() + 90.0F * dir) * Mth.DEG_TO_RAD;
                            double burst = Math.max(0.45, rollSpeed * 5.0);
                            player.setDeltaMovement(player.getDeltaMovement().add(-Math.sin(yawRad) * burst, 0.0, Math.cos(yawRad) * burst));
                            player.hurtMarked = true;
                            data.setInterpolated("fiskheroes:flight_roll_timer", 1.0F);
                            data.setByte("fiskheroes:flight_roll_dir", dir);
                            data.setInterpolated("fiskheroes:barrel_roll_timer", (float) dir);
                            ModNetworking.dispatchModifierSound(player, cf, "ROLL", false);
                            ModNetworking.syncToTracking(player);
                        }
                    }
                }
            }
            case AbilityActionPayload.ACTION_SCROLL_ABILITY -> {
                int delta = Integer.signum(param);
                if (delta == 0) return;
                if (hero.hasEnabledModifier(player, Modifier.TELEKINESIS) && data.getBool("fiskheroes:telekinesis")
                        && data.getInt("fiskheroes:grab_id") >= 0 && isKeyHeld(player, hero, "TELEKINESIS")) {
                    ModifierEntry tk = hero.getEnabledModifier(player, Modifier.TELEKINESIS);
                    float range = Math.max(2.0F, tk != null ? tk.getFloat("range", 10.0F) : 10.0F);
                    float next = Mth.clamp(data.getFloat("fiskheroes:grab_distance") + (float) delta / Math.max(2.0F, range - 2.0F), 0.0F, 1.0F);
                    data.setFloat("fiskheroes:grab_distance", next);
                    ModNetworking.syncToTracking(player);
                } else if (hero.hasEnabledModifier(player, Modifier.TENTACLES) && data.getInt("fiskheroes:grab_id") >= 0
                        && (isKeyHeld(player, hero, "TENTACLES") || isKeyHeld(player, hero, "TENTACLE_GRAB"))) {
                    ModifierEntry tm = hero.getEnabledModifier(player, Modifier.TENTACLES);
                    float range = Math.max(2.0F, tm != null ? tm.getFloat("range", 8.0F) : 8.0F);
                    float next = Mth.clamp(data.getFloat("fiskheroes:grab_distance") + (float) delta / range * 2.0F, 0.0F, 1.0F);
                    data.setFloat("fiskheroes:grab_distance", next);
                    ModNetworking.syncToTracking(player);
                } else if (hero.hasEnabledModifier(player, Modifier.GRAVITY_MANIPULATION) && isKeyHeld(player, hero, "GRAVITY_MANIPULATION")) {
                    ModifierEntry gm = hero.getEnabledModifier(player, Modifier.GRAVITY_MANIPULATION);
                    float next = Mth.clamp(data.getFloat("fiskheroes:gravity_amount") + delta / 3.0F, -1.0F, 1.0F);
                    data.setFloat("fiskheroes:gravity_amount", next);
                    ModNetworking.dispatchModifierSound(player, gm, "SWITCH", false);
                    player.displayClientMessage(Component.literal(String.format(Locale.ROOT, "Gravity: %.2f", next))
                            .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                    ModNetworking.syncToTracking(player);
                } else if (hero.hasEnabledModifier(player, Modifier.SIZE_MANIPULATION) && isKeyHeld(player, hero, "SIZE_MANIPULATION")) {
                    data.setByte("fiskheroes:size_state", (byte) delta);
                    if (delta > 0 && player.level().dimension() == ModDimensions.QUANTUM_REALM && data.getFloat("fiskheroes:scale") >= 1.0F) {
                        data.setFloat("fiskheroes:qr_timer", 1.0F);
                    }
                    ModNetworking.syncToTracking(player);
                } else if (hero.hasEnabledModifier(player, Modifier.SUPER_SPEED) && data.getBool("fiskheroes:speeding")) {
                    int max = Math.max(1, getMaxSpeedLevel(player, hero, data));
                    int next = Mth.clamp(data.getByte("fiskheroes:speed") + delta, 1, max);
                    data.setByte("fiskheroes:speed", (byte) next);
                    player.displayClientMessage(Component.literal("Speed Level: " + next + " / " + max).withStyle(ChatFormatting.YELLOW), true);
                    ModNetworking.syncToTracking(player);
                } else if (hero.hasEnabledModifier(player, Modifier.SIZE_MANIPULATION)) {
                    data.setByte("fiskheroes:size_state", (byte) delta);
                    if (delta > 0 && player.level().dimension() == ModDimensions.QUANTUM_REALM && data.getFloat("fiskheroes:scale") >= 1.0F) {
                        data.setFloat("fiskheroes:qr_timer", 1.0F);
                    }
                    ModNetworking.syncToTracking(player);
                } else if (hero.hasEnabledModifier(player, Modifier.GRAVITY_MANIPULATION)) {
                    ModifierEntry gm = hero.getEnabledModifier(player, Modifier.GRAVITY_MANIPULATION);
                    float next = Mth.clamp(data.getFloat("fiskheroes:gravity_amount") + delta / 3.0F, -1.0F, 1.0F);
                    data.setFloat("fiskheroes:gravity_amount", next);
                    ModNetworking.dispatchModifierSound(player, gm, "SWITCH", false);
                    player.displayClientMessage(Component.literal(String.format(Locale.ROOT, "Gravity: %.2f", next))
                            .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                    ModNetworking.syncToTracking(player);
                } else if (hero.hasEnabledModifier(player, Modifier.TELEKINESIS) && data.getBool("fiskheroes:telekinesis") && data.getInt("fiskheroes:grab_id") >= 0) {
                    ModifierEntry tk = hero.getEnabledModifier(player, Modifier.TELEKINESIS);
                    float range = Math.max(2.0F, tk != null ? tk.getFloat("range", 10.0F) : 10.0F);
                    float next = Mth.clamp(data.getFloat("fiskheroes:grab_distance") + (float) delta / Math.max(2.0F, range - 2.0F), 0.0F, 1.0F);
                    data.setFloat("fiskheroes:grab_distance", next);
                    ModNetworking.syncToTracking(player);
                } else if (hero.hasEnabledModifier(player, Modifier.TENTACLES) && data.getInt("fiskheroes:grab_id") >= 0) {
                    ModifierEntry tm = hero.getEnabledModifier(player, Modifier.TENTACLES);
                    float range = Math.max(2.0F, tm != null ? tm.getFloat("range", 8.0F) : 8.0F);
                    float next = Mth.clamp(data.getFloat("fiskheroes:grab_distance") + (float) delta / range * 2.0F, 0.0F, 1.0F);
                    data.setFloat("fiskheroes:grab_distance", next);
                    ModNetworking.syncToTracking(player);
                } else if (hero.hasEnabledModifier(player, Modifier.EQUIPMENT)) {
                    ModifierEntry eq = hero.getEnabledModifier(player, Modifier.EQUIPMENT);
                    List<HeroSpellEquipment.EquipmentEntry> items = HeroSpellEquipment.getEquipment(player, hero);
                    if (!items.isEmpty()) {
                        int cur = data.getByte("fiskheroes:utility_belt_type");
                        int next = Math.floorMod(cur + delta, items.size());
                        data.setByte("fiskheroes:utility_belt_type", (byte) next);
                        ModNetworking.dispatchModifierSound(player, eq, "SWITCH", false);
                        player.displayClientMessage(Component.literal("Gadget: " + items.get(next).type().defaultName).withStyle(ChatFormatting.AQUA), true);
                        ModNetworking.syncToTracking(player);
                    }
                }
            }
            case AbilityActionPayload.ACTION_SHIELD_BLOCK -> {
                ModifierEntry sh = hero.getEnabledModifier(player, Modifier.SHIELD);
                if (sh != null && data.getBool("fiskheroes:shield") && data.getInt("fiskheroes:shield_cooldown") <= 0) {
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
                if (!pressed) {
                    Set<Integer> held = HELD_SLOTS.get(player.getUUID());
                    if (held != null) held.remove(param);
                    for (String keyId : new ArrayList<>(hero.getKeyBindsMatching(param))) {
                        executeKeyBind(player, hero, data, keyId, false);
                    }
                } else {
                    HELD_SLOTS.computeIfAbsent(player.getUUID(), k -> ConcurrentHashMap.newKeySet()).add(param);
                    List<String> activeKeyIds = new ArrayList<>();
                    for (String keyId : hero.getKeyBindsMatching(param)) {
                        if (hero.isKeyBindActive(player, keyId)) {
                            activeKeyIds.add(keyId);
                        }
                    }
                    for (String keyId : activeKeyIds) {
                        executeKeyBind(player, hero, data, keyId, true);
                    }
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
                        boolean changed = false;

                        if (held.isEmpty() && !stored.isEmpty()) {
                            // 1. Draw stored weapon/item from suit Equipment NBT into main hand
                            player.setItemInHand(InteractionHand.MAIN_HAND, stored.copy());
                            weapons[idx] = ItemStack.EMPTY;
                            ItemHeroArmor.setWeapons(coreStack, weapons);
                            ModNetworking.dispatchHeroSound(player, hero, "WEAPON_EQUIP");
                            player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.PLAYERS, 0.7F, 1.15F);
                            changed = true;
                        } else if (!held.isEmpty() && stored.isEmpty() && entry.matches(held)) {
                            // 2. Store 1 held item (e.g. Infinity Stone / weapon / ammo) INTO suit Equipment NBT
                            weapons[idx] = held.copyWithCount(1);
                            ItemHeroArmor.setWeapons(coreStack, weapons);
                            if (held.getCount() <= 1) {
                                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                            } else {
                                held.shrink(1);
                            }
                            ModNetworking.dispatchHeroSound(player, hero, "WEAPON_UNEQUIP");
                            player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.PLAYERS, 0.7F, 0.85F);
                            changed = true;
                        } else if (!held.isEmpty() && !stored.isEmpty()) {
                            // 3. Exact 1.7.10 MessageEquipment swap case
                            int matchSlot = -1;
                            for (int i = 0; i < entries.size(); i++) {
                                boolean slotEmpty = weapons[i] == null || weapons[i].isEmpty();
                                if (entries.get(i).matches(held) && (slotEmpty || i == idx)) {
                                    matchSlot = i;
                                    break;
                                }
                            }
                            if (matchSlot >= 0) {
                                ItemStack toStore = held.copyWithCount(1);
                                weapons[matchSlot] = toStore;
                                if (matchSlot != idx) {
                                    weapons[idx] = ItemStack.EMPTY;
                                }
                                ItemHeroArmor.setWeapons(coreStack, weapons);
                                if (held.getCount() <= 1) {
                                    player.setItemInHand(InteractionHand.MAIN_HAND, stored.copy());
                                } else {
                                    held.shrink(1);
                                    if (!player.getInventory().add(stored.copy())) {
                                        player.drop(stored.copy(), false);
                                    }
                                }
                                ModNetworking.dispatchHeroSound(player, hero, "WEAPON_UNEQUIP");
                                ModNetworking.dispatchHeroSound(player, hero, "WEAPON_EQUIP");
                                player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.PLAYERS, 0.7F, 1.0F);
                                changed = true;
                            }
                        } else if (!held.isEmpty()) {
                            // 4. Auto-match fallback for multi-slot suits
                            int matchIdx = hero.findMatchingWeaponSlot(held, weapons);
                            if (matchIdx >= 0) {
                                weapons[matchIdx] = held.copyWithCount(1);
                                ItemHeroArmor.setWeapons(coreStack, weapons);
                                if (held.getCount() <= 1) {
                                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                                } else {
                                    held.shrink(1);
                                }
                                ModNetworking.dispatchHeroSound(player, hero, "WEAPON_UNEQUIP");
                                player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.PLAYERS, 0.7F, 0.85F);
                                changed = true;
                            }
                        } else if (held.isEmpty() && stored.isEmpty()) {
                            // 5. Smart inventory-pull convenience: click an empty slice (e.g. Infinity Stone) to socket from inventory
                            for (int invIdx = 0; invIdx < player.getInventory().getContainerSize(); invIdx++) {
                                ItemStack invStack = player.getInventory().getItem(invIdx);
                                if (!invStack.isEmpty() && entry.matches(invStack)) {
                                    weapons[idx] = invStack.copyWithCount(1);
                                    ItemHeroArmor.setWeapons(coreStack, weapons);
                                    invStack.shrink(1);
                                    ModNetworking.dispatchHeroSound(player, hero, "WEAPON_UNEQUIP");
                                    player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.PLAYERS, 0.7F, 0.9F);
                                    changed = true;
                                    break;
                                }
                            }
                        }

                        if (changed) {
                            hero.onTick(player);
                            player.inventoryMenu.broadcastChanges();
                            ModNetworking.syncToTracking(player);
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
        boolean emptyHand = player.getMainHandItem().isEmpty();
        // 0. Super Speed Vortex (speeding + sneaking + empty hand)
        if (hero.hasEnabledModifier(player, Modifier.SUPER_SPEED)
                && data.getBool("fiskheroes:speeding")
                && player.isShiftKeyDown()
                && emptyHand) {
            triggerSpeedVortex(player, data);
            return;
        }
        // 1. Web Swinging right-click launch!
        if (hero.hasEnabledModifier(player, Modifier.WEB_SWINGING) && data.getBool("fiskheroes:web_swinging")) {
            triggerWebSwing(player, hero, data);
            return;
        }
        // 2. Aiming branch: REPULSOR_BLAST, ENERGY_BLAST, ENERGY_BOLT, CACTUS_RECRUITMENT
        if (data.getBool("fiskheroes:aiming")) {
            if (triggerAimedAttack(player, hero, data)) {
                return;
            }
        }
        // 3. Utility Belt / Web Shooters gadget use!
        ModifierEntry eq = hero.getEnabledModifier(player, Modifier.EQUIPMENT);
        if (eq != null && data.getByte("fiskheroes:utility_belt_type") >= 0) {
            triggerUtilityBeltGadget(player, eq, data);
            return;
        }
        // 4. Non-aiming empty-hand (!player.isShiftKeyDown()) powers
        if (!data.getBool("fiskheroes:aiming") && emptyHand && !player.isShiftKeyDown()) {
            if (triggerNonAimedPower(player, hero, data)) {
                return;
            }
        }
        // 5. Ground Smash / Earthquake right-click!
        if (hero.hasEnabledModifier(player, Modifier.EARTHQUAKE) && isKeyHeld(player, hero, "EARTHQUAKE")) {
            triggerEarthquake(player, hero, data);
        } else if (hero.hasEnabledModifier(player, Modifier.GROUND_SMASH) && isKeyHeld(player, hero, "GROUND_SMASH")) {
            triggerGroundSmash(player, hero, data);
        } else if (hero.hasEnabledModifier(player, Modifier.EARTHQUAKE)) {
            triggerEarthquake(player, hero, data);
        } else if (hero.hasEnabledModifier(player, Modifier.GROUND_SMASH)) {
            triggerGroundSmash(player, hero, data);
        }
    }

    private static void executeKeyBind(ServerPlayer player, Hero hero, HeroEntityData data, String keyId, boolean pressed) {
        // 1. Check custom JS keyBindFunc (allow co-bound TRANSFORMATION & built-in handlers to run too!)
        if (pressed) {
            Predicate<Player> jsFunc = hero.getKeyBindFuncs().get(keyId);
            if (jsFunc != null) {
                jsFunc.test(player);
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
                        boolean prev = data.getBool(toggleKey);
                        if (prev != pressed) {
                            data.setBool(toggleKey, pressed);
                            ModNetworking.dispatchModifierSound(player, entry, pressed ? "ENABLE" : "DISABLE", false);
                        }
                    }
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
                if (invis != null) {
                    boolean isToggle = invis.getBoolean("isToggle", true);
                    boolean prev = data.getBool("fiskheroes:invisible");
                    boolean next = isToggle ? (pressed ? !prev : prev) : pressed;
                    if (prev != next) {
                        data.setBool("fiskheroes:invisible", next);
                        if (!ModNetworking.dispatchModifierSound(player, invis, next ? "ENABLE" : "DISABLE", false)) {
                            player.level().playSound(null, player.blockPosition(), ModSounds.ABILITY_PHASE_TOGGLE.get(), SoundSource.PLAYERS, 0.8F, next ? 1.4F : 0.7F);
                        }
                        if (isToggle) {
                            player.displayClientMessage(Component.literal("Invisibility: " + (next ? "ON" : "OFF"))
                                    .withStyle(next ? ChatFormatting.AQUA : ChatFormatting.GRAY), true);
                        }
                    }
                }
            }
            case "SHADOWFORM" -> {
                ModifierEntry sf = hero.getEnabledModifier(player, Modifier.SHADOWFORM);
                if (sf != null) {
                    boolean isToggle = sf.getBoolean("isToggle", true);
                    boolean prev = data.getBool("fiskheroes:shadowform");
                    boolean next = isToggle ? (pressed ? !prev : prev) : pressed;
                    if (prev != next) {
                        data.setBool("fiskheroes:shadowform", next);
                        ModNetworking.dispatchModifierSound(player, sf, next ? "ENABLE" : "DISABLE", false);
                    }
                }
            }
            case "SHADOWDOME" -> {
                if (pressed && hero.hasEnabledModifier(player, Modifier.SHADOWDOME)) {
                    triggerShadowDome(player, data);
                }
            }
            case "HOVER" -> {
                ModifierEntry hv = hero.getEnabledModifier(player, Modifier.HOVER);
                if (hv != null) {
                    boolean isToggle = hv.getBoolean("isToggle", true);
                    boolean prev = data.getBool("fiskheroes:hovering");
                    boolean next = isToggle ? (pressed ? !prev : prev) : pressed;
                    data.setBool("fiskheroes:hovering", next);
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
                            if (next && !player.getMainHandItem().isEmpty()) {
                                return;
                            }
                            data.setBool("fiskheroes:shield", next);
                            if (!next) data.setBool("fiskheroes:shield_blocking", false);
                            if (!ModNetworking.dispatchModifierSound(player, sh, next ? "ENABLE" : "DISABLE", false)) {
                                player.level().playSound(null, player.blockPosition(), ModSounds.ABILITY_SHIELD_TOGGLE.get(), SoundSource.PLAYERS, 0.85F, next ? 1.2F : 0.85F);
                            }
                        }
                    } else {
                        if (pressed && !player.getMainHandItem().isEmpty()) {
                            return;
                        }
                        boolean prev = data.getBool("fiskheroes:shield");
                        data.setBool("fiskheroes:shield", pressed);
                        data.setBool("fiskheroes:shield_blocking", pressed && data.getInt("fiskheroes:shield_cooldown") <= 0);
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
                ModifierEntry cp = hero.getEnabledModifier(player, Modifier.CHARGED_PUNCH);
                if (cp != null) {
                    boolean isToggle = cp.getBoolean("isToggle", true);
                    boolean prev = data.getBool("fiskheroes:punchmode");
                    boolean next = isToggle ? (pressed ? !prev : prev) : pressed;
                    data.setBool("fiskheroes:punchmode", next);
                    if (prev != next) {
                        ModNetworking.dispatchModifierSound(player, cp, next ? "ENABLE" : "DISABLE", false);
                    }
                }
            }
            case "HEAT_VISION" -> {
                ModifierEntry e = hero.getEnabledModifier(player, Modifier.HEAT_VISION);
                if (e != null) {
                    boolean prev = data.getBool("fiskheroes:heat_vision");
                    boolean next = e.getBoolean("isToggle", false) ? (pressed ? !prev : prev) : pressed;
                    data.setBool("fiskheroes:heat_vision", next);
                    if (prev != next) {
                        ModNetworking.dispatchModifierSound(player, e, next ? "SHOOT" : "SHOOT_STOP", next);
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
                        ModNetworking.dispatchModifierSound(player, e, next ? "SHOOT" : "SHOOT_STOP", next);
                        if (next) ModNetworking.dispatchModifierSound(player, e, "BEAM_AMBIENT", true);
                    }
                }
            }
            case "CHARGED_BEAM" -> {
                ModifierEntry e = hero.getEnabledModifier(player, Modifier.CHARGED_BEAM);
                if (e != null) {
                    boolean prev = data.getBool("fiskheroes:beam_charging");
                    boolean next = e.getBoolean("isToggle", false) ? (pressed ? !prev : prev) : pressed;
                    if (next && !prev && data.getFloat("fiskheroes:beam_charge") > 0.0F) {
                        return;
                    }
                    data.setBool("fiskheroes:beam_charging", next);
                    if (prev && !next && data.getFloat("fiskheroes:beam_shooting") > 0.0F) {
                        ModNetworking.dispatchModifierSound(player, e, "SHOOT_STOP", false);
                    }
                }
            }
            case "CHARGE_ENERGY" -> {
                ModifierEntry em = hero.getEnabledModifier(player, Modifier.ENERGY_MANIPULATION);
                if (em != null) {
                    boolean isToggle = em.getBoolean("isToggle", false);
                    boolean prev = data.getBool("fiskheroes:energy_charging");
                    boolean next = isToggle ? (pressed ? !prev : prev) : pressed;
                    data.setBool("fiskheroes:energy_charging", next);
                    if (!prev && next) {
                        ModNetworking.dispatchModifierSound(player, em, "CHARGE", false);
                    }
                }
            }
            case "CHARGE_ICE" -> {
                ModifierEntry cm = hero.getEnabledModifier(player, Modifier.CRYO_CHARGE);
                if (cm != null) {
                    boolean isToggle = cm.getBoolean("isToggle", false);
                    boolean prev = data.getBool("fiskheroes:cryo_charging");
                    boolean next = isToggle ? (pressed ? !prev : prev) : pressed;
                    data.setBool("fiskheroes:cryo_charging", next);
                    if (!prev && next) {
                        ModNetworking.dispatchModifierSound(player, cm, "CHARGE", false);
                    }
                }
            }
            case "SONIC_WAVES" -> {
                ModifierEntry sw = hero.getEnabledModifier(player, Modifier.SONIC_WAVES);
                if (sw != null) {
                    boolean isToggle = sw.getBoolean("isToggle", false);
                    boolean prev = data.getBool("fiskheroes:sonic_waves");
                    boolean next = isToggle ? (pressed ? !prev : prev) : pressed;
                    data.setBool("fiskheroes:sonic_waves", next);
                    if (prev != next) {
                        if (!ModNetworking.dispatchModifierSound(player, sw, next ? "SHOOT" : "SHOOT_STOP", next)) {
                            ModNetworking.dispatchModifierSound(player, sw, next ? "ENABLE" : "DISABLE", next);
                        }
                        if (next) ModNetworking.dispatchModifierSound(player, sw, "BEAM_AMBIENT", true);
                    }
                }
            }
            case "TELEKINESIS" -> {
                if (hero.hasEnabledModifier(player, Modifier.TELEKINESIS)) {
                    data.setBool("fiskheroes:telekinesis", pressed);
                }
            }
            case "GRAVITY_MANIPULATION" -> {
                ModifierEntry gm = hero.getEnabledModifier(player, Modifier.GRAVITY_MANIPULATION);
                if (gm != null) {
                    boolean isToggle = gm.getBoolean("isToggle", false);
                    boolean prev = data.getBool("fiskheroes:gravity_manip");
                    boolean next = isToggle ? (pressed ? !prev : prev) : pressed;
                    data.setBool("fiskheroes:gravity_manip", next);
                    if (prev != next) {
                        ModNetworking.dispatchModifierSound(player, gm, next ? "ENABLE" : "DISABLE", false);
                    }
                }
            }
            case "AIM" -> {
                // Authentic FiskHeroes: holding AIM raises arm; Right-Click fires!
                boolean prev = data.getBool("fiskheroes:aiming");
                data.setBool("fiskheroes:aiming", pressed);
                if (prev != pressed) {
                    ModNetworking.dispatchHeroSound(player, hero, pressed ? "AIM_START" : "AIM_STOP");
                    ModifierEntry fb = hero.getEnabledModifier(player, Modifier.FLAME_BLAST);
                    if (fb != null) {
                        ModNetworking.dispatchModifierSound(player, fb, pressed ? "SHOOT" : "SHOOT_STOP", pressed);
                    }
                }
            }
            case "UTILITY_BELT" -> {
                ModifierEntry eq = hero.getEnabledModifier(player, Modifier.EQUIPMENT);
                if (pressed && eq != null) {
                    List<HeroSpellEquipment.EquipmentEntry> items = HeroSpellEquipment.getEquipment(player, hero);
                    if (!items.isEmpty()) {
                        byte cur = data.getByte("fiskheroes:utility_belt_type");
                        byte next = cur < 0 ? 0 : (byte) -1;
                        data.setByte("fiskheroes:utility_belt_type", next);
                        ModNetworking.dispatchModifierSound(player, eq, next >= 0 ? "ENABLE" : "DISABLE", false);
                        String msg = next >= 0 ? "Equipped: " + items.get(next).type().defaultName + " (Right-Click to use, Scroll to switch)" : "Utility Belt holstered";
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
                ModifierEntry ws = hero.getEnabledModifier(player, Modifier.WEB_SWINGING);
                if (ws != null) {
                    boolean isToggle = ws.getBoolean("isToggle", true);
                    boolean prev = data.getBool("fiskheroes:web_swinging");
                    boolean next = isToggle ? (pressed ? !prev : prev) : pressed;
                    if (prev != next) {
                        data.setBool("fiskheroes:web_swinging", next);
                        ModNetworking.dispatchModifierSound(player, ws, next ? "ENABLE" : "DISABLE", false);
                        if (!next) {
                            EntityWebRope active = EntityWebRope.findActiveForPlayer(player);
                            if (active != null) {
                                active.disconnect(false);
                            }
                        }
                        if (isToggle) {
                            player.displayClientMessage(Component.literal("Web-Swinging: " + (next ? "ON (Right-Click to swing, Space to release)" : "OFF"))
                                    .withStyle(next ? ChatFormatting.AQUA : ChatFormatting.GRAY), true);
                        }
                    }
                }
            }
            case "GROUND_SMASH" -> {
                if (pressed) triggerGroundSmash(player, hero, data);
            }
            case "EARTHQUAKE" -> {
                if (pressed) triggerEarthquake(player, hero, data);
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
                        if (player.level().dimension() == ModDimensions.QUANTUM_REALM && cur >= 1.0F) {
                            dir = 1;
                            data.setFloat("fiskheroes:qr_timer", 1.0F);
                        }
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
                ModifierEntry smEntry = hero.getEnabledModifier(player, Modifier.SENTRY_MODE);
                if (pressed && smEntry != null) {
                    if (!Rule.ALLOW_SENTRYMODE.get(player, hero)) return;
                    // Authentic 5-tick suit open sequence (spawns Sentry at tick 5)
                    boolean nextOpen = !data.getBool("fiskheroes:suit_open");
                    data.setBool("fiskheroes:suit_open", nextOpen);
                    ModNetworking.dispatchModifierSound(player, smEntry, nextOpen ? "OPEN" : "CLOSE", false);
                }
            }
            case "SHIELD_THROW", "SHIELD_THROWING" -> {
                if (pressed && hero.hasEnabledModifier(player, Modifier.SHIELD_THROWING)) {
                    triggerShieldThrow(player, data);
                }
            }
            case "SHOOT_SPIKES" -> {
                if (pressed && hero.hasEnabledModifier(player, Modifier.SPIKE_BURST)) {
                    triggerSpikeBurst(player, hero, data);
                }
            }
            case "MINIATURIZE_SUIT" -> {
                if (pressed && player.getMainHandItem().isEmpty()) {
                    HeroIteration iter = HeroTracker.iter(player);
                    if (iter != null) {
                        ItemStack[] exactArmor = new ItemStack[4];
                        for (int i = 0; i < 4; i++) {
                            ItemStack worn = player.getItemBySlot(HeroTracker.ARMOR_SLOTS[i]);
                            if (!worn.isEmpty() && worn.getItem() instanceof ItemHeroArmor) {
                                exactArmor[i] = worn.copy();
                                player.setItemSlot(HeroTracker.ARMOR_SLOTS[i], ItemStack.EMPTY);
                            } else {
                                exactArmor[i] = ItemStack.EMPTY;
                            }
                        }
                        ItemStack mini = ItemMiniSuit.createForHero(iter, exactArmor, player.level());
                        player.setItemInHand(InteractionHand.MAIN_HAND, mini);
                        if (!ModNetworking.dispatchHeroSound(player, hero, "UNEQUIP")) {
                            player.level().playSound(null, player.blockPosition(), ModSounds.ABILITY_SIZE_CHANGE.get(), SoundSource.PLAYERS, 0.9F, 1.5F);
                        }
                        player.inventoryMenu.broadcastChanges();
                    }
                }
            }
            case "QUIVER_CYCLE" -> {
                if (pressed) {
                    ItemStack held = player.getMainHandItem();
                    int next = (data.getByte("fiskheroes:selected_arrow") + 1) % 5;
                    data.setByte("fiskheroes:selected_arrow", (byte) next);
                    if (held.getItem() instanceof ItemCompoundBow) {
                        if (player.getAbilities().instabuild) {
                            EntityTrickArrow.Mode mode = ItemCompoundBow.cycleMode(held);
                            player.displayClientMessage(Component.literal("Trick Arrow: " + mode.displayName).withStyle(ChatFormatting.GREEN), true);
                        } else {
                            // Survival fires from the selected quiver slot, so show the actual quiver arrow name!
                            int qSlot = data.getByte("fiskheroes:equipped_quiver_slot");
                            String arrowName = "Empty";
                            if (qSlot >= 0) {
                                ItemStack qStack = player.getInventory().getItem(qSlot);
                                if (qStack.getItem() instanceof ItemQuiver) {
                                    NonNullList<ItemStack> contents = ItemQuiver.loadContents(qStack);
                                    if (!contents.isEmpty()) {
                                        int idx = Math.floorMod(next, contents.size());
                                        ItemStack slotStack = contents.get(idx);
                                        if (!slotStack.isEmpty()) arrowName = slotStack.getHoverName().getString();
                                    }
                                }
                            }
                            player.displayClientMessage(Component.literal("Quiver Arrow: " + arrowName).withStyle(ChatFormatting.GREEN), true);
                        }
                    } else {
                        EntityTrickArrow.Mode mode = EntityTrickArrow.Mode.byOrdinal(next);
                        player.displayClientMessage(Component.literal("Trick Arrow: " + mode.displayName).withStyle(ChatFormatting.GREEN), true);
                    }
                    player.level().playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.5F, 1.2F);
                }
            }
            case "HORIZONTAL_BOW" -> data.setBool("fiskheroes:horizontal_bow", pressed);
            case "GUN_RELOAD" -> {
                if (pressed) {
                    handleGunReload(player, data);
                }
            }
            case "TENTACLES" -> {
                ModifierEntry tm = hero.getEnabledModifier(player, Modifier.TENTACLES);
                if (pressed && tm != null) {
                    boolean hasTentacles = data.getRaw("fiskheroes:tentacles") instanceof JSDataManager.JSTagList tl && !tl.isEmpty();
                    float extendTimer = data.getFloat("fiskheroes:tentacle_extend_timer");
                    if (!hasTentacles && extendTimer <= 0.01F) {
                        List<EntityTentacle> spawned = EntityTentacle.spawnForCaster(player.serverLevel(), player, tm);
                        JSDataManager.JSTagList idList = new JSDataManager.JSTagList();
                        for (EntityTentacle t : spawned) {
                            idList.appendTag(t.getId());
                        }
                        data.set("fiskheroes:tentacles", idList);
                        data.setBool("fiskheroes:tentacles_retracting", false);
                        ModNetworking.dispatchModifierSound(player, tm, "ENABLE", false);
                        ModNetworking.syncToTracking(player);
                    } else if (hasTentacles && !data.getBool("fiskheroes:tentacles_retracting") && extendTimer >= 0.99F) {
                        data.setBool("fiskheroes:tentacles_retracting", true);
                        data.setBool("fiskheroes:tentacle_lift", false);
                        for (EntityTentacle t : getOwnedTentacles(player, data)) {
                            if (t.getHookedEntity() != null) t.hook(null);
                        }
                        data.setInt("fiskheroes:grab_id", -1);
                        ModNetworking.dispatchModifierSound(player, tm, "DISABLE", false);
                        ModNetworking.syncToTracking(player);
                    }
                }
            }
            case "TENTACLE_JAB" -> {
                if (pressed && hero.hasEnabledModifier(player, Modifier.TENTACLES)) {
                    triggerTentacleJab(player, hero, data);
                }
            }
            case "TENTACLE_GRAB" -> {
                if (pressed && hero.hasEnabledModifier(player, Modifier.TENTACLES)) {
                    triggerTentacleGrab(player, hero, data);
                }
            }
            case "TENTACLE_STRIKE" -> {
                if (hero.hasEnabledModifier(player, Modifier.TENTACLES)) {
                    if (pressed) {
                        triggerTentacleStrike(player, hero, data);
                    } else {
                        for (EntityTentacle t : getOwnedTentacles(player, data)) {
                            if (t.isStriking()) {
                                t.finishStrike();
                            }
                        }
                    }
                }
            }
            case "SHAPE_SHIFT" -> {
                if (pressed && hero.hasEnabledModifier(player, Modifier.SHAPE_SHIFTING)) {
                    triggerShapeShift(player, data);
                }
            }
            case "SHAPE_SHIFT_RESET" -> {
                if (pressed && hero.hasEnabledModifier(player, Modifier.SHAPE_SHIFTING) && !data.getString("fiskheroes:disguise").isEmpty()) {
                    data.set("fiskheroes:shape_shifting_from", data.getString("fiskheroes:disguise"));
                    data.set("fiskheroes:shape_shifting_to", "");
                    data.setBool("fiskheroes:shape_shifting", true);
                    data.setFloat("fiskheroes:shape_shift_timer", 0.0F);
                    player.displayClientMessage(Component.literal("Resetting disguise...").withStyle(ChatFormatting.AQUA), true);
                }
            }
            default -> {
                // Intentionally ignore custom/display-only external HeroPack keybinds instead of misfiring ranged attacks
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
        data.setFloat("fiskheroes:spellcast_timer", 1.0F);
        DamageProfile spellProfile = entry.damageProfile() != null ? entry.damageProfile() : new DamageProfile(Math.max(2.0F, entry.damage()));

        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        ModifierEntry spellMod = hero.getEnabledModifier(player, Modifier.SPELLCASTING);
        if (spellMod != null) {
            ModNetworking.dispatchModifierSound(player, spellMod, "CAST", false);
        }

        switch (type) {
            case EARTH_SWALLOWING -> {
                float range = 48.0F;
                float radius = 6.0F;
                JsonObject spObj = getSpellJsonObj(spellMod, "earth_swallowing");
                if (spObj != null) {
                    if (spObj.has("range")) range = Math.max(4.0F, spObj.get("range").getAsFloat());
                    if (spObj.has("radius")) radius = Math.max(1.5F, spObj.get("radius").getAsFloat());
                }
                Vec3 target = eye.add(look.scale(Math.min(range, 16.0F)));
                BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                if (hit.getType() != HitResult.Type.MISS) target = hit.getLocation();
                AABB area = AABB.ofSize(target, radius * 2.0, 6.0, radius * 2.0);
                List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, area, t -> t != player && t.isAlive() && !(t instanceof EntitySpellDuplicate d && d.isOwner(player)));
                if (victims.isEmpty()) {
                    // Refund cooldown when no target exists (1.7.10 canTrigger)
                    data.setCooldown(cdKey, 0);
                    if (spellMod != null) {
                        ModNetworking.dispatchModifierSound(player, spellMod, "CAST_FAIL", false);
                    }
                    return;
                }
                for (LivingEntity victim : victims) {
                    EntityEarthCrack crack = new EntityEarthCrack(level, player, victim, spellProfile);
                    level.addFreshEntity(crack);
                }
                level.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, target.x, target.y + 0.3, target.z, 35, radius * 0.4, 0.5, radius * 0.4, 0.04);
                level.playSound(null, BlockPos.containing(target), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.0F, 0.5F);
            }
            case ATMOSPHERIC -> {
                float pushPower = 1.6F;
                JsonObject spObj = getSpellJsonObj(spellMod, "atmospheric");
                if (spObj != null && spObj.has("pushPower")) {
                    pushPower = Math.max(0.2F, spObj.get("pushPower").getAsFloat());
                }
                double range = 34.0;
                Vec3 end = eye.add(look.scale(range));
                level.sendParticles(ParticleTypes.CLOUD, eye.x + look.x * 2.0, eye.y + look.y * 2.0, eye.z + look.z * 2.0, 35, 1.6, 1.0, 1.6, 0.15);
                AABB coneBox = player.getBoundingBox().expandTowards(look.scale(range)).inflate(4.0);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, coneBox, t -> t != player && t.isAlive())) {
                    Vec3 diff = e.getEyePosition().subtract(eye);
                    double dist = diff.length();
                    if (dist <= range && dist > 1e-4 && diff.scale(1.0 / dist).dot(look) > 0.72) {
                        double scale = Math.max(0.25, 1.0 - dist / (range * 1.2));
                        Vec3 push = diff.normalize().scale(pushPower * scale * 1.6).add(0.0, 0.45 * scale, 0.0);
                        e.setDeltaMovement(e.getDeltaMovement().add(push));
                        spellProfile.apply(e, player, player.damageSources().magic(), 1.0F);
                        e.hurtMarked = true;
                    }
                }
                level.playSound(null, player.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 1.0F, 1.2F);
            }
            case DUPLICATION -> {
                int cloneCount = 5;
                JsonObject dupObj = getSpellJsonObj(spellMod, "duplication");
                if (dupObj != null && dupObj.has("quantity") && dupObj.get("quantity").isJsonPrimitive()) {
                    cloneCount = Mth.clamp(dupObj.get("quantity").getAsInt(), 1, 12);
                }
                LivingEntity orbitTarget = null;
                double bestD = 32.0 * 32.0;
                for (LivingEntity cand : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().expandTowards(look.scale(32.0)).inflate(2.5),
                        t -> t != player && t.isAlive() && !(t instanceof EntitySpellDuplicate d && d.isOwner(player)))) {
                    var h = cand.getBoundingBox().inflate(1.0).clip(eye, eye.add(look.scale(32.0)));
                    if (h.isPresent()) {
                        double d = h.get().distanceToSqr(eye);
                        if (d < bestD) { bestD = d; orbitTarget = cand; }
                    }
                }
                level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 50, 2.0, 1.5, 2.0, 0.2);
                for (int i = 0; i < cloneCount; i++) {
                    float rotOff = (360.0F / (cloneCount + 1)) * (i + 1);
                    EntitySpellDuplicate clone = new EntitySpellDuplicate(level, player, orbitTarget, rotOff);
                    double ang = (player.getYRot() + rotOff) * (Math.PI / 180.0);
                    double cx = orbitTarget != null ? orbitTarget.getX() : player.getX();
                    double cz = orbitTarget != null ? orbitTarget.getZ() : player.getZ();
                    double r = orbitTarget != null ? Math.max(3.0, Math.min(8.0, player.distanceTo(orbitTarget))) : 2.2;
                    clone.moveTo(cx - Math.sin(ang) * r, orbitTarget != null ? orbitTarget.getY() : player.getY(), cz + Math.cos(ang) * r, player.getYRot(), player.getXRot());
                    level.addFreshEntity(clone);
                }
                level.playSound(null, player.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1.0F, 1.0F);
            }
            case WHIP -> {
                int burnFreq = 10;
                JsonObject spObj = getSpellJsonObj(spellMod, "whip");
                if (spObj != null && spObj.has("burnFrequency")) {
                    burnFreq = Math.max(2, spObj.get("burnFrequency").getAsInt());
                }
                EntitySpellWhip whip = new EntitySpellWhip(level, player, spellProfile, spellProfile, burnFreq);
                whip.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                whip.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 2.8F, 0.0F);
                level.addFreshEntity(whip);
                level.playSound(null, player.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.9F, 1.35F);
            }
            case BLINDNESS -> {
                float range = 48.0F;
                int duration = 400;
                JsonObject spObj = getSpellJsonObj(spellMod, "blindness");
                if (spObj != null) {
                    if (spObj.has("range")) range = Math.max(4.0F, spObj.get("range").getAsFloat());
                    if (spObj.has("duration")) duration = Math.max(20, spObj.get("duration").getAsInt());
                }
                LivingEntity target = null;
                double bestD = range * range;
                Vec3 end = eye.add(look.scale(range));
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().expandTowards(look.scale(range)).inflate(2.0), t -> t != player && t.isAlive())) {
                    var h = e.getBoundingBox().inflate(0.9).clip(eye, end);
                    if (h.isPresent()) {
                        double d = h.get().distanceToSqr(eye);
                        if (d < bestD) { bestD = d; target = e; }
                    }
                }
                if (target != null) {
                    target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, duration, 0));
                    target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, duration, 0));
                    level.sendParticles(ParticleTypes.LARGE_SMOKE, target.getX(), target.getY() + 1.0, target.getZ(), 30, 0.8, 1.0, 0.8, 0.03);
                } else {
                    data.setCooldown(cdKey, 0);
                    if (spellMod != null) {
                        ModNetworking.dispatchModifierSound(player, spellMod, "CAST_FAIL", false);
                    }
                    return;
                }
                level.playSound(null, player.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 0.8F, 1.6F);
            }
            case DRONES -> {
                int count = 4;
                JsonObject spObj = getSpellJsonObj(spellMod, "drones");
                if (spObj != null && spObj.has("quantity")) {
                    count = Mth.clamp(spObj.get("quantity").getAsInt(), 1, 8);
                }
                LivingEntity target = null;
                double bestD = 48.0 * 48.0;
                Vec3 end = eye.add(look.scale(48.0));
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().expandTowards(look.scale(48.0)).inflate(2.5), t -> t != player && t.isAlive())) {
                    var h = e.getBoundingBox().inflate(1.0).clip(eye, end);
                    if (h.isPresent()) {
                        double d = h.get().distanceToSqr(eye);
                        if (d < bestD) { bestD = d; target = e; }
                    }
                }
                for (int i = 0; i < count; i++) {
                    double ang = (Math.PI * 2.0 * i) / count;
                    EntityIllusionDrone drone = new EntityIllusionDrone(level, player, target, spellProfile);
                    drone.moveTo(player.getX() + Math.cos(ang) * 2.2, player.getEyeY() + 1.2, player.getZ() + Math.sin(ang) * 2.2, player.getYRot(), player.getXRot());
                    level.addFreshEntity(drone);
                }
                level.playSound(null, player.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.0F, 1.15F);
            }
        }
        // Dual-cast spell echo on active SpellDuplicates
        for (EntitySpellDuplicate clone : level.getEntitiesOfClass(EntitySpellDuplicate.class, player.getBoundingBox().inflate(48.0), d -> d.isOwner(player) && d.isAlive())) {
            clone.castSpellEcho(null, type.name(), spellProfile, 0xFF8800);
        }
    }

    private static JsonObject getSpellJsonObj(ModifierEntry spellMod, String name) {
        if (spellMod == null) return null;
        JsonObject spellsObj = spellMod.getObject("spells");
        if (spellsObj == null) return null;
        String ns = "fiskheroes:" + name;
        if (spellsObj.has(ns) && spellsObj.get(ns).isJsonObject()) return spellsObj.getAsJsonObject(ns);
        if (spellsObj.has(name) && spellsObj.get(name).isJsonObject()) return spellsObj.getAsJsonObject(name);
        return null;
    }

    private static void triggerUtilityBeltGadget(ServerPlayer player, ModifierEntry eq, HeroEntityData data) {
        Hero hero = HeroTracker.get(player);
        List<HeroSpellEquipment.EquipmentEntry> items = HeroSpellEquipment.getEquipment(player, hero);
        int idx = data.getByte("fiskheroes:utility_belt_type");
        if (idx < 0 || idx >= items.size()) return;
        HeroSpellEquipment.EquipmentEntry entry = items.get(idx);
        HeroSpellEquipment.EquipmentType type = entry.type();
        String cdKey = "gadget_" + type.ordinalIdx;
        if (data.getCooldown(cdKey) > 0) return;

        int maxUses = Math.max(1, entry.maxUses());
        int maxCd = Math.max(12, entry.maxCooldown());
        int perUseCd = Math.max(10, Math.min(maxCd, maxCd / maxUses));
        String usesKey = "fiskheroes_gadget_uses_" + type.ordinalIdx;
        int used = player.getPersistentData().getInt(usesKey) + 1;
        if (used >= maxUses) {
            player.getPersistentData().remove(usesKey);
            data.setCooldown(cdKey, maxCd);
        } else {
            player.getPersistentData().putInt(usesKey, used);
            data.setCooldown(cdKey, perUseCd);
        }
        ModNetworking.dispatchModifierSound(player, eq, "USE", false);

        ServerLevel level = player.serverLevel();
        switch (type) {
            case SMOKE_PELLET -> {
                EntitySmokePellet pellet = new EntitySmokePellet(level, player);
                pellet.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, pellet.getVelocityFactor(), 0.35F);
                level.addFreshEntity(pellet);
                level.playSound(null, player.blockPosition(), ModSounds.ENTITY_SMOKEBOMB_FIZZ.get(), SoundSource.PLAYERS, 0.85F, 1.2F);
            }
            case FREEZE_GRENADE -> {
                DamageProfile dp = entry.damageProfile() != null ? entry.damageProfile() : new DamageProfile(4.0F);
                EntityFreezeGrenade fg = new EntityFreezeGrenade(level, player, dp);
                fg.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, fg.getVelocityFactor(), 0.35F);
                level.addFreshEntity(fg);
                level.playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85F, 1.4F);
            }
            case GRENADE -> {
                EntityGrenade g = new EntityGrenade(level, player);
                g.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.3F, 0.3F);
                level.addFreshEntity(g);
                level.playSound(null, player.blockPosition(), SoundEvents.TNT_PRIMED, SoundSource.PLAYERS, 0.9F, 1.2F);
            }
            case STICKY_WEB, IMPACT_WEB, RAPID_WEBS, RICOCHET_WEB -> {
                EntityWebProjectile.WebType wt = switch (type) {
                    case STICKY_WEB -> EntityWebProjectile.WebType.STICKY;
                    case IMPACT_WEB -> EntityWebProjectile.WebType.IMPACT;
                    case RAPID_WEBS -> EntityWebProjectile.WebType.RAPID;
                    default -> EntityWebProjectile.WebType.RICOCHET;
                };
                int shots = wt == EntityWebProjectile.WebType.RAPID ? 3 : 1;
                float dmg = wt == EntityWebProjectile.WebType.IMPACT ? 6.0F : 3.5F;
                DamageProfile dp = entry.damageProfile() != null ? entry.damageProfile() : new DamageProfile(dmg);
                int dissolve = entry.dissolveTime() > 0 ? entry.dissolveTime() : 100;
                for (int i = 0; i < shots; i++) {
                    EntityWebProjectile web = new EntityWebProjectile(level, player, wt, dp, i % 2, dissolve);
                    web.shootFromRotation(player, player.getXRot(), player.getYRot() + (i - (shots - 1) * 0.5F) * 4.5F, 0.0F, web.getVelocityFactor(), web.getStrayFactor());
                    level.addFreshEntity(web);
                }
                data.setFloat(player.tickCount % 2 == 0 ? "fiskheroes:web_aim_right_timer" : "fiskheroes:web_aim_left_timer", 1.0F);
                data.set("fiskheroes:ticks_since_webshoot", (short) 0);
                level.playSound(null, player.blockPosition(), ModSounds.ABILITY_WEB_SHOOT.get(), SoundSource.PLAYERS, 0.9F, 1.45F);
            }
            case THROWING_STAR -> {
                DamageProfile dp = entry.damageProfile() != null ? entry.damageProfile() : new DamageProfile(5.0F);
                EntityThrowingStar star = new EntityThrowingStar(level, player, dp);
                star.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, star.getVelocityFactor(), 0.35F);
                level.addFreshEntity(star);
                level.playSound(null, player.blockPosition(), ModSounds.ITEM_BOW_SHOOT.get(), SoundSource.PLAYERS, 0.85F, 1.5F);
            }
            default -> {
                DamageProfile dp = entry.damageProfile() != null ? entry.damageProfile() : new DamageProfile(7.0F);
                EntityBatarang bat = new EntityBatarang(level, player, dp);
                bat.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, bat.getVelocityFactor(), 0.35F);
                level.addFreshEntity(bat);
                level.playSound(null, player.blockPosition(), ModSounds.ITEM_BOW_SHOOT.get(), SoundSource.PLAYERS, 0.9F, 1.2F);
            }
        }
    }

    private static void triggerSpeedVortex(ServerPlayer player, HeroEntityData data) {
        if (data.getCooldown("speed_vortex") > 0) return;
        data.setCooldown("speed_vortex", 30);
        ServerLevel level = player.serverLevel();
        double radius = 6.0;
        AABB area = player.getBoundingBox().inflate(radius);
        for (int i = 0; i < 24; i++) {
            double ang = (Math.PI * 2.0 * i) / 24.0;
            double px = player.getX() + Math.cos(ang) * 2.2;
            double pz = player.getZ() + Math.sin(ang) * 2.2;
            level.sendParticles(ParticleTypes.CLOUD, px, player.getY() + 0.8, pz, 2, 0.25, 0.35, 0.25, 0.12);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, px, player.getY() + 1.0, pz, 1, 0.15, 0.3, 0.15, 0.08);
        }
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, e -> e != player && e.isAlive())) {
            // Skip teammates, own pets, and villagers to prevent friendly fire
            if (player.isAlliedTo(target)) continue;
            if (target instanceof TamableAnimal pet && pet.isOwnedBy(player)) continue;
            if (target instanceof Villager) continue;
            if (target instanceof Player tp && !player.canHarmPlayer(tp)) continue;
            Vec3 diff = target.position().subtract(player.position());
            Vec3 dir = diff.lengthSqr() > 1e-6 ? diff.normalize() : player.getLookAngle();
            target.push(dir.x * 1.4, 0.4, dir.z * 1.4);
            target.hurtMarked = true;
        }
        for (Projectile proj : level.getEntitiesOfClass(Projectile.class, area, Projectile::isAlive)) {
            if (proj.getOwner() == player) continue;
            Vec3 vm = proj.getDeltaMovement();
            proj.setDeltaMovement(-vm.x * 1.1, Math.max(0.05, vm.y * -0.5), -vm.z * 1.1);
            proj.hurtMarked = true;
        }
        level.playSound(null, player.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 0.9F, 1.5F);
    }

    private static void handleGunReload(ServerPlayer player, HeroEntityData data) {
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        Hero hero = HeroTracker.get(player);

        boolean reloadedAny = false;
        ItemStack[] hands = {main, off};
        for (ItemStack held : hands) {
            if (held.isEmpty()) continue;
            if (held.getItem() instanceof ItemFiskTagWeapon) {
                if (player.getCooldowns().isOnCooldown(held.getItem())) continue;
                FiskTagWeaponRegistry.WeaponDef def = ItemFiskTagWeapon.getWeaponDef(held);
                boolean isDualPose = def != null && ("DUAL".equalsIgnoreCase(def.holdingPose()) || "DOUBLE".equalsIgnoreCase(def.holdingPose()));
                if (def != null && (def.hasProjectiles() || isDualPose)) {
                    int maxAmmo = Math.max(1, def.maxAmmo());
                    ItemFiskTagWeapon.setAmmo(held, maxAmmo);
                    data.setFloat("fiskheroes:reload_timer", 0.05F);
                    player.getCooldowns().addCooldown(held.getItem(), Math.max(6, def.reloadTicks()));
                    if (!ModNetworking.dispatchHeroSound(player, hero, "RELOAD")) {
                        player.level().playSound(null, player.blockPosition(), ModSounds.ITEM_GUN_RELOAD.get(), SoundSource.PLAYERS, 0.9F, 1.0F);
                    }
                    player.displayClientMessage(Component.literal("Reloaded (" + maxAmmo + "/" + maxAmmo + ")")
                            .withStyle(ChatFormatting.GREEN), true);
                    reloadedAny = true;
                    break;
                }
            } else if (held.getItem() instanceof ItemFirearm && held == main) {
                if (player.getCooldowns().isOnCooldown(held.getItem())) return;
                if (ItemFirearm.reload(player, held)) {
                    data.setFloat("fiskheroes:reload_timer", 0.05F);
                    int reloadCd = held.is(ModItems.BERETTA_93R.get())
                            ? Rule.TICKS_RELOAD_BERETTA93R.get(player, hero)
                            : Rule.TICKS_RELOAD_DESERT_EAGLE.get(player, hero);
                    player.getCooldowns().addCooldown(held.getItem(), Math.max(6, reloadCd));
                    boolean dual = ItemFirearm.isDual(held);
                    if (!ModNetworking.dispatchHeroSound(player, hero, "RELOAD")) {
                        player.level().playSound(null, player.blockPosition(), ModSounds.ITEM_GUN_RELOAD.get(),
                                SoundSource.PLAYERS, 0.9F, dual ? 0.9F : 1.0F);
                    }
                    player.displayClientMessage(Component.literal("Reloaded (" + ItemFirearm.getAmmo(held) + ")").withStyle(ChatFormatting.GREEN), true);
                } else {
                    player.level().playSound(null, player.blockPosition(), ModSounds.ITEM_GUN_CLICK.get(), SoundSource.PLAYERS, 0.8F, 1.0F);
                    player.displayClientMessage(Component.literal("No bullets in inventory or Ammo Bag!")
                            .withStyle(ChatFormatting.RED), true);
                }
                reloadedAny = true;
                break;
            }
        }
        if (!reloadedAny && main.isEmpty() && off.isEmpty()) {
            return;
        }
    }

    private static boolean hasFirearmAmmo(Player player) {
        if (ItemAmmoBag.countTotalBullets(player) > 0) {
            return true;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).is(ModItems.BULLET.get())) {
                return true;
            }
        }
        return false;
    }

    public static int getAugmentTrackLevel(LivingEntity entity, int track) {
        if (entity == null || track < 0 || track >= 6) return 0;
        int total = 0;
        for (EquipmentSlot slot : HeroTracker.ARMOR_SLOTS) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!stack.isEmpty() && stack.getItem() instanceof ItemHeroArmor) {
                CustomData cd = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
                CompoundTag tag = cd.copyTag();
                if (tag.contains("AugmentSlots", Tag.TAG_INT_ARRAY)) {
                    int[] arr = tag.getIntArray("AugmentSlots");
                    if (track < arr.length && arr[track] > 0) {
                        total += arr[track];
                    }
                }
            }
        }
        return total;
    }

    private static void triggerShadowDome(ServerPlayer player, HeroEntityData data) {
        ServerLevel level = player.serverLevel();
        // Early dissolve if player re-presses SHADOWDOME while their dome is active
        int existingId = data.getInt("fiskheroes:lightsout_id");
        if (existingId >= 0 && level.getEntity(existingId) instanceof EntityShadowDome existing && existing.isAlive() && !existing.isDissolving()) {
            existing.setDissolving(true);
            data.setBool("fiskheroes:lightsout", false);
            Hero h = HeroTracker.get(player);
            ModifierEntry sd = h != null ? h.getEnabledModifier(player, Modifier.SHADOWDOME) : null;
            if (sd != null) {
                ModNetworking.dispatchModifierSound(player, sd, "DISSOLVE", false);
            }
            return;
        }
        if (data.getCooldown("shadowdome") > 0) return;
        Hero hero = HeroTracker.get(player);
        ModifierEntry sdMod = hero != null ? hero.getEnabledModifier(player, Modifier.SHADOWDOME) : null;
        float radius = sdMod != null ? Math.max(2.0F, sdMod.getFloat("radius", EntityShadowDome.DEFAULT_RADIUS)) : EntityShadowDome.DEFAULT_RADIUS;
        int duration = sdMod != null ? Math.max(20, sdMod.getInt("duration", EntityShadowDome.MAX_LIFE_TICKS)) : EntityShadowDome.MAX_LIFE_TICKS;
        int color = EntityShadowDome.DEFAULT_COLOR;
        if (sdMod != null && sdMod.has("color")) {
            color = sdMod.getInt("color", color);
        }
        data.setCooldown("shadowdome", Math.max(20, sdMod != null ? sdMod.getInt("cooldownTime", 60) : 60));
        EntityShadowDome dome = new EntityShadowDome(level, player.getX(), player.getY(), player.getZ(), player, radius, color);
        dome.setLifeTicks(duration);
        dome.getPersistentData().putFloat("Radius", radius);
        dome.getPersistentData().putInt("Duration", duration);
        level.addFreshEntity(dome);
        data.setBool("fiskheroes:lightsout", true);
        data.setInt("fiskheroes:lightsout_id", dome.getId());
        data.setFloat("fiskheroes:lightsout_timer", 1.0F);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 1.0, player.getZ(), 60, radius * 0.45, 2.0, radius * 0.45, 0.03);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius), t -> t != player)) {
            e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, Math.min(duration, 140), 0));
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, Math.min(duration, 100), 1));
        }
        boolean playedDome = sdMod != null && (ModNetworking.dispatchModifierSound(player, sdMod, "CAST", false)
                | ModNetworking.dispatchModifierSound(player, sdMod, "FORM", false));
        if (!playedDome) {
            level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_STARE, SoundSource.PLAYERS, 0.8F, 0.6F);
        }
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
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        ItemStack sourceStack;
        InteractionHand usedHand;
        if (main.is(ModItems.CAPTAIN_AMERICAS_SHIELD.get())) {
            sourceStack = main;
            usedHand = InteractionHand.MAIN_HAND;
        } else if (off.is(ModItems.CAPTAIN_AMERICAS_SHIELD.get())) {
            sourceStack = off;
            usedHand = InteractionHand.OFF_HAND;
        } else {
            // Never synthesize a free shield out of thin air (anti-dupe fix)
            return;
        }
        if (sourceStack.isDamageableItem() && sourceStack.getMaxDamage() > 0
                && sourceStack.getDamageValue() >= sourceStack.getMaxDamage() - 1) {
            return;
        }

        Hero hero = HeroTracker.get(player);
        ModifierEntry stMod = hero != null ? hero.getEnabledModifier(player, Modifier.SHIELD_THROWING) : null;
        data.setCooldown("shield_throw", Math.max(1, stMod != null ? stMod.getInt("cooldownTime", 40) : 40));
        ServerLevel level = player.serverLevel();
        ItemStack toThrow = sourceStack.copy();
        boolean creative = player.getAbilities().instabuild;
        if (!creative) {
            player.setItemInHand(usedHand, ItemStack.EMPTY);
        }

        EntityThrownShield shield = new EntityThrownShield(level, player, toThrow);
        if (creative) {
            shield.getPersistentData().putBoolean("CreativeThrown", true);
        }
        shield.setPos(player.getX(), player.getEyeY() - 0.15, player.getZ());
        shield.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 2.0F, 0.4F);
        level.addFreshEntity(shield);
        if (stMod == null || !ModNetworking.dispatchModifierSound(player, stMod, "THROW", false)) {
            level.playSound(null, player.blockPosition(), ModSounds.ITEM_SHIELD_THROW.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        }
    }

    private static boolean triggerAimedAttack(ServerPlayer player, Hero hero, HeroEntityData data) {
        ModifierEntry entry = firstEnabled(player, hero,
                Modifier.REPULSOR_BLAST, Modifier.ENERGY_BLAST, Modifier.ENERGY_BOLT,
                Modifier.CACTUS_RECRUITMENT);
        if (entry == null) return false;
        if (data.getCooldown("ranged_attack") > 0) return true;

        int cooldown = Math.max(5, entry.getInt("cooldownTime", entry.modifier == Modifier.REPULSOR_BLAST ? 30 : 15));
        data.setCooldown("ranged_attack", cooldown);

        if (entry.modifier == Modifier.CACTUS_RECRUITMENT) {
            triggerCactusRecruitment(player, entry);
            return true;
        }

        ServerLevel level = player.serverLevel();
        DamageProfile profile = entry.getDamageProfile(10.0F);
        float masteryMult = 1.0F + 0.08F * getAugmentTrackLevel(player, 5);
        DamageProfile scaled = new DamageProfile(Math.max(1.0F, profile.getDamage()) * masteryMult);
        profile.getTypes().forEach(scaled::putType);
        profile.getProperties().forEach(scaled::putProperty);
        profile.getEffects().forEach(eff -> scaled.addEffect(eff.id(), eff.duration(), eff.amplifier()));
        // ENERGY_BLAST is non-explosive in 1.7.10! Only ENERGY_BOLT explodes if explicitly flagged.
        boolean explosive = entry.modifier == Modifier.ENERGY_BOLT && entry.getBoolean("isExplosive", false);
        int color = entry.modifier == Modifier.REPULSOR_BLAST ? 0xFFC462 : 0x55DDFF;
        float spread = entry.getFloat("spread", 0.35F);
        EntityEnergyBolt bolt = new EntityEnergyBolt(level, player, scaled, color, explosive);
        bolt.setPos(player.getX(), player.getEyeY() - 0.12, player.getZ());
        bolt.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 2.9F, spread);
        level.addFreshEntity(bolt);
        if (!ModNetworking.dispatchModifierSound(player, entry, "SHOOT", false)) {
            level.playSound(null, player.blockPosition(), ModSounds.ABILITY_REPULSOR.get(), SoundSource.PLAYERS, 0.9F, entry.modifier == Modifier.REPULSOR_BLAST ? 1.25F : 1.45F);
        }
        return true;
    }

    private static boolean triggerNonAimedPower(ServerPlayer player, Hero hero, HeroEntityData data) {
        // 1. ENERGY_MANIPULATION discharge when energy_charge >= 1.0F && canDischargeEnergy
        ModifierEntry emMod = hero.getEnabledModifier(player, Modifier.ENERGY_MANIPULATION);
        if (emMod != null && data.getFloat("fiskheroes:energy_charge") >= 1.0F
                && hero.getFuncBoolean(player, "canDischargeEnergy", true)) {
            triggerEnergyDischarge(player, emMod, data);
            return true;
        }
        // 2. ICICLES (when !cryo_charging)
        ModifierEntry icMod = hero.getEnabledModifier(player, Modifier.ICICLES);
        if (icMod != null && !data.getBool("fiskheroes:cryo_charging")) {
            if (data.getCooldown("ranged_attack") <= 0) {
                triggerIcicles(player, icMod, data);
            }
            return true;
        }
        // 3. FIREBALL
        ModifierEntry fbMod = hero.getEnabledModifier(player, Modifier.FIREBALL);
        if (fbMod != null) {
            if (data.getCooldown("ranged_attack") <= 0) {
                triggerFireball(player, fbMod, data);
            }
            return true;
        }
        // 4. CRYOBALL
        ModifierEntry cbMod = hero.getEnabledModifier(player, Modifier.CRYOBALL);
        if (cbMod != null) {
            if (data.getCooldown("ranged_attack") <= 0) {
                triggerCryoball(player, cbMod, data);
            }
            return true;
        }
        // 5. LIGHTNING_CAST (chain lightning)
        if (hero.hasEnabledModifier(player, Modifier.LIGHTNING_CAST)) {
            triggerLightningCast(player, hero, data);
            return true;
        }
        // 6. SPIKE_BURST (11-spike shotgun burst)
        if (hero.hasEnabledModifier(player, Modifier.SPIKE_BURST)) {
            triggerSpikeBurst(player, hero, data);
            return true;
        }
        return false;
    }

    private static void triggerEnergyDischarge(ServerPlayer player, ModifierEntry entry, HeroEntityData data) {
        ServerLevel level = player.serverLevel();
        double range = Math.max(1.0, entry.getFloat("range", 48.0F));
        Vec3 start = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = start.add(look.scale(range));
        BlockHitResult bhr = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 hitPos = bhr.getType() != HitResult.Type.MISS ? bhr.getLocation() : end;

        LivingEntity bestTarget = null;
        double bestDist = start.distanceToSqr(hitPos);
        AABB search = player.getBoundingBox().expandTowards(hitPos.subtract(start)).inflate(1.2);
        for (LivingEntity cand : level.getEntitiesOfClass(LivingEntity.class, search, e -> e != player && e.isAlive())) {
            var hit = cand.getBoundingBox().inflate(0.55).clip(start, hitPos);
            if (hit.isPresent()) {
                double d = start.distanceToSqr(hit.get());
                if (d < bestDist) {
                    bestDist = d;
                    bestTarget = cand;
                    hitPos = hit.get();
                }
            }
        }

        DamageProfile profile = entry.getDamageProfile(12.0F);
        float masteryMult = 1.0F + 0.08F * getAugmentTrackLevel(player, 5);
        if (bestTarget != null) {
            profile.apply(bestTarget, player, player.damageSources().indirectMagic(player, player), 1.0F * masteryMult);
        }
        double dist = start.distanceTo(hitPos);
        for (double d = 0.8; d <= dist; d += 0.9) {
            Vec3 p = start.add(look.scale(d));
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 2, 0.08, 0.08, 0.08, 0.04);
        }
        level.sendParticles(ParticleTypes.FLASH, hitPos.x, hitPos.y, hitPos.z, 1, 0, 0, 0, 0);
        data.setFloat("fiskheroes:energy_charge", 0.0F);
        if (!ModNetworking.dispatchModifierSound(player, entry, "SHOOT", false)) {
            level.playSound(null, player.blockPosition(), ModSounds.ABILITY_REPULSOR.get(), SoundSource.PLAYERS, 1.0F, 1.35F);
        }
    }

    private static void triggerIcicles(ServerPlayer player, ModifierEntry entry, HeroEntityData data) {
        data.setCooldown("ranged_attack", Math.max(5, entry.getInt("cooldownTime", 5)));
        ServerLevel level = player.serverLevel();
        DamageProfile profile = entry.getDamageProfile(4.0F);
        float masteryMult = 1.0F + 0.08F * getAugmentTrackLevel(player, 5);
        float dmg = Math.max(1.0F, profile.getDamage()) * masteryMult;
        int qty = Math.max(1, entry.getInt("quantity", 5));
        float cryoCharge = Mth.clamp(data.getFloat("fiskheroes:cryo_charge"), 0.0F, 1.0F);
        int count = 1 + (int) (cryoCharge * qty);
        float spread = Math.max(0.0F, entry.getFloat("spread", 0.5F));
        data.setFloat("fiskheroes:cryo_charge", 0.0F);

        for (int i = 0; i < count; i++) {
            float yawOff = count == 1 ? 0.0F : (i - (count - 1) * 0.5F) * Math.max(2.0F, spread * 6.0F);
            float pitchOff = count == 1 ? 0.0F : (player.getRandom().nextFloat() - 0.5F) * spread * 5.0F;
            EntityIcicle icicle = new EntityIcicle(level, player, new DamageProfile(dmg));
            icicle.setPos(player.getX(), player.getEyeY() - 0.12, player.getZ());
            icicle.shootFromRotation(player, player.getXRot() + pitchOff, player.getYRot() + yawOff, 0.0F, 2.8F, Math.max(0.2F, spread * 2.0F));
            level.addFreshEntity(icicle);
        }
        if (!ModNetworking.dispatchModifierSound(player, entry, "SHOOT", false)) {
            level.playSound(null, player.blockPosition(), ModSounds.ENTITY_ICICLE_IMPACT.get(), SoundSource.PLAYERS, 0.85F, 1.2F);
        }
    }

    private static void triggerFireball(ServerPlayer player, ModifierEntry entry, HeroEntityData data) {
        data.setCooldown("ranged_attack", Math.max(5, entry.getInt("cooldownTime", 5)));
        ServerLevel level = player.serverLevel();
        DamageProfile profile = entry.getDamageProfile(6.0F);
        float masteryMult = 1.0F + 0.08F * getAugmentTrackLevel(player, 5);
        float dmg = Math.max(1.0F, profile.getDamage()) * masteryMult;
        float radius = entry.getFloat("radius", 2.5F);
        EntityFireBlast fire = new EntityFireBlast(level, player, dmg, radius);
        fire.setPos(player.getX(), player.getEyeY() - 0.12, player.getZ());
        fire.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 2.3F, 0.5F);
        level.addFreshEntity(fire);
        if (!ModNetworking.dispatchModifierSound(player, entry, "SHOOT", false)) {
            level.playSound(null, player.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.9F, 1.0F);
        }
    }

    private static void triggerCryoball(ServerPlayer player, ModifierEntry entry, HeroEntityData data) {
        data.setCooldown("ranged_attack", Math.max(5, entry.getInt("cooldownTime", 20)));
        ServerLevel level = player.serverLevel();
        DamageProfile profile = entry.getDamageProfile(9.0F);
        float masteryMult = 1.0F + 0.08F * getAugmentTrackLevel(player, 5);
        float dmg = Math.max(1.0F, profile.getDamage()) * masteryMult;
        EntityColdBall cold = new EntityColdBall(level, player, dmg);
        cold.setPos(player.getX(), player.getEyeY() - 0.12, player.getZ());
        cold.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 2.4F, 0.4F);
        level.addFreshEntity(cold);
        if (!ModNetworking.dispatchModifierSound(player, entry, "SHOOT", false)) {
            level.playSound(null, player.blockPosition(), ModSounds.ENTITY_ICICLE_IMPACT.get(), SoundSource.PLAYERS, 0.85F, 1.2F);
        }
    }

    private static void triggerCactusRecruitment(ServerPlayer player, ModifierEntry entry) {
        ServerLevel level = player.serverLevel();
        double range = Math.max(1.0, entry.getFloat("range", 16.0F));
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().scale(range));
        BlockHitResult bhr = level.clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (bhr.getType() != HitResult.Type.BLOCK) return;
        BlockPos hitPos = bhr.getBlockPos();
        if (!level.getBlockState(hitPos).is(Blocks.CACTUS)) return;

        // Walk down to the base of the cactus stack
        BlockPos base = hitPos;
        while (level.getBlockState(base.below()).is(Blocks.CACTUS)) {
            base = base.below();
        }
        // Convert the cactus stack into an EntityCactus minion
        BlockPos cursor = base;
        while (level.getBlockState(cursor).is(Blocks.CACTUS)) {
            level.setBlockAndUpdate(cursor, Blocks.AIR.defaultBlockState());
            cursor = cursor.above();
        }
        EntityCactus minion = new EntityCactus(level, player);
        minion.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, player.getYRot(), 0.0F);
        level.addFreshEntity(minion);
        if (!ModNetworking.dispatchModifierSound(player, entry, "RECRUIT", false)) {
            level.playSound(null, base, SoundEvents.GRASS_PLACE, SoundSource.PLAYERS, 1.0F, 0.9F);
        }
    }

    private static void triggerLightningCast(ServerPlayer player, Hero hero, HeroEntityData data) {
        ModifierEntry entry = hero.getEnabledModifier(player, Modifier.LIGHTNING_CAST);
        if (entry == null || data.getCooldown("lightning_cast") > 0) return;
        data.setCooldown("lightning_cast", Math.max(5, entry.getInt("cooldownTime", 20)));
        ServerLevel level = player.serverLevel();
        double range = Math.max(1.0, entry.getFloat("range", 48.0F));
        double chainRadius = Math.max(0.0, entry.getFloat("chainRadius", 2.5F));
        Vec3 start = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = start.add(look.scale(range));
        BlockHitResult bhr = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 targetPos = bhr.getType() != HitResult.Type.MISS ? bhr.getLocation() : end;

        // Raytrace closest living target along beam
        LivingEntity primary = null;
        double bestDist = start.distanceToSqr(targetPos);
        AABB search = player.getBoundingBox().expandTowards(targetPos.subtract(start)).inflate(1.2);
        for (LivingEntity cand : level.getEntitiesOfClass(LivingEntity.class, search, e -> e != player && e.isAlive())) {
            var hit = cand.getBoundingBox().inflate(0.6).clip(start, targetPos);
            if (hit.isPresent()) {
                double d = start.distanceToSqr(hit.get());
                if (d < bestDist) {
                    bestDist = d;
                    primary = cand;
                    targetPos = hit.get();
                }
            }
        }

        DamageProfile profile = entry.getDamageProfile(10.0F);
        float masteryMult = 1.0F + 0.08F * getAugmentTrackLevel(player, 5);
        Set<Integer> hitIds = new HashSet<>();
        spawnLightningParticles(level, start, targetPos);

        if (primary != null) {
            hitIds.add(primary.getId());
            profile.apply(primary, player, player.damageSources().lightningBolt(), 1.0F * masteryMult);
            // Chain lightning across chainRadius
            if (chainRadius > 0.0) {
                Vec3 chainOrigin = primary.position().add(0.0, primary.getBbHeight() * 0.5, 0.0);
                for (int hops = 0; hops < 4; hops++) {
                    LivingEntity nextTarget = null;
                    double nearest = chainRadius * chainRadius;
                    for (LivingEntity cand : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(chainOrigin, chainRadius * 2.0, chainRadius * 2.0, chainRadius * 2.0),
                            e -> e != player && e.isAlive() && !hitIds.contains(e.getId()))) {
                        double d = cand.position().add(0.0, cand.getBbHeight() * 0.5, 0.0).distanceToSqr(chainOrigin);
                        if (d <= nearest) {
                            nearest = d;
                            nextTarget = cand;
                        }
                    }
                    if (nextTarget == null) break;
                    hitIds.add(nextTarget.getId());
                    Vec3 nextCenter = nextTarget.position().add(0.0, nextTarget.getBbHeight() * 0.5, 0.0);
                    spawnLightningParticles(level, chainOrigin, nextCenter);
                    profile.apply(nextTarget, player, player.damageSources().lightningBolt(), 1.0F * masteryMult);
                    chainOrigin = nextCenter;
                }
            }
        } else if (chainRadius > 0.0) {
            // Splash chain around ground impact point
            for (LivingEntity cand : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(targetPos, chainRadius * 2.0, chainRadius * 2.0, chainRadius * 2.0),
                    e -> e != player && e.isAlive())) {
                Vec3 candCenter = cand.position().add(0.0, cand.getBbHeight() * 0.5, 0.0);
                spawnLightningParticles(level, targetPos, candCenter);
                profile.apply(cand, player, player.damageSources().lightningBolt(), 1.0F * masteryMult);
            }
        }

        if (!ModNetworking.dispatchModifierSound(player, entry, "SHOOT", false)) {
            if (!ModNetworking.dispatchModifierSound(player, entry, "CAST", false)) {
                level.playSound(null, player.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.65F, 1.5F);
            }
        }
    }

    private static void spawnLightningParticles(ServerLevel level, Vec3 from, Vec3 to) {
        double dist = from.distanceTo(to);
        int steps = Math.max(2, (int) Math.min(48, dist * 1.5));
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            double jx = (i == 0 || i == steps) ? 0.0 : (level.random.nextDouble() - 0.5) * 0.25;
            double jy = (i == 0 || i == steps) ? 0.0 : (level.random.nextDouble() - 0.5) * 0.25;
            double jz = (i == 0 || i == steps) ? 0.0 : (level.random.nextDouble() - 0.5) * 0.25;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    Mth.lerp(t, from.x, to.x) + jx,
                    Mth.lerp(t, from.y, to.y) + jy,
                    Mth.lerp(t, from.z, to.z) + jz,
                    1, 0.02, 0.02, 0.02, 0.02);
        }
    }

    /**
     * Unit world-space direction to the Vanilla Moon in the Overworld sky for a given {@code timeOfDay}
     * ({@code 0.0}=noon, {@code 0.25}=sunset East, {@code 0.5}=midnight zenith, {@code 0.75}=sunrise West).
     * Matches Vanilla {@code LevelRenderer.renderSky}: {@code YP(-90) * XP(timeOfDay * 360)} applied to {@code (0, -1, 0)}.
     */
    public static Vec3 getOverworldMoonDirection(float timeOfDay) {
        double angle = timeOfDay * Math.PI * 2.0;
        return new Vec3(Math.sin(angle), -Math.cos(angle), 0.0);
    }

    /**
     * Unit world-space direction to Earth in The Moon sky rendered by {@code ModDimensionEffects.MoonEffects}.
     * {@code MoonEffects} rotates {@code (0, -100, 0)} by {@code Axis.XP(250 deg)} -> {@code (0, +sin(20 deg), +cos(20 deg))}
     * (due South, {@code yaw = 0 deg}, {@code pitch = -20 deg}).
     */
    public static Vec3 getMoonSkyEarthDirection() {
        double rad = Math.toRadians(20.0);
        return new Vec3(0.0, Math.sin(rad), Math.cos(rad));
    }

    /**
     * Exact 1:1 port of 1.7.10 {@code KeyPressTeleport} Moon -> Overworld check: Earth sits at
     * {@code yaw = 0 deg, pitch = -20 deg} with angular half-width ~8.5 deg (accepted within ±11 deg).
     */
    public static boolean isLookingAtEarthFromMoon(float yRot, float xRot) {
        float yaw = Mth.wrapDegrees(yRot);
        float pitch = Mth.wrapDegrees(xRot);
        return yaw > -11.0F && yaw < 11.0F && pitch > -31.0F && pitch < -9.0F;
    }

    /**
     * Checks whether {@code lookAngle} points directly at the Overworld Moon (above the horizon, within a 10 deg cone).
     */
    public static boolean isLookingAtMoonInOverworld(Vec3 lookAngle, float timeOfDay) {
        Vec3 moonDir = getOverworldMoonDirection(timeOfDay);
        if (moonDir.y <= 0.05) {
            return false;
        }
        return lookAngle.normalize().dot(moonDir) >= Math.cos(Math.toRadians(10.0));
    }

    private static boolean isLookingAtMoon(ServerPlayer player) {
        Level level = player.level();
        if (level.dimension() == ModDimensions.MOON) {
            return isLookingAtEarthFromMoon(player.getYRot(), player.getXRot());
        }
        if (!level.dimensionType().natural()) return false;
        if (!level.canSeeSky(player.blockPosition().above())) return false;
        return isLookingAtMoonInOverworld(player.getLookAngle(), level.getTimeOfDay(1.0F));
    }

    private static void triggerTeleport(ServerPlayer player, Hero hero, HeroEntityData data) {
        ModifierEntry entry = hero.getEnabledModifier(player, Modifier.TELEPORTATION);
        if (entry == null || data.getCooldown("teleport") > 0 || data.getByte("fiskheroes:teleport_delay") > 0) return;
        data.setCooldown("teleport", 15);
        ServerLevel level = player.serverLevel();
        double range = Math.min(128.0, entry.getFloat("range", 128.0F));
        Vec3 start = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = start.add(look.scale(range));
        BlockHitResult bhr = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (bhr.getType() == HitResult.Type.MISS && entry.getBoolean("canReachMoon", false) && isLookingAtMoon(player)) {
            boolean skyClear = range >= 500.0 || level.clip(new ClipContext(
                    start, start.add(look.scale(500.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player
            )).getType() == HitResult.Type.MISS;
            if (skyClear) {
                var targetDim = player.level().dimension() == ModDimensions.MOON ? Level.OVERWORLD : ModDimensions.MOON;
                if (ModDimensions.teleportToDimension(player, targetDim)) {
                    if (!ModNetworking.dispatchModifierSound(player, entry, "TELEPORT", false)) {
                        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
                    }
                    player.displayClientMessage(Component.literal(targetDim == ModDimensions.MOON
                            ? "Teleported to The Moon!" : "Returned to the Overworld!").withStyle(ChatFormatting.AQUA), true);
                    return;
                }
            }
        }
        Vec3 dest = bhr.getType() != HitResult.Type.MISS
                ? bhr.getLocation().add(Vec3.atLowerCornerOf(bhr.getDirection().getNormal()).scale(0.8))
                : end;
        // Ceiling/AABB safety check so player doesn't suffocate
        AABB destBox = player.getBoundingBox().move(dest.subtract(player.position()));
        if (!level.noCollision(player, destBox)) {
            if (level.noCollision(player, destBox.move(0.0, 1.0, 0.0))) {
                dest = dest.add(0.0, 1.0, 0.0);
            } else if (level.noCollision(player, destBox.move(0.0, -1.0, 0.0))) {
                dest = dest.add(0.0, -1.0, 0.0);
            }
        }
        int delay = Math.max(0, entry.getInt("delay", 6));
        if (delay > 0) {
            BlockPos bp = BlockPos.containing(dest);
            data.set("fiskheroes:teleport_dest", new JSDataManager.JSCoords(bp.getX(), bp.getY(), bp.getZ(), getDimensionInt(player.level().dimension())));
            data.setByte("fiskheroes:teleport_delay", (byte) Math.min(120, delay));
            data.setFloat("fiskheroes:teleport_timer", 0.05F);
            return;
        }
        if (player.isPassenger()) player.stopRiding();
        data.setInt("fiskheroes:grabbed_by", -1);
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
        ModifierEntry entry = hero.getEnabledModifier(player, Modifier.GROUND_SMASH);
        if (entry == null || data.getCooldown("ground_smash") > 0) return;
        data.setCooldown("ground_smash", Math.max(20, entry.getInt("cooldownTime", 40)));
        ServerLevel level = player.serverLevel();
        float radius = Math.min(16.0F, entry.getFloat("radius", 5.0F));
        float kb = entry.getFloat("knockback", 2.0F);
        DamageProfile profile = entry.getDamageProfile(12.0F);
        AABB box = player.getBoundingBox().inflate(radius);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box, e -> e != player && e.isAlive())) {
            double dist = Math.max(0.5, target.distanceTo(player));
            float falloff = Mth.clamp((float) (1.0 - dist / (radius * 1.15)), 0.25F, 1.0F);
            profile.apply(target, player, player.damageSources().playerAttack(player), falloff);
            Vec3 diff = target.position().subtract(player.position());
            Vec3 dir = diff.lengthSqr() > 1e-6 ? diff.normalize() : player.getLookAngle();
            target.push(dir.x * kb * 0.6 * falloff, 0.45 * kb * 0.4 * falloff, dir.z * kb * 0.6 * falloff);
            target.hurtMarked = true;
        }
        // Launch cosmetic falling surface blocks around smash center when griefing allowed
        if (level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) {
            int ir = Mth.clamp((int) Math.min(4.0F, radius), 1, 4);
            BlockPos origin = player.blockPosition().below();
            for (BlockPos bp : BlockPos.betweenClosed(origin.offset(-ir, 0, -ir), origin.offset(ir, 0, ir))) {
                if (bp.closerToCenterThan(origin.getCenter(), ir + 0.5) && level.random.nextInt(4) == 0 && level.isEmptyBlock(bp.above())) {
                    BlockState bs = level.getBlockState(bp);
                    if (!bs.isAir() && bs.getDestroySpeed(level, bp) >= 0 && bs.getDestroySpeed(level, bp) < 10.0F) {
                        var fb = net.minecraft.world.entity.item.FallingBlockEntity.fall(level, bp.above(), bs);
                        fb.setDeltaMovement((bp.getX() - origin.getX()) * 0.08, 0.35 + level.random.nextDouble() * 0.2, (bp.getZ() - origin.getZ()) * 0.08);
                        fb.dropItem = false;
                    }
                }
            }
        }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, player.getX(), player.getY() + 0.2, player.getZ(), 2, radius * 0.2, 0.2, radius * 0.2, 0.0);
        if (!ModNetworking.dispatchModifierSound(player, entry, "IMPACT", false)) {
            level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.2F, 0.8F);
        }
    }

    private static void triggerEarthquake(ServerPlayer player, Hero hero, HeroEntityData data) {
        ModifierEntry entry = hero.getEnabledModifier(player, Modifier.EARTHQUAKE);
        if (entry == null || data.getCooldown("earthquake") > 0) return;
        data.setCooldown("earthquake", Math.max(40, entry.getInt("cooldownTime", 80)));
        ServerLevel level = player.serverLevel();
        float radius = entry.getFloat("radius", 20.0F);
        float kb = entry.getFloat("knockback", 1.0F);
        int duration = entry.getInt("duration", EntityEarthquake.DEFAULT_DURATION);
        DamageProfile profile = entry.getDamageProfile(6.0F);
        EntityEarthquake eq = new EntityEarthquake(level, player, player.position(), profile, radius, kb, duration);
        level.addFreshEntity(eq);
        if (!ModNetworking.dispatchModifierSound(player, entry, "IMPACT", false)) {
            level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.2F, 0.5F);
        }
    }

    private static void triggerSpikeBurst(ServerPlayer player, Hero hero, HeroEntityData data) {
        ModifierEntry entry = hero.getEnabledModifier(player, Modifier.SPIKE_BURST);
        if (entry == null || data.getCooldown("spike_burst") > 0) return;
        data.setCooldown("spike_burst", Math.max(5, entry.getInt("cooldownTime", 5)));
        if (!player.getAbilities().instabuild) {
            player.causeFoodExhaustion(1.0F);
        }
        ServerLevel level = player.serverLevel();
        float dmg = Math.max(1.5F, entry.getDamageProfile(1.5F).getDamage());
        int spikes = 11;
        for (int i = 0; i < spikes; i++) {
            float yawOff = (player.getRandom().nextFloat() - 0.5F) * 18.0F;
            float pitchOff = (player.getRandom().nextFloat() - 0.5F) * 12.0F;
            EntityCactusSpike spike = new EntityCactusSpike(level, player, new DamageProfile(dmg));
            spike.setPos(player.getX(), player.getEyeY() - 0.15, player.getZ());
            spike.shootFromRotation(player, player.getXRot() + pitchOff, player.getYRot() + yawOff, 0.0F, 2.8F, 1.5F);
            level.addFreshEntity(spike);
        }
        if (!ModNetworking.dispatchModifierSound(player, entry, "SHOOT", false)) {
            level.playSound(null, player.blockPosition(), ModSounds.ITEM_BOW_SHOOT.get(), SoundSource.PLAYERS, 1.0F, 1.35F);
        }
    }

    private static void triggerTentacleJab(ServerPlayer player, Hero hero, HeroEntityData data) {
        ModifierEntry tm = hero.getEnabledModifier(player, Modifier.TENTACLES);
        if (tm == null) return;
        List<EntityTentacle> avail = getAvailableTentacles(player, data);
        if (!avail.isEmpty()) {
            avail.get(player.getRandom().nextInt(avail.size())).startJab(0);
        }
    }

    private static void triggerTentacleGrab(ServerPlayer player, Hero hero, HeroEntityData data) {
        ModifierEntry tm = hero.getEnabledModifier(player, Modifier.TENTACLES);
        if (tm == null) return;
        if (data.getInt("fiskheroes:grab_id") >= 0) {
            for (EntityTentacle t : getOwnedTentacles(player, data)) {
                if (t.getHookedEntity() != null) t.hook(null);
            }
            data.setInt("fiskheroes:grab_id", -1);
            ModNetworking.syncToTracking(player);
            return;
        }
        List<EntityTentacle> avail = getAvailableTentacles(player, data);
        if (!avail.isEmpty()) {
            avail.get(player.getRandom().nextInt(avail.size())).startJab(EntityTentacle.TYPE_GRAB);
        }
    }

    private static void triggerTentacleStrike(ServerPlayer player, Hero hero, HeroEntityData data) {
        ModifierEntry tm = hero.getEnabledModifier(player, Modifier.TENTACLES);
        if (tm == null) return;
        for (EntityTentacle t : getOwnedTentacles(player, data)) {
            if (t.isStriking()) return;
        }
        List<EntityTentacle> avail = getAvailableTentacles(player, data);
        if (!avail.isEmpty()) {
            avail.get(player.getRandom().nextInt(avail.size())).startJab(EntityTentacle.TYPE_STRIKE);
        }
    }

    private static void triggerShapeShift(ServerPlayer player, HeroEntityData data) {
        ServerLevel level = player.serverLevel();
        Vec3 start = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = start.add(look.scale(24.0));
        LivingEntity target = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity cand : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().expandTowards(look.scale(24.0)).inflate(1.5), e -> e != player && e.isAlive())) {
            var hit = cand.getBoundingBox().inflate(0.75).clip(start, end);
            if (hit.isPresent()) {
                double d = hit.get().distanceToSqr(start);
                if (d < bestDist) {
                    bestDist = d;
                    target = cand;
                }
            }
        }
        String name = target != null ? target.getName().getString() : "";
        if (!name.isEmpty()) {
            data.set("fiskheroes:shape_shifting_from", data.getString("fiskheroes:disguise"));
            data.set("fiskheroes:shape_shifting_to", name);
            data.setBool("fiskheroes:shape_shifting", true);
            data.setFloat("fiskheroes:shape_shift_timer", 0.0F);
            player.displayClientMessage(Component.literal("Shape-shifting into: " + name).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        } else {
            player.displayClientMessage(Component.literal("Look at a player or mob to shape-shift").withStyle(ChatFormatting.GRAY), true);
        }
    }

    private static void updateEquippedQuiver(Player player, HeroEntityData data) {
        int quiverSlot = -1;
        int totalArrows = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st.getItem() instanceof ItemQuiver) {
                quiverSlot = i;
                NonNullList<ItemStack> qItems = ItemQuiver.loadContents(st);
                for (ItemStack qs : qItems) {
                    if (ItemQuiver.isArrow(qs)) {
                        totalArrows += qs.getCount();
                    }
                }
                break;
            }
        }
        data.setByte("fiskheroes:equipped_quiver_slot", (byte) quiverSlot);
        if (quiverSlot >= 0) {
            Object existing = data.getRaw("fiskheroes:equipped_quiver");
            boolean needsUpdate = !(existing instanceof JSDataManager.JSCompoundTag ct)
                    || ct.getInteger("Slot") != quiverSlot
                    || ct.getInteger("TotalArrows") != totalArrows;
            if (needsUpdate) {
                JSDataManager.JSCompoundTag qTag = new JSDataManager.JSCompoundTag();
                qTag.setInteger("Slot", quiverSlot);
                qTag.setInteger("TotalArrows", totalArrows);
                data.set("fiskheroes:equipped_quiver", qTag);
            }
        } else if (data.getRaw("fiskheroes:equipped_quiver") != null) {
            data.set("fiskheroes:equipped_quiver", null);
        }
    }

    private static boolean isKeyHeld(Player player, Hero hero, String keyId) {
        if (keyId == null || !hero.isKeyBindActive(player, keyId)) return false;
        int slot = hero.getKeyBinding(keyId);
        if (slot == 0) return false;
        Set<Integer> slots = HELD_SLOTS.get(player.getUUID());
        return slots != null && slots.contains(slot);
    }

    private static void syncHoldModifiersAndAutoResets(Player player, Hero hero, HeroEntityData data, boolean server) {
        boolean emptyHand = player.getMainHandItem().isEmpty();
        HeroEntityData hData = player.getData(ModAttachments.HERO_DATA);
        boolean speedDampened = hData.hasStatusEffect("speed_dampener") || player.getPersistentData().getInt("fiskheroes_effect_speed_dampener") > 0;
        boolean phaseSuppressed = hData.hasStatusEffect("phase_suppressant") || player.getPersistentData().getInt("fiskheroes_effect_phase_suppressant") > 0;

        // WO_PRED auto-resets
        if (data.getBool("fiskheroes:speeding") && (!hero.hasEnabledModifier(player, Modifier.SUPER_SPEED) || speedDampened)) {
            data.setBool("fiskheroes:speeding", false);
        }
        if (data.getBool("fiskheroes:slow_motion") && !hero.hasEnabledModifier(player, Modifier.SLOW_MOTION)) {
            data.setBool("fiskheroes:slow_motion", false);
        }
        if (data.getBool("fiskheroes:intangible") && (!hero.hasEnabledModifier(player, Modifier.INTANGIBILITY) || phaseSuppressed)) {
            data.setBool("fiskheroes:intangible", false);
        }
        if (data.getBool("fiskheroes:invisible") && !hero.hasEnabledModifier(player, Modifier.INVISIBILITY)) {
            data.setBool("fiskheroes:invisible", false);
        }
        if (data.getBool("fiskheroes:shadowform") && (!hero.hasEnabledModifier(player, Modifier.SHADOWFORM) || phaseSuppressed)) {
            data.setBool("fiskheroes:shadowform", false);
        }
        if (data.getBool("fiskheroes:hovering") && !hero.hasEnabledModifier(player, Modifier.HOVER)) {
            data.setBool("fiskheroes:hovering", false);
        }
        if (data.getBool("fiskheroes:gliding") && !hero.hasEnabledModifier(player, Modifier.GLIDING)) {
            data.setBool("fiskheroes:gliding", false);
        }
        if (data.getBool("fiskheroes:shield") && (!hero.hasEnabledModifier(player, Modifier.SHIELD) || !emptyHand)) {
            data.setBool("fiskheroes:shield", false);
            data.setBool("fiskheroes:shield_blocking", false);
        }
        if (data.getBool("fiskheroes:shield_blocking") && (!data.getBool("fiskheroes:shield") || !hero.hasEnabledModifier(player, Modifier.SHIELD))) {
            data.setBool("fiskheroes:shield_blocking", false);
        }
        if (data.getBool("fiskheroes:blade") && (!hero.hasEnabledModifier(player, Modifier.BLADE) || !emptyHand)) {
            data.setBool("fiskheroes:blade", false);
        }
        if (data.getBool("fiskheroes:punchmode") && !hero.hasEnabledModifier(player, Modifier.CHARGED_PUNCH)) {
            data.setBool("fiskheroes:punchmode", false);
        }
        if (data.getBool("fiskheroes:heat_vision") && !hero.hasEnabledModifier(player, Modifier.HEAT_VISION)) {
            data.setBool("fiskheroes:heat_vision", false);
        }
        if (data.getBool("fiskheroes:energy_projection") && !hero.hasEnabledModifier(player, Modifier.ENERGY_PROJECTION)) {
            data.setBool("fiskheroes:energy_projection", false);
        }
        if (data.getBool("fiskheroes:beam_charging") && !hero.hasEnabledModifier(player, Modifier.CHARGED_BEAM)) {
            data.setBool("fiskheroes:beam_charging", false);
        }
        if (data.getBool("fiskheroes:energy_charging") && !hero.hasEnabledModifier(player, Modifier.ENERGY_MANIPULATION)) {
            data.setBool("fiskheroes:energy_charging", false);
        }
        if (data.getBool("fiskheroes:cryo_charging") && !hero.hasEnabledModifier(player, Modifier.CRYO_CHARGE)) {
            data.setBool("fiskheroes:cryo_charging", false);
        }
        if (data.getBool("fiskheroes:sonic_waves") && !hero.hasEnabledModifier(player, Modifier.SONIC_WAVES)) {
            data.setBool("fiskheroes:sonic_waves", false);
        }
        if (data.getBool("fiskheroes:telekinesis") && !hero.hasEnabledModifier(player, Modifier.TELEKINESIS)) {
            data.setBool("fiskheroes:telekinesis", false);
        }
        if (data.getBool("fiskheroes:gravity_manip") && !hero.hasEnabledModifier(player, Modifier.GRAVITY_MANIPULATION)) {
            data.setBool("fiskheroes:gravity_manip", false);
        }
        if (data.getBool("fiskheroes:web_swinging") && !hero.hasEnabledModifier(player, Modifier.WEB_SWINGING)) {
            data.setBool("fiskheroes:web_swinging", false);
        }
        if (data.getBool("fiskheroes:aiming") && !hero.getFuncBoolean(player, "canAim", true)) {
            data.setBool("fiskheroes:aiming", false);
        }
        if (data.getBool("fiskheroes:mask_open") && !hero.hasProperty(player, Hero.Property.MASK_TOGGLE)) {
            data.setBool("fiskheroes:mask_open", false);
        }
        if (data.getBool("fiskheroes:horizontal_bow") && !hero.hasEnabledModifier(player, Modifier.ARCHERY)) {
            data.setBool("fiskheroes:horizontal_bow", false);
        }

        // Server-side continuous hold-key syncing (only non-toggle modifiers & hold TRANSFORMATIONs)
        if (!server) return;
        syncHoldVar(player, hero, data, Modifier.HEAT_VISION, "HEAT_VISION", "fiskheroes:heat_vision", false);
        syncHoldVar(player, hero, data, Modifier.ENERGY_PROJECTION, "ENERGY_PROJECTION", "fiskheroes:energy_projection", false);
        syncHoldVar(player, hero, data, Modifier.CHARGED_BEAM, "CHARGED_BEAM", "fiskheroes:beam_charging", false);
        syncHoldVar(player, hero, data, Modifier.ENERGY_MANIPULATION, "CHARGE_ENERGY", "fiskheroes:energy_charging", false);
        syncHoldVar(player, hero, data, Modifier.CRYO_CHARGE, "CHARGE_ICE", "fiskheroes:cryo_charging", false);
        syncHoldVar(player, hero, data, Modifier.SONIC_WAVES, "SONIC_WAVES", "fiskheroes:sonic_waves", false);
        syncHoldVar(player, hero, data, Modifier.GRAVITY_MANIPULATION, "GRAVITY_MANIPULATION", "fiskheroes:gravity_manip", false);
        syncHoldVar(player, hero, data, Modifier.INTANGIBILITY, "INTANGIBILITY", "fiskheroes:intangible", true);
        syncHoldVar(player, hero, data, Modifier.INVISIBILITY, "INVISIBILITY", "fiskheroes:invisible", true);
        syncHoldVar(player, hero, data, Modifier.SHADOWFORM, "SHADOWFORM", "fiskheroes:shadowform", true);
        syncHoldVar(player, hero, data, Modifier.SLOW_MOTION, "SLOW_MOTION", "fiskheroes:slow_motion", true);
        syncHoldVar(player, hero, data, Modifier.HOVER, "HOVER", "fiskheroes:hovering", true);
        syncHoldVar(player, hero, data, Modifier.SHIELD, "SHIELD", "fiskheroes:shield", true);
        syncHoldVar(player, hero, data, Modifier.BLADE, "BLADE", "fiskheroes:blade", true);
        syncHoldVar(player, hero, data, Modifier.CHARGED_PUNCH, "CHARGED_PUNCH", "fiskheroes:punchmode", true);
        syncHoldVar(player, hero, data, Modifier.WEB_SWINGING, "WEB_SWINGING", "fiskheroes:web_swinging", true);

        if (data.getBool("fiskheroes:telekinesis") && !isKeyHeld(player, hero, "TELEKINESIS")) {
            data.setBool("fiskheroes:telekinesis", false);
        }
        boolean aimHeld = isKeyHeld(player, hero, "AIM");
        boolean aimPrev = data.getBool("fiskheroes:aiming");
        if (aimPrev && !aimHeld) {
            data.setBool("fiskheroes:aiming", false);
        } else if (!aimPrev && aimHeld && hero.isKeyBindActive(player, "AIM") && hero.getFuncBoolean(player, "canAim", true)) {
            data.setBool("fiskheroes:aiming", true);
        }
        if (player.tickCount % 10 == 0) {
            int eqFlags = 0;
            int invSize = player.getInventory().getContainerSize();
            for (int i = 0; i < invSize; i++) {
                ItemStack s = player.getInventory().getItem(i);
                if (s.isEmpty()) continue;
                if (s.getItem() instanceof com.fiskmods.heroes.common.item.ItemQuiver) {
                    eqFlags |= 1;
                    if ((eqFlags & 2) == 0) {
                        for (ItemStack slot : com.fiskmods.heroes.common.item.ItemQuiver.loadContents(s)) {
                            if (com.fiskmods.heroes.common.item.ItemQuiver.isArrow(slot)) {
                                eqFlags |= 2;
                                break;
                            }
                        }
                    }
                } else if (s.getItem() == ModItems.AMMO_BAG.get()) {
                    eqFlags |= 4;
                } else if (s.getItem() == ModItems.TACHYON_DEVICE.get()) {
                    eqFlags |= 8;
                    if (com.fiskmods.heroes.common.item.ItemTachyonDevice.isActive(s)
                            && com.fiskmods.heroes.common.item.ItemTachyonDevice.getCharge(s) > 0) {
                        eqFlags |= 32;
                    }
                } else if (s.getItem() == ModItems.TACHYON_PROTOTYPE.get()) {
                    eqFlags |= 16;
                    if (com.fiskmods.heroes.common.item.ItemTachyonDevice.isActive(s)
                            && com.fiskmods.heroes.common.item.ItemTachyonDevice.getCharge(s) > 0) {
                        eqFlags |= 32;
                    }
                }
            }
            if (data.getInt("fiskheroes:worn_equipment_flags") != eqFlags) {
                data.setInt("fiskheroes:worn_equipment_flags", eqFlags);
            }
        }
        if (data.getBool("fiskheroes:horizontal_bow") && !isKeyHeld(player, hero, "HORIZONTAL_BOW")) {
            data.setBool("fiskheroes:horizontal_bow", false);
        }

        // Sync hold TRANSFORMATIONs
        for (ModifierEntry entry : hero.getEnabledModifiers(player)) {
            if (entry.modifier == Modifier.TRANSFORMATION && !entry.getBoolean("isToggle", true)) {
                JsonObject t = entry.getObject("transformation");
                String keyId = entry.getString("key", "");
                if (t != null && t.has("toggleData") && !keyId.isEmpty()) {
                    String toggleKey = t.get("toggleData").getAsString();
                    boolean shouldBeOn = isKeyHeld(player, hero, keyId);
                    boolean prev = data.getBool(toggleKey);
                    if (prev != shouldBeOn) {
                        data.setBool(toggleKey, shouldBeOn);
                        ModNetworking.dispatchModifierSound(player, entry, shouldBeOn ? "ENABLE" : "DISABLE", false);
                    }
                }
            }
        }
    }

    private static void syncHoldVar(Player player, Hero hero, HeroEntityData data, Modifier modifier, String keyId, String varKey, boolean defaultToggle) {
        ModifierEntry entry = hero.getEnabledModifier(player, modifier);
        if (entry == null) return;
        if (!entry.getBoolean("isToggle", defaultToggle)) {
            boolean held = isKeyHeld(player, hero, keyId);
            boolean prev = data.getBool(varKey);
            if (prev && !held) {
                data.setBool(varKey, false);
                if (modifier == Modifier.SHIELD) {
                    data.setBool("fiskheroes:shield_blocking", false);
                }
                ModNetworking.dispatchModifierSound(player, entry, "DISABLE", false);
            } else if (!prev && held && hero.isKeyBindActive(player, keyId)) {
                if (modifier == Modifier.SHIELD && !player.getMainHandItem().isEmpty()) return;
                if (modifier == Modifier.CHARGED_BEAM && data.getFloat("fiskheroes:beam_charge") > 0.01F) return;
                data.setBool(varKey, true);
                ModNetworking.dispatchModifierSound(player, entry, "ENABLE", false);
            }
        }
    }

    private static List<EntityTentacle> getOwnedTentacles(LivingEntity entity, HeroEntityData data) {
        List<EntityTentacle> out = new ArrayList<>();
        Object cur = data.getRaw("fiskheroes:tentacles");
        if (cur instanceof JSDataManager.JSTagList list) {
            for (int i = 0; i < list.size(); i++) {
                Object el = list.get(i);
                if (el instanceof Number n) {
                    Entity e = entity.level().getEntity(n.intValue());
                    if (e instanceof EntityTentacle t && t.isAlive()) {
                        out.add(t);
                    }
                }
            }
        }
        return out;
    }

    private static List<EntityTentacle> getAvailableTentacles(LivingEntity entity, HeroEntityData data) {
        List<EntityTentacle> avail = new ArrayList<>();
        for (EntityTentacle t : getOwnedTentacles(entity, data)) {
            if (t.isAvailable()) avail.add(t);
        }
        return avail;
    }

    public static void discardOwnedTentacles(LivingEntity entity, HeroEntityData data) {
        for (EntityTentacle t : getOwnedTentacles(entity, data)) {
            if (t.getHookedEntity() != null) t.hook(null);
            t.discard();
        }
        data.set("fiskheroes:tentacles", null);
        data.setBool("fiskheroes:tentacle_lift", false);
        data.setBool("fiskheroes:tentacles_retracting", false);
        data.setFloat("fiskheroes:tentacle_extend_timer", 0.0F);
        data.setInt("fiskheroes:grab_id", -1);
    }

    private static boolean canTelekinesisGrab(Entity cand, Player player, JsonObject canGrab) {
        if (cand == null || cand == player || !cand.isAlive() || cand instanceof EntityWebRope) {
            return false;
        }
        if (canGrab == null) {
            return cand instanceof LivingEntity || cand instanceof ItemEntity || cand instanceof Projectile;
        }
        if (cand instanceof Player) {
            if (canGrab.has("players")) return canGrab.get("players").getAsBoolean();
            return !canGrab.has("living") || canGrab.get("living").getAsBoolean();
        }
        if (cand instanceof LivingEntity) {
            if (canGrab.has("mobs")) return canGrab.get("mobs").getAsBoolean();
            return !canGrab.has("living") || canGrab.get("living").getAsBoolean();
        }
        if (cand instanceof ItemEntity) {
            return !canGrab.has("items") || canGrab.get("items").getAsBoolean();
        }
        if (cand instanceof Projectile) {
            if (canGrab.has("projectiles")) return canGrab.get("projectiles").getAsBoolean();
            if (canGrab.has("arrows")) return canGrab.get("arrows").getAsBoolean();
            if (canGrab.has("throwables")) return canGrab.get("throwables").getAsBoolean();
            return true;
        }
        return canGrab.has("inanimates") && canGrab.get("inanimates").getAsBoolean();
    }

    private static ResourceKey<Level> resolveDimensionKey(int dimId) {
        return switch (dimId) {
            case 0 -> Level.OVERWORLD;
            case -1 -> Level.NETHER;
            case 1 -> Level.END;
            case 2595 -> ModDimensions.MOON;
            case 2594 -> ModDimensions.QUANTUM_REALM;
            default -> null;
        };
    }

    private static int getDimensionInt(ResourceKey<Level> dim) {
        if (Level.NETHER.equals(dim)) return -1;
        if (Level.END.equals(dim)) return 1;
        if (ModDimensions.MOON.equals(dim)) return 2595;
        if (ModDimensions.QUANTUM_REALM.equals(dim)) return 2594;
        return 0;
    }

    private static boolean isPoisonEterniumId(ResourceLocation id) {
        if (id == null) return false;
        String p = id.getPath();
        return p.contains("eternium") && !p.contains("pickaxe") && !p.contains("boots");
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
        ModifierEntry ss = hero.getEnabledModifier(entity, Modifier.SUPER_SPEED);
        int baseLevels = (int) Math.floor(prof.compute(ArmorAttribute.BASE_SPEED_LEVELS, 0.0, hero.getEffectiveTier(entity)));
        int naturalLevels = (ss == null || ss.getBoolean("canUseTreadmill", true))
                ? data.getByte("fiskheroes:speed_experience_level") : 0;
        int tachyonBonus = 0;
        if (entity instanceof Player p && (ss == null || ss.getBoolean("canUseTachyons", true))) {
            tachyonBonus = ItemTachyonDevice.getBonusSpeedBars(p);
        }
        int vel9Bonus = (data.getVelocity9Ticks() > 0 || data.hasStatusEffect("velocity_nine")) ? 3 : 0;
        int sicknessPenalty = (data.hasStatusEffect("speed_sickness") || entity.getPersistentData().getInt("fiskheroes_effect_speed_sickness") > 0) ? 2 : 0;
        return Math.max(1, baseLevels + naturalLevels + tachyonBonus + vel9Bonus - sicknessPenalty);
    }

    private static void applySuitAttributes(LivingEntity player, Hero hero, HeroEntityData data) {
        AttributeProfile prof = hero.getAttributeProfile(player);
        Tier tier = hero.getEffectiveTier(player);
        boolean allowAugments = prof.isAugmentable();

        ItemStack chestStack = player.getItemBySlot(EquipmentSlot.CHEST);
        ModDataComponents.HeroSuitComponent chestComp = chestStack.get(ModDataComponents.HERO_SUIT.get());
        int upgrades = (allowAugments && chestComp != null) ? Math.max(0, chestComp.upgrades()) : 0;
        if (allowAugments && upgrades == 0) {
            ItemStack coreStack = HeroTracker.getHeroCore(player, hero);
            if (!coreStack.isEmpty()) {
                ModDataComponents.HeroSuitComponent coreComp = coreStack.get(ModDataComponents.HERO_SUIT.get());
                if (coreComp != null) {
                    upgrades = Math.max(0, coreComp.upgrades());
                }
            }
        }
        double upgradeMult = 1.0 + (upgrades * 0.08);
        int aug0 = allowAugments ? getAugmentTrackLevel(player, 0) : 0;
        int aug1 = allowAugments ? getAugmentTrackLevel(player, 1) : 0;
        int aug2 = allowAugments ? getAugmentTrackLevel(player, 2) : 0;
        int aug3 = allowAugments ? getAugmentTrackLevel(player, 3) : 0;
        int aug4 = allowAugments ? getAugmentTrackLevel(player, 4) : 0;

        double bonusHealth = prof.compute(ArmorAttribute.MAX_HEALTH, 0.0, tier);
        bonusHealth = (bonusHealth + 20.0) * upgradeMult - 20.0;
        setModifier(player, Attributes.MAX_HEALTH, ATTR_HEALTH, bonusHealth, AttributeModifier.Operation.ADD_VALUE);

        double fisktagHealth = prof.compute(ArmorAttribute.FISKTAG_HEALTH, 0.0, tier);
        if (fisktagHealth > 0.0) {
            setModifier(player, Attributes.MAX_HEALTH, ATTR_FISKTAG_HEALTH, fisktagHealth, AttributeModifier.Operation.ADD_VALUE);
        } else {
            removeModifier(player, Attributes.MAX_HEALTH, ATTR_FISKTAG_HEALTH);
        }

        double fisktagArmor = prof.compute(ArmorAttribute.FISKTAG_ARMOR, 0.0, tier);
        double augmentArmor = aug1 * 1.0;
        double totalArmor = (fisktagArmor > 0.0 ? fisktagArmor : 0.0) + augmentArmor;
        setModifier(player, Attributes.ARMOR, ATTR_ARMOR, totalArmor, AttributeModifier.Operation.ADD_VALUE);

        double baseSpeedBonus = prof.compute(ArmorAttribute.BASE_SPEED, 1.0, tier) - 1.0;
        double sprintBonus = player.isSprinting()
                ? (prof.compute(ArmorAttribute.SPRINT_SPEED, 1.0, tier) - 1.0) + aug2 * 0.04
                : 0.0;
        double speedsterBonus = 0.0;
        if (hero.hasEnabledModifier(player, Modifier.SUPER_SPEED) && data.getBool("fiskheroes:speeding")) {
            int speedLvl = Math.max(1, data.getByte("fiskheroes:speed"));
            speedsterBonus = speedLvl * 0.45;
        } else if (data.getVelocity9Ticks() > 0) {
            speedsterBonus = 1.5;
        }
        double totalSpeedBonus = (1.0 + baseSpeedBonus + sprintBonus + speedsterBonus) * upgradeMult - 1.0;
        setModifier(player, Attributes.MOVEMENT_SPEED, ATTR_SPEED, totalSpeedBonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

        if (prof.isJumpDisabled()) {
            setModifier(player, Attributes.JUMP_STRENGTH, ATTR_JUMP, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        } else {
            double jumpBonus = prof.compute(ArmorAttribute.JUMP_HEIGHT, 0.0, tier);
            setModifier(player, Attributes.JUMP_STRENGTH, ATTR_JUMP, jumpBonus * 0.14 + aug3 * 0.08, AttributeModifier.Operation.ADD_VALUE);
        }

        // Apply only additive (op-0) FALL_RESISTANCE to SAFE_FALL_DISTANCE; op-1/op-2 handled in LivingFallEvent
        double fallRes = prof.computeAdditiveFallResistance() + aug4 * 1.5;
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
        attackBonus += aug0 * 0.75;
        // BLADE and CHARGED_PUNCH bonuses come from hero JS getAttributeProfile (no flat double-dip!)
        // Energy manipulation bonus is applied once in HeroEventHandler via Rule.DMG_ENERGYCHARGEBONUS
        attackBonus = (1.0 + attackBonus) * upgradeMult - 1.0;
        setModifier(player, Attributes.ATTACK_DAMAGE, ATTR_ATTACK, attackBonus, AttributeModifier.Operation.ADD_VALUE);

        float scale = data.getFloat("fiskheroes:scale");
        if (scale <= 0.0F) scale = 1.0F;
        setModifier(player, Attributes.SCALE, ATTR_SCALE, scale - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

        if (Math.abs(scale - 1.0F) > 1e-3F) {
            double stepScale = scale > 1.0F ? (scale - 1.0) * 0.6 : (scale - 1.0) * 0.35;
            double reachScale = scale > 1.0F ? Math.min(8.0, (scale - 1.0) * 1.2) : Math.max(-2.5, (scale - 1.0) * 2.0);
            double speedScale = scale > 1.0F ? Math.min(0.8, (scale - 1.0) * 0.12) : Math.max(-0.3, (scale - 1.0) * 0.15);
            double jumpScale = scale > 1.0F ? Math.min(0.6, (scale - 1.0) * 0.10) : Math.max(-0.15, (scale - 1.0) * 0.08);
            ModifierEntry szMod = hero.getEnabledModifier(player, Modifier.SIZE_MANIPULATION);
            float minSize = szMod != null ? Math.max(0.0625F, szMod.getFloat("minSize", 0.5F)) : 0.5F;
            double atkScale = scale > 1.0F
                    ? (Math.cbrt(scale) - 1.0) * 4.0
                    : (minSize / Math.max(0.0625, scale)) * 0.25 * 4.0;
            double giantHpBonus = scale > 1.0F ? (Math.cbrt(scale) - 1.0) * 20.0 : 0.0;
            setModifier(player, Attributes.STEP_HEIGHT, ATTR_SCALE_STEP, stepScale, AttributeModifier.Operation.ADD_VALUE);
            setModifier(player, Attributes.ENTITY_INTERACTION_RANGE, ATTR_SCALE_REACH_E, reachScale, AttributeModifier.Operation.ADD_VALUE);
            setModifier(player, Attributes.BLOCK_INTERACTION_RANGE, ATTR_SCALE_REACH_B, reachScale, AttributeModifier.Operation.ADD_VALUE);
            setModifier(player, Attributes.MOVEMENT_SPEED, ATTR_SCALE_SPEED, speedScale, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            setModifier(player, Attributes.JUMP_STRENGTH, ATTR_SCALE_JUMP, jumpScale, AttributeModifier.Operation.ADD_VALUE);
            setModifier(player, Attributes.ATTACK_DAMAGE, ATTR_SCALE_ATTACK, atkScale, AttributeModifier.Operation.ADD_VALUE);
            if (giantHpBonus > 0.01) {
                setModifier(player, Attributes.MAX_HEALTH, ATTR_HEALTH, bonusHealth + giantHpBonus, AttributeModifier.Operation.ADD_VALUE);
            }
        } else {
            removeModifier(player, Attributes.STEP_HEIGHT, ATTR_SCALE_STEP);
            removeModifier(player, Attributes.ENTITY_INTERACTION_RANGE, ATTR_SCALE_REACH_E);
            removeModifier(player, Attributes.BLOCK_INTERACTION_RANGE, ATTR_SCALE_REACH_B);
            removeModifier(player, Attributes.MOVEMENT_SPEED, ATTR_SCALE_SPEED);
            removeModifier(player, Attributes.JUMP_STRENGTH, ATTR_SCALE_JUMP);
            removeModifier(player, Attributes.ATTACK_DAMAGE, ATTR_SCALE_ATTACK);
        }
    }

    private static void clearSuitAttributes(LivingEntity player) {
        removeModifier(player, Attributes.MAX_HEALTH, ATTR_HEALTH);
        removeModifier(player, Attributes.MAX_HEALTH, ATTR_FISKTAG_HEALTH);
        removeModifier(player, Attributes.ARMOR, ATTR_ARMOR);
        removeModifier(player, Attributes.MOVEMENT_SPEED, ATTR_SPEED);
        removeModifier(player, Attributes.JUMP_STRENGTH, ATTR_JUMP);
        removeModifier(player, Attributes.SAFE_FALL_DISTANCE, ATTR_SAFE_FALL);
        removeModifier(player, Attributes.STEP_HEIGHT, ATTR_STEP);
        removeModifier(player, Attributes.ENTITY_INTERACTION_RANGE, ATTR_REACH_ENTITY);
        removeModifier(player, Attributes.BLOCK_INTERACTION_RANGE, ATTR_REACH_BLOCK);
        removeModifier(player, Attributes.ATTACK_KNOCKBACK, ATTR_KNOCKBACK);
        removeModifier(player, Attributes.ATTACK_DAMAGE, ATTR_ATTACK);
        removeModifier(player, Attributes.SCALE, ATTR_SCALE);
        removeModifier(player, Attributes.STEP_HEIGHT, ATTR_SCALE_STEP);
        removeModifier(player, Attributes.ENTITY_INTERACTION_RANGE, ATTR_SCALE_REACH_E);
        removeModifier(player, Attributes.BLOCK_INTERACTION_RANGE, ATTR_SCALE_REACH_B);
        removeModifier(player, Attributes.MOVEMENT_SPEED, ATTR_SCALE_SPEED);
        removeModifier(player, Attributes.JUMP_STRENGTH, ATTR_SCALE_JUMP);
        removeModifier(player, Attributes.ATTACK_DAMAGE, ATTR_SCALE_ATTACK);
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
