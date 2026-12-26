package com.fiskmods.heroes.common.hero;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.pack.JSHero;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.fiskmods.heroes.pack.js.JSExecutor;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.world.entity.LivingEntity;
import org.openjdk.nashorn.api.scripting.JSObject;

import javax.script.CompiledScript;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public class ModifierEntry {
    private static final Pattern DATAVAR_KEY_PATTERN = Pattern.compile("^\\w+:\\w+$|^\\w+:dyn/\\w+$");
    private static final Object COMPILE_FAILED = new Object();
    private static final Map<String, Object> COOLDOWN_EXPR_CACHE = new ConcurrentHashMap<>();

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
        if (el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) {
            double d = el.getAsDouble();
            if (Double.isNaN(d)) return def;
            if (d >= Integer.MAX_VALUE) return Integer.MAX_VALUE;
            if (d <= Integer.MIN_VALUE) return Integer.MIN_VALUE;
            return (int) d;
        }
        return def;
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

    public float[] getFloatArray(String key, float[] fallback) {
        JsonElement el = properties.get(key);
        if (el != null && el.isJsonArray()) {
            JsonArray arr = el.getAsJsonArray();
            float[] out = new float[Math.max(arr.size(), fallback.length)];
            System.arraycopy(fallback, 0, out, 0, fallback.length);
            for (int i = 0; i < arr.size(); i++) {
                JsonElement item = arr.get(i);
                if (item.isJsonPrimitive() && item.getAsJsonPrimitive().isNumber()) {
                    out[i] = item.getAsFloat();
                }
            }
            return out;
        }
        return fallback;
    }

    public static boolean isCooldownToggleDataVar(String raw) {
        return raw != null && DATAVAR_KEY_PATTERN.matcher(raw.trim()).matches();
    }

    public static JSObject compileCooldownExpression(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String expr = raw.trim();
        Object cached = COOLDOWN_EXPR_CACHE.get(expr);
        if (cached == COMPILE_FAILED) return null;
        if (cached instanceof JSObject fn) return fn;
        try {
            CompiledScript compiled = JSExecutor.compile("(function(entity) { return Boolean(" + expr + "); })");
            Object result = compiled.eval(JSExecutor.createBindings());
            if (result instanceof JSObject fn && fn.isFunction()) {
                COOLDOWN_EXPR_CACHE.put(expr, fn);
                return fn;
            }
        } catch (Throwable ex) {
            FiskHeroes.LOGGER.debug("Cooldown toggleData compile error for '{}': {}", expr, ex.getMessage());
            var listener = JSHero.ERROR_LISTENER;
            if (listener != null) listener.accept("cooldown.toggleData(" + expr + ")", ex);
        }
        COOLDOWN_EXPR_CACHE.put(expr, COMPILE_FAILED);
        return null;
    }

    public boolean evaluateCooldownToggle(LivingEntity entity, String raw) {
        if (entity == null || raw == null || raw.isBlank()) return false;
        String expr = raw.trim();
        if (isCooldownToggleDataVar(expr)) {
            return entity.getData(ModAttachments.HERO_DATA).getBool(expr);
        }
        JSObject fn = compileCooldownExpression(expr);
        if (fn == null) return false;
        try {
            Object res = fn.call(null, JSEntity.wrap(entity));
            return res instanceof Boolean b ? b : (res instanceof Number n && n.doubleValue() != 0.0);
        } catch (Throwable ex) {
            FiskHeroes.LOGGER.debug("Cooldown toggleData eval error for '{}' on {}: {}", expr, modifier.getName(), ex.getMessage());
            var listener = JSHero.ERROR_LISTENER;
            if (listener != null) listener.accept("cooldown.toggleData.eval(" + expr + ")", ex);
            return false;
        }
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
