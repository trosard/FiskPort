package com.fiskmods.heroes.common.hero;

import java.util.Locale;

public enum ArmorAttribute {
    DAMAGE_REDUCTION("damageReduction", true),
    BASE_SPEED_LEVELS("baseSpeedLevels", true),
    PUNCH_DAMAGE("punchDamage", true),
    WEAPON_DAMAGE("weaponDamage", true),
    IMPACT_DAMAGE("impactDamage", true),
    ARROW_DAMAGE("arrowDamage", true),
    BOW_DRAWBACK("bowDrawback", false),
    REACH_DISTANCE("reachDistance", true),
    BASE_SPEED("baseSpeed", true),
    JUMP_HEIGHT("jumpHeight", true),
    FALL_RESISTANCE("fallResistance", false),
    KNOCKBACK("knockback", true),
    MAX_HEALTH("maxHealth", true),
    SPRINT_SPEED("sprintSpeed", true),
    STEP_HEIGHT("stepHeight", true),
    FISKTAG_HEALTH("fisktag.health", true),
    FISKTAG_ARMOR("fisktag.armor", true);

    public final String unlocalizedName;
    public final boolean isAdditive;

    ArmorAttribute(String name, boolean additive) {
        this.unlocalizedName = "armor." + name;
        this.isAdditive = additive;
    }

    public static ArmorAttribute get(String key) {
        if (key == null) return null;
        try {
            return valueOf(key.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
