package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.SHConstants;
import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.config.Rule;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import com.fiskmods.heroes.common.network.ModNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class ItemHeatGun extends Item {
    public ItemHeatGun(Properties properties) {
        super(properties);
    }

    public static boolean hasHeatGunPermission(Player player) {
        Hero hero = HeroTracker.get(player);
        return hero != null && hero.hasPermission(player, "USE_HEAT_GUN");
    }

    private static boolean canDoGriefing(Level level, Player player, BlockPos pos) {
        return level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING) && player.mayInteract(level, pos);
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
        if (!hasHeatGunPermission(player)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.literal("You cannot use the Heat Gun!")
                        .withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity living, ItemStack stack, int remainingUseDuration) {
        if (!(living instanceof Player player)) {
            living.stopUsingItem();
            return;
        }
        Hero hero = HeroTracker.get(player);
        if (hero == null || !hero.hasPermission(player, "USE_HEAT_GUN")) {
            player.stopUsingItem();
            return;
        }
        int elapsed = getUseDuration(stack, living) - remainingUseDuration;
        if (elapsed > 600) {
            player.stopUsingItem();
            return;
        }

        double range = Math.max(2.0, Rule.RANGE_HEATGUN.get(player, hero));
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = eye.add(look.scale(range));

        BlockHitResult blockHit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double maxDist = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation().distanceTo(eye) : range;
        Vec3 entityEnd = eye.add(look.scale(maxDist));
        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                level, player, eye, entityEnd, box,
                e -> e instanceof LivingEntity && !e.isSpectator() && e.isPickable() && e != player
        );

        if (level.isClientSide) {
            Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
            if (right.lengthSqr() < 1e-4) right = new Vec3(1.0, 0.0, 0.0);
            else right = right.normalize();
            Vec3 start = eye.add(right.scale(0.28)).add(look.scale(0.65)).add(0.0, -0.18, 0.0);
            Vec3 target = entityHit != null ? entityHit.getLocation()
                    : (blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : end);
            double dist = Math.min(start.distanceTo(target), range);
            Vec3 dir = target.subtract(start).normalize();
            int steps = Math.max(2, (int) (dist / 0.45));
            for (int i = 0; i <= steps; i++) {
                double d = (i / (double) steps) * dist;
                Vec3 p = start.add(dir.scale(d));
                double ox = (level.random.nextDouble() - 0.5) * 0.18;
                double oy = (level.random.nextDouble() - 0.5) * 0.18;
                double oz = (level.random.nextDouble() - 0.5) * 0.18;
                level.addParticle(i % 4 == 0 ? ParticleTypes.SMOKE : ParticleTypes.FLAME,
                        p.x + ox, p.y + oy, p.z + oz,
                        dir.x * 0.06, dir.y * 0.06 + 0.01, dir.z * 0.06);
            }
            return;
        }

        if (elapsed % 6 == 0) {
            level.playSound(null, player.blockPosition(), SoundEvents.BLAZE_SHOOT,
                    SoundSource.PLAYERS, 0.55F, 0.9F + level.random.nextFloat() * 0.2F);
        }
        if (elapsed % 10 == 0 && !player.getAbilities().instabuild) {
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
        }

        if (entityHit != null && entityHit.getEntity() instanceof LivingEntity target) {
            float dmg = Rule.DMG_HEATGUN.get(player, hero);
            DamageSource fireSrc = new DamageSource(
                    level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.ON_FIRE),
                    player);
            if (target.hurt(fireSrc, dmg)) {
                target.igniteForSeconds(SHConstants.IGNITE_HEAT_GUN);
            }
            applyMetalHeat(target);
        } else if (blockHit.getType() == HitResult.Type.BLOCK) {
            BlockPos hitPos = blockHit.getBlockPos();
            if (canDoGriefing(level, player, hitPos)) {
                BlockState state = level.getBlockState(hitPos);
                if (tryMeltBlock(level, hitPos, state)) {
                    return;
                }
                Direction face = blockHit.getDirection();
                BlockPos firePos = hitPos.relative(face);
                if (level.getBlockState(firePos).isAir() && state.isFlammable(level, hitPos, face)) {
                    level.setBlockAndUpdate(firePos, Blocks.FIRE.defaultBlockState());
                }
            }
        }
    }

    private static boolean tryMeltBlock(Level level, BlockPos pos, BlockState state) {
        if (state.is(ModBlocks.ICE_LAYER.get()) || state.is(Blocks.SNOW)
                || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW)) {
            level.removeBlock(pos, false);
            return true;
        }
        if (state.is(Blocks.ICE) || state.is(Blocks.FROSTED_ICE)) {
            if (level.dimensionType().ultraWarm()) {
                level.removeBlock(pos, false);
            } else {
                level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
            }
            return true;
        }
        return false;
    }

    private static void applyMetalHeat(LivingEntity target) {
        Hero targetHero = HeroTracker.get(target);
        if (targetHero == null || !targetHero.hasEnabledModifier(target, Modifier.METAL_SKIN)) {
            return;
        }
        HeroEntityData data = target.getData(ModAttachments.HERO_DATA);
        float heatTicks = Math.max(1.0F, Rule.TICKS_METALSKIN_HEATGUN.get(target, targetHero));
        float cur = data.getFloat("fiskheroes:metal_heat");
        float next = Math.min(1.0F, cur + 1.0F / heatTicks);
        data.setFloat("fiskheroes:metal_heat", next);
        if (next >= 1.0F && data.getInt("fiskheroes:metal_heat_cooldown") <= 0) {
            data.set("fiskheroes:metal_heat_cooldown", (short) 200);
        }
        data.markDirty();
        ModNetworking.syncToTracking(target);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity living, int timeCharged) {
        if (living instanceof Player player) {
            player.getCooldowns().addCooldown(this, 4);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Hold Right-Click: Continuous flamethrower").withStyle(ChatFormatting.GOLD));
    }
}
