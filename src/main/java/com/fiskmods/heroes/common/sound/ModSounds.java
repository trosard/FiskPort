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

    public static SoundEvent getOrCreateVariable(String soundId) {
        String namespaced = FiskHeroes.namespace(soundId).toLowerCase(Locale.ROOT);
        DeferredHolder<SoundEvent, SoundEvent> holder = BY_NAME.get(namespaced);
        if (holder != null && holder.isBound()) {
            return holder.get();
        }
        return SoundEvent.createVariableRangeEvent(ResourceLocation.parse(namespaced));
    }

    public static void register(IEventBus modBus) {
        SOUND_EVENTS.register(modBus);
    }
}
