package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.SHConstants;
import com.fiskmods.heroes.common.component.ModDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class ItemTachyonDevice extends Item {
    private final int maxCharge;

    public ItemTachyonDevice(Properties properties, int maxCharge) {
        super(properties.stacksTo(1));
        this.maxCharge = maxCharge;
    }

    public static int getCharge(ItemStack stack) {
        Integer c = stack.get(ModDataComponents.ENERGY_CHARGE.get());
        return c != null ? c : 0;
    }

    public static void setCharge(ItemStack stack, int charge) {
        stack.set(ModDataComponents.ENERGY_CHARGE.get(), Math.max(0, charge));
    }

    public int getMaxCharge() {
        return maxCharge;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return getCharge(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0F * getCharge(stack) / Math.max(1, maxCharge));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x33CCFF;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Tachyon Charge: " + getCharge(stack) + " / " + maxCharge).withStyle(ChatFormatting.AQUA));
    }
}
