package com.fiskmods.heroes.common.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.UUID;

/**
 * Expanding translucent Shadow Dome that blinds, darkens, and slows all entities inside
 * its radius except its owner for 160 ticks (8 seconds).
 */
public class EntityShadowDome extends Entity {
    public static final int MAX_LIFE_TICKS = 160;
    public static final float DEFAULT_RADIUS = 9.0F;
    public static final int DEFAULT_COLOR = 0x110022;

    private static final EntityDataAccessor<Float> RADIUS =
            SynchedEntityData.defineId(EntityShadowDome.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> COLOR =
            SynchedEntityData.defineId(EntityShadowDome.class, EntityDataSerializers.INT);

    private UUID ownerUuid;
    private int lifeTicks = MAX_LIFE_TICKS;

    public EntityShadowDome(EntityType<? extends EntityShadowDome> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public EntityShadowDome(Level level, double x, double y, double z, LivingEntity owner) {
        this(level, x, y, z, owner, DEFAULT_RADIUS, DEFAULT_COLOR);
    }

    public EntityShadowDome(Level level, double x, double y, double z, LivingEntity owner, float radius, int color) {
        this(ModEntities.SHADOW_DOME.get(), level);
        setPos(x, y, z);
        if (owner != null) {
            this.ownerUuid = owner.getUUID();
        }
        setRadius(radius);
        setColor(color);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(RADIUS, DEFAULT_RADIUS);
        builder.define(COLOR, DEFAULT_COLOR);
    }

    public float getRadius() {
        return entityData.get(RADIUS);
    }

    public void setRadius(float radius) {
        entityData.set(RADIUS, Math.max(1.0F, radius));
    }

    public int getColor() {
        return entityData.get(COLOR);
    }

    public void setColor(int color) {
        entityData.set(COLOR, color);
    }

    public void setOwner(LivingEntity owner) {
        this.ownerUuid = owner != null ? owner.getUUID() : null;
    }

    public void setOwnerUuid(UUID ownerUuid) {
        this.ownerUuid = ownerUuid;
    }

    public UUID getOwnerUuid() {
        return ownerUuid;
    }

    public int getLifeTicks() {
        return lifeTicks;
    }

    public void setLifeTicks(int lifeTicks) {
        this.lifeTicks = Math.max(20, lifeTicks);
    }

    public void configure(float radius, int durationTicks) {
        setRadius(radius);
        setLifeTicks(durationTicks);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (tickCount >= lifeTicks) {
            if (!level().isClientSide) {
                discard();
            }
            return;
        }

        if (!level().isClientSide && tickCount % 10 == 0) {
            float radius = getRadius();
            double radiusSq = radius * radius;
            AABB box = new AABB(
                    getX() - radius, getY() - radius, getZ() - radius,
                    getX() + radius, getY() + radius, getZ() + radius
            );
            List<LivingEntity> victims = level().getEntitiesOfClass(LivingEntity.class, box,
                    e -> e.isAlive() && (ownerUuid == null || !ownerUuid.equals(e.getUUID()))
                            && e.distanceToSqr(this) <= radiusSq);
            for (LivingEntity target : victims) {
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, true, false, true));
                target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, true, false, true));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, true, false, true));
            }
            if (level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 1.0, getZ(), 6,
                        radius * 0.4, radius * 0.25, radius * 0.4, 0.01);
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("OwnerUUID")) ownerUuid = tag.getUUID("OwnerUUID");
        if (tag.contains("Radius")) setRadius(tag.getFloat("Radius"));
        if (tag.contains("Color")) setColor(tag.getInt("Color"));
        if (tag.contains("LifeTicks")) lifeTicks = tag.getInt("LifeTicks");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (ownerUuid != null) tag.putUUID("OwnerUUID", ownerUuid);
        tag.putFloat("Radius", getRadius());
        tag.putInt("Color", getColor());
        tag.putInt("LifeTicks", lifeTicks);
    }
}
