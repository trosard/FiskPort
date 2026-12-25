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
            entries.addAll(defaults.entries);
            inheritDefaults = false;
        }
    }

    public List<Entry> getEntries() {
        return Collections.unmodifiableList(entries);
    }

    public double compute(ArmorAttribute attribute, double baseValue, Tier tier) {
        if (attribute == ArmorAttribute.DAMAGE_REDUCTION) {
            return tier != null ? tier.getProtection() : 0.0;
        }
        double add = 0.0;
        double multBase = 0.0;
        double multTotal = 1.0;
        for (Entry e : entries) {
            if (e.attribute() == attribute) {
                switch (e.operator()) {
                    case 0 -> add += e.value();
                    case 1 -> multBase += e.value();
                    case 2 -> multTotal *= (1.0 + e.value());
                }
            }
        }
        return (baseValue + add) * (1.0 + multBase) * multTotal;
    }
}
