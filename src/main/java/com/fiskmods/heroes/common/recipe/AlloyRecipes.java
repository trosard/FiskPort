package com.fiskmods.heroes.common.recipe;

import com.fiskmods.heroes.common.item.ModItems;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

/**
 * Port of FiskHeroes 1.7.10 AlloyRecipes for the Alloy Smeltery machine.
 */
public class AlloyRecipes {
    public record AlloyRecipe(Supplier<Item> input1, int count1, Supplier<Item> input2, int count2,
                              Supplier<Item> output, int outputCount, float xp) {
        public boolean matchesDirect(ItemStack s1, ItemStack s2) {
            return !s1.isEmpty() && !s2.isEmpty()
                    && s1.is(input1.get()) && s1.getCount() >= count1
                    && s2.is(input2.get()) && s2.getCount() >= count2;
        }

        public boolean matchesSwapped(ItemStack s1, ItemStack s2) {
            return !s1.isEmpty() && !s2.isEmpty()
                    && s1.is(input2.get()) && s1.getCount() >= count2
                    && s2.is(input1.get()) && s2.getCount() >= count1;
        }

        public boolean matches(ItemStack s1, ItemStack s2) {
            return matchesDirect(s1, s2) || matchesSwapped(s1, s2);
        }

        public ItemStack createOutput() {
            return new ItemStack(output.get(), outputCount);
        }
    }

    private static final List<AlloyRecipe> RECIPES = new ArrayList<>();

    static {
        // Exact 6 alloy recipes from SHRecipes.java lines 382-387
        RECIPES.add(new AlloyRecipe(() -> Items.GOLD_INGOT, 1, ModItems.TITANIUM_INGOT, 1, ModItems.GOLD_TITANIUM_INGOT, 1, 1.0F));
        RECIPES.add(new AlloyRecipe(ModItems.RAW_VIBRANIUM, 1, () -> Items.IRON_INGOT, 1, ModItems.VIBRANIUM_INGOT, 1, 1.0F));
        RECIPES.add(new AlloyRecipe(ModItems.RAW_DWARF_STAR, 2, () -> Items.GOLD_INGOT, 1, ModItems.DWARF_STAR_ALLOY, 2, 1.0F));
        RECIPES.add(new AlloyRecipe(ModItems.RAW_TUTRITE, 2, () -> Items.EMERALD, 1, ModItems.CRYSTALLINE_TUTRITE, 1, 1.0F));
        RECIPES.add(new AlloyRecipe(ModItems.RAW_TUTRITE, 2, ModItems.OLIVINE, 1, ModItems.CRYSTALLINE_TUTRITE, 1, 1.0F));
        RECIPES.add(new AlloyRecipe(ModItems.OLIVINE_DUST, 4, () -> Items.QUARTZ, 1, ModItems.OLIVINE, 1, 1.0F));
    }

    public static List<AlloyRecipe> getAll() {
        return Collections.unmodifiableList(RECIPES);
    }

    public static AlloyRecipe findMatch(ItemStack input1, ItemStack input2) {
        if (input1 == null || input2 == null || input1.isEmpty() || input2.isEmpty()) return null;
        for (AlloyRecipe r : RECIPES) {
            if (r.matches(input1, input2)) return r;
        }
        return null;
    }
}
