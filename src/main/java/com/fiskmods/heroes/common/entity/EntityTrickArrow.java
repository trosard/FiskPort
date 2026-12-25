package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.item.TrickArrowType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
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
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class EntityTrickArrow extends AbstractArrow {
    public enum Mode {
        NORMAL("Normal", TrickArrowType.NORMAL),
        EXPLOSIVE("Explosive", TrickArrowType.EXPLOSIVE),
        FIREBALL("Fireball", TrickArrowType.FIREBALL),
        ENDER_PEARL("Ender Pearl", TrickArrowType.ENDER_PEARL),
        FREEZE("Freeze", TrickArrowType.GLITCH),
        SMOKE_BOMB("Smoke Bomb", TrickArrowType.SMOKE_BOMB),
        TORCH("Torch", TrickArrowType.TORCH),
        LIGHTNING("Pulse Lightning", TrickArrowType.PULSE);

        public final String displayName;
        public final TrickArrowType arrowType;

        Mode(String displayName, TrickArrowType arrowType) {
            this.displayName = displayName;
            this.arrowType = arrowType;
        }

        public static Mode byOrdinal(int ord) {
            Mode[] vals = values();
            return vals[Math.floorMod(ord, vals.length)];
        }
    }

    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(EntityTrickArrow.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ARROW_TYPE = SynchedEntityData.defineId(EntityTrickArrow.class, EntityDataSerializers.INT);
    private boolean triggered = false;
    private int slimeBounces = 0;

    public EntityTrickArrow(EntityType<? extends EntityTrickArrow> type, Level level) {
        super(type, level);
    }

    public EntityTrickArrow(Level level, LivingEntity shooter, ItemStack pickupStack, Mode mode) {
        super(ModEntities.TRICK_ARROW.get(), shooter, level, pickupStack, null);
        setMode(mode);
        setArrowType(mode.arrowType);
    }

    public EntityTrickArrow(Level level, LivingEntity shooter, ItemStack pickupStack, TrickArrowType type) {
        super(ModEntities.TRICK_ARROW.get(), shooter, level, pickupStack, null);
        setArrowType(type);
        setMode(mapTypeToMode(type));
    }

    private static Mode mapTypeToMode(TrickArrowType type) {
        return switch (type) {
            case EXPLOSIVE, TRIPLE_EXPLOSIVE, DETONATOR -> Mode.EXPLOSIVE;
            case FIREBALL, FIRE_CHARGE, BLAZE -> Mode.FIREBALL;
            case ENDER_PEARL -> Mode.ENDER_PEARL;
            case SMOKE_BOMB -> Mode.SMOKE_BOMB;
            case TORCH -> Mode.TORCH;
            case PULSE -> Mode.LIGHTNING;
            default -> Mode.NORMAL;
        };
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MODE, 0);
        builder.define(ARROW_TYPE, 0);
    }

    public Mode getMode() {
        return Mode.byOrdinal(entityData.get(MODE));
    }

    public void setMode(Mode mode) {
        entityData.set(MODE, mode.ordinal());
    }

    public TrickArrowType getArrowType() {
        return TrickArrowType.byId(entityData.get(ARROW_TYPE));
    }

    public void setArrowType(TrickArrowType type) {
        entityData.set(ARROW_TYPE, type.id);
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return getArrowType().createStack();
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        triggerEffect(result.getEntity(), result.getEntity().blockPosition());
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (getArrowType() == TrickArrowType.SLIME && slimeBounces < 3) {
            slimeBounces++;
            Vec3 v = getDeltaMovement();
            switch (result.getDirection().getAxis()) {
                case X -> setDeltaMovement(-v.x * 0.72, v.y * 0.85, v.z * 0.85);
                case Y -> setDeltaMovement(v.x * 0.85, -v.y * 0.72, v.z * 0.85);
                case Z -> setDeltaMovement(v.x * 0.85, v.y * 0.85, -v.z * 0.72);
            }
            level().playSound(null, blockPosition(), SoundEvents.SLIME_BLOCK_HIT, SoundSource.NEUTRAL, 0.8F, 1.1F);
            return;
        }
        super.onHitBlock(result);
        triggerEffect(null, result.getBlockPos().relative(result.getDirection()));
    }

    private void triggerEffect(Entity hitEntity, BlockPos impactPos) {
        if (triggered || level().isClientSide) return;
        triggered = true;
        TrickArrowType type = getArrowType();
        Mode mode = getMode();

        switch (type) {
            case EXPLOSIVE, TRIPLE_EXPLOSIVE, DETONATOR -> {
                level().explode(this, getX(), getY(), getZ(), type == TrickArrowType.DETONATOR ? 2.8F : 2.2F, Level.ExplosionInteraction.NONE);
                discard();
                return;
            }
            case EXPLOSIVE_PUFFERFISH -> {
                level().explode(this, getX(), getY(), getZ(), 1.8F, Level.ExplosionInteraction.NONE);
                applyAoeEffect(3.5, new MobEffectInstance(MobEffects.POISON, 120, 1));
                discard();
                return;
            }
            case PUFFERFISH -> {
                if (hitEntity instanceof LivingEntity le) {
                    le.addEffect(new MobEffectInstance(MobEffects.POISON, 160, 1));
                    le.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100, 0));
                }
                return;
            }
            case FIREBALL, FIRE_CHARGE, BLAZE -> {
                if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.FLAME, getX(), getY(), getZ(), 25, 0.8, 0.6, 0.8, 0.08);
                }
                for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3.0))) {
                    if (e != getOwner()) {
                        e.hurt(damageSources().onFire(), type == TrickArrowType.BLAZE ? 8.0F : 6.0F);
                        e.igniteForSeconds(5);
                    }
                }
                discard();
                return;
            }
            case ENDER_PEARL -> {
                Entity owner = getOwner();
                if (owner != null) {
                    owner.teleportTo(getX(), getY() + 0.5, getZ());
                    owner.resetFallDistance();
                    level().playSound(null, owner.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
                }
                discard();
                return;
            }
            case SMOKE_BOMB -> {
                if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, getX(), getY() + 0.5, getZ(), 50, 2.0, 1.2, 2.0, 0.02);
                }
                applyAoeEffect(4.0, new MobEffectInstance(MobEffects.BLINDNESS, 100, 0));
                discard();
                return;
            }
            case TORCH -> {
                if (level().isEmptyBlock(impactPos) && Blocks.TORCH.defaultBlockState().canSurvive(level(), impactPos)) {
                    level().setBlockAndUpdate(impactPos, Blocks.TORCH.defaultBlockState());
                    discard();
                }
                return;
            }
            case PULSE -> {
                if (level() instanceof ServerLevel sl) {
                    LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(sl);
                    if (bolt != null) {
                        bolt.moveTo(getX(), getY(), getZ());
                        sl.addFreshEntity(bolt);
                    }
                }
                discard();
                return;
            }
            case GRAPPLING_HOOK, VINE -> {
                Entity owner = getOwner();
                if (owner != null) {
                    Vec3 pull = position().subtract(owner.position()).normalize().scale(1.65);
                    owner.setDeltaMovement(pull.x, Math.max(0.55, pull.y + 0.3), pull.z);
                    owner.hurtMarked = true;
                    owner.resetFallDistance();
                }
                return;
            }
            case BOXING_GLOVE, CACTUS -> {
                if (hitEntity instanceof LivingEntity le) {
                    Vec3 dir = getDeltaMovement().normalize();
                    double kb = type == TrickArrowType.BOXING_GLOVE ? 2.2 : 1.0;
                    le.push(dir.x * kb, 0.45, dir.z * kb);
                    le.hurtMarked = true;
                }
                return;
            }
            case FIREWORK -> {
                if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.FIREWORK, getX(), getY(), getZ(), 30, 0.6, 0.6, 0.6, 0.12);
                }
                level().playSound(null, blockPosition(), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.NEUTRAL, 1.2F, 1.0F);
                discard();
                return;
            }
            case VIAL -> {
                ItemStack pickup = getPickupItemStackOrigin();
                PotionContents pc = pickup.get(DataComponents.POTION_CONTENTS);
                if (pc != null) {
                    for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3.0))) {
                        pc.forEachEffect(eff -> e.addEffect(new MobEffectInstance(eff)));
                    }
                }
                level().playSound(null, blockPosition(), SoundEvents.SPLASH_POTION_BREAK, SoundSource.NEUTRAL, 1.0F, 1.0F);
                discard();
                return;
            }
            case GROSS -> {
                applyAoeEffect(2.5, new MobEffectInstance(MobEffects.CONFUSION, 140, 0));
                applyAoeEffect(2.5, new MobEffectInstance(MobEffects.HUNGER, 140, 1));
                discard();
                return;
            }
            case GLITCH -> {
                if (hitEntity instanceof LivingEntity le) {
                    double ox = (random.nextDouble() - 0.5) * 6.0;
                    double oz = (random.nextDouble() - 0.5) * 6.0;
                    le.teleportTo(le.getX() + ox, le.getY() + 0.25, le.getZ() + oz);
                    le.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
                }
                return;
            }
            case PHANTOM -> {
                if (hitEntity instanceof LivingEntity le) {
                    le.addEffect(new MobEffectInstance(MobEffects.GLOWING, 140, 0));
                }
                return;
            }
            default -> {}
        }

        if (mode == Mode.FREEZE) {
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
    }

    private void applyAoeEffect(double radius, MobEffectInstance effect) {
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius))) {
            if (e != getOwner()) {
                e.addEffect(new MobEffectInstance(effect));
            }
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("ArrowMode", getMode().ordinal());
        tag.putInt("ArrowType", getArrowType().id);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setMode(Mode.byOrdinal(tag.getInt("ArrowMode")));
        if (tag.contains("ArrowType")) {
            setArrowType(TrickArrowType.byId(tag.getInt("ArrowType")));
        }
    }
}
