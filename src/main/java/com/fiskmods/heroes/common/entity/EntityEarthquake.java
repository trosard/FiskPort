package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Persistent multi-tick Earthquake tremor entity ported from Fisk's Superheroes 1.7.10.
 * Shakes and damages grounded enemies over its radius while spawning surface tremor bursts.
 */
public class EntityEarthquake extends Entity {
    public static final float DEFAULT_RADIUS = 10.0F;
    public static final int DEFAULT_DURATION = 100;

    private static final EntityDataAccessor<Float> RADIUS =
            SynchedEntityData.defineId(EntityEarthquake.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DURATION =
            SynchedEntityData.defineId(EntityEarthquake.class, EntityDataSerializers.INT);

    private UUID casterUuid;
    private DamageProfile damageProfile = new DamageProfile(2.5F);
    private float knockback = 0.6F;

    public EntityEarthquake(EntityType<? extends EntityEarthquake> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public EntityEarthquake(Level level, LivingEntity caster, Vec3 pos, DamageProfile profile,
                            float radius, float knockback, int duration) {
        this(ModEntities.EARTHQUAKE.get(), level);
        if (pos != null) {
            setPos(pos.x, pos.y, pos.z);
        } else if (caster != null) {
            setPos(caster.getX(), caster.getY(), caster.getZ());
        }
        this.casterUuid = caster != null ? caster.getUUID() : null;
        if (profile != null) {
            this.damageProfile = profile;
        }
        setRadius(radius);
        this.knockback = knockback;
        setDuration(duration);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(RADIUS, DEFAULT_RADIUS);
        builder.define(DURATION, DEFAULT_DURATION);
    }

    public float getRadius() {
        return entityData.get(RADIUS);
    }

    public void setRadius(float radius) {
        entityData.set(RADIUS, Math.max(1.0F, radius));
    }

    public int getDuration() {
        return entityData.get(DURATION);
    }

    public void setDuration(int duration) {
        entityData.set(DURATION, Math.max(1, duration));
    }

    public float getKnockback() {
        return knockback;
    }

    public void setKnockback(float knockback) {
        this.knockback = knockback;
    }

    public DamageProfile getDamageProfile() {
        return damageProfile;
    }

    public void setDamageProfile(DamageProfile profile) {
        this.damageProfile = profile != null ? profile : new DamageProfile(2.5F);
    }

    public UUID getCasterUuid() {
        return casterUuid;
    }

    public void setCaster(LivingEntity caster) {
        this.casterUuid = caster != null ? caster.getUUID() : null;
    }

    private LivingEntity resolveCaster() {
        if (casterUuid == null) return null;
        if (level() instanceof ServerLevel sl) {
            Entity e = sl.getEntity(casterUuid);
            return e instanceof LivingEntity le ? le : null;
        }
        return level().getPlayerByUUID(casterUuid);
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
        if (tickCount > getDuration()) {
            if (!level().isClientSide) discard();
            return;
        }

        int interval = random.nextInt(5) + 1;
        if (tickCount % interval != 0) return;

        float radius = getRadius();
        int r = Mth.floor(radius);
        BlockPos center = blockPosition();

        if (!level().isClientSide && level() instanceof ServerLevel sl) {
            BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dz * dz > r * r) continue;
                    for (int dy = -2; dy <= 2; dy++) {
                        mpos.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                        if (!level().isEmptyBlock(mpos.below()) && level().isEmptyBlock(mpos) && random.nextInt(200) == 0) {
                            double px = mpos.getX() + random.nextDouble();
                            double py = mpos.getY() + random.nextDouble() * 0.5;
                            double pz = mpos.getZ() + random.nextDouble();
                            sl.sendParticles(ParticleTypes.EXPLOSION, px, py, pz, 1, 0, 0, 0, 0);
                            level().playSound(null, mpos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS,
                                    0.45F, 1.0F - random.nextFloat() * 0.5F);
                        }
                    }
                }
            }

            LivingEntity caster = resolveCaster();
            AABB box = new AABB(
                    getX() - radius, getY() - radius * 0.5, getZ() - radius,
                    getX() + radius, getY() + radius * 0.5, getZ() + radius
            );
            for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
                if (!target.onGround()) continue;
                Hero hero = HeroTracker.get(target);
                if (hero != null && hero.hasEnabledModifier(target, Modifier.EARTHQUAKE)) continue;
                if (casterUuid != null && casterUuid.equals(target.getUUID())) continue;

                double vx = (random.nextDouble() - 0.5) * knockback;
                double vy = random.nextDouble() * knockback * 0.5;
                double vz = (random.nextDouble() - 0.5) * knockback;
                target.push(vx, vy, vz);
                target.hurtMarked = true;
                target.invulnerableTime = 0;
                damageProfile.apply(target, caster, damageSources().indirectMagic(this, caster), 1.0F);
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("CasterUUID")) casterUuid = tag.getUUID("CasterUUID");
        if (tag.contains("Radius")) setRadius(tag.getFloat("Radius"));
        if (tag.contains("Duration")) setDuration(tag.getInt("Duration"));
        if (tag.contains("Knockback")) knockback = tag.getFloat("Knockback");
        if (tag.contains("DamageProfile", Tag.TAG_COMPOUND)) {
            damageProfile = EntityBatarang.loadDamageProfile(tag.getCompound("DamageProfile"));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (casterUuid != null) tag.putUUID("CasterUUID", casterUuid);
        tag.putFloat("Radius", getRadius());
        tag.putInt("Duration", getDuration());
        tag.putFloat("Knockback", knockback);
        if (damageProfile != null) {
            tag.put("DamageProfile", EntityBatarang.saveDamageProfile(damageProfile));
        }
    }
}
