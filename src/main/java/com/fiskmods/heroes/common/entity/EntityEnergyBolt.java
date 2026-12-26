package com.fiskmods.heroes.common.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class EntityEnergyBolt extends ThrowableProjectile {
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(EntityEnergyBolt.class, EntityDataSerializers.INT);

    private float damage = 10.0F;
    private float knockback = 0.6F;
    private boolean explosive = false;
    private boolean exploded = false;

    public EntityEnergyBolt(EntityType<? extends EntityEnergyBolt> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public EntityEnergyBolt(Level level, LivingEntity shooter, float damage, int rgbColor, boolean explosive) {
        super(ModEntities.ENERGY_BOLT.get(), shooter, level);
        this.damage = damage;
        this.explosive = explosive;
        this.setColor(rgbColor);
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(COLOR, 0x33DDFF);
    }

    public int getColor() {
        return entityData.get(COLOR);
    }

    public void setColor(int rgb) {
        entityData.set(COLOR, rgb);
    }

    public void setKnockback(float kb) {
        this.knockback = kb;
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0;
    }

    @Override
    public void tick() {
        super.tick();
        if (tickCount > 60) {
            discard();
            return;
        }
        if (level() instanceof ServerLevel sl && tickCount % 2 == 0) {
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY(), getZ(), 1, 0.04, 0.04, 0.04, 0.0);
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        Entity target = result.getEntity();
        Entity owner = getOwner();
        if (target == owner) return;
        if (!level().isClientSide) {
            if (target instanceof LivingEntity living) {
                living.invulnerableTime = 0;
            }
            target.hurt(damageSources().indirectMagic(this, owner), damage);
            if (knockback > 0.0F) {
                Vec3 dir = getDeltaMovement();
                if (dir.lengthSqr() > 1e-4) {
                    Vec3 norm = dir.normalize();
                    target.push(norm.x * knockback, 0.2, norm.z * knockback);
                    target.hurtMarked = true;
                }
            }
            triggerExplosion();
        }
    }

    private void triggerExplosion() {
        if (explosive && !exploded && !level().isClientSide) {
            exploded = true;
            level().explode(this, getX(), getY(), getZ(), 1.5F, Level.ExplosionInteraction.NONE);
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!level().isClientSide) {
            triggerExplosion();
            if (level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.FLASH, getX(), getY(), getZ(), 1, 0, 0, 0, 0);
            }
            discard();
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Damage", damage);
        tag.putFloat("Knockback", knockback);
        tag.putBoolean("Explosive", explosive);
        tag.putInt("Color", getColor());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Damage")) damage = tag.getFloat("Damage");
        if (tag.contains("Knockback")) knockback = tag.getFloat("Knockback");
        explosive = tag.getBoolean("Explosive");
        if (tag.contains("Color")) setColor(tag.getInt("Color"));
    }
}
