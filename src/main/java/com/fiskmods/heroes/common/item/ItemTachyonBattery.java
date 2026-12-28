package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.SHConstants;
import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Portable Tachyon Battery used to recharge {@link ItemTachyonDevice} items
 * (Tachyon Device and Tachyon Prototype). Shift+Right-Click absorbs Redstone to refill.
 */
public class ItemTachyonBattery extends Item {
    public static final int MAX_CHARGE = SHConstants.MAX_CHARGE_DEVICE;

    public ItemTachyonBattery(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static int getCharge(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        Integer c = stack.get(ModDataComponents.ENERGY_CHARGE.get());
        return c != null ? Math.max(0, Math.min(MAX_CHARGE, c)) : MAX_CHARGE;
    }

    public static void setCharge(ItemStack stack, int charge) {
        if (stack == null || stack.isEmpty()) return;
        stack.set(ModDataComponents.ENERGY_CHARGE.get(), Math.max(0, Math.min(MAX_CHARGE, charge)));
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return getCharge(stack) < MAX_CHARGE;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0F * getCharge(stack) / MAX_CHARGE);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x33CCFF;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack battery = player.getItemInHand(hand);
        if (!level.isClientSide) {
            int batteryCharge = getCharge(battery);
            if (!player.isShiftKeyDown()) {
                ItemStack target = findRechargeableDevice(player);
                if (!target.isEmpty() && batteryCharge > 0) {
                    int maxDev = ((ItemTachyonDevice) target.getItem()).getMaxCharge();
                    int devCharge = ItemTachyonDevice.getCharge(target);
                    int needed = maxDev - devCharge;
                    if (needed > 0) {
                        int transfer = Math.min(needed, player.getAbilities().instabuild ? needed : batteryCharge);
                        ItemTachyonDevice.setCharge(target, devCharge + transfer);
                        if (!player.getAbilities().instabuild) {
                            setCharge(battery, batteryCharge - transfer);
                        }
                        if (level instanceof ServerLevel sl) {
                            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                                    player.getX(), player.getY() + 1.0, player.getZ(),
                                    16, 0.35, 0.4, 0.35, 0.08);
                        }
                        level.playSound(null, player.blockPosition(), ModSounds.ITEM_BATTERY_ABSORB.get(),
                                SoundSource.PLAYERS, 0.9F, 1.2F);
                        player.displayClientMessage(Component.literal("Recharged +" + transfer
                                        + " (" + (devCharge + transfer) + "/" + maxDev + ")")
                                .withStyle(ChatFormatting.AQUA), true);
                        player.getCooldowns().addCooldown(this, 8);
                        return InteractionResultHolder.sidedSuccess(battery, false);
                    }
                }
            }

            // Fallback / Shift+Right-Click: refill battery from redstone dust
            if (batteryCharge < MAX_CHARGE) {
                boolean consumed = player.getAbilities().instabuild;
                if (!consumed) {
                    for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                        ItemStack s = player.getInventory().getItem(i);
                        if (s.is(Items.REDSTONE)) {
                            s.shrink(1);
                            consumed = true;
                            break;
                        }
                    }
                }
                if (consumed) {
                    int next = Math.min(MAX_CHARGE, batteryCharge + 250);
                    setCharge(battery, next);
                    level.playSound(null, player.blockPosition(), ModSounds.ITEM_BATTERY_ABSORB.get(),
                            SoundSource.PLAYERS, 0.8F, 0.95F);
                    player.displayClientMessage(Component.literal("Battery Charge: " + next + "/" + MAX_CHARGE)
                            .withStyle(ChatFormatting.AQUA), true);
                    player.getCooldowns().addCooldown(this, 8);
                    return InteractionResultHolder.sidedSuccess(battery, false);
                }
            }

            player.displayClientMessage(Component.literal(batteryCharge <= 0
                            ? "Battery empty! Shift + Right-Click with Redstone to recharge."
                            : "No Tachyon Device needs charging.")
                    .withStyle(ChatFormatting.GRAY), true);
            return InteractionResultHolder.fail(battery);
        }
        return InteractionResultHolder.sidedSuccess(battery, true);
    }

    private static ItemStack findRechargeableDevice(Player player) {
        ItemStack offhand = player.getOffhandItem();
        if (isRechargeable(offhand)) return offhand;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (isRechargeable(s)) return s;
        }
        return ItemStack.EMPTY;
    }

    private static boolean isRechargeable(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ItemTachyonDevice dev)) return false;
        return ItemTachyonDevice.getCharge(stack) < dev.getMaxCharge();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Charge: " + getCharge(stack) + " / " + MAX_CHARGE).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("Right-Click: Recharge Tachyon Device").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Shift + Right-Click: Refill with Redstone").withStyle(ChatFormatting.DARK_GRAY));
    }
}
