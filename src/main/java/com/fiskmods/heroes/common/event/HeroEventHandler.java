package com.fiskmods.heroes.common.event;

import com.fiskmods.heroes.common.config.Rule;
import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.data.DataVarRegistry;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.*;
import com.fiskmods.heroes.common.network.ModNetworking;
import com.fiskmods.heroes.pack.HeroPackEngine;
import com.google.gson.JsonObject;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.nio.file.Path;
import java.util.Locale;

public class HeroEventHandler {

    @SubscribeEvent
    public void onServerAboutToStart(ServerAboutToStartEvent event) {
        Path externalPacks = FMLPaths.GAMEDIR.get().resolve("fiskheroes");
        HeroPackEngine.INSTANCE.reloadAll(externalPacks);
    }

    @SubscribeEvent
    public void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            ModNetworking.syncToPlayer(sp, sp);
            ModNetworking.syncFabricatorData(sp);
        }
    }

    @SubscribeEvent
    public void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            HeroEntityData data = sp.getData(ModAttachments.HERO_DATA);
            if (data.getBool("fiskheroes:slow_motion")) {
                data.setBool("fiskheroes:slow_motion", false);
            }
            SlowMotionHandler.updateTickRate(sp.server);
        }
    }

    @SubscribeEvent
    public void onPlayerClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) return;
        HeroEntityData data = event.getEntity().getData(ModAttachments.HERO_DATA);
        for (String key : DataVarRegistry.getResetOnDeathKeys()) {
            Object def = DataVarRegistry.getDefaultValue(key);
            data.set(key, def);
        }
        data.setBool("fiskheroes:shield_blocking", false);
        data.setFloat("fiskheroes:shield_damage", 0.0F);
        data.set("fiskheroes:shield_cooldown", (short) 0);
        data.set("fiskheroes:ticks_since_shield_damaged", (short) 32767);
        data.setBool("fiskheroes:flying", false);
        data.setBool("fiskheroes:slow_motion", false);
        data.setFloat("fiskheroes:beam_shooting", 0.0F);
        data.setBool("fiskheroes:aiming", false);
        data.setBool("fiskheroes:scoping", false);
        data.setFloat("fiskheroes:flight_roll_timer", 0.0F);
        data.setByte("fiskheroes:flight_roll_dir", (byte) 0);
        if (event.getEntity() instanceof ServerPlayer sp) {
            SlowMotionHandler.updateTickRate(sp.server);
            ModNetworking.syncToPlayer(sp, sp);
        }
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        SlowMotionHandler.updateTickRate(event.getServer());
        SlowMotionHandler.tickLocalSlowMotion(event.getServer());
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        SlowMotionHandler.reset(event.getServer());
    }

    @SubscribeEvent
    public void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer) {
            ModNetworking.syncToPlayer(event.getTarget(), viewer);
        }
    }

    @SubscribeEvent
    public void onPlayerTick(PlayerTickEvent.Post event) {
        HeroPowerEngine.tickPlayer(event.getEntity());
    }

    @SubscribeEvent
    public void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        DamageSource source = event.getSource();

        // Absolutely intangible attackers cannot deal melee damage (matching ModifierIntangibility.damageDealt)
        if (source.getDirectEntity() instanceof LivingEntity attacker
                && Rule.ALLOW_INTANGIBILITY.get(attacker, HeroTracker.get(attacker))
                && IntangibilityHelper.isAbsoluteIntangible(attacker)
                && !source.is(DamageTypeTags.IS_PROJECTILE)
                && !source.is(DamageTypeTags.IS_EXPLOSION)) {
            event.setCanceled(true);
            return;
        }

        Hero hero = HeroTracker.get(entity);
        if (hero == null) return;

        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;

        // Intangibility cancels suffocation & fall; absolute intangibility (Vision) also cancels melee/projectile/explosion/fire
        if (Rule.ALLOW_INTANGIBILITY.get(entity, hero) && IntangibilityHelper.isIntangible(entity)) {
            if (source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)
                    || source.is(DamageTypeTags.IS_FALL)) {
                event.setCanceled(true);
                return;
            }
            if (IntangibilityHelper.isAbsoluteIntangible(entity)
                    && (source.is(DamageTypeTags.IS_PROJECTILE)
                    || source.is(DamageTypeTags.IS_EXPLOSION)
                    || source.is(DamageTypeTags.IS_FIRE)
                    || source.getEntity() != null)) {
                event.setCanceled(true);
                return;
            }
        }

        // Fire immunity
        if (hero.hasEnabledModifier(entity, Modifier.FIRE_IMMUNITY) && source.is(DamageTypeTags.IS_FIRE)) {
            event.setCanceled(true);
            return;
        }

        // Projectile immunity, barrel-roll dodge, & arrow catching
        if (source.is(DamageTypeTags.IS_PROJECTILE)) {
            if (entity.getData(ModAttachments.HERO_DATA).getFloat("fiskheroes:flight_roll_timer") > 0.2F) {
                event.setCanceled(true);
                return;
            }
            if (hero.hasEnabledModifier(entity, Modifier.PROJECTILE_IMMUNITY)) {
                event.setCanceled(true);
                return;
            }
            if (hero.hasEnabledModifier(entity, Modifier.ARROW_CATCHING) && !entity.isShiftKeyDown()) {
                event.setCanceled(true);
                return;
            }
        }

        // Damage immunity by FiskHeroes damage type
        for (ModifierEntry entry : hero.getEnabledModifiers(entity)) {
            if (entry.modifier == Modifier.DAMAGE_IMMUNITY) {
                String dt = entry.getString("damageType", "");
                if (matchesDamageType(source, dt)) {
                    event.setCanceled(true);
                    return;
                }
            }
        }
    }

    @SubscribeEvent
    public void onLivingDamagePre(LivingDamageEvent.Pre event) {
        LivingEntity entity = event.getEntity();
        Hero hero = HeroTracker.get(entity);
        DamageSource source = event.getSource();
        float amount = event.getNewDamage();

        // Attacker-side ARROW_DAMAGE attribute & Suit Augmentor Track 5 (+8%/lvl arrow/power mastery)
        if (source.getDirectEntity() instanceof AbstractArrow && source.getEntity() instanceof LivingEntity shooter) {
            Hero shooterHero = HeroTracker.get(shooter);
            if (shooterHero != null) {
                amount = (float) shooterHero.getAttributeProfile(shooter)
                        .compute(ArmorAttribute.ARROW_DAMAGE, amount, shooterHero.getEffectiveTier(shooter));
            }
            int masteryLvl = HeroPowerEngine.getAugmentTrackLevel(shooter, 5);
            if (masteryLvl > 0) {
                amount *= (1.0F + 0.08F * masteryLvl);
            }
        }

        // Attacker-side melee modifier hooks (DamageProfile, DamageBonus, ChargedPunch, EnergyManipulation, CryoCharge, PUNCH sound)
        DamageProfile meleeProfile = null;
        if (!entity.level().isClientSide
                && source.getDirectEntity() instanceof LivingEntity attacker
                && !source.is(DamageTypeTags.IS_PROJECTILE)
                && !source.is(DamageTypeTags.IS_EXPLOSION)) {
            Hero attackerHero = HeroTracker.get(attacker);
            if (attackerHero != null) {
                meleeProfile = attackerHero.getMeleeDamageProfile(attacker);
                if (meleeProfile != null) {
                    int ignite = meleeProfile.getIntProperty("IGNITE", 0);
                    if (ignite > 0) {
                        entity.igniteForSeconds(ignite);
                    }
                    float addKb = meleeProfile.getFloatProperty("ADD_KNOCKBACK", 0.0F);
                    if (addKb > 0.0F) {
                        Vec3 diff = entity.position().subtract(attacker.position());
                        Vec3 dir = diff.lengthSqr() > 1e-6 ? diff.normalize() : attacker.getLookAngle();
                        entity.push(dir.x * addKb * 0.6, Math.max(0.2, dir.y * addKb * 0.4), dir.z * addKb * 0.6);
                        entity.hurtMarked = true;
                    }
                    float lightningChance = meleeProfile.getFloatProperty("LIGHTNING_STRIKE", 0.0F);
                    if (lightningChance > 0.0F && entity.level() instanceof ServerLevel sl && sl.random.nextFloat() < lightningChance) {
                        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(sl);
                        if (bolt != null) {
                            bolt.moveTo(entity.position());
                            bolt.setVisualOnly(true);
                            sl.addFreshEntity(bolt);
                        }
                    }
                }

                HeroEntityData aData = attacker.getData(ModAttachments.HERO_DATA);
                for (ModifierEntry entry : attackerHero.getEnabledModifiers(attacker)) {
                    if (entry.modifier == Modifier.DAMAGE_BONUS) {
                        var bonusObj = entry.getObject("damageBonus");
                        if (bonusObj != null && bonusObj.has("data")) {
                            String bonusKey = bonusObj.get("data").getAsString();
                            int uses = bonusObj.has("uses") ? bonusObj.get("uses").getAsInt() : -1;
                            float f = aData.getFloat(bonusKey);
                            if (f > 0.0F) {
                                if (uses >= 0) {
                                    float next = uses > 0 ? Math.max(0.0F, (float) ((int) (f * uses - 1.0F)) / uses) : 0.0F;
                                    aData.setFloat(bonusKey, next);
                                }
                                amount += entry.getFloat("amount", 0.0F) * f;
                            }
                        }
                    } else if (entry.modifier == Modifier.CHARGED_PUNCH && aData.getBool("fiskheroes:punch_charged")) {
                        amount += 8.0F;
                        Vec3 dir = entity.position().subtract(attacker.position()).normalize();
                        entity.push(dir.x * 1.15, 0.35, dir.z * 1.15);
                        entity.hurtMarked = true;
                        aData.setBool("fiskheroes:punch_charged", false);
                        aData.setFloat("fiskheroes:punch_charge", 0.0F);
                        ModNetworking.dispatchModifierSound(attacker, entry, "PUNCH", false);
                    } else if (entry.modifier == Modifier.ENERGY_MANIPULATION) {
                        float ec = aData.getFloat("fiskheroes:energy_charge");
                        if (ec > 0.05F) {
                            float bonus = Rule.DMG_ENERGYCHARGEBONUS.get(attacker, attackerHero);
                            amount += ec * bonus;
                            aData.setFloat("fiskheroes:energy_charge", 0.0F);
                            if (entity.level() instanceof ServerLevel sl) {
                                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, entity.getX(), entity.getY() + entity.getBbHeight() * 0.5, entity.getZ(), 12, 0.35, 0.45, 0.35, 0.12);
                            }
                        }
                    } else if (entry.modifier == Modifier.CRYO_CHARGE) {
                        float cc = aData.getFloat("fiskheroes:cryo_charge");
                        if (cc > 0.1F) {
                            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
                            entity.setTicksFrozen(Math.min(200, entity.getTicksFrozen() + 60));
                            if (entity.level() instanceof ServerLevel sl) {
                                sl.sendParticles(ParticleTypes.SNOWFLAKE, entity.getX(), entity.getY() + entity.getBbHeight() * 0.5, entity.getZ(), 8, 0.3, 0.4, 0.3, 0.05);
                            }
                        }
                    }
                }
                ModNetworking.dispatchHeroSound(attacker, attackerHero, "PUNCH");
            }
        }

        if (hero != null && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
            data.set("fiskheroes:time_since_damaged", (short) 0);

            // Apply FiskHeroes Tier protection (DAMAGE_REDUCTION)
            if (!source.is(DamageTypeTags.BYPASSES_ARMOR)) {
                Tier tier = hero.getEffectiveTier(entity);
                if (tier != null) {
                    double reduction = Math.min(0.95, Math.max(0.0, tier.getProtection()));
                    if (Rule.DURABILITY_SCALED_PROT.get(entity, hero)) {
                        reduction *= computeAverageArmorDurabilityFraction(entity);
                    }
                    amount *= (float) (1.0 - reduction);
                }
            }

            // Shield integrity, cooldown, directional coverage & active blocking mitigation
            ModifierEntry shieldEntry = hero.getEnabledModifier(entity, Modifier.SHIELD);
            if (shieldEntry != null
                    && (data.getBool("fiskheroes:shield") || data.getBool("fiskheroes:shield_blocking"))
                    && data.getInt("fiskheroes:shield_cooldown") <= 0) {
                JsonObject shieldObj = shieldEntry.getObject("shield");
                float shieldHealth = shieldObj != null && shieldObj.has("health") ? Math.max(1.0F, shieldObj.get("health").getAsFloat()) : 70.0F;
                int cooldownTicks = shieldObj != null && shieldObj.has("cooldown") ? Math.max(1, shieldObj.get("cooldown").getAsInt()) : 80;

                JsonObject covObj = shieldEntry.getObject("coverage");
                float yawRadius = covObj != null && covObj.has("yawRadius") ? covObj.get("yawRadius").getAsFloat() : 35.0F;
                float pitchRadius = covObj != null && covObj.has("pitchRadius") ? covObj.get("pitchRadius").getAsFloat() : 35.0F;
                float yawOffset = covObj != null && covObj.has("yawOffset") ? covObj.get("yawOffset").getAsFloat() : 0.0F;
                float pitchOffset = covObj != null && covObj.has("pitchOffset") ? covObj.get("pitchOffset").getAsFloat() : 0.0F;

                boolean blocking = data.getBool("fiskheroes:shield_blocking");
                boolean inCone = true;
                Vec3 srcPos = source.getSourcePosition();
                if (srcPos != null) {
                    Vec3 diff = srcPos.subtract(entity.getEyePosition());
                    double horiz = Math.sqrt(diff.x * diff.x + diff.z * diff.z);
                    float attackYaw = (float) (Math.atan2(diff.z, diff.x) * (180.0 / Math.PI)) - 90.0F;
                    float attackPitch = (float) -(Math.atan2(diff.y, horiz) * (180.0 / Math.PI));
                    float dYaw = Math.abs(Mth.wrapDegrees(attackYaw - (entity.getYRot() + yawOffset)));
                    float dPitch = Math.abs(Mth.wrapDegrees(attackPitch - (entity.getXRot() + pitchOffset)));
                    float coneMult = blocking ? 1.45F : 1.0F;
                    inCone = dYaw <= yawRadius * coneMult && dPitch <= pitchRadius * coneMult;
                }

                if (inCone) {
                    boolean isProjectile = source.is(DamageTypeTags.IS_PROJECTILE);
                    float mitigation = blocking ? (isProjectile ? 1.0F : 0.85F) : 0.40F;
                    float absorbed = amount * mitigation;
                    amount -= absorbed;

                    if (blocking && isProjectile && source.getDirectEntity() != null) {
                        float kb = shieldEntry.getFloat("knockback", 0.2F);
                        if (kb > 0.0F) {
                            Entity direct = source.getDirectEntity();
                            Vec3 away = direct.position().subtract(entity.position());
                            if (away.lengthSqr() > 1e-6) {
                                away = away.normalize();
                                direct.push(away.x * kb, Math.max(0.1, away.y * kb), away.z * kb);
                                direct.hurtMarked = true;
                            }
                            if (source.getEntity() instanceof LivingEntity attacker && attacker != entity) {
                                Vec3 aDiff = attacker.position().subtract(entity.position());
                                Vec3 aDir = aDiff.lengthSqr() > 1e-6 ? aDiff.normalize() : entity.getLookAngle();
                                attacker.push(aDir.x * kb, 0.2, aDir.z * kb);
                                attacker.hurtMarked = true;
                            }
                        }
                    }

                    float newShieldDmg = Mth.clamp(data.getFloat("fiskheroes:shield_damage") + (absorbed / shieldHealth), 0.0F, 1.0F);
                    data.setFloat("fiskheroes:shield_damage", newShieldDmg);
                    data.set("fiskheroes:ticks_since_shield_damaged", (short) 0);
                    if (!entity.level().isClientSide) {
                        ModNetworking.dispatchModifierSound(entity, shieldEntry, "DEFLECT", false);
                        if (newShieldDmg >= 1.0F) {
                            data.setBool("fiskheroes:shield", false);
                            data.setBool("fiskheroes:shield_blocking", false);
                            data.setFloat("fiskheroes:shield_damage", 0.0F);
                            data.set("fiskheroes:shield_cooldown", (short) cooldownTicks);
                            ModNetworking.dispatchModifierSound(entity, shieldEntry, "DISARM", false);
                            ModNetworking.syncToTracking(entity);
                        }
                    }
                }
            }

            // Resistance / Weakness / Fire Resistance / Thorns modifiers (exposing melee profile types if present)
            final float[] amountRef = {amount};
            final DamageProfile activeMelee = meleeProfile;
            Runnable evalModifiers = () -> {
                for (ModifierEntry entry : hero.getEnabledModifiers(entity)) {
                    if (entry.modifier == Modifier.DAMAGE_RESISTANCE) {
                        String dt = entry.getString("damageType", "");
                        if (matchesDamageType(source, dt)) {
                            float factor = entry.getFloat("factor", 0.5F);
                            amountRef[0] *= Math.max(0.0F, 1.0F - factor);
                        }
                    } else if (entry.modifier == Modifier.DAMAGE_WEAKNESS) {
                        String dt = entry.getString("damageType", "");
                        if (matchesDamageType(source, dt)) {
                            amountRef[0] *= entry.getFloat("factor", 2.0F);
                        }
                    } else if (entry.modifier == Modifier.FIRE_RESISTANCE && source.is(DamageTypeTags.IS_FIRE)) {
                        amountRef[0] *= 0.5F;
                    } else if (entry.modifier == Modifier.FIRE_WEAKNESS && source.is(DamageTypeTags.IS_FIRE)) {
                        amountRef[0] *= 2.0F;
                    } else if (entry.modifier == Modifier.THORNS) {
                        Entity attacker = source.getDirectEntity();
                        if (attacker instanceof LivingEntity livingAttacker && attacker != entity) {
                            float factor = entry.getFloat("factor", 0.25F);
                            livingAttacker.hurt(entity.damageSources().thorns(entity), Math.max(1.0F, amountRef[0] * factor));
                        }
                    }
                }
            };
            if (activeMelee != null && DamageProfile.getActiveDamageTypes().isEmpty()) {
                DamageProfile.runWithTypes(activeMelee, evalModifiers);
            } else {
                evalModifiers.run();
            }
            amount = amountRef[0];

            if (!entity.level().isClientSide && amount > 0.0F) {
                ModNetworking.dispatchHeroSound(entity, hero, "HURT");
            }
        }

        event.setNewDamage(Math.max(0.0F, amount));
    }

    @SubscribeEvent
    public void onLivingJump(LivingEvent.LivingJumpEvent event) {
        LivingEntity entity = event.getEntity();
        HeroIteration iter = HeroTracker.iter(entity);
        if (iter == null) return;
        Hero hero = iter.hero;
        if (entity.isSprinting()) {
            ModifierEntry leap = hero.getEnabledModifier(entity, Modifier.LEAPING);
            if (leap != null) {
                float[] amt = leap.getFloatArray("leapAmount", new float[]{1.5F, 0.2F});
                float forward = amt.length > 0 ? amt[0] : 1.5F;
                float up = amt.length > 1 ? amt[1] : 0.2F;
                Vec3 lookHoriz = new Vec3(entity.getLookAngle().x, 0.0, entity.getLookAngle().z);
                if (lookHoriz.lengthSqr() > 1e-4) {
                    lookHoriz = lookHoriz.normalize();
                    Vec3 m = entity.getDeltaMovement();
                    entity.setDeltaMovement(m.x + lookHoriz.x * forward * 0.45, m.y + up, m.z + lookHoriz.z * forward * 0.45);
                    entity.hurtMarked = true;
                } else if (up != 0.0F) {
                    Vec3 m = entity.getDeltaMovement();
                    entity.setDeltaMovement(m.x, m.y + up, m.z);
                    entity.hurtMarked = true;
                }
                if (!entity.level().isClientSide) {
                    ModNetworking.dispatchModifierSound(entity, leap, "LEAP", false);
                }
            }
        }
        if (!entity.level().isClientSide) {
            ModNetworking.dispatchHeroSound(entity, hero, "JUMP");
        }
    }

    @SubscribeEvent
    public void onLivingFall(LivingFallEvent event) {
        LivingEntity entity = event.getEntity();
        Hero hero = HeroTracker.get(entity);
        if (hero == null) return;

        HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
        if (data.getBool("fiskheroes:flying") || data.getBool("fiskheroes:intangible") || data.getBool("fiskheroes:gliding")) {
            event.setCanceled(true);
            return;
        }
        double fallRes = hero.getAttributeProfile(entity).compute(ArmorAttribute.FALL_RESISTANCE, 0.0, hero.getEffectiveTier(entity));
        fallRes += HeroPowerEngine.getAugmentTrackLevel(entity, 4) * 1.5;
        if (fallRes > 0.0) {
            float reducedDist = (float) Math.max(0.0, event.getDistance() - fallRes * 2.5);
            event.setDistance(reducedDist);
        }
    }

    private static double computeAverageArmorDurabilityFraction(LivingEntity entity) {
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        double sum = 0.0;
        int count = 0;
        for (EquipmentSlot slot : slots) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!stack.isEmpty() && stack.isDamageableItem() && stack.getMaxDamage() > 0) {
                double remaining = Math.max(0.0, stack.getMaxDamage() - stack.getDamageValue());
                sum += remaining / stack.getMaxDamage();
                count++;
            }
        }
        return count > 0 ? Math.min(1.0, Math.max(0.0, sum / count)) : 1.0;
    }

    private static boolean matchesDamageType(DamageSource source, String fiskDamageType) {
        if (fiskDamageType == null || fiskDamageType.isEmpty()) return false;
        String upper = fiskDamageType.toUpperCase(Locale.ROOT);
        if (DamageProfile.getActiveDamageTypes().contains(upper)) {
            return true;
        }
        return switch (upper) {
            case "FIRE", "HELLFIRE" -> source.is(DamageTypeTags.IS_FIRE);
            case "EXPLOSION" -> source.is(DamageTypeTags.IS_EXPLOSION);
            case "BULLET", "SHURIKEN" -> source.is(DamageTypeTags.IS_PROJECTILE);
            case "ELECTRICITY" -> source.is(DamageTypeTags.IS_LIGHTNING);
            case "COLD", "ICE" -> source.is(DamageTypeTags.IS_FREEZING);
            case "CACTUS" -> source.is(DamageTypes.CACTUS);
            case "THORNS" -> source.is(DamageTypes.THORNS);
            case "WATER" -> source.is(DamageTypeTags.IS_DROWNING);
            case "SOUND", "SOUND_BLAST", "SHOCKWAVE" -> source.is(DamageTypes.SONIC_BOOM) || source.is(DamageTypeTags.IS_EXPLOSION);
            case "MAGIC", "ENERGY", "RADIATION", "GAMMA", "OMEGA", "HOLY", "FEAR" ->
                    source.is(DamageTypeTags.WITCH_RESISTANT_TO) || source.is(DamageTypeTags.IS_LIGHTNING);
            case "KRYPTONITE", "BLUE_KRYPTONITE", "ETERNIUM", "MINERAL" ->
                    source.is(DamageTypes.MAGIC) || source.is(DamageTypes.WITHER);
            case "BLUNT", "SHARP", "ADAMANTIUM", "HULK", "SAITAMA" ->
                    !source.is(DamageTypeTags.IS_PROJECTILE) && !source.is(DamageTypeTags.IS_FIRE) && !source.is(DamageTypeTags.IS_EXPLOSION);
            default -> false;
        };
    }
}
