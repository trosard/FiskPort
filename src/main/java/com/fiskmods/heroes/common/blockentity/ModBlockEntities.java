package com.fiskmods.heroes.common.blockentity;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.block.ModBlocks;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, FiskHeroes.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AlloySmelteryBlockEntity>> ALLOY_SMELTERY =
            BLOCK_ENTITIES.register("alloy_smeltery", () ->
                    BlockEntityType.Builder.of(AlloySmelteryBlockEntity::new, ModBlocks.ALLOY_SMELTERY.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SuitFabricatorBlockEntity>> SUIT_FABRICATOR =
            BLOCK_ENTITIES.register("suit_fabricator", () ->
                    BlockEntityType.Builder.of(SuitFabricatorBlockEntity::new,
                            ModBlocks.SUIT_FABRICATOR.get(),
                            ModBlocks.COSMIC_SUIT_FABRICATOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DisplayStandBlockEntity>> DISPLAY_STAND =
            BLOCK_ENTITIES.register("display_stand", () ->
                    BlockEntityType.Builder.of(DisplayStandBlockEntity::new,
                            ModBlocks.DISPLAY_STAND.get(),
                            ModBlocks.GLASS_DISPLAY_STAND.get(),
                            ModBlocks.CLAY_DISPLAY_STAND.get(),
                            ModBlocks.WOOD_DISPLAY_STAND.get(),
                            ModBlocks.HOLOGRAPHIC_DISPLAY_STAND.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TreadmillBlockEntity>> TREADMILL =
            BLOCK_ENTITIES.register("treadmill", () ->
                    BlockEntityType.Builder.of(TreadmillBlockEntity::new, ModBlocks.TREADMILL.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SuitDatabaseBlockEntity>> SUIT_DATABASE =
            BLOCK_ENTITIES.register("suit_database", () ->
                    BlockEntityType.Builder.of(SuitDatabaseBlockEntity::new, ModBlocks.SUIT_DATABASE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SuitAugmentorBlockEntity>> SUIT_AUGMENTOR =
            BLOCK_ENTITIES.register("suit_augmentor", () ->
                    BlockEntityType.Builder.of(SuitAugmentorBlockEntity::new, ModBlocks.SUIT_AUGMENTOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BulletPressBlockEntity>> BULLET_PRESS =
            BLOCK_ENTITIES.register("bullet_press", () ->
                    BlockEntityType.Builder.of(BulletPressBlockEntity::new, ModBlocks.BULLET_PRESS.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MasonryOvenBlockEntity>> MASONRY_OVEN =
            BLOCK_ENTITIES.register("masonry_oven", () ->
                    BlockEntityType.Builder.of(MasonryOvenBlockEntity::new, ModBlocks.MASONRY_OVEN.get()).build(null));

    public static void register(IEventBus modBus) {
        BLOCK_ENTITIES.register(modBus);
    }
}
