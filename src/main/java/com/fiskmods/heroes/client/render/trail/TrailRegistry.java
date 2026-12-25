package com.fiskmods.heroes.client.render.trail;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Loads all FiskHeroes {@code assets/<domain>/models/trails/*.json} definitions across BOTH
 * built-in and external HeroPacks, with full cross-domain {@code parent} inheritance and
 * {@code constants} ({@code @COLOR}) substitution, plus synthetic {@code builtin/lightning_rgb_<N>} rainbow trails.
 */
public enum TrailRegistry {
    INSTANCE;

    private static final Pattern RGB_PATTERN = Pattern.compile("^builtin/lightning_rgb_(\\d+)$");

    private final Map<String, JsonObject> rawJsonMap = new LinkedHashMap<>();
    private final Map<String, TrailSpec> trails = new ConcurrentHashMap<>();
    private final List<String> errors = new ArrayList<>();

    public synchronized void loadAll() {
        rawJsonMap.clear();
        trails.clear();
        errors.clear();

        // Register built-in synthetic RGB trail (Savitar RGB)
        registerRgbTrail(6);

        try {
            for (HeroPackResourceIndex.IndexedResource res : HeroPackResourceIndex.INSTANCE.list("models/trails/", ".json")) {
                String rel = res.relPath().substring("models/trails/".length());
                String id = res.domain() + ":" + rel.substring(0, rel.length() - 5);
                try {
                    String raw = HeroPackResourceIndex.stripBom(res.entry().readString());
                    rawJsonMap.put(id, JsonParser.parseString(raw).getAsJsonObject());
                } catch (Throwable t) {
                    errors.add("Trail " + id + ": " + t.getMessage());
                }
            }
        } catch (Throwable t) {
            errors.add("Failed scanning trails: " + t.getMessage());
            FiskHeroes.LOGGER.warn("Failed scanning trails: {}", t.getMessage());
        }

        for (String id : rawJsonMap.keySet()) {
            try {
                TrailSpec spec = resolveSpec(id, new HashSet<>());
                if (spec != null) {
                    trails.put(id, spec);
                }
            } catch (Throwable t) {
                errors.add("Trail " + id + ": " + t.getMessage());
                FiskHeroes.LOGGER.warn("Failed parsing trail {}: {}", id, t.getMessage());
            }
        }

        FiskHeroes.LOGGER.info("Loaded {} FiskHeroes trail definition(s) ({} warning(s))", trails.size(), errors.size());
    }

    public int size() {
        return trails.size();
    }

    public List<String> getErrors() {
        return Collections.unmodifiableList(errors);
    }

    public Collection<TrailSpec> getAll() {
        return Collections.unmodifiableCollection(trails.values());
    }

    public TrailSpec get(String rawKey) {
        if (rawKey == null || rawKey.isEmpty()) return null;
        String key = normalizeKey(rawKey);
        TrailSpec spec = trails.get(key);
        if (spec != null) return spec;

        Matcher m = RGB_PATTERN.matcher(key);
        if (m.matches()) {
            int density = Math.max(1, Math.min(24, Integer.parseInt(m.group(1))));
            return registerRgbTrail(density);
        }
        return null;
    }

    private TrailSpec registerRgbTrail(int density) {
        String id = "builtin/lightning_rgb_" + density;
        TrailSpec spec = new TrailSpec(
                id,
                10,
                new TrailSpec.LightningSpec(0xFFFFFF, true, density, 0.435F, 1.0F),
                null,
                null,
                null
        );
        trails.put(id, spec);
        return spec;
    }

    public static String normalizeKey(String rawKey) {
        String k = rawKey.trim().toLowerCase(Locale.ROOT).replace('\\', '/');
        if (k.startsWith("builtin/")) return k;
        if (k.endsWith(".json")) k = k.substring(0, k.length() - 5);
        return FiskHeroes.namespace(k);
    }

    private TrailSpec resolveSpec(String id, Set<String> visiting) {
        if (!visiting.add(id)) {
            throw new IllegalStateException("Circular trail parent chain at " + id);
        }
        try {
            JsonObject merged = buildMergedObject(id, new HashMap<>(), visiting);
            if (merged == null) return null;

            int fade = getInt(merged, "fade", 10);
            TrailSpec.LightningSpec lightning = null;
            if (merged.has("lightning") && merged.get("lightning").isJsonObject()) {
                JsonObject o = merged.getAsJsonObject("lightning");
                int color = parseColor(o, "color", 0xFFD53A);
                int density = getInt(o, "density", 6);
                float differ = getFloat(o, "differ", 0.435F);
                float opacity = getFloat(o, "opacity", 1.0F);
                lightning = new TrailSpec.LightningSpec(color, false, density, differ, opacity);
            }

            TrailSpec.FlickerSpec flicker = null;
            if (merged.has("flicker") && merged.get("flicker").isJsonObject()) {
                JsonObject o = merged.getAsJsonObject("flicker");
                int color = parseColor(o, "color", 0xFFD53A);
                int density = getInt(o, "density", 6);
                float frequency = getFloat(o, "frequency", 0.4F);
                float length = getFloat(o, "length", 0.15F);
                float spread = getFloat(o, "spread", 1.0F);
                float opacity = getFloat(o, "opacity", 1.0F);
                boolean confined = getBool(o, "confined", true);
                flicker = new TrailSpec.FlickerSpec(color, false, density, frequency, length, spread, opacity, confined);
            }

            TrailSpec.BlurSpec blur = null;
            if (merged.has("blur") && merged.get("blur").isJsonObject()) {
                JsonObject o = merged.getAsJsonObject("blur");
                int color = parseColor(o, "color", 0xFFFFFF);
                float opacity = getFloat(o, "opacity", 0.4F);
                blur = new TrailSpec.BlurSpec(color, opacity);
            }

            TrailSpec.ParticleSpec particles = null;
            if (merged.has("particles") && merged.get("particles").isJsonObject()) {
                JsonObject o = merged.getAsJsonObject("particles");
                String texStr = o.has("texture") && o.get("texture").isJsonPrimitive() ? o.get("texture").getAsString() : null;
                ResourceLocation tex = texStr != null ? ResourceLocation.tryParse(FiskHeroes.namespace(texStr.toLowerCase(Locale.ROOT))) : null;
                float motion = getFloat(o, "motion", 0.3F);
                float speed = getFloat(o, "speed", 0.8F);
                int pFade = getInt(o, "fade", 10);
                int density = getInt(o, "density", 1);
                float differ = getFloat(o, "differ", 1.0F);
                float opacity = getFloat(o, "opacity", 1.0F);
                float scale = getFloat(o, "scale", 0.2F);
                if (tex != null) {
                    particles = new TrailSpec.ParticleSpec(tex, motion, speed, pFade, density, differ, opacity, scale);
                }
            }

            return new TrailSpec(id, fade, lightning, flicker, blur, particles);
        } finally {
            visiting.remove(id);
        }
    }

    private JsonObject buildMergedObject(String id, Map<String, String> constants, Set<String> visiting) {
        JsonObject self = rawJsonMap.get(id);
        if (self == null) return null;

        Map<String, String> combinedConstants = new HashMap<>();
        if (self.has("constants") && self.get("constants").isJsonObject()) {
            for (var e : self.getAsJsonObject("constants").entrySet()) {
                if (e.getValue().isJsonPrimitive()) {
                    combinedConstants.put(e.getKey(), e.getValue().getAsString());
                }
            }
        }
        combinedConstants.putAll(constants);

        JsonObject result = new JsonObject();
        if (self.has("parent") && self.get("parent").isJsonPrimitive()) {
            String parentId = normalizeKey(self.get("parent").getAsString());
            if (visiting.add(parentId)) {
                try {
                    JsonObject parentObj = buildMergedObject(parentId, combinedConstants, visiting);
                    if (parentObj != null) {
                        deepMerge(result, parentObj);
                    }
                } finally {
                    visiting.remove(parentId);
                }
            }
        }
        deepMerge(result, self);
        substituteConstants(result, combinedConstants);
        return result;
    }

    private static void deepMerge(JsonObject target, JsonObject src) {
        for (var e : src.entrySet()) {
            String key = e.getKey();
            if ("parent".equals(key) || "constants".equals(key)) continue;
            JsonElement val = e.getValue();
            if (val.isJsonObject() && target.has(key) && target.get(key).isJsonObject()) {
                deepMerge(target.getAsJsonObject(key), val.getAsJsonObject());
            } else {
                target.add(key, val.deepCopy());
            }
        }
    }

    private static void substituteConstants(JsonObject obj, Map<String, String> constants) {
        for (var e : new ArrayList<>(obj.entrySet())) {
            JsonElement val = e.getValue();
            if (val.isJsonObject()) {
                substituteConstants(val.getAsJsonObject(), constants);
            } else if (val.isJsonPrimitive() && val.getAsJsonPrimitive().isString()) {
                String s = val.getAsString();
                if (s.startsWith("@")) {
                    String mapped = constants.get(s.substring(1));
                    if (mapped != null) {
                        obj.addProperty(e.getKey(), mapped);
                    }
                }
            }
        }
    }

    private static int parseColor(JsonObject obj, String key, int def) {
        if (!obj.has(key) || !obj.get(key).isJsonPrimitive()) return def;
        JsonElement el = obj.get(key);
        if (el.getAsJsonPrimitive().isNumber()) {
            return el.getAsInt() & 0xFFFFFF;
        }
        String s = el.getAsString().trim();
        if (s.startsWith("0x") || s.startsWith("0X")) {
            return (int) Long.parseLong(s.substring(2), 16) & 0xFFFFFF;
        }
        if (s.startsWith("#")) {
            return (int) Long.parseLong(s.substring(1), 16) & 0xFFFFFF;
        }
        try {
            return Integer.decode(s) & 0xFFFFFF;
        } catch (NumberFormatException ignored) {
            return def;
        }
    }

    private static int getInt(JsonObject o, String k, int def) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isNumber() ? o.get(k).getAsInt() : def;
    }

    private static float getFloat(JsonObject o, String k, float def) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isNumber() ? o.get(k).getAsFloat() : def;
    }

    private static boolean getBool(JsonObject o, String k, boolean def) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isBoolean() ? o.get(k).getAsBoolean() : def;
    }
}
