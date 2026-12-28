package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import com.fiskmods.heroes.common.hero.ModifierEntry;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * Autonomous Iron Man Sentry Mode suit with 1.7.10 parity:
 * implements {@link OwnableEntity}, {@code SUIT_OPEN} walk-in toggle with {@code suit_open_timer},
 * Shift+Right-Click flight toggle ({@code fiskheroes:flying}), owner-defense target goals,
 * potion/drowning immunity, and suit-accurate {@code REPULSOR_BLAST} firing.
 */
public class EntityIronManSentry extends PathfinderMob implements RangedAttackMob, OwnableEntity {
    private UUID ownerUuid;
    private int aggroTimer = 0;
    public int exitTimer = 0;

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

        targetSelector.addGoal(1, new SentryOwnerHurtByTargetGoal(this));
        targetSelector.addGoal(2, new SentryOwnerHurtTargetGoal(this));
        targetSelector.addGoal(3, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                LivingEntity attacker = EntityIronManSentry.this.getLastHurtByMob();
                if (attacker instanceof Player p && isOwner(p)) {
                    return false;
                }
                return super.canUse();
            }
        });
        targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false,
                mob -> mob instanceof Enemy && !(mob instanceof EntityIronManSentry)));
    }

    public void setOwner(Player player) {
        this.ownerUuid = player != null ? player.getUUID() : null;
    }

    public void setOwnerUuid(UUID ownerUuid) {
        this.ownerUuid = ownerUuid;
    }

    @Override
    public UUID getOwnerUUID() {
        return ownerUuid;
    }

    public UUID getOwnerUuid() {
        return ownerUuid;
    }

    @Override
    public LivingEntity getOwner() {
        if (ownerUuid == null) return null;
        if (level() instanceof ServerLevel sl) {
            var e = sl.getEntity(ownerUuid);
            if (e instanceof LivingEntity le) return le;
        }
        return level().getPlayerByUUID(ownerUuid);
    }

    public boolean isOwner(LivingEntity entity) {
        return entity != null && ownerUuid != null && ownerUuid.equals(entity.getUUID());
    }

    public boolean isOwner(Player player) {
        return isOwner((LivingEntity) player);
    }

    public boolean isSuitOpen() {
        return getData(ModAttachments.HERO_DATA).getBool("fiskheroes:suit_open");
    }

    public void setSuitOpen(boolean open) {
        getData(ModAttachments.HERO_DATA).setBool("fiskheroes:suit_open", open);
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return false;
    }

    @Override
    protected int decreaseAirSupply(int currentAir) {
        return currentAir;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypes.DROWN)
                || source.is(DamageTypes.IN_WALL)
                || source.is(DamageTypeTags.IS_DROWNING)
                || source.is(DamageTypes.STARVE)
                || source.is(DamageTypes.MAGIC)
                || source.is(DamageTypes.WITHER)) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void setTarget(LivingEntity target) {
        if (target != null && isOwner(target)) {
            return;
        }
        super.setTarget(target);
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    private void enterSuit(Player player) {
        for (EquipmentSlot slot : HeroTracker.ARMOR_SLOTS) {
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
        HeroEntityData pData = player.getData(ModAttachments.HERO_DATA);
        pData.setByte("fiskheroes:suit_open_timer", (byte) 7);
        pData.setByte("fiskheroes:mask_open_timer", (byte) 0);
        pData.setFloat("fiskheroes:mask_open_timer2", 0.0F);
        pData.setBool("fiskheroes:mask_open", false);
        pData.setBool("fiskheroes:suit_open", false);
        level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
        player.displayClientMessage(Component.literal("Re-entered Sentry Suit!"), true);
        discard();
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;

        HeroEntityData data = getData(ModAttachments.HERO_DATA);
        if (!getActiveEffects().isEmpty()) {
            removeAllEffects();
        }

        if (exitTimer > 0 && --exitTimer == 0) {
            data.setBool("fiskheroes:suit_open", false);
        }

        // Advance suit_open_timer toward open (5) or closed (0)
        byte openTimer = data.getByte("fiskheroes:suit_open_timer");
        boolean suitOpen = data.getBool("fiskheroes:suit_open");
        if (suitOpen && openTimer < 5) {
            data.setByte("fiskheroes:suit_open_timer", (byte) (openTimer + 1));
        } else if (!suitOpen && openTimer > 0) {
            data.setByte("fiskheroes:suit_open_timer", (byte) (openTimer - 1));
        }

        LivingEntity owner = getOwner();

        // Walk-in re-entry when SUIT_OPEN
        if (suitOpen) {
            getNavigation().stop();
            if (owner != null) {
                setYRot(owner.yBodyRot);
                yBodyRot = owner.yBodyRot;
                yHeadRot = owner.yBodyRot;
            }
            if (exitTimer == 0 && owner instanceof Player p && p.isAlive()) {
                AABB enterBox = getBoundingBox().inflate(0.25);
                if (enterBox.intersects(p.getBoundingBox())) {
                    enterSuit(p);
                    return;
                }
            }
        }

        LivingEntity target = getTarget();
        if (target != null && target.isAlive()) {
            aggroTimer = 30;
        } else if (aggroTimer > 0) {
            aggroTimer--;
        }
        data.setBool("fiskheroes:aiming", aggroTimer > 0 && !suitOpen);

        boolean explicitFlying = data.getBool("fiskheroes:flying");
        boolean shouldFly = explicitFlying;
        Vec3 goalPos = null;

        if (target != null && target.isAlive() && !suitOpen) {
            double dy = target.getY() - getY();
            if (dy > 1.2 || !target.onGround() || !onGround() || explicitFlying) {
                shouldFly = true;
                goalPos = new Vec3(target.getX(), target.getEyeY() + 0.5, target.getZ());
            }
        } else if (owner != null && owner.isAlive() && !suitOpen) {
            double distSq = distanceToSqr(owner);
            if (distSq > 256.0) {
                teleportTo(owner.getX(), owner.getY(), owner.getZ());
                setNoGravity(false);
                data.setBool("fiskheroes:flying", false);
                return;
            }
            double dy = owner.getY() - getY();
            boolean ownerAirborne = !owner.onGround() && !owner.isInWater();
            if (ownerAirborne || dy > 1.5 || (!onGround() && distSq > 25.0) || explicitFlying) {
                shouldFly = true;
                goalPos = new Vec3(owner.getX(), owner.getY() + 1.5, owner.getZ());
            } else if (tickCount % 20 == 0 && distSq > 36.0) {
                getNavigation().moveTo(owner, 1.15);
            }
        }

        if (shouldFly && goalPos != null) {
            boolean nearGround = hasSolidGroundBelow(1.2);
            double verticalGap = goalPos.y - getY();
            if (!explicitFlying && nearGround && verticalGap < 0.8 && target == null && (owner == null || owner.onGround())) {
                shouldFly = false;
            }
        } else if (explicitFlying && onGround()) {
            data.setBool("fiskheroes:flying", false);
            shouldFly = false;
        }

        if (shouldFly && goalPos != null) {
            setNoGravity(true);
            fallDistance = 0.0F;
            Vec3 cur = getDeltaMovement();
            double dx = goalPos.x - getX();
            double dz = goalPos.z - getZ();
            double horizDist = Math.sqrt(dx * dx + dz * dz);

            double desiredVy = Mth.clamp((goalPos.y - getY()) * 0.22, -0.32, 0.42);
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
                sl.sendParticles(ParticleTypes.FLAME, getX(), getY() + 0.08, getZ(), 2, 0.14, 0.05, 0.14, 0.01);
                sl.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.05, getZ(), 1, 0.12, 0.04, 0.12, 0.005);
            }
        } else if (isNoGravity()) {
            setNoGravity(false);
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
        if (isSuitOpen() || level().isClientSide) return;

        double dx = target.getX() - getX();
        double dy = (target.getY() + target.getBbHeight() * 0.75) - (getEyeY() - 0.1);
        double dz = target.getZ() - getZ();
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz >= 1.0E-7) {
            setYRot((float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F);
            setXRot((float) -(Math.atan2(dy, horiz) * (180.0 / Math.PI)));
        }

        float dmg = 10.0F;
        int color = 0x66EEFF;
        DamageProfile profile = null;
        SoundEvent sound = ModSounds.ABILITY_REPULSOR.get();

        Hero hero = HeroTracker.get(this);
        if (hero != null) {
            ModifierEntry repulsor = hero.getEnabledModifier(this, Modifier.REPULSOR_BLAST);
            if (repulsor != null) {
                profile = repulsor.getDamageProfile(dmg);
                dmg = profile.getDamage();
                if (repulsor.has("color")) {
                    color = repulsor.getInt("color", color);
                }
                List<String> sounds = repulsor.getSoundEvents("SHOOT");
                if (!sounds.isEmpty()) {
                    sound = ModSounds.getOrCreateVariable(sounds.get(0));
                }
            }
        }

        EntityEnergyBolt bolt = new EntityEnergyBolt(level(), this, dmg, color, false);
        if (profile != null) {
            bolt.setDamageProfile(profile);
        }
        bolt.setPos(getX(), getEyeY() - 0.15, getZ());
        Vec3 dir = target.getEyePosition().subtract(bolt.position()).normalize();
        bolt.shoot(dir.x, dir.y, dir.z, 2.2F, 1.0F);
        level().addFreshEntity(bolt);
        level().playSound(null, blockPosition(), sound, SoundSource.NEUTRAL, 0.9F, 1.1F);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!level().isClientSide && (ownerUuid == null || isOwner(player))) {
            HeroEntityData data = getData(ModAttachments.HERO_DATA);
            if (player.isShiftKeyDown()) {
                boolean nextFlying = !data.getBool("fiskheroes:flying");
                if (nextFlying && onGround()) {
                    Vec3 v = getDeltaMovement();
                    setDeltaMovement(v.x, v.y + 0.7, v.z);
                    hurtMarked = true;
                }
                data.setBool("fiskheroes:flying", nextFlying);
                player.displayClientMessage(Component.literal(nextFlying ? "Sentry flight enabled" : "Sentry flight disabled"), true);
                return InteractionResult.SUCCESS;
            }

            byte timer = data.getByte("fiskheroes:suit_open_timer");
            if (isSuitOpen() && (timer >= 5 || timer == 0)) {
                enterSuit(player);
                return InteractionResult.SUCCESS;
            }
            if (timer == 0 || timer == 5) {
                boolean nextOpen = !isSuitOpen();
                data.setBool("fiskheroes:suit_open", nextOpen);
                player.displayClientMessage(Component.literal(nextOpen ? "Suit opened — walk in to re-enter" : "Suit closed"), true);
                return InteractionResult.SUCCESS;
            }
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
        tag.putInt("ExitTimer", exitTimer);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("OwnerUUID")) ownerUuid = tag.getUUID("OwnerUUID");
        exitTimer = tag.getInt("ExitTimer");
    }

    private static final class SentryOwnerHurtByTargetGoal extends TargetGoal {
        private final EntityIronManSentry sentry;
        private LivingEntity ownerLastHurtBy;
        private int timestamp;

        SentryOwnerHurtByTargetGoal(EntityIronManSentry sentry) {
            super(sentry, false);
            this.sentry = sentry;
            setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            LivingEntity owner = sentry.getOwner();
            if (owner == null || sentry.isSuitOpen()) return false;
            this.ownerLastHurtBy = owner.getLastHurtByMob();
            int i = owner.getLastHurtByMobTimestamp();
            return i != this.timestamp && this.ownerLastHurtBy != null
                    && !sentry.isOwner(this.ownerLastHurtBy)
                    && canAttack(this.ownerLastHurtBy, TargetingConditions.DEFAULT);
        }

        @Override
        public void start() {
            mob.setTarget(this.ownerLastHurtBy);
            LivingEntity owner = sentry.getOwner();
            if (owner != null) {
                this.timestamp = owner.getLastHurtByMobTimestamp();
            }
            super.start();
        }
    }

    private static final class SentryOwnerHurtTargetGoal extends TargetGoal {
        private final EntityIronManSentry sentry;
        private LivingEntity ownerLastHurt;
        private int timestamp;

        SentryOwnerHurtTargetGoal(EntityIronManSentry sentry) {
            super(sentry, false);
            this.sentry = sentry;
            setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            LivingEntity owner = sentry.getOwner();
            if (owner == null || sentry.isSuitOpen()) return false;
            this.ownerLastHurt = owner.getLastHurtMob();
            int i = owner.getLastHurtMobTimestamp();
            return i != this.timestamp && this.ownerLastHurt != null
                    && !sentry.isOwner(this.ownerLastHurt)
                    && canAttack(this.ownerLastHurt, TargetingConditions.DEFAULT);
        }

        @Override
        public void start() {
            mob.setTarget(this.ownerLastHurt);
            LivingEntity owner = sentry.getOwner();
            if (owner != null) {
                this.timestamp = owner.getLastHurtMobTimestamp();
            }
            super.start();
        }
    }
}
