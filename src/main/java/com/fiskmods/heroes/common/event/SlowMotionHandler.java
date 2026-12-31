package com.fiskmods.heroes.common.event;

import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 1:1 port of FiskHeroes 1.7.10 {@code TickrateHandler} + {@code SpeedsterHelper#areAllPlayersSlowMotion}
 * powered by Minecraft 1.21.1's native {@link ServerTickRateManager}.
 */
public final class SlowMotionHandler {
    public static final float NORMAL_TICKRATE = 20.0F;
    public static final float SLOW_TICKRATE = 4.0F;
    private static final float SLOW_FACTOR = 0.35F;

    private static boolean slowMoActive = false;
    private static final Map<UUID, Projectile> SLOWED_PROJECTILES = new ConcurrentHashMap<>();

    private SlowMotionHandler() {}

    public static boolean areAllPlayersSlowMotion(MinecraftServer server) {
        if (server == null) return false;
        int aliveCount = 0;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            aliveCount++;
            Hero hero = HeroTracker.get(player);
            if (hero == null || !hero.hasEnabledModifier(player, Modifier.SLOW_MOTION)) {
                return false;
            }
            HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
            if (!data.getBool("fiskheroes:slow_motion")) {
                return false;
            }
        }
        return aliveCount > 0;
    }

    public static void updateTickRate(MinecraftServer server) {
        if (server == null) return;
        boolean shouldSlow = areAllPlayersSlowMotion(server);
        ServerTickRateManager mgr = server.tickRateManager();
        if (shouldSlow) {
            if (!slowMoActive) {
                restoreAllSlowedProjectiles();
            }
            slowMoActive = true;
            if (Math.abs(mgr.tickrate() - SLOW_TICKRATE) > 0.01F) {
                mgr.setTickRate(SLOW_TICKRATE);
            }
        } else if (slowMoActive) {
            slowMoActive = false;
            if (Math.abs(mgr.tickrate() - NORMAL_TICKRATE) > 0.01F) {
                mgr.setTickRate(NORMAL_TICKRATE);
            }
        }
    }

    public static boolean isSlowMoActive() {
        return slowMoActive;
    }

    public static void tickLocalSlowMotion(MinecraftServer server) {
        if (server == null || slowMoActive) return;
        Set<UUID> speedsters = new HashSet<>();
        Set<UUID> currentlySlowed = new HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            Hero hero = HeroTracker.get(player);
            if (hero == null || !hero.hasEnabledModifier(player, Modifier.SLOW_MOTION)) continue;
            HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
            if (!data.getBool("fiskheroes:slow_motion")) continue;
            speedsters.add(player.getUUID());
        }

        if (speedsters.isEmpty()) {
            restoreAllSlowedProjectiles();
            return;
        }

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!speedsters.contains(player.getUUID())) continue;
            AABB area = player.getBoundingBox().inflate(18.0);
            for (Mob mob : player.level().getEntitiesOfClass(Mob.class, area, Mob::isAlive)) {
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 4, false, false));
            }
            for (Projectile proj : player.level().getEntitiesOfClass(Projectile.class, area, Projectile::isAlive)) {
                if (proj.getOwner() != null && speedsters.contains(proj.getOwner().getUUID())) {
                    continue;
                }
                UUID id = proj.getUUID();
                currentlySlowed.add(id);
                if (!proj.getTags().contains("fiskheroes_slowed_tick")) {
                    Vec3 vel = proj.getDeltaMovement();
                    proj.getPersistentData().putDouble("fiskheroes_slow_vx", vel.x);
                    proj.getPersistentData().putDouble("fiskheroes_slow_vy", vel.y);
                    proj.getPersistentData().putDouble("fiskheroes_slow_vz", vel.z);
                    proj.setDeltaMovement(vel.scale(SLOW_FACTOR));
                    proj.hurtMarked = true;
                    proj.addTag("fiskheroes_slowed_tick");
                }
                SLOWED_PROJECTILES.put(id, proj);
            }
        }

        Iterator<Map.Entry<UUID, Projectile>> it = SLOWED_PROJECTILES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Projectile> entry = it.next();
            if (!currentlySlowed.contains(entry.getKey())) {
                restoreProjectile(entry.getValue());
                it.remove();
            }
        }
    }

    private static void restoreProjectile(Projectile proj) {
        if (proj == null || !proj.isAlive()) return;
        if (proj.getTags().contains("fiskheroes_slowed_tick")) {
            proj.removeTag("fiskheroes_slowed_tick");
            var tag = proj.getPersistentData();
            if (tag.contains("fiskheroes_slow_vx")) {
                Vec3 orig = new Vec3(
                        tag.getDouble("fiskheroes_slow_vx"),
                        tag.getDouble("fiskheroes_slow_vy"),
                        tag.getDouble("fiskheroes_slow_vz")
                );
                if (orig.lengthSqr() > 1e-6) {
                    proj.setDeltaMovement(orig);
                    proj.hurtMarked = true;
                }
                tag.remove("fiskheroes_slow_vx");
                tag.remove("fiskheroes_slow_vy");
                tag.remove("fiskheroes_slow_vz");
            } else {
                proj.setDeltaMovement(proj.getDeltaMovement().scale(1.0 / SLOW_FACTOR));
                proj.hurtMarked = true;
            }
        }
    }

    private static void restoreAllSlowedProjectiles() {
        if (SLOWED_PROJECTILES.isEmpty()) return;
        for (Projectile proj : SLOWED_PROJECTILES.values()) {
            restoreProjectile(proj);
        }
        SLOWED_PROJECTILES.clear();
    }

    public static void reset(MinecraftServer server) {
        restoreAllSlowedProjectiles();
        if (slowMoActive && server != null) {
            ServerTickRateManager mgr = server.tickRateManager();
            if (Math.abs(mgr.tickrate() - NORMAL_TICKRATE) > 0.01F) {
                mgr.setTickRate(NORMAL_TICKRATE);
            }
        }
        slowMoActive = false;
    }
}
