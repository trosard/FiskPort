package com.fiskmods.heroes.common.menu;

import com.fiskmods.heroes.FiskHeroes;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, FiskHeroes.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<AlloySmelteryMenu>> ALLOY_SMELTERY =
            MENUS.register("alloy_smeltery", () -> IMenuTypeExtension.create(AlloySmelteryMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<SuitFabricatorMenu>> SUIT_FABRICATOR =
            MENUS.register("suit_fabricator", () -> IMenuTypeExtension.create(SuitFabricatorMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<SuitDatabaseMenu>> SUIT_DATABASE =
            MENUS.register("suit_database", () -> new MenuType<>(SuitDatabaseMenu::new, FeatureFlags.VANILLA_SET));

    public static final DeferredHolder<MenuType<?>, MenuType<SuitIteratorMenu>> SUIT_ITERATOR =
            MENUS.register("suit_iterator", () -> new MenuType<>(SuitIteratorMenu::new, FeatureFlags.VANILLA_SET));

    public static final DeferredHolder<MenuType<?>, MenuType<DisplayStandMenu>> DISPLAY_STAND =
            MENUS.register("display_stand", () -> IMenuTypeExtension.create(DisplayStandMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<SuitAugmentorMenu>> SUIT_AUGMENTOR =
            MENUS.register("suit_augmentor", () -> IMenuTypeExtension.create(SuitAugmentorMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<BulletPressMenu>> BULLET_PRESS =
            MENUS.register("bullet_press", () -> IMenuTypeExtension.create(BulletPressMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<QuiverMenu>> QUIVER =
            MENUS.register("quiver", () -> IMenuTypeExtension.create(QuiverMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<AmmoBagMenu>> AMMO_BAG =
            MENUS.register("ammo_bag", () -> IMenuTypeExtension.create(AmmoBagMenu::new));

    public static void register(IEventBus modBus) {
        MENUS.register(modBus);
    }
}
