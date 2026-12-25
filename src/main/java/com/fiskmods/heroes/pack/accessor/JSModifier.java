package com.fiskmods.heroes.pack.accessor;

import com.fiskmods.heroes.common.hero.ModifierEntry;

public class JSModifier {
    private final ModifierEntry entry;

    private JSModifier(ModifierEntry entry) {
        this.entry = entry;
    }

    public static JSModifier wrap(ModifierEntry entry) {
        return new JSModifier(entry);
    }

    public JSPower power() {
        return JSPower.wrap(entry.getPower());
    }

    public String name() {
        return entry.modifier.getName();
    }

    public String id() {
        return entry.id;
    }

    public Object getProperty(String key) {
        return entry.getJsProperty(key);
    }

    @Override
    public String toString() {
        return name();
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof String s && s.equals(name());
    }
}
