package com.fiskmods.heroes.common.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public class EntityFireBlast extends ThrowableProjectile {
    private float damage = 7.0F;
    private float radius = 2.0F;

    public EntityFireBlast(EntityType<? extends EntityFireBlast> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public EntityFireBlast(Level level, LivingEntity shooter, float damage, float radius) {
        super(ModEntities.FIRE_BLAST.get(), shooter, level);
        this.damage = damage;
        this.radius = radius;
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
        if (tickCount > 50) {
            discard();
            return;
        }
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.FLAME, getX(), getY(), getZ(), 2, 0.08, 0.08, 0.08, 0.01);
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        Entity target = result.getEntity();
        if (target == getOwner()) return;
        if (!level().isClientSide) {
            DamageSource src = fireDamageSource();
            target.hurt(src, damage);
            target.igniteForSeconds(5);
        }
    }

    private DamageSource fireDamageSource() {
        return new DamageSource(
                level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.ON_FIRE),
                this, getOwner());
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!level().isClientSide) {
            if (level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.EXPLOSION, getX(), getY(), getZ(), 1, 0, 0, 0, 0);
                sl.sendParticles(ParticleTypes.FLAME, getX(), getY(), getZ(), 12, 0.4, 0.4, 0.4, 0.06);
            }
            if (radius > 1.5F) {
                DamageSource src = fireDamageSource();
                for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius), t -> t != getOwner())) {
                    e.hurt(src, damage * 0.6F);
                    e.igniteForSeconds(3);
                }
            }
            discard();
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Damage", damage);
        tag.putFloat("Radius", radius);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Damage")) damage = tag.getFloat("Damage");
        if (tag.contains("Radius")) radius = tag.getFloat("Radius");
    }
}
