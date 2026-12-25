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

/**
 * 1:1 port of FiskHeroes 1.7.10 {@code TickrateHandler} + {@code SpeedsterHelper#areAllPlayersSlowMotion}
 * powered by Minecraft 1.21.1's native {@link ServerTickRateManager}.
 */
public final class SlowMotionHandler {
    public static final float NORMAL_TICKRATE = 20.0F;
    public static final float SLOW_TICKRATE = 4.0F;

    private static boolean slowMoActive = false;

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
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            Hero hero = HeroTracker.get(player);
            if (hero == null || !hero.hasEnabledModifier(player, Modifier.SLOW_MOTION)) continue;
            HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
            if (!data.getBool("fiskheroes:slow_motion")) continue;

            AABB area = player.getBoundingBox().inflate(18.0);
            for (Mob mob : player.level().getEntitiesOfClass(Mob.class, area, Mob::isAlive)) {
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 4, false, false));
            }
            for (Projectile proj : player.level().getEntitiesOfClass(Projectile.class, area, Projectile::isAlive)) {
                if (!proj.getTags().contains("fiskheroes_slowed_tick")) {
                    proj.setDeltaMovement(proj.getDeltaMovement().scale(0.35));
                    proj.hurtMarked = true;
                    proj.addTag("fiskheroes_slowed_tick");
                }
            }
        }
    }

    public static void reset(MinecraftServer server) {
        if (slowMoActive && server != null) {
            ServerTickRateManager mgr = server.tickRateManager();
            if (Math.abs(mgr.tickrate() - NORMAL_TICKRATE) > 0.01F) {
                mgr.setTickRate(NORMAL_TICKRATE);
            }
        }
        slowMoActive = false;
    }
}
