package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.UUID;

/**
 * Mystical mirror-image duplicate of the caster wearing their suit armor slots 0..3.
 * Protects the owner by engaging hostile mobs targeting or near them, then vanishes in portal smoke.
 */
public class EntitySpellDuplicate extends PathfinderMob {
    public static final int DEFAULT_LIFE_TICKS = 200;

    private UUID ownerUuid;
    private int lifeTicks = DEFAULT_LIFE_TICKS;

    public EntitySpellDuplicate(EntityType<? extends EntitySpellDuplicate> type, Level level) {
        super(type, level);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            setDropChance(slot, 0.0F);
        }
    }

    public EntitySpellDuplicate(Level level, LivingEntity owner) {
        this(level, owner, DEFAULT_LIFE_TICKS);
    }

    public EntitySpellDuplicate(Level level, LivingEntity owner, int lifeTicks) {
        this(ModEntities.SPELL_DUPLICATE.get(), level);
        this.lifeTicks = Math.max(20, lifeTicks);
        if (owner != null) {
            setOwner(owner);
            moveTo(owner.getX(), owner.getY(), owner.getZ(), owner.getYRot(), owner.getXRot());
            // Copy caster's suit armor slots 0..3
            for (EquipmentSlot slot : HeroTracker.ARMOR_SLOTS) {
                ItemStack piece = owner.getItemBySlot(slot);
                if (!piece.isEmpty()) {
                    setItemSlot(slot, piece.copy());
                }
            }
            if (owner.hasCustomName()) {
                setCustomName(owner.getCustomName());
            } else {
                setCustomName(owner.getName());
            }
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.ATTACK_DAMAGE, 5.0)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, true));
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(4, new RandomLookAroundGoal(this));

        targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                LivingEntity attacker = mob.getLastHurtByMob();
                if (isFriendly(attacker)) return false;
                return super.canUse();
            }
        });
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false,
                target -> target instanceof Mob m && isHostileToOwner(m)));
    }

    private boolean isFriendly(Entity entity) {
        if (entity == null) return false;
        if (entity == this) return true;
        if (ownerUuid != null && ownerUuid.equals(entity.getUUID())) return true;
        if (entity instanceof EntitySpellDuplicate dup && ownerUuid != null && ownerUuid.equals(dup.ownerUuid)) {
            return true;
        }
        return false;
    }

    private boolean isHostileToOwner(Mob mob) {
        if (mob == null || isFriendly(mob)) return false;
        if (ownerUuid != null) {
            LivingEntity mobTarget = mob.getTarget();
            if (mobTarget != null && ownerUuid.equals(mobTarget.getUUID())) {
                return true;
            }
            Player owner = level().getPlayerByUUID(ownerUuid);
            if (owner != null && mob instanceof Enemy && mob.distanceToSqr(owner) <= 256.0) {
                return true;
            }
        }
        return mob instanceof Enemy;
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
    public boolean hurt(DamageSource source, float amount) {
        if (isFriendly(source.getEntity())) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;

        if (tickCount >= lifeTicks) {
            spawnVanishParticles();
            discard();
            return;
        }

        if (ownerUuid != null && tickCount % 15 == 0) {
            Player owner = level().getPlayerByUUID(ownerUuid);
            if (owner != null && owner.isAlive() && getTarget() == null) {
                double distSq = distanceToSqr(owner);
                if (distSq > 400.0) {
                    teleportTo(owner.getX() + (random.nextDouble() - 0.5) * 3.0, owner.getY(), owner.getZ() + (random.nextDouble() - 0.5) * 3.0);
                } else if (distSq > 36.0) {
                    getNavigation().moveTo(owner, 1.15);
                }
            }
        }
    }

    private void spawnVanishParticles() {
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 0.9, getZ(), 20, 0.35, 0.6, 0.35, 0.15);
            sl.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.9, getZ(), 10, 0.3, 0.5, 0.3, 0.02);
        }
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide) {
            spawnVanishParticles();
        }
        super.die(source);
    }

    @Override
    public Component getName() {
        if (hasCustomName()) return super.getName();
        HeroIteration iter = HeroTracker.iter(this);
        if (iter != null) {
            return Component.translatable(iter.hero.getLocalizedName()).append(" (Duplicate)");
        }
        return Component.literal("Spell Duplicate");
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
