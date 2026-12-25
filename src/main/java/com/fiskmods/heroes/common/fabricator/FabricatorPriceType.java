package com.fiskmods.heroes.common.fabricator;

import com.fiskmods.heroes.common.item.ModItems;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.function.BiConsumer;
import java.util.function.Function;

public enum FabricatorPriceType {
    IRID_GOLD(p -> countItem(p, ModItems.IRIDESCENT_GOLD.get()), (p, amt) -> consumeItem(p, ModItems.IRIDESCENT_GOLD.get(), amt), "gui.suit_database.missing.irid_gold"),
    TUTRIDIUM(p -> countItem(p, ModItems.TUTRIDIUM_GEM.get()), (p, amt) -> consumeItem(p, ModItems.TUTRIDIUM_GEM.get(), amt), "gui.suit_database.missing.tutridium"),
    XP_LEVELS(p -> p.isCreative() ? Integer.MAX_VALUE : p.experienceLevel, FabricatorPriceType::consumeLevels, "gui.suit_database.missing.xp_levels");

    private final Function<Player, Integer> getter;
    private final BiConsumer<Player, Integer> consumer;
    public final String missingKey;

    FabricatorPriceType(Function<Player, Integer> getter, BiConsumer<Player, Integer> consumer, String missingKey) {
        this.getter = getter;
        this.consumer = consumer;
        this.missingKey = missingKey;
    }

    public int get(Player player) {
        return player == null ? 0 : getter.apply(player);
    }

    public void consume(Player player, int amount) {
        if (player == null || amount <= 0 || player.isCreative()) return;
        consumer.accept(player, amount);
    }

    public ItemStack getDisplayStack() {
        return switch (this) {
            case IRID_GOLD -> new ItemStack(ModItems.IRIDESCENT_GOLD.get());
            case TUTRIDIUM -> new ItemStack(ModItems.TUTRIDIUM_GEM.get());
            case XP_LEVELS -> ItemStack.EMPTY;
        };
    }

    private static int countItem(Player player, Item item) {
        int total = 0;
        for (int i = 0; i < player.getInventory().items.size(); i++) {
            ItemStack s = player.getInventory().items.get(i);
            if (!s.isEmpty() && s.is(item)) {
                total += s.getCount();
            }
        }
        return total;
    }

    private static void consumeItem(Player player, Item item, int amount) {
        if (player.level().isClientSide) return;
        int remaining = amount;
        for (int i = 0; i < player.getInventory().items.size() && remaining > 0; i++) {
            ItemStack s = player.getInventory().items.get(i);
            if (!s.isEmpty() && s.is(item)) {
                int take = Math.min(remaining, s.getCount());
                s.shrink(take);
                remaining -= take;
                if (s.isEmpty()) {
                    player.getInventory().items.set(i, ItemStack.EMPTY);
                }
            }
        }
        player.getInventory().setChanged();
    }

    private static void consumeLevels(Player player, int amount) {
        if (!player.level().isClientSide && !player.isCreative()) {
            player.giveExperienceLevels(-amount);
        }
    }
}
