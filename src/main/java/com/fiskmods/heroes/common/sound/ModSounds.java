package com.fiskmods.heroes.common.sound;

import com.fiskmods.heroes.FiskHeroes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, FiskHeroes.MODID);

    private static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> BY_NAME = new HashMap<>();

    public static final DeferredHolder<SoundEvent, SoundEvent> BLOCK_BULLETPRESS_PRESS = register("block.bulletpress.press");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOCK_NEXUSSOIL_IGNITE = register("block.nexussoil.ignite");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOCK_PIZZA_DIG = register("block.pizza.dig");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOCK_PIZZA_STEP = register("block.pizza.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOCK_PIZZABOX_CLOSE = register("block.pizzabox.close");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOCK_PIZZABOX_OPEN = register("block.pizzabox.open");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOCK_SUITAUGMENTOR_INVEST = register("block.suitaugmentor.invest");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOCK_SUITAUGMENTOR_UNLOCK = register("block.suitaugmentor.unlock");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOCK_SUITAUGMENTOR_WHOOSH = register("block.suitaugmentor.whoosh");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOCK_SUITDATABASE_UNLOCK = register("block.suitdatabase.unlock");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLOCK_SUITFABRICATOR_PRINT = register("block.suitfabricator.print");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENTITY_FIREBALL_EXPLODE = register("entity.fireball.explode");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENTITY_FREEZEGRENADE_FREEZE = register("entity.freezegrenade.freeze");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENTITY_ICICLE_IMPACT = register("entity.icicle.impact");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENTITY_SMOKEBOMB_FIZZ = register("entity.smokebomb.fizz");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENTITY_WEBROPE_CUT = register("entity.webrope.cut");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENTITY_WEB_BOUNCE = register("entity.web.bounce");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_BATTERY_ABSORB = register("item.battery.absorb");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_BATTERY_ATTACH = register("item.battery.attach");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_BATTERY_DETACH = register("item.battery.detach");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_BATTERY_ON = register("item.battery.on");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_BOW_SHOOT = register("item.bow.shoot");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_CHRONOSRIFLE_SHOOT = register("item.chronosrifle.shoot");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_RIPSGUN_SHOOT = register("item.ripsgun.shoot");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_SHIELD_HIT = register("item.shield.hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_SHIELD_THROW = register("item.shield.throw");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_COLDGUN_AIM = register("item.coldgun.aim");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_COLDGUN_GRENADE = register("item.coldgun.grenade");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_COLDGUN_BEAM_START = register("item.coldgun.beam.start");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_COLDGUN_BEAM_LOOP = register("item.coldgun.beam.loop");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_COLDGUN_BEAM_STOP = register("item.coldgun.beam.stop");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_GUN_CLICK = register("item.gun.click");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_GUN_RELOAD = register("item.gun.reload");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_GUN_BERETTA_SHOOT = register("item.gun.beretta.shoot");
    public static final DeferredHolder<SoundEvent, SoundEvent> ITEM_GUN_DEAGLE_SHOOT = register("item.gun.deagle.shoot");
    public static final DeferredHolder<SoundEvent, SoundEvent> SUIT_BULLET_DEFLECT = register("suit.bullet.deflect");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_FLIGHT_START = register("ability.flight.start");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_FLIGHT_BOOST = register("ability.flight.boost");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_BEAM_CHARGE = register("ability.beam.charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_BEAM_FIRE = register("ability.beam.fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_BEAM_LOOP = register("ability.beam.loop");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_HEAT_VISION = register("ability.heat_vision");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_REPULSOR = register("ability.repulsor");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_SPEED_START = register("ability.speed.start");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_SPEED_STOP = register("ability.speed.stop");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_TRANSFORM_ON = register("ability.transform.on");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_TRANSFORM_OFF = register("ability.transform.off");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_SHIELD_TOGGLE = register("ability.shield.toggle");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_BLADE_TOGGLE = register("ability.blade.toggle");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_WEB_SHOOT = register("ability.web.shoot");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_WEB_RELEASE = register("ability.web.release");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_SIZE_CHANGE = register("ability.size.change");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_PHASE_TOGGLE = register("ability.phase.toggle");
    public static final DeferredHolder<SoundEvent, SoundEvent> ABILITY_SONIC_WAVE = register("ability.sonic_wave");

    private static DeferredHolder<SoundEvent, SoundEvent> register(String path) {
        String key = path.toLowerCase(Locale.ROOT);
        ResourceLocation id = FiskHeroes.id(key);
        DeferredHolder<SoundEvent, SoundEvent> holder = SOUND_EVENTS.register(key, () -> SoundEvent.createVariableRangeEvent(id));
        BY_NAME.put(id.toString(), holder);
        return holder;
    }

    private static final Map<String, String> LEGACY_SOUND_ALIASES = Map.ofEntries(
            // 1.7.10 Vanilla Minecraft sound names -> 1.21.1 equivalents
            Map.entry("minecraft:random.orb", "minecraft:entity.experience_orb.pickup"),
            Map.entry("minecraft:random.fizz", "minecraft:block.fire.extinguish"),
            Map.entry("minecraft:random.explode", "minecraft:entity.generic.explode"),
            Map.entry("minecraft:random.pop", "minecraft:entity.item.pickup"),
            Map.entry("minecraft:random.anvil_land", "minecraft:block.anvil.land"),
            Map.entry("minecraft:random.anvil_use", "minecraft:block.anvil.use"),
            Map.entry("minecraft:random.anvil_break", "minecraft:block.anvil.destroy"),
            Map.entry("minecraft:random.bow", "minecraft:entity.arrow.shoot"),
            Map.entry("minecraft:random.bowhit", "minecraft:entity.arrow.hit"),
            Map.entry("minecraft:random.click", "minecraft:ui.button.click"),
            Map.entry("minecraft:random.break", "minecraft:entity.item.break"),
            Map.entry("minecraft:random.burp", "minecraft:entity.player.burp"),
            Map.entry("minecraft:random.drink", "minecraft:entity.generic.drink"),
            Map.entry("minecraft:random.eat", "minecraft:entity.generic.eat"),
            Map.entry("minecraft:random.glass", "minecraft:block.glass.break"),
            Map.entry("minecraft:random.levelup", "minecraft:entity.player.levelup"),
            Map.entry("minecraft:random.splash", "minecraft:entity.generic.splash"),
            Map.entry("minecraft:random.successful_hit", "minecraft:entity.arrow.hit_player"),
            Map.entry("minecraft:creeper.primed", "minecraft:entity.creeper.primed"),
            Map.entry("minecraft:mob.endermen.portal", "minecraft:entity.enderman.teleport"),
            Map.entry("minecraft:mob.endermen.stare", "minecraft:entity.enderman.stare"),
            Map.entry("minecraft:mob.endermen.scream", "minecraft:entity.enderman.scream"),
            Map.entry("minecraft:mob.blaze.shoot", "minecraft:entity.blaze.shoot"),
            Map.entry("minecraft:mob.ghast.fireball", "minecraft:entity.ghast.shoot"),
            Map.entry("minecraft:mob.wither.shoot", "minecraft:entity.wither.shoot"),
            Map.entry("minecraft:mob.wither.spawn", "minecraft:entity.wither.spawn"),
            Map.entry("minecraft:mob.enderdragon.growl", "minecraft:entity.ender_dragon.growl"),
            Map.entry("minecraft:mob.irongolem.hit", "minecraft:entity.iron_golem.hurt"),
            Map.entry("minecraft:mob.irongolem.throw", "minecraft:entity.iron_golem.attack"),
            Map.entry("minecraft:ambient.weather.thunder", "minecraft:entity.lightning_bolt.thunder"),
            Map.entry("minecraft:fire.fire", "minecraft:block.fire.ambient"),
            Map.entry("minecraft:fire.ignite", "minecraft:item.flintandsteel.use"),
            Map.entry("minecraft:liquid.lava", "minecraft:block.lava.ambient"),
            Map.entry("minecraft:liquid.lavapop", "minecraft:block.lava.pop"),
            Map.entry("minecraft:liquid.water", "minecraft:block.water.ambient"),
            Map.entry("minecraft:portal.portal", "minecraft:block.portal.ambient"),
            Map.entry("minecraft:portal.travel", "minecraft:block.portal.travel"),
            Map.entry("minecraft:portal.trigger", "minecraft:block.portal.trigger"),
            Map.entry("minecraft:fireworks.launch", "minecraft:entity.firework_rocket.launch"),
            Map.entry("minecraft:fireworks.blast", "minecraft:entity.firework_rocket.blast"),
            Map.entry("minecraft:fireworks.largeblast", "minecraft:entity.firework_rocket.large_blast"),
            Map.entry("minecraft:note.pling", "minecraft:block.note_block.pling"),
            Map.entry("minecraft:note.harp", "minecraft:block.note_block.harp"),
            Map.entry("minecraft:note.bass", "minecraft:block.note_block.bass"),
            // Known HeroPack legacy sound aliases
            Map.entry("fiskheroes:modifier.flight.impact.mob", "fiskheroes:modifier.flight.impact.entity"),
            Map.entry("tgheroes:suit.giant_land", "tgheroes:giant_land")
    );

    public static String resolveSoundId(String soundId) {
        if (soundId == null || soundId.isBlank()) {
            return "fiskheroes:none";
        }
        String lower = soundId.trim().toLowerCase(Locale.ROOT);
        if (!lower.contains(":")) {
            String mcAlias = LEGACY_SOUND_ALIASES.get("minecraft:" + lower);
            if (mcAlias != null) {
                return mcAlias;
            }
            lower = FiskHeroes.namespace(lower);
        }
        return LEGACY_SOUND_ALIASES.getOrDefault(lower, lower);
    }

    public static SoundEvent getOrCreateVariable(String soundId) {
        String resolved = resolveSoundId(soundId);
        DeferredHolder<SoundEvent, SoundEvent> holder = BY_NAME.get(resolved);
        if (holder != null && holder.isBound()) {
            return holder.get();
        }
        ResourceLocation rl = ResourceLocation.tryParse(resolved);
        if (rl == null) {
            rl = FiskHeroes.id("none");
        }
        return SoundEvent.createVariableRangeEvent(rl);
    }

    public static void register(IEventBus modBus) {
        SOUND_EVENTS.register(modBus);
    }
}
