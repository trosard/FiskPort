package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.SHConstants;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.nbt.CompoundTag;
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

/**
 * Captain America's Vibranium Shield boomerang projectile: hits up to 3 enemies,
 * ricochets off blocks, and returns directly to the thrower's inventory.
 */
public class EntityThrownShield extends ThrowableProjectile {
    private ItemStack shieldStack = new ItemStack(ModItems.CAPTAIN_AMERICAS_SHIELD.get());
    private boolean returning = false;
    private int hitCount = 0;

    public EntityThrownShield(EntityType<? extends EntityThrownShield> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public EntityThrownShield(Level level, LivingEntity thrower, ItemStack stack) {
        super(ModEntities.THROWN_SHIELD.get(), thrower, level);
        this.shieldStack = stack.copy();
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected double getDefaultGravity() {
        return 0.0;
    }

    public ItemStack getShieldStack() {
        return shieldStack;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;

        Entity owner = getOwner();
        if (tickCount > 18 || hitCount >= 3) {
            returning = true;
        }
        if (returning) {
            if (owner == null || !owner.isAlive() || tickCount > 120) {
                spawnAtLocation(shieldStack);
                discard();
                return;
            }
            Vec3 toOwner = owner.getEyePosition().subtract(position());
            double dist = toOwner.length();
            if (dist < 1.5) {
                if (owner instanceof Player p && !p.getAbilities().instabuild) {
                    if (!p.getInventory().add(shieldStack)) {
                        p.drop(shieldStack, false);
                    }
                }
                level().playSound(null, owner.blockPosition(), ModSounds.ITEM_SHIELD_HIT.get(), SoundSource.PLAYERS, 0.7F, 1.3F);
                discard();
                return;
            }
            setDeltaMovement(toOwner.normalize().scale(1.65));
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        Entity owner = getOwner();
        if (target == owner) return;
        if (!level().isClientSide) {
            target.hurt(damageSources().thrown(this, owner), SHConstants.DMG_CPT_AMERICA_SHIELD + 2.0F);
            Vec3 push = getDeltaMovement().normalize().scale(0.8);
            target.push(push.x, 0.25, push.z);
            target.hurtMarked = true;
            level().playSound(null, blockPosition(), ModSounds.ITEM_SHIELD_HIT.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
            hitCount++;
            if (hitCount >= 3) {
                returning = true;
            }
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (!level().isClientSide) {
            level().playSound(null, blockPosition(), ModSounds.ITEM_SHIELD_HIT.get(), SoundSource.PLAYERS, 0.9F, 1.1F);
            returning = true;
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Returning", returning);
        tag.putInt("HitCount", hitCount);
        if (!shieldStack.isEmpty()) {
            tag.put("ShieldItem", shieldStack.save(registryAccess()));
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        returning = tag.getBoolean("Returning");
        hitCount = tag.getInt("HitCount");
        if (tag.contains("ShieldItem")) {
            shieldStack = ItemStack.parseOptional(registryAccess(), tag.getCompound("ShieldItem"));
        }
    }
}
