package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Autonomous Iron Man Sentry Mode suit: wears the player's Iron Man armor, follows its owner,
 * shoots Repulsor EntityEnergyBolts at hostile mobs, and lets the owner right-click to re-enter!
 */
public class EntityIronManSentry extends PathfinderMob implements RangedAttackMob {
    private UUID ownerUuid;

    public EntityIronManSentry(EntityType<? extends EntityIronManSentry> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            setDropChance(slot, 2.0F);
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.32)
                .add(Attributes.ATTACK_DAMAGE, 8.0)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new RangedAttackGoal(this, 1.0, 25, 24.0F));
        goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.1, true));
        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));

        targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                LivingEntity attacker = EntityIronManSentry.this.getLastHurtByMob();
                if (attacker instanceof Player p && isOwner(p)) {
                    return false;
                }
                return super.canUse();
            }
        });
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false,
                mob -> mob instanceof Enemy && !(mob instanceof EntityIronManSentry)));
    }

    public void setOwner(Player player) {
        this.ownerUuid = player != null ? player.getUUID() : null;
    }

    public UUID getOwnerUuid() {
        return ownerUuid;
    }

    public boolean isOwner(Player player) {
        return player != null && ownerUuid != null && ownerUuid.equals(player.getUUID());
    }

    @Override
    public void setTarget(LivingEntity target) {
        if (target instanceof Player p && isOwner(p)) {
            return;
        }
        super.setTarget(target);
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;

        LivingEntity target = getTarget();
        Player owner = ownerUuid != null ? level().getPlayerByUUID(ownerUuid) : null;

        boolean shouldFly = false;
        Vec3 goalPos = null;

        if (target != null && target.isAlive()) {
            double dy = target.getY() - getY();
            if (dy > 1.2 || !target.onGround() || !onGround()) {
                shouldFly = true;
                goalPos = new Vec3(target.getX(), target.getEyeY() + 0.5, target.getZ());
            }
        } else if (owner != null && owner.isAlive()) {
            double distSq = distanceToSqr(owner);
            if (distSq > 256.0) {
                teleportTo(owner.getX(), owner.getY(), owner.getZ());
                setNoGravity(false);
                return;
            }
            double dy = owner.getY() - getY();
            boolean ownerAirborne = !owner.onGround() && !owner.isInWater();
            if (ownerAirborne || dy > 1.5 || (!onGround() && distSq > 25.0)) {
                shouldFly = true;
                goalPos = new Vec3(owner.getX(), owner.getY() + 1.5, owner.getZ());
            } else if (tickCount % 20 == 0 && distSq > 36.0) {
                getNavigation().moveTo(owner, 1.15);
            }
        }

        // Smooth landing check when goal is near ground and sentry has dropped close to solid ground
        if (shouldFly && goalPos != null) {
            boolean nearGround = hasSolidGroundBelow(1.2);
            double verticalGap = goalPos.y - getY();
            if (nearGround && verticalGap < 0.8 && target == null && (owner == null || owner.onGround())) {
                shouldFly = false;
            }
        }

        if (shouldFly && goalPos != null) {
            setNoGravity(true);
            fallDistance = 0.0F;

            Vec3 cur = getDeltaMovement();
            double dx = goalPos.x - getX();
            double dz = goalPos.z - getZ();
            double horizDist = Math.sqrt(dx * dx + dz * dz);

            double desiredVy = Mth.clamp((goalPos.y - getY()) * 0.22, -0.32, 0.42);
            // Gentle hover oscillation so flight feels alive
            if (Math.abs(goalPos.y - getY()) < 0.6) {
                desiredVy += Mth.sin(tickCount * 0.2F) * 0.025;
            }

            double desiredVx = cur.x * 0.78;
            double desiredVz = cur.z * 0.78;
            double desiredRange = target != null ? 8.0 : 3.5;
            if (horizDist > desiredRange) {
                double accel = 0.14;
                desiredVx += (dx / horizDist) * accel;
                desiredVz += (dz / horizDist) * accel;
                float maxHoriz = 0.42F;
                double speed = Math.sqrt(desiredVx * desiredVx + desiredVz * desiredVz);
                if (speed > maxHoriz) {
                    desiredVx = (desiredVx / speed) * maxHoriz;
                    desiredVz = (desiredVz / speed) * maxHoriz;
                }
            }

            setDeltaMovement(desiredVx, Mth.lerp(0.35, cur.y, desiredVy), desiredVz);
            hasImpulse = true;

            if (tickCount % 2 == 0 && level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.FLAME, getX(), getY() + 0.08, getZ(),
                        2, 0.14, 0.05, 0.14, 0.01);
                sl.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.05, getZ(),
                        1, 0.12, 0.04, 0.12, 0.005);
            }
        } else {
            if (isNoGravity()) {
                setNoGravity(false);
            }
        }
    }

    private boolean hasSolidGroundBelow(double maxDistance) {
        BlockPos.MutableBlockPos pos = blockPosition().mutable();
        int steps = Mth.ceil(maxDistance) + 1;
        for (int i = 1; i <= steps; i++) {
            pos.setY(Mth.floor(getY() - i));
            if (!level().getBlockState(pos).isAir()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void performRangedAttack(LivingEntity target, float velocity) {
        EntityEnergyBolt bolt = new EntityEnergyBolt(level(), this, 10.0F, 0x66EEFF, false);
        bolt.setPos(getX(), getEyeY() - 0.15, getZ());
        Vec3 dir = target.getEyePosition().subtract(bolt.position()).normalize();
        bolt.shoot(dir.x, dir.y, dir.z, 2.2F, 1.0F);
        level().addFreshEntity(bolt);
        level().playSound(null, blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.NEUTRAL, 0.8F, 1.5F);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!level().isClientSide && (ownerUuid == null || isOwner(player))) {
            // Re-enter the Iron Man Sentry suit!
            EquipmentSlot[] slots = HeroTracker.ARMOR_SLOTS;
            for (EquipmentSlot slot : slots) {
                ItemStack sentryPiece = getItemBySlot(slot);
                if (!sentryPiece.isEmpty()) {
                    ItemStack playerCurrent = player.getItemBySlot(slot);
                    if (!playerCurrent.isEmpty() && !player.getInventory().add(playerCurrent)) {
                        player.drop(playerCurrent, false);
                    }
                    player.setItemSlot(slot, sentryPiece.copy());
                    setItemSlot(slot, ItemStack.EMPTY);
                }
            }
            level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
            player.displayClientMessage(Component.literal("Re-entered Sentry Suit!"), true);
            discard();
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public Component getName() {
        if (hasCustomName()) return super.getName();
        HeroIteration iter = HeroTracker.iter(this);
        if (iter != null) {
            return Component.translatable(iter.hero.getLocalizedName()).append(" (Sentry)");
        }
        return Component.literal("Iron Man Sentry");
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (ownerUuid != null) tag.putUUID("OwnerUUID", ownerUuid);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("OwnerUUID")) ownerUuid = tag.getUUID("OwnerUUID");
    }
}
