package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ItemSuitDrive extends Item {
    public static final String[] DYE_UNLOC_NAMES = {
            "black", "red", "green", "brown", "blue", "purple", "cyan", "silver",
            "gray", "pink", "lime", "yellow", "lightBlue", "magenta", "orange", "white"
    };
    public static final String[] DYE_TEXTURE_NAMES = {
            "black", "red", "green", "brown", "blue", "purple", "cyan", "silver",
            "gray", "pink", "lime", "yellow", "light_blue", "magenta", "orange", "white"
    };

    public ItemSuitDrive(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static int getColorIndex(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        Integer v = stack.get(ModDataComponents.VARIANT.get());
        return v != null ? Math.max(0, Math.min(15, v)) : 0;
    }

    public static ItemStack createColored(int colorIndex) {
        ItemStack stack = new ItemStack(ModItems.SUIT_DATA_DRIVE.get());
        stack.set(ModDataComponents.VARIANT.get(), Math.max(0, Math.min(15, colorIndex)));
        return stack;
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        return super.getDescriptionId(stack) + "." + DYE_UNLOC_NAMES[getColorIndex(stack)];
    }

    public static List<String> getSuitIds(ItemStack stack) {
        ModDataComponents.SuitDriveComponent comp = stack.get(ModDataComponents.SUIT_DRIVE.get());
        return comp != null ? comp.suits() : Collections.emptyList();
    }

    public static int getSelectedIndex(ItemStack stack) {
        ModDataComponents.SuitDriveComponent comp = stack.get(ModDataComponents.SUIT_DRIVE.get());
        return comp != null ? comp.selectedIndex() : 0;
    }

    public static Hero getSelectedHero(ItemStack stack) {
        List<String> ids = getSuitIds(stack);
        if (ids.isEmpty()) return null;
        int idx = Math.floorMod(getSelectedIndex(stack), ids.size());
        return HeroRegistry.INSTANCE.getHero(ids.get(idx));
    }

    public static void addOrSelectHero(ItemStack stack, String heroId) {
        List<String> current = new ArrayList<>(getSuitIds(stack));
        int idx = current.indexOf(heroId);
        if (idx < 0) {
            current.add(heroId);
            idx = current.size() - 1;
        }
        stack.set(ModDataComponents.SUIT_DRIVE.get(), new ModDataComponents.SuitDriveComponent(List.copyOf(current), idx));
    }

    public static void setSuits(ItemStack stack, List<String> heroIds, int index) {
        int clamped = heroIds.isEmpty() ? 0 : Math.floorMod(index, heroIds.size());
        stack.set(ModDataComponents.SUIT_DRIVE.get(), new ModDataComponents.SuitDriveComponent(List.copyOf(heroIds), clamped));
    }

    public static void cycleIndex(ItemStack stack) {
        List<String> ids = getSuitIds(stack);
        if (ids.size() <= 1) return;
        int next = Math.floorMod(getSelectedIndex(stack) + 1, ids.size());
        stack.set(ModDataComponents.SUIT_DRIVE.get(), new ModDataComponents.SuitDriveComponent(ids, next));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        List<String> ids = getSuitIds(stack);
        if (!ids.isEmpty() && !level.isClientSide) {
            cycleIndex(stack);
            Hero selected = getSelectedHero(stack);
            if (selected != null) {
                player.displayClientMessage(Component.literal("Selected Suit Blueprint: ")
                        .append(Component.translatable(selected.getLocalizedName()))
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, false);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        List<String> ids = getSuitIds(stack);
        if (ids.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.suitDrive.empty").withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.literal("Use in a Suit Database to download blueprints").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        } else {
            int sel = Math.floorMod(getSelectedIndex(stack), ids.size());
            tooltip.add(Component.translatable("tooltip.suitDrive.stored").withStyle(ChatFormatting.GRAY));
            for (int i = 0; i < ids.size(); i++) {
                Hero h = HeroRegistry.INSTANCE.getHero(ids.get(i));
                Component name = h != null ? Component.translatable(h.getLocalizedName()) : Component.literal(ids.get(i));
                if (i == sel) {
                    tooltip.add(Component.literal("> ").append(name).withStyle(ChatFormatting.YELLOW));
                } else {
                    tooltip.add(Component.literal("  ").append(name).withStyle(ChatFormatting.WHITE));
                }
            }
        }
    }
}
