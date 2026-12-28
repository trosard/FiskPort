package com.fiskmods.heroes.pack.accessor;

import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.item.ItemDualSword;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.item.weapon.FiskTagWeaponRegistry;
import com.fiskmods.heroes.common.item.weapon.ItemCapsShield;
import com.fiskmods.heroes.common.item.weapon.ItemColdGun;
import com.fiskmods.heroes.common.item.weapon.ItemFirearm;
import com.fiskmods.heroes.common.item.weapon.ItemFiskTagWeapon;
import com.fiskmods.heroes.common.item.weapon.ItemHeatGun;
import com.fiskmods.heroes.common.item.weapon.ItemLaserGun;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;

public class JSItem {
    public static final JSItem EMPTY = new JSItem(ItemStack.EMPTY);
    private final ItemStack stack;

    private JSItem(ItemStack stack) {
        this.stack = stack != null ? stack : ItemStack.EMPTY;
    }

    public static JSItem wrap(ItemStack stack) {
        return stack == null || stack.isEmpty() ? EMPTY : new JSItem(stack);
    }

    public boolean isEmpty() {
        return stack.isEmpty();
    }

    public boolean matches(JSItem other) {
        if (other == null) return false;
        if (this.isEmpty() && other.isEmpty()) return true;
        return ItemStack.isSameItemSameComponents(this.stack, other.stack);
    }

    public String name() {
        if (isEmpty()) return "minecraft:air";
        if (stack.getItem() instanceof ItemFiskTagWeapon) return "fisktag:weapon";
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    public int stackSize() { return stack.getCount(); }
    public int maxStackSize() { return stack.getMaxStackSize(); }
    public int damage() { return stack.getDamageValue(); }
    public int maxDamage() { return stack.getMaxDamage(); }
    public String displayName() { return isEmpty() ? "null" : stack.getHoverName().getString(); }

    public boolean isWeapon() {
        if (isEmpty()) return false;
        Item i = stack.getItem();
        if (i instanceof ItemFiskTagWeapon
                || i instanceof ItemCapsShield
                || i instanceof ItemFirearm
                || i instanceof ItemColdGun
                || i instanceof ItemHeatGun
                || i instanceof ItemLaserGun) {
            return true;
        }
        return i instanceof SwordItem
                || i instanceof AxeItem
                || i instanceof TridentItem
                || i instanceof BowItem
                || i instanceof CrossbowItem;
    }

    public boolean isRifle() {
        if (isEmpty()) return false;
        if (stack.getItem() instanceof ItemFiskTagWeapon) {
            FiskTagWeaponRegistry.WeaponDef def = ItemFiskTagWeapon.getWeaponDef(stack);
            return def != null && "DOUBLE".equalsIgnoreCase(def.holdingPose());
        }
        return stack.is(ModItems.CHRONOS_RIFLE.get());
    }

    public boolean isGun() {
        if (isEmpty()) return false;
        if (stack.getItem() instanceof ItemFiskTagWeapon) {
            FiskTagWeaponRegistry.WeaponDef def = ItemFiskTagWeapon.getWeaponDef(stack);
            return def != null && def.hasProjectiles();
        }
        return stack.is(ModItems.DESERT_EAGLE.get()) || stack.is(ModItems.BERETTA_93R.get());
    }

    public boolean isLaserGun() {
        if (isEmpty()) return false;
        if (stack.getItem() instanceof ItemFiskTagWeapon) return true;
        return stack.is(ModItems.RIP_HUNTERS_GUN.get()) || stack.is(ModItems.CHRONOS_RIFLE.get());
    }

    public boolean doesNeedTwoHands() {
        if (isEmpty()) return false;
        if (stack.getItem() instanceof ItemFiskTagWeapon) {
            FiskTagWeaponRegistry.WeaponDef def = ItemFiskTagWeapon.getWeaponDef(stack);
            if (def != null) {
                return "DUAL".equalsIgnoreCase(def.holdingPose()) || "DOUBLE".equalsIgnoreCase(def.holdingPose());
            }
        }
        if ((stack.getItem() instanceof ItemDualSword && ItemDualSword.isDual(stack))
                || Boolean.TRUE.equals(stack.get(ModDataComponents.DUAL_WIELD.get()))) {
            return true;
        }
        return isRifle();
    }

    public boolean isRenamed() {
        return !isEmpty() && stack.has(DataComponents.CUSTOM_NAME);
    }

    public boolean isEnchanted() {
        return !isEmpty() && stack.isEnchanted();
    }

    public int getEnchantmentLevel(int id) {
        if (isEmpty()) return 0;
        ResourceKey<Enchantment> key = legacyEnchantmentKey(id);
        if (key == null) return 0;
        ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (enchantments.isEmpty()) return 0;
        for (var entry : enchantments.entrySet()) {
            Holder<Enchantment> holder = entry.getKey();
            if (holder.is(key)) {
                return entry.getIntValue();
            }
        }
        return 0;
    }

    public boolean hasEnchantment(int id) {
        return getEnchantmentLevel(id) > 0;
    }

    private static ResourceKey<Enchantment> legacyEnchantmentKey(int id) {
        return switch (id) {
            case 0 -> Enchantments.PROTECTION;
            case 1 -> Enchantments.FIRE_PROTECTION;
            case 2 -> Enchantments.FEATHER_FALLING;
            case 3 -> Enchantments.BLAST_PROTECTION;
            case 4 -> Enchantments.PROJECTILE_PROTECTION;
            case 5 -> Enchantments.RESPIRATION;
            case 6 -> Enchantments.AQUA_AFFINITY;
            case 7 -> Enchantments.THORNS;
            case 8 -> Enchantments.DEPTH_STRIDER;
            case 16 -> Enchantments.SHARPNESS;
            case 17 -> Enchantments.SMITE;
            case 18 -> Enchantments.BANE_OF_ARTHROPODS;
            case 19 -> Enchantments.KNOCKBACK;
            case 20 -> Enchantments.FIRE_ASPECT;
            case 21 -> Enchantments.LOOTING;
            case 32 -> Enchantments.EFFICIENCY;
            case 33 -> Enchantments.SILK_TOUCH;
            case 34 -> Enchantments.UNBREAKING;
            case 35 -> Enchantments.FORTUNE;
            case 48 -> Enchantments.POWER;
            case 49 -> Enchantments.PUNCH;
            case 50 -> Enchantments.FLAME;
            case 51 -> Enchantments.INFINITY;
            case 61 -> Enchantments.LUCK_OF_THE_SEA;
            case 62 -> Enchantments.LURE;
            default -> null;
        };
    }

    public String suitType() {
        if (isEmpty()) return "null";
        HeroIteration iter = HeroTracker.getHeroIterFromArmor(stack);
        return iter != null ? iter.getName() : "null";
    }

    public JSDataManager.JSCompoundTag nbt() {
        return JSDataManager.JSCompoundTag.forItemStack(stack);
    }

    public byte getByte(String key) {
        if ("Count".equals(key)) return (byte) stack.getCount();
        return nbt().getByte(key);
    }

    @Override
    public String toString() {
        return name() + "@" + damage();
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj instanceof String s) return name().equals(s) || toString().equals(s);
        return false;
    }
}
