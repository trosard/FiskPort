package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Throwable Smoke Pellet ported from Fisk's Superheroes 1.7.10.
 * Spawns an expanding smoke cloud and blinds nearby entities on impact.
 */
public class EntitySmokePellet extends ThrowableProjectile {
    public EntitySmokePellet(EntityType<? extends EntitySmokePellet> type, Level level) {
        super(type, level);
        this.noPhysics = false;
    }

    public EntitySmokePellet(Level level, LivingEntity shooter) {
        super(ModEntities.SMOKE_PELLET.get(), shooter, level);
        this.noPhysics = false;
    }

    public EntitySmokePellet(Level level, double x, double y, double z) {
        super(ModEntities.SMOKE_PELLET.get(), x, y, z, level);
        this.noPhysics = false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected double getDefaultGravity() {
        return 0.025;
    }

    public float getVelocityFactor() {
        return 1.25F;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount > 200) {
            discard();
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!level().isClientSide) {
            Vec3 loc = result.getLocation();
            setPos(loc.x, loc.y, loc.z);
            executeSmokeExplosion(loc.x, loc.y, loc.z);
            discard();
        }
    }

    private void executeSmokeExplosion(double x, double y, double z) {
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y + 0.35, z, 48, 1.8, 1.0, 1.8, 0.025);
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, x, y + 0.25, z, 36, 1.6, 0.9, 1.6, 0.04);
        }
        level().playSound(null, blockPosition(), ModSounds.ENTITY_SMOKEBOMB_FIZZ.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        Entity owner = getOwner();
        double radius = 4.5;
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius))) {
            if (target == owner) continue;
            double dist = target.distanceTo(this);
            if (dist <= radius) {
                int duration = (int) (100 + 60 * (1.0 - dist / radius));
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, duration, 0, false, true, true));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration / 2, 0, false, true, true));
            }
        }
    }
}
