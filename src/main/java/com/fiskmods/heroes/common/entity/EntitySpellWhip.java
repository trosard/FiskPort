package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.UUID;

/**
 * Persistent glowing Eldritch Whip tethered from caster to hooked entity/point.
 * Halves victim horizontal velocity, deals periodic burn ticks, and exposes {@link #yankTarget()}.
 */
public class EntitySpellWhip extends ThrowableProjectile {
    private static final EntityDataAccessor<Optional<UUID>> CASTER_UUID =
            SynchedEntityData.defineId(EntitySpellWhip.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> CASTER_ID =
            SynchedEntityData.defineId(EntitySpellWhip.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TARGET_ID =
            SynchedEntityData.defineId(EntitySpellWhip.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> WHIP_PULL =
            SynchedEntityData.defineId(EntitySpellWhip.class, EntityDataSerializers.FLOAT);

    private DamageProfile damageProfile = new DamageProfile(5.0F);
    private DamageProfile burnProfile = new DamageProfile(2.0F);
    private int burnFrequency = 10;
    public float stretch = 0.0F;
    public float prevStretch = 0.0F;
    public float whipPull = 0.0F;
    public float prevWhipPull = 0.0F;

    public EntitySpellWhip(EntityType<? extends EntitySpellWhip> type, Level level) {
        super(type, level);
        this.noCulling = true;
    }

    public EntitySpellWhip(Level level, LivingEntity caster) {
        this(level, caster, null, null, 10);
    }

    public EntitySpellWhip(Level level, LivingEntity caster, DamageProfile impactDamage,
                           DamageProfile burnDamage, int burnFrequency) {
        super(ModEntities.SPELL_WHIP.get(), caster, level);
        this.noCulling = true;
        if (caster != null) {
            setCaster(caster);
        }
        if (impactDamage != null) {
            this.damageProfile = impactDamage;
        }
        if (burnDamage != null) {
            this.burnProfile = burnDamage;
        }
        this.burnFrequency = Math.max(1, burnFrequency);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(CASTER_UUID, Optional.empty());
        builder.define(CASTER_ID, -1);
        builder.define(TARGET_ID, -1);
        builder.define(WHIP_PULL, 0.0F);
    }

    @Override
    protected double getDefaultGravity() {
        return 0.025;
    }

    @Override
    public boolean isOnFire() {
        return false;
    }

    public void setCaster(LivingEntity caster) {
        if (caster != null) {
            entityData.set(CASTER_UUID, Optional.of(caster.getUUID()));
            entityData.set(CASTER_ID, caster.getId());
            setOwner(caster);
        } else {
            entityData.set(CASTER_UUID, Optional.empty());
            entityData.set(CASTER_ID, -1);
        }
    }

    public int getCasterId() {
        return entityData.get(CASTER_ID);
    }

    public UUID getCasterUuid() {
        return entityData.get(CASTER_UUID).orElse(null);
    }

    public LivingEntity getCaster() {
        int id = getCasterId();
        if (id >= 0) {
            Entity e = level().getEntity(id);
            if (e instanceof LivingEntity le) return le;
        }
        UUID uuid = getCasterUuid();
        if (uuid != null) {
            if (level() instanceof ServerLevel sl) {
                Entity e = sl.getEntity(uuid);
                if (e instanceof LivingEntity le) {
                    entityData.set(CASTER_ID, le.getId());
                    return le;
                }
            }
            return level().getPlayerByUUID(uuid);
        }
        Entity owner = getOwner();
        return owner instanceof LivingEntity le ? le : null;
    }

    public int getTargetId() {
        return entityData.get(TARGET_ID);
    }

    public void setTargetId(int targetId) {
        entityData.set(TARGET_ID, targetId);
    }

    public Entity getTarget() {
        int id = getTargetId();
        return id >= 0 ? level().getEntity(id) : null;
    }

    public float getWhipPull() {
        return entityData.get(WHIP_PULL);
    }

    private void setWhipPull(float pull) {
        this.whipPull = pull;
        entityData.set(WHIP_PULL, pull);
    }

    public DamageProfile getDamageProfile() {
        return damageProfile;
    }

    public void setDamageProfile(DamageProfile profile) {
        this.damageProfile = profile != null ? profile : new DamageProfile(5.0F);
    }

    public DamageProfile getBurnProfile() {
        return burnProfile;
    }

    public void setBurnProfile(DamageProfile profile) {
        this.burnProfile = profile != null ? profile : new DamageProfile(2.0F);
    }

    public int getBurnFrequency() {
        return burnFrequency;
    }

    public void setBurnFrequency(int burnFrequency) {
        this.burnFrequency = Math.max(1, burnFrequency);
    }

    /**
     * Yanks the bound target toward the caster. Intended to be invoked when the caster swings/attacks.
     */
    public void yankTarget() {
        LivingEntity caster = getCaster();
        Entity hooked = getTarget();
        if (caster == null || hooked == null || !hooked.isAlive()) {
            return;
        }
        Vec3 diff = caster.position().subtract(hooked.position());
        double dist = diff.length();
        if (dist > 0.05) {
            Vec3 norm = diff.scale(1.0 / dist);
            hooked.setDeltaMovement(hooked.getDeltaMovement().add(norm.x * 2.0, norm.y * 0.5 + 0.15, norm.z * 2.0));
            hooked.hurtMarked = true;
        }
        if (!level().isClientSide && getWhipPull() == 0.0F) {
            setWhipPull(0.25F);
        }
    }

    private LivingEntity filterDuplicate(LivingEntity caster) {
        if (caster instanceof EntitySpellDuplicate dup && dup.getOwnerUuid() != null) {
            if (level() instanceof ServerLevel sl) {
                Entity owner = sl.getEntity(dup.getOwnerUuid());
                if (owner instanceof LivingEntity le) return le;
            }
            LivingEntity p = level().getPlayerByUUID(dup.getOwnerUuid());
            if (p != null) return p;
        }
        return caster;
    }

    @Override
    public void tick() {
        this.prevStretch = this.stretch;
        this.prevWhipPull = this.whipPull;
        this.whipPull = getWhipPull();

        LivingEntity caster = getCaster();
        Entity hooked = getTarget();
        if (hooked != null && this.stretch < 1.0F) {
            this.stretch = Math.min(1.0F, this.stretch + 0.5F);
        }

        if (this.whipPull >= 1.0F || caster == null) {
            if (!level().isClientSide) discard();
            return;
        }

        if (this.whipPull > 0.0F || (caster.swinging && tickCount > 10)) {
            if (caster.swinging && hooked != null) {
                yankTarget();
            }
            float nextPull = Math.min(1.0F, this.whipPull + 0.25F);
            if (!level().isClientSide) {
                setWhipPull(nextPull);
            } else {
                this.whipPull = nextPull;
            }
        }

        if (!level().isClientSide) {
            if (hooked != null) {
                if (hooked.isAlive()) {
                    if (tickCount % burnFrequency == 0) {
                        if (hooked instanceof LivingEntity living) {
                            living.invulnerableTime = 0;
                        }
                        LivingEntity sourceCaster = filterDuplicate(caster);
                        burnProfile.apply(hooked, sourceCaster, damageSources().indirectMagic(this, sourceCaster), 1.0F);
                    }
                    Vec3 v = hooked.getDeltaMovement();
                    hooked.setDeltaMovement(v.x * 0.5, v.y, v.z * 0.5);
                    hooked.hurtMarked = true;
                } else {
                    setTargetId(-1);
                }
            }

            HeroEntityData casterData = caster.getData(ModAttachments.HERO_DATA);
            boolean shieldBlocking = casterData.getBool("fiskheroes:shield_blocking");
            if (!caster.isAlive() || distanceToSqr(caster) > 1024.0 || shieldBlocking) {
                retract();
                return;
            }
        }

        if (hooked != null && hooked.isAlive()) {
            this.noPhysics = true;
            setDeltaMovement(Vec3.ZERO);
            setPos(hooked.getX(), hooked.getY() + hooked.getBbHeight() * 0.5, hooked.getZ());
            baseTick();
            return;
        }

        super.tick();
        if (!level().isClientSide && tickCount > 120) {
            retract();
        }
    }

    public void retract() {
        if (!level().isClientSide) {
            if (getWhipPull() == 0.0F) {
                setWhipPull(0.25F);
            }
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (getTargetId() >= 0) return;
        Entity hit = result.getEntity();
        LivingEntity caster = getCaster();
        if (hit == null || hit == caster) return;

        if (!level().isClientSide) {
            if (hit instanceof EntitySpellDuplicate dup && caster != null) {
                UUID dupOwner = dup.getOwnerUuid();
                if (dupOwner != null && dupOwner.equals(caster.getUUID())) return;
                if (caster instanceof EntitySpellDuplicate casterDup
                        && dupOwner != null && dupOwner.equals(casterDup.getOwnerUuid())) {
                    return;
                }
            } else if (caster instanceof EntitySpellDuplicate casterDup
                    && casterDup.getOwnerUuid() != null && casterDup.getOwnerUuid().equals(hit.getUUID())) {
                return;
            }

            setTargetId(hit.getId());
            setDeltaMovement(Vec3.ZERO);
            LivingEntity sourceCaster = filterDuplicate(caster);
            damageProfile.apply(hit, sourceCaster, damageSources().indirectMagic(this, sourceCaster), 1.0F);
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (getTargetId() >= 0) return;
        setDeltaMovement(Vec3.ZERO);
        if (!level().isClientSide) {
            retract();
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        UUID casterUuid = getCasterUuid();
        if (casterUuid != null) tag.putUUID("CasterUUID", casterUuid);
        tag.putInt("TargetId", getTargetId());
        tag.putFloat("WhipPull", getWhipPull());
        tag.putInt("BurnFrequency", burnFrequency);
        if (damageProfile != null) tag.put("DamageProfile", EntityBatarang.saveDamageProfile(damageProfile));
        if (burnProfile != null) tag.put("BurnProfile", EntityBatarang.saveDamageProfile(burnProfile));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("CasterUUID")) {
            entityData.set(CASTER_UUID, Optional.of(tag.getUUID("CasterUUID")));
        }
        if (tag.contains("TargetId")) setTargetId(tag.getInt("TargetId"));
        if (tag.contains("WhipPull")) setWhipPull(tag.getFloat("WhipPull"));
        if (tag.contains("BurnFrequency")) burnFrequency = Math.max(1, tag.getInt("BurnFrequency"));
        if (tag.contains("DamageProfile", Tag.TAG_COMPOUND)) {
            damageProfile = EntityBatarang.loadDamageProfile(tag.getCompound("DamageProfile"));
        }
        if (tag.contains("BurnProfile", Tag.TAG_COMPOUND)) {
            burnProfile = EntityBatarang.loadDamageProfile(tag.getCompound("BurnProfile"));
        }
    }
}
