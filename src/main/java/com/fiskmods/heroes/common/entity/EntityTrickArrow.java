package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

public class EntityTrickArrow extends AbstractArrow {
    public enum Mode {
        NORMAL("Normal"),
        EXPLOSIVE("Explosive"),
        FIREBALL("Fireball"),
        ENDER_PEARL("Ender Pearl"),
        FREEZE("Freeze"),
        SMOKE_BOMB("Smoke Bomb"),
        TORCH("Torch"),
        LIGHTNING("Pulse Lightning");

        public final String displayName;
        Mode(String displayName) { this.displayName = displayName; }

        public static Mode byOrdinal(int ord) {
            Mode[] vals = values();
            return vals[Math.floorMod(ord, vals.length)];
        }
    }

    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(EntityTrickArrow.class, EntityDataSerializers.INT);
    private boolean triggered = false;

    public EntityTrickArrow(EntityType<? extends EntityTrickArrow> type, Level level) {
        super(type, level);
    }

    public EntityTrickArrow(Level level, LivingEntity shooter, ItemStack pickupStack, Mode mode) {
        super(ModEntities.TRICK_ARROW.get(), shooter, level, pickupStack, null);
        setMode(mode);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MODE, 0);
    }

    public Mode getMode() {
        return Mode.byOrdinal(entityData.get(MODE));
    }

    public void setMode(Mode mode) {
        entityData.set(MODE, mode.ordinal());
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(ModItems.TRICK_ARROW.get());
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        triggerEffect(result.getEntity(), result.getEntity().blockPosition());
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        triggerEffect(null, result.getBlockPos().relative(result.getDirection()));
    }

    private void triggerEffect(Entity hitEntity, BlockPos impactPos) {
        if (triggered || level().isClientSide) return;
        triggered = true;
        Mode mode = getMode();
        switch (mode) {
            case EXPLOSIVE -> {
                level().explode(this, getX(), getY(), getZ(), 2.2F, Level.ExplosionInteraction.NONE);
                discard();
            }
            case FIREBALL -> {
                if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.FLAME, getX(), getY(), getZ(), 25, 0.8, 0.6, 0.8, 0.08);
                }
                for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3.0))) {
                    if (e != getOwner()) {
                        e.hurt(damageSources().onFire(), 7.0F);
                        e.igniteForSeconds(5);
                    }
                }
                discard();
            }
            case ENDER_PEARL -> {
                Entity owner = getOwner();
                if (owner != null) {
                    owner.teleportTo(getX(), getY() + 0.5, getZ());
                    owner.resetFallDistance();
                    level().playSound(null, owner.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
                }
                discard();
            }
            case FREEZE -> {
                if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY(), getZ(), 30, 1.2, 0.8, 1.2, 0.05);
                }
                for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3.5))) {
                    if (e != getOwner()) {
                        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 4));
                        e.setTicksFrozen(260);
                    }
                }
                discard();
            }
            case SMOKE_BOMB -> {
                if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, getX(), getY() + 0.5, getZ(), 50, 2.0, 1.2, 2.0, 0.02);
                }
                for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(4.0))) {
                    if (e != getOwner()) {
                        e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 0));
                    }
                }
                discard();
            }
            case TORCH -> {
                if (level().isEmptyBlock(impactPos) && Blocks.TORCH.defaultBlockState().canSurvive(level(), impactPos)) {
                    level().setBlockAndUpdate(impactPos, Blocks.TORCH.defaultBlockState());
                    discard();
                }
            }
            case LIGHTNING -> {
                if (level() instanceof ServerLevel sl) {
                    LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(sl);
                    if (bolt != null) {
                        bolt.moveTo(getX(), getY(), getZ());
                        sl.addFreshEntity(bolt);
                    }
                }
                discard();
            }
            case NORMAL -> {}
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("ArrowMode", getMode().ordinal());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setMode(Mode.byOrdinal(tag.getInt("ArrowMode")));
    }
}
