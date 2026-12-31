package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.FiskHeroes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Expanding gravity shockwave ring effect carrying synced custom color and applying
 * persistent timed {@link Attributes#GRAVITY} transient modifiers to hit entities.
 */
public class EntityGravityWave extends Entity {
    public static final int MAX_LIFE_TICKS = 18;
    public static final float DEFAULT_RADIUS = 6.0F;
    public static final int DEFAULT_COLOR = 0x9933FF;
    public static final int DEFAULT_GRAVITY_DURATION = 160;
    public static final ResourceLocation GRAVITY_MODIFIER_ID = FiskHeroes.id("gravity_wave");

    private static final EntityDataAccessor<Float> RADIUS =
            SynchedEntityData.defineId(EntityGravityWave.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> COLOR =
            SynchedEntityData.defineId(EntityGravityWave.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> GRAVITY_MULTIPLIER =
            SynchedEntityData.defineId(EntityGravityWave.class, EntityDataSerializers.FLOAT);

    private int lifeTicks = MAX_LIFE_TICKS;
    private int gravityDuration = DEFAULT_GRAVITY_DURATION;
    private UUID casterUuid;
    private boolean includeCaster = false;
    private boolean applied = false;
    private final Map<UUID, Long> affectedExpiry = new HashMap<>();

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

    public EntityGravityWave(Level level, LivingEntity caster, double x, double y, double z,
                             float radius, float gravityMultiplier, int color, boolean includeCaster, int durationTicks) {
        this(level, x, y, z, radius, color);
        this.casterUuid = caster != null ? caster.getUUID() : null;
        this.includeCaster = includeCaster;
        setGravityMultiplier(gravityMultiplier);
        setGravityDuration(durationTicks);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(RADIUS, DEFAULT_RADIUS);
        builder.define(COLOR, DEFAULT_COLOR);
        builder.define(GRAVITY_MULTIPLIER, 1.0F);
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

    public float getGravityMultiplier() {
        return entityData.get(GRAVITY_MULTIPLIER);
    }

    public void setGravityMultiplier(float multiplier) {
        entityData.set(GRAVITY_MULTIPLIER, Math.max(0.0F, Math.min(4.0F, multiplier)));
    }

    public int getGravityDuration() {
        return gravityDuration;
    }

    public void setGravityDuration(int durationTicks) {
        this.gravityDuration = Math.max(0, durationTicks);
    }

    public int getLifeTicks() {
        return lifeTicks;
    }

    public void setLifeTicks(int lifeTicks) {
        this.lifeTicks = Math.max(1, lifeTicks);
    }

    public void setCaster(LivingEntity caster) {
        this.casterUuid = caster != null ? caster.getUUID() : null;
    }

    public UUID getCasterUuid() {
        return casterUuid;
    }

    public boolean isIncludeCaster() {
        return includeCaster;
    }

    public void setIncludeCaster(boolean includeCaster) {
        this.includeCaster = includeCaster;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    private static final Map<UUID, Long> GLOBAL_GRAVITY_EXPIRY = new java.util.concurrent.ConcurrentHashMap<>();

    private void applyGravityEffect() {
        if (level().isClientSide || applied) return;
        applied = true;
        float mult = getGravityMultiplier();
        if (Math.abs(mult - 1.0F) < 0.001F || gravityDuration <= 0) return;

        float r = getRadius();
        AABB box = getBoundingBox().inflate(r);
        long expiryTick = level().getGameTime() + gravityDuration;
        double delta = mult - 1.0;

        for (LivingEntity living : level().getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
            if (!includeCaster && casterUuid != null && casterUuid.equals(living.getUUID())) {
                continue;
            }
            AttributeInstance inst = living.getAttribute(Attributes.GRAVITY);
            if (inst != null) {
                AttributeModifier mod = new AttributeModifier(
                        GRAVITY_MODIFIER_ID, delta, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
                inst.addOrUpdateTransientModifier(mod);
                affectedExpiry.put(living.getUUID(), expiryTick);
                GLOBAL_GRAVITY_EXPIRY.merge(living.getUUID(), expiryTick, Math::max);
            }
        }
    }

    private void cleanupExpired(boolean forceAll) {
        if (!(level() instanceof ServerLevel sl) || affectedExpiry.isEmpty()) return;
        long now = sl.getGameTime();
        Iterator<Map.Entry<UUID, Long>> it = affectedExpiry.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> entry = it.next();
            UUID id = entry.getKey();
            long globalExp = GLOBAL_GRAVITY_EXPIRY.getOrDefault(id, entry.getValue());
            if (forceAll || now >= entry.getValue()) {
                if (now >= globalExp) {
                    Entity e = sl.getEntity(id);
                    if (e instanceof LivingEntity living) {
                        AttributeInstance inst = living.getAttribute(Attributes.GRAVITY);
                        if (inst != null) {
                            inst.removeModifier(GRAVITY_MODIFIER_ID);
                        }
                    }
                    GLOBAL_GRAVITY_EXPIRY.remove(id);
                }
                it.remove();
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;

        if (tickCount == 1) {
            applyGravityEffect();
        }

        if (!affectedExpiry.isEmpty()) {
            cleanupExpired(false);
        }

        if (tickCount >= lifeTicks && affectedExpiry.isEmpty()) {
            discard();
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        cleanupExpired(true);
        super.remove(reason);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("Radius")) setRadius(tag.getFloat("Radius"));
        if (tag.contains("Color")) setColor(tag.getInt("Color"));
        if (tag.contains("GravityMultiplier")) setGravityMultiplier(tag.getFloat("GravityMultiplier"));
        if (tag.contains("GravityDuration")) gravityDuration = tag.getInt("GravityDuration");
        if (tag.contains("LifeTicks")) lifeTicks = tag.getInt("LifeTicks");
        if (tag.hasUUID("CasterUUID")) casterUuid = tag.getUUID("CasterUUID");
        includeCaster = tag.getBoolean("IncludeCaster");
        applied = tag.getBoolean("Applied");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("Radius", getRadius());
        tag.putInt("Color", getColor());
        tag.putFloat("GravityMultiplier", getGravityMultiplier());
        tag.putInt("GravityDuration", gravityDuration);
        tag.putInt("LifeTicks", lifeTicks);
        if (casterUuid != null) tag.putUUID("CasterUUID", casterUuid);
        tag.putBoolean("IncludeCaster", includeCaster);
        tag.putBoolean("Applied", applied);
    }
}
