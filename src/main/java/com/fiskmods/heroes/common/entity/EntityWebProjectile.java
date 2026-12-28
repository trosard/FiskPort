package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Unified Web Projectile covering Fisk's Superheroes 1.7.10 web variants:
 * {@link WebType#STICKY}, {@link WebType#IMPACT}, {@link WebType#RAPID}, and {@link WebType#RICOCHET}.
 */
public class EntityWebProjectile extends ThrowableProjectile {
    public enum WebType {
        STICKY,
        IMPACT,
        RAPID,
        RICOCHET;

        public static WebType byId(int id) {
            WebType[] values = values();
            return values[Mth.clamp(id, 0, values.length - 1)];
        }
    }

    private static final int MAX_RICOCHET_BOUNCES = 3;

    private static final EntityDataAccessor<Integer> WEB_TYPE =
            SynchedEntityData.defineId(EntityWebProjectile.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HOOKED_ENTITY_ID =
            SynchedEntityData.defineId(EntityWebProjectile.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SIDE =
            SynchedEntityData.defineId(EntityWebProjectile.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BOUNCE_COUNT =
            SynchedEntityData.defineId(EntityWebProjectile.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> IN_GROUND =
            SynchedEntityData.defineId(EntityWebProjectile.class, EntityDataSerializers.BOOLEAN);

    private DamageProfile damageProfile = new DamageProfile(2.0F);
    private int maxLifespan = 120;
    private int stuckTime = 0;
    private BlockPos stuckPos = null;
    private double stickyOffsetY = 0.4;

    public EntityWebProjectile(EntityType<? extends EntityWebProjectile> type, Level level) {
        super(type, level);
    }

    public EntityWebProjectile(Level level, LivingEntity shooter, WebType webType) {
        this(level, shooter, webType, null, 0, 120);
    }

    public EntityWebProjectile(Level level, LivingEntity shooter, WebType webType, DamageProfile profile, int side, int lifespan) {
        super(ModEntities.WEB_PROJECTILE.get(), shooter, level);
        setWebType(webType);
        setSide(side);
        this.maxLifespan = Math.max(20, lifespan);
        if (profile != null) {
            this.damageProfile = profile;
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(WEB_TYPE, WebType.IMPACT.ordinal());
        builder.define(HOOKED_ENTITY_ID, -1);
        builder.define(SIDE, 0);
        builder.define(BOUNCE_COUNT, 0);
        builder.define(IN_GROUND, false);
    }

    public WebType getWebType() {
        return WebType.byId(entityData.get(WEB_TYPE));
    }

    public void setWebType(WebType webType) {
        entityData.set(WEB_TYPE, (webType != null ? webType : WebType.IMPACT).ordinal());
    }

    public int getHookedEntityId() {
        return entityData.get(HOOKED_ENTITY_ID);
    }

    private void setHookedEntityId(int id) {
        entityData.set(HOOKED_ENTITY_ID, id);
    }

    public int getSide() {
        return entityData.get(SIDE);
    }

    public void setSide(int side) {
        entityData.set(SIDE, side);
    }

    public int getBounceCount() {
        return entityData.get(BOUNCE_COUNT);
    }

    private void setBounceCount(int bounces) {
        entityData.set(BOUNCE_COUNT, Math.max(0, bounces));
    }

    public boolean isInGround() {
        return entityData.get(IN_GROUND);
    }

    private void setInGround(boolean inGround) {
        entityData.set(IN_GROUND, inGround);
    }

    public DamageProfile getDamageProfile() {
        return damageProfile;
    }

    public void setDamageProfile(DamageProfile profile) {
        this.damageProfile = profile != null ? profile : new DamageProfile(2.0F);
    }

    public int getMaxLifespan() {
        return maxLifespan;
    }

    public void setMaxLifespan(int maxLifespan) {
        this.maxLifespan = Math.max(10, maxLifespan);
    }

    public float getVelocityFactor() {
        return switch (getWebType()) {
            case RICOCHET -> 6.0F;
            case RAPID -> 4.0F;
            case IMPACT -> 3.25F;
            case STICKY -> 2.75F;
        };
    }

    public float getStrayFactor() {
        return getWebType() == WebType.RAPID ? 0.75F : 1.0F;
    }

    @Override
    protected double getDefaultGravity() {
        return getWebType() == WebType.RAPID ? 0.015 : 0.025;
    }

    @Override
    public void tick() {
        WebType type = getWebType();
        int hookedId = getHookedEntityId();

        if (type == WebType.STICKY && hookedId >= 0) {
            baseTick();
            Entity hooked = level().getEntity(hookedId);
            if (hooked == null || !hooked.isAlive()) {
                if (!level().isClientSide) discard();
                return;
            }
            this.noPhysics = true;
            setDeltaMovement(Vec3.ZERO);
            setPos(hooked.getX(), hooked.getY() + hooked.getBbHeight() * 0.5, hooked.getZ());

            if (!level().isClientSide) {
                if (hooked instanceof LivingEntity living) {
                    if (stickyOffsetY < 0.75 || tickCount % 10 == 0) {
                        HeroEntityData data = living.getData(ModAttachments.HERO_DATA);
                        int prevSlow = data.getStatusEffectTicks("web_slowness");
                        data.setStatusEffect("web_slowness", Math.max(prevSlow, 30));
                        int amp = Math.min(4, prevSlow / 25);
                        living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, amp, true, false, true));
                    }
                    Vec3 v = living.getDeltaMovement();
                    living.setDeltaMovement(v.x * 0.72, v.y, v.z * 0.72);
                }
                if (++stuckTime >= maxLifespan) {
                    discard();
                }
            }
            return;
        }

        if (isInGround()) {
            baseTick();
            if (!level().isClientSide) {
                if (stuckPos != null && level().isEmptyBlock(stuckPos)) {
                    discard();
                } else if (++stuckTime >= maxLifespan) {
                    discard();
                }
            }
            return;
        }

        super.tick();
        if (!level().isClientSide && tickCount > maxLifespan * 2) {
            discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        Entity owner = getOwner();
        if (target == owner || isInGround() || getHookedEntityId() >= 0) return;

        if (!level().isClientSide) {
            WebType type = getWebType();
            LivingEntity attacker = owner instanceof LivingEntity le ? le : null;
            if (target instanceof LivingEntity living) {
                switch (type) {
                    case STICKY -> {
                        this.stickyOffsetY = Mth.clamp(result.getLocation().y - living.getY(), 0.0, living.getBbHeight());
                        setHookedEntityId(living.getId());
                        setDeltaMovement(Vec3.ZERO);
                        setNoGravity(true);
                        stuckTime = 0;
                        living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2, true, true, true));
                        spawnWebBurst(result.getLocation(), 8);
                        level().playSound(null, living.blockPosition(), ModSounds.ENTITY_WEB_BOUNCE.get(), SoundSource.PLAYERS, 0.7F, 1.2F);
                        return;
                    }
                    case IMPACT -> {
                        damageProfile.apply(living, attacker, damageSources().thrown(this, owner), 1.0F);
                        Vec3 dir = getDeltaMovement();
                        if (dir.lengthSqr() > 1e-4) {
                            Vec3 norm = dir.normalize();
                            living.push(norm.x * 1.4, 0.35, norm.z * 1.4);
                            living.hurtMarked = true;
                        }
                        living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 4, true, true, true));
                        living.getData(ModAttachments.HERO_DATA).setStatusEffect("web_slowness", 80);
                        spawnWebBurst(result.getLocation(), 14);
                        level().playSound(null, living.blockPosition(), ModSounds.ENTITY_WEB_BOUNCE.get(), SoundSource.PLAYERS, 1.0F, 0.9F);
                        discard();
                        return;
                    }
                    case RAPID -> {
                        damageProfile.apply(living, attacker, damageSources().thrown(this, owner), 0.75F);
                        living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, true, true, true));
                        spawnWebBurst(result.getLocation(), 6);
                        discard();
                        return;
                    }
                    case RICOCHET -> {
                        damageProfile.apply(living, attacker, damageSources().thrown(this, owner), 1.1F);
                        living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2, true, true, true));
                        spawnWebBurst(result.getLocation(), 10);
                        discard();
                        return;
                    }
                }
            }
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (isInGround() || getHookedEntityId() >= 0) return;
        BlockPos pos = result.getBlockPos();
        BlockState state = level().getBlockState(pos);
        if (state.getCollisionShape(level(), pos).isEmpty()) {
            return;
        }

        if (getWebType() == WebType.RICOCHET && getBounceCount() < MAX_RICOCHET_BOUNCES) {
            Direction dir = result.getDirection();
            Vec3 v = getDeltaMovement();
            float f = 0.6F;
            double nx = (dir.getStepX() != 0 ? -v.x : v.x) * f;
            double ny = (dir.getStepY() != 0 ? -v.y : v.y) * f;
            double nz = (dir.getStepZ() != 0 ? -v.z : v.z) * f;
            setDeltaMovement(nx, ny, nz);
            Vec3 hit = result.getLocation();
            setPos(hit.x + dir.getStepX() * 0.05, hit.y + dir.getStepY() * 0.05, hit.z + dir.getStepZ() * 0.05);
            if (!level().isClientSide) {
                setBounceCount(getBounceCount() + 1);
                spawnWebBurst(hit, 6);
                level().playSound(null, pos, ModSounds.ENTITY_WEB_BOUNCE.get(), SoundSource.PLAYERS,
                        1.0F, 0.75F + random.nextFloat() * 0.5F);
            }
            return;
        }

        Vec3 hit = result.getLocation();
        setPos(hit.x, hit.y, hit.z);
        setDeltaMovement(Vec3.ZERO);
        setNoGravity(true);
        setInGround(true);
        stuckPos = pos;
        stuckTime = 0;

        if (!level().isClientSide) {
            spawnWebBurst(hit, 5);
            if (getWebType() == WebType.IMPACT) {
                discard();
            }
        }
    }

    private void spawnWebBurst(Vec3 pos, int count) {
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBWEB.defaultBlockState()),
                    pos.x, pos.y, pos.z, count, 0.2, 0.2, 0.2, 0.05);
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("WebType", getWebType().ordinal());
        tag.putInt("HookedEntityId", getHookedEntityId());
        tag.putInt("Side", getSide());
        tag.putInt("BounceCount", getBounceCount());
        tag.putBoolean("InGround", isInGround());
        tag.putInt("MaxLifespan", maxLifespan);
        tag.putInt("StuckTime", stuckTime);
        tag.putDouble("StickyOffsetY", stickyOffsetY);
        if (stuckPos != null) {
            tag.putInt("StuckX", stuckPos.getX());
            tag.putInt("StuckY", stuckPos.getY());
            tag.putInt("StuckZ", stuckPos.getZ());
        }
        if (damageProfile != null) {
            tag.put("DamageProfile", EntityBatarang.saveDamageProfile(damageProfile));
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setWebType(WebType.byId(tag.getInt("WebType")));
        setHookedEntityId(tag.contains("HookedEntityId") ? tag.getInt("HookedEntityId") : -1);
        setSide(tag.getInt("Side"));
        setBounceCount(tag.getInt("BounceCount"));
        setInGround(tag.getBoolean("InGround"));
        if (tag.contains("MaxLifespan")) maxLifespan = tag.getInt("MaxLifespan");
        stuckTime = tag.getInt("StuckTime");
        if (tag.contains("StickyOffsetY")) stickyOffsetY = tag.getDouble("StickyOffsetY");
        if (tag.contains("StuckX")) {
            stuckPos = new BlockPos(tag.getInt("StuckX"), tag.getInt("StuckY"), tag.getInt("StuckZ"));
        }
        if (tag.contains("DamageProfile", Tag.TAG_COMPOUND)) {
            damageProfile = EntityBatarang.loadDamageProfile(tag.getCompound("DamageProfile"));
        }
    }
}
