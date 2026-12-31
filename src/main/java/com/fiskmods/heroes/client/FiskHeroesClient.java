package com.fiskmods.heroes.client;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.gui.DisguiseScreen;
import com.fiskmods.heroes.client.pack.HeroPackResourcePackFinder;
import com.fiskmods.heroes.client.render.*;
import com.fiskmods.heroes.client.render.entity.*;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.render.model.TabulaModelRegistry;
import com.fiskmods.heroes.client.render.tile.BulletItemRenderer;
import com.fiskmods.heroes.client.render.tile.CapsShieldItemRenderer;
import com.fiskmods.heroes.client.render.tile.CompoundBowItemRenderer;
import com.fiskmods.heroes.client.render.tile.DisplayStandBlockEntityRenderer;
import com.fiskmods.heroes.client.render.tile.DisplayStandItemRenderer;
import com.fiskmods.heroes.client.render.tile.Equipment3DItemRenderer;
import com.fiskmods.heroes.client.render.tile.FiskTagWeaponItemRenderer;
import com.fiskmods.heroes.client.render.tile.FiskTileItemRenderer;
import com.fiskmods.heroes.client.render.tile.FlashRingItemRenderer;
import com.fiskmods.heroes.client.render.tile.HeroArmorItemRenderer;
import com.fiskmods.heroes.client.render.tile.MiniSuitItemRenderer;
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
import com.fiskmods.heroes.common.item.ItemMetahumanLog;
import com.fiskmods.heroes.common.item.ItemSuitDrive;
import com.fiskmods.heroes.common.item.ItemVariantSimple;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.item.TrickArrowType;
import com.fiskmods.heroes.common.menu.ModMenus;
import com.fiskmods.heroes.common.network.DisguisePayload;
import com.fiskmods.heroes.common.network.OpenSuitDatabaseScreenPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.alchemy.PotionContents;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.minecraft.client.renderer.entity.ArmorStandRenderer;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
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
    public static final ResourceLocation VARIANT_PROPERTY = FiskHeroes.id("variant");

    public FiskHeroesClient(IEventBus modBus) {
        modBus.addListener(this::onClientSetup);
        modBus.addListener(this::onRegisterKeyMappings);
        modBus.addListener(this::onRegisterGuiLayers);
        modBus.addListener(this::onRegisterMenuScreens);
        modBus.addListener(this::onRegisterEntityRenderers);
        modBus.addListener(this::onAddLayers);
        modBus.addListener(this::onRegisterClientExtensions);
        modBus.addListener(this::onRegisterItemColors);
        modBus.addListener(this::onAddPackFinders);
        modBus.addListener(ModDimensionEffects::register);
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
                return HeroArmorItemRenderer.getInstance();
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

        event.registerItem(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return CompoundBowItemRenderer.INSTANCE;
            }
        }, ModItems.COMPOUND_BOW.get());

        event.registerItem(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return BulletItemRenderer.INSTANCE;
            }
        }, ModItems.BULLET.get());

        event.registerItem(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return FlashRingItemRenderer.INSTANCE;
            }
        }, ModItems.FLASH_RING.get());

        event.registerItem(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return MiniSuitItemRenderer.INSTANCE;
            }
        }, ModItems.MINI_SUIT.get());

        IClientItemExtensions displayExt = new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return DisplayStandItemRenderer.INSTANCE;
            }
        };
        event.registerItem(displayExt,
                ModBlocks.DISPLAY_STAND.get().asItem(),
                ModBlocks.GLASS_DISPLAY_STAND.get().asItem(),
                ModBlocks.CLAY_DISPLAY_STAND.get().asItem(),
                ModBlocks.WOOD_DISPLAY_STAND.get().asItem(),
                ModItems.DISPLAY_CASE.get());

        IClientItemExtensions equip3dExt = new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return Equipment3DItemRenderer.INSTANCE;
            }
        };
        event.registerItem(equip3dExt,
                ModItems.TACHYON_PROTOTYPE.get(),
                ModItems.TACHYON_DEVICE.get(),
                ModItems.COLD_GUN.get(),
                ModItems.HEAT_GUN.get(),
                ModItems.RIP_HUNTERS_GUN.get(),
                ModItems.CHRONOS_RIFLE.get(),
                ModItems.GRAPPLING_GUN.get(),
                ModItems.DESERT_EAGLE.get(),
                ModItems.BERETTA_93R.get(),
                ModItems.KATANA.get(),
                ModItems.CHOKUTO.get(),
                ModItems.SCIMITAR.get(),
                ModItems.TACTICAL_TONFA.get(),
                ModItems.BO_STAFF.get(),
                ModItems.RUPTURES_SCYTHE.get());
    }

    private void onRegisterItemColors(RegisterColorHandlersEvent.Item event) {
        // Always include full 0xFF alpha in MC 1.21.1!
        event.register((stack, tintIndex) -> tintIndex == 0 ? 0xFF610000 : 0xFFFFFFFF, ModItems.VELOCITY_NINE.get());
        event.register((stack, tintIndex) -> {
            if (tintIndex == 0 && TrickArrowType.fromStack(stack) == TrickArrowType.VIAL) {
                PotionContents pc = stack.get(DataComponents.POTION_CONTENTS);
                return 0xFF000000 | (pc != null ? pc.getColor() : 0x385DC6);
            }
            return 0xFFFFFFFF;
        }, ModItems.TRICK_ARROW.get());
    }

    private void onRegisterEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.IRON_MAN_SENTRY.get(), IronManSentryRenderer::new);
        event.registerEntityRenderer(ModEntities.ENERGY_BOLT.get(), EnergyBoltRenderer::new);
        event.registerEntityRenderer(ModEntities.FIRE_BLAST.get(), FireBlastRenderer::new);
        event.registerEntityRenderer(ModEntities.COLD_BALL.get(), ColdBallRenderer::new);
        event.registerEntityRenderer(ModEntities.THROWN_SHIELD.get(), ThrownShieldRenderer::new);
        event.registerEntityRenderer(ModEntities.BULLET.get(), BulletTracerRenderer::new);
        event.registerEntityRenderer(ModEntities.TRICK_ARROW.get(), TrickArrowRenderer::new);
        event.registerEntityRenderer(ModEntities.GRAPPLE_HOOK.get(), GrappleHookRenderer::new);
        event.registerEntityRenderer(ModEntities.GRAPPLING_PAIR.get(), GrapplingPairRenderer::new);
        event.registerEntityRenderer(ModEntities.BATARANG.get(), BatarangRenderer::new);
        event.registerEntityRenderer(ModEntities.THROWING_STAR.get(), ThrowingStarRenderer::new);
        event.registerEntityRenderer(ModEntities.SMOKE_PELLET.get(), SmokePelletRenderer::new);
        event.registerEntityRenderer(ModEntities.FREEZE_GRENADE.get(), FreezeGrenadeRenderer::new);
        event.registerEntityRenderer(ModEntities.GRENADE.get(), GrenadeRenderer::new);
        event.registerEntityRenderer(ModEntities.WEB_PROJECTILE.get(), WebProjectileRenderer::new);
        event.registerEntityRenderer(ModEntities.ICICLE.get(), IcicleRenderer::new);
        event.registerEntityRenderer(ModEntities.CACTUS_SPIKE.get(), CactusSpikeRenderer::new);
        event.registerEntityRenderer(ModEntities.SONIC_WAVE.get(), SonicWaveRenderer::new);
        event.registerEntityRenderer(ModEntities.EARTHQUAKE.get(), NoopRenderer::new);
        event.registerEntityRenderer(ModEntities.SPELL_WHIP.get(), SpellWhipRenderer::new);
        event.registerEntityRenderer(ModEntities.EARTH_CRACK.get(), EarthCrackRenderer::new);
        event.registerEntityRenderer(ModEntities.ILLUSION_DRONE.get(), IllusionDroneRenderer::new);
        event.registerEntityRenderer(ModEntities.WEB_ROPE.get(), NoopRenderer::new);
        event.registerEntityRenderer(ModEntities.TENTACLE.get(), NoopRenderer::new);
        event.registerEntityRenderer(ModEntities.SPELL_DUPLICATE.get(), SpellDuplicateRenderer::new);
        event.registerEntityRenderer(ModEntities.SHADOW_DOME.get(), ShadowDomeRenderer::new);
        event.registerEntityRenderer(ModEntities.GRAVITY_WAVE.get(), GravityWaveRenderer::new);
        event.registerEntityRenderer(ModEntities.CACTUS_MINION.get(), CactusMinionRenderer::new);
        event.registerEntityRenderer(ModEntities.CREETLE.get(), CreetleRenderer::new);
        event.registerEntityRenderer(ModEntities.ROTTEN_TOMATO.get(), ThrownItemRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SUIT_DATABASE.get(), SuitDatabaseBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SUIT_FABRICATOR.get(), SuitFabricatorBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DISPLAY_STAND.get(), DisplayStandBlockEntityRenderer::new);
    }

    private void onAddLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            PlayerRenderer renderer = event.getSkin(skin);
            if (renderer != null) {
                renderer.addLayer(new HeroSuitLayer<>(renderer));
                renderer.addLayer(new WornEquipmentLayer<>(renderer));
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
        event.register(ModMenus.SUIT_AUGMENTOR.get(), SuitAugmentorScreen::new);
        event.register(ModMenus.BULLET_PRESS.get(), BulletPressScreen::new);
        event.register(ModMenus.QUIVER.get(), QuiverScreen::new);
        event.register(ModMenus.AMMO_BAG.get(), AmmoBagScreen::new);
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
            com.fiskmods.heroes.common.network.PlayHeroSoundPayload.CLIENT_HANDLER = p ->
                    com.fiskmods.heroes.client.sound.HeroSoundClientHandler.play(p.entityId(), p.soundEventId(), p.isBeam());
            com.fiskmods.heroes.common.network.PlayHeroAnimationPayload.CLIENT_HANDLER = p ->
                    com.fiskmods.heroes.client.animation.HeroAnimationState.playFromPacket(
                            p.entityId(), p.animKey(), p.maxTicks(), p.nextAnimKey(), p.nextMaxTicks());
            com.fiskmods.heroes.common.animation.FskAnimationRegistry.INSTANCE.setClientCacheClearer(
                    com.fiskmods.heroes.client.animation.FskModelRunner::clearCache);
            ItemMetahumanLog.OPEN_LOG_CLIENT = () -> Minecraft.getInstance().setScreen(new MetahumanLogScreen());
            DisguiseScreen.ON_SUBMIT = name -> PacketDistributor.sendToServer(new DisguisePayload(name == null ? "" : name));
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
            ItemProperties.register(ModItems.SUIT_UPGRADE.get(), VARIANT_PROPERTY,
                    (stack, level, entity, seed) -> (float) ItemVariantSimple.getVariant(stack));
            ItemProperties.register(ModItems.VIBRANIUM_DISC.get(), VARIANT_PROPERTY,
                    (stack, level, entity, seed) -> (float) ItemVariantSimple.getVariant(stack));
            ItemProperties.register(ModItems.SWORD_BLADE.get(), VARIANT_PROPERTY,
                    (stack, level, entity, seed) -> (float) ItemVariantSimple.getVariant(stack));
            ItemProperties.register(ModItems.QUIVER.get(), VARIANT_PROPERTY,
                    (stack, level, entity, seed) -> (float) ItemVariantSimple.getVariant(stack));
            ItemProperties.register(ModItems.TRICK_ARROW.get(), VARIANT_PROPERTY,
                    (stack, level, entity, seed) -> (float) TrickArrowType.fromStack(stack).id);
            ItemProperties.register(ModItems.COMPOUND_BOW.get(), ResourceLocation.withDefaultNamespace("pull"),
                    (stack, level, entity, seed) -> {
                        if (entity == null) return 0.0F;
                        return entity.getUseItem() != stack ? 0.0F
                                : (float) (stack.getUseDuration(entity) - entity.getUseItemRemainingTicks()) / 20.0F;
                    });
            ItemProperties.register(ModItems.COMPOUND_BOW.get(), ResourceLocation.withDefaultNamespace("pulling"),
                    (stack, level, entity, seed) -> entity != null && entity.isUsingItem() && entity.getUseItem() == stack ? 1.0F : 0.0F);
            ItemProperties.register(ModItems.SUIT_DATA_DRIVE.get(), VARIANT_PROPERTY,
                    (stack, level, entity, seed) -> (float) (ItemSuitDrive.getColorIndex(stack)
                            + (ItemSuitDrive.getSuitIds(stack).isEmpty() ? 0 : 16)));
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
