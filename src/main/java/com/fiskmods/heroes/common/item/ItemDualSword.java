package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.common.component.ModDataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;

/**
 * Supports single and dual-wield variants (katana, chokuto, tactical_tonfa) via {@link ModDataComponents#DUAL_WIELD}.
 */
public class ItemDualSword extends SwordItem {
    public ItemDualSword(Tier tier, Properties properties) {
        super(tier, properties);
    }

    public static boolean isDual(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Boolean b = stack.get(ModDataComponents.DUAL_WIELD.get());
        return Boolean.TRUE.equals(b);
    }

    public static ItemStack createDual(Item item) {
        ItemStack stack = new ItemStack(item);
        stack.set(ModDataComponents.DUAL_WIELD.get(), true);
        return stack;
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        int base = super.getMaxDamage(stack);
        return isDual(stack) ? Math.round(base * 1.5F) : base;
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        return isDual(stack) ? super.getDescriptionId(stack) + ".dual" : super.getDescriptionId(stack);
    }
}
