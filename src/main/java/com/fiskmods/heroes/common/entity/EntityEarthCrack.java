package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.damage.DamageProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Ground fissure Earth Crack entity ported from Fisk's Superheroes 1.7.10.
 * Levitates targets upward (~24 ticks), holds them, and slams them down at ticks 55-60
 * with damage and instant Creeper detonation.
 */
public class EntityEarthCrack extends Entity {
    public static final int TOTAL_TICKS = 60;
    public static final float DEFAULT_RADIUS = 1.5F;

    private static final EntityDataAccessor<Integer> CASTER_ID =
            SynchedEntityData.defineId(EntityEarthCrack.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TARGET_ID =
            SynchedEntityData.defineId(EntityEarthCrack.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> RADIUS =
            SynchedEntityData.defineId(EntityEarthCrack.class, EntityDataSerializers.FLOAT);

    private UUID casterUuid;
    private DamageProfile damageProfile = new DamageProfile(8.0F);
    private final Set<UUID> capturedTargetIds = new HashSet<>();

    public EntityEarthCrack(EntityType<? extends EntityEarthCrack> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    public EntityEarthCrack(Level level, LivingEntity caster, LivingEntity target, DamageProfile profile) {
        this(ModEntities.EARTH_CRACK.get(), level);
        if (caster != null) {
            this.casterUuid = caster.getUUID();
            entityData.set(CASTER_ID, caster.getId());
        }
        if (target != null) {
            entityData.set(TARGET_ID, target.getId());
            capturedTargetIds.add(target.getUUID());
            snapToGround(target.getX(), target.getY(), target.getZ());
        }
        if (profile != null) {
            this.damageProfile = profile;
        }
    }

    public EntityEarthCrack(Level level, LivingEntity caster, double x, double y, double z,
                            float radius, DamageProfile profile) {
        this(ModEntities.EARTH_CRACK.get(), level);
        if (caster != null) {
            this.casterUuid = caster.getUUID();
            entityData.set(CASTER_ID, caster.getId());
        }
        setRadius(radius);
        snapToGround(x, y, z);
        if (profile != null) {
            this.damageProfile = profile;
        }
        if (!level.isClientSide) {
            AABB box = new AABB(
                    getX() - radius, getY() - 1.0, getZ() - radius,
                    getX() + radius, getY() + 3.0, getZ() + radius
            );
            for (LivingEntity le : level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
                if (caster != null && le == caster) continue;
                capturedTargetIds.add(le.getUUID());
                if (getTargetId() < 0) {
                    entityData.set(TARGET_ID, le.getId());
                }
            }
        }
    }

    private void snapToGround(double x, double y, double z) {
        int bx = Mth.floor(x);
        int by = Mth.floor(y) - 1;
        int bz = Mth.floor(z);
        BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos(bx, by, bz);
        while (by > level().getMinBuildHeight()) {
            mpos.setY(by);
            BlockState state = level().getBlockState(mpos);
            if (!state.isAir() && state.isSolidRender(level(), mpos)) {
                break;
            }
            by--;
        }
        setPos(bx + 0.5, by + 1.0, bz + 0.5);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(CASTER_ID, -1);
        builder.define(TARGET_ID, -1);
        builder.define(RADIUS, DEFAULT_RADIUS);
    }

    public int getCasterId() {
        return entityData.get(CASTER_ID);
    }

    public int getTargetId() {
        return entityData.get(TARGET_ID);
    }

    public float getRadius() {
        return entityData.get(RADIUS);
    }

    public void setRadius(float radius) {
        entityData.set(RADIUS, Math.max(0.5F, radius));
    }

    public DamageProfile getDamageProfile() {
        return damageProfile;
    }

    public void setDamageProfile(DamageProfile profile) {
        this.damageProfile = profile != null ? profile : new DamageProfile(8.0F);
    }

    private LivingEntity resolveCaster() {
        if (casterUuid != null && level() instanceof ServerLevel sl) {
            Entity e = sl.getEntity(casterUuid);
            if (e instanceof LivingEntity le) return le;
        }
        int id = getCasterId();
        if (id >= 0) {
            Entity e = level().getEntity(id);
            if (e instanceof LivingEntity le) return le;
        }
        return null;
    }

    private List<LivingEntity> resolveTargets() {
        List<LivingEntity> list = new ArrayList<>();
        if (level() instanceof ServerLevel sl) {
            for (UUID uuid : capturedTargetIds) {
                Entity e = sl.getEntity(uuid);
                if (e instanceof LivingEntity le && le.isAlive()) {
                    list.add(le);
                }
            }
        }
        if (list.isEmpty()) {
            int tid = getTargetId();
            if (tid >= 0) {
                Entity e = level().getEntity(tid);
                if (e instanceof LivingEntity le && le.isAlive()) {
                    list.add(le);
                }
            }
        }
        return list;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isOnFire() {
        return false;
    }

    private static float curveCrests(float t) {
        return Mth.sin(t * Mth.PI);
    }

    @Override
    public void tick() {
        super.tick();
        List<LivingEntity> targets = resolveTargets();
        int liftPhaseEnd = Math.round(TOTAL_TICKS / 2.5F); // 24 ticks

        for (LivingEntity target : targets) {
            Vec3 v = target.getDeltaMovement();
            double vy = v.y;
            if (tickCount < liftPhaseEnd) {
                float progress = Math.min((float) tickCount * 2.5F / (float) TOTAL_TICKS, 1.0F);
                vy += 0.075 + 0.04 * curveCrests(progress);
            } else if (tickCount < TOTAL_TICKS - 5) {
                vy = vy * 0.9 + 0.075;
            } else {
                vy -= 0.65;
                target.resetFallDistance();
            }
            target.setDeltaMovement(0.0, vy, 0.0);
            target.hurtMarked = true;
        }

        if (!level().isClientSide && level() instanceof ServerLevel sl && tickCount % 4 == 0) {
            BlockState below = level().getBlockState(blockPosition().below());
            if (!below.isAir()) {
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, below),
                        getX(), getY() + 0.1, getZ(), 6, getRadius() * 0.5, 0.1, getRadius() * 0.5, 0.08);
            }
        }

        if (tickCount > TOTAL_TICKS || (targets.isEmpty() && tickCount > 2)) {
            if (!level().isClientSide) {
                LivingEntity caster = resolveCaster();
                boolean grief = level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
                for (LivingEntity target : targets) {
                    if (!target.isAlive()) continue;
                    if (target instanceof Creeper creeper) {
                        float power = creeper.isPowered() ? 6.0F : 3.0F;
                        Level.ExplosionInteraction interaction = grief
                                ? Level.ExplosionInteraction.MOB
                                : Level.ExplosionInteraction.NONE;
                        level().explode(creeper, creeper.getX(), creeper.getY(), creeper.getZ(), power, interaction);
                        creeper.discard();
                    } else {
                        target.invulnerableTime = 0;
                        damageProfile.apply(target, caster, damageSources().indirectMagic(this, caster), 1.0F);
                        level().playSound(null, target.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1.5F, 1.5F);
                    }
                }
                discard();
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("CasterUUID")) casterUuid = tag.getUUID("CasterUUID");
        if (tag.contains("Radius")) setRadius(tag.getFloat("Radius"));
        if (tag.contains("TargetId")) entityData.set(TARGET_ID, tag.getInt("TargetId"));
        if (tag.contains("DamageProfile", Tag.TAG_COMPOUND)) {
            damageProfile = EntityBatarang.loadDamageProfile(tag.getCompound("DamageProfile"));
        }
        capturedTargetIds.clear();
        if (tag.contains("CapturedTargets", Tag.TAG_LIST)) {
            ListTag list = tag.getList("CapturedTargets", Tag.TAG_INT_ARRAY);
            for (Tag t : list) {
                capturedTargetIds.add(NbtUtils.loadUUID(t));
            }
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (casterUuid != null) tag.putUUID("CasterUUID", casterUuid);
        tag.putFloat("Radius", getRadius());
        tag.putInt("TargetId", getTargetId());
        if (damageProfile != null) {
            tag.put("DamageProfile", EntityBatarang.saveDamageProfile(damageProfile));
        }
        if (!capturedTargetIds.isEmpty()) {
            ListTag list = new ListTag();
            for (UUID uuid : capturedTargetIds) {
                list.add(NbtUtils.createUUID(uuid));
            }
            tag.put("CapturedTargets", list);
        }
    }
}
