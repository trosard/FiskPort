package com.fiskmods.heroes.common.data;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.pack.accessor.JSDataManager;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class DataVarRegistry {
    public static final Set<String> LEGACY_VIRTUAL_ALIASES = Set.of(
            "fiskheroes:shooting",
            "fiskheroes:shooting_timer",
            "fiskheroes:glide_flying_timer",
            "fiskheroes:ticks_since_gliding",
            "fiskheroes:ticks_gliding"
    );

    public enum VarType {
        BOOLEAN(Boolean.FALSE),
        BYTE((byte) 0),
        SHORT((short) 0),
        INTEGER(0),
        LONG(0L),
        FLOAT(0.0F),
        FLOAT_INTERP(0.0F),
        DOUBLE(0.0),
        DOUBLE_INTERP(0.0),
        STRING(null),
        COMPOUND_TAG(null),
        TAG_LIST(null),
        COORDS(null);

        public final Object defaultVal;

        VarType(Object defaultVal) {
            this.defaultVal = defaultVal;
        }
    }

    public record VarDef(String key, VarType type, Object defaultValue, boolean resetWithoutSuit, boolean resetOnDeath) {
        public VarDef(String key, VarType type, Object defaultValue, boolean resetWithoutSuit) {
            this(key, type, defaultValue, resetWithoutSuit, false);
        }
    }

    private static final Map<String, VarDef> VARS = new ConcurrentHashMap<>();
    private static final Set<String> RESET_WITHOUT_SUIT = ConcurrentHashMap.newKeySet();
    private static final Set<String> RESET_ON_DEATH = ConcurrentHashMap.newKeySet();

    static {
        registerBuiltins();
    }

    private static void registerBuiltins() {
        // Core speedster & movement vars
        reg("speed", VarType.BYTE, (byte) 4, false, true);
        reg("speed_experience_level", VarType.BYTE, (byte) 0, false, false);
        reg("speed_experience_total", VarType.INTEGER, 0, false, false);
        reg("speed_experience_bar", VarType.FLOAT, 0.0F, false, false);
        reg("speed_level_up_cooldown", VarType.INTEGER, 0, false, false);
        reg("treadmill_decreasing", VarType.BOOLEAN, true, false, false);
        reg("speeding", VarType.BOOLEAN, false, false, true);
        reg("slow_motion", VarType.BOOLEAN, false, true, true);
        reg("speed_sprinting", VarType.BOOLEAN, false, true, true);
        reg("moving", VarType.BOOLEAN, false, false, true);

        // Toggle & power state booleans
        reg("intangible", VarType.BOOLEAN, false, true, true);
        reg("invisible", VarType.BOOLEAN, false, true, true);
        reg("hovering", VarType.BOOLEAN, false, true, true);
        reg("shield", VarType.BOOLEAN, false, true, true);
        reg("shield_blocking", VarType.BOOLEAN, false, true, true);
        reg("blade", VarType.BOOLEAN, false, true, true);
        reg("punchmode", VarType.BOOLEAN, false, true, true);
        reg("punch_charged", VarType.BOOLEAN, false, true, true);
        reg("shadowform", VarType.BOOLEAN, false, true, true);
        reg("mask_open", VarType.BOOLEAN, false, true, true);
        reg("suit_open", VarType.BOOLEAN, false, true, true);
        reg("gliding", VarType.BOOLEAN, false, true, true);
        reg("glide_flying", VarType.BOOLEAN, false, true, true);
        reg("web_swinging", VarType.BOOLEAN, false, true, true);
        reg("flying", VarType.BOOLEAN, false, true, true);
        reg("flight_diving", VarType.BOOLEAN, false, true, true);
        reg("jetpacking", VarType.BOOLEAN, false, true, true);
        reg("aiming", VarType.BOOLEAN, false, true, true);
        reg("horizontal_bow", VarType.BOOLEAN, false, true, true);
        reg("lightsout", VarType.BOOLEAN, false, true, true);
        reg("cryo_charging", VarType.BOOLEAN, false, true, true);
        reg("beam_charging", VarType.BOOLEAN, false, true, true);
        reg("energy_charging", VarType.BOOLEAN, false, true, true);
        reg("telekinesis", VarType.BOOLEAN, false, true, true);
        reg("sonic_waves", VarType.BOOLEAN, false, true, true);
        reg("heat_vision", VarType.BOOLEAN, false, true, true);
        reg("energy_projection", VarType.BOOLEAN, false, true, true);
        reg("gravity_manip", VarType.BOOLEAN, false, true, true);
        reg("shape_shifting", VarType.BOOLEAN, false, true, true);
        reg("superhero_landing", VarType.BOOLEAN, false, false, false);
        reg("tachyon_device_on", VarType.BOOLEAN, false, false, false);
        reg("tentacles_retracting", VarType.BOOLEAN, false, true, true);
        reg("tentacle_lift", VarType.BOOLEAN, false, true, true);
        reg("scoping", VarType.BOOLEAN, false, true, true);
        reg("prev_on_ground", VarType.BOOLEAN, false, false, false);
        reg("is_swing_in_progress", VarType.BOOLEAN, false, false, false);
        reg("wall_crawling", VarType.BOOLEAN, false, true, true);
        reg("penetrate_martian_invis", VarType.BOOLEAN, false, false, false);
        reg("spodermen", VarType.BOOLEAN, false, false, false);

        // Numeric / state vars
        reg("size_state", VarType.BYTE, (byte) 0, true, true);
        reg("mask_open_timer", VarType.BYTE, (byte) 0, true, true);
        reg("suit_open_timer", VarType.BYTE, (byte) 0, true, true);
        reg("teleport_delay", VarType.BYTE, (byte) 0, true, true);
        reg("utility_belt_type", VarType.BYTE, (byte) -1, true, true);
        reg("prev_utility_belt_type", VarType.BYTE, (byte) -1, true, true);
        reg("selected_arrow", VarType.BYTE, (byte) 0, false, false);
        reg("flight_animation", VarType.BYTE, (byte) 0, true, true);
        reg("tonfa_state", VarType.BYTE, (byte) 0, false, false);
        reg("aim_sprint_cooldown", VarType.BYTE, (byte) 0, true, true);
        reg("swing_progress_int", VarType.BYTE, (byte) 0, false, false);
        reg("equipped_quiver_slot", VarType.BYTE, (byte) -1, false, false);
        reg("equipped_ammo_bag", VarType.BYTE, (byte) -1, false, false);
        reg("equipped_tachyon_device_slot", VarType.BYTE, (byte) -1, false, false);
        reg("shield_cooldown", VarType.SHORT, (short) 0, false, true);
        reg("flight_roll_dir", VarType.BYTE, (byte) 0, true, true);
        reg("metal_heat_cooldown", VarType.SHORT, (short) 0, false, true);
        reg("time_since_damaged", VarType.SHORT, (short) 32767, true, true);
        reg("ticks_since_swinging", VarType.SHORT, (short) 32767, false, true);
        reg("ticks_since_webshoot", VarType.SHORT, (short) 32767, true, true);
        reg("ticks_since_shield_damaged", VarType.SHORT, (short) 32767, true, true);
        reg("ticks_since_gunshot", VarType.SHORT, (short) 32767, true, true);
        reg("ticks_since_sprinting", VarType.SHORT, (short) 32767, true, true);
        reg("grab_id", VarType.INTEGER, -1, true, true);
        reg("grabbed_by", VarType.INTEGER, -1, true, true);
        reg("lightsout_id", VarType.INTEGER, -1, true, true);
        reg("web_rope_id", VarType.INTEGER, -1, true, true);
        reg("prev_weapon_cooldown", VarType.INTEGER, 0, false, false);

        // Nullable object / collection / coords vars (default null so JS != null works accurately)
        reg("tentacles", VarType.TAG_LIST, null, true, true);
        reg("equipped_quiver", VarType.COMPOUND_TAG, null, false, false);
        reg("teleport_dest", VarType.COORDS, null, true, true);
        reg("qr_origin", VarType.COORDS, new JSDataManager.JSCoords(0, 0, 0, 0), false, false);
        reg("ability_cooldowns", VarType.COMPOUND_TAG, null, false, false);
        reg("current_arrow", VarType.COMPOUND_TAG, null, false, false);
        reg("player_animation", VarType.STRING, null, true, true);

        // Float / interpolated timer vars
        reg("scale", VarType.FLOAT_INTERP, 1.0F, true, true);
        reg("cryo_charge", VarType.FLOAT, 0.0F, true, true);
        reg("spell_fraction", VarType.FLOAT, 0.0F, true, true);
        reg("grab_distance", VarType.FLOAT, 0.0F, true, true);
        reg("gravity_amount", VarType.FLOAT, 0.0F, true, true);
        reg("shield_damage", VarType.FLOAT, 0.0F, false, true);
        reg("flight_roll_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("qr_timer", VarType.FLOAT, 0.0F, false, true);
        reg("shape_shift_timer", VarType.FLOAT, 0.0F, true, true);
        reg("heat_vision_length", VarType.DOUBLE_INTERP, 0.0, true, true);
        reg("aimed_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("aiming_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("beam_charge", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("beam_shooting", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("beam_shooting_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("blade_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("energy_charge", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("energy_projection_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("gliding_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("gun_shooting_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("hat_tip", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("heat_vision_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("horizontal_bow_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("intangibility_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("invisibility_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("jetpacking_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("lightsout_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("mask_open_timer2", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("metal_heat", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("punchmode_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("punch_charge", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("recoil", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("reload_timer", VarType.FLOAT_INTERP, 0.0F, false, true);
        reg("scope_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("shadowform_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("shield_blocking_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("shield_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("spellcast_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("swing_progress", VarType.FLOAT_INTERP, 0.0F, false, false);
        reg("tachyon_charge", VarType.FLOAT_INTERP, 0.0F, false, false);
        reg("teleport_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("tentacle_extend_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("treadmill_limb_factor", VarType.FLOAT_INTERP, 0.0F, false, false);
        reg("treadmill_limb_progress", VarType.FLOAT_INTERP, 0.0F, false, false);
        reg("vel9_convert", VarType.FLOAT_INTERP, 0.0F, false, false);
        reg("weapon_animation_spin_timer", VarType.FLOAT_INTERP, 0.0F, false, true);
        reg("weapon_animation_timer", VarType.FLOAT_INTERP, 0.0F, false, true);
        reg("web_aim_left_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("web_aim_right_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("web_rappel_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("web_swinging_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("wing_animation_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("flight_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("flight_boost_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("barrel_roll_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("levitate_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("wall_crawling_timer", VarType.FLOAT_INTERP, 0.0F, true, true);
        reg("speed_sprinting_timer", VarType.FLOAT_INTERP, 0.0F, true, true);

        // String vars
        reg("disguise", VarType.STRING, null, true, true);
        reg("shape_shifting_from", VarType.STRING, null, true, true);
        reg("shape_shifting_to", VarType.STRING, null, true, true);
    }

    private static void reg(String path, VarType type, Object defaultVal, boolean resetWithoutSuit) {
        reg(path, type, defaultVal, resetWithoutSuit, false);
    }

    private static void reg(String path, VarType type, Object defaultVal, boolean resetWithoutSuit, boolean resetOnDeath) {
        String key = FiskHeroes.namespace(path.toLowerCase(Locale.ROOT));
        VARS.put(key, new VarDef(key, type, defaultVal, resetWithoutSuit, resetOnDeath));
        if (resetWithoutSuit) {
            RESET_WITHOUT_SUIT.add(key);
        }
        if (resetOnDeath) {
            RESET_ON_DEATH.add(key);
        }
    }

    public static void registerDynamic(String domain, String name, String typeName, boolean resetWithoutSuit) {
        registerDynamic(domain, name, typeName, resetWithoutSuit, false, null);
    }

    public static void registerDynamic(String domain, String name, String typeName, boolean resetWithoutSuit, boolean resetOnDeath, Object customDefault) {
        VarType type = parseType(typeName);
        String key = domain.toLowerCase(Locale.ROOT) + ":dyn/" + name.toLowerCase(Locale.ROOT);
        Object resolvedDefault = resolveCustomDefault(type, customDefault);
        VARS.put(key, new VarDef(key, type, resolvedDefault, resetWithoutSuit, resetOnDeath));
        if (resetWithoutSuit) {
            RESET_WITHOUT_SUIT.add(key);
        } else {
            RESET_WITHOUT_SUIT.remove(key);
        }
        if (resetOnDeath) {
            RESET_ON_DEATH.add(key);
        } else {
            RESET_ON_DEATH.remove(key);
        }
    }

    private static Object resolveCustomDefault(VarType type, Object customDefault) {
        if (customDefault == null) return type.defaultVal;
        try {
            return switch (type) {
                case BOOLEAN -> customDefault instanceof Boolean b ? b
                        : (customDefault instanceof Number n ? n.intValue() != 0 : Boolean.parseBoolean(String.valueOf(customDefault)));
                case BYTE -> customDefault instanceof Number n ? n.byteValue() : Byte.parseByte(String.valueOf(customDefault).trim());
                case SHORT -> customDefault instanceof Number n ? n.shortValue() : Short.parseShort(String.valueOf(customDefault).trim());
                case INTEGER -> customDefault instanceof Number n ? n.intValue() : Integer.parseInt(String.valueOf(customDefault).trim());
                case LONG -> customDefault instanceof Number n ? n.longValue() : Long.parseLong(String.valueOf(customDefault).trim());
                case FLOAT, FLOAT_INTERP -> customDefault instanceof Number n ? n.floatValue() : Float.parseFloat(String.valueOf(customDefault).trim());
                case DOUBLE, DOUBLE_INTERP -> customDefault instanceof Number n ? n.doubleValue() : Double.parseDouble(String.valueOf(customDefault).trim());
                case STRING -> String.valueOf(customDefault);
                case COMPOUND_TAG, TAG_LIST, COORDS -> type.defaultVal;
            };
        } catch (NumberFormatException ignored) {
            return type.defaultVal;
        }
    }

    public static VarType parseType(String typeName) {
        if (typeName == null) return VarType.FLOAT;
        return switch (typeName.toUpperCase(Locale.ROOT)) {
            case "BOOLEAN" -> VarType.BOOLEAN;
            case "BYTE" -> VarType.BYTE;
            case "SHORT" -> VarType.SHORT;
            case "INTEGER", "INT" -> VarType.INTEGER;
            case "LONG" -> VarType.LONG;
            case "FLOAT" -> VarType.FLOAT;
            case "FLOAT_INTERP" -> VarType.FLOAT_INTERP;
            case "DOUBLE" -> VarType.DOUBLE;
            case "DOUBLE_INTERP" -> VarType.DOUBLE_INTERP;
            case "STRING" -> VarType.STRING;
            case "COMPOUND_TAG", "NBTTAGCOMPOUND", "COMPOUND" -> VarType.COMPOUND_TAG;
            case "TAG_LIST", "NBTTAGLIST", "LIST" -> VarType.TAG_LIST;
            case "COORDS", "BLOCK_POS", "VEC3" -> VarType.COORDS;
            default -> VarType.FLOAT;
        };
    }

    public static String stripPrevPrefix(String normalizedKey) {
        if (normalizedKey == null || VARS.containsKey(normalizedKey)) return null;
        int colon = normalizedKey.indexOf(':');
        if (colon < 0) return null;
        String ns = normalizedKey.substring(0, colon);
        String path = normalizedKey.substring(colon + 1);
        String candidate = null;
        if (path.startsWith("dyn/prev_")) {
            candidate = ns + ":dyn/" + path.substring("dyn/prev_".length());
        } else if (path.startsWith("prev_")) {
            candidate = ns + ":" + path.substring("prev_".length());
        }
        if (candidate != null) {
            VarDef base = VARS.get(candidate);
            if (base != null && (base.type() == VarType.FLOAT_INTERP || base.type() == VarType.DOUBLE_INTERP)) {
                return candidate;
            }
        }
        return null;
    }

    public static boolean isLegacyAlias(String normalizedKey) {
        return normalizedKey != null && LEGACY_VIRTUAL_ALIASES.contains(normalizedKey);
    }

    public static boolean isRegisteredKey(String key) {
        if (key == null) return false;
        String norm = FiskHeroes.namespace(key.toLowerCase(Locale.ROOT));
        return VARS.containsKey(norm) || isLegacyAlias(norm) || stripPrevPrefix(norm) != null;
    }

    public static Object getDefaultValue(String key) {
        if (key == null) return 0.0F;
        String norm = FiskHeroes.namespace(key.toLowerCase(Locale.ROOT));
        VarDef def = VARS.get(norm);
        if (def != null) {
            return def.defaultValue();
        }
        switch (norm) {
            case "fiskheroes:shooting" -> { return Boolean.FALSE; }
            case "fiskheroes:shooting_timer" -> { return 0; }
            case "fiskheroes:glide_flying_timer" -> { return 0.0F; }
            case "fiskheroes:ticks_since_gliding" -> { return (short) 32767; }
            case "fiskheroes:ticks_gliding" -> { return 0; }
        }
        String baseKey = stripPrevPrefix(norm);
        if (baseKey != null) {
            VarDef base = VARS.get(baseKey);
            return base != null ? base.defaultValue() : 0.0F;
        }
        return 0.0F;
    }

    public static boolean isDoubleInterpKey(String key) {
        if (key == null) return false;
        String norm = FiskHeroes.namespace(key.toLowerCase(Locale.ROOT));
        VarDef def = VARS.get(norm);
        if (def != null) {
            return def.type() == VarType.DOUBLE_INTERP;
        }
        String baseKey = stripPrevPrefix(norm);
        if (baseKey != null) {
            VarDef base = VARS.get(baseKey);
            return base != null && base.type() == VarType.DOUBLE_INTERP;
        }
        return false;
    }

    public static boolean isBooleanKey(String key) {
        VarDef def = VARS.get(FiskHeroes.namespace(key.toLowerCase(Locale.ROOT)));
        return def != null && def.type() == VarType.BOOLEAN;
    }

    public static Set<String> getResetWithoutSuitKeys() {
        return Collections.unmodifiableSet(RESET_WITHOUT_SUIT);
    }

    public static Set<String> getResetOnDeathKeys() {
        return Collections.unmodifiableSet(RESET_ON_DEATH);
    }

    public static Object coerceValue(String key, Object value) {
        if (value == null) return null;
        VarDef def = VARS.get(FiskHeroes.namespace(key.toLowerCase(Locale.ROOT)));
        if (def == null) {
            if (value instanceof Number n) return n.floatValue();
            return value;
        }
        return switch (def.type()) {
            case BOOLEAN -> value instanceof Boolean b ? b : (value instanceof Number n && n.intValue() != 0);
            case BYTE -> value instanceof Number n ? n.byteValue() : (byte) 0;
            case SHORT -> value instanceof Number n ? n.shortValue() : (short) 0;
            case INTEGER -> value instanceof Number n ? n.intValue() : 0;
            case LONG -> value instanceof Number n ? n.longValue() : 0L;
            case FLOAT, FLOAT_INTERP -> value instanceof Number n ? n.floatValue() : 0.0F;
            case DOUBLE, DOUBLE_INTERP -> value instanceof Number n ? n.doubleValue() : 0.0;
            case STRING -> String.valueOf(value);
            case COMPOUND_TAG, TAG_LIST, COORDS -> value;
        };
    }
}
