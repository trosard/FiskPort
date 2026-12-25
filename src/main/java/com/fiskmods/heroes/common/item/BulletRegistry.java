package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.common.component.ModDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Exact 1.7.10 FiskHeroes bullet component registry (7 casings, 15 tips, 7 propellants).
 * Valid creative combinations where {@code propellant.power <= casing.tolerance} total 540 bullets.
 */
public final class BulletRegistry {
    private BulletRegistry() {}

    public enum Casing {
        IRON(0, "iron", 2, 1.0F, 1.0F, 1.0F),
        GOLD(1, "gold", 2, 1.2F, 0.8F, 1.1F),
        WOOD(2, "wood", 1, 0.7F, 0.8F, 1.0F),
        TITANIUM(3, "titanium", 3, 0.85F, 1.1F, 1.0F),
        GOLD_TITANIUM(4, "gold_titanium", 4, 1.15F, 1.05F, 1.0F),
        VIBRANIUM(5, "vibranium", 5, 1.2F, 1.1F, 0.8F),
        DWARF_STAR(6, "dwarf_star", 5, 0.95F, 1.15F, 1.1F);

        public final int id;
        public final String key;
        public final int tolerance;
        public final float accuracy;
        public final float damage;
        public final float range;

        Casing(int id, String key, int tolerance, float accuracy, float damage, float range) {
            this.id = id;
            this.key = key;
            this.tolerance = tolerance;
            this.accuracy = accuracy;
            this.damage = damage;
            this.range = range;
        }

        public static Casing byId(int id) {
            Casing[] vals = values();
            return id >= 0 && id < vals.length ? vals[id] : IRON;
        }
    }

    public enum Tip {
        IRON(0, "iron", 6.0F, 0xCCCCCC),
        GOLD(1, "gold", 5.0F, 0xFFF0AC, "dense"),
        DIAMOND(2, "diamond", 8.0F, 0x99F2E4, "piercing"),
        EMERALD(3, "emerald", 6.0F, 0xC0E8BF, "stabilizing"),
        WOOD(4, "wood", 4.0F, 0xBCA98D),
        FLINT(5, "flint", 4.5F, 0xDCDCD2),
        BONE(6, "bone", 4.0F, 0xE8E4D2, "crude"),
        QUARTZ(7, "quartz", 5.0F, 0xDDD4C6, "piercing"),
        TUTRIDIUM(8, "tutridium", 5.0F, 0xC5D7F1, "tutridium", "penetrating"),
        TITANIUM(9, "titanium", 6.5F, 0xE9D8BD),
        GOLD_TITANIUM(10, "gold_titanium", 7.0F, 0xFFFFAC),
        VIBRANIUM(11, "vibranium", 8.0F, 0xDCDCD2, "penetrating"),
        ETERNIUM(12, "eternium", 7.0F, 0xF3A37B, "eternium"),
        DWARF_STAR(13, "dwarf_star", 6.5F, 0x858D65, "explode", "penetrating"),
        TUTRITE(14, "tutrite", 6.0F, 0xB2CEE2, "counter_intuitive");

        public final int id;
        public final String key;
        public final float damage;
        public final int color;
        public final String[] modifiers;

        Tip(int id, String key, float damage, int color, String... modifiers) {
            this.id = id;
            this.key = key;
            this.damage = damage;
            this.color = color;
            this.modifiers = modifiers;
        }

        public static Tip byId(int id) {
            Tip[] vals = values();
            return id >= 0 && id < vals.length ? vals[id] : IRON;
        }
    }

    public enum Propellant {
        GUNPOWDER(0, "gunpowder", 2, 1.0F, 1.0F, 1.0F, 1.0F),
        GLOWSTONE(1, "glowstone", 1, 0.9F, 1.1F, 0.95F, 1.0F),
        REDSTONE(2, "redstone", 1, 0.8F, 0.9F, 0.85F, 1.0F),
        BLAZE_POWDER(3, "blaze_powder", 3, 1.1F, 1.1F, 1.05F, 1.5F),
        RADIANT_OLIVINE(4, "radiant_olivine", 1, 0.8F, 1.2F, 0.95F, 1.0F),
        NEXUS_SOIL(5, "nexus_soil", 4, 1.2F, 1.3F, 1.2F, 2.0F),
        DWARF_STAR(6, "dwarf_star", 5, 1.3F, 1.2F, 1.15F, 1.5F);

        public final int id;
        public final String key;
        public final int power;
        public final float range;
        public final float speed;
        public final float damage;
        public final float recoil;

        Propellant(int id, String key, int power, float range, float speed, float damage, float recoil) {
            this.id = id;
            this.key = key;
            this.power = power;
            this.range = range;
            this.speed = speed;
            this.damage = damage;
            this.recoil = recoil;
        }

        public static Propellant byId(int id) {
            Propellant[] vals = values();
            return id >= 0 && id < vals.length ? vals[id] : GUNPOWDER;
        }
    }

    public static final ChatFormatting[] BAR_COLORS = {
            ChatFormatting.GREEN, ChatFormatting.YELLOW, ChatFormatting.GOLD, ChatFormatting.RED, ChatFormatting.DARK_RED
    };

    public static ModDataComponents.BulletData getData(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return new ModDataComponents.BulletData(0, 0, 0);
        ModDataComponents.BulletData d = stack.get(ModDataComponents.BULLET_DATA.get());
        return d != null ? d : new ModDataComponents.BulletData(0, 0, 0);
    }

    public static ItemStack createStack(Tip tip, Casing casing, Propellant propellant) {
        return createStack(tip, casing, propellant, 1);
    }

    public static ItemStack createStack(Tip tip, Casing casing, Propellant propellant, int count) {
        ItemStack stack = new ItemStack(ModItems.BULLET.get(), count);
        stack.set(ModDataComponents.BULLET_DATA.get(), new ModDataComponents.BulletData(tip.id, casing.id, propellant.id));
        return stack;
    }

    public static float calculateDamage(ModDataComponents.BulletData data) {
        Tip tip = Tip.byId(data.tip());
        Casing casing = Casing.byId(data.casing());
        Propellant propellant = Propellant.byId(data.propellant());
        return tip.damage * casing.damage * propellant.damage;
    }

    public static float calculateAccuracy(ModDataComponents.BulletData data) {
        return Casing.byId(data.casing()).accuracy;
    }

    public static float calculateRange(ModDataComponents.BulletData data) {
        return Casing.byId(data.casing()).range * Propellant.byId(data.propellant()).range;
    }

    public static float calculateSpeed(ModDataComponents.BulletData data) {
        return Propellant.byId(data.propellant()).speed;
    }

    public static List<ItemStack> getAllCreativeBullets() {
        List<ItemStack> list = new ArrayList<>(540);
        for (Tip tip : Tip.values()) {
            for (Casing casing : Casing.values()) {
                for (Propellant propellant : Propellant.values()) {
                    if (propellant.power <= casing.tolerance) {
                        list.add(createStack(tip, casing, propellant));
                    }
                }
            }
        }
        return list;
    }
}
