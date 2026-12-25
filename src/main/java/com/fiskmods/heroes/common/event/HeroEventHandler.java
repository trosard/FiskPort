package com.fiskmods.heroes.common.event;

import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.*;
import com.fiskmods.heroes.common.network.ModNetworking;
import com.fiskmods.heroes.pack.HeroPackEngine;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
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
    public void onServerTick(ServerTickEvent.Post event) {
        SlowMotionHandler.updateTickRate(event.getServer());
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
        if (IntangibilityHelper.isIntangible(entity)) {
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

        // Projectile immunity & arrow catching
        if (source.is(DamageTypeTags.IS_PROJECTILE)) {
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

        if (hero != null && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
            data.set("fiskheroes:time_since_damaged", (short) 0);

            float amount = event.getNewDamage();

            // Apply FiskHeroes Tier protection (DAMAGE_REDUCTION)
            if (!source.is(DamageTypeTags.BYPASSES_ARMOR)) {
                Tier tier = hero.getEffectiveTier(entity);
                if (tier != null) {
                    double reduction = Math.min(0.95, Math.max(0.0, tier.getProtection()));
                    amount *= (float) (1.0 - reduction);
                }
            }

            // Shield active & right-click blocking mitigation
            if (hero.hasEnabledModifier(entity, Modifier.SHIELD)) {
                if (data.getBool("fiskheroes:shield_blocking")) {
                    amount *= 0.20F;
                } else if (data.getBool("fiskheroes:shield")) {
                    amount *= 0.65F;
                }
            }

            // Resistance / Weakness / Thorns modifiers
            for (ModifierEntry entry : hero.getEnabledModifiers(entity)) {
                if (entry.modifier == Modifier.DAMAGE_RESISTANCE) {
                    String dt = entry.getString("damageType", "");
                    if (matchesDamageType(source, dt)) {
                        float factor = entry.getFloat("factor", 0.5F);
                        amount *= Math.max(0.0F, 1.0F - factor);
                    }
                } else if (entry.modifier == Modifier.DAMAGE_WEAKNESS) {
                    String dt = entry.getString("damageType", "");
                    if (matchesDamageType(source, dt)) {
                        amount *= entry.getFloat("factor", 2.0F);
                    }
                } else if (entry.modifier == Modifier.FIRE_WEAKNESS && source.is(DamageTypeTags.IS_FIRE)) {
                    amount *= 2.0F;
                } else if (entry.modifier == Modifier.THORNS) {
                    Entity attacker = source.getDirectEntity();
                    if (attacker instanceof LivingEntity livingAttacker && attacker != entity) {
                        float factor = entry.getFloat("factor", 0.25F);
                        livingAttacker.hurt(entity.damageSources().thorns(entity), Math.max(1.0F, amount * factor));
                    }
                }
            }

            event.setNewDamage(Math.max(0.0F, amount));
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
        if (fallRes > 0.0) {
            float reducedDist = (float) Math.max(0.0, event.getDistance() - fallRes * 2.5);
            event.setDistance(reducedDist);
        }
    }

    private static boolean matchesDamageType(DamageSource source, String fiskDamageType) {
        if (fiskDamageType == null || fiskDamageType.isEmpty()) return false;
        return switch (fiskDamageType.toUpperCase(Locale.ROOT)) {
            case "FIRE" -> source.is(DamageTypeTags.IS_FIRE);
            case "EXPLOSION" -> source.is(DamageTypeTags.IS_EXPLOSION);
            case "BULLET", "SHURIKEN" -> source.is(DamageTypeTags.IS_PROJECTILE);
            case "ELECTRICITY" -> source.is(DamageTypeTags.IS_LIGHTNING);
            case "COLD" -> source.is(DamageTypeTags.IS_FREEZING);
            case "MAGIC" -> source.is(DamageTypeTags.WITCH_RESISTANT_TO);
            case "BLUNT", "SHARP" -> !source.is(DamageTypeTags.IS_PROJECTILE) && !source.is(DamageTypeTags.IS_FIRE) && !source.is(DamageTypeTags.IS_EXPLOSION);
            default -> false;
        };
    }
}
