package com.fiskmods.heroes.common.block;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.item.ItemDisplayStand;
import com.fiskmods.heroes.common.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(FiskHeroes.MODID);
    public static final List<DeferredBlock<Block>> CREATIVE_BLOCKS = new ArrayList<>();
    public static final List<DeferredBlock<Block>> CREATIVE_DISPLAY_BLOCKS = new ArrayList<>();

    // Ores & Stones
    public static final DeferredBlock<Block> TUTRIDIUM_ORE = registerBlock("tutridium_ore",
            () -> new DropExperienceBlock(UniformInt.of(3, 7), stoneProps(3.0F, 5.0F)));
    public static final DeferredBlock<Block> TUTRIDIUM_STONE = registerBlock("tutridium_stone",
            () -> new Block(stoneProps(3.0F, 10.0F)));
    public static final DeferredBlock<Block> VIBRANIUM_ORE = registerBlock("vibranium_ore",
            () -> new DropExperienceBlock(UniformInt.of(2, 5), stoneProps(10.0F, 2000.0F)));
    public static final DeferredBlock<Block> TITANIUM_ORE = registerBlock("titanium_ore",
            () -> new Block(stoneProps(4.0F, 100.0F)));
    public static final DeferredBlock<Block> DWARF_STAR_ORE = registerBlock("dwarf_star_ore",
            () -> new DropExperienceBlock(UniformInt.of(3, 7), stoneProps(15.0F, 3000.0F)));
    public static final DeferredBlock<Block> OLIVINE_ORE = registerBlock("olivine_ore",
            () -> new DropExperienceBlock(UniformInt.of(0, 2), stoneProps(2.0F, 5.0F)));
    public static final DeferredBlock<Block> ETERNIUM_ORE = registerBlock("eternium_ore",
            () -> new Block(stoneProps(5.0F, 3000.0F).lightLevel(s -> 7)));
    public static final DeferredBlock<Block> ETERNIUM_STONE = registerBlock("eternium_stone",
            () -> new Block(stoneProps(5.0F, 3000.0F)));

    // Compressed Metal / Gem Blocks
    public static final DeferredBlock<Block> TUTRIDIUM_BLOCK = registerBlock("tutridium_block",
            () -> new Block(metalProps(5.0F, 10.0F)));
    public static final DeferredBlock<Block> CRYSTALLINE_TUTRITE_BLOCK = registerBlock("crystalline_tutrite_block",
            () -> new Block(metalProps(5.0F, 10.0F)));
    public static final DeferredBlock<Block> IRIDESCENT_GOLD_BLOCK = registerBlock("iridescent_gold_block",
            () -> new Block(metalProps(4.0F, 10.0F)));
    public static final DeferredBlock<Block> VIBRANIUM_BLOCK = registerBlock("vibranium_block",
            () -> new Block(metalProps(5.0F, 4000.0F)));
    public static final DeferredBlock<Block> TITANIUM_BLOCK = registerBlock("titanium_block",
            () -> new Block(metalProps(10.0F, 100.0F)));
    public static final DeferredBlock<Block> GOLD_TITANIUM_BLOCK = registerBlock("gold_titanium_block",
            () -> new Block(metalProps(8.0F, 200.0F)));
    public static final DeferredBlock<Block> DWARF_STAR_BLOCK = registerBlock("dwarf_star_block",
            () -> new Block(metalProps(15.0F, 4000.0F)));
    public static final DeferredBlock<Block> OLIVINE_BLOCK = registerBlock("olivine_block",
            () -> new Block(stoneProps(3.0F, 5.0F)));
    public static final DeferredBlock<Block> PACKED_OLIVINE = registerBlock("packed_olivine",
            () -> new Block(metalProps(2.0F, 5.0F)));
    public static final DeferredBlock<Block> ETERNIUM_BLOCK = registerBlock("eternium_block",
            () -> new Block(metalProps(7.5F, 6000.0F).lightLevel(s -> 10)));
    public static final DeferredBlock<Block> SUPERCHARGED_ETERNIUM = registerBlock("supercharged_eternium",
            () -> new Block(metalProps(10.0F, 6000.0F).lightLevel(s -> 15).noOcclusion()));

    // Nexus & Quantum Realm Blocks
    public static final DeferredBlock<Block> NEXUS_BRICKS = registerBlock("nexus_bricks",
            () -> new Block(stoneProps(3.0F, 100.0F)));
    public static final DeferredBlock<Block> NEXUS_BRICK_STAIRS = registerBlock("nexus_brick_stairs",
            () -> new StairBlock(NEXUS_BRICKS.get().defaultBlockState(), stoneProps(3.0F, 100.0F)));
    public static final DeferredBlock<Block> NEXUS_BRICK_SLAB = registerBlock("nexus_brick_slab",
            () -> new SlabBlock(stoneProps(3.0F, 100.0F)));
    public static final DeferredBlock<Block> NEXUS_SOIL = registerBlock("nexus_soil",
            () -> new BlockNexusSoil(BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(0.9F).sound(SoundType.GRAVEL)));
    public static final DeferredBlock<Block> QUANTUM_MATTER = registerBlock("quantum_matter",
            () -> new Block(stoneProps(3.0F, 5.0F).sound(SoundType.AMETHYST)));
    public static final DeferredBlock<Block> UNSTABLE_QUANTUM_MATTER = registerBlock("unstable_quantum_matter",
            () -> new BlockQuantumHazard(stoneProps(3.0F, 5.0F).lightLevel(s -> 5).sound(SoundType.AMETHYST), true));
    public static final DeferredBlock<Block> QUANTUM_MATTER_BRICKS = registerBlock("quantum_matter_bricks",
            () -> new Block(stoneProps(3.0F, 10.0F).sound(SoundType.AMETHYST)));
    public static final DeferredBlock<Block> QUANTUM_MATTER_BRICK_STAIRS = registerBlock("quantum_matter_brick_stairs",
            () -> new StairBlock(QUANTUM_MATTER_BRICKS.get().defaultBlockState(), stoneProps(3.0F, 10.0F).sound(SoundType.AMETHYST)));
    public static final DeferredBlock<Block> QUANTUM_MATTER_BRICK_SLAB = registerBlock("quantum_matter_brick_slab",
            () -> new SlabBlock(stoneProps(3.0F, 10.0F).sound(SoundType.AMETHYST)));
    public static final DeferredBlock<Block> UNSTABLE_QUANTUM_MATTER_BRICKS = registerBlock("unstable_quantum_matter_bricks",
            () -> new Block(stoneProps(3.0F, 100.0F).lightLevel(s -> 5).sound(SoundType.AMETHYST)));
    public static final DeferredBlock<Block> DENSITY_ANOMALY = registerBlock("density_anomaly",
            () -> new BlockQuantumHazard(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(-1.0F, 3600000.0F).sound(SoundType.AMETHYST), false));
    public static final DeferredBlock<Block> TUTRITE_ORE = registerBlock("tutrite_ore",
            () -> new DropExperienceBlock(UniformInt.of(1, 3), stoneProps(5.0F, 20.0F).sound(SoundType.AMETHYST)));

    // Lunar Blocks
    public static final DeferredBlock<Block> LUNAR_SOIL = registerBlock("lunar_soil",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(0.6F).sound(SoundType.SAND)));
    public static final DeferredBlock<Block> COMPACTED_LUNAR_SOIL = registerBlock("compacted_lunar_soil",
            () -> new Block(stoneProps(1.0F, 5.0F)));
    public static final DeferredBlock<Block> LUNAR_ROCK = registerBlock("lunar_rock",
            () -> new Block(stoneProps(1.5F, 10.0F)));
    public static final DeferredBlock<Block> COBBLED_LUNAR_ROCK = registerBlock("cobbled_lunar_rock",
            () -> new Block(stoneProps(2.0F, 10.0F)));
    public static final DeferredBlock<Block> COBBLED_LUNAR_ROCK_STAIRS = registerBlock("cobbled_lunar_rock_stairs",
            () -> new StairBlock(COBBLED_LUNAR_ROCK.get().defaultBlockState(), stoneProps(2.0F, 10.0F)));
    public static final DeferredBlock<Block> COBBLED_LUNAR_ROCK_SLAB = registerBlock("cobbled_lunar_rock_slab",
            () -> new SlabBlock(stoneProps(2.0F, 10.0F)));
    public static final DeferredBlock<Block> LUNAR_ROCK_BRICKS = registerBlock("lunar_rock_bricks",
            () -> new Block(stoneProps(1.5F, 10.0F)));
    public static final DeferredBlock<Block> CHISELED_LUNAR_ROCK_BRICKS = registerBlock("chiseled_lunar_rock_bricks",
            () -> new Block(stoneProps(1.5F, 10.0F)));
    public static final DeferredBlock<Block> POLISHED_LUNAR_ROCK_BRICKS = registerBlock("polished_lunar_rock_bricks",
            () -> new Block(stoneProps(1.5F, 10.0F)));
    public static final DeferredBlock<Block> LUNAR_ROCK_BRICK_STAIRS = registerBlock("lunar_rock_brick_stairs",
            () -> new StairBlock(LUNAR_ROCK_BRICKS.get().defaultBlockState(), stoneProps(1.5F, 10.0F)));
    public static final DeferredBlock<Block> LUNAR_ROCK_BRICK_SLAB = registerBlock("lunar_rock_brick_slab",
            () -> new SlabBlock(stoneProps(1.5F, 10.0F)));
    public static final DeferredBlock<Block> LUNAR_IRON_ORE = registerBlock("lunar_iron_ore",
            () -> new Block(stoneProps(3.0F, 5.0F)));
    public static final DeferredBlock<Block> LUNAR_TITANIUM_ORE = registerBlock("lunar_titanium_ore",
            () -> new Block(stoneProps(4.0F, 100.0F)));
    public static final DeferredBlock<Block> LUNAR_REDSTONE_ORE = registerBlock("lunar_redstone_ore",
            () -> new RedStoneOreBlock(stoneProps(3.0F, 5.0F).lightLevel(s -> s.getValue(RedStoneOreBlock.LIT) ? 9 : 0)));
    public static final DeferredBlock<Block> LUNAR_OLIVINE_ORE = registerBlock("lunar_olivine_ore",
            () -> new DropExperienceBlock(UniformInt.of(0, 2), stoneProps(2.0F, 5.0F)));
    public static final DeferredBlock<Block> RADIANT_OLIVINE_BLOCK = registerBlock("radiant_olivine_block",
            () -> new Block(stoneProps(3.0F, 5.0F).lightLevel(s -> 15)));
    public static final DeferredBlock<Block> MOONSHROOM = registerBlock("moonshroom",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).noCollission().instabreak().lightLevel(s -> 8).sound(SoundType.GRASS).noOcclusion()) {
                private static final VoxelShape SHAPE = Block.box(4, 0, 4, 12, 10, 12);
                @Override
                protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return SHAPE; }
            });
    public static final DeferredBlock<Block> MOONSHROOM_CAP = registerBlock("moonshroom_cap",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(0.2F).lightLevel(s -> 12).sound(SoundType.WOOD)));
    public static final DeferredBlock<Block> MOONSHROOM_STEM = registerBlock("moonshroom_stem",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.QUARTZ).strength(0.2F).sound(SoundType.WOOD)));
    public static final DeferredBlock<Block> MOONSHROOM_BRICKS = registerBlock("moonshroom_bricks",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(0.4F, 2.0F).sound(SoundType.WOOD)));
    public static final DeferredBlock<Block> MOONSHROOM_BRICK_STAIRS = registerBlock("moonshroom_brick_stairs",
            () -> new StairBlock(MOONSHROOM_BRICKS.get().defaultBlockState(), BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(0.4F, 2.0F).sound(SoundType.WOOD)));
    public static final DeferredBlock<Block> MOONSHROOM_BRICK_SLAB = registerBlock("moonshroom_brick_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(0.4F, 2.0F).sound(SoundType.WOOD)));

    // Functional & Machine Blocks
    public static final DeferredBlock<Block> TREADMILL = registerBlock("treadmill",
            () -> new BlockTreadmill(metalProps(0.5F, 5.0F).noOcclusion()));
    public static final DeferredBlock<Block> SUIT_DATABASE = registerBlock("suit_database",
            () -> new BlockSuitDatabase(metalProps(3.0F, 5.0F)));
    public static final DeferredBlock<Block> SUIT_FABRICATOR = registerBlock("suit_fabricator",
            () -> new BlockSuitFabricator(metalProps(3.0F, 5.0F).noOcclusion()));
    public static final DeferredBlock<Block> COSMIC_SUIT_FABRICATOR = registerBlock("cosmic_suit_fabricator",
            () -> new BlockSuitFabricator(metalProps(3.0F, 5.0F).lightLevel(s -> 7).noOcclusion()));
    public static final DeferredBlock<Block> SUIT_ITERATOR = registerBlock("suit_iterator",
            () -> new BlockSuitIterator(metalProps(3.0F, 5.0F)));
    public static final DeferredBlock<Block> ALLOY_SMELTERY = registerBlock("alloy_smeltery",
            () -> new BlockAlloySmeltery(stoneProps(3.5F, 10.0F).lightLevel(s -> s.getValue(BlockAlloySmeltery.LIT) ? 13 : 0)));
    public static final DeferredBlock<Block> SUIT_AUGMENTOR = registerBlock("suit_augmentor",
            () -> new BlockSuitAugmentor(metalProps(3.0F, 5.0F)));
    public static final DeferredBlock<Block> WEAPON_CRATE = registerBlock("weapon_crate",
            () -> new BlockWeaponCrate(metalProps(4.0F, 200.0F)));
    public static final DeferredBlock<Block> BULLET_PRESS = registerBlock("bullet_press",
            () -> new BlockBulletPress(metalProps(3.0F, 5.0F)));
    public static final DeferredBlock<Block> MASONRY_OVEN = registerBlock("masonry_oven",
            () -> new BlockMasonryOven(stoneProps(3.5F, 10.0F).lightLevel(s -> s.getValue(BlockMasonryOven.LIT) ? 13 : 0)));
    public static final DeferredBlock<Block> HEART_SHAPED_HERB_PLANT = registerBlock("heart_shaped_herb_plant",
            () -> new BlockHeartShapedHerbPlant(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT).noCollission().randomTicks().instabreak()
                    .lightLevel(s -> s.getValue(BlockHeartShapedHerbPlant.AGE) == 4 ? 7 : 0)
                    .sound(SoundType.GRASS).noOcclusion()));
    public static final DeferredBlock<Block> TOMATO_PLANT = BLOCKS.register("tomato_plant",
            () -> new BlockTomatoPlant(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT).noCollission().randomTicks().instabreak()
                    .sound(SoundType.CROP).noOcclusion()));
    public static final DeferredBlock<Block> PIZZA = registerBlock("pizza",
            () -> new BlockPizza(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(0.5F).sound(SoundType.WOOL).noOcclusion()));
    public static final DeferredBlock<Block> BOXED_PIZZA = registerBlock("boxed_pizza",
            () -> new BlockBoxedPizza(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(0.1F).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredBlock<Block> CREETLE_JAR = registerBlock("creetle_jar",
            () -> new BlockCreetleJar(BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(0.3F).sound(SoundType.GLASS).noOcclusion()));
    public static final DeferredBlock<Block> ICE_LAYER = registerBlock("ice_layer",
            () -> new BlockIceLayer(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.ICE)
                    .friction(0.98F)
                    .strength(0.2F)
                    .sound(SoundType.GLASS)
                    .noOcclusion()
                    .randomTicks()));

    // Display Stands
    public static final DeferredBlock<Block> DISPLAY_STAND = registerDisplayStandBlock("display_stand",
            () -> new BlockDisplayStand(stoneProps(1.5F, 6.0F).noOcclusion()));
    public static final DeferredBlock<Block> GLASS_DISPLAY_STAND = registerDisplayStandBlock("glass_display_stand",
            () -> new BlockDisplayStand(BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.GLASS).noOcclusion()));
    public static final DeferredBlock<Block> CLAY_DISPLAY_STAND = registerDisplayStandBlock("clay_display_stand",
            () -> new BlockDisplayStand(stoneProps(1.5F, 6.0F).noOcclusion()));
    public static final DeferredBlock<Block> WOOD_DISPLAY_STAND = registerDisplayStandBlock("wood_display_stand",
            () -> new BlockDisplayStand(BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredBlock<Block> HOLOGRAPHIC_DISPLAY_STAND = registerDisplayBlock("holographic_display_stand",
            () -> new BlockDisplayStand(metalProps(2.0F, 6.0F).lightLevel(s -> 8).noOcclusion()));

    private static BlockBehaviour.Properties stoneProps(float destroyTime, float explosionResistance) {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.STONE)
                .strength(destroyTime, explosionResistance)
                .requiresCorrectToolForDrops()
                .sound(SoundType.STONE);
    }

    private static BlockBehaviour.Properties metalProps(float destroyTime, float explosionResistance) {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(destroyTime, explosionResistance)
                .requiresCorrectToolForDrops()
                .sound(SoundType.METAL);
    }

    private static DeferredBlock<Block> registerBlock(String name, Supplier<Block> supplier) {
        DeferredBlock<Block> block = BLOCKS.register(name, supplier);
        ModItems.ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
        CREATIVE_BLOCKS.add(block);
        return block;
    }

    private static DeferredBlock<Block> registerDisplayBlock(String name, Supplier<Block> supplier) {
        DeferredBlock<Block> block = BLOCKS.register(name, supplier);
        ModItems.ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
        CREATIVE_DISPLAY_BLOCKS.add(block);
        return block;
    }

    private static DeferredBlock<Block> registerDisplayStandBlock(String name, Supplier<Block> supplier) {
        DeferredBlock<Block> block = BLOCKS.register(name, supplier);
        ModItems.ITEMS.register(name, () -> new ItemDisplayStand(block.get(), new Item.Properties()));
        CREATIVE_DISPLAY_BLOCKS.add(block);
        return block;
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
    }
}
