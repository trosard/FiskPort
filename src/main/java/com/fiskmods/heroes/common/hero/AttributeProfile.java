package com.fiskmods.heroes.common.hero;

import java.util.*;

public class AttributeProfile {
    public static final AttributeProfile EMPTY = new AttributeProfile();

    public record Entry(ArmorAttribute attribute, double value, int operator) {}

    private final List<Entry> entries = new ArrayList<>();
    private boolean inheritDefaults;
    private boolean augmentable = true;

    public void addAttribute(String key, double value, int operator) {
        ArmorAttribute attr = ArmorAttribute.get(key);
        if (attr != null && attr != ArmorAttribute.DAMAGE_REDUCTION) {
            if (operator < 0 || operator > 2) {
                throw new IllegalArgumentException("Operator must be 0, 1, or 2: " + operator);
            }
            entries.add(new Entry(attr, value, operator));
        }
    }

    public void inheritDefaults() {
        this.inheritDefaults = true;
    }

    public void revokeAugments() {
        this.augmentable = false;
    }

    public boolean isAugmentable() {
        return augmentable;
    }

    public void postInit(AttributeProfile defaults) {
        if (inheritDefaults && defaults != null) {
            Set<ArmorAttribute> overridden = EnumSet.noneOf(ArmorAttribute.class);
            for (Entry e : entries) {
                overridden.add(e.attribute());
            }
            for (Entry def : defaults.entries) {
                if (!overridden.contains(def.attribute())) {
                    entries.add(def);
                }
            }
            inheritDefaults = false;
        }
    }

    public boolean hasAttribute(ArmorAttribute attribute) {
        for (Entry e : entries) {
            if (e.attribute() == attribute) return true;
        }
        return false;
    }

    public List<Entry> getEntries() {
        return Collections.unmodifiableList(entries);
    }

    /**
     * Computes the pure additive delta for an attribute given its natural base (used for op-1/op-2 attributes).
     */
    public double computeModifier(ArmorAttribute attribute, double naturalBase, Tier tier) {
        if (attribute == ArmorAttribute.DAMAGE_REDUCTION) {
            return tier != null ? tier.getProtection() : 0.0;
        }
        return compute(attribute, naturalBase, tier) - naturalBase;
    }

    /**
     * Computes additive (operator 0) FALL_RESISTANCE blocks bonus.
     */
    public double computeAdditiveFallResistance() {
        double add = 0.0;
        for (Entry e : entries) {
            if (e.attribute() == ArmorAttribute.FALL_RESISTANCE && e.operator() == 0) {
                add += e.value();
            }
        }
        return add;
    }

    /**
     * Computes multiplicative (operator 1 / 2) FALL_RESISTANCE damage reduction fraction (0.0 .. 1.0+).
     * For example, {@code addAttribute("FALL_RESISTANCE", 1.0, 1)} returns {@code 1.0} (100% fall immune).
     */
    public double computeFallReductionFraction() {
        double multBase = 0.0;
        double multTotal = 1.0;
        boolean hasOp12 = false;
        for (Entry e : entries) {
            if (e.attribute() == ArmorAttribute.FALL_RESISTANCE) {
                if (e.operator() == 1) {
                    multBase += e.value();
                    hasOp12 = true;
                } else if (e.operator() == 2) {
                    multTotal *= (1.0 + e.value());
                    hasOp12 = true;
                }
            }
        }
        if (!hasOp12) return 0.0;
        return Math.max(0.0, (1.0 + multBase) * multTotal - 1.0);
    }

    /**
     * Returns true when a negative op-1/op-2 JUMP_HEIGHT modifier disables jumping (e.g. {@code -2.0, 1}).
     */
    public boolean isJumpDisabled() {
        double add = 0.0;
        double multBase = 0.0;
        double multTotal = 1.0;
        boolean hasOp12 = false;
        for (Entry e : entries) {
            if (e.attribute() == ArmorAttribute.JUMP_HEIGHT) {
                switch (e.operator()) {
                    case 0 -> add += e.value();
                    case 1 -> { multBase += e.value(); hasOp12 = true; }
                    case 2 -> { multTotal *= (1.0 + e.value()); hasOp12 = true; }
                }
            }
        }
        return hasOp12 && ((1.0 + add) * (1.0 + multBase) * multTotal) <= 0.0;
    }

    public double compute(ArmorAttribute attribute, double baseValue, Tier tier) {
        if (attribute == ArmorAttribute.DAMAGE_REDUCTION) {
            return tier != null ? tier.getProtection() : 0.0;
        }
        double add = 0.0;
        double multBase = 0.0;
        double multTotal = 1.0;
        boolean hasOp12 = false;
        for (Entry e : entries) {
            if (e.attribute() == attribute) {
                switch (e.operator()) {
                    case 0 -> add += e.value();
                    case 1 -> { multBase += e.value(); hasOp12 = true; }
                    case 2 -> { multTotal *= (1.0 + e.value()); hasOp12 = true; }
                }
            }
        }
        if (baseValue == 0.0 && hasOp12) {
            double naturalBase = switch (attribute) {
                case MAX_HEALTH -> 20.0;
                case STEP_HEIGHT -> 0.6;
                case REACH_DISTANCE -> 4.5;
                case BOW_DRAWBACK, IMPACT_DAMAGE, JUMP_HEIGHT, FALL_RESISTANCE,
                        KNOCKBACK, PUNCH_DAMAGE, WEAPON_DAMAGE, ARROW_DAMAGE,
                        BASE_SPEED, SPRINT_SPEED -> 1.0;
                default -> 0.0;
            };
            if (naturalBase > 0.0) {
                return (naturalBase + add) * (1.0 + multBase) * multTotal - naturalBase;
            }
        }
        return (baseValue + add) * (1.0 + multBase) * multTotal;
    }
}
