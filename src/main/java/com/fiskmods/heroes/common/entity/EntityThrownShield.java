package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.SHConstants;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.item.weapon.ItemCapsShield;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/**
 * Captain America's Vibranium Shield boomerang projectile: hits up to 3 unique enemies,
 * ricochets off blocks, and returns cleanly through walls to the thrower when electromagnetic
 * or thrown by a hero with SHIELD_THROWING.
 */
public class EntityThrownShield extends ThrowableProjectile {
    private static final EntityDataAccessor<ItemStack> SHIELD_STACK =
            SynchedEntityData.defineId(EntityThrownShield.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Boolean> RETURNING =
            SynchedEntityData.defineId(EntityThrownShield.class, EntityDataSerializers.BOOLEAN);

    private int hitCount = 0;
    private final Set<Integer> hitEntityIds = new HashSet<>();

    public EntityThrownShield(EntityType<? extends EntityThrownShield> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public EntityThrownShield(Level level, LivingEntity thrower, ItemStack stack) {
        super(ModEntities.THROWN_SHIELD.get(), thrower, level);
        setShieldStack(stack);
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(SHIELD_STACK, new ItemStack(ModItems.CAPTAIN_AMERICAS_SHIELD.get()));
        builder.define(RETURNING, false);
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0;
    }

    public ItemStack getShieldStack() {
        return entityData.get(SHIELD_STACK);
    }

    public void setShieldStack(ItemStack stack) {
        ItemStack safe = (stack == null || stack.isEmpty())
                ? new ItemStack(ModItems.CAPTAIN_AMERICAS_SHIELD.get())
                : stack.copy();
        entityData.set(SHIELD_STACK, safe);
    }

    public boolean isReturning() {
        return entityData.get(RETURNING);
    }

    private void setReturning(boolean returning) {
        entityData.set(RETURNING, returning);
        if (returning) {
            this.noPhysics = true;
        }
    }

    private boolean isCreativeThrown() {
        return getPersistentData().getBoolean("CreativeThrown");
    }

    private boolean shouldReturnToOwner() {
        if (ItemCapsShield.isElectromagnetic(getShieldStack())) {
            return true;
        }
        Entity owner = getOwner();
        if (owner instanceof LivingEntity living) {
            Hero hero = HeroTracker.get(living);
            if (hero != null && hero.hasEnabledModifier(living, Modifier.SHIELD_THROWING)) {
                return true;
            }
        }
        return false;
    }

    private void dropOrDiscard() {
        if (!isCreativeThrown()) {
            spawnAtLocation(getShieldStack().copy());
        }
        discard();
    }

    @Override
    public void tick() {
        if (isReturning()) {
            this.noPhysics = true;
            // Manual movement on return phase so the shield flies smoothly through walls without sticking
            baseTick();
            if (level().isClientSide) {
                Vec3 vel = getDeltaMovement();
                setPos(getX() + vel.x, getY() + vel.y, getZ() + vel.z);
                return;
            }
            Entity owner = getOwner();
            if (owner == null || !owner.isAlive() || tickCount > 120) {
                dropOrDiscard();
                return;
            }
            Vec3 toOwner = owner.getEyePosition().subtract(position());
            double dist = toOwner.length();
            if (dist < 1.6) {
                if (owner instanceof Player p && !p.getAbilities().instabuild && !isCreativeThrown()) {
                    ItemStack returned = getShieldStack().copy();
                    if (!p.getInventory().add(returned)) {
                        p.drop(returned, false);
                    }
                }
                level().playSound(null, owner.blockPosition(), ModSounds.ITEM_SHIELD_HIT.get(), SoundSource.PLAYERS, 0.7F, 1.3F);
                discard();
                return;
            }
            Vec3 vel = toOwner.normalize().scale(1.65);
            setDeltaMovement(vel);
            setPos(getX() + vel.x, getY() + vel.y, getZ() + vel.z);
            return;
        }

        super.tick();
        if (level().isClientSide) return;

        if (tickCount > 18 || hitCount >= 3) {
            if (shouldReturnToOwner()) {
                setReturning(true);
            } else if (tickCount > 36 || hitCount >= 3) {
                dropOrDiscard();
            }
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        Entity owner = getOwner();
        if (target == owner || isReturning()) return;
        if (!level().isClientSide) {
            if (!hitEntityIds.add(target.getId())) {
                return;
            }
            target.hurt(damageSources().thrown(this, owner), SHConstants.DMG_CPT_AMERICA_SHIELD + 2.0F);
            Vec3 dir = getDeltaMovement();
            if (dir.lengthSqr() > 1e-4) {
                Vec3 push = dir.normalize().scale(0.8);
                target.push(push.x, 0.25, push.z);
                target.hurtMarked = true;
            }
            level().playSound(null, blockPosition(), ModSounds.ITEM_SHIELD_HIT.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
            hitCount++;
            if (hitCount >= 3) {
                if (shouldReturnToOwner()) {
                    setReturning(true);
                } else {
                    dropOrDiscard();
                }
            }
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (isReturning()) return;
        if (!level().isClientSide) {
            level().playSound(null, blockPosition(), ModSounds.ITEM_SHIELD_HIT.get(), SoundSource.PLAYERS, 0.9F, 1.1F);
            if (shouldReturnToOwner()) {
                setReturning(true);
            } else {
                dropOrDiscard();
            }
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Returning", isReturning());
        tag.putInt("HitCount", hitCount);
        tag.putIntArray("HitEntityIds", hitEntityIds.stream().mapToInt(Integer::intValue).toArray());
        ItemStack s = getShieldStack();
        if (!s.isEmpty()) {
            tag.put("ShieldItem", s.saveOptional(registryAccess()));
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setReturning(tag.getBoolean("Returning"));
        hitCount = tag.getInt("HitCount");
        hitEntityIds.clear();
        for (int id : tag.getIntArray("HitEntityIds")) {
            hitEntityIds.add(id);
        }
        if (tag.contains("ShieldItem")) {
            setShieldStack(ItemStack.parseOptional(registryAccess(), tag.getCompound("ShieldItem")));
        }
    }
}
