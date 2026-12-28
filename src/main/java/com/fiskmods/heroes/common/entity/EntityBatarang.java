package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.damage.DamageProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;
import java.util.Map;

/**
 * Spinning Batarang projectile ported from Fisk's Superheroes 1.7.10.
 * Sticks in blocks, deals velocity-scaled damage with an optional {@link DamageProfile},
 * activates buttons/pressure plates, and discards cleanly after its lifespan.
 */
public class EntityBatarang extends ThrowableProjectile {
    private static final EntityDataAccessor<Boolean> IN_GROUND =
            SynchedEntityData.defineId(EntityBatarang.class, EntityDataSerializers.BOOLEAN);

    protected DamageProfile damageProfile = new DamageProfile(4.0F);
    protected BlockPos stuckPos = null;
    protected int stuckTime = 0;
    public float spinTime = 0.0F;
    public float prevSpinTime = 0.0F;

    public EntityBatarang(EntityType<? extends EntityBatarang> type, Level level) {
        super(type, level);
    }

    public EntityBatarang(Level level, double x, double y, double z) {
        super(ModEntities.BATARANG.get(), x, y, z, level);
    }

    public EntityBatarang(Level level, LivingEntity shooter) {
        this(level, shooter, null);
    }

    public EntityBatarang(Level level, LivingEntity shooter, DamageProfile profile) {
        super(ModEntities.BATARANG.get(), shooter, level);
        if (profile != null) {
            this.damageProfile = profile;
        }
    }

    protected EntityBatarang(EntityType<? extends EntityBatarang> type, Level level, double x, double y, double z) {
        super(type, x, y, z, level);
    }

    protected EntityBatarang(EntityType<? extends EntityBatarang> type, Level level, LivingEntity shooter, DamageProfile profile) {
        super(type, shooter, level);
        if (profile != null) {
            this.damageProfile = profile;
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(IN_GROUND, false);
    }

    public boolean isInGround() {
        return entityData.get(IN_GROUND);
    }

    protected void setInGround(boolean inGround) {
        entityData.set(IN_GROUND, inGround);
    }

    public DamageProfile getDamageProfile() {
        return damageProfile;
    }

    public void setDamageProfile(DamageProfile profile) {
        this.damageProfile = profile != null ? profile : new DamageProfile(4.0F);
    }

    public float getVelocityFactor() {
        return 3.5F;
    }

    @Override
    protected double getDefaultGravity() {
        return 0.03;
    }

    protected int getLifespan() {
        return 100;
    }

    protected DamageSource getHitDamageSource(Entity target) {
        return damageSources().thrown(this, getOwner());
    }

    protected float calculateDamageScale() {
        float velocity = (float) getDeltaMovement().length();
        return Mth.clamp(velocity / Math.max(0.1F, getVelocityFactor()) / 0.96F, 0.0F, 1.0F);
    }

    @Override
    public void tick() {
        this.prevSpinTime = this.spinTime;
        if (this.spinTime == 0.0F) {
            this.spinTime = this.random.nextFloat() * 100.0F;
            this.prevSpinTime = this.spinTime;
        }

        if (isInGround()) {
            baseTick();
            if (!level().isClientSide) {
                if (stuckPos != null && level().isEmptyBlock(stuckPos)) {
                    setInGround(false);
                    stuckPos = null;
                    setNoGravity(false);
                } else {
                    stuckTime++;
                    if (stuckTime >= getLifespan()) {
                        discard();
                    }
                }
            }
            return;
        }

        super.tick();
        if (!isInGround()) {
            this.spinTime += (float) getDeltaMovement().length();
        }
        if (!level().isClientSide && tickCount > getLifespan() * 2) {
            discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        Entity owner = getOwner();
        if (target == owner || isInGround()) return;
        if (!level().isClientSide) {
            float scale = calculateDamageScale();
            if (scale > 0.0F) {
                LivingEntity attacker = owner instanceof LivingEntity le ? le : null;
                boolean hit = damageProfile.apply(target, attacker, getHitDamageSource(target), scale);
                if (hit) {
                    level().playSound(null, blockPosition(), SoundEvents.ARROW_HIT, SoundSource.PLAYERS,
                            1.0F, 1.2F / (random.nextFloat() * 0.2F + 0.9F));
                    if (!(target instanceof EnderMan)) {
                        discard();
                    }
                } else {
                    Vec3 v = getDeltaMovement();
                    setDeltaMovement(v.x * -0.1, v.y * -0.1, v.z * -0.1);
                    setYRot(getYRot() + 180.0F);
                    yRotO += 180.0F;
                }
            }
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (isInGround()) return;
        BlockPos pos = result.getBlockPos();
        BlockState state = level().getBlockState(pos);
        Block block = state.getBlock();

        if (!level().isClientSide) {
            if (block instanceof ButtonBlock button) {
                Player player = getOwner() instanceof Player p ? p : null;
                button.press(state, level(), pos, player);
            } else if (block instanceof BasePressurePlateBlock) {
                state.entityInside(level(), pos, this);
            } else {
                Direction face = result.getDirection();
                BlockPos adj = pos.relative(face);
                BlockState adjState = level().getBlockState(adj);
                if (adjState.getBlock() instanceof ButtonBlock button) {
                    Player player = getOwner() instanceof Player p ? p : null;
                    button.press(adjState, level(), adj, player);
                } else if (adjState.getBlock() instanceof BasePressurePlateBlock) {
                    adjState.entityInside(level(), adj, this);
                }
            }
        }

        if (state.getCollisionShape(level(), pos).isEmpty()) {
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
            level().playSound(null, pos, SoundEvents.ARROW_HIT, SoundSource.PLAYERS,
                    0.8F, 1.15F / (random.nextFloat() * 0.2F + 0.9F));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("InGround", isInGround());
        tag.putInt("StuckTime", stuckTime);
        if (stuckPos != null) {
            tag.putInt("StuckX", stuckPos.getX());
            tag.putInt("StuckY", stuckPos.getY());
            tag.putInt("StuckZ", stuckPos.getZ());
        }
        if (damageProfile != null) {
            tag.put("DamageProfile", saveDamageProfile(damageProfile));
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setInGround(tag.getBoolean("InGround"));
        stuckTime = tag.getInt("StuckTime");
        if (tag.contains("StuckX")) {
            stuckPos = new BlockPos(tag.getInt("StuckX"), tag.getInt("StuckY"), tag.getInt("StuckZ"));
        }
        if (tag.contains("DamageProfile", Tag.TAG_COMPOUND)) {
            damageProfile = loadDamageProfile(tag.getCompound("DamageProfile"));
        }
    }

    static CompoundTag saveDamageProfile(DamageProfile profile) {
        CompoundTag root = new CompoundTag();
        if (profile == null) {
            root.putFloat("Damage", 1.0F);
            return root;
        }
        root.putFloat("Damage", profile.getDamage());
        if (!profile.getTypes().isEmpty()) {
            CompoundTag typesTag = new CompoundTag();
            for (Map.Entry<String, Float> e : profile.getTypes().entrySet()) {
                typesTag.putFloat(e.getKey().toUpperCase(Locale.ROOT), e.getValue());
            }
            root.put("Types", typesTag);
        }
        if (!profile.getProperties().isEmpty()) {
            CompoundTag propsTag = new CompoundTag();
            for (Map.Entry<String, Object> e : profile.getProperties().entrySet()) {
                String k = e.getKey().toUpperCase(Locale.ROOT);
                Object v = e.getValue();
                if (v instanceof Boolean b) propsTag.putBoolean(k, b);
                else if (v instanceof Number n) propsTag.putDouble(k, n.doubleValue());
                else if (v instanceof String s) propsTag.putString(k, s);
            }
            if (!propsTag.isEmpty()) {
                root.put("Properties", propsTag);
            }
        }
        if (!profile.getEffects().isEmpty()) {
            ListTag effList = new ListTag();
            for (DamageProfile.EffectEntry eff : profile.getEffects()) {
                CompoundTag et = new CompoundTag();
                et.putString("Id", eff.id());
                et.putInt("Duration", eff.duration());
                et.putInt("Amplifier", eff.amplifier());
                et.putFloat("Chance", eff.chance());
                effList.add(et);
            }
            root.put("Effects", effList);
        }
        return root;
    }

    static DamageProfile loadDamageProfile(CompoundTag root) {
        float dmg = root.contains("Damage") ? root.getFloat("Damage") : 1.0F;
        DamageProfile profile = new DamageProfile(dmg);
        if (root.contains("Types", Tag.TAG_COMPOUND)) {
            CompoundTag typesTag = root.getCompound("Types");
            for (String k : typesTag.getAllKeys()) {
                profile.putType(k, typesTag.getFloat(k));
            }
        }
        if (root.contains("Properties", Tag.TAG_COMPOUND)) {
            CompoundTag propsTag = root.getCompound("Properties");
            for (String k : propsTag.getAllKeys()) {
                byte type = propsTag.getTagType(k);
                switch (type) {
                    case Tag.TAG_BYTE -> profile.putProperty(k, propsTag.getBoolean(k));
                    case Tag.TAG_DOUBLE, Tag.TAG_FLOAT, Tag.TAG_INT, Tag.TAG_SHORT, Tag.TAG_LONG ->
                            profile.putProperty(k, propsTag.getDouble(k));
                    case Tag.TAG_STRING -> profile.putProperty(k, propsTag.getString(k));
                    default -> {}
                }
            }
        }
        if (root.contains("Effects", Tag.TAG_LIST)) {
            ListTag effList = root.getList("Effects", Tag.TAG_COMPOUND);
            for (int i = 0; i < effList.size(); i++) {
                CompoundTag et = effList.getCompound(i);
                profile.addEffect(
                        et.getString("Id"),
                        et.getInt("Duration"),
                        et.getInt("Amplifier"),
                        et.contains("Chance") ? et.getFloat("Chance") : 1.0F
                );
            }
        }
        return profile;
    }
}
