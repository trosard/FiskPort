package com.fiskmods.heroes.common.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class EntityGrappleHook extends ThrowableProjectile {
    public EntityGrappleHook(EntityType<? extends EntityGrappleHook> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public EntityGrappleHook(Level level, LivingEntity shooter) {
        super(ModEntities.GRAPPLE_HOOK.get(), shooter, level);
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected double getDefaultGravity() {
        return 0.0;
    }

    @Override
    public void tick() {
        super.tick();
        if (tickCount > 45) {
            discard();
            return;
        }
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.CRIT, getX(), getY(), getZ(), 1, 0, 0, 0, 0);
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        Entity owner = getOwner();
        if (target == owner) return;
        if (!level().isClientSide) {
            target.hurt(damageSources().thrown(this, owner), 2.0F);
            if (owner != null && owner.isAlive()) {
                Vec3 pull = result.getLocation().subtract(owner.position());
                double dist = Math.min(48.0, pull.length());
                if (dist > 0.05) {
                    Vec3 vel = pull.normalize().scale(Math.min(2.3, 0.9 + dist * 0.04));
                    owner.setDeltaMovement(vel.x, Math.max(0.55, vel.y + 0.35), vel.z);
                    owner.hurtMarked = true;
                    owner.resetFallDistance();
                }
                level().playSound(null, owner.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.PLAYERS, 1.0F, 1.3F);
            }
            discard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (!level().isClientSide) {
            Entity owner = getOwner();
            if (owner != null && owner.isAlive()) {
                Vec3 hit = result.getLocation();
                Vec3 pull = hit.subtract(owner.position());
                double dist = Math.min(48.0, pull.length());
                Vec3 vel = pull.normalize().scale(Math.min(2.3, 0.9 + dist * 0.04));
                owner.setDeltaMovement(vel.x, Math.max(0.55, vel.y + 0.35), vel.z);
                owner.hurtMarked = true;
                owner.resetFallDistance();
                level().playSound(null, owner.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.PLAYERS, 1.0F, 1.3F);
            }
            discard();
        }
    }
}
