package com.fiskmods.heroes.common.recipe;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.item.ItemDualSword;
import com.fiskmods.heroes.common.item.ItemQuiver;
import com.fiskmods.heroes.common.item.ItemVariantSimple;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.item.weapon.ItemCapsShield;
import com.fiskmods.heroes.common.item.weapon.ItemFirearm;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Custom crafting recipe serializers for Fisk's Superheroes 1.21.1.
 * Hooked into the mod event bus via {@link #register(IEventBus)}.
 */
public class ModRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, FiskHeroes.MODID);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<DualWeaponRecipe>> DUAL_WEAPON =
            RECIPE_SERIALIZERS.register("dual_weapon",
                    () -> new SimpleCraftingRecipeSerializer<>(DualWeaponRecipe::new));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<AutomaticQuiverRecipe>> AUTOMATIC_QUIVER =
            RECIPE_SERIALIZERS.register("automatic_quiver",
                    () -> new SimpleCraftingRecipeSerializer<>(AutomaticQuiverRecipe::new));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ElectromagnetShieldRecipe>> ELECTROMAGNET_SHIELD =
            RECIPE_SERIALIZERS.register("electromagnet_shield",
                    () -> new SimpleCraftingRecipeSerializer<>(ElectromagnetShieldRecipe::new));

    public static void register(IEventBus modEventBus) {
        RECIPE_SERIALIZERS.register(modEventBus);
    }

    /**
     * Combines two identical single {@link ItemDualSword} or {@link ItemFirearm} items into a dual-wield variant.
     */
    public static class DualWeaponRecipe extends CustomRecipe {
        public DualWeaponRecipe(CraftingBookCategory category) {
            super(category);
        }

        private static boolean isEligibleSingle(ItemStack stack) {
            if (stack.isEmpty()) return false;
            if (stack.getItem() instanceof ItemDualSword) {
                return !ItemDualSword.isDual(stack);
            }
            if (stack.getItem() instanceof ItemFirearm) {
                return !ItemFirearm.isDual(stack);
            }
            return false;
        }

        @Override
        public boolean matches(CraftingInput input, Level level) {
            ItemStack first = ItemStack.EMPTY;
            ItemStack second = ItemStack.EMPTY;
            for (int i = 0; i < input.size(); i++) {
                ItemStack stack = input.getItem(i);
                if (stack.isEmpty()) continue;
                if (!isEligibleSingle(stack)) return false;
                if (first.isEmpty()) {
                    first = stack;
                } else if (second.isEmpty()) {
                    if (!stack.is(first.getItem())) return false;
                    second = stack;
                } else {
                    return false;
                }
            }
            return !first.isEmpty() && !second.isEmpty();
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            Item target = null;
            int count = 0;
            for (int i = 0; i < input.size(); i++) {
                ItemStack stack = input.getItem(i);
                if (stack.isEmpty()) continue;
                if (!isEligibleSingle(stack)) return ItemStack.EMPTY;
                if (target == null) {
                    target = stack.getItem();
                } else if (stack.getItem() != target) {
                    return ItemStack.EMPTY;
                }
                count++;
            }
            if (count != 2 || target == null) return ItemStack.EMPTY;
            if (target instanceof ItemDualSword) {
                return ItemDualSword.createDual(target);
            }
            if (target instanceof ItemFirearm) {
                return ItemFirearm.createDual(target);
            }
            return ItemStack.EMPTY;
        }

        @Override
        public boolean canCraftInDimensions(int width, int height) {
            return width * height >= 2;
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return DUAL_WEAPON.get();
        }
    }

    /**
     * Upgrades a standard quiver (variant 0) with a hopper into an Automatic Quiver (variant 1),
     * preserving stored arrow contents.
     */
    public static class AutomaticQuiverRecipe extends CustomRecipe {
        public AutomaticQuiverRecipe(CraftingBookCategory category) {
            super(category);
        }

        @Override
        public boolean matches(CraftingInput input, Level level) {
            boolean hasQuiver = false;
            boolean hasHopper = false;
            for (int i = 0; i < input.size(); i++) {
                ItemStack stack = input.getItem(i);
                if (stack.isEmpty()) continue;
                if (stack.getItem() instanceof ItemQuiver && ItemVariantSimple.getVariant(stack) == 0) {
                    if (hasQuiver) return false;
                    hasQuiver = true;
                } else if (stack.is(Items.HOPPER)) {
                    if (hasHopper) return false;
                    hasHopper = true;
                } else {
                    return false;
                }
            }
            return hasQuiver && hasHopper;
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            ItemStack quiver = ItemStack.EMPTY;
            boolean hasHopper = false;
            for (int i = 0; i < input.size(); i++) {
                ItemStack stack = input.getItem(i);
                if (stack.isEmpty()) continue;
                if (stack.getItem() instanceof ItemQuiver && ItemVariantSimple.getVariant(stack) == 0) {
                    if (!quiver.isEmpty()) return ItemStack.EMPTY;
                    quiver = stack;
                } else if (stack.is(Items.HOPPER)) {
                    if (hasHopper) return ItemStack.EMPTY;
                    hasHopper = true;
                } else {
                    return ItemStack.EMPTY;
                }
            }
            if (quiver.isEmpty() || !hasHopper) return ItemStack.EMPTY;
            ItemStack result = ItemVariantSimple.createVariant(ModItems.QUIVER.get(), 1);
            if (quiver.has(DataComponents.CONTAINER)) {
                result.set(DataComponents.CONTAINER, quiver.get(DataComponents.CONTAINER));
            }
            return result;
        }

        @Override
        public boolean canCraftInDimensions(int width, int height) {
            return width * height >= 2;
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return AUTOMATIC_QUIVER.get();
        }
    }

    /**
     * Attaches an {@code electromagnet_attachment} to {@code captain_americas_shield},
     * setting {@code ELECTROMAGNETIC=true} while preserving enchantments, damage, and name.
     */
    public static class ElectromagnetShieldRecipe extends CustomRecipe {
        public ElectromagnetShieldRecipe(CraftingBookCategory category) {
            super(category);
        }

        @Override
        public boolean matches(CraftingInput input, Level level) {
            boolean hasShield = false;
            boolean hasAttachment = false;
            for (int i = 0; i < input.size(); i++) {
                ItemStack stack = input.getItem(i);
                if (stack.isEmpty()) continue;
                if (stack.is(ModItems.CAPTAIN_AMERICAS_SHIELD.get()) && !ItemCapsShield.isElectromagnetic(stack)) {
                    if (hasShield) return false;
                    hasShield = true;
                } else if (stack.is(ModItems.ELECTROMAGNET_ATTACHMENT.get())) {
                    if (hasAttachment) return false;
                    hasAttachment = true;
                } else {
                    return false;
                }
            }
            return hasShield && hasAttachment;
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            ItemStack shield = ItemStack.EMPTY;
            boolean hasAttachment = false;
            for (int i = 0; i < input.size(); i++) {
                ItemStack stack = input.getItem(i);
                if (stack.isEmpty()) continue;
                if (stack.is(ModItems.CAPTAIN_AMERICAS_SHIELD.get()) && !ItemCapsShield.isElectromagnetic(stack)) {
                    if (!shield.isEmpty()) return ItemStack.EMPTY;
                    shield = stack;
                } else if (stack.is(ModItems.ELECTROMAGNET_ATTACHMENT.get())) {
                    if (hasAttachment) return ItemStack.EMPTY;
                    hasAttachment = true;
                } else {
                    return ItemStack.EMPTY;
                }
            }
            if (shield.isEmpty() || !hasAttachment) return ItemStack.EMPTY;
            return ItemCapsShield.setElectromagnetic(shield.copyWithCount(1), true);
        }

        @Override
        public boolean canCraftInDimensions(int width, int height) {
            return width * height >= 2;
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return ELECTROMAGNET_SHIELD.get();
        }
    }
}
