package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.damage.DamageProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

import java.util.List;

/**
 * Expanding Sonic Wave projectile ported from Fisk's Superheroes 1.7.10.
 * Shatters glass when allowed, knocks {@link EntityThrownShield} out of mid-air,
 * shatters {@link EntityIcicle}, pushes entities scaled by mass, and deals falloff damage.
 */
public class EntitySonicWave extends ThrowableProjectile {
    public static final int MAX_TICKS = 15;

    private static final EntityDataAccessor<Boolean> CAN_BREAK_GLASS =
            SynchedEntityData.defineId(EntitySonicWave.class, EntityDataSerializers.BOOLEAN);

    private DamageProfile damageProfile = new DamageProfile(6.0F);
    private float knockback = 1.0F;

    public EntitySonicWave(EntityType<? extends EntitySonicWave> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.noCulling = true;
    }

    public EntitySonicWave(Level level, LivingEntity shooter, DamageProfile profile, float knockback) {
        this(level, shooter, profile, knockback, true);
    }

    public EntitySonicWave(Level level, LivingEntity shooter, DamageProfile profile, float knockback, boolean breakGlass) {
        super(ModEntities.SONIC_WAVE.get(), shooter, level);
        this.setNoGravity(true);
        this.noCulling = true;
        if (profile != null) {
            this.damageProfile = profile;
        }
        this.knockback = knockback;
        setCanBreakGlass(breakGlass);
        if (shooter != null) {
            moveTo(shooter.getX(), shooter.getEyeY() - 0.2, shooter.getZ(), shooter.getYRot(), shooter.getXRot());
            shootFromRotation(shooter, shooter.getXRot(), shooter.getYRot(), 0.0F, 1.0F, 1.0F);
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(CAN_BREAK_GLASS, true);
    }

    public boolean canBreakGlass() {
        return entityData.get(CAN_BREAK_GLASS);
    }

    public void setCanBreakGlass(boolean breakGlass) {
        entityData.set(CAN_BREAK_GLASS, breakGlass);
    }

    public float getKnockback() {
        return knockback;
    }

    public void setKnockback(float knockback) {
        this.knockback = knockback;
    }

    public DamageProfile getDamageProfile() {
        return damageProfile;
    }

    public void setDamageProfile(DamageProfile profile) {
        this.damageProfile = profile != null ? profile : new DamageProfile(6.0F);
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0;
    }

    @Override
    public boolean isOnFire() {
        return false;
    }

    public float getRadius(float partialTicks) {
        float f = tickCount + partialTicks;
        return Math.max(f / (4.0F + f * f / 20.0F) - 0.25F, 0.125F);
    }

    public float getOpacity(float partialTicks) {
        float ticks = tickCount + partialTicks;
        return 0.2F * (1.0F - ticks / (float) getMaxTicksExisted());
    }

    public int getMaxTicksExisted() {
        return MAX_TICKS;
    }

    private static boolean isGlassBlock(BlockState state) {
        if (state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES)) {
            return true;
        }
        Block block = state.getBlock();
        return block == Blocks.GLASS
                || block == Blocks.TINTED_GLASS
                || block == Blocks.GLASS_PANE
                || block instanceof StainedGlassBlock
                || block instanceof StainedGlassPaneBlock;
    }

    @Override
    public void tick() {
        super.tick();
        int maxTicks = getMaxTicksExisted();
        float radius = getRadius(0.0F);

        if (tickCount < maxTicks - 4) {
            AABB aabb = getBoundingBox().inflate(radius);
            Entity owner = getOwner();

            if (!level().isClientSide && canBreakGlass() && level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
                int minX = Mth.floor(aabb.minX);
                int maxX = Mth.floor(aabb.maxX + 1.0);
                int minY = Mth.floor(aabb.minY);
                int maxY = Mth.floor(aabb.maxY + 1.0);
                int minZ = Mth.floor(aabb.minZ);
                int maxZ = Mth.floor(aabb.maxZ + 1.0);
                BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
                for (int x = minX; x < maxX; x++) {
                    for (int y = minY; y < maxY; y++) {
                        for (int z = minZ; z < maxZ; z++) {
                            mpos.set(x, y, z);
                            BlockState state = level().getBlockState(mpos);
                            if (isGlassBlock(state) && state.getDestroySpeed(level(), mpos) >= 0.0F) {
                                double dist = Math.sqrt(mpos.distToCenterSqr(getX(), getY(), getZ()));
                                int chance = Math.max(1, 10 * Mth.ceil(dist));
                                if (random.nextInt(chance) == 0) {
                                    level().destroyBlock(mpos, true, owner);
                                }
                            }
                        }
                    }
                }
            }

            List<Entity> list = level().getEntities(this, aabb, e -> e != this && !(e instanceof EntitySonicWave));
            if (!level().isClientSide && !list.isEmpty()) {
                LivingEntity attacker = owner instanceof LivingEntity le ? le : null;
                Vec3 motionStep = new Vec3(getX() - xo, getY() - yo, getZ() - zo);
                float falloff = 1.0F - (float) tickCount / (float) maxTicks;

                for (Entity entity : list) {
                    if (entity instanceof EntityThrownShield shield) {
                        ItemEntity dropped = new ItemEntity(level(), shield.getX(), shield.getY(), shield.getZ(), shield.getShieldStack().copy());
                        dropped.setDefaultPickUpDelay();
                        level().addFreshEntity(dropped);
                        shield.discard();
                        continue;
                    }
                    if (entity instanceof EntityIcicle icicle) {
                        icicle.shatter();
                        continue;
                    }

                    boolean applyPush = false;
                    if (entity instanceof LivingEntity living) {
                        if (living != owner) {
                            float dmgScale = 1.0F - (float) tickCount / (float) maxTicks * 0.6F;
                            damageProfile.apply(living, attacker, damageSources().indirectMagic(this, owner), dmgScale);
                            applyPush = true;
                        }
                    } else {
                        applyPush = true;
                    }

                    if (applyPush) {
                        float w = Math.max(0.15F, entity.getBbWidth());
                        float h = Math.max(0.15F, entity.getBbHeight());
                        float mass = Math.max(0.05F, w * w * h);
                        float scale = (knockback / Mth.sqrt(mass)) * falloff;
                        entity.setDeltaMovement(entity.getDeltaMovement().add(motionStep.scale(scale)));
                        entity.hurtMarked = true;
                    }
                }
            }
        }

        if (!level().isClientSide && tickCount >= maxTicks) {
            discard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (!level().isClientSide) {
            BlockState state = level().getBlockState(result.getBlockPos());
            if (isGlassBlock(state) && canBreakGlass() && level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
                level().destroyBlock(result.getBlockPos(), true, getOwner());
                return;
            }
            discard();
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Knockback", knockback);
        tag.putBoolean("CanBreakGlass", canBreakGlass());
        if (damageProfile != null) {
            tag.put("DamageProfile", EntityBatarang.saveDamageProfile(damageProfile));
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Knockback")) knockback = tag.getFloat("Knockback");
        if (tag.contains("CanBreakGlass")) setCanBreakGlass(tag.getBoolean("CanBreakGlass"));
        if (tag.contains("DamageProfile", Tag.TAG_COMPOUND)) {
            damageProfile = EntityBatarang.loadDamageProfile(tag.getCompound("DamageProfile"));
        }
    }
}
