package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.damage.DamageProfile;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Cactus needle projectile ported from Fisk's Superheroes 1.7.10.
 * Used by Senor Cactus {@code SPIKE_BURST} and the {@code CACTUS} trick arrow.
 */
public class EntityCactusSpike extends ThrowableProjectile {
    private DamageProfile damageProfile = new DamageProfile(2.0F);

    public EntityCactusSpike(EntityType<? extends EntityCactusSpike> type, Level level) {
        super(type, level);
    }

    public EntityCactusSpike(Level level, LivingEntity shooter) {
        this(level, shooter, null);
    }

    public EntityCactusSpike(Level level, LivingEntity shooter, DamageProfile profile) {
        super(ModEntities.CACTUS_SPIKE.get(), shooter, level);
        if (profile != null) {
            this.damageProfile = profile;
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected double getDefaultGravity() {
        return 0.0175;
    }

    public float getVelocityFactor() {
        return 4.5F;
    }

    public DamageProfile getDamageProfile() {
        return damageProfile;
    }

    public void setDamageProfile(DamageProfile profile) {
        this.damageProfile = profile != null ? profile : new DamageProfile(2.0F);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount > 200) {
            discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        Entity owner = getOwner();
        if (target == owner) return;
        if (!level().isClientSide) {
            if (random.nextBoolean() && target instanceof LivingEntity living) {
                living.invulnerableTime = 0;
            }
            LivingEntity attacker = owner instanceof LivingEntity le ? le : null;
            if (!damageProfile.apply(target, attacker, damageSources().cactus(), 1.0F)) {
                return;
            }
            discard();
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!level().isClientSide && result.getType() == HitResult.Type.BLOCK) {
            discard();
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (damageProfile != null) {
            tag.put("DamageProfile", EntityBatarang.saveDamageProfile(damageProfile));
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("DamageProfile", Tag.TAG_COMPOUND)) {
            damageProfile = EntityBatarang.loadDamageProfile(tag.getCompound("DamageProfile"));
        }
    }
}
