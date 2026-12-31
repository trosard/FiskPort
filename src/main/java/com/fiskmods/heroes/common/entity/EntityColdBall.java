package com.fiskmods.heroes.common.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public class EntityColdBall extends ThrowableProjectile {
    private float damage = 7.0F;
    private boolean grenade = false;
    private float freezeRadius = 3.5F;

    public EntityColdBall(EntityType<? extends EntityColdBall> type, Level level) {
        super(type, level);
    }

    public EntityColdBall(Level level, LivingEntity shooter, float damage) {
        this(level, shooter, damage, false);
    }

    public EntityColdBall(Level level, LivingEntity shooter, float damage, boolean grenade) {
        super(ModEntities.COLD_BALL.get(), shooter, level);
        this.damage = damage;
        this.grenade = grenade;
    }

    public boolean isGrenade() {
        return grenade;
    }

    public void setGrenade(boolean grenade) {
        this.grenade = grenade;
    }

    public float getFreezeRadius() {
        return freezeRadius;
    }

    public void setFreezeRadius(float freezeRadius) {
        this.freezeRadius = Math.max(1.0F, freezeRadius);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected double getDefaultGravity() {
        return 0.015;
    }

    @Override
    public void tick() {
        super.tick();
        if (tickCount > 60) {
            discard();
            return;
        }
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY(), getZ(), 2, 0.08, 0.08, 0.08, 0.01);
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        Entity target = result.getEntity();
        if (target == getOwner()) return;
        if (!level().isClientSide) {
            target.hurt(freezeDamageSource(), damage);
            target.setTicksFrozen(Math.min(300, target.getTicksFrozen() + 140));
            if (target instanceof LivingEntity living) {
                living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 3));
            }
        }
    }

    private DamageSource freezeDamageSource() {
        return new DamageSource(
                level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.FREEZE),
                this, getOwner());
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!level().isClientSide) {
            BlockPos center = blockPosition();
            int iceR = grenade ? 2 : 1;
            for (BlockPos p : BlockPos.betweenClosed(center.offset(-iceR, -1, -iceR), center.offset(iceR, 1, iceR))) {
                if (level().getBlockState(p).is(Blocks.WATER) && level().getFluidState(p).isSource()) {
                    level().setBlockAndUpdate(p, Blocks.FROSTED_ICE.defaultBlockState());
                }
            }
            if (grenade) {
                Entity owner = getOwner();
                DamageSource freezeSrc = freezeDamageSource();
                for (LivingEntity living : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(freezeRadius))) {
                    if (living == owner) continue;
                    living.hurt(freezeSrc, damage * 0.85F);
                    living.setTicksFrozen(Math.min(300, living.getTicksFrozen() + 180));
                    living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 3));
                }
            }
            if (level() instanceof ServerLevel sl) {
                int count = grenade ? 40 : 16;
                double spread = grenade ? freezeRadius * 0.45 : 0.4;
                sl.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY(), getZ(), count, spread, spread * 0.7, spread, 0.06);
            }
            discard();
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Damage", damage);
        tag.putBoolean("Grenade", grenade);
        tag.putFloat("FreezeRadius", freezeRadius);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Damage")) damage = tag.getFloat("Damage");
        grenade = tag.getBoolean("Grenade");
        if (tag.contains("FreezeRadius")) freezeRadius = tag.getFloat("FreezeRadius");
    }
}
