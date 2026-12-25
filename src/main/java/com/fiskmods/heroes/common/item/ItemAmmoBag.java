package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.common.menu.AmmoBagMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

import java.util.List;

public class ItemAmmoBag extends Item {
    public static final int SLOT_COUNT = 9;

    public ItemAmmoBag(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static boolean isBullet(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ModItems.BULLET.get());
    }

    public static NonNullList<ItemStack> loadContents(ItemStack bagStack) {
        NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
        if (bagStack == null || bagStack.isEmpty()) return items;
        ItemContainerContents contents = bagStack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        contents.copyInto(items);
        return items;
    }

    public static void saveContents(ItemStack bagStack, NonNullList<ItemStack> items) {
        if (bagStack == null || bagStack.isEmpty()) return;
        bagStack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
    }

    public static ItemStack findAndConsumeBullet(Player player) {
        if (player == null) return ItemStack.EMPTY;
        for (int invIdx = 0; invIdx < player.getInventory().getContainerSize(); invIdx++) {
            ItemStack bag = player.getInventory().getItem(invIdx);
            if (!(bag.getItem() instanceof ItemAmmoBag)) continue;
            NonNullList<ItemStack> items = loadContents(bag);
            for (int i = 0; i < SLOT_COUNT; i++) {
                ItemStack bullet = items.get(i);
                if (isBullet(bullet)) {
                    ItemStack consumed = bullet.copyWithCount(1);
                    bullet.shrink(1);
                    if (bullet.isEmpty()) {
                        items.set(i, ItemStack.EMPTY);
                    }
                    saveContents(bag, items);
                    return consumed;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    public static int countTotalBullets(Player player) {
        if (player == null) return 0;
        int total = 0;
        for (int invIdx = 0; invIdx < player.getInventory().getContainerSize(); invIdx++) {
            ItemStack bag = player.getInventory().getItem(invIdx);
            if (!(bag.getItem() instanceof ItemAmmoBag)) continue;
            NonNullList<ItemStack> items = loadContents(bag);
            for (int i = 0; i < SLOT_COUNT; i++) {
                ItemStack bullet = items.get(i);
                if (isBullet(bullet)) {
                    total += bullet.getCount();
                }
            }
        }
        return total;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            sp.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new AmmoBagMenu(id, inv, hand),
                    Component.translatable("item.fiskheroes.ammo_bag")
            ), buf -> buf.writeEnum(hand));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        NonNullList<ItemStack> items = loadContents(stack);
        int total = 0;
        for (ItemStack s : items) {
            if (isBullet(s)) total += s.getCount();
        }
        tooltip.add(Component.literal("Bullets stored: " + total).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Right-Click to open").withStyle(ChatFormatting.DARK_GRAY));
    }
}
