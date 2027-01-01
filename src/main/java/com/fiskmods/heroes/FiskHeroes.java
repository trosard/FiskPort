package com.fiskmods.heroes;

import com.fiskmods.heroes.common.animation.FskAnimationRegistry;
import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.blockentity.ModBlockEntities;
import com.fiskmods.heroes.common.command.ModCommands;
import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.entity.ModEntities;
import com.fiskmods.heroes.common.event.HeroEventHandler;
import com.fiskmods.heroes.common.fabricator.FabricatorCriteriaTracker;
import com.fiskmods.heroes.common.item.ModArmorMaterials;
import com.fiskmods.heroes.common.item.ModCreativeTabs;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.menu.ModMenus;
import com.fiskmods.heroes.common.network.ModNetworking;
import com.fiskmods.heroes.common.recipe.ModRecipes;
import com.fiskmods.heroes.common.sound.ModSounds;
import com.fiskmods.heroes.pack.HeroPackEngine;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

@Mod(FiskHeroes.MODID)
public class FiskHeroes {
    public static final String MODID = "fiskheroes";
    public static final String NAME = "Fisk's Superheroes";
    public static final String VERSION = "2.4.0-r50";
    public static final Logger LOGGER = LoggerFactory.getLogger(NAME);

    public FiskHeroes(IEventBus modEventBus, ModContainer modContainer) {
        LOGGER.info("Initializing {} {} on NeoForge 1.21.1", NAME, VERSION);

        ModDataComponents.register(modEventBus);
        ModAttachments.register(modEventBus);
        ModSounds.register(modEventBus);
        ModArmorMaterials.register(modEventBus);
        ModBlocks.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        ModItems.register(modEventBus);
        ModEntities.register(modEventBus);
        ModMenus.register(modEventBus);
        ModRecipes.register(modEventBus);
        ModCreativeTabs.register(modEventBus);
        ModNetworking.register(modEventBus);

        modEventBus.addListener(this::onCommonSetup);

        NeoForge.EVENT_BUS.register(new HeroEventHandler());
        NeoForge.EVENT_BUS.register(new FabricatorCriteriaTracker());
        NeoForge.EVENT_BUS.register(new ModCommands());
    }

    private void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            Path externalPacks = FMLPaths.GAMEDIR.get().resolve("fiskheroes");
            HeroPackEngine.INSTANCE.reloadAll(externalPacks);
            FskAnimationRegistry.INSTANCE.loadAll();
        });
    }

    public static ResourceLocation id(String path) {
        if (path != null && path.indexOf(':') >= 0) {
            return ResourceLocation.parse(path);
        }
        return ResourceLocation.fromNamespaceAndPath(MODID, path == null ? "" : path);
    }

    public static String namespace(String key) {
        return key != null && key.indexOf(':') == -1 ? MODID + ":" + key : key;
    }
}
