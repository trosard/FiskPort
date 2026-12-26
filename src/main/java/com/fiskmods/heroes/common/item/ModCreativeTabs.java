package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.SHConstants;
import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.item.weapon.ItemCapsShield;
import com.fiskmods.heroes.common.item.weapon.ItemFirearm;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Comparator;
import java.util.List;

/**
 * 1:1 creative tab order, icons, and full variant expansion matching Fisk's Superheroes v2.4.0 (1.7.10).
 * Keeps in-game tab display names as "Fisk's Superheroes".
 */
public class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, FiskHeroes.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB_SUITS = CREATIVE_TABS.register("suits", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.fiskheroes"))
                    .icon(() -> new ItemStack(ModItems.METAHUMAN_LOG.get()))
                    .displayItems((params, output) -> {
                        List<Hero> sorted = HeroRegistry.INSTANCE.getAllHeroes().stream()
                                .filter(h -> !h.isHidden())
                                .sorted(Comparator.comparing(Hero::getTier).thenComparing(Hero::getLocalizedName))
                                .toList();
                        for (Hero hero : sorted) {
                            var iter = hero.getDefault();
                            for (int slot = 0; slot < 4; slot++) {
                                ItemStack piece = iter.createArmor(slot);
                                if (!piece.isEmpty()) output.accept(piece);
                            }
                        }
                    })
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB_ITEMS = CREATIVE_TABS.register("items", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.fiskheroes.items"))
                    .icon(() -> new ItemStack(ModItems.TUTRIDIUM_GEM.get()))
                    .displayItems((params, output) -> {
                        for (var deferred : ModItems.CREATIVE_ITEMS) {
                            Item item = deferred.get();
                            if (item == ModItems.SUIT_UPGRADE.get()) {
                                for (int i = 0; i < 5; i++) output.accept(ItemVariantSimple.createVariant(item, i));
                            } else if (item == ModItems.SUIT_DATA_DRIVE.get()) {
                                for (int i = 0; i < 16; i++) output.accept(ItemSuitDrive.createColored(i));
                            } else if (item == ModItems.VIBRANIUM_DISC.get()) {
                                for (int i = 0; i < 3; i++) output.accept(ItemVariantSimple.createVariant(item, i));
                            } else if (item == ModItems.SWORD_BLADE.get()) {
                                for (int i = 0; i < 2; i++) output.accept(ItemVariantSimple.createVariant(item, i));
                            } else {
                                output.accept(item);
                            }
                        }
                    })
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB_BLOCKS = CREATIVE_TABS.register("blocks", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.fiskheroes.blocks"))
                    .icon(() -> new ItemStack(ModBlocks.TUTRIDIUM_BLOCK.get()))
                    .displayItems((params, output) -> ModBlocks.CREATIVE_BLOCKS.forEach(b -> output.accept(b.get())))
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB_EQUIPMENT = CREATIVE_TABS.register("equipment", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.fiskheroes.equipment"))
                    .icon(() -> new ItemStack(ModItems.CAPTAIN_AMERICAS_SHIELD.get()))
                    .displayItems((params, output) -> {
                        for (var deferred : ModItems.CREATIVE_EQUIPMENT) {
                            Item item = deferred.get();
                            if (item == ModItems.FLASH_RING.get()) {
                                output.accept(new ItemStack(item));
                                for (Hero h : ItemFlashRing.getEligibleHeroes()) {
                                    output.accept(ItemFlashRing.createForHero(h.getDefault()));
                                }
                            } else if (item == ModItems.MINI_SUIT.get()) {
                                for (Hero h : ItemMiniSuit.getEligibleHeroes()) {
                                    output.accept(ItemMiniSuit.createForHero(h.getDefault()));
                                }
                            } else if (item == ModItems.TACHYON_PROTOTYPE.get() || item == ModItems.TACHYON_DEVICE.get()) {
                                output.accept(new ItemStack(item));
                                ItemStack charged = new ItemStack(item);
                                ItemTachyonDevice.setCharge(charged, SHConstants.MAX_CHARGE_DEVICE);
                                output.accept(charged);
                            } else if (item == ModItems.SUBATOMIC_BATTERY.get()) {
                                output.accept(new ItemStack(item));
                                ItemStack charged = new ItemStack(item);
                                ItemSubatomicBattery.setCharge(charged, ItemSubatomicBattery.MAX_CHARGE);
                                output.accept(charged);
                            } else if (item == ModItems.CAPTAIN_AMERICAS_SHIELD.get()) {
                                output.accept(new ItemStack(item));
                                output.accept(ItemCapsShield.setElectromagnetic(new ItemStack(item), true));
                            } else if (item == ModItems.KATANA.get() || item == ModItems.CHOKUTO.get() || item == ModItems.TACTICAL_TONFA.get()) {
                                output.accept(new ItemStack(item));
                                output.accept(ItemDualSword.createDual(item));
                            } else {
                                output.accept(item);
                            }
                        }
                    })
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB_ARCHERY = CREATIVE_TABS.register("archery", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.fiskheroes.archery"))
                    .icon(() -> new ItemStack(ModItems.COMPOUND_BOW.get()))
                    .displayItems((params, output) -> {
                        output.accept(ModItems.COMPOUND_BOW.get());
                        output.accept(ItemVariantSimple.createVariant(ModItems.QUIVER.get(), 0));
                        output.accept(ItemVariantSimple.createVariant(ModItems.QUIVER.get(), 1));
                        for (TrickArrowType type : TrickArrowType.values()) {
                            if (type == TrickArrowType.VIAL) {
                                // Expand over vanilla potions (matching 1.7.10 ArrowTypeVial)
                                BuiltInRegistries.POTION.holders().forEach(holder -> {
                                    Potion p = holder.value();
                                    if (p.getEffects().isEmpty()) return;
                                    ItemStack arrow = type.createStack();
                                    arrow.set(DataComponents.POTION_CONTENTS, new PotionContents(holder));
                                    output.accept(arrow);
                                });
                            } else {
                                output.accept(type.createStack());
                            }
                        }
                    })
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB_FIREARMS = CREATIVE_TABS.register("firearms", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.fiskheroes.firearms"))
                    .icon(() -> BulletRegistry.createStack(BulletRegistry.Tip.IRON, BulletRegistry.Casing.IRON, BulletRegistry.Propellant.GUNPOWDER))
                    .displayItems((params, output) -> {
                        output.accept(new ItemStack(ModItems.DESERT_EAGLE.get()));
                        output.accept(ItemFirearm.createDual(ModItems.DESERT_EAGLE.get()));
                        output.accept(new ItemStack(ModItems.BERETTA_93R.get()));
                        output.accept(ItemFirearm.createDual(ModItems.BERETTA_93R.get()));
                        output.accept(new ItemStack(ModItems.AMMO_BAG.get()));
                        for (ItemStack bullet : BulletRegistry.getAllCreativeBullets()) {
                            output.accept(bullet);
                        }
                    })
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB_DISPLAY = CREATIVE_TABS.register("display", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.fiskheroes.display"))
                    .icon(() -> ItemDisplayStand.createVariant(ModBlocks.DISPLAY_STAND.get(), 0))
                    .displayItems((params, output) -> {
                        // 16 Wool Display Stands
                        for (int i = 0; i < 16; i++) {
                            output.accept(ItemDisplayStand.createVariant(ModBlocks.DISPLAY_STAND.get(), i));
                        }
                        // 1 Glass Display Stand
                        output.accept(ItemDisplayStand.createVariant(ModBlocks.GLASS_DISPLAY_STAND.get(), 0));
                        // 17 Clay Display Stands (16=undyed + 0..15)
                        output.accept(ItemDisplayStand.createVariant(ModBlocks.CLAY_DISPLAY_STAND.get(), ItemDisplayStand.UNDYED));
                        for (int i = 0; i < 16; i++) {
                            output.accept(ItemDisplayStand.createVariant(ModBlocks.CLAY_DISPLAY_STAND.get(), i));
                        }
                        // 6 Wood Display Stands
                        for (int i = 0; i < 6; i++) {
                            output.accept(ItemDisplayStand.createVariant(ModBlocks.WOOD_DISPLAY_STAND.get(), i));
                        }
                        // Holographic Display Stand & Display Case
                        output.accept(new ItemStack(ModBlocks.HOLOGRAPHIC_DISPLAY_STAND.get()));
                        output.accept(new ItemStack(ModItems.DISPLAY_CASE.get()));
                    })
                    .build());

    public static void register(IEventBus modBus) {
        CREATIVE_TABS.register(modBus);
    }
}
