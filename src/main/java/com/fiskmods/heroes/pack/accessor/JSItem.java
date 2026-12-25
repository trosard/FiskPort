package com.fiskmods.heroes.pack.accessor;

import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.item.weapon.FiskTagWeaponRegistry;
import com.fiskmods.heroes.common.item.weapon.ItemFiskTagWeapon;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.*;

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
        if (i instanceof ItemFiskTagWeapon) return true;
        return i instanceof SwordItem || i instanceof AxeItem || i instanceof TridentItem || i instanceof BowItem;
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
        return isRifle();
    }

    public boolean isRenamed() {
        return !isEmpty() && stack.has(DataComponents.CUSTOM_NAME);
    }

    public boolean isEnchanted() {
        return !isEmpty() && stack.isEnchanted();
    }

    public int getEnchantmentLevel(int id) {
        return 0;
    }

    public boolean hasEnchantment(int id) {
        return false;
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
