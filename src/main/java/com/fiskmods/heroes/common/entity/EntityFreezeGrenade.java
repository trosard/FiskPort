package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Throwable Freeze Grenade ported from Fisk's Superheroes 1.7.10.
 * Creates a 3-block AoE ice coating using {@code ModBlocks.ICE_LAYER},
 * freezes water to {@code Blocks.ICE}, and applies freeze damage/slowness.
 */
public class EntityFreezeGrenade extends ThrowableProjectile {
    public static final float DEFAULT_RADIUS = 3.0F;

    private DamageProfile damageProfile = new DamageProfile(6.0F);
    private float radius = DEFAULT_RADIUS;

    public EntityFreezeGrenade(EntityType<? extends EntityFreezeGrenade> type, Level level) {
        super(type, level);
    }

    public EntityFreezeGrenade(Level level, LivingEntity shooter) {
        this(level, shooter, null);
    }

    public EntityFreezeGrenade(Level level, LivingEntity shooter, DamageProfile profile) {
        super(ModEntities.FREEZE_GRENADE.get(), shooter, level);
        if (profile != null) {
            this.damageProfile = profile;
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected double getDefaultGravity() {
        return 0.05;
    }

    public float getVelocityFactor() {
        return 1.25F;
    }

    public DamageProfile getDamageProfile() {
        return damageProfile;
    }

    public void setDamageProfile(DamageProfile profile) {
        this.damageProfile = profile != null ? profile : new DamageProfile(6.0F);
    }

    public float getRadius() {
        return radius;
    }

    public void setRadius(float radius) {
        this.radius = Math.max(1.0F, radius);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount > 1200) {
            discard();
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!level().isClientSide) {
            Vec3 loc = result.getLocation();
            setPos(loc.x, loc.y, loc.z);
            createFreezeExplosion(loc.x, loc.y, loc.z, radius);
            discard();
        }
    }

    private void createFreezeExplosion(double x, double y, double z, float r) {
        Level level = level();
        int ir = Mth.ceil(r);
        BlockPos center = BlockPos.containing(x, y, z);
        BlockState iceLayerState = ModBlocks.ICE_LAYER.get().defaultBlockState();
        double rSq = r * r;

        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-ir, -ir, -ir), center.offset(ir, ir, ir))) {
            double distSq = pos.distToCenterSqr(x, y, z);
            if (distSq > rSq) continue;
            BlockState state = level.getBlockState(pos);
            if (state.is(Blocks.WATER) && level.getFluidState(pos).isSource()) {
                level.setBlockAndUpdate(pos, Blocks.ICE.defaultBlockState());
            } else if (state.is(Blocks.LAVA) && level.getFluidState(pos).isSource()) {
                level.setBlockAndUpdate(pos, Blocks.OBSIDIAN.defaultBlockState());
            } else if (state.isAir() && iceLayerState.canSurvive(level, pos)) {
                level.setBlockAndUpdate(pos, iceLayerState);
            } else if (state.is(Blocks.FIRE)) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
        }

        Entity owner = getOwner();
        LivingEntity attacker = owner instanceof LivingEntity le ? le : null;
        DamageSource freezeSrc = new DamageSource(
                level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.FREEZE),
                this, owner);
        AABB box = new AABB(x - r, y - r, z - r, x + r, y + r, z + r).inflate(0.5);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (target == owner) continue;
            double dist = Math.sqrt(target.distanceToSqr(x, y, z));
            if (dist <= r + 0.5) {
                float scale = (float) Mth.clamp(1.0 - dist / (r + 1.0), 0.25, 1.0);
                damageProfile.apply(target, attacker, freezeSrc, scale);
                target.setTicksFrozen(Math.min(340, target.getTicksFrozen() + Mth.ceil(200 * scale)));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, Mth.ceil(160 * scale), 3));
            }
        }

        if (level instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.SNOWFLAKE, x, y + 0.2, z, 55, r * 0.55, r * 0.4, r * 0.55, 0.06);
        }
        level.playSound(null, center, ModSounds.ENTITY_FREEZEGRENADE_FREEZE.get(), SoundSource.PLAYERS, 1.2F, 1.0F);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Radius", radius);
        if (damageProfile != null) {
            tag.put("DamageProfile", EntityBatarang.saveDamageProfile(damageProfile));
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Radius")) {
            setRadius(tag.getFloat("Radius"));
        }
        if (tag.contains("DamageProfile", Tag.TAG_COMPOUND)) {
            damageProfile = EntityBatarang.loadDamageProfile(tag.getCompound("DamageProfile"));
        }
    }
}
