package com.fiskmods.heroes.common.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

import java.util.List;

/**
 * 1.21.1 port of FiskHeroes 1.7.10 {@code BlockWeaponCrate}.
 * Weighted random weapon drops (including Desert Eagle and Beretta 93R) are driven by
 * {@code data/fiskheroes/loot_table/blocks/weapon_crate.json}.
 */
public class BlockWeaponCrate extends Block {
    public static final MapCodec<BlockWeaponCrate> CODEC = simpleCodec(BlockWeaponCrate::new);

    public BlockWeaponCrate(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.literal("Break to receive a random weapon").withStyle(ChatFormatting.GRAY));
    }
}
