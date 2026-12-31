package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.SHConstants;
import com.fiskmods.heroes.common.block.BlockIceLayer;
import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.config.Rule;
import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.entity.EntityColdBall;
import com.fiskmods.heroes.common.entity.EntityFreezeGrenade;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class ItemColdGun extends Item {
    public static final String TAG_FIRE_MODE = "FireMode";
    public static final byte MODE_CRYO_BEAM = 0;
    public static final byte MODE_FREEZE_GRENADE = 1;
    public static final byte MODE_ICE_BURST = 2;

    public ItemColdGun(Properties properties) {
        super(properties);
    }

    public static byte getFireMode(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return MODE_CRYO_BEAM;
        CustomData cd = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = cd.copyTag();
        return tag.contains(TAG_FIRE_MODE) ? tag.getByte(TAG_FIRE_MODE) : MODE_CRYO_BEAM;
    }

    public static void setFireMode(ItemStack stack, byte mode) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putByte(TAG_FIRE_MODE, mode));
    }

    public static String getFireModeName(ItemStack stack) {
        return switch (getFireMode(stack)) {
            case MODE_FREEZE_GRENADE -> "Freeze Grenade";
            case MODE_ICE_BURST -> "Ice Burst";
            default -> "Cryo Beam";
        };
    }

    public static boolean hasColdGunPermission(Player player) {
        Hero hero = HeroTracker.get(player);
        return hero != null && hero.hasPermission(player, "USE_COLD_GUN");
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                byte next = (byte) ((getFireMode(stack) + 1) % 3);
                setFireMode(stack, next);
                level.playSound(null, player.blockPosition(), ModSounds.ITEM_COLDGUN_AIM.get(),
                        SoundSource.PLAYERS, 0.8F, 0.9F - next * 0.1F);
                player.displayClientMessage(Component.literal("Cold Gun Mode: " + getFireModeName(stack))
                        .withStyle(ChatFormatting.AQUA), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        Hero hero = HeroTracker.get(player);
        if (hero == null || !hero.hasPermission(player, "USE_COLD_GUN")) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.literal("You cannot use the Cold Gun!")
                        .withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }

        byte mode = getFireMode(stack);
        if (mode == MODE_CRYO_BEAM) {
            player.startUsingItem(hand);
            if (!level.isClientSide) {
                level.playSound(null, player.blockPosition(), ModSounds.ITEM_COLDGUN_BEAM_START.get(),
                        SoundSource.PLAYERS, 0.9F, 1.0F);
            }
            return InteractionResultHolder.consume(stack);
        }

        if (!level.isClientSide) {
            float baseDmg = Rule.DMG_COLDGUN.get(player, hero);
            int cooldown;
            if (mode == MODE_FREEZE_GRENADE) {
                EntityFreezeGrenade grenade = new EntityFreezeGrenade(level, player, new DamageProfile(baseDmg * 1.25F));
                grenade.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                grenade.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.4F, 0.8F);
                level.addFreshEntity(grenade);
                level.playSound(null, player.blockPosition(), ModSounds.ITEM_COLDGUN_GRENADE.get(),
                        SoundSource.PLAYERS, 1.0F, 0.9F);
                cooldown = Math.max(4, Rule.COOLDOWN_COLDGUN.get(player, hero));
            } else {
                for (int i = -1; i <= 1; i++) {
                    EntityColdBall bolt = new EntityColdBall(level, player, baseDmg * 0.75F);
                    bolt.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                    bolt.shootFromRotation(player, player.getXRot(), player.getYRot() + i * 6.0F, 0.0F, 2.3F, 1.2F);
                    level.addFreshEntity(bolt);
                }
                level.playSound(null, player.blockPosition(), ModSounds.ITEM_COLDGUN_BEAM_START.get(),
                        SoundSource.PLAYERS, 0.9F, 1.3F);
                cooldown = 16;
            }
            if (!player.getAbilities().instabuild) {
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            }
            player.getCooldowns().addCooldown(this, cooldown);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void onUseTick(Level level, LivingEntity living, ItemStack stack, int remainingUseDuration) {
        if (!(living instanceof Player player) || getFireMode(stack) != MODE_CRYO_BEAM) {
            living.stopUsingItem();
            return;
        }
        Hero hero = HeroTracker.get(player);
        if (hero == null || !hero.hasPermission(player, "USE_COLD_GUN")) {
            player.stopUsingItem();
            return;
        }
        int elapsed = getUseDuration(stack, living) - remainingUseDuration;
        if (elapsed > SHConstants.TICKS_COLD_GUN_USE + SHConstants.TICKS_COLD_GUN_CHARGE) {
            player.stopUsingItem();
            return;
        }

        float intensity = Math.min(Math.max(1, elapsed) / (float) SHConstants.TICKS_COLD_GUN_CHARGE, 1.0F);
        double range = Math.max(2.0, Rule.RANGE_COLDGUN.get(player, hero) * intensity);

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = eye.add(look.scale(range));

        BlockHitResult blockHit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.SOURCE_ONLY, player));
        double maxDistSq = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation().distanceToSqr(eye) : end.distanceToSqr(eye);
        Vec3 entityEnd = eye.add(look.scale(Math.sqrt(maxDistSq)));
        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                level, player, eye, entityEnd, box,
                e -> e instanceof LivingEntity && !e.isSpectator() && e.isPickable() && e != player
        );

        if (level.isClientSide) {
            Vec3 target = entityHit != null ? entityHit.getLocation()
                    : (blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : end);
            level.addParticle(ParticleTypes.SNOWFLAKE,
                    target.x + (level.random.nextDouble() - 0.5) * 0.25,
                    target.y + (level.random.nextDouble() - 0.5) * 0.25,
                    target.z + (level.random.nextDouble() - 0.5) * 0.25,
                    0.0, 0.02, 0.0);
            return;
        }

        if (elapsed % 20 == 0) {
            level.playSound(null, player.blockPosition(), ModSounds.ITEM_COLDGUN_BEAM_LOOP.get(),
                    SoundSource.PLAYERS, 0.7F, 1.0F);
        }
        if (elapsed % 10 == 0 && !player.getAbilities().instabuild) {
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
        }

        if (entityHit != null && entityHit.getEntity() instanceof LivingEntity target) {
            float dmg = Rule.DMG_COLDGUN.get(player, hero);
            int chillTicks = Math.max(20, Rule.TICKS_COLDGUN.get(player, hero));
            DamageSource freezeSrc = new DamageSource(
                    level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.FREEZE),
                    player);
            target.hurt(freezeSrc, dmg);
            target.setTicksFrozen(Math.min(300, target.getTicksFrozen() + 25));
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, chillTicks, 2));
            if (level instanceof ServerLevel sl && elapsed % 2 == 0) {
                sl.sendParticles(ParticleTypes.SNOWFLAKE,
                        target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                        4, 0.25, 0.3, 0.25, 0.02);
            }
        } else if (blockHit.getType() == HitResult.Type.BLOCK && elapsed % 3 == 0) {
            BlockPos hitPos = blockHit.getBlockPos();
            BlockState hitState = level.getBlockState(hitPos);
            BlockPos placePos = (hitState.is(ModBlocks.ICE_LAYER.get()) || hitState.is(Blocks.WATER))
                    ? hitPos
                    : hitPos.relative(blockHit.getDirection());
            if (player.mayInteract(level, placePos)) {
                BlockIceLayer.placeOrStack(level, placePos);
            }
            if (level instanceof ServerLevel sl) {
                Vec3 loc = blockHit.getLocation();
                sl.sendParticles(ParticleTypes.SNOWFLAKE, loc.x, loc.y, loc.z, 3, 0.15, 0.15, 0.15, 0.01);
            }
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity living, int timeCharged) {
        if (living instanceof Player player && getFireMode(stack) == MODE_CRYO_BEAM) {
            if (!level.isClientSide && HeroTracker.has(player)) {
                level.playSound(null, player.blockPosition(), ModSounds.ITEM_COLDGUN_BEAM_STOP.get(),
                        SoundSource.PLAYERS, 0.85F, 1.0F);
            }
            player.getCooldowns().addCooldown(this, 4);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Mode: " + getFireModeName(stack)).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("Hold Right-Click: Continuous Cryo Beam").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Shift + Right-Click to cycle fire mode").withStyle(ChatFormatting.DARK_GRAY));
    }
}
