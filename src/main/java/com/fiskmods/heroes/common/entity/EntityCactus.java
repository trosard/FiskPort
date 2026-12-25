package com.fiskmods.heroes.common.entity;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

import java.util.UUID;

/**
 * Friendly cactus minion summoned by Senor Cactus. Lasts 300 ticks (15 seconds),
 * attacks nearby hostile mobs, and inflicts thorns/cactus damage on melee hit and retaliation.
 */
public class EntityCactus extends PathfinderMob {
    public static final int DEFAULT_LIFE_TICKS = 300;

    private UUID ownerUuid;
    private int lifeTicks = DEFAULT_LIFE_TICKS;

    public EntityCactus(EntityType<? extends EntityCactus> type, Level level) {
        super(type, level);
    }

    public EntityCactus(Level level, LivingEntity owner) {
        this(ModEntities.CACTUS_MINION.get(), level);
        this.ownerUuid = owner != null ? owner.getUUID() : null;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 16.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.FOLLOW_RANGE, 20.0);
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

    @Override
    public boolean doHurtTarget(Entity target) {
        if (isFriendly(target)) return false;
        float dmg = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
        boolean hit = target.hurt(damageSources().thorns(this), dmg);
        if (hit && level() instanceof ServerLevel sl) {
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CACTUS.defaultBlockState()),
                    target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                    6, 0.25, 0.25, 0.25, 0.05);
        }
        return hit;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE) && isFriendly(source.getEntity())) {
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
    public void tick() {
        super.tick();
        if (level().isClientSide) return;

        if (tickCount >= lifeTicks) {
            if (level() instanceof ServerLevel sl) {
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CACTUS.defaultBlockState()),
                        getX(), getY() + 0.5, getZ(), 14, 0.3, 0.4, 0.3, 0.06);
            }
            discard();
            return;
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
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("OwnerUUID")) ownerUuid = tag.getUUID("OwnerUUID");
        if (tag.contains("LifeTicks")) lifeTicks = tag.getInt("LifeTicks");
    }
}
