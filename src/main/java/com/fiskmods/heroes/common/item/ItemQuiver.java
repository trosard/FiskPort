package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.menu.QuiverMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;

import java.util.List;

public class ItemQuiver extends ItemVariantSimple {
    public static final int SLOT_COUNT = 5;

    public ItemQuiver(Properties properties) {
        super(properties.stacksTo(1), "item.fiskheroes.quiver", "item.quiver.auto.name");
    }

    public static boolean isArrow(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(Items.ARROW)
                || stack.is(Items.TIPPED_ARROW)
                || stack.is(Items.SPECTRAL_ARROW)
                || stack.is(ModItems.TRICK_ARROW.get()));
    }

    public static NonNullList<ItemStack> loadContents(ItemStack quiverStack) {
        NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
        if (quiverStack == null || quiverStack.isEmpty()) return items;
        ItemContainerContents contents = quiverStack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        contents.copyInto(items);
        return items;
    }

    public static void saveContents(ItemStack quiverStack, NonNullList<ItemStack> items) {
        if (quiverStack == null || quiverStack.isEmpty()) return;
        quiverStack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
    }

    private static int getPreferredSlot(Player player) {
        if (player == null) return 0;
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        int sel = data.getByte("fiskheroes:selected_arrow");
        return Math.max(0, Math.min(SLOT_COUNT - 1, sel));
    }

    private static ItemStack findQuiverStack(Player player) {
        if (player == null) return ItemStack.EMPTY;
        ItemStack firstQuiver = ItemStack.EMPTY;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (s.getItem() instanceof ItemQuiver) {
                if (firstQuiver.isEmpty()) {
                    firstQuiver = s;
                }
                NonNullList<ItemStack> items = loadContents(s);
                for (ItemStack slot : items) {
                    if (isArrow(slot)) {
                        return s;
                    }
                }
            }
        }
        return firstQuiver;
    }

    public static ItemStack getSelectedArrowPreview(Player player) {
        ItemStack quiver = findQuiverStack(player);
        if (quiver.isEmpty()) return ItemStack.EMPTY;
        NonNullList<ItemStack> items = loadContents(quiver);
        int preferred = getPreferredSlot(player);
        ItemStack prefStack = items.get(preferred);
        if (isArrow(prefStack)) {
            return prefStack.copy();
        }
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack s = items.get(i);
            if (isArrow(s)) {
                return s.copy();
            }
        }
        return ItemStack.EMPTY;
    }

    public static ItemStack findAndConsumeArrow(Player player) {
        if (player == null) return ItemStack.EMPTY;
        for (int invIdx = 0; invIdx < player.getInventory().getContainerSize(); invIdx++) {
            ItemStack quiver = player.getInventory().getItem(invIdx);
            if (!(quiver.getItem() instanceof ItemQuiver)) continue;
            NonNullList<ItemStack> items = loadContents(quiver);
            int preferred = getPreferredSlot(player);
            int chosen = -1;
            if (isArrow(items.get(preferred))) {
                chosen = preferred;
            } else {
                for (int i = 0; i < SLOT_COUNT; i++) {
                    if (isArrow(items.get(i))) {
                        chosen = i;
                        break;
                    }
                }
            }
            if (chosen >= 0) {
                ItemStack arrow = items.get(chosen);
                ItemStack consumed = arrow.copyWithCount(1);
                arrow.shrink(1);
                if (arrow.isEmpty()) {
                    items.set(chosen, ItemStack.EMPTY);
                }
                saveContents(quiver, items);
                return consumed;
            }
        }
        return ItemStack.EMPTY;
    }

    public static boolean isAutoQuiver(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Integer variant = stack.get(ModDataComponents.VARIANT.get());
        return variant != null && variant > 0;
    }

    public static boolean hasInfinity(Level level, ItemStack quiverStack) {
        if (level == null || quiverStack == null || quiverStack.isEmpty()) return false;
        var lookup = level.registryAccess().lookup(Registries.ENCHANTMENT);
        if (lookup.isEmpty()) return false;
        HolderLookup.RegistryLookup<Enchantment> enchants = lookup.get();
        var holderOpt = enchants.get(Enchantments.INFINITY);
        if (holderOpt.isEmpty()) return false;
        Holder<Enchantment> holder = holderOpt.get();
        return EnchantmentHelper.getItemEnchantmentLevel(holder, quiverStack) > 0;
    }

    public static boolean hasInfinityQuiver(Level level, Player player) {
        if (level == null || player == null) return false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (s.getItem() instanceof ItemQuiver && hasInfinity(level, s)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return true;
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        return 10;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        super.inventoryTick(stack, level, entity, slotId, isSelected);
        if (level.isClientSide || isSelected || !(entity instanceof Player player)) {
            return;
        }
        if (!isAutoQuiver(stack) || player.tickCount % 8 != 0 || player.containerMenu instanceof QuiverMenu) {
            return;
        }
        NonNullList<ItemStack> items = loadContents(stack);
        for (int i = 0; i < player.getInventory().items.size(); i++) {
            if (i == slotId) continue;
            ItemStack invStack = player.getInventory().items.get(i);
            if (!isArrow(invStack)) continue;
            ItemStack single = invStack.copyWithCount(1);
            if (tryInsertOne(items, single)) {
                invStack.shrink(1);
                if (invStack.isEmpty()) {
                    player.getInventory().items.set(i, ItemStack.EMPTY);
                }
                saveContents(stack, items);
                break;
            }
        }
    }

    private static boolean tryInsertOne(NonNullList<ItemStack> items, ItemStack arrow) {
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack existing = items.get(i);
            if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, arrow)
                    && existing.getCount() < existing.getMaxStackSize()) {
                existing.grow(1);
                return true;
            }
        }
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (items.get(i).isEmpty()) {
                items.set(i, arrow);
                return true;
            }
        }
        return false;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            sp.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new QuiverMenu(id, inv, hand),
                    Component.translatable("item.fiskheroes.quiver")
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
            if (isArrow(s)) total += s.getCount();
        }
        tooltip.add(Component.literal("Arrows stored: " + total).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Right-Click to open").withStyle(ChatFormatting.DARK_GRAY));
    }
}
