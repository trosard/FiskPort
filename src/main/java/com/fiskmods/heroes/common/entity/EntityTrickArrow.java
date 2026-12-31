package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.config.Rule;
import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import com.fiskmods.heroes.common.item.TrickArrowType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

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

    private static final EntityDataAccessor<Integer> MODE =
            SynchedEntityData.defineId(EntityTrickArrow.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ARROW_TYPE =
            SynchedEntityData.defineId(EntityTrickArrow.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> GRAPPLE_ACTIVE =
            SynchedEntityData.defineId(EntityTrickArrow.class, EntityDataSerializers.BOOLEAN);

    private boolean triggered = false;
    private int slimeBounces = 0;
    private int pulseTicks = 0;
    private BlockPos stuckBlockPos = null;
    private int grappleTicks = 0;
    private int stuckTicks = 0;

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
        applyTypeFlags(mode.arrowType);
    }

    public EntityTrickArrow(Level level, LivingEntity shooter, ItemStack pickupStack, TrickArrowType type) {
        this(level, shooter, pickupStack, null, type);
    }

    public EntityTrickArrow(Level level, LivingEntity shooter, ItemStack pickupStack, ItemStack weaponStack, TrickArrowType type) {
        super(ModEntities.TRICK_ARROW.get(), shooter, level, pickupStack, weaponStack);
        setArrowType(type);
        setMode(mapTypeToMode(type));
        applyTypeFlags(type);
    }

    private void applyTypeFlags(TrickArrowType type) {
        if (type == TrickArrowType.GLITCH) {
            this.noPhysics = true;
        }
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

    public boolean isUncatchable() {
        return getArrowType() == TrickArrowType.EXCESSIVE;
    }

    public boolean canPierceDurability(LivingEntity target) {
        TrickArrowType type = getArrowType();
        if (type == TrickArrowType.VIBRANIUM || type == TrickArrowType.TUTRIDIUM) {
            return true;
        }
        if (type == TrickArrowType.BLAZE && target != null) {
            Hero hero = HeroTracker.get(target);
            return hero != null && hero.hasEnabledModifier(target, Modifier.METAL_SKIN);
        }
        return false;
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
        builder.define(GRAPPLE_ACTIVE, false);
    }

    public boolean isGrappleActive() {
        return entityData.get(GRAPPLE_ACTIVE);
    }

    public void setGrappleActive(boolean active) {
        entityData.set(GRAPPLE_ACTIVE, active);
    }

    public boolean isPulseActive() {
        return pulseTicks > 0;
    }

    public BlockPos getStuckBlockPos() {
        return stuckBlockPos;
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
        applyTypeFlags(type);
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return getArrowType().createStack();
    }

    @Override
    public void tick() {
        TrickArrowType type = getArrowType();
        if (type == TrickArrowType.GLITCH) {
            this.noPhysics = true;
            this.inGround = false;
            if (!level().isClientSide && tickCount > 120) {
                discard();
                return;
            }
        }

        super.tick();

        if (!level().isClientSide && level() instanceof ServerLevel sl) {
            // Trailing particles for PULSE and BLAZE
            if (type == TrickArrowType.PULSE && !inGround && random.nextFloat() < 0.5F) {
                sl.sendParticles(new DustParticleOptions(new Vector3f(1.0F, 0.1F, 0.1F), 0.7F),
                        getX(), getY(), getZ(), 1, 0.04, 0.04, 0.04, 0.0);
            } else if (type == TrickArrowType.BLAZE && !inGround) {
                sl.sendParticles(ParticleTypes.FLAME, getX(), getY(), getZ(), 2, 0.06, 0.06, 0.06, 0.01);
            }

            // PULSE redstone pulse active ticker
            if (type == TrickArrowType.PULSE && pulseTicks > 0) {
                pulseTicks--;
                if (stuckBlockPos != null) {
                    level().updateNeighborsAt(stuckBlockPos, level().getBlockState(stuckBlockPos).getBlock());
                    for (Direction d : Direction.values()) {
                        BlockPos adj = stuckBlockPos.relative(d);
                        level().neighborChanged(adj, level().getBlockState(stuckBlockPos).getBlock(), stuckBlockPos);
                    }
                    // Detonate nearby stuck DETONATOR arrows powered by this redstone pulse
                    AABB detBox = new AABB(stuckBlockPos).inflate(2.5);
                    for (EntityTrickArrow other : level().getEntitiesOfClass(EntityTrickArrow.class, detBox)) {
                        if (other != this && other.getArrowType() == TrickArrowType.DETONATOR && other.inGround) {
                            other.detonateFromPulse();
                        }
                    }
                }
            }

            // DETONATOR: stay stuck up to 6000 ticks, detonate when receiving redstone power
            if (type == TrickArrowType.DETONATOR && inGround) {
                stuckTicks++;
                if (stuckBlockPos != null && level().hasNeighborSignal(stuckBlockPos)) {
                    detonateFromPulse();
                    return;
                }
                if (stuckTicks >= 6000) {
                    discard();
                    return;
                }
            }

            // GRAPPLING_HOOK / VINE continuous pull tether
            if (isGrappleActive() && (type == TrickArrowType.GRAPPLING_HOOK || type == TrickArrowType.VINE)) {
                Entity owner = getOwner();
                grappleTicks++;
                if (owner == null || !owner.isAlive() || (owner instanceof LivingEntity le && le.swinging) || grappleTicks > 100 || distanceTo(owner) < 1.8F) {
                    setGrappleActive(false);
                    if (grappleTicks > 100) discard();
                } else {
                    Vec3 toHook = position().subtract(owner.position());
                    double dist = toHook.length();
                    if (dist > 0.1) {
                        Vec3 dir = toHook.scale(1.0 / dist);
                        double scale = Math.min(dist / 4.0, 1.0) * 0.35;
                        Vec3 cur = owner.getDeltaMovement();
                        double nx = cur.x * 0.88 + dir.x * scale;
                        double ny = cur.y * 0.88 + dir.y * scale;
                        double nz = cur.z * 0.88 + dir.z * scale;
                        owner.setDeltaMovement(nx, ny, nz);
                        owner.hurtMarked = true;
                        if (ny >= 0.0 || dir.y >= 0.0) {
                            owner.resetFallDistance();
                        }
                    }
                }
            }
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        TrickArrowType type = getArrowType();
        if (type == TrickArrowType.DETONATOR || type == TrickArrowType.PULSE) {
            return;
        }
        Entity hitEntity = result.getEntity();
        if (hitEntity instanceof LivingEntity living && canPierceDurability(living) && !level().isClientSide) {
            for (EquipmentSlot slot : HeroTracker.ARMOR_SLOTS) {
                ItemStack piece = living.getItemBySlot(slot);
                if (!piece.isEmpty() && piece.isDamageableItem()) {
                    piece.hurtAndBreak(2, living, slot);
                }
            }
        }
        super.onHitEntity(result);
        triggerEffect(hitEntity, hitEntity.blockPosition(), null);
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        TrickArrowType type = getArrowType();
        if (type == TrickArrowType.GLITCH) {
            return;
        }
        if (type == TrickArrowType.SLIME && slimeBounces < 3) {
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
        this.stuckBlockPos = result.getBlockPos();
        super.onHitBlock(result);
        Direction face = result.getDirection();
        triggerEffect(null, result.getBlockPos().relative(face), face);
    }

    private void triggerEffect(Entity hitEntity, BlockPos impactPos, Direction hitFace) {
        if (triggered || level().isClientSide) return;
        TrickArrowType type = getArrowType();
        Mode mode = getMode();

        if (type == TrickArrowType.DETONATOR) {
            // Do NOT explode on impact; arm until stuck block receives redstone signal
            return;
        }

        triggered = true;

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
            case EXPLOSIVE, TRIPLE_EXPLOSIVE -> {
                float radius = type == TrickArrowType.TRIPLE_EXPLOSIVE ? 1.8F : 2.2F;
                level().explode(this, getX(), getY(), getZ(), radius, Level.ExplosionInteraction.NONE);
                discard();
            }
            case EXPLOSIVE_PUFFERFISH -> {
                level().explode(this, getX(), getY(), getZ(), 1.8F, Level.ExplosionInteraction.NONE);
                applyAoeEffect(3.5, new MobEffectInstance(MobEffects.POISON, 120, 1));
                discard();
            }
            case PUFFERFISH -> {
                if (hitEntity instanceof LivingEntity le) {
                    le.addEffect(new MobEffectInstance(MobEffects.POISON, 160, 1));
                    le.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100, 0));
                }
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
            }
            case TUTRIDIUM -> {
                if (hitEntity instanceof LivingEntity le) {
                    int dur = Rule.TICKS_TUTRIDIUMARROW.getHero(getOwner());
                    HeroEntityData hData = le.getData(ModAttachments.HERO_DATA);
                    hData.setStatusEffect("tutridium", Math.max(hData.getStatusEffectTicks("tutridium"), dur));
                    le.addEffect(new MobEffectInstance(MobEffects.POISON, Math.min(dur, 200), 1));
                    le.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, Math.min(dur, 200), 1));
                    le.hurt(damageSources().magic(), 3.0F);
                }
                if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY(), getZ(), 16, 0.4, 0.4, 0.4, 0.08);
                }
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
            }
            case BLAZE -> {
                if (hitEntity instanceof LivingEntity le) {
                    Hero targetHero = HeroTracker.get(le);
                    if (targetHero != null && targetHero.hasEnabledModifier(le, Modifier.METAL_SKIN)) {
                        HeroEntityData tData = le.getData(ModAttachments.HERO_DATA);
                        int heatDiv = Math.max(1, Rule.TICKS_METALSKIN_BLAZEARROW.get());
                        tData.setFloat("fiskheroes:metal_heat", Math.min(1.0F, tData.getFloat("fiskheroes:metal_heat") + 1.0F / heatDiv));
                        tData.setInt("fiskheroes:metal_heat_cooldown", 1);
                    }
                }
                if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.FLAME, getX(), getY(), getZ(), 25, 0.8, 0.6, 0.8, 0.08);
                }
                for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3.0))) {
                    if (e != getOwner()) {
                        e.hurt(damageSources().onFire(), 8.0F);
                        e.igniteForSeconds(5);
                    }
                }
                discard();
            }
            case FIREBALL, FIRE_CHARGE -> {
                if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.FLAME, getX(), getY(), getZ(), 25, 0.8, 0.6, 0.8, 0.08);
                }
                for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3.0))) {
                    if (e != getOwner()) {
                        e.hurt(damageSources().onFire(), 6.0F);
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
            case SMOKE_BOMB -> {
                if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, getX(), getY() + 0.5, getZ(), 50, 2.0, 1.2, 2.0, 0.02);
                }
                applyAoeEffect(4.0, new MobEffectInstance(MobEffects.BLINDNESS, 100, 0));
                discard();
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
            }
            case PULSE -> {
                // Authentic 1.7.10 PULSE arrow: triggers a redstone pulse on the hit block instead of lightning
                if (stuckBlockPos != null) {
                    pulseTicks = 20;
                    BlockState state = level().getBlockState(stuckBlockPos);
                    if (state.getBlock() instanceof net.minecraft.world.level.block.ButtonBlock btn) {
                        Player p = getOwner() instanceof Player pl ? pl : null;
                        btn.press(state, level(), stuckBlockPos, p);
                    } else if (state.is(Blocks.TNT)) {
                        net.minecraft.world.level.block.TntBlock.explode(level(), stuckBlockPos);
                        level().removeBlock(stuckBlockPos, false);
                    } else {
                        level().updateNeighborsAt(stuckBlockPos, state.getBlock());
                        for (Direction d : Direction.values()) {
                            BlockPos adj = stuckBlockPos.relative(d);
                            BlockState adjState = level().getBlockState(adj);
                            if (adjState.is(Blocks.REDSTONE_LAMP)) {
                                level().setBlockAndUpdate(adj, adjState.setValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT, true));
                            } else if (adjState.is(Blocks.TNT)) {
                                net.minecraft.world.level.block.TntBlock.explode(level(), adj);
                                level().removeBlock(adj, false);
                            }
                            level().neighborChanged(adj, state.getBlock(), stuckBlockPos);
                        }
                    }
                }
                if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(new DustParticleOptions(new Vector3f(1.0F, 0.1F, 0.1F), 1.0F),
                            getX(), getY(), getZ(), 12, 0.35, 0.35, 0.35, 0.02);
                }
                level().playSound(null, blockPosition(), SoundEvents.REDSTONE_TORCH_BURNOUT, SoundSource.NEUTRAL, 0.8F, 1.5F);
            }
            case GRAPPLING_HOOK, VINE -> {
                setGrappleActive(true);
                grappleTicks = 0;
            }
            case BOXING_GLOVE -> {
                if (hitEntity instanceof LivingEntity le) {
                    Vec3 dir = getDeltaMovement();
                    if (dir.lengthSqr() > 1e-4) {
                        Vec3 norm = dir.normalize();
                        le.push(norm.x * 2.2, 0.45, norm.z * 2.2);
                        le.hurtMarked = true;
                    }
                }
            }
            case CACTUS -> {
                // Burst of 20 EntityCactusSpike projectiles + small non-griefing explosion
                int count = 20 + random.nextInt(2);
                LivingEntity shooter = getOwner() instanceof LivingEntity le ? le : null;
                DamageProfile spikeProfile = new DamageProfile(2.0F);
                Vec3 step = new Vec3(getX() - xo, getY() - yo, getZ() - zo);
                for (int i = 0; i < count; i++) {
                    EntityCactusSpike spike = shooter != null
                            ? new EntityCactusSpike(level(), shooter, spikeProfile)
                            : new EntityCactusSpike(ModEntities.CACTUS_SPIKE.get(), level());
                    spike.setPos(getX(), getY(), getZ());
                    double vx = (step.x / 0.05) * 0.12 + (random.nextDouble() * 2.0 - 1.0) * 0.45;
                    double vy = (step.y / 0.05) * 0.12 + (random.nextDouble() * 2.0 - 1.0) * 0.45 + 0.15;
                    double vz = (step.z / 0.05) * 0.12 + (random.nextDouble() * 2.0 - 1.0) * 0.45;
                    spike.setDeltaMovement(vx, vy, vz);
                    level().addFreshEntity(spike);
                }
                level().explode(this, getX(), getY(), getZ(), 1.999F, Level.ExplosionInteraction.NONE);
                discard();
            }
            case FIREWORK -> {
                float radius = 5.0F;
                int strength = 120;
                ItemStack pickup = getPickupItemStackOrigin();
                Fireworks fw = pickup.get(DataComponents.FIREWORKS);
                if (fw != null && !fw.explosions().isEmpty()) {
                    for (var exp : fw.explosions()) {
                        if (exp.hasTwinkle()) strength += 20;
                        if (exp.hasTrail()) strength += 30;
                        radius = switch (exp.shape()) {
                            case LARGE_BALL -> Math.max(radius, 8.0F);
                            case STAR -> Math.max(radius, 5.0F);
                            case CREEPER -> { strength += 20; yield Math.max(radius, 4.0F); }
                            default -> Math.max(radius, 4.0F);
                        };
                    }
                }
                if (level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.FIREWORK, getX(), getY(), getZ(), 35, 0.8, 0.8, 0.8, 0.15);
                    sl.sendParticles(ParticleTypes.FLASH, getX(), getY(), getZ(), 2, 0.2, 0.2, 0.2, 0.0);
                }
                level().playSound(null, blockPosition(), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.NEUTRAL, 1.4F, 1.0F);
                AABB box = getBoundingBox().inflate(radius);
                for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, box)) {
                    if (e instanceof Creeper creeper) {
                        creeper.ignite();
                    } else {
                        float scale = e == hitEntity ? 1.0F : Mth.clamp(1.0F - (float) (e.distanceTo(this) / radius), 0.15F, 1.0F);
                        int dur = Mth.ceil(scale * strength);
                        HeroEntityData hData = e.getData(ModAttachments.HERO_DATA);
                        hData.setStatusEffect("flashbang", Math.max(hData.getStatusEffectTicks("flashbang"), dur));
                        e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, dur, 0));
                        e.addEffect(new MobEffectInstance(MobEffects.CONFUSION, dur, 0));
                        if (e != getOwner()) {
                            e.hurt(damageSources().indirectMagic(this, getOwner()), 5.0F * scale);
                            Vec3 launch = e.position().subtract(position());
                            if (launch.lengthSqr() > 1e-4) {
                                Vec3 norm = launch.normalize().scale(0.8 * scale);
                                e.push(norm.x, 0.4 * scale, norm.z);
                                e.hurtMarked = true;
                            }
                        }
                    }
                }
                discard();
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
            }
            case GROSS -> {
                applyAoeEffect(2.5, new MobEffectInstance(MobEffects.CONFUSION, 140, 0));
                applyAoeEffect(2.5, new MobEffectInstance(MobEffects.HUNGER, 140, 1));
                discard();
            }
            case GLITCH -> {
                if (hitEntity instanceof LivingEntity le) {
                    double ox = (random.nextDouble() - 0.5) * 6.0;
                    double oz = (random.nextDouble() - 0.5) * 6.0;
                    le.teleportTo(le.getX() + ox, le.getY() + 0.25, le.getZ() + oz);
                    le.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
                }
            }
            case PHANTOM -> {
                if (hitEntity instanceof LivingEntity le) {
                    int dur = Rule.TICKS_PHANTOMARROW.getHero(getOwner());
                    HeroEntityData hData = le.getData(ModAttachments.HERO_DATA);
                    hData.setStatusEffect("phase_suppressant", Math.max(hData.getStatusEffectTicks("phase_suppressant"), dur));
                    if (hData.getBool("fiskheroes:intangible")) {
                        hData.setBool("fiskheroes:intangible", false);
                    }
                    le.addEffect(new MobEffectInstance(MobEffects.GLOWING, Math.min(dur, 200), 0));
                }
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

    private void detonateFromPulse() {
        if (level().isClientSide || isRemoved()) return;
        boolean grief = level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
        level().explode(this, getX(), getY(), getZ(), 4.0F,
                grief ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
        discard();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("ArrowMode", getMode().ordinal());
        tag.putInt("ArrowType", getArrowType().id);
        tag.putInt("StuckTicks", stuckTicks);
        tag.putInt("PulseTicks", pulseTicks);
        tag.putBoolean("GrappleActive", isGrappleActive());
        if (stuckBlockPos != null) {
            tag.putInt("StuckX", stuckBlockPos.getX());
            tag.putInt("StuckY", stuckBlockPos.getY());
            tag.putInt("StuckZ", stuckBlockPos.getZ());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setMode(Mode.byOrdinal(tag.getInt("ArrowMode")));
        if (tag.contains("ArrowType")) {
            setArrowType(TrickArrowType.byId(tag.getInt("ArrowType")));
        }
        stuckTicks = tag.getInt("StuckTicks");
        pulseTicks = tag.getInt("PulseTicks");
        setGrappleActive(tag.getBoolean("GrappleActive"));
        if (tag.contains("StuckX")) {
            stuckBlockPos = new BlockPos(tag.getInt("StuckX"), tag.getInt("StuckY"), tag.getInt("StuckZ"));
        }
    }
}
