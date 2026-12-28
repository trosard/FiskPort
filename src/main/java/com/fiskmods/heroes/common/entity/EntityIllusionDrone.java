package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.UUID;

/**
 * Autonomous cloaking Mysterio Illusion Drone ported from Fisk's Superheroes 1.7.10.
 * 15 HP flying mob that orbits/pursues its assigned target and fires rapid energy bursts.
 */
public class EntityIllusionDrone extends Mob implements RangedAttackMob, OwnableEntity {
    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID =
            SynchedEntityData.defineId(EntityIllusionDrone.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> TARGET_ID =
            SynchedEntityData.defineId(EntityIllusionDrone.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> FLAGS =
            SynchedEntityData.defineId(EntityIllusionDrone.class, EntityDataSerializers.BYTE);

    private static final byte FLAG_TARGETLESS = 1;
    private static final byte FLAG_SHOOTING = 2;

    private DamageProfile damageProfile = new DamageProfile(2.5F);
    private UUID targetUuid;
    public int cloakTimer = 0;
    public int shootCooldown = 0;
    public int shootTimer = 0;
    public float shootingTimer = 0.0F;
    public float prevShootingTimer = 0.0F;

    public EntityIllusionDrone(EntityType<? extends EntityIllusionDrone> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.noCulling = true;
    }

    public EntityIllusionDrone(Level level, LivingEntity owner, LivingEntity target, DamageProfile profile) {
        this(ModEntities.ILLUSION_DRONE.get(), level);
        if (owner != null) {
            setOwnerUUID(owner.getUUID());
            setPos(owner.getX(), owner.getEyeY() + 0.5, owner.getZ());
        }
        if (target != null) {
            setAssignedTarget(target);
        }
        if (profile != null) {
            this.damageProfile = profile;
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 15.0)
                .add(Attributes.MOVEMENT_SPEED, 0.35)
                .add(Attributes.FLYING_SPEED, 0.45)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER_UUID, Optional.empty());
        builder.define(TARGET_ID, -1);
        builder.define(FLAGS, (byte) 0);
    }

    @Override
    public UUID getOwnerUUID() {
        return entityData.get(OWNER_UUID).orElse(null);
    }

    public void setOwnerUUID(UUID uuid) {
        entityData.set(OWNER_UUID, Optional.ofNullable(uuid));
    }

    @Override
    public LivingEntity getOwner() {
        UUID uuid = getOwnerUUID();
        if (uuid == null) return null;
        if (level() instanceof ServerLevel sl) {
            Entity e = sl.getEntity(uuid);
            if (e instanceof LivingEntity le) return le;
        }
        return level().getPlayerByUUID(uuid);
    }

    public void setAssignedTarget(LivingEntity target) {
        if (target != null) {
            this.targetUuid = target.getUUID();
            entityData.set(TARGET_ID, target.getId());
            setTarget(target);
        } else {
            this.targetUuid = null;
            entityData.set(TARGET_ID, -1);
            setTarget(null);
        }
    }

    public LivingEntity getAssignedTarget() {
        int id = entityData.get(TARGET_ID);
        if (id >= 0) {
            Entity e = level().getEntity(id);
            if (e instanceof LivingEntity le) return le;
        }
        if (targetUuid != null && level() instanceof ServerLevel sl) {
            Entity e = sl.getEntity(targetUuid);
            if (e instanceof LivingEntity le) {
                entityData.set(TARGET_ID, le.getId());
                return le;
            }
        }
        return getTarget();
    }

    public boolean isTargetless() {
        return (entityData.get(FLAGS) & FLAG_TARGETLESS) != 0;
    }

    public void setTargetless(boolean targetless) {
        byte b = entityData.get(FLAGS);
        entityData.set(FLAGS, (byte) (targetless ? (b | FLAG_TARGETLESS) : (b & ~FLAG_TARGETLESS)));
    }

    public boolean isShooting() {
        return (entityData.get(FLAGS) & FLAG_SHOOTING) != 0;
    }

    public void setShooting(boolean shooting) {
        byte b = entityData.get(FLAGS);
        entityData.set(FLAGS, (byte) (shooting ? (b | FLAG_SHOOTING) : (b & ~FLAG_SHOOTING)));
    }

    public DamageProfile getDamageProfile() {
        return damageProfile;
    }

    public void setDamageProfile(DamageProfile profile) {
        this.damageProfile = profile != null ? profile : new DamageProfile(2.5F);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return null;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return null;
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public void aiStep() {
        this.prevShootingTimer = this.shootingTimer;
        if (isShooting()) {
            this.shootingTimer = Math.min(1.0F, this.shootingTimer + 0.25F);
        } else {
            this.shootingTimer = Math.max(0.0F, this.shootingTimer - 0.2F);
        }

        if (isTargetless()) {
            if (++cloakTimer > 10 && !level().isClientSide) {
                discard();
            }
            super.aiStep();
            return;
        }

        if (cloakTimer > 0) cloakTimer--;
        if (shootTimer > 0) shootTimer--;
        else if (shootCooldown > 0) shootCooldown--;

        LivingEntity target = getAssignedTarget();
        if (!level().isClientSide) {
            if (target == null || !target.isAlive()) {
                setTargetless(true);
                setShooting(false);
                super.aiStep();
                return;
            }

            double maxDistSq = 144.0;
            double distSq = distanceToSqr(target);
            boolean canSee = !target.isInvisible() && hasLineOfSight(target);

            if (shootCooldown == 0 && isAlive() && !isShooting() && canSee && distSq < maxDistSq) {
                shootCooldown = 10 + random.nextInt(30);
                shootTimer = 40;
                setShooting(true);
            }
            if (shootTimer == 0 || !isAlive() || !canSee || distSq > maxDistSq) {
                setShooting(false);
            }

            double groundY = findGroundY();
            Vec3 vel = getDeltaMovement();
            double vy = vel.y;
            if (!target.isInvisible()) {
                if (getY() < target.getY() + 0.5) {
                    vy += 0.05;
                } else if (getY() - target.getY() > 2.2 && getY() > groundY + 2.0) {
                    vy -= 0.03;
                }
            }
            if (getY() < groundY + 2.0) {
                vy += 0.02;
            } else {
                vy -= 0.01;
            }

            double tx = target.getX() - getX();
            double tz = target.getZ() - getZ();
            double horizDist = Math.sqrt(tx * tx + tz * tz);
            double vx = vel.x * 0.85;
            double vz = vel.z * 0.85;
            if (horizDist > 6.0) {
                vx += (tx / horizDist) * 0.08;
                vz += (tz / horizDist) * 0.08;
            } else if (horizDist > 0.5) {
                // Orbit smoothly around target
                double orbitAngle = (tickCount % 360) * 0.05;
                vx += (-tz / horizDist) * 0.045 * Math.cos(orbitAngle) + (tx / horizDist) * 0.01;
                vz += (tx / horizDist) * 0.045 * Math.cos(orbitAngle) + (tz / horizDist) * 0.01;
            }
            if (horizontalCollision) {
                vy += 0.1;
            }
            setDeltaMovement(Mth.clamp(vx, -0.45, 0.45), Mth.clamp(vy, -0.35, 0.35), Mth.clamp(vz, -0.45, 0.45));
            hasImpulse = true;

            if (isShooting() && tickCount % 3 == 0) {
                performRangedAttack(target, 1.0F);
            }
        }

        if (target != null && !target.isInvisible()) {
            double dx = target.getX() - getX();
            double dy = (target.getY() + target.getBbHeight() * 0.5) - getEyeY();
            double dz = target.getZ() - getZ();
            double horiz = Math.sqrt(dx * dx + dz * dz);
            float yaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
            float pitch = (float) -(Math.atan2(dy, horiz) * (180.0 / Math.PI));
            setYRot(Mth.wrapDegrees(yaw));
            yBodyRot = getYRot();
            yHeadRot = getYRot();
            setXRot(Mth.wrapDegrees(pitch));
        }

        super.aiStep();
    }

    private double findGroundY() {
        BlockPos.MutableBlockPos mpos = blockPosition().mutable();
        int min = Math.max(level().getMinBuildHeight(), mpos.getY() - 16);
        while (mpos.getY() > min) {
            mpos.setY(mpos.getY() - 1);
            if (!level().isEmptyBlock(mpos)) {
                return mpos.getY() + 1.0;
            }
        }
        return min;
    }

    @Override
    public void performRangedAttack(LivingEntity target, float velocity) {
        if (level().isClientSide || target == null) return;
        Vec3 start = getEyePosition();
        Vec3 end = target.position().add(0, target.getBbHeight() * 0.6, 0);
        HitResult blockHit = level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        boolean clearShot = blockHit.getType() == HitResult.Type.MISS
                || blockHit.getLocation().distanceToSqr(start) >= end.distanceToSqr(start) - 0.5;

        if (clearShot && !(target instanceof EntityIllusionDrone) && target.invulnerableTime < 15) {
            target.invulnerableTime = 0;
            LivingEntity owner = getOwner();
            boolean hit = damageProfile.apply(target, owner, damageSources().mobProjectile(this, owner), 1.0F);
            if (!hit) {
                level().playSound(null, blockPosition(), ModSounds.SUIT_BULLET_DEFLECT.get(), SoundSource.HOSTILE,
                        1.0F, 1.1F - random.nextFloat() * 0.3F);
            }
            if (level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.CRIT, end.x, end.y, end.z, 3, 0.1, 0.1, 0.1, 0.05);
            }
        }
        SoundEvent shootSound = ModSounds.getOrCreateVariable("fiskheroes:mob.illusiondrone.shoot");
        level().playSound(null, blockPosition(), shootSound, SoundSource.HOSTILE,
                2.5F, 1.0F / (random.nextFloat() * 0.3F + 0.7F));
    }

    @Override
    protected int decreaseAirSupply(int currentAir) {
        return currentAir;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        UUID ownerUuid = getOwnerUUID();
        if (ownerUuid != null) tag.putUUID("OwnerUUID", ownerUuid);
        if (targetUuid != null) tag.putUUID("TargetUUID", targetUuid);
        if (damageProfile != null) {
            tag.put("DamageProfile", EntityBatarang.saveDamageProfile(damageProfile));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("OwnerUUID")) setOwnerUUID(tag.getUUID("OwnerUUID"));
        if (tag.hasUUID("TargetUUID")) targetUuid = tag.getUUID("TargetUUID");
        if (tag.contains("DamageProfile", Tag.TAG_COMPOUND)) {
            damageProfile = EntityBatarang.loadDamageProfile(tag.getCompound("DamageProfile"));
        }
    }
}
