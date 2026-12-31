package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.SHConstants;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.item.weapon.ItemCapsShield;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

import java.util.HashSet;
import java.util.Set;

/**
 * Captain America's Vibranium Shield projectile with 1.7.10 parity:
 * face-normal block ricochet, velocity-threshold recall, bounce toward thrower on entity hit,
 * durability damage, Sharpness/Fire Aspect enchantments, 3x3 glass/vine breaking when allowed,
 * and full suit livery preservation via synced {@link ItemStack} DataComponents + {@code shooterSuit}.
 */
public class EntityThrownShield extends ThrowableProjectile {
    private static final EntityDataAccessor<ItemStack> SHIELD_STACK =
            SynchedEntityData.defineId(EntityThrownShield.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Boolean> RETURNING =
            SynchedEntityData.defineId(EntityThrownShield.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> SHOOTER_SUIT =
            SynchedEntityData.defineId(EntityThrownShield.class, EntityDataSerializers.STRING);

    private boolean canDoGriefing = true;
    private int hitCount = 0;
    private final Set<Integer> hitEntityIds = new HashSet<>();
    public float spinTime = 0.0F;
    public float prevSpinTime = 0.0F;

    public EntityThrownShield(EntityType<? extends EntityThrownShield> type, Level level) {
        super(type, level);
    }

    public EntityThrownShield(Level level, LivingEntity thrower, ItemStack stack) {
        this(level, thrower, HeroTracker.iter(thrower), stack, true);
    }

    public EntityThrownShield(Level level, LivingEntity thrower, HeroIteration iter, ItemStack stack, boolean griefing) {
        super(ModEntities.THROWN_SHIELD.get(), thrower, level);
        setShieldStack(stack);
        this.canDoGriefing = griefing;
        if (iter != null) {
            setShooterSuitName(iter.getName());
        }
        if (thrower != null) {
            Vec3 tv = thrower.getDeltaMovement();
            setDeltaMovement(getDeltaMovement().add(tv.x * 0.5, tv.y * 0.5, tv.z * 0.5));
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(SHIELD_STACK, new ItemStack(ModItems.CAPTAIN_AMERICAS_SHIELD.get()));
        builder.define(RETURNING, false);
        builder.define(SHOOTER_SUIT, "");
    }

    @Override
    protected double getDefaultGravity() {
        return isReturning() && isElectromagnetic() && tickCount > 50 ? 0.0 : 0.03;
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

    public boolean getShouldReturn() {
        return isReturning();
    }

    public void setShouldReturn(boolean returning) {
        setReturning(returning);
    }

    private void setReturning(boolean returning) {
        entityData.set(RETURNING, returning);
    }

    public boolean canDoGriefing() {
        return canDoGriefing;
    }

    public void setCanDoGriefing(boolean griefing) {
        this.canDoGriefing = griefing;
    }

    public String getShooterSuitName() {
        return entityData.get(SHOOTER_SUIT);
    }

    public void setShooterSuitName(String name) {
        entityData.set(SHOOTER_SUIT, name != null ? name : "");
    }

    public HeroIteration getShooterSuit() {
        String s = getShooterSuitName();
        return s == null || s.isEmpty() ? null : HeroIteration.get(s);
    }

    private boolean isCreativeThrown() {
        return getPersistentData().getBoolean("CreativeThrown");
    }

    private boolean isElectromagnetic() {
        return ItemCapsShield.isElectromagnetic(getShieldStack());
    }

    private boolean shouldReturnToOwner() {
        if (isElectromagnetic()) {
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

    private void returnToOwnerOrDrop() {
        if (!level().isClientSide && !isCreativeThrown()) {
            ItemStack returned = getShieldStack().copy();
            Entity owner = getOwner();
            if (owner instanceof Player p && p.isAlive() && !p.getAbilities().instabuild && distanceTo(p) <= 5.5F) {
                if (p.getMainHandItem().isEmpty()) {
                    p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, returned);
                    discard();
                    return;
                } else if (p.getInventory().add(returned)) {
                    discard();
                    return;
                }
            }
            if (!returned.isEmpty()) {
                spawnAtLocation(returned);
            }
        }
        discard();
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

    private int getEnchantLevel(Holder<Enchantment> ench) {
        return EnchantmentHelper.getItemEnchantmentLevel(ench, getShieldStack());
    }

    @Override
    public void tick() {
        float velocity = (float) getDeltaMovement().length();
        this.prevSpinTime = this.spinTime;
        if (this.spinTime == 0.0F) {
            this.spinTime = this.random.nextFloat() * 100.0F;
            this.prevSpinTime = this.spinTime;
        }
        this.spinTime += velocity;

        if (!level().isClientSide) {
            Entity owner = getOwner();
            if (owner == null || !owner.isAlive()) {
                returnToOwnerOrDrop();
                return;
            }
        }

        if (isReturning()) {
            Entity owner = getOwner();
            if (owner instanceof LivingEntity living && living.isAlive()) {
                boolean emPull = isElectromagnetic() || (shouldReturnToOwner() && tickCount > 24);
                if (emPull && tickCount > 50) {
                    this.noPhysics = true;
                    Vec3 toOwner = new Vec3(
                            living.getX() - getX(),
                            living.getY() + living.getBbHeight() * 0.6 - getY(),
                            living.getZ() - getZ()
                    ).normalize();
                    double pullSpeed = Math.min(2.2, 0.2 + tickCount / 15.0);
                    Vec3 vel = toOwner.scale(pullSpeed);
                    setDeltaMovement(vel);
                    setPos(getX() + vel.x, getY() + vel.y, getZ() + vel.z);
                    velocity = (float) pullSpeed;
                } else {
                    super.tick();
                    velocity = (float) getDeltaMovement().length();
                }

                if (!level().isClientSide) {
                    double catchDist = Mth.clamp(velocity * 3.0, 1.0, 5.0);
                    if (distanceTo(living) <= catchDist && tickCount >= 4) {
                        if (living instanceof Player p && !p.getAbilities().instabuild && !isCreativeThrown()) {
                            ItemStack returned = getShieldStack().copy();
                            if (p.getMainHandItem().isEmpty()) {
                                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, returned);
                            } else if (!p.getInventory().add(returned)) {
                                p.drop(returned, false);
                            }
                        }
                        level().playSound(null, living.blockPosition(), ModSounds.ITEM_SHIELD_HIT.get(),
                                SoundSource.PLAYERS, 0.7F, 1.3F);
                        discard();
                        return;
                    }
                    if (tickCount > 160) {
                        returnToOwnerOrDrop();
                        return;
                    }
                }
                return;
            }
            if (!level().isClientSide) {
                returnToOwnerOrDrop();
            }
            return;
        }

        super.tick();
        if (level().isClientSide) return;

        if (tickCount > 24 || hitCount >= 3) {
            if (shouldReturnToOwner()) {
                setReturning(true);
            } else if (tickCount > 45 || hitCount >= 3) {
                returnToOwnerOrDrop();
            }
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        Entity owner = getOwner();
        if (target == owner && tickCount < 5) return;
        if (target == owner) return;
        if (!level().isClientSide) {
            if (isReturning() && hitEntityIds.contains(target.getId())) {
                return;
            }
            hitEntityIds.add(target.getId());

            float velocity = (float) getDeltaMovement().length();
            float baseDamage = Math.max(7.0F, SHConstants.DMG_CPT_AMERICA_SHIELD + 2.0F);
            var enchRegistry = level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
            int sharpLvl = getEnchantLevel(enchRegistry.getOrThrow(Enchantments.SHARPNESS));
            int fireLvl = getEnchantLevel(enchRegistry.getOrThrow(Enchantments.FIRE_ASPECT));
            if (sharpLvl > 0) {
                baseDamage += 1.0F + 0.5F * Math.max(0, sharpLvl - 1);
            }
            float scaledDamage = Mth.clamp(baseDamage * Math.max(velocity, 0.6F), 1.0F, baseDamage * 1.5F);

            if (target.hurt(damageSources().thrown(this, owner), scaledDamage)) {
                if (fireLvl > 0) {
                    target.igniteForSeconds(fireLvl * 2);
                }
                ItemStack stack = getShieldStack();
                if (owner instanceof LivingEntity living && !isCreativeThrown() && stack.isDamageableItem()) {
                    stack.hurtAndBreak(1, living, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
                    if (stack.isEmpty()) {
                        discard();
                        return;
                    }
                    setShieldStack(stack);
                }
            }

            if (owner != null) {
                Vec3 back = new Vec3(
                        owner.getX() - getX(),
                        owner.getY() + owner.getBbHeight() * 0.5 - getY(),
                        owner.getZ() - getZ()
                );
                double len = Math.max(0.05, back.length());
                double bounceScale = Math.min(1.1, Math.max(0.4, velocity * 0.75 * 0.55));
                setDeltaMovement(back.x / len * bounceScale, Math.max(0.175, back.y / len * bounceScale + 0.12), back.z / len * bounceScale);
            } else {
                Vec3 dir = getDeltaMovement();
                if (dir.lengthSqr() > 1e-4) {
                    Vec3 push = dir.normalize().scale(0.8);
                    target.push(push.x, 0.25, push.z);
                    target.hurtMarked = true;
                }
            }

            level().playSound(null, blockPosition(), ModSounds.ITEM_SHIELD_HIT.get(), SoundSource.PLAYERS,
                    1.0F, 1.0F + (random.nextFloat() - 0.5F) * 0.2F);
            hitCount++;
            setReturning(true);
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (this.noPhysics) return;
        BlockPos pos = result.getBlockPos();
        BlockState state = level().getBlockState(pos);
        Block block = state.getBlock();
        Direction face = result.getDirection();
        Entity owner = getOwner();
        boolean griefAllowed = canDoGriefing && level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);

        if (!level().isClientSide && griefAllowed) {
            if (isGlassBlock(state) && state.getDestroySpeed(level(), pos) >= 0.0F) {
                // 3x3 glass shattering perpendicular to the impacted face
                BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
                for (int i = -1; i <= 1; i++) {
                    for (int j = -1; j <= 1; j++) {
                        int dx = face.getAxis() == Direction.Axis.X ? 0 : i;
                        int dy = face.getAxis() == Direction.Axis.Y ? 0 : (face.getAxis() == Direction.Axis.X ? i : j);
                        int dz = face.getAxis() == Direction.Axis.Z ? 0 : j;
                        mpos.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                        BlockState bs = level().getBlockState(mpos);
                        if (isGlassBlock(bs) && bs.getDestroySpeed(level(), mpos) >= 0.0F) {
                            level().destroyBlock(mpos, true, owner);
                        }
                    }
                }
                return;
            }
            if (state.getCollisionShape(level(), pos).isEmpty()) {
                if (block == Blocks.VINE || block == Blocks.TALL_GRASS || block == Blocks.LARGE_FERN
                        || block instanceof DoublePlantBlock) {
                    if (block instanceof DoublePlantBlock && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER) {
                        level().destroyBlock(pos, true, owner);
                        BlockPos below = pos.below();
                        BlockState belowState = level().getBlockState(below);
                        if (belowState.is(Blocks.TALL_GRASS)) {
                            level().setBlockAndUpdate(below, Blocks.SHORT_GRASS.defaultBlockState());
                        } else if (belowState.is(Blocks.LARGE_FERN)) {
                            level().setBlockAndUpdate(below, Blocks.FERN.defaultBlockState());
                        }
                    } else {
                        level().destroyBlock(pos, true, owner);
                    }
                }
                return;
            }
        } else if (state.getCollisionShape(level(), pos).isEmpty()) {
            return;
        }

        if (level().isClientSide) return;

        Vec3 v = getDeltaMovement();
        float velocity = (float) v.length();
        float restitution = 0.75F;
        boolean em = isElectromagnetic();

        if (velocity < 0.75F && em) {
            if (tickCount < 50) {
                tickCount = 50;
            }
            setReturning(true);
        } else if (velocity > 0.5F) {
            double nx = (face.getStepX() != 0 ? -v.x : v.x) * restitution;
            double ny = (face.getStepY() != 0 ? -v.y : v.y) * restitution;
            double nz = (face.getStepZ() != 0 ? -v.z : v.z) * restitution;
            setDeltaMovement(nx, ny, nz);
            Vec3 hit = result.getLocation();
            setPos(hit.x + face.getStepX() * 0.08, hit.y + face.getStepY() * 0.08, hit.z + face.getStepZ() * 0.08);
            setReturning(true);
        } else if (em) {
            if (tickCount < 50) {
                tickCount = 50;
            }
            setReturning(true);
        } else if (!shouldReturnToOwner()) {
            returnToOwnerOrDrop();
            return;
        } else {
            setReturning(true);
        }

        level().playSound(null, pos, ModSounds.ITEM_SHIELD_HIT.get(), SoundSource.PLAYERS,
                1.0F, 1.0F + (random.nextFloat() - 0.5F) * 0.2F);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Returning", isReturning());
        tag.putBoolean("CanDoGriefing", canDoGriefing);
        tag.putInt("HitCount", hitCount);
        tag.putIntArray("HitEntityIds", hitEntityIds.stream().mapToInt(Integer::intValue).toArray());
        tag.putString("ShooterSuit", getShooterSuitName());
        ItemStack s = getShieldStack();
        if (!s.isEmpty()) {
            tag.put("ShieldItem", s.saveOptional(registryAccess()));
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setReturning(tag.getBoolean("Returning"));
        if (tag.contains("CanDoGriefing")) canDoGriefing = tag.getBoolean("CanDoGriefing");
        hitCount = tag.getInt("HitCount");
        hitEntityIds.clear();
        for (int id : tag.getIntArray("HitEntityIds")) {
            hitEntityIds.add(id);
        }
        if (tag.contains("ShooterSuit")) {
            setShooterSuitName(tag.getString("ShooterSuit"));
        }
        if (tag.contains("ShieldItem")) {
            setShieldStack(ItemStack.parseOptional(registryAccess(), tag.getCompound("ShieldItem")));
        }
    }
}
