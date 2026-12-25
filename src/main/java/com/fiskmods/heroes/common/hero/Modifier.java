package com.fiskmods.heroes.common.hero;

import com.fiskmods.heroes.FiskHeroes;

import java.util.*;

public final class Modifier implements Comparable<Modifier> {
    private static final Map<String, Modifier> REGISTRY = new LinkedHashMap<>();

    public static final Modifier ARCHERY = register("archery");
    public static final Modifier ARROW_CATCHING = register("arrow_catching");
    public static final Modifier BLADE = register("blade");
    public static final Modifier CACTUS_RECRUITMENT = register("cactus_recruitment");
    public static final Modifier CHARGED_BEAM = register("charged_beam");
    public static final Modifier CHARGED_PUNCH = register("charged_punch");
    public static final Modifier CONTROLLED_FLIGHT = register("controlled_flight");
    public static final Modifier COOLDOWN = register("cooldown");
    public static final Modifier CRYO_CHARGE = register("cryo_charge");
    public static final Modifier CRYOBALL = register("cryoball");
    public static final Modifier DAMAGE_BONUS = register("damage_bonus");
    public static final Modifier DAMAGE_IMMUNITY = register("damage_immunity");
    public static final Modifier DAMAGE_RESISTANCE = register("damage_resistance");
    public static final Modifier DAMAGE_WEAKNESS = register("damage_weakness");
    public static final Modifier EARTHQUAKE = register("earthquake");
    public static final Modifier ENERGY_BLAST = register("energy_blast");
    public static final Modifier ENERGY_BOLT = register("energy_bolt");
    public static final Modifier ENERGY_MANIPULATION = register("energy_manipulation");
    public static final Modifier ENERGY_PROJECTION = register("energy_projection");
    public static final Modifier EQUIPMENT = register("equipment");
    public static final Modifier ETERNIUM_WEAKNESS = register("eternium_weakness");
    public static final Modifier FIREBALL = register("fireball");
    public static final Modifier FIRE_IMMUNITY = register("fire_immunity");
    public static final Modifier FIRE_RESISTANCE = register("fire_resistance");
    public static final Modifier FIRE_WEAKNESS = register("fire_weakness");
    public static final Modifier FLAME_BLAST = register("flame_blast");
    public static final Modifier FLIGHT = register("flight");
    public static final Modifier FROST_WALKING = register("frost_walking");
    public static final Modifier GLIDING = register("gliding");
    public static final Modifier GRAVITY_MANIPULATION = register("gravity_manipulation");
    public static final Modifier GROUND_SMASH = register("ground_smash");
    public static final Modifier HEALING_FACTOR = register("healing_factor");
    public static final Modifier HEAT_VISION = register("heat_vision");
    public static final Modifier HOVER = register("hover");
    public static final Modifier ICICLES = register("icicles");
    public static final Modifier INTANGIBILITY = register("intangibility");
    public static final Modifier INVISIBILITY = register("invisibility");
    public static final Modifier LEAPING = register("leaping");
    public static final Modifier LIGHTNING_CAST = register("lightning_cast");
    public static final Modifier METAL_SKIN = register("metal_skin");
    public static final Modifier POTION_IMMUNITY = register("potion_immunity");
    public static final Modifier POTION_RETENTION = register("potion_retention");
    public static final Modifier PROJECTILE_IMMUNITY = register("projectile_immunity");
    public static final Modifier PROPELLED_FLIGHT = register("propelled_flight");
    public static final Modifier REGENERATION = register("regeneration");
    public static final Modifier REPULSOR_BLAST = register("repulsor_blast");
    public static final Modifier SENTRY_MODE = register("sentry_mode");
    public static final Modifier SHADOWDOME = register("shadowdome");
    public static final Modifier SHADOWFORM = register("shadowform");
    public static final Modifier SHAPE_SHIFTING = register("shape_shifting");
    public static final Modifier SHIELD = register("shield");
    public static final Modifier SHIELD_THROWING = register("shield_throwing");
    public static final Modifier SIZE_MANIPULATION = register("size_manipulation");
    public static final Modifier SLOW_MOTION = register("slow_motion");
    public static final Modifier SONIC_WAVES = register("sonic_waves");
    public static final Modifier SPEED_DISINTEGRATION = register("speed_disintegration");
    public static final Modifier SPELLCASTING = register("spellcasting");
    public static final Modifier SPIKE_BURST = register("spike_burst");
    public static final Modifier SUPER_SPEED = register("super_speed");
    public static final Modifier TELEKINESIS = register("telekinesis");
    public static final Modifier TELEPORTATION = register("teleportation");
    public static final Modifier TENTACLES = register("tentacles");
    public static final Modifier THORNS = register("thorns");
    public static final Modifier TRANSFORMATION = register("transformation");
    public static final Modifier WALL_CRAWLING = register("wall_crawling");
    public static final Modifier WATER_BREATHING = register("water_breathing");
    public static final Modifier WEB_SWINGING = register("web_swinging");
    public static final Modifier WEB_ZIP = register("web_zip");

    private final String name;

    private Modifier(String name) {
        this.name = FiskHeroes.namespace(name.toLowerCase(Locale.ROOT));
    }

    public static Modifier register(String name) {
        String key = FiskHeroes.namespace(name.toLowerCase(Locale.ROOT));
        return REGISTRY.computeIfAbsent(key, Modifier::new);
    }

    public static Modifier get(String key) {
        if (key == null) return null;
        return REGISTRY.get(FiskHeroes.namespace(key.toLowerCase(Locale.ROOT)));
    }

    public static Collection<Modifier> getAll() {
        return Collections.unmodifiableCollection(REGISTRY.values());
    }

    public String getName() {
        return name;
    }

    public String getTranslationKey() {
        return "modifier." + name.replace(':', '.') + ".name";
    }

    @Override
    public int compareTo(Modifier o) {
        return this.name.compareTo(o.name);
    }

    @Override
    public String toString() {
        return name;
    }
}
