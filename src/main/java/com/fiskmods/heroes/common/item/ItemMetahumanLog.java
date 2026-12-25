package com.fiskmods.heroes.common.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

public class ItemMetahumanLog extends Item {
    /**
     * Wired on the client side in {@code FiskHeroesClient} setup so the dedicated server
     * never classloads {@code MetahumanLogScreen}.
     */
    public static Runnable OPEN_LOG_CLIENT = () -> {};

    public ItemMetahumanLog(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide && OPEN_LOG_CLIENT != null) {
            OPEN_LOG_CLIENT.run();
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Archive of registered superheroes").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Right-Click to open").withStyle(ChatFormatting.DARK_GRAY));
    }
}
