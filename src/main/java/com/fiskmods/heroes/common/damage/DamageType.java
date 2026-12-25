package com.fiskmods.heroes.common.damage;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class DamageType {
    private static final Map<String, DamageType> REGISTRY = new ConcurrentHashMap<>();

    public static final DamageType ATLANTEAN_STEEL = register("ATLANTEAN_STEEL", "damage_type.atlantean_steel.name");
    public static final DamageType BLUNT = register("BLUNT", "damage_type.blunt.name");
    public static final DamageType BULLET = register("BULLET", "damage_type.bullet.name");
    public static final DamageType CACTUS = register("CACTUS", "damage_type.cactus.name");
    public static final DamageType COLD = register("COLD", "damage_type.cold.name");
    public static final DamageType COSMIC = register("COSMIC", "damage_type.cosmic.name");
    public static final DamageType ELECTRICITY = register("ELECTRICITY", "damage_type.electricity.name");
    public static final DamageType ENERGY = register("ENERGY", "damage_type.energy.name");
    public static final DamageType ETERNIUM = register("ETERNIUM", "damage_type.eternium.name");
    public static final DamageType EXPLOSION = register("EXPLOSION", "damage_type.explosion.name");
    public static final DamageType FIRE = register("FIRE", "damage_type.fire.name");
    public static final DamageType MAGIC = register("MAGIC", "damage_type.magic.name");
    public static final DamageType SHARP = register("SHARP", "damage_type.sharp.name");
    public static final DamageType SHURIKEN = register("SHURIKEN", "damage_type.shuriken.name");
    public static final DamageType SOUND = register("SOUND", "damage_type.sound.name");
    public static final DamageType THORNS = register("THORNS", "damage_type.thorns.name");

    public final String key;
    public final String unlocalizedName;

    public DamageType(String key, String unlocalizedName) {
        this.key = key.toUpperCase(Locale.ROOT);
        this.unlocalizedName = unlocalizedName;
    }

    public static DamageType register(String key, String unlocalizedName) {
        String normalized = key.toUpperCase(Locale.ROOT);
        DamageType dt = new DamageType(normalized, unlocalizedName);
        REGISTRY.put(normalized, dt);
        return dt;
    }

    public static DamageType get(String key) {
        if (key == null) return null;
        return REGISTRY.get(key.toUpperCase(Locale.ROOT));
    }

    public static Map<String, DamageType> getAll() {
        return Collections.unmodifiableMap(REGISTRY);
    }

    @Override
    public String toString() {
        return key;
    }
}
