package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Comparator;
import java.util.List;

public class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, FiskHeroes.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB_SUITS = CREATIVE_TABS.register("suits", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.fiskheroes"))
                    .icon(() -> {
                        Hero flash = HeroRegistry.INSTANCE.getHero("fiskheroes:the_flash");
                        if (flash != null) {
                            ItemStack helm = flash.getDefault().createHelmet();
                            if (!helm.isEmpty()) return helm;
                        }
                        return new ItemStack(ModItems.SUPERHERO_CHESTPLATE.get());
                    })
                    .displayItems((params, output) -> {
                        List<Hero> sorted = HeroRegistry.INSTANCE.getAllHeroes().stream()
                                .filter(h -> !h.isHidden())
                                .sorted(Comparator.comparing(Hero::getTier).thenComparing(Hero::getLocalizedName))
                                .toList();
                        for (Hero hero : sorted) {
                            HeroIteration iter = hero.getDefault();
                            for (int slot = 0; slot < 4; slot++) {
                                ItemStack piece = iter.createArmor(slot);
                                if (!piece.isEmpty()) {
                                    output.accept(piece);
                                }
                            }
                        }
                    })
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB_ITEMS = CREATIVE_TABS.register("items", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.fiskheroes.items"))
                    .icon(() -> new ItemStack(ModItems.TUTRIDIUM_GEM.get()))
                    .displayItems((params, output) -> ModItems.CREATIVE_ITEMS.forEach(i -> output.accept(i.get())))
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
                    .displayItems((params, output) -> ModItems.CREATIVE_EQUIPMENT.forEach(i -> output.accept(i.get())))
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB_ARCHERY = CREATIVE_TABS.register("archery", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.fiskheroes.archery"))
                    .icon(() -> new ItemStack(ModItems.COMPOUND_BOW.get()))
                    .displayItems((params, output) -> ModItems.CREATIVE_ARCHERY.forEach(i -> output.accept(i.get())))
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB_FIREARMS = CREATIVE_TABS.register("firearms", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.fiskheroes.firearms"))
                    .icon(() -> new ItemStack(ModItems.DESERT_EAGLE.get()))
                    .displayItems((params, output) -> ModItems.CREATIVE_FIREARMS.forEach(i -> output.accept(i.get())))
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB_DISPLAY = CREATIVE_TABS.register("display", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.fiskheroes.display"))
                    .icon(() -> new ItemStack(ModBlocks.DISPLAY_STAND.get()))
                    .displayItems((params, output) -> {
                        ModBlocks.CREATIVE_DISPLAY_BLOCKS.forEach(b -> output.accept(b.get()));
                        ModItems.CREATIVE_DISPLAY.forEach(i -> output.accept(i.get()));
                    })
                    .build());

    public static void register(IEventBus modBus) {
        CREATIVE_TABS.register(modBus);
    }
}
