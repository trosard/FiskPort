package com.fiskmods.heroes.client;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.pack.HeroPackResourcePackFinder;
import com.fiskmods.heroes.client.render.*;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.render.model.TabulaModelRegistry;
import com.fiskmods.heroes.client.render.tile.CapsShieldItemRenderer;
import com.fiskmods.heroes.client.render.tile.FiskTagWeaponItemRenderer;
import com.fiskmods.heroes.client.render.tile.FiskTileItemRenderer;
import com.fiskmods.heroes.client.render.tile.HeroArmorItemRenderer;
import com.fiskmods.heroes.client.render.tile.SuitDatabaseBlockEntityRenderer;
import com.fiskmods.heroes.client.render.tile.SuitFabricatorBlockEntityRenderer;
import com.fiskmods.heroes.client.render.trail.SpeedsterTrailManager;
import com.fiskmods.heroes.client.render.trail.TrailRegistry;
import com.fiskmods.heroes.client.render.weapon.FiskTagWeaponRendererRegistry;
import com.fiskmods.heroes.client.screen.*;
import com.fiskmods.heroes.client.screen.nodes.HeroTreeScreen;
import com.fiskmods.heroes.client.screen.nodes.SuitDownloadScreen;
import com.fiskmods.heroes.client.sound.HeroSoundRegistry;
import com.fiskmods.heroes.client.sound.SlowMotionAudioHandler;
import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.blockentity.ModBlockEntities;
import com.fiskmods.heroes.common.entity.ModEntities;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.menu.ModMenus;
import com.fiskmods.heroes.common.network.OpenSuitDatabaseScreenPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.minecraft.client.renderer.entity.ArmorStandRenderer;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.entity.EntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddPackFindersEvent;

@Mod(value = FiskHeroes.MODID, dist = Dist.CLIENT)
public class FiskHeroesClient {
    public static final ResourceLocation HERO_ICON_PROPERTY = FiskHeroes.id("hero_icon");

    public FiskHeroesClient(IEventBus modBus) {
        modBus.addListener(this::onClientSetup);
        modBus.addListener(this::onRegisterKeyMappings);
        modBus.addListener(this::onRegisterGuiLayers);
        modBus.addListener(this::onRegisterMenuScreens);
        modBus.addListener(this::onRegisterEntityRenderers);
        modBus.addListener(this::onAddLayers);
        modBus.addListener(this::onRegisterClientExtensions);
        modBus.addListener(this::onAddPackFinders);
        NeoForge.EVENT_BUS.register(new ClientInputHandler());
        NeoForge.EVENT_BUS.register(new HeroFirstPersonHandRenderer());
        NeoForge.EVENT_BUS.register(new HeroWorldEffectsRenderer());
        NeoForge.EVENT_BUS.register(new SpeedsterTrailManager());
        NeoForge.EVENT_BUS.register(new SlowMotionAudioHandler());
    }

    private void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() == PackType.CLIENT_RESOURCES) {
            event.addRepositorySource(new HeroPackResourcePackFinder());
        }
    }

    private void onRegisterClientExtensions(RegisterClientExtensionsEvent event) {
        IClientItemExtensions fabricatorExt = new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return FiskTileItemRenderer.INSTANCE;
            }
        };
        event.registerItem(fabricatorExt,
                ModBlocks.SUIT_FABRICATOR.get().asItem(),
                ModBlocks.COSMIC_SUIT_FABRICATOR.get().asItem());

        IClientItemExtensions heroArmorExt = new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return HeroArmorItemRenderer.INSTANCE;
            }
        };
        event.registerItem(heroArmorExt,
                ModItems.SUPERHERO_HELMET.get(),
                ModItems.SUPERHERO_CHESTPLATE.get(),
                ModItems.SUPERHERO_LEGGINGS.get(),
                ModItems.SUPERHERO_BOOTS.get());

        IClientItemExtensions fiskTagExt = new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return FiskTagWeaponItemRenderer.INSTANCE;
            }
        };
        event.registerItem(fiskTagExt, ModItems.FISKTAG_WEAPON.get());

        IClientItemExtensions shieldExt = new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return CapsShieldItemRenderer.INSTANCE;
            }
        };
        event.registerItem(shieldExt, ModItems.CAPTAIN_AMERICAS_SHIELD.get());
    }

    private void onRegisterEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.IRON_MAN_SENTRY.get(), IronManSentryRenderer::new);
        event.registerEntityRenderer(ModEntities.ENERGY_BOLT.get(), EnergyBoltRenderer::new);
        event.registerEntityRenderer(ModEntities.FIRE_BLAST.get(), ctx -> new SimpleOrbProjectileRenderer<>(ctx, 0xFF6611, 0.22F, false));
        event.registerEntityRenderer(ModEntities.COLD_BALL.get(), ctx -> new SimpleOrbProjectileRenderer<>(ctx, 0x66EEFF, 0.20F, false));
        event.registerEntityRenderer(ModEntities.THROWN_SHIELD.get(), ThrownShieldRenderer::new);
        event.registerEntityRenderer(ModEntities.BULLET.get(), ctx -> new SimpleOrbProjectileRenderer<>(ctx, 0xFFEE66, 0.08F, false));
        event.registerEntityRenderer(ModEntities.TRICK_ARROW.get(), TrickArrowRenderer::new);
        event.registerEntityRenderer(ModEntities.GRAPPLE_HOOK.get(), ctx -> new SimpleOrbProjectileRenderer<>(ctx, 0xCCDDEE, 0.12F, true));
        event.registerEntityRenderer(ModEntities.WEB_ROPE.get(), NoopRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SUIT_DATABASE.get(), SuitDatabaseBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SUIT_FABRICATOR.get(), SuitFabricatorBlockEntityRenderer::new);
    }

    private void onAddLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            PlayerRenderer renderer = event.getSkin(skin);
            if (renderer != null) {
                renderer.addLayer(new HeroSuitLayer<>(renderer));
            }
        }
        if (event.getRenderer(EntityType.ARMOR_STAND) instanceof ArmorStandRenderer standRenderer) {
            standRenderer.addLayer(new HeroSuitLayer<>(standRenderer));
        }
    }

    private void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.ALLOY_SMELTERY.get(), AlloySmelteryScreen::new);
        event.register(ModMenus.SUIT_FABRICATOR.get(), SuitFabricatorScreen::new);
        event.register(ModMenus.SUIT_DATABASE.get(), SuitDatabaseScreen::new);
        event.register(ModMenus.SUIT_ITERATOR.get(), SuitIteratorScreen::new);
        event.register(ModMenus.DISPLAY_STAND.get(), DisplayStandScreen::new);
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            OpenSuitDatabaseScreenPayload.CLIENT_HANDLER = (payload, ctx) -> {
                if (payload.downloadMode()) {
                    Minecraft.getInstance().setScreen(new SuitDownloadScreen(payload.pos(), payload.mainHand()));
                } else {
                    Minecraft.getInstance().setScreen(new HeroTreeScreen(payload.pos()));
                }
            };
            HeroRendererRegistry.INSTANCE.loadAll();
            TabulaModelRegistry.INSTANCE.loadAll();
            FiskTagWeaponRendererRegistry.INSTANCE.loadAll();
            TrailRegistry.INSTANCE.loadAll();
            HeroSoundRegistry.INSTANCE.loadAll();
            for (int slot = 0; slot < 4; slot++) {
                final int armorSlot = slot;
                ItemProperties.register(ModItems.getHeroArmor(slot), HERO_ICON_PROPERTY, (stack, level, entity, seed) -> {
                    HeroIteration iter = ItemHeroArmor.get(stack);
                    if (iter == null) return 0.0F;
                    if (!iter.isDefault()) {
                        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
                        if (HeroRendererSpec.resolveItemIcon(iter, spec, armorSlot) != null) {
                            return (float) HeroRegistry.EXTERNAL_ICON_INDEX;
                        }
                    }
                    return (float) HeroRegistry.INSTANCE.getIconIndex(iter.hero);
                });
            }
        });
    }

    private void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(SHKeyBinds.MASK);
        event.register(SHKeyBinds.WEAPON);
        event.register(SHKeyBinds.ABILITY_1);
        event.register(SHKeyBinds.ABILITY_2);
        event.register(SHKeyBinds.ABILITY_3);
        event.register(SHKeyBinds.ABILITY_4);
        event.register(SHKeyBinds.ABILITY_5);
    }

    private void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(FiskHeroes.id("hero_hud"), new HeroHudOverlay());
    }
}
