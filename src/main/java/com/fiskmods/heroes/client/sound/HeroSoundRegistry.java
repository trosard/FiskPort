package com.fiskmods.heroes.client.sound;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.sound.ModSounds;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.fiskmods.heroes.pack.js.JSExecutor;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import net.minecraft.world.entity.Entity;
import org.openjdk.nashorn.api.scripting.JSObject;

import javax.script.Bindings;
import javax.script.CompiledScript;
import java.io.StringReader;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Loads all FiskHeroes sound event definitions (`assets/<domain>/events/sounds/**.json`)
 * and dynamic sound override scripts (`assets/<domain>/events/sounds/funcs/**.js`) across
 * ALL built-in and external HeroPacks with cross-domain `parent` and `override` support.
 */
public enum HeroSoundRegistry {
    INSTANCE;

    public static final class SoundSpec {
        public final String id;
        public final String sound;
        public final boolean loop;
        public final boolean scale;
        public final boolean isStatic;
        public final int delay;
        public final int fadeIn;
        public final int fadeOut;
        public final ConditionExpr startCondition;
        public final ConditionExpr continueCondition;
        public final FloatExpr volume;
        public final FloatExpr pitch;
        public final JSObject overrideFunc;

        SoundSpec(String id, String sound, boolean loop, boolean scale, boolean isStatic,
                  int delay, int fadeIn, int fadeOut,
                  ConditionExpr startCondition, ConditionExpr continueCondition,
                  FloatExpr volume, FloatExpr pitch, JSObject overrideFunc) {
            this.id = id;
            this.sound = sound;
            this.loop = loop;
            this.scale = scale;
            this.isStatic = isStatic;
            this.delay = delay;
            this.fadeIn = fadeIn;
            this.fadeOut = fadeOut;
            this.startCondition = startCondition;
            this.continueCondition = continueCondition;
            this.volume = volume;
            this.pitch = pitch;
            this.overrideFunc = overrideFunc;
        }
    }

    @FunctionalInterface
    public interface ConditionExpr {
        boolean test(Entity entity);
    }

    @FunctionalInterface
    public interface FloatExpr {
        float get(Entity entity);
    }

    private final Map<String, SoundSpec> specs = new ConcurrentHashMap<>();
    private final List<String> errors = new ArrayList<>();

    public synchronized int loadAll() {
        specs.clear();
        errors.clear();
        Map<String, JsonObject> rawJson = new LinkedHashMap<>();
        Map<String, JSObject> overrideFuncs = new LinkedHashMap<>();

        try {
            // 1. Scan all sound event JSONs across ALL domains & nested paths
            for (HeroPackResourceIndex.IndexedResource res : HeroPackResourceIndex.INSTANCE.list("events/sounds/", ".json")) {
                String rel = res.relPath().substring("events/sounds/".length());
                String id = res.domain() + ":" + rel.substring(0, rel.length() - 5);
                try {
                    String text = sanitizeLenientJson(HeroPackResourceIndex.stripBom(res.entry().readString()));
                    JsonReader jr = new JsonReader(new StringReader(text));
                    jr.setLenient(true);
                    JsonElement el = JsonParser.parseReader(jr);
                    if (el != null && el.isJsonObject()) {
                        rawJson.put(id, el.getAsJsonObject());
                    }
                } catch (Exception ex) {
                    errors.add("JSON parse error " + id + ": " + ex.getMessage());
                }
            }

            // 2. Scan all dynamic sound override JS scripts across ALL domains & nested paths
            for (HeroPackResourceIndex.IndexedResource res : HeroPackResourceIndex.INSTANCE.list("events/sounds/funcs/", ".js")) {
                String rel = res.relPath().substring("events/sounds/".length());
                String id = res.domain() + ":" + rel.substring(0, rel.length() - 3);
                try {
                    String code = HeroPackResourceIndex.stripBom(res.entry().readString());
                    Bindings bindings = JSExecutor.createBindings();
                    CompiledScript compiled = JSExecutor.compile(code);
                    compiled.eval(bindings);
                    Object fn = bindings.get("continuePlaying");
                    if (fn instanceof JSObject js && js.isFunction()) {
                        overrideFuncs.put(id, js);
                    }
                } catch (Exception ex) {
                    errors.add("JS override error " + id + ": " + ex.getMessage());
                }
            }

            // 3. Build specs resolving cross-domain parent inheritance chains
            for (String key : rawJson.keySet()) {
                try {
                    JsonObject merged = resolveMerged(key, rawJson, new HashSet<>());
                    String sound = merged.has("sound") && merged.get("sound").isJsonPrimitive()
                            ? merged.get("sound").getAsString() : "none";
                    if (sound == null || sound.isEmpty() || "none".equals(sound)) {
                        continue;
                    }
                    String soundLower = sound.trim().toLowerCase(Locale.ROOT);
                    if (!soundLower.contains(":")) {
                        int colon = key.indexOf(':');
                        String ownerDomain = colon > 0 ? key.substring(0, colon) : FiskHeroes.MODID;
                        sound = ModSounds.resolveSoundId(ownerDomain + ":" + soundLower);
                    } else {
                        sound = ModSounds.resolveSoundId(soundLower);
                    }

                    boolean loop = getBool(merged, "loop", false);
                    boolean scale = getBool(merged, "scale", true);
                    boolean isStatic = getBool(merged, "isStatic", false);
                    int delay = getInt(merged, "delay", 0);
                    int fadeIn = getInt(merged, "fadeIn", 0);
                    int fadeOut = getInt(merged, "fadeOut", 0);

                    JsonElement condEl = merged.get("condition");
                    ConditionExpr startCond;
                    ConditionExpr contCond;
                    if (condEl != null && condEl.isJsonObject()) {
                        JsonObject co = condEl.getAsJsonObject();
                        startCond = co.has("start") ? compileCondition(co.get("start")) : (e -> true);
                        contCond = co.has("continue") ? compileCondition(co.get("continue")) : (e -> true);
                    } else {
                        ConditionExpr both = compileCondition(condEl);
                        startCond = both;
                        contCond = both;
                    }
                    FloatExpr vol = compileFloat(merged.get("volume"), 1.0F);
                    FloatExpr pitch = compileFloat(merged.get("pitch"), 1.0F);

                    JSObject ov = null;
                    if (merged.has("override") && merged.get("override").isJsonPrimitive()) {
                        String ovPath = FiskHeroes.namespace(merged.get("override").getAsString().toLowerCase(Locale.ROOT));
                        ov = overrideFuncs.get(ovPath);
                    }

                    specs.put(key, new SoundSpec(key, sound, loop, scale, isStatic, delay, fadeIn, fadeOut, startCond, contCond, vol, pitch, ov));
                } catch (Exception ex) {
                    errors.add(key + ": " + ex.getMessage());
                }
            }
        } catch (Exception ex) {
            errors.add("Root scan error: " + ex.getMessage());
        }

        FiskHeroes.LOGGER.info("Loaded {} FiskHeroes sound event(s) ({} warning(s))", specs.size(), errors.size());
        return specs.size();
    }

    private JsonObject resolveMerged(String id, Map<String, JsonObject> raw, Set<String> visiting) {
        JsonObject cur = raw.get(id);
        if (cur == null) return new JsonObject();
        if (!cur.has("parent") || !cur.get("parent").isJsonPrimitive() || !visiting.add(id)) {
            return cur.deepCopy();
        }
        String parentId = FiskHeroes.namespace(cur.get("parent").getAsString().toLowerCase(Locale.ROOT));
        JsonObject base = resolveMerged(parentId, raw, visiting);
        for (Map.Entry<String, JsonElement> e : cur.entrySet()) {
            if ("parent".equals(e.getKey())) continue;
            base.add(e.getKey(), e.getValue().deepCopy());
        }
        return base;
    }

    private static boolean getBool(JsonObject obj, String key, boolean def) {
        JsonElement el = obj.get(key);
        return el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isBoolean() ? el.getAsBoolean() : def;
    }

    private static int getInt(JsonObject obj, String key, int def) {
        JsonElement el = obj.get(key);
        return el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber() ? el.getAsInt() : def;
    }

    private static boolean isSimpleDataVar(String s) {
        return s.contains(":") && !s.contains(" ") && !s.contains("(") && !s.contains(">")
                && !s.contains("<") && !s.contains("=") && !s.contains("!") && !s.contains("&") && !s.contains("|");
    }

    private ConditionExpr compileCondition(JsonElement el) {
        if (el == null || el.isJsonNull()) return e -> true;
        if (el.isJsonPrimitive()) {
            var p = el.getAsJsonPrimitive();
            if (p.isBoolean()) {
                boolean b = p.getAsBoolean();
                return e -> b;
            }
            if (p.isString()) {
                String s = p.getAsString().trim();
                if (s.isEmpty() || "true".equalsIgnoreCase(s)) return e -> true;
                if ("false".equalsIgnoreCase(s)) return e -> false;
                if (isSimpleDataVar(s)) {
                    String key = FiskHeroes.namespace(s.toLowerCase(Locale.ROOT));
                    return e -> {
                        HeroEntityData d = e.getData(ModAttachments.HERO_DATA);
                        Object v = d.getRaw(key);
                        if (v instanceof Boolean b) return b;
                        if (v instanceof Number n) return n.doubleValue() > 0.0;
                        return false;
                    };
                }
                String expr = sanitizeConditionExpr(s);
                try {
                    CompiledScript cs = JSExecutor.compile("function _c(entity, context){return !!( " + expr + " );} _c;");
                    Object fnObj = cs.eval(JSExecutor.createBindings());
                    if (fnObj instanceof JSObject fn && fn.isFunction()) {
                        return e -> {
                            try {
                                JSEntity jsE = JSEntity.wrap(e);
                                Object r = fn.call(null, jsE, jsE);
                                return r instanceof Boolean b && b;
                            } catch (Throwable ignored) {
                                return false;
                            }
                        };
                    }
                } catch (Exception ex) {
                    errors.add("Condition compile error '" + s + "': " + ex.getMessage());
                }
            }
        } else if (el.isJsonArray()) {
            List<ConditionExpr> list = new ArrayList<>();
            for (JsonElement item : el.getAsJsonArray()) {
                list.add(compileCondition(item));
            }
            return e -> {
                for (ConditionExpr c : list) {
                    if (!c.test(e)) return false;
                }
                return true;
            };
        } else if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            if (o.has("continue")) return compileCondition(o.get("continue"));
            if (o.has("start")) return compileCondition(o.get("start"));
            if (o.has("variables")) return compileCondition(o.get("variables"));
        }
        return e -> true;
    }

    private FloatExpr compileFloat(JsonElement el, float def) {
        if (el == null || el.isJsonNull()) return e -> def;
        if (el.isJsonPrimitive()) {
            var p = el.getAsJsonPrimitive();
            if (p.isNumber()) {
                float val = p.getAsFloat();
                return e -> val;
            }
            if (p.isString()) {
                String s = p.getAsString().trim();
                if (s.isEmpty()) return e -> def;
                if (isSimpleDataVar(s)) {
                    String key = FiskHeroes.namespace(s.toLowerCase(Locale.ROOT));
                    return e -> e.getData(ModAttachments.HERO_DATA).getInterpolatedFloat(key, JSEntity.getRenderPartialTick());
                }
                String expr = sanitizeFloatExpr(s);
                try {
                    CompiledScript cs = JSExecutor.compile("function _f(entity, context){return +( " + expr + " );} _f;");
                    Object fnObj = cs.eval(JSExecutor.createBindings());
                    if (fnObj instanceof JSObject fn && fn.isFunction()) {
                        return e -> {
                            try {
                                JSEntity jsE = JSEntity.wrap(e);
                                Object r = fn.call(null, jsE, jsE);
                                if (r instanceof Number n) {
                                    float fv = n.floatValue();
                                    return Float.isFinite(fv) ? fv : def;
                                }
                            } catch (Throwable ignored) {}
                            return def;
                        };
                    }
                } catch (Exception ex) {
                    errors.add("Float compile error '" + s + "': " + ex.getMessage());
                }
            }
        }
        return e -> def;
    }

    private static final Pattern MULTI_COMMA = Pattern.compile(",\\s*,+");
    private static final Pattern TRAILING_COMMA = Pattern.compile(",(\\s*[}\\]])");
    private static final Pattern MISSING_NEWLINE_COMMA = Pattern.compile("(\"(?:[^\"\\\\]|\\\\.)*\"|-?\\d+(?:\\.\\d+)?|true|false|null|\\}|\\])([ \\t]*\\r?\\n[ \\t]*\")");
    private static final Pattern IMPLICIT_MUL = Pattern.compile("(\\d+(?:\\.\\d+)?)([a-zA-Z_])");

    private static String sanitizeLenientJson(String raw) {
        if (raw == null || raw.isEmpty()) return "{}";
        String s = MULTI_COMMA.matcher(raw).replaceAll(",");
        s = MISSING_NEWLINE_COMMA.matcher(s).replaceAll("$1,$2");
        s = TRAILING_COMMA.matcher(s).replaceAll("$1");
        return s;
    }

    private static String sanitizeConditionExpr(String raw) {
        String s = raw.trim();
        while (s.endsWith("&&") || s.endsWith("||")) {
            s = s.substring(0, s.length() - 2).trim();
        }
        return s.isEmpty() ? "true" : s;
    }

    private static String sanitizeFloatExpr(String raw) {
        return IMPLICIT_MUL.matcher(raw.trim()).replaceAll("$1 * $2");
    }

    public SoundSpec get(String id) {
        if (id == null || id.isEmpty()) return null;
        return specs.get(FiskHeroes.namespace(id.toLowerCase(Locale.ROOT)));
    }

    public int count() {
        return specs.size();
    }

    public List<String> getErrors() {
        return Collections.unmodifiableList(errors);
    }
}
