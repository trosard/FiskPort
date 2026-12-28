package com.fiskmods.heroes.common.network;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.ModifierEntry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.List;
import java.util.Set;

public class ModNetworking {
    public static void register(IEventBus modBus) {
        modBus.addListener(ModNetworking::onRegisterPayloads);
    }

    private static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(FiskHeroes.MODID).versioned("3");
        registrar.playToClient(
                SyncHeroDataPayload.TYPE,
                SyncHeroDataPayload.STREAM_CODEC,
                SyncHeroDataPayload::handleClient
        );
        registrar.playToServer(
                AbilityActionPayload.TYPE,
                AbilityActionPayload.STREAM_CODEC,
                AbilityActionPayload::handleServer
        );
        registrar.playToClient(
                PlayHeroSoundPayload.TYPE,
                PlayHeroSoundPayload.STREAM_CODEC,
                PlayHeroSoundPayload::handleClient
        );
        registrar.playToClient(
                PlayHeroAnimationPayload.TYPE,
                PlayHeroAnimationPayload.STREAM_CODEC,
                PlayHeroAnimationPayload::handleClient
        );
        registrar.playToClient(
                SyncFabricatorDataPayload.TYPE,
                SyncFabricatorDataPayload.STREAM_CODEC,
                SyncFabricatorDataPayload::handleClient
        );
        registrar.playToClient(
                OpenSuitDatabaseScreenPayload.TYPE,
                OpenSuitDatabaseScreenPayload.STREAM_CODEC,
                OpenSuitDatabaseScreenPayload::handleClient
        );
        registrar.playToServer(
                UnlockFabricatorNodePayload.TYPE,
                UnlockFabricatorNodePayload.STREAM_CODEC,
                UnlockFabricatorNodePayload::handleServer
        );
        registrar.playToServer(
                SaveSuitDrivePayload.TYPE,
                SaveSuitDrivePayload.STREAM_CODEC,
                SaveSuitDrivePayload::handleServer
        );
        registrar.playToServer(
                SuitDatabaseStatePayload.TYPE,
                SuitDatabaseStatePayload.STREAM_CODEC,
                SuitDatabaseStatePayload::handleServer
        );
        registrar.playToServer(
                DisguisePayload.TYPE,
                DisguisePayload.STREAM_CODEC,
                DisguisePayload::handleServer
        );
    }

    public static void syncFabricatorData(ServerPlayer player) {
        if (player == null) return;
        var data = player.getData(ModAttachments.FABRICATOR_DATA);
        data.ensureAutoUnlocks();
        PacketDistributor.sendToPlayer(player, new SyncFabricatorDataPayload(data.toTag()));
    }

    public static void syncToTracking(Entity entity) {
        if (entity == null || entity.level().isClientSide) return;
        HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
        SyncHeroDataPayload packet = new SyncHeroDataPayload(entity.getId(), data.toTag());
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, packet);
    }

    public static void syncToPlayer(Entity target, ServerPlayer viewer) {
        if (target == null || viewer == null) return;
        HeroEntityData data = target.getData(ModAttachments.HERO_DATA);
        PacketDistributor.sendToPlayer(viewer, new SyncHeroDataPayload(target.getId(), data.toTag()));
    }

    public static void playHeroSound(Entity entity, String soundEventId, boolean isBeam) {
        if (entity == null || entity.level().isClientSide || soundEventId == null || soundEventId.isEmpty()) return;
        // Sync entity hero data FIRST so client-side sound condition/override checks see the new state immediately
        syncToTracking(entity);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, new PlayHeroSoundPayload(entity.getId(), soundEventId, isBeam));
    }

    private static Hero.SoundOverrideProfile getActiveSoundOverride(LivingEntity entity, Hero hero) {
        if (entity == null || hero == null) return null;
        HeroIteration iter = HeroTracker.iter(entity);
        if (iter == null || iter.hero != hero) return null;
        String soundKey = iter.getSoundKey();
        if (soundKey == null || soundKey.isEmpty()) return null;
        return hero.getSoundOverride(soundKey);
    }

    public static boolean dispatchHeroSound(LivingEntity entity, Hero hero, String trigger) {
        if (entity == null || entity.level().isClientSide || hero == null || trigger == null) return false;
        Hero.SoundOverrideProfile override = getActiveSoundOverride(entity, hero);
        if (override != null && override.hasSuitSoundOverride(trigger)) {
            Set<String> overridden = override.getSuitSounds(trigger);
            for (String ev : overridden) {
                playHeroSound(entity, ev, false);
            }
            return true;
        }
        Set<String> events = hero.getSoundEvents(trigger);
        if (events.isEmpty()) return false;
        for (String ev : events) {
            playHeroSound(entity, ev, false);
        }
        return true;
    }

    public static boolean dispatchModifierSound(LivingEntity entity, ModifierEntry entry, String trigger, boolean isBeam) {
        if (entity == null || entity.level().isClientSide || entry == null || trigger == null) return false;
        Hero hero = HeroTracker.get(entity);
        Hero.SoundOverrideProfile override = getActiveSoundOverride(entity, hero);
        if (override != null && entry.getPower() != null
                && override.hasModifierSoundOverride(entry.getPower().getName(), entry.modifier.getName(), entry.id, trigger)) {
            Set<String> overridden = override.getModifierSounds(
                    entry.getPower().getName(),
                    entry.modifier.getName(),
                    entry.id,
                    trigger
            );
            for (String ev : overridden) {
                playHeroSound(entity, ev, isBeam);
            }
            return true;
        }
        List<String> events = entry.getSoundEvents(trigger);
        if (events.isEmpty()) return false;
        for (String ev : events) {
            playHeroSound(entity, ev, isBeam);
        }
        return true;
    }

    public static void playHeroAnimation(Entity entity, String animKey, int maxTicks, String nextAnimKey, int nextMaxTicks) {
        if (entity == null || entity.level().isClientSide || animKey == null || animKey.isEmpty()) return;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, new PlayHeroAnimationPayload(
                entity.getId(), animKey, maxTicks, nextAnimKey != null ? nextAnimKey : "", nextMaxTicks
        ));
    }
}
