package com.fiskmods.heroes.common.hero;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public class HeroTracker {
    public static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
    };

    public static HeroIteration getHeroIterFromArmor(ItemStack stack) {
        if (stack != null && !stack.isEmpty() && stack.getItem() instanceof ItemHeroArmor) {
            return ItemHeroArmor.get(stack);
        }
        return null;
    }

    public static Hero getHeroFromArmor(ItemStack stack) {
        HeroIteration iter = getHeroIterFromArmor(stack);
        return iter != null ? iter.hero : null;
    }

    /**
     * Checks if the entity is wearing a complete matching set of a Hero's required armor pieces.
     */
    public static HeroIteration iter(LivingEntity entity) {
        if (entity == null) return null;
        HeroIteration matched = null;
        byte sig = 0;

        for (int i = 0; i < 4; i++) {
            ItemStack stack = entity.getItemBySlot(ARMOR_SLOTS[i]);
            if (stack.isEmpty()) {
                continue;
            }
            HeroIteration pieceIter = getHeroIterFromArmor(stack);
            if (pieceIter == null) {
                return null;
            }
            if (matched != null && matched != pieceIter) {
                return null;
            }
            matched = pieceIter;
            sig = (byte) (sig | (1 << i));
        }

        if (matched == null) return null;
        return (sig & 15) == matched.hero.getArmorSignature() ? matched : null;
    }

    public static Hero get(LivingEntity entity) {
        HeroIteration iter = iter(entity);
        return iter != null ? iter.hero : null;
    }

    public static boolean has(LivingEntity entity) {
        return iter(entity) != null;
    }

    public static ItemStack getHeroCore(LivingEntity entity, Hero hero) {
        if (entity == null || hero == null) return ItemStack.EMPTY;
        int core = hero.getCorePieceOfSet();
        if (core < 0 || core > 3) return ItemStack.EMPTY;
        return entity.getItemBySlot(ARMOR_SLOTS[core]);
    }

    public static ItemStack[] getEquippedWeapons(LivingEntity entity, Hero hero) {
        ItemStack core = getHeroCore(entity, hero);
        return core.isEmpty() ? null : ItemHeroArmor.getWeapons(core);
    }

    /**
     * Exact 1.7.10 {@code SHHelper.canEquipWeapon} port:
     * returns true when the player can draw a stored primary weapon/item from the suit
     * OR store the currently held item (e.g. Mjolnir, Cap's Shield, or an Infinity Stone) into the suit.
     */
    public static boolean canEquipWeapon(LivingEntity entity, Hero hero) {
        if (entity == null || hero == null || hero.getWeaponEntries().isEmpty()) return false;
        ItemStack[] weapons = getEquippedWeapons(entity, hero);
        if (weapons == null || weapons.length == 0) return false;
        ItemStack held = entity.getMainHandItem();
        if (hero.getWeaponEntries().size() == 1) {
            boolean hasStored = weapons[0] != null && !weapons[0].isEmpty();
            if (hasStored) {
                return held.isEmpty();
            }
            return !held.isEmpty() && hero.getWeaponEntries().get(0).matches(held);
        }
        if (held.isEmpty()) {
            for (ItemStack w : weapons) {
                if (w != null && !w.isEmpty()) {
                    return true;
                }
            }
            return false;
        }
        return hero.findMatchingWeaponSlot(held, weapons) >= 0;
    }
}
