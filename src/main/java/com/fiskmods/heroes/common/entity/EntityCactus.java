package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.config.Rule;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/**
 * Cactus minion summoned by Senor Cactus with 1.7.10 parity:
 * {@code cactusSize} scaling (height/HP/damage), rain healing, slime-style splitting
 * into size-1 on death, idle re-planting into {@code Blocks.CACTUS}, cactus drops,
 * and {@code fiskheroes:mob.cactus.step} footstep sound.
 */
public class EntityCactus extends PathfinderMob {
    public static final int DEFAULT_LIFE_TICKS = 600;

    private static final EntityDataAccessor<Integer> CACTUS_SIZE =
            SynchedEntityData.defineId(EntityCactus.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DONATOR_SUMMONED =
            SynchedEntityData.defineId(EntityCactus.class, EntityDataSerializers.BOOLEAN);

    private UUID ownerUuid;
    private int lifeTicks = DEFAULT_LIFE_TICKS;
    public int idlingTick = 0;

    public EntityCactus(EntityType<? extends EntityCactus> type, Level level) {
        super(type, level);
        setCactusSize(1 + this.random.nextInt(3));
    }

    public EntityCactus(Level level, LivingEntity owner) {
        this(ModEntities.CACTUS_MINION.get(), level);
        this.ownerUuid = owner != null ? owner.getUUID() : null;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 15.0)
                .add(Attributes.MOVEMENT_SPEED, 0.35)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 20.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CACTUS_SIZE, 1);
        builder.define(DONATOR_SUMMONED, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.9));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(5, new RandomLookAroundGoal(this));

        targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                LivingEntity attacker = mob.getLastHurtByMob();
                if (isFriendly(attacker)) return false;
                return super.canUse();
            }
        });
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false,
                mob -> mob instanceof Enemy && !isFriendly(mob)));
    }

    public int getCactusSize() {
        return Math.max(1, entityData.get(CACTUS_SIZE));
    }

    public void setCactusSize(int size) {
        int clamped = Math.max(1, Math.min(8, size));
        entityData.set(CACTUS_SIZE, clamped);
        refreshDimensions();
        int scaled = Math.min(clamped, 3);
        var maxHp = getAttribute(Attributes.MAX_HEALTH);
        if (maxHp != null) {
            maxHp.setBaseValue(scaled * 5.0);
            setHealth(getMaxHealth());
        }
        var atk = getAttribute(Attributes.ATTACK_DAMAGE);
        if (atk != null) {
            atk.setBaseValue(scaled * 2.0);
        }
        this.xpReward = scaled;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        if (CACTUS_SIZE.equals(key)) {
            refreshDimensions();
        }
        super.onSyncedDataUpdated(key);
    }

    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        return EntityDimensions.scalable(0.85F, (float) getCactusSize());
    }

    public boolean isDonatorSummoned() {
        return entityData.get(DONATOR_SUMMONED);
    }

    public void setDonatorSummoned(boolean flag) {
        entityData.set(DONATOR_SUMMONED, flag);
    }

    private boolean isFriendly(Entity entity) {
        if (entity == null) return false;
        if (entity == this || entity instanceof EntityCactus) return true;
        return ownerUuid != null && ownerUuid.equals(entity.getUUID());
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
        this.lifeTicks = Math.max(1, lifeTicks);
    }

    protected float getAttackStrength() {
        return (float) (Math.min(getCactusSize(), 3) * 2);
    }

    @Override
    protected int decreaseAirSupply(int currentAir) {
        return currentAir;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        if (isFriendly(target)) return false;
        boolean hit = target.hurt(damageSources().cactus(), getAttackStrength());
        if (hit && level() instanceof ServerLevel sl) {
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CACTUS.defaultBlockState()),
                    target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                    6, 0.25, 0.25, 0.25, 0.05);
        }
        return hit;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_PROJECTILE) && isFriendly(source.getEntity())) {
            return false;
        }
        if (isFriendly(source.getEntity())) {
            return false;
        }
        boolean damaged = super.hurt(source, amount);
        if (damaged && !level().isClientSide) {
            Entity direct = source.getDirectEntity();
            if (direct instanceof LivingEntity attacker && !isFriendly(attacker)) {
                attacker.hurt(damageSources().thorns(this), 2.0F);
            }
        }
        return damaged;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) return;

        // Heal in rain / water
        int healRate = Math.max(1, Rule.TICKS_CACTUSHEALRATE.get());
        if (isInWaterRainOrBubble() && getHealth() < getMaxHealth() && tickCount % healRate == 0) {
            heal(1.0F);
        }

        // Passive contact spikes damage
        if (tickCount % 10 == 0) {
            for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.3))) {
                if (!isFriendly(e) && e.isAlive()) {
                    e.hurt(damageSources().cactus(), getAttackStrength());
                }
            }
        }

        // Idle re-planting into Blocks.CACTUS
        if (getTarget() == null) {
            int maxIdle = Math.max(lifeTicks, Rule.TICKS_CACTUSLIFESPAN.get());
            if (++idlingTick > maxIdle) {
                BlockPos pos = blockPosition();
                if (Blocks.CACTUS.defaultBlockState().canSurvive(level(), pos)) {
                    int h = Math.min(getCactusSize(), 3);
                    for (int i = 0; i < h; i++) {
                        BlockPos placePos = pos.above(i);
                        if (level().isEmptyBlock(placePos)) {
                            level().setBlockAndUpdate(placePos, Blocks.CACTUS.defaultBlockState());
                        }
                    }
                    discard();
                } else {
                    if (level() instanceof ServerLevel sl) {
                        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CACTUS.defaultBlockState()),
                                getX(), getY() + 0.5, getZ(), 14, 0.3, 0.4, 0.3, 0.06);
                    }
                    discard();
                }
                return;
            }
        } else {
            idlingTick = 0;
        }

        if (ownerUuid != null && tickCount % 20 == 0 && getTarget() == null) {
            Player owner = level().getPlayerByUUID(ownerUuid);
            if (owner != null && owner.isAlive()) {
                double distSq = distanceToSqr(owner);
                if (distSq > 256.0) {
                    teleportTo(owner.getX() + (random.nextDouble() - 0.5) * 2.0, owner.getY(), owner.getZ() + (random.nextDouble() - 0.5) * 2.0);
                } else if (distSq > 25.0) {
                    getNavigation().moveTo(owner, 1.1);
                }
            }
        }
    }

    @Override
    public void die(DamageSource source) {
        int size = getCactusSize();
        if (!level().isClientSide) {
            if (size > 1) {
                int splitCount = Math.min(size, 3);
                for (int j = 0; j < splitCount; j++) {
                    float ox = (j % 2) - 0.5F;
                    float oz = (j / 2) - 0.5F;
                    EntityCactus child = ModEntities.CACTUS_MINION.get().create(level());
                    if (child != null) {
                        child.setCactusSize(1);
                        child.setDonatorSummoned(isDonatorSummoned());
                        child.setOwnerUuid(ownerUuid);
                        child.moveTo(getX() + ox, getY() + 0.5, getZ() + oz, random.nextFloat() * 360.0F, 0.0F);
                        level().addFreshEntity(child);
                    }
                }
            } else {
                spawnAtLocation(new ItemStack(Blocks.CACTUS, 1));
            }
            if (size > 3) {
                spawnAtLocation(new ItemStack(Blocks.CACTUS, size - 3));
            }
        }
        super.die(source);
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {
        playSound(ModSounds.getOrCreateVariable("fiskheroes:mob.cactus.step"), 1.0F, 1.0F);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.WOOL_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.CROP_BREAK;
    }

    @Override
    public Component getName() {
        return hasCustomName() ? super.getName() : Component.literal("Cactus Minion");
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (ownerUuid != null) tag.putUUID("OwnerUUID", ownerUuid);
        tag.putInt("LifeTicks", lifeTicks);
        tag.putInt("Size", getCactusSize());
        tag.putBoolean("Donator", isDonatorSummoned());
        tag.putInt("Idle", idlingTick);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("OwnerUUID")) ownerUuid = tag.getUUID("OwnerUUID");
        if (tag.contains("LifeTicks")) lifeTicks = tag.getInt("LifeTicks");
        if (tag.contains("Size")) setCactusSize(tag.getInt("Size"));
        setDonatorSummoned(tag.getBoolean("Donator"));
        idlingTick = tag.getInt("Idle");
    }
}
