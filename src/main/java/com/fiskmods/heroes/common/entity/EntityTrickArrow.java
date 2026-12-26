package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.item.TrickArrowType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class EntityTrickArrow extends AbstractArrow {
    public enum Mode {
        NORMAL("Normal", TrickArrowType.NORMAL),
        EXPLOSIVE("Explosive", TrickArrowType.EXPLOSIVE),
        FIREBALL("Fireball", TrickArrowType.FIREBALL),
        ENDER_PEARL("Ender Pearl", TrickArrowType.ENDER_PEARL),
        FREEZE("Freeze", TrickArrowType.NORMAL),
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
        this(level, shooter, pickupStack, null, mode);
    }

    public EntityTrickArrow(Level level, LivingEntity shooter, ItemStack pickupStack, ItemStack weaponStack, Mode mode) {
        super(ModEntities.TRICK_ARROW.get(), shooter, level, pickupStack, weaponStack);
        setArrowType(mode.arrowType);
        setMode(mode);
    }

    public EntityTrickArrow(Level level, LivingEntity shooter, ItemStack pickupStack, TrickArrowType type) {
        this(level, shooter, pickupStack, null, type);
    }

    public EntityTrickArrow(Level level, LivingEntity shooter, ItemStack pickupStack, ItemStack weaponStack, TrickArrowType type) {
        super(ModEntities.TRICK_ARROW.get(), shooter, level, pickupStack, weaponStack);
        setArrowType(type);
        setMode(mapTypeToMode(type));
    }

    public static Mode mapTypeToMode(TrickArrowType type) {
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
    protected double getDefaultGravity() {
        return getArrowType().gravity;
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
        triggerEffect(result.getEntity(), result.getEntity().blockPosition(), null);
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
        Direction face = result.getDirection();
        triggerEffect(null, result.getBlockPos().relative(face), face);
    }

    private void triggerEffect(Entity hitEntity, BlockPos impactPos, Direction hitFace) {
        if (triggered || level().isClientSide) return;
        triggered = true;
        TrickArrowType type = getArrowType();
        Mode mode = getMode();

        if (mode == Mode.FREEZE && type == TrickArrowType.NORMAL) {
            if (level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY(), getZ(), 35, 1.4, 0.9, 1.4, 0.05);
            }
            for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3.5))) {
                if (e != getOwner()) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 4));
                    e.setTicksFrozen(260);
                }
            }
            discard();
            return;
        }

        switch (type) {
            case EXPLOSIVE, TRIPLE_EXPLOSIVE, DETONATOR -> {
                float radius = type == TrickArrowType.DETONATOR ? 2.8F
                        : type == TrickArrowType.TRIPLE_EXPLOSIVE ? 1.8F : 2.2F;
                level().explode(this, getX(), getY(), getZ(), radius, Level.ExplosionInteraction.NONE);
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
            case CARROT -> {
                if (hitEntity instanceof Animal animal) {
                    animal.heal(4.0F);
                    if (level() instanceof ServerLevel sl) {
                        sl.sendParticles(ParticleTypes.HEART, animal.getX(), animal.getY() + animal.getBbHeight() * 0.8, animal.getZ(), 5, 0.3, 0.3, 0.3, 0.02);
                    }
                } else if (hitEntity instanceof Player player) {
                    player.getFoodData().eat(2, 0.2F);
                } else if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY(), getZ(), 8, 0.3, 0.3, 0.3, 0.05);
                }
                return;
            }
            case VIBRANIUM -> {
                if (hitEntity instanceof LivingEntity le) {
                    le.hurt(damageSources().indirectMagic(this, getOwner()), 4.0F);
                    Vec3 dir = getDeltaMovement();
                    if (dir.lengthSqr() > 1e-4) {
                        Vec3 norm = dir.normalize();
                        le.push(norm.x * 1.4, 0.35, norm.z * 1.4);
                        le.hurtMarked = true;
                    }
                }
                if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.CRIT, getX(), getY(), getZ(), 18, 0.3, 0.3, 0.3, 0.12);
                }
                level().playSound(null, blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.NEUTRAL, 0.55F, 1.8F);
                return;
            }
            case TUTRIDIUM -> {
                if (hitEntity instanceof LivingEntity le) {
                    le.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));
                    le.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1));
                    le.hurt(damageSources().magic(), 3.0F);
                }
                if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY(), getZ(), 16, 0.4, 0.4, 0.4, 0.08);
                }
                return;
            }
            case EXCESSIVE -> {
                if (hitEntity instanceof LivingEntity le) {
                    le.hurt(damageSources().thrown(this, getOwner()), 6.0F);
                    Vec3 dir = getDeltaMovement();
                    if (dir.lengthSqr() > 1e-4) {
                        Vec3 norm = dir.normalize();
                        le.push(norm.x * 2.4, 0.55, norm.z * 2.4);
                        le.hurtMarked = true;
                    }
                }
                if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.EXPLOSION, getX(), getY(), getZ(), 3, 0.4, 0.4, 0.4, 0.05);
                }
                level().playSound(null, blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, 0.8F, 0.9F);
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
                if (level().isEmptyBlock(impactPos)) {
                    BlockState torchState = null;
                    if (hitFace != null && hitFace.getAxis().isHorizontal()) {
                        BlockState wallTorch = Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, hitFace);
                        if (wallTorch.canSurvive(level(), impactPos)) {
                            torchState = wallTorch;
                        }
                    }
                    if (torchState == null && Blocks.TORCH.defaultBlockState().canSurvive(level(), impactPos)) {
                        torchState = Blocks.TORCH.defaultBlockState();
                    }
                    if (torchState != null) {
                        level().setBlockAndUpdate(impactPos, torchState);
                        discard();
                    }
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
                    Vec3 dir = getDeltaMovement();
                    if (dir.lengthSqr() > 1e-4) {
                        Vec3 norm = dir.normalize();
                        double kb = type == TrickArrowType.BOXING_GLOVE ? 2.2 : 1.0;
                        le.push(norm.x * kb, 0.45, norm.z * kb);
                        le.hurtMarked = true;
                    }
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
