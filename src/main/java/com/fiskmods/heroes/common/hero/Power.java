package com.fiskmods.heroes.common.hero;

import com.fiskmods.heroes.FiskHeroes;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.*;

public class Power implements Iterable<ModifierEntry>, Comparable<Power> {
    private final String id;
    private final String unlocalizedName;
    private final Map<String, ModifierEntry> modifiers;

    public Power(String id, String unlocalizedName, Map<String, ModifierEntry> modifiers) {
        this.id = FiskHeroes.namespace(id);
        this.unlocalizedName = unlocalizedName != null ? unlocalizedName : "power.unnamed";
        this.modifiers = Collections.unmodifiableMap(new LinkedHashMap<>(modifiers));
        for (ModifierEntry entry : this.modifiers.values()) {
            entry.bindPower(this);
        }
    }

    public String getName() {
        return id;
    }

    public String getUnlocalizedName() {
        return unlocalizedName;
    }

    public Collection<ModifierEntry> entries() {
        return modifiers.values();
    }

    public ModifierEntry get(String key) {
        return modifiers.get(key);
    }

    public boolean contains(Modifier modifier) {
        return modifiers.values().stream().anyMatch(e -> e.modifier == modifier);
    }

    public int size() {
        return modifiers.size();
    }

    @Override
    public Iterator<ModifierEntry> iterator() {
        return modifiers.values().iterator();
    }

    @Override
    public int compareTo(Power o) {
        return this.unlocalizedName.compareTo(o.unlocalizedName);
    }

    public static Power parse(String id, String jsonRaw) {
        JsonObject root = JsonParser.parseString(jsonRaw).getAsJsonObject();
        String name = root.has("name") && root.get("name").isJsonPrimitive() ? root.get("name").getAsString() : "power.unnamed";
        Map<String, ModifierEntry> map = new TreeMap<>();
        if (root.has("modifiers") && root.get("modifiers").isJsonObject()) {
            JsonObject mods = root.getAsJsonObject("modifiers");
            for (Map.Entry<String, JsonElement> e : mods.entrySet()) {
                String rawKey = e.getKey();
                String modName = rawKey;
                String entryId = rawKey;
                int bar = rawKey.indexOf('|');
                if (bar >= 0) {
                    modName = rawKey.substring(0, bar);
                    entryId = rawKey.substring(bar + 1);
                }
                Modifier mod = Modifier.get(modName);
                if (mod == null) {
                    // Register dynamically if a custom heropack adds a modifier
                    mod = Modifier.register(modName);
                }
                JsonObject props = e.getValue().isJsonObject() ? e.getValue().getAsJsonObject() : new JsonObject();
                map.put(entryId, new ModifierEntry(mod, entryId, props));
            }
        }
        return new Power(id, name, map);
    }
}
