package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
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
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Mystical mirror-image duplicate of the caster wearing their suit armor slots 0..3.
 * Supports 1.7.10 orbit mirroring around a target entity, 1-hit shatter death, and
 * {@link #castSpellEcho} for duplicating caster spells across the ring.
 */
public class EntitySpellDuplicate extends PathfinderMob {
    public static final int DEFAULT_LIFE_TICKS = 200;

    private static final EntityDataAccessor<Float> ROTATION_OFFSET =
            SynchedEntityData.defineId(EntitySpellDuplicate.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> ORBIT_TARGET_ID =
            SynchedEntityData.defineId(EntitySpellDuplicate.class, EntityDataSerializers.INT);

    private UUID ownerUuid;
    private UUID orbitTargetUuid;
    private int lifeTicks = DEFAULT_LIFE_TICKS;
    private float spreadTimer = 0.0F;
    private float prevSpreadTimer = 0.0F;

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
            for (EquipmentSlot slot : HeroTracker.ARMOR_SLOTS) {
                ItemStack piece = owner.getItemBySlot(slot);
                if (!piece.isEmpty()) {
                    setItemSlot(slot, piece.copy());
                }
            }
            setCustomName(owner.hasCustomName() ? owner.getCustomName() : owner.getName());
        }
    }

    public EntitySpellDuplicate(Level level, LivingEntity owner, LivingEntity orbitTarget, float rotationOffset) {
        this(level, owner, DEFAULT_LIFE_TICKS);
        setOrbitTarget(orbitTarget);
        setRotationOffset(rotationOffset);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.ATTACK_DAMAGE, 5.0)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ROTATION_OFFSET, 0.0F);
        builder.define(ORBIT_TARGET_ID, -1);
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

    public float getRotationOffset() {
        return entityData.get(ROTATION_OFFSET);
    }

    public void setRotationOffset(float offset) {
        entityData.set(ROTATION_OFFSET, Mth.wrapDegrees(offset));
    }

    public void setOrbitTarget(LivingEntity target) {
        if (target != null) {
            this.orbitTargetUuid = target.getUUID();
            entityData.set(ORBIT_TARGET_ID, target.getId());
        } else {
            this.orbitTargetUuid = null;
            entityData.set(ORBIT_TARGET_ID, -1);
        }
    }

    public LivingEntity getOrbitTarget() {
        int id = entityData.get(ORBIT_TARGET_ID);
        if (id >= 0) {
            Entity e = level().getEntity(id);
            if (e instanceof LivingEntity le) return le;
        }
        if (orbitTargetUuid != null && level() instanceof ServerLevel sl) {
            Entity e = sl.getEntity(orbitTargetUuid);
            if (e instanceof LivingEntity le) {
                entityData.set(ORBIT_TARGET_ID, le.getId());
                return le;
            }
        }
        return null;
    }

    public float getMirroredRotation(float partialTicks) {
        float rot = getRotationOffset();
        if (Math.abs(rot) < 0.001F) return 0.0F;
        float t = Mth.lerp(partialTicks, prevSpreadTimer, spreadTimer) / Math.abs(rot);
        float curved = t * t * (3.0F - 2.0F * t);
        return (rot < 0.0F ? -1.0F : 1.0F) * curved * Math.abs(rot);
    }

    public boolean isOwner(Entity entity) {
        return entity != null && ownerUuid != null && ownerUuid.equals(entity.getUUID());
    }

    private LivingEntity resolveOwner() {
        if (ownerUuid == null) return null;
        if (level() instanceof ServerLevel sl) {
            Entity e = sl.getEntity(ownerUuid);
            if (e instanceof LivingEntity le) return le;
        }
        return level().getPlayerByUUID(ownerUuid);
    }

    private boolean isFriendly(Entity entity) {
        if (entity == null) return false;
        if (entity == this) return true;
        if (ownerUuid != null && ownerUuid.equals(entity.getUUID())) return true;
        return entity instanceof EntitySpellDuplicate dup && ownerUuid != null && ownerUuid.equals(dup.ownerUuid);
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

    /**
     * Echoes a caster's spell whip or energy bolt from this duplicate's position toward the target.
     */
    public void castSpellEcho(LivingEntity target, String spellType, DamageProfile profile, int color) {
        if (level().isClientSide || !isAlive()) return;
        Vec3 dir = target != null
                ? target.position().add(0, target.getBbHeight() * 0.5, 0).subtract(getEyePosition()).normalize()
                : getLookAngle();
        if ("WHIP".equalsIgnoreCase(spellType)) {
            EntitySpellWhip whip = new EntitySpellWhip(level(), this, profile, null, 10);
            whip.setPos(getX(), getEyeY() - 0.1, getZ());
            whip.shoot(dir.x, dir.y, dir.z, 2.5F, 0.5F);
            level().addFreshEntity(whip);
        } else {
            float dmg = profile != null ? profile.getDamage() : 6.0F;
            EntityEnergyBolt bolt = new EntityEnergyBolt(level(), this, dmg, color, false);
            if (profile != null) bolt.setDamageProfile(profile);
            bolt.setPos(getX(), getEyeY() - 0.1, getZ());
            bolt.shoot(dir.x, dir.y, dir.z, 1.8F, 0.5F);
            level().addFreshEntity(bolt);
        }
        swing(getUsedItemHand());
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
        if (source.is(DamageTypes.IN_WALL)
                || source.is(DamageTypes.DROWN)
                || source.is(DamageTypeTags.IS_DROWNING)
                || source.is(DamageTypes.FALL)
                || source.is(DamageTypes.STARVE)
                || source.is(DamageTypes.ON_FIRE)
                || source.is(DamageTypes.IN_FIRE)) {
            return false;
        }
        if (super.hurt(source, amount)) {
            // 1-hit shatter death matching 1.7.10 EntitySpellDuplicate
            setHealth(0.0F);
            return true;
        }
        return false;
    }

    @Override
    public void tick() {
        super.tick();

        float rotation = Math.abs(getRotationOffset());
        this.prevSpreadTimer = this.spreadTimer;
        if (this.spreadTimer < rotation) {
            this.spreadTimer = Math.min(rotation, this.spreadTimer + 10.0F);
        }

        LivingEntity orbitTarget = getOrbitTarget();
        LivingEntity owner = resolveOwner();

        if (rotation > 0.001F && owner != null && orbitTarget != null) {
            float offset = getMirroredRotation(1.0F);
            float rad = offset * Mth.DEG_TO_RAD;
            float cos = Mth.cos(rad);
            float sin = Mth.sin(rad);
            double cx = orbitTarget.getX();
            double cz = orbitTarget.getZ();
            double rx = (owner.getX() - cx) * cos + (owner.getZ() - cz) * sin + cx;
            double rz = (owner.getZ() - cz) * cos - (owner.getX() - cx) * sin + cz;

            setXRot(owner.getXRot());
            setYRot(owner.getYRot() - offset);
            yHeadRot = owner.yHeadRot - offset;
            yBodyRot = owner.yBodyRot - offset;
            swinging = owner.swinging;
            swingTime = owner.swingTime;
            setShiftKeyDown(owner.isShiftKeyDown());
            setSprinting(owner.isSprinting());
            setPos(rx, owner.getY(), rz);
            fallDistance = 0.0F;

            if (!level().isClientSide) {
                Hero hero = HeroTracker.get(owner);
                boolean hasSpell = hero != null && hero.hasEnabledModifier(owner, Modifier.SPELLCASTING);
                if (!orbitTarget.isAlive() || !owner.isAlive() || distanceTo(orbitTarget) > 32.0F || !hasSpell) {
                    spawnVanishParticles();
                    discard();
                    return;
                }
            }
            return;
        }

        if (level().isClientSide) return;

        if (tickCount >= lifeTicks) {
            spawnVanishParticles();
            discard();
            return;
        }

        if (ownerUuid != null && tickCount % 15 == 0) {
            Player pOwner = level().getPlayerByUUID(ownerUuid);
            if (pOwner != null && pOwner.isAlive() && getTarget() == null) {
                double distSq = distanceToSqr(pOwner);
                if (distSq > 400.0) {
                    teleportTo(pOwner.getX() + (random.nextDouble() - 0.5) * 3.0, pOwner.getY(), pOwner.getZ() + (random.nextDouble() - 0.5) * 3.0);
                } else if (distSq > 36.0) {
                    getNavigation().moveTo(pOwner, 1.15);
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
        if (orbitTargetUuid != null) tag.putUUID("OrbitTargetUUID", orbitTargetUuid);
        tag.putInt("LifeTicks", lifeTicks);
        tag.putFloat("RotationOffset", getRotationOffset());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("OwnerUUID")) ownerUuid = tag.getUUID("OwnerUUID");
        if (tag.hasUUID("OrbitTargetUUID")) orbitTargetUuid = tag.getUUID("OrbitTargetUUID");
        if (tag.contains("LifeTicks")) lifeTicks = tag.getInt("LifeTicks");
        if (tag.contains("RotationOffset")) setRotationOffset(tag.getFloat("RotationOffset"));
    }
}
