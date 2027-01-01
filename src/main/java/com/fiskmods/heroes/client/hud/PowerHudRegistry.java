package com.fiskmods.heroes.client.hud;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.Power;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.fiskmods.heroes.pack.js.JSExecutor;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import javax.script.Bindings;
import javax.script.CompiledScript;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 1:1 port of FiskHeroes 1.7.10 {@code PowerHud}, {@code FloatData}, {@code BoolData},
 * and {@code JSVarInterpreter}. Parses every power JSON's {@code "hud"} array and evaluates
 * DataVar keys and Nashorn JS expressions cleanly with zero duplicate entries.
 */
public final class PowerHudRegistry {
    private static final Pattern DATAVAR_PATTERN = Pattern.compile("^\\w+:\\w+$|^\\w+:dyn/\\w+$");
    private static final Object COMPILE_FAILED = new Object();

    private static final Map<String, List<PowerHudEntry>> POWER_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Object> SCRIPT_CACHE = new ConcurrentHashMap<>();

    private PowerHudRegistry() {}

    public enum Type {
        CHARGE,
        PROGRESS,
        CIRCLE,
        DIAL;

        public boolean hasFade() {
            return this == DIAL;
        }

        public static Type parse(String raw) {
            if (raw == null || raw.isBlank()) return null;
            try {
                return valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
    }

    public static final class PowerHudEntry {
        public final String uid;
        public final Type type;
        public final String dataExpr;
        public final Float literalData;
        public final String conditionExpr;
        public final Boolean literalCondition;
        public final ResourceLocation texture;
        public final String colorSpec;
        public final Integer literalColor;

        // 20-TPS animation state matching 1.7.10 PowerHud fields
        public float fade;
        public float prevFade;
        public float variable;
        public float prevVariable;
        public float target;

        public PowerHudEntry(String uid, Type type, String dataExpr, Float literalData,
                             String conditionExpr, Boolean literalCondition,
                             ResourceLocation texture, String colorSpec, Integer literalColor) {
            this.uid = uid;
            this.type = type;
            this.dataExpr = dataExpr;
            this.literalData = literalData;
            this.conditionExpr = conditionExpr;
            this.literalCondition = literalCondition;
            this.texture = texture;
            this.colorSpec = colorSpec;
            this.literalColor = literalColor;
        }

        public String dedupSignature() {
            return type.name() + "|" + (dataExpr != null ? dataExpr : literalData)
                    + "|" + (texture != null ? texture.toString() : "")
                    + "|" + (conditionExpr != null ? conditionExpr : literalCondition);
        }

        public float evaluateData(LivingEntity entity, float partialTick) {
            if (literalData != null) {
                return literalData;
            }
            if (entity == null || dataExpr == null || dataExpr.isEmpty()) {
                return 0.0F;
            }
            if (DATAVAR_PATTERN.matcher(dataExpr).matches()) {
                HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
                return data.getInterpolatedFloat(dataExpr, partialTick);
            }
            Object res = evalScript(dataExpr, entity);
            if (res instanceof Number n) {
                float v = n.floatValue();
                return Float.isFinite(v) ? v : 0.0F;
            }
            if (res instanceof Boolean b) {
                return b ? 1.0F : 0.0F;
            }
            return 0.0F;
        }

        public boolean shouldRender(LivingEntity entity) {
            if (literalCondition != null) {
                return literalCondition;
            }
            if (conditionExpr == null || conditionExpr.isEmpty()) {
                return true;
            }
            if (entity == null) {
                return false;
            }
            if (DATAVAR_PATTERN.matcher(conditionExpr).matches()) {
                HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
                return data.getBool(conditionExpr) || data.getFloat(conditionExpr) > 0.001F;
            }
            Object res = evalScript(conditionExpr, entity);
            if (res instanceof Boolean b) return b;
            if (res instanceof Number n) return n.doubleValue() != 0.0;
            return res != null;
        }

        public int resolveColor(HeroRendererSpec spec) {
            if (literalColor != null) {
                return literalColor & 0xFFFFFF;
            }
            if (colorSpec == null || colorSpec.isEmpty()) {
                return 0xFF0000;
            }
            String trimmed = colorSpec.trim();
            if (trimmed.startsWith("0x") || trimmed.startsWith("0X") || trimmed.startsWith("#")) {
                String hex = trimmed.startsWith("#") ? trimmed.substring(1) : trimmed.substring(2);
                try {
                    return Integer.parseInt(hex, 16) & 0xFFFFFF;
                } catch (NumberFormatException ignored) {}
            }
            if (spec != null) {
                return spec.getBeamColor(trimmed, 0xFF0000) & 0xFFFFFF;
            }
            return 0xFF0000;
        }

        public void tickUpdate(LivingEntity entity) {
            if (type.hasFade()) {
                prevFade = fade;
                prevVariable = variable;
                if (entity != null && shouldRender(entity)) {
                    if (fade < 1.0F) {
                        fade = Math.min(fade + 0.2F, 1.0F);
                    }
                } else if (fade > 0.0F) {
                    fade = Math.max(fade - 0.2F, 0.0F);
                }
            } else {
                fade = 0.0F;
                prevFade = 0.0F;
            }

            if (type == Type.DIAL) {
                if (entity != null) {
                    target = Mth.clamp(evaluateData(entity, 1.0F), -1.0F, 1.0F);
                } else {
                    target = 0.0F;
                }
                variable = variable + (target - variable) / 3.0F;
                if (Math.abs(variable) < 0.001F) {
                    variable = 0.0F;
                }
            } else {
                variable = 0.0F;
                prevVariable = 0.0F;
            }
        }

        public void resetState() {
            fade = 0.0F;
            prevFade = 0.0F;
            variable = 0.0F;
            prevVariable = 0.0F;
            target = 0.0F;
        }
    }

    public static void clearCache() {
        POWER_CACHE.clear();
        SCRIPT_CACHE.clear();
    }

    public static List<PowerHudEntry> getForPower(String powerId) {
        if (powerId == null || powerId.isEmpty()) return Collections.emptyList();
        return POWER_CACHE.computeIfAbsent(powerId.toLowerCase(Locale.ROOT), PowerHudRegistry::loadPowerHuds);
    }

    /**
     * Collects all deduplicated {@link PowerHudEntry} instances declared across a hero's powers.
     */
    public static List<PowerHudEntry> getForHero(Hero hero) {
        if (hero == null) return Collections.emptyList();
        List<PowerHudEntry> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (Power power : hero.getPowers()) {
            for (PowerHudEntry entry : getForPower(power.getName())) {
                if (seen.add(entry.dedupSignature())) {
                    result.add(entry);
                }
            }
        }
        return result;
    }

    public static void tickHero(Hero hero, LivingEntity entity) {
        if (hero == null) return;
        for (PowerHudEntry entry : getForHero(hero)) {
            entry.tickUpdate(entity);
        }
    }

    public static void resetAllStates() {
        for (List<PowerHudEntry> list : POWER_CACHE.values()) {
            for (PowerHudEntry entry : list) {
                entry.resetState();
            }
        }
    }

    /**
     * Exact 1:1 port of 1.7.10 {@code FskMath.animate(frame, duration, frameStart, fadeIn, fadeOut)}.
     */
    public static float animateFade(float frame, float duration, float frameStart, float fadeIn, float fadeOut) {
        fadeIn = Mth.clamp(fadeIn, 0.0F, duration);
        fadeOut = Mth.clamp(fadeOut, 0.0F, duration - fadeIn);
        if (frame >= frameStart && frame < frameStart + duration) {
            float pos = frame - frameStart;
            if (pos < fadeIn && fadeIn > 0.0F) {
                return Mth.clamp(pos / fadeIn, 0.0F, 1.0F);
            }
            if (pos >= duration - fadeOut && fadeOut > 0.0F) {
                return Mth.clamp(1.0F - (pos - (duration - fadeOut)) / fadeOut, 0.0F, 1.0F);
            }
            return 1.0F;
        }
        return 0.0F;
    }

    private static List<PowerHudEntry> loadPowerHuds(String key) {
        try {
            int colon = key.indexOf(':');
            String domain = colon > 0 ? key.substring(0, colon) : "fiskheroes";
            String path = colon > 0 ? key.substring(colon + 1) : key;
            if (path.endsWith(".json")) path = path.substring(0, path.length() - 5);
            String json = HeroPackResourceIndex.INSTANCE.readString(domain, "data/powers/" + path + ".json");
            if (json == null) return Collections.emptyList();

            JsonObject root = JsonParser.parseString(HeroPackResourceIndex.stripBom(json)).getAsJsonObject();
            if (!root.has("hud") || !root.get("hud").isJsonArray()) return Collections.emptyList();

            JsonArray arr = root.getAsJsonArray("hud");
            List<PowerHudEntry> out = new ArrayList<>();
            int idx = 0;
            for (JsonElement el : arr) {
                if (!el.isJsonObject()) continue;
                JsonObject obj = el.getAsJsonObject();
                Type type = obj.has("type") && obj.get("type").isJsonPrimitive()
                        ? Type.parse(obj.get("type").getAsString()) : null;
                if (type == null || !obj.has("data")) continue;

                String dataExpr = null;
                Float literalData = null;
                JsonElement dataEl = obj.get("data");
                if (dataEl.isJsonPrimitive()) {
                    var p = dataEl.getAsJsonPrimitive();
                    if (p.isNumber()) literalData = p.getAsFloat();
                    else if (p.isString()) dataExpr = p.getAsString().trim();
                }
                if (literalData == null && (dataExpr == null || dataExpr.isEmpty())) continue;

                String condExpr = null;
                Boolean literalCond = null;
                if (obj.has("condition") && obj.get("condition").isJsonPrimitive()) {
                    var p = obj.get("condition").getAsJsonPrimitive();
                    if (p.isBoolean()) {
                        literalCond = p.getAsBoolean();
                    } else if (p.isNumber()) {
                        literalCond = p.getAsDouble() != 0.0;
                    } else if (p.isString()) {
                        String s = p.getAsString().trim();
                        if ("true".equalsIgnoreCase(s)) literalCond = Boolean.TRUE;
                        else if ("false".equalsIgnoreCase(s)) literalCond = Boolean.FALSE;
                        else if (!s.isEmpty()) condExpr = s;
                    }
                }

                ResourceLocation texture = null;
                if (obj.has("texture") && obj.get("texture").isJsonPrimitive()) {
                    String rawTex = obj.get("texture").getAsString().trim();
                    if (!rawTex.isEmpty()) {
                        if (!rawTex.contains(":")) {
                            rawTex = domain + ":" + rawTex;
                        }
                        if (!rawTex.endsWith(".png")) {
                            rawTex = rawTex + ".png";
                        }
                        texture = ResourceLocation.tryParse(rawTex.toLowerCase(Locale.ROOT));
                    }
                }

                String colorSpec = null;
                Integer literalColor = null;
                if (obj.has("color") && obj.get("color").isJsonPrimitive()) {
                    var p = obj.get("color").getAsJsonPrimitive();
                    if (p.isNumber()) {
                        literalColor = p.getAsInt() & 0xFFFFFF;
                    } else if (p.isString()) {
                        colorSpec = p.getAsString().trim();
                    }
                }

                out.add(new PowerHudEntry(
                        key + "#" + (idx++),
                        type,
                        dataExpr,
                        literalData,
                        condExpr,
                        literalCond,
                        texture,
                        colorSpec,
                        literalColor
                ));
            }
            return out.isEmpty() ? Collections.emptyList() : Collections.unmodifiableList(out);
        } catch (Throwable t) {
            FiskHeroes.LOGGER.debug("Failed loading PowerHud for {}: {}", key, t.getMessage());
            return Collections.emptyList();
        }
    }

    public static Object evalScript(String expr, LivingEntity entity) {
        if (expr == null || expr.isEmpty() || entity == null) return null;
        Object cached = SCRIPT_CACHE.computeIfAbsent(expr, PowerHudRegistry::compileSilently);
        if (!(cached instanceof CompiledScript compiled)) {
            return null;
        }
        try {
            Bindings bindings = JSExecutor.createBindings();
            bindings.put("entity", JSEntity.wrap(entity));
            return compiled.eval(bindings);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object compileSilently(String expr) {
        try {
            return JSExecutor.compile(expr);
        } catch (Throwable ignored) {
            return COMPILE_FAILED;
        }
    }
}
