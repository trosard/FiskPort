package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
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
 * Expanding translucent Shadow Dome matching Fisk's Superheroes 1.7.10 defaults
 * ({@code radius = 24.0F}, {@code duration = 1200} ticks).
 * Dissolves immediately if caster dies, logs out, unequips suit, or toggles lightsout off.
 */
public class EntityShadowDome extends Entity {
    public static final int MAX_LIFE_TICKS = 1200;
    public static final float DEFAULT_RADIUS = 24.0F;
    public static final int DEFAULT_COLOR = 0x110022;

    private static final EntityDataAccessor<Float> RADIUS =
            SynchedEntityData.defineId(EntityShadowDome.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> COLOR =
            SynchedEntityData.defineId(EntityShadowDome.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> CAST_TIMER =
            SynchedEntityData.defineId(EntityShadowDome.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DISSOLVING =
            SynchedEntityData.defineId(EntityShadowDome.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> OWNER_ID =
            SynchedEntityData.defineId(EntityShadowDome.class, EntityDataSerializers.INT);

    private UUID ownerUuid;
    private int lifeTicks = MAX_LIFE_TICKS;
    private float prevCastTimer = 0.0F;

    public EntityShadowDome(EntityType<? extends EntityShadowDome> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    public EntityShadowDome(Level level, double x, double y, double z, LivingEntity owner) {
        this(level, x, y, z, owner, DEFAULT_RADIUS, DEFAULT_COLOR);
    }

    public EntityShadowDome(Level level, double x, double y, double z, LivingEntity owner, float radius, int color) {
        this(ModEntities.SHADOW_DOME.get(), level);
        setPos(x, y, z);
        if (owner != null) {
            this.ownerUuid = owner.getUUID();
            entityData.set(OWNER_ID, owner.getId());
        }
        setRadius(radius);
        setColor(color);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(RADIUS, DEFAULT_RADIUS);
        builder.define(COLOR, DEFAULT_COLOR);
        builder.define(CAST_TIMER, 0.0F);
        builder.define(DISSOLVING, false);
        builder.define(OWNER_ID, -1);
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

    public float getCastTimer() {
        return entityData.get(CAST_TIMER);
    }

    public void setCastTimer(float timer) {
        entityData.set(CAST_TIMER, Mth.clamp(timer, 0.0F, 1.0F));
    }

    public float getCastTimer(float partialTicks) {
        return Mth.lerp(partialTicks, prevCastTimer, getCastTimer());
    }

    public boolean isDissolving() {
        return entityData.get(DISSOLVING);
    }

    public void setDissolving(boolean dissolving) {
        entityData.set(DISSOLVING, dissolving);
    }

    public void setOwner(LivingEntity owner) {
        this.ownerUuid = owner != null ? owner.getUUID() : null;
        entityData.set(OWNER_ID, owner != null ? owner.getId() : -1);
    }

    public int getOwnerId() {
        return entityData.get(OWNER_ID);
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

    private LivingEntity resolveCaster() {
        if (ownerUuid != null && level() instanceof ServerLevel sl) {
            Entity e = sl.getEntity(ownerUuid);
            if (e instanceof LivingEntity le) {
                if (getOwnerId() != le.getId()) {
                    entityData.set(OWNER_ID, le.getId());
                }
                return le;
            }
            return null;
        }
        int id = getOwnerId();
        if (id >= 0) {
            Entity e = level().getEntity(id);
            if (e instanceof LivingEntity le) return le;
        }
        return ownerUuid != null ? level().getPlayerByUUID(ownerUuid) : null;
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
        this.prevCastTimer = getCastTimer();
        float radius = getRadius();
        float step = Math.max(0.02F, 0.5F / Math.max(1.0F, radius));

        if (isDissolving()) {
            if (prevCastTimer <= 0.001F) {
                clearOwnerLightsOut();
                if (!level().isClientSide) {
                    discard();
                }
                return;
            }
            setCastTimer(Math.max(0.0F, prevCastTimer - step * 2.0F));
        } else if (prevCastTimer < 1.0F) {
            setCastTimer(Math.min(1.0F, prevCastTimer + step));
        }

        if (!level().isClientSide) {
            LivingEntity caster = resolveCaster();
            boolean shouldDissolve = tickCount >= lifeTicks;
            if (!shouldDissolve && ownerUuid != null) {
                if (caster == null || !caster.isAlive() || caster.isRemoved()) {
                    shouldDissolve = true;
                } else {
                    Hero hero = HeroTracker.get(caster);
                    if (hero == null || !hero.hasEnabledModifier(caster, Modifier.SHADOWDOME)) {
                        shouldDissolve = true;
                    } else {
                        HeroEntityData cData = caster.getData(ModAttachments.HERO_DATA);
                        if (tickCount > 2 && (!cData.getBool("fiskheroes:lightsout")
                                || (cData.getInt("fiskheroes:lightsout_id") >= 0
                                && cData.getInt("fiskheroes:lightsout_id") != getId()))) {
                            shouldDissolve = true;
                        }
                    }
                }
            }
            if (shouldDissolve) {
                setDissolving(true);
            }

            if (!isDissolving() && tickCount % 10 == 0) {
                double effectiveRadius = radius * Math.min(getCastTimer() * 2.0F, 1.0F);
                double radiusSq = effectiveRadius * effectiveRadius;
                AABB box = new AABB(
                        getX() - effectiveRadius, getY() - effectiveRadius, getZ() - effectiveRadius,
                        getX() + effectiveRadius, getY() + effectiveRadius, getZ() + effectiveRadius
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
                            effectiveRadius * 0.4, effectiveRadius * 0.25, effectiveRadius * 0.4, 0.01);
                }
            }
        }
    }

    private void clearOwnerLightsOut() {
        if (!level().isClientSide) {
            LivingEntity caster = resolveCaster();
            if (caster != null) {
                HeroEntityData cData = caster.getData(ModAttachments.HERO_DATA);
                if (cData.getInt("fiskheroes:lightsout_id") == getId()) {
                    cData.setInt("fiskheroes:lightsout_id", -1);
                    cData.setBool("fiskheroes:lightsout", false);
                }
            }
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        clearOwnerLightsOut();
        super.remove(reason);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("OwnerUUID")) ownerUuid = tag.getUUID("OwnerUUID");
        if (tag.contains("Radius")) setRadius(tag.getFloat("Radius"));
        if (tag.contains("Color")) setColor(tag.getInt("Color"));
        if (tag.contains("CastTimer")) setCastTimer(tag.getFloat("CastTimer"));
        if (tag.contains("Dissolving")) setDissolving(tag.getBoolean("Dissolving"));
        if (tag.contains("LifeTicks")) lifeTicks = tag.getInt("LifeTicks");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (ownerUuid != null) tag.putUUID("OwnerUUID", ownerUuid);
        tag.putFloat("Radius", getRadius());
        tag.putInt("Color", getColor());
        tag.putFloat("CastTimer", getCastTimer());
        tag.putBoolean("Dissolving", isDissolving());
        tag.putInt("LifeTicks", lifeTicks);
    }
}
