package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.damage.DamageProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Bouncing Grenade projectile ported from Fisk's Superheroes 1.7.10.
 * Gravity {@code 0.075}, block bounce restitution {@code 0.3}, 50-tick fuse timer.
 */
public class EntityGrenade extends ThrowableProjectile {
    public static final int DEFAULT_FUSE_TICKS = 50;
    public static final float DEFAULT_RADIUS = 3.0F;
    public static final float BOUNCE_RESTITUTION = 0.3F;

    private static final EntityDataAccessor<Integer> FUSE_TIME =
            SynchedEntityData.defineId(EntityGrenade.class, EntityDataSerializers.INT);

    private DamageProfile damageProfile = new DamageProfile(10.0F);
    private boolean isInstant = false;
    private boolean affectsUser = true;
    private boolean canGrief = true;
    private float radius = DEFAULT_RADIUS;
    private float angle = 0.0F;
    public float spinX = 0.0F;
    public float prevSpinX = 0.0F;
    public float spinY = 0.0F;
    public float prevSpinY = 0.0F;

    public EntityGrenade(EntityType<? extends EntityGrenade> type, Level level) {
        super(type, level);
    }

    public EntityGrenade(Level level, LivingEntity shooter) {
        this(level, shooter, null, false, true, DEFAULT_FUSE_TICKS, DEFAULT_RADIUS);
    }

    public EntityGrenade(Level level, LivingEntity shooter, DamageProfile profile, boolean instant,
                         boolean affectsUser, int fuseTime, float radius) {
        super(ModEntities.GRENADE.get(), shooter, level);
        if (profile != null) {
            this.damageProfile = profile;
        }
        this.isInstant = instant;
        this.affectsUser = affectsUser;
        setFuseTime(fuseTime);
        this.radius = Math.max(0.5F, radius);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(FUSE_TIME, DEFAULT_FUSE_TICKS);
    }

    public int getFuseTime() {
        return entityData.get(FUSE_TIME);
    }

    public void setFuseTime(int fuseTime) {
        entityData.set(FUSE_TIME, Math.max(1, fuseTime));
    }

    public float getRadius() {
        return radius;
    }

    public void setRadius(float radius) {
        this.radius = Math.max(0.5F, radius);
    }

    public boolean isInstant() {
        return isInstant;
    }

    public void setInstant(boolean instant) {
        this.isInstant = instant;
    }

    public boolean affectsUser() {
        return affectsUser;
    }

    public void setAffectsUser(boolean affectsUser) {
        this.affectsUser = affectsUser;
    }

    public boolean canGrief() {
        return canGrief;
    }

    public void setCanGrief(boolean canGrief) {
        this.canGrief = canGrief;
    }

    public DamageProfile getDamageProfile() {
        return damageProfile;
    }

    public void setDamageProfile(DamageProfile profile) {
        this.damageProfile = profile != null ? profile : new DamageProfile(10.0F);
    }

    @Override
    protected double getDefaultGravity() {
        return 0.075;
    }

    public float getVelocityFactor() {
        return 1.75F;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            prevSpinX = spinX;
            prevSpinY = spinY;
            float vel = (float) getDeltaMovement().length();
            spinX -= (float) Math.cos(angle) * vel;
            spinY -= (float) Math.sin(angle) * vel;
        } else {
            if (tickCount % 5 == 0 && level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.15, getZ(), 1, 0.02, 0.02, 0.02, 0.0);
            }
            if (tickCount > getFuseTime()) {
                explode();
            }
        }
    }

    public void explode() {
        if (!level().isClientSide) {
            boolean grief = canGrief && level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
            Level.ExplosionInteraction interaction = grief
                    ? Level.ExplosionInteraction.TNT
                    : Level.ExplosionInteraction.NONE;
            Entity owner = getOwner();
            LivingEntity attacker = owner instanceof LivingEntity le ? le : null;

            if (damageProfile != null) {
                net.minecraft.world.level.ExplosionDamageCalculator calc = new net.minecraft.world.level.ExplosionDamageCalculator() {
                    @Override
                    public boolean shouldDamageEntity(net.minecraft.world.level.Explosion explosion, Entity entity) {
                        return false;
                    }
                };
                level().explode(this, damageSources().explosion(this, owner), calc, getX(), getY(), getZ(), radius, false, interaction);
                AABB box = getBoundingBox().inflate(radius);
                for (Entity entity : level().getEntities(this, box)) {
                    if (!affectsUser && entity == owner) continue;
                    if (entity instanceof LivingEntity living) {
                        double dist = living.distanceTo(this);
                        if (dist <= radius + 0.5) {
                            float scale = Math.max(0.2F, 1.0F - (float) (dist / (radius + 1.0)));
                            damageProfile.apply(living, attacker, damageSources().explosion(this, owner), scale);
                        }
                    }
                }
            } else if (!affectsUser && owner != null) {
                net.minecraft.world.level.ExplosionDamageCalculator calc = new net.minecraft.world.level.ExplosionDamageCalculator() {
                    @Override
                    public boolean shouldDamageEntity(net.minecraft.world.level.Explosion explosion, Entity entity) {
                        return entity != owner;
                    }
                };
                level().explode(this, damageSources().explosion(this, owner), calc, getX(), getY(), getZ(), radius, false, interaction);
            } else {
                level().explode(this, getX(), getY(), getZ(), radius, interaction);
            }
            discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (result.getEntity() == getOwner() && tickCount < 5) return;
        Vec3 loc = result.getLocation();
        setPos(loc.x, loc.y, loc.z);
        if (isInstant && !level().isClientSide) {
            explode();
        } else {
            Vec3 v = getDeltaMovement();
            setDeltaMovement(v.x * -0.25, Math.abs(v.y) * BOUNCE_RESTITUTION, v.z * -0.25);
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (isInstant && !level().isClientSide) {
            Vec3 loc = result.getLocation();
            setPos(loc.x, loc.y, loc.z);
            explode();
            return;
        }

        Vec3 v = getDeltaMovement();
        float velocity = (float) v.length();
        if (velocity > 0.1F) {
            Direction dir = result.getDirection();
            BlockPos pos = result.getBlockPos();
            BlockState state = level().getBlockState(pos);
            if (!state.isAir()) {
                state.entityInside(level(), pos, this);
            }
            if (!state.getCollisionShape(level(), pos).isEmpty()) {
                double nx = dir.getStepX() != 0 ? -v.x * BOUNCE_RESTITUTION : v.x * BOUNCE_RESTITUTION;
                double ny = dir.getStepY() != 0 ? -v.y * BOUNCE_RESTITUTION : v.y * BOUNCE_RESTITUTION;
                double nz = dir.getStepZ() != 0 ? -v.z * BOUNCE_RESTITUTION : v.z * BOUNCE_RESTITUTION;
                setDeltaMovement(nx, ny, nz);
                this.angle += velocity * random.nextFloat() + 1.0F;
                if (!level().isClientSide) {
                    level().playSound(null, pos, SoundEvents.IRON_GOLEM_STEP, SoundSource.PLAYERS, 0.45F, 1.5F);
                }
            }
        } else {
            setDeltaMovement(Vec3.ZERO);
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Instant", isInstant);
        tag.putBoolean("AffectsUser", affectsUser);
        tag.putBoolean("CanGrief", canGrief);
        tag.putInt("FuseTime", getFuseTime());
        tag.putFloat("Radius", radius);
        if (damageProfile != null) {
            tag.put("DamageProfile", EntityBatarang.saveDamageProfile(damageProfile));
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        isInstant = tag.getBoolean("Instant");
        affectsUser = !tag.contains("AffectsUser") || tag.getBoolean("AffectsUser");
        canGrief = !tag.contains("CanGrief") || tag.getBoolean("CanGrief");
        if (tag.contains("FuseTime")) setFuseTime(tag.getInt("FuseTime"));
        if (tag.contains("Radius")) setRadius(tag.getFloat("Radius"));
        if (tag.contains("DamageProfile", Tag.TAG_COMPOUND)) {
            damageProfile = EntityBatarang.loadDamageProfile(tag.getCompound("DamageProfile"));
        }
    }
}
