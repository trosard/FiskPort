package com.fiskmods.heroes.common.hero;

import com.fiskmods.heroes.FiskHeroes;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public enum PowerRegistry {
    INSTANCE;

    private final Map<String, Power> powers = new ConcurrentHashMap<>();

    public void clear() {
        powers.clear();
    }

    public void register(Power power) {
        powers.put(power.getName(), power);
    }

    public Power get(String key) {
        if (key == null) return null;
        return powers.get(FiskHeroes.namespace(key));
    }

    public Collection<Power> getAll() {
        return Collections.unmodifiableCollection(powers.values());
    }

    public int size() {
        return powers.size();
    }
}
