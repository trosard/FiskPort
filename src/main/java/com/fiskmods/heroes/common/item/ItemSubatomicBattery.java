package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.SHConstants;
import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class ItemSubatomicBattery extends Item {
    public static final int MAX_CHARGE = SHConstants.MAX_SUBATOMIC_CHARGE;
    public static final int DISCHARGE_COST = 250;
    private static final double PULSE_RADIUS = 6.0;

    public ItemSubatomicBattery(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static int getCharge(ItemStack stack) {
        Integer c = stack.get(ModDataComponents.ENERGY_CHARGE.get());
        return c != null ? Math.max(0, Math.min(MAX_CHARGE, c)) : 0;
    }

    public static void setCharge(ItemStack stack, int charge) {
        stack.set(ModDataComponents.ENERGY_CHARGE.get(), Math.max(0, Math.min(MAX_CHARGE, charge)));
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return getCharge(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0F * getCharge(stack) / MAX_CHARGE);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x33EEFF;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            int charge = getCharge(stack);
            if (player.isShiftKeyDown()) {
                // Discharge electric pulse hurting nearby hostile mobs
                if (charge < DISCHARGE_COST) {
                    player.displayClientMessage(Component.literal("Battery charge too low (" + charge + "/" + MAX_CHARGE + ")")
                            .withStyle(ChatFormatting.RED), true);
                    return InteractionResultHolder.fail(stack);
                }
                setCharge(stack, charge - DISCHARGE_COST);
                List<LivingEntity> targets = level.getEntitiesOfClass(
                        LivingEntity.class,
                        player.getBoundingBox().inflate(PULSE_RADIUS),
                        e -> e != player && e instanceof Enemy
                );
                for (LivingEntity target : targets) {
                    target.hurt(level.damageSources().lightningBolt(), 8.0F);
                    Vec3 push = target.position().subtract(player.position()).normalize();
                    target.push(push.x * 0.6, 0.25, push.z * 0.6);
                    target.hurtMarked = true;
                }
                if (level instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                            player.getX(), player.getY() + 1.0, player.getZ(),
                            40, 2.5, 0.8, 2.5, 0.2);
                }
                level.playSound(null, player.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.7F, 1.6F);
                player.displayClientMessage(Component.literal("Electric Pulse! (" + targets.size() + " hit)")
                        .withStyle(ChatFormatting.AQUA), true);
                player.getCooldowns().addCooldown(this, 20);
            } else {
                // Absorb energy from redstone dust in inventory or ambient energy
                if (charge >= MAX_CHARGE) {
                    player.displayClientMessage(Component.literal("Battery already fully charged!")
                            .withStyle(ChatFormatting.GREEN), true);
                    return InteractionResultHolder.pass(stack);
                }
                int gained = 100;
                if (!player.getAbilities().instabuild) {
                    for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                        ItemStack invStack = player.getInventory().getItem(i);
                        if (invStack.is(Items.REDSTONE)) {
                            invStack.shrink(1);
                            gained = 250;
                            break;
                        }
                    }
                } else {
                    gained = 250;
                }
                int newCharge = Math.min(MAX_CHARGE, charge + gained);
                setCharge(stack, newCharge);
                if (level instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                            player.getX(), player.getY() + 1.0, player.getZ(),
                            12, 0.4, 0.5, 0.4, 0.08);
                }
                level.playSound(null, player.blockPosition(), ModSounds.ITEM_BATTERY_ABSORB.get(), SoundSource.PLAYERS, 0.9F, 1.0F);
                player.displayClientMessage(Component.literal("Subatomic Charge: " + newCharge + "/" + MAX_CHARGE)
                        .withStyle(ChatFormatting.AQUA), true);
                player.getCooldowns().addCooldown(this, 8);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Charge: " + getCharge(stack) + " / " + MAX_CHARGE).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("Right-Click: Absorb energy (uses Redstone if present)").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Shift + Right-Click: Electric pulse").withStyle(ChatFormatting.GRAY));
    }
}
