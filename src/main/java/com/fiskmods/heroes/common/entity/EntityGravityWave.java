package com.fiskmods.heroes.common.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * Short-lived expanding gravity shockwave ring effect (18 ticks).
 */
public class EntityGravityWave extends Entity {
    public static final int MAX_LIFE_TICKS = 18;
    public static final float DEFAULT_RADIUS = 6.0F;
    public static final int DEFAULT_COLOR = 0x9933FF;

    private static final EntityDataAccessor<Float> RADIUS =
            SynchedEntityData.defineId(EntityGravityWave.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> COLOR =
            SynchedEntityData.defineId(EntityGravityWave.class, EntityDataSerializers.INT);

    private int lifeTicks = MAX_LIFE_TICKS;

    public EntityGravityWave(EntityType<? extends EntityGravityWave> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public EntityGravityWave(Level level, double x, double y, double z, float radius) {
        this(level, x, y, z, radius, DEFAULT_COLOR);
    }

    public EntityGravityWave(Level level, double x, double y, double z, float radius, int color) {
        this(ModEntities.GRAVITY_WAVE.get(), level);
        setPos(x, y, z);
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
        entityData.set(RADIUS, Math.max(0.5F, radius));
    }

    public int getColor() {
        return entityData.get(COLOR);
    }

    public void setColor(int color) {
        entityData.set(COLOR, color);
    }

    public int getLifeTicks() {
        return lifeTicks;
    }

    public void setLifeTicks(int lifeTicks) {
        this.lifeTicks = Math.max(1, lifeTicks);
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
        if (tickCount >= lifeTicks && !level().isClientSide) {
            discard();
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("Radius")) setRadius(tag.getFloat("Radius"));
        if (tag.contains("Color")) setColor(tag.getInt("Color"));
        if (tag.contains("LifeTicks")) lifeTicks = tag.getInt("LifeTicks");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("Radius", getRadius());
        tag.putInt("Color", getColor());
        tag.putInt("LifeTicks", lifeTicks);
    }
}
