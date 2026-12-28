package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.SHConstants;
import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.fiskmods.heroes.common.item.weapon.*;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.SimpleTier;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(FiskHeroes.MODID);

    public static final List<DeferredItem<? extends Item>> CREATIVE_ITEMS = new ArrayList<>();
    public static final List<DeferredItem<? extends Item>> CREATIVE_EQUIPMENT = new ArrayList<>();
    public static final List<DeferredItem<? extends Item>> CREATIVE_ARCHERY = new ArrayList<>();
    public static final List<DeferredItem<? extends Item>> CREATIVE_FIREARMS = new ArrayList<>();
    public static final List<DeferredItem<? extends Item>> CREATIVE_DISPLAY = new ArrayList<>();

    // Tutridium tool tier matching 1.7.10 stats: uses=1652, speed=10.0F, attackBonus=2.0F, enchantability=8
    public static final Tier TIER_TUTRIDIUM = new SimpleTier(
            BlockTags.INCORRECT_FOR_DIAMOND_TOOL,
            1652,
            10.0F,
            2.0F,
            8,
            () -> Ingredient.of(ModItems.TUTRIDIUM_GEM.get())
    );

    // 4 Superhero Armor Pieces (data-driven via ModDataComponents.HERO_SUIT)
    public static final DeferredItem<ItemHeroArmor> SUPERHERO_HELMET = ITEMS.register("superhero_helmet",
            () -> new ItemHeroArmor(ArmorItem.Type.HELMET, 0));
    public static final DeferredItem<ItemHeroArmor> SUPERHERO_CHESTPLATE = ITEMS.register("superhero_chestplate",
            () -> new ItemHeroArmor(ArmorItem.Type.CHESTPLATE, 1));
    public static final DeferredItem<ItemHeroArmor> SUPERHERO_LEGGINGS = ITEMS.register("superhero_leggings",
            () -> new ItemHeroArmor(ArmorItem.Type.LEGGINGS, 2));
    public static final DeferredItem<ItemHeroArmor> SUPERHERO_BOOTS = ITEMS.register("superhero_boots",
            () -> new ItemHeroArmor(ArmorItem.Type.BOOTS, 3));

    public static ItemHeroArmor getHeroArmor(int slot) {
        return switch (slot) {
            case 0 -> SUPERHERO_HELMET.get();
            case 1 -> SUPERHERO_CHESTPLATE.get();
            case 2 -> SUPERHERO_LEGGINGS.get();
            case 3 -> SUPERHERO_BOOTS.get();
            default -> throw new IllegalArgumentException("Invalid armor slot: " + slot);
        };
    }

    // --- General Items & Materials ---
    public static final DeferredItem<Item> SUIT_CORE = regItem("suit_core", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SUIT_UPGRADE = regItem("suit_upgrade", () -> new ItemVariantSimple(new Item.Properties(),
            "item.fiskheroes.suit_upgrade_0", "item.fiskheroes.suit_upgrade_1", "item.fiskheroes.suit_upgrade_2",
            "item.fiskheroes.suit_upgrade_3", "item.fiskheroes.suit_upgrade_4"));
    public static final DeferredItem<Item> SUIT_DATA_DRIVE = regItem("suit_data_drive", () -> new ItemSuitDrive(new Item.Properties()));
    public static final DeferredItem<Item> METAHUMAN_LOG = regItem("metahuman_log", () -> new ItemMetahumanLog(new Item.Properties()));
    public static final DeferredItem<Item> DEBUG_BOOK = ITEMS.register("debug_book", () -> new Item(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> TUTRIDIUM_GEM = regItem("tutridium_gem", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> RAW_VIBRANIUM = regItem("raw_vibranium", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> VIBRANIUM_INGOT = regItem("vibranium_ingot", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> VIBRANIUM_DISC = regItem("vibranium_disc", () -> new ItemVariantSimple(new Item.Properties(),
            "item.vibranium_disc.normal.name", "item.vibranium_disc.red.name", "item.vibranium_disc.blue.name"));
    public static final DeferredItem<Item> TITANIUM_INGOT = regItem("titanium_ingot", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> TITANIUM_NUGGET = regItem("titanium_nugget", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> GOLD_TITANIUM_INGOT = regItem("gold_titanium_ingot", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> GOLD_TITANIUM_NUGGET = regItem("gold_titanium_nugget", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> RAW_DWARF_STAR = regItem("raw_dwarf_star", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> DWARF_STAR_ALLOY = regItem("dwarf_star_alloy", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> ETERNIUM_SHARD = regItem("eternium_shard", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> RAW_TUTRITE = regItem("raw_tutrite", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> CRYSTALLINE_TUTRITE = regItem("crystalline_tutrite", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> OLIVINE = regItem("olivine", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> OLIVINE_DUST = regItem("olivine_dust", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> RADIANT_OLIVINE_DUST = regItem("radiant_olivine_dust", () -> new ItemRadiantOlivineDust(new Item.Properties()));
    public static final DeferredItem<Item> GUN_BASE = regItem("gun_base", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> RIFLE_BASE = regItem("rifle_base", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SWORD_BLADE = regItem("sword_blade", () -> new ItemVariantSimple(new Item.Properties(),
            "item.sword_blade.katana.name", "item.sword_blade.scimitar.name"));
    public static final DeferredItem<Item> HANDLE = regItem("handle", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> MOONSHROOM_ROD = regItem("moonshroom_rod", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> CREETLE_SHELL = regItem("creetle_shell", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> CREETLE_CHIP = regItem("creetle_chip", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> IRIDESCENT_GOLD = regItem("iridescent_gold", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> PIZZA_DOUGH = regItem("pizza_dough", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> PIZZA_BOTTOM = regItem("pizza_bottom", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> TOMATO_SEEDS = regItem("tomato_seeds", () -> new ItemNameBlockItem(ModBlocks.TOMATO_PLANT.get(), new Item.Properties()));
    public static final DeferredItem<Item> TOMATO = regItem("tomato", () -> new Item(new Item.Properties()
            .food(new FoodProperties.Builder().nutrition(4).saturationModifier(0.3F).build())));
    public static final DeferredItem<Item> ROTTEN_TOMATO = regItem("rotten_tomato", () -> new ItemRottenTomato(new Item.Properties()));
    public static final DeferredItem<Item> TOMATO_SAUCE = regItem("tomato_sauce", () -> new Item(new Item.Properties()
            .stacksTo(16)
            .food(new FoodProperties.Builder().nutrition(5).saturationModifier(0.4F).build())));
    public static final DeferredItem<Item> HEART_SHAPED_HERB_ROOT = regItem("heart_shaped_herb_root", () -> new ItemNameBlockItem(ModBlocks.HEART_SHAPED_HERB_PLANT.get(), new Item.Properties()));
    public static final DeferredItem<Item> HEART_SHAPED_HERB = regItem("heart_shaped_herb", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> EXCLUSIVITY_TOKEN = ITEMS.register("exclusivity_token", () -> new Item(new Item.Properties()));

    // --- Equipment & Weapons ---
    public static final DeferredItem<Item> FLASH_RING = regEquip("flash_ring", () -> new ItemFlashRing(new Item.Properties()));
    public static final DeferredItem<Item> MINI_SUIT = regEquip("mini_suit", () -> new ItemMiniSuit(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> VELOCITY_NINE = regEquip("velocity_nine", () -> new ItemVelocityNine(new Item.Properties()));
    public static final DeferredItem<Item> TACHYON_PROTOTYPE = regEquip("tachyon_prototype", () -> new ItemTachyonDevice(new Item.Properties(), SHConstants.MAX_CHARGE_DEVICE));
    public static final DeferredItem<Item> TACHYON_DEVICE = regEquip("tachyon_device", () -> new ItemTachyonDevice(new Item.Properties(), SHConstants.MAX_CHARGE_DEVICE));
    public static final DeferredItem<Item> TUTRIDIUM_PICKAXE = regEquip("tutridium_pickaxe", () -> new PickaxeItem(TIER_TUTRIDIUM,
            new Item.Properties().attributes(PickaxeItem.createAttributes(TIER_TUTRIDIUM, 1.0F, -2.8F))));
    public static final DeferredItem<Item> TUTRIDIUM_SHOVEL = regEquip("tutridium_shovel", () -> new ShovelItem(TIER_TUTRIDIUM,
            new Item.Properties().attributes(ShovelItem.createAttributes(TIER_TUTRIDIUM, 1.5F, -3.0F))));
    public static final DeferredItem<Item> TACHYON_BATTERY = regEquip("tachyon_battery", () -> new ItemTachyonBattery(new Item.Properties()));
    public static final DeferredItem<Item> SUBATOMIC_BATTERY = regEquip("subatomic_battery", () -> new ItemSubatomicBattery(new Item.Properties()));
    public static final DeferredItem<Item> ELECTROMAGNET_ATTACHMENT = regEquip("electromagnet_attachment", () -> new Item(new Item.Properties()));

    public static final DeferredItem<Item> CAPTAIN_AMERICAS_SHIELD = regEquip("captain_americas_shield", () -> new ItemCapsShield(
            new Item.Properties().durability(SHConstants.MAX_DMG_CPT_AMERICA_SHIELD)));
    public static final DeferredItem<Item> KATANA = regEquip("katana", () -> new ItemDualSword(TIER_TUTRIDIUM,
            new Item.Properties().durability(SHConstants.MAX_DMG_KATANA).attributes(SwordItem.createAttributes(TIER_TUTRIDIUM, 4, -2.2F))));
    public static final DeferredItem<Item> CHOKUTO = regEquip("chokuto", () -> new ItemDualSword(TIER_TUTRIDIUM,
            new Item.Properties().durability(SHConstants.MAX_DMG_CHOKUTO).attributes(SwordItem.createAttributes(TIER_TUTRIDIUM, 4, -2.2F))));
    public static final DeferredItem<Item> SCIMITAR = regEquip("scimitar", () -> new SwordItem(TIER_TUTRIDIUM,
            new Item.Properties().durability(SHConstants.MAX_DMG_SCIMITAR).attributes(SwordItem.createAttributes(TIER_TUTRIDIUM, 4, -2.3F))));
    public static final DeferredItem<Item> TACTICAL_TONFA = regEquip("tactical_tonfa", () -> new ItemTacticalTonfa(TIER_TUTRIDIUM,
            new Item.Properties().durability(SHConstants.MAX_DMG_TONFA).attributes(SwordItem.createAttributes(TIER_TUTRIDIUM, 3, -2.0F))));
    public static final DeferredItem<Item> BO_STAFF = regEquip("bo_staff", () -> new ItemBoStaff(TIER_TUTRIDIUM,
            new Item.Properties().durability(SHConstants.MAX_DMG_BO_STAFF).attributes(SwordItem.createAttributes(TIER_TUTRIDIUM, 3, -2.4F))));
    public static final DeferredItem<Item> RUPTURES_SCYTHE = regEquip("ruptures_scythe", () -> new SwordItem(TIER_TUTRIDIUM,
            new Item.Properties().durability(SHConstants.MAX_DMG_RUPTURE_SCYTHE).attributes(SwordItem.createAttributes(TIER_TUTRIDIUM, 4, -2.6F))));
    public static final DeferredItem<Item> COLD_GUN = regEquip("cold_gun", () -> new ItemColdGun(new Item.Properties().stacksTo(1).durability(600)));
    public static final DeferredItem<Item> HEAT_GUN = regEquip("heat_gun", () -> new ItemHeatGun(new Item.Properties().stacksTo(1).durability(600)));
    public static final DeferredItem<Item> RIP_HUNTERS_GUN = regEquip("rip_hunters_gun", () -> new ItemLaserGun(
            new Item.Properties().stacksTo(1), 9.0F, 0x44EEFF, 10, false, ModSounds.ITEM_RIPSGUN_SHOOT));
    public static final DeferredItem<Item> CHRONOS_RIFLE = regEquip("chronos_rifle", () -> new ItemLaserGun(
            new Item.Properties().stacksTo(1), 13.0F, 0xFFAA22, 16, true, ModSounds.ITEM_CHRONOSRIFLE_SHOOT));
    public static final DeferredItem<Item> GRAPPLING_GUN = regEquip("grappling_gun", () -> new ItemGrapplingGun(new Item.Properties().stacksTo(1).durability(SHConstants.MAX_DMG_GRAPPLING_GUN)));
    public static final DeferredItem<Item> FISKTAG_WEAPON = ITEMS.register("fisktag_weapon", () -> new ItemFiskTagWeapon(new Item.Properties().stacksTo(1)));

    // --- Archery ---
    public static final DeferredItem<Item> COMPOUND_BOW = regArchery("compound_bow", () -> new ItemCompoundBow(new Item.Properties().durability(SHConstants.MAX_DMG_COMPOUND_BOW)));
    public static final DeferredItem<Item> QUIVER = regArchery("quiver", () -> new ItemQuiver(new Item.Properties()));
    public static final DeferredItem<Item> TRICK_ARROW = regArchery("trick_arrow", () -> new ItemTrickArrow(new Item.Properties()));

    // --- Firearms ---
    public static final DeferredItem<Item> DESERT_EAGLE = regFirearm("desert_eagle", () -> new ItemFirearm(
            new Item.Properties().stacksTo(1), 10.0F, 12, 1, ModSounds.ITEM_GUN_DEAGLE_SHOOT));
    public static final DeferredItem<Item> BERETTA_93R = regFirearm("beretta_93r", () -> new ItemFirearm(
            new Item.Properties().stacksTo(1), 5.5F, 8, 3, ModSounds.ITEM_GUN_BERETTA_SHOOT));
    public static final DeferredItem<Item> AMMO_BAG = regFirearm("ammo_bag", () -> new ItemAmmoBag(new Item.Properties()));
    public static final DeferredItem<Item> BULLET = regFirearm("bullet", () -> new ItemBullet(new Item.Properties()));

    // --- Display ---
    public static final DeferredItem<Item> DISPLAY_CASE = regDisplay("display_case", () -> new Item(new Item.Properties()));

    private static DeferredItem<Item> regItem(String name, Supplier<Item> sup) {
        DeferredItem<Item> item = ITEMS.register(name, sup);
        CREATIVE_ITEMS.add(item);
        return item;
    }

    private static DeferredItem<Item> regEquip(String name, Supplier<Item> sup) {
        DeferredItem<Item> item = ITEMS.register(name, sup);
        CREATIVE_EQUIPMENT.add(item);
        return item;
    }

    private static DeferredItem<Item> regArchery(String name, Supplier<Item> sup) {
        DeferredItem<Item> item = ITEMS.register(name, sup);
        CREATIVE_ARCHERY.add(item);
        return item;
    }

    private static DeferredItem<Item> regFirearm(String name, Supplier<Item> sup) {
        DeferredItem<Item> item = ITEMS.register(name, sup);
        CREATIVE_FIREARMS.add(item);
        return item;
    }

    private static DeferredItem<Item> regDisplay(String name, Supplier<Item> sup) {
        DeferredItem<Item> item = ITEMS.register(name, sup);
        CREATIVE_DISPLAY.add(item);
        return item;
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }
}
