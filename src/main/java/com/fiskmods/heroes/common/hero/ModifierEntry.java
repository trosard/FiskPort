package com.fiskmods.heroes.common.hero;

import com.fiskmods.heroes.common.damage.DamageProfile;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

public class ModifierEntry {
    public final Modifier modifier;
    public final String id;
    private final JsonObject properties;
    private Power power;
    private DamageProfile cachedDamageProfile;

    public ModifierEntry(Modifier modifier, String id, JsonObject properties) {
        this.modifier = modifier;
        this.id = id;
        this.properties = properties != null ? properties : new JsonObject();
    }

    void bindPower(Power power) {
        this.power = power;
    }

    public Power getPower() {
        return power;
    }

    public JsonObject getRawProperties() {
        return properties;
    }

    public boolean has(String key) {
        return properties.has(key);
    }

    public float getFloat(String key, float def) {
        JsonElement el = properties.get(key);
        return el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber() ? el.getAsFloat() : def;
    }

    public int getInt(String key, int def) {
        JsonElement el = properties.get(key);
        return el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber() ? el.getAsInt() : def;
    }

    public boolean getBoolean(String key, boolean def) {
        JsonElement el = properties.get(key);
        return el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isBoolean() ? el.getAsBoolean() : def;
    }

    public String getString(String key, String def) {
        JsonElement el = properties.get(key);
        return el != null && el.isJsonPrimitive() ? el.getAsString() : def;
    }

    public JsonObject getObject(String key) {
        JsonElement el = properties.get(key);
        return el != null && el.isJsonObject() ? el.getAsJsonObject() : null;
    }

    public List<String> getStringList(String key) {
        List<String> list = new ArrayList<>();
        JsonElement el = properties.get(key);
        if (el != null && el.isJsonArray()) {
            JsonArray arr = el.getAsJsonArray();
            for (JsonElement item : arr) {
                if (item.isJsonPrimitive()) list.add(item.getAsString());
            }
        }
        return list;
    }

    public List<String> getSoundEvents(String trigger) {
        if (trigger == null) return List.of();
        JsonObject obj = getObject("soundEvents");
        if (obj == null) return List.of();
        JsonElement el = obj.get(trigger.toUpperCase(java.util.Locale.ROOT));
        if (el == null) el = obj.get(trigger);
        if (el == null || el.isJsonNull()) return List.of();
        List<String> result = new ArrayList<>();
        if (el.isJsonPrimitive()) {
            String s = el.getAsString();
            if (!s.isEmpty()) result.add(s);
        } else if (el.isJsonArray()) {
            for (JsonElement item : el.getAsJsonArray()) {
                if (item.isJsonPrimitive()) {
                    String s = item.getAsString();
                    if (!s.isEmpty()) result.add(s);
                }
            }
        }
        return result;
    }

    public DamageProfile getDamageProfile(float fallbackDamage) {
        if (cachedDamageProfile == null) {
            JsonObject obj = getObject("damageProfile");
            cachedDamageProfile = obj != null ? DamageProfile.fromJson(obj) : new DamageProfile(fallbackDamage);
        }
        return cachedDamageProfile;
    }

    /**
     * Used by Heropack JS scripts calling modifier.getProperty(key).
     */
    public Object getJsProperty(String key) {
        JsonElement el = properties.get(key);
        if (el == null || el.isJsonNull()) return null;
        if (el.isJsonPrimitive()) {
            var p = el.getAsJsonPrimitive();
            if (p.isBoolean()) return p.getAsBoolean();
            if (p.isNumber()) return p.getAsDouble();
            return p.getAsString();
        }
        return el.toString();
    }
}
