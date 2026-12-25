package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.component.ModDataComponents;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * 1.21.1 port of FiskHeroes 1.7.10 {@code ItemDisplayStand} carrying dye/wood variant in
 * {@link ModDataComponents#VARIANT} (0..15 wool/clay dye, 16 undyed clay, 0..5 wood).
 */
public class ItemDisplayStand extends BlockItem {
    public static final int UNDYED = 16;

    // 1.7.10 ItemDye.field_150923_a indexed in reverse order (15 - meta)
    public static final String[] DYE_UNLOC_NAMES = {
            "black", "red", "green", "brown", "blue", "purple", "cyan", "silver",
            "gray", "pink", "lime", "yellow", "lightBlue", "magenta", "orange", "white"
    };
    public static final String[] DYE_TEXTURE_NAMES = {
            "black", "red", "green", "brown", "blue", "purple", "cyan", "silver",
            "gray", "pink", "lime", "yellow", "light_blue", "magenta", "orange", "white"
    };
    public static final String[] WOOD_NAMES = {
            "oak", "spruce", "birch", "jungle", "acacia", "big_oak"
    };

    public ItemDisplayStand(Block block, Properties properties) {
        super(block, properties);
    }

    public static int getVariant(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        Integer v = stack.get(ModDataComponents.VARIANT.get());
        return v != null ? v : 0;
    }

    public static ItemStack createVariant(Block block, int variant) {
        ItemStack stack = new ItemStack(block.asItem());
        stack.set(ModDataComponents.VARIANT.get(), variant);
        return stack;
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        String base = super.getDescriptionId(stack);
        Block b = getBlock();
        int meta = getVariant(stack);
        if (b == ModBlocks.WOOD_DISPLAY_STAND.get()) {
            int idx = Math.max(0, Math.min(WOOD_NAMES.length - 1, meta));
            return base + "." + WOOD_NAMES[idx];
        }
        if (b == ModBlocks.GLASS_DISPLAY_STAND.get() || meta == UNDYED) {
            return base;
        }
        int idx = Math.max(0, Math.min(DYE_UNLOC_NAMES.length - 1, 15 - meta));
        return base + "." + DYE_UNLOC_NAMES[idx];
    }
}
