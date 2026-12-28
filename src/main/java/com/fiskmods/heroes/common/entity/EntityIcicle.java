package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Ice shard projectile ported from Fisk's Superheroes 1.7.10.
 * Shatters into ice block particles on impact or when struck by {@link EntitySonicWave}.
 */
public class EntityIcicle extends ThrowableProjectile {
    private DamageProfile damageProfile = new DamageProfile(4.0F);

    public EntityIcicle(EntityType<? extends EntityIcicle> type, Level level) {
        super(type, level);
    }

    public EntityIcicle(Level level, LivingEntity shooter) {
        this(level, shooter, null);
    }

    public EntityIcicle(Level level, LivingEntity shooter, DamageProfile profile) {
        super(ModEntities.ICICLE.get(), shooter, level);
        if (profile != null) {
            this.damageProfile = profile;
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected double getDefaultGravity() {
        return 0.025;
    }

    public float getVelocityFactor() {
        return 4.0F;
    }

    public DamageProfile getDamageProfile() {
        return damageProfile;
    }

    public void setDamageProfile(DamageProfile profile) {
        this.damageProfile = profile != null ? profile : new DamageProfile(4.0F);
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
            damageProfile.apply(target, attacker, damageSources().freeze(), 1.0F);
            shatter();
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!level().isClientSide && result.getType() == HitResult.Type.BLOCK) {
            shatter();
        }
    }

    /**
     * Shatters this icicle into ice block particles and sound. Callable by {@link EntitySonicWave}.
     */
    public void shatter() {
        if (!level().isClientSide) {
            if (level() instanceof ServerLevel sl) {
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()),
                        getX(), getY(), getZ(), 10, 0.15, 0.15, 0.15, 0.08);
            }
            level().playSound(null, blockPosition(), ModSounds.ENTITY_ICICLE_IMPACT.get(), SoundSource.PLAYERS,
                    1.0F, 0.9F + random.nextFloat() * 0.1F);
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
