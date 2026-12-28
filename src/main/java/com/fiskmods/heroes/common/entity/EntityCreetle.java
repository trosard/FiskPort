package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.config.Rule;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Hostile flying lunar arthropod beetle ported from Fisk's Superheroes 1.7.10.
 * Features size scaling (HP/damage/hitbox), dynamic flight toward targets, pack aggro,
 * Desert Eagle pickup & firing, and custom {@code fiskheroes:mob.creetle.*} sounds.
 */
public class EntityCreetle extends Monster {
    private static final EntityDataAccessor<Byte> FLAGS =
            SynchedEntityData.defineId(EntityCreetle.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SIZE =
            SynchedEntityData.defineId(EntityCreetle.class, EntityDataSerializers.BYTE);

    private static final byte FLAG_FLYING = 1;
    private static final byte FLAG_ANGRY = 2;
    private static final byte FLAG_BOSNIAN = 4;

    public float flightTimer = 0.0F;
    public float prevFlightTimer = 0.0F;
    private int gunCooldown = 0;

    public EntityCreetle(EntityType<? extends EntityCreetle> type, Level level) {
        super(type, level);
        setSize(1);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 16.0)
                .add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.ATTACK_DAMAGE, 2.0)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FLAGS, (byte) 0);
        builder.define(SIZE, (byte) 1);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.25, true));
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.9));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(5, new RandomLookAroundGoal(this));

        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public int getSize() {
        return Math.max(1, entityData.get(SIZE));
    }

    public void setSize(int size) {
        int clamped = Mth.clamp(size, 1, 5);
        entityData.set(SIZE, (byte) clamped);
        refreshDimensions();
        var maxHp = getAttribute(Attributes.MAX_HEALTH);
        if (maxHp != null) {
            maxHp.setBaseValue(16.0 + Math.max((clamped - 1) * 34.0, 0.0));
            setHealth(getMaxHealth());
        }
        var atk = getAttribute(Attributes.ATTACK_DAMAGE);
        if (atk != null) {
            atk.setBaseValue(2.0 * clamped);
        }
        this.xpReward = 10 * clamped;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        if (SIZE.equals(key)) {
            refreshDimensions();
        }
        super.onSyncedDataUpdated(key);
    }

    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        int s = getSize();
        return EntityDimensions.scalable(0.7F * s, 0.35F * s);
    }

    public boolean isFlying() {
        return (entityData.get(FLAGS) & FLAG_FLYING) != 0;
    }

    public void setFlying(boolean flying) {
        byte b = entityData.get(FLAGS);
        entityData.set(FLAGS, (byte) (flying ? (b | FLAG_FLYING) : (b & ~FLAG_FLYING)));
        setNoGravity(flying);
    }

    public boolean isAngry() {
        return (entityData.get(FLAGS) & FLAG_ANGRY) != 0;
    }

    public void setAngry(boolean angry) {
        byte b = entityData.get(FLAGS);
        entityData.set(FLAGS, (byte) (angry ? (b | FLAG_ANGRY) : (b & ~FLAG_ANGRY)));
    }

    public boolean isBosnian() {
        return (entityData.get(FLAGS) & FLAG_BOSNIAN) != 0;
    }

    public void setBosnian(boolean bosnian) {
        byte b = entityData.get(FLAGS);
        entityData.set(FLAGS, (byte) (bosnian ? (b | FLAG_BOSNIAN) : (b & ~FLAG_BOSNIAN)));
    }

    public boolean hasGun() {
        return getMainHandItem().is(ModItems.DESERT_EAGLE.get());
    }

    @Override
    public float getVoicePitch() {
        return 1.0F - 0.3F * (getSize() - 1);
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        if (isFlying()) return false;
        return super.causeFallDamage(fallDistance, multiplier, source);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypes.IN_WALL)) {
            return false;
        }
        boolean hit = super.hurt(source, amount);
        if (hit && !level().isClientSide && source.getEntity() instanceof LivingEntity attacker && attacker != this) {
            setTarget(attacker);
            alertPack(attacker);
        }
        return hit;
    }

    private void alertPack(LivingEntity target) {
        float range = Math.max(24.0F * getSize(), 48.0F);
        AABB box = getBoundingBox().inflate(range);
        for (EntityCreetle ally : level().getEntitiesOfClass(EntityCreetle.class, box)) {
            if (ally != this && !ally.isAngry()) {
                ally.setAngry(true);
                ally.setTarget(target);
            }
        }
    }

    public void attackEntityWithGun(LivingEntity target) {
        if (!level().isClientSide && target != null) {
            float dmg = 8.0F * Rule.DMGMULT_DESERTEAGLE.get();
            EntityBullet bullet = new EntityBullet(level(), this, dmg);
            bullet.setPos(getX(), getEyeY(), getZ());
            Vec3 dir = target.getEyePosition().subtract(bullet.position()).normalize();
            bullet.shoot(dir.x, dir.y, dir.z, 2.8F, Rule.SPREAD_DESERTEAGLE.get());
            level().addFreshEntity(bullet);
            level().playSound(null, blockPosition(), ModSounds.ITEM_GUN_DEAGLE_SHOOT.get(),
                    SoundSource.HOSTILE, 2.5F, 1.0F / (random.nextFloat() * 0.3F + 0.7F));
        }
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, SpawnGroupData spawnData) {
        if (random.nextFloat() < 0.005F) {
            setBosnian(true);
        }
        if (getSize() == 1 && random.nextFloat() < (level.getDifficulty() == Difficulty.HARD ? 0.01F : 0.002F)) {
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.DESERT_EAGLE.get()));
        }
        return super.finalizeSpawn(level, difficulty, spawnType, spawnData);
    }

    @Override
    public void tick() {
        super.tick();
        this.prevFlightTimer = this.flightTimer;
        if (isFlying()) {
            this.flightTimer = Math.min(1.0F, this.flightTimer + 0.125F);
        } else {
            this.flightTimer = Math.max(0.0F, this.flightTimer - 0.125F);
        }

        if (level().isClientSide) {
            if (random.nextInt(18) == 0) {
                level().addParticle(ParticleTypes.GLOW,
                        getX() + (random.nextDouble() - 0.5) * 0.4,
                        getY() + 0.15 + random.nextDouble() * 0.2,
                        getZ() + (random.nextDouble() - 0.5) * 0.4,
                        0.0, 0.01, 0.0);
            }
            return;
        }

        if (gunCooldown > 0) gunCooldown--;

        // Desert Eagle pickup for size-1 Creetles
        if (isAlive() && !hasGun() && getSize() == 1 && tickCount % 10 == 0) {
            for (ItemEntity item : level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(1.0))) {
                if (item.isAlive() && item.getItem().is(ModItems.DESERT_EAGLE.get())) {
                    setItemSlot(EquipmentSlot.MAINHAND, item.getItem().copy());
                    setDropChance(EquipmentSlot.MAINHAND, 2.0F);
                    setPersistenceRequired();
                    take(item, 1);
                    item.discard();
                    break;
                }
            }
        }

        LivingEntity target = getTarget();
        boolean hasTarget = target != null && target.isAlive();
        if (hasTarget != isAngry()) {
            setAngry(hasTarget);
            if (hasTarget) {
                alertPack(target);
            }
        }

        if (hasGun() && hasTarget && gunCooldown <= 0 && hasLineOfSight(target) && distanceToSqr(target) < 900.0) {
            attackEntityWithGun(target);
            gunCooldown = Rule.COOLDOWN_DESERTEAGLE.get() + Math.round((random.nextFloat() - 0.2F) * 10.0F);
        }

        // Dynamic flying behavior
        boolean shouldFly = false;
        if (fallDistance > 1.0F) {
            shouldFly = true;
        } else if (hasTarget && (target.getY() > getY() + 2.0 || !hasLineOfSight(target) || hasGun())) {
            shouldFly = true;
        } else if (isFlying() && !onGround()) {
            shouldFly = true;
        }

        if (shouldFly != isFlying()) {
            setFlying(shouldFly);
        }

        if (isFlying()) {
            fallDistance = 0.0F;
            if (hasTarget) {
                double dx = target.getX() - getX();
                double dy = (target.getY() + target.getBbHeight() * 0.75) - getY();
                double dz = target.getZ() - getZ();
                double horiz = Math.sqrt(dx * dx + dz * dz);
                Vec3 cur = getDeltaMovement();
                double desiredVy = Mth.clamp(dy * 0.12, -0.25, 0.28);
                double vx = cur.x * 0.85;
                double vz = cur.z * 0.85;
                if (horiz > (hasGun() ? 6.0 : 1.5)) {
                    vx += (dx / horiz) * 0.08;
                    vz += (dz / horiz) * 0.08;
                }
                if (horizontalCollision) {
                    desiredVy += 0.12;
                }
                setDeltaMovement(Mth.clamp(vx, -0.4, 0.4), Mth.lerp(0.25, cur.y, desiredVy), Mth.clamp(vz, -0.4, 0.4));
                hasImpulse = true;
                setYRot(Mth.wrapDegrees((float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F));
                yBodyRot = getYRot();
                setXRot(Mth.wrapDegrees((float) -(Math.atan2(dy, Math.max(0.1, horiz)) * (180.0 / Math.PI))));
            } else if (!onGround()) {
                Vec3 cur = getDeltaMovement();
                setDeltaMovement(cur.x, cur.y - 0.01, cur.z);
            }
        }
    }

    @Override
    protected void dropCustomDeathLoot(net.minecraft.server.level.ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        spawnAtLocation(new ItemStack(ModItems.CREETLE_SHELL.get(), 1));
        if (random.nextFloat() < 0.35F) {
            spawnAtLocation(new ItemStack(ModItems.CREETLE_SHELL.get(), 1));
        }
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(ModSounds.getOrCreateVariable("fiskheroes:mob.creetle.step"), 0.15F, 1.0F);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ModSounds.getOrCreateVariable("fiskheroes:mob.creetle.say");
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.getOrCreateVariable("fiskheroes:mob.creetle.hurt");
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.getOrCreateVariable("fiskheroes:mob.creetle.death");
    }

    @Override
    public Component getName() {
        return hasCustomName() ? super.getName() : Component.literal("Creetle");
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (isFlying()) tag.putBoolean("Flying", true);
        if (isBosnian()) tag.putBoolean("Bosnian", true);
        tag.putByte("Size", (byte) getSize());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setFlying(tag.getBoolean("Flying"));
        setBosnian(tag.getBoolean("Bosnian"));
        if (tag.contains("Size")) setSize(tag.getByte("Size"));
    }
}
