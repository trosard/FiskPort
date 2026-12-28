package com.fiskmods.heroes.common.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Dual-anchor grappling tether connecting a hooked entity to a second anchor point/wall
 * and pulling/slamming them into it. Syncs entity/anchor data for {@code GrappleHookRenderer}.
 */
public class EntityGrapplingPair extends ThrowableProjectile {
    public static final int DEFAULT_LIFESPAN = 100;

    private static final EntityDataAccessor<Integer> OWNER_ID =
            SynchedEntityData.defineId(EntityGrapplingPair.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HOOKED_ENTITY_ID =
            SynchedEntityData.defineId(EntityGrapplingPair.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> IN_GROUND =
            SynchedEntityData.defineId(EntityGrapplingPair.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<BlockPos> ANCHOR_POS =
            SynchedEntityData.defineId(EntityGrapplingPair.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Float> GRAPPLE_TIMER =
            SynchedEntityData.defineId(EntityGrapplingPair.class, EntityDataSerializers.FLOAT);

    private int lifespan = DEFAULT_LIFESPAN;
    private boolean slammed = false;
    public float prevGrappleTimer = 0.0F;

    public EntityGrapplingPair(EntityType<? extends EntityGrapplingPair> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.noCulling = true;
    }

    public EntityGrapplingPair(Level level, LivingEntity shooter, Entity hookedEntity) {
        super(ModEntities.GRAPPLING_PAIR.get(), shooter, level);
        this.setNoGravity(true);
        this.noCulling = true;
        if (shooter != null) {
            entityData.set(OWNER_ID, shooter.getId());
        }
        if (hookedEntity != null) {
            entityData.set(HOOKED_ENTITY_ID, hookedEntity.getId());
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER_ID, -1);
        builder.define(HOOKED_ENTITY_ID, -1);
        builder.define(IN_GROUND, false);
        builder.define(ANCHOR_POS, BlockPos.ZERO);
        builder.define(GRAPPLE_TIMER, 0.0F);
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0;
    }

    public int getOwnerId() {
        return entityData.get(OWNER_ID);
    }

    public int getHookedEntityId() {
        return entityData.get(HOOKED_ENTITY_ID);
    }

    public void setHookedEntity(Entity entity) {
        entityData.set(HOOKED_ENTITY_ID, entity != null ? entity.getId() : -1);
    }

    public Entity getHookedEntity() {
        int id = getHookedEntityId();
        return id >= 0 ? level().getEntity(id) : null;
    }

    public boolean isInGround() {
        return entityData.get(IN_GROUND);
    }

    public BlockPos getAnchorPos() {
        return entityData.get(ANCHOR_POS);
    }

    public void setAnchorPos(BlockPos pos) {
        entityData.set(ANCHOR_POS, pos != null ? pos : BlockPos.ZERO);
    }

    public float getGrappleTimer() {
        return entityData.get(GRAPPLE_TIMER);
    }

    private void setGrappleTimer(float timer) {
        entityData.set(GRAPPLE_TIMER, timer);
    }

    public int getLifespan() {
        return lifespan;
    }

    public void setLifespan(int lifespan) {
        this.lifespan = Math.max(20, lifespan);
    }

    @Override
    public void tick() {
        this.prevGrappleTimer = getGrappleTimer();

        if (!level().isClientSide && tickCount > lifespan) {
            discard();
            return;
        }

        Entity hooked = getHookedEntity();
        if (isInGround()) {
            baseTick();
            float timer = getGrappleTimer();
            if (timer < 1.0F && !level().isClientSide) {
                setGrappleTimer(Math.min(1.0F, timer + 0.2F));
            }

            if (hooked == null || !hooked.isAlive()) {
                if (!level().isClientSide) discard();
                return;
            }

            Vec3 diff = position().subtract(hooked.position());
            double dist = diff.length();
            if (dist > 0.05) {
                Vec3 dir = diff.scale(1.0 / dist);
                double damping = 0.9;
                double strength = Math.min(dist / 4.0, 1.0) * 0.45;
                Vec3 cur = hooked.getDeltaMovement();
                double nx = cur.x * damping + dir.x * strength;
                double ny = cur.y * damping + dir.y * strength;
                double nz = cur.z * damping + dir.z * strength;
                hooked.setDeltaMovement(nx, ny, nz);
                hooked.hurtMarked = true;
                if (ny >= 0.0 || dir.y >= 0.0) {
                    hooked.resetFallDistance();
                }
            }

            if (!level().isClientSide && !slammed && dist < 1.45) {
                slammed = true;
                Entity owner = getOwner();
                hooked.hurt(damageSources().thrown(this, owner), 5.0F);
                level().playSound(null, blockPosition(), SoundEvents.ANVIL_FALL, SoundSource.PLAYERS, 0.7F, 1.2F);
                discard();
            }
            return;
        }

        super.tick();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (isInGround()) return;
        Vec3 hit = result.getLocation();
        setPos(hit.x, hit.y, hit.z);
        setDeltaMovement(Vec3.ZERO);
        setAnchorPos(result.getBlockPos());
        entityData.set(IN_GROUND, true);
        if (!level().isClientSide) {
            level().playSound(null, result.getBlockPos(), SoundEvents.FISHING_BOBBER_THROW, SoundSource.PLAYERS, 0.9F, 1.2F);
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("OwnerId", getOwnerId());
        tag.putInt("HookedEntityId", getHookedEntityId());
        tag.putBoolean("InGround", isInGround());
        BlockPos ap = getAnchorPos();
        tag.putInt("AnchorX", ap.getX());
        tag.putInt("AnchorY", ap.getY());
        tag.putInt("AnchorZ", ap.getZ());
        tag.putInt("Lifespan", lifespan);
        tag.putBoolean("Slammed", slammed);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("OwnerId")) entityData.set(OWNER_ID, tag.getInt("OwnerId"));
        if (tag.contains("HookedEntityId")) entityData.set(HOOKED_ENTITY_ID, tag.getInt("HookedEntityId"));
        entityData.set(IN_GROUND, tag.getBoolean("InGround"));
        if (tag.contains("AnchorX")) {
            setAnchorPos(new BlockPos(tag.getInt("AnchorX"), tag.getInt("AnchorY"), tag.getInt("AnchorZ")));
        }
        if (tag.contains("Lifespan")) lifespan = tag.getInt("Lifespan");
        slammed = tag.getBoolean("Slammed");
    }
}
