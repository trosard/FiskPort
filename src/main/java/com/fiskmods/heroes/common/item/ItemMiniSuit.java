package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.Comparator;
import java.util.List;

/**
 * 1.21.1 port of FiskHeroes 1.7.10 {@code ItemMiniSuit} (e.g. Atom / shrinkable suits).
 */
public class ItemMiniSuit extends ItemFlashRing {
    public ItemMiniSuit(Properties properties) {
        super(properties);
    }

    public static List<Hero> getEligibleHeroes() {
        return HeroRegistry.INSTANCE.getAllHeroes().stream()
                .filter(h -> !h.isHidden() && h.hasKeyBinding("MINIATURIZE_SUIT"))
                .sorted(Comparator.comparing(Hero::getTier).thenComparing(Hero::getLocalizedName))
                .toList();
    }

    public static ItemStack createForHero(HeroIteration iter) {
        ItemStack stack = new ItemStack(ModItems.MINI_SUIT.get());
        if (iter != null) {
            stack.set(ModDataComponents.STORED_HERO.get(), iter.getName());
            net.minecraft.nbt.CompoundTag cd = stack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                    net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
            cd.putString("Suit", iter.getName());
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(cd));
        }
        return stack;
    }

    /**
     * Creates a Mini Suit preserving exact worn armor stacks (enchants, durability, upgrades, socketed items).
     */
    public static ItemStack createForHero(HeroIteration iter, ItemStack[] exactArmor, Level level) {
        ItemStack stack = createForHero(iter);
        if (exactArmor != null && level != null) {
            saveArmorToTag(stack, exactArmor, level);
        }
        return stack;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            String stored = stack.get(ModDataComponents.STORED_HERO.get());
            HeroIteration iter = (stored != null && !stored.isEmpty()) ? HeroIteration.lookup(stored) : null;
            if (iter == null) {
                List<Hero> eligible = getEligibleHeroes();
                if (!eligible.isEmpty()) {
                    iter = eligible.get(0).getDefault();
                }
            }
            if (iter != null) {
                ItemStack[] storedStacks = loadArmorFromTag(stack, level);
                boolean hasContained = storedStacks != null;
                if (!player.getAbilities().instabuild) {
                    player.setItemInHand(hand, ItemStack.EMPTY);
                }
                for (int i = 0; i < 4; i++) {
                    ItemStack piece = hasContained ? storedStacks[i] : iter.createArmor(i);
                    if (piece.isEmpty()) continue;
                    ItemStack old = player.getItemBySlot(ARMOR_SLOTS[i]);
                    if (!old.isEmpty() && !player.getInventory().add(old.copy())) {
                        player.drop(old.copy(), false);
                    }
                    player.setItemSlot(ARMOR_SLOTS[i], piece);
                }
                level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.PLAYERS, 1.0F, 1.25F);
                player.displayClientMessage(Component.literal("Equipped suit: " + iter.getDisplayName()).withStyle(ChatFormatting.AQUA), true);
                return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), false);
            }
        }
        return InteractionResultHolder.pass(stack);
    }
}
