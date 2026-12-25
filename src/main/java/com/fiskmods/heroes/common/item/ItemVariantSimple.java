package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.common.component.ModDataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Reusable variant item backed by {@link ModDataComponents#VARIANT}, matching 1.7.10 metadata sub-items
 * (suit_upgrade 0..4, vibranium_disc normal/red/blue, sword_blade katana/scimitar, quiver normal/auto).
 */
public class ItemVariantSimple extends Item {
    private final String[] translationKeys;

    public ItemVariantSimple(Properties properties, String... translationKeys) {
        super(properties);
        this.translationKeys = translationKeys;
    }

    public static int getVariant(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        Integer v = stack.get(ModDataComponents.VARIANT.get());
        return v != null ? v : 0;
    }

    public static ItemStack createVariant(Item item, int variant) {
        ItemStack stack = new ItemStack(item);
        stack.set(ModDataComponents.VARIANT.get(), variant);
        return stack;
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        if (translationKeys.length == 0) return super.getDescriptionId(stack);
        int idx = Math.max(0, Math.min(translationKeys.length - 1, getVariant(stack)));
        return translationKeys[idx];
    }

    public int getVariantCount() {
        return translationKeys.length;
    }
}
