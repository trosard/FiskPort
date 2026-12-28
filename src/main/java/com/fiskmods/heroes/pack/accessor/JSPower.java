package com.fiskmods.heroes.pack.accessor;

import com.fiskmods.heroes.common.hero.Power;

public class JSPower {
    private final Power power;

    private JSPower(Power power) {
        this.power = power;
    }

    public static JSPower wrap(Power power) {
        return new JSPower(power);
    }

    public String name() {
        return power != null ? power.getName() : "null";
    }

    @Override
    public String toString() {
        return name();
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj instanceof String s) return s.equals(name());
        return obj instanceof JSPower other && name().equals(other.name());
    }

    @Override
    public int hashCode() {
        return name().hashCode();
    }
}
