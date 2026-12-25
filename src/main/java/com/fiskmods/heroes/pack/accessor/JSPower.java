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
}
