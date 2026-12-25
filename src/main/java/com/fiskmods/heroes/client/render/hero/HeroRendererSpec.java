package com.fiskmods.heroes.client.render.hero;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.fiskmods.heroes.pack.js.JSExecutor;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.openjdk.nashorn.api.scripting.JSObject;

import javax.script.CompiledScript;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runtime renderer specification built by executing a FiskHeroes `renderers/heroes/**.js` script.
 * Holds exact per-slot body-part visibility (`showModel`), dynamic texture & emissive light callbacks,
 * dynamic `.tx.json` getter templates, priority-ordered FSK animations, cape/wingsuit/Tabula effects,
 * and per-hero beam/trail color properties.
 */
public class HeroRendererSpec {
    public static final String[] SLOT_NAMES = {"HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS"};
    public static final int PART_HEAD = 0;
    public static final int PART_HEADWEAR = 1;
    public static final int PART_BODY = 2;
    public static final int PART_RIGHT_ARM = 3;
    public static final int PART_LEFT_ARM = 4;
    public static final int PART_RIGHT_LEG = 5;
    public static final int PART_LEFT_LEG = 6;

    private static final Map<String, Optional<ResourceLocation>> TX_RESOLVE_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Optional<TxJsonSpec>> TX_JSON_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Optional<ResourceLocation>> ITEM_ICON_CACHE = new ConcurrentHashMap<>();

    private record TxGetter(String name, JSObject keyFunc, String fallbackValue) {}

    private static final class TxJsonSpec {
        final String textureTemplate;
        final Map<String, String> vars;
        final List<TxGetter> getters;

        TxJsonSpec(String textureTemplate, Map<String, String> vars, List<TxGetter> getters) {
            this.textureTemplate = textureTemplate;
            this.vars = vars;
            this.getters = getters;
        }

        String evaluate(LivingEntity entity) {
            if (textureTemplate == null || textureTemplate.isEmpty()) return null;
            String out = textureTemplate;
            for (Map.Entry<String, String> v : vars.entrySet()) {
                out = out.replace("<" + v.getKey() + ">", v.getValue());
            }
            if (!getters.isEmpty()) {
                JSEntity jsEnt = entity != null ? JSEntity.wrap(entity) : null;
                for (TxGetter g : getters) {
                    String val = g.fallbackValue();
                    if (jsEnt != null && g.keyFunc() != null) {
                        try {
                            Object r = g.keyFunc().call(null, jsEnt);
                            if (r != null) {
                                if (r instanceof Double d) {
                                    if (d == Math.rint(d) && Double.isFinite(d)) {
                                        val = String.valueOf((int) d.doubleValue());
                                    } else {
                                        val = String.valueOf(r);
                                    }
                                } else {
                                    val = String.valueOf(r);
                                }
                            }
                        } catch (Throwable ignored) {}
                    }
                    if (val != null) {
                        out = out.replace("<" + g.name() + ">", val);
                    }
                }
            }
            return out;
        }
    }

    public final String id;
    public final Map<String, String> textures = new LinkedHashMap<>();
    // [slot 0..3][part 0..6]
    public final boolean[][] showModel = new boolean[4][7];
    public final boolean[] fixHatLayer = new boolean[4];
    public final String[] itemIcons = new String[4];

    private JSObject textureFunc;
    private JSObject lightsFunc;
    private JSObject renderFunc;

    public final Map<String, JSRendererProxies.JSResource> animations = new LinkedHashMap<>();
    public final Map<String, String> animationEvents = new LinkedHashMap<>();
    public final List<JSRendererProxies.JSEffect> effects = new ArrayList<>();
    public final Map<String, JSRendererProxies.JSProperty> properties = new LinkedHashMap<>();
    public final List<JSRendererProxies.JSProperty> trailProperties = new ArrayList<>();

    private List<JSRendererProxies.JSResource> sortedAnimations;

    public HeroRendererSpec(String id) {
        this.id = id;
        showModel[0][PART_HEAD] = true;
        showModel[0][PART_HEADWEAR] = true;
        showModel[1][PART_BODY] = true;
        showModel[1][PART_RIGHT_ARM] = true;
        showModel[1][PART_LEFT_ARM] = true;
        showModel[2][PART_BODY] = true;
        showModel[2][PART_RIGHT_LEG] = true;
        showModel[2][PART_LEFT_LEG] = true;
        showModel[3][PART_RIGHT_LEG] = true;
        showModel[3][PART_LEFT_LEG] = true;
    }

    // --- Methods invoked directly by JS renderer scripts ---

    public void setTexture(Object fn) {
        if (fn instanceof JSObject js && js.isFunction()) {
            this.textureFunc = js;
        }
    }

    public void setLights(Object fn) {
        if (fn instanceof JSObject js && js.isFunction()) {
            this.lightsFunc = js;
        }
    }

    public void setRenderFunc(Object fn) {
        if (fn instanceof JSObject js && js.isFunction()) {
            this.renderFunc = js;
        }
    }

    public boolean hasRenderFunc() {
        return this.renderFunc != null;
    }

    public void setItemIcons(Object... icons) {
        if (icons == null) return;
        for (int i = 0; i < Math.min(4, icons.length); i++) {
            if (icons[i] != null) {
                this.itemIcons[i] = String.valueOf(icons[i]);
            }
        }
    }

    public void setItemIcon(Object... args) {
        if (args == null || args.length < 2 || args[0] == null || args[1] == null) return;
        int slot = (args[0] instanceof Number n) ? n.intValue() : slotIndex(String.valueOf(args[0]));
        if (slot >= 0 && slot < 4) {
            this.itemIcons[slot] = String.valueOf(args[1]);
        }
    }

    public void showModel(String slotName, String... parts) {
        int slot = slotIndex(slotName);
        if (slot < 0) return;
        Arrays.fill(showModel[slot], false);
        if (parts != null) {
            for (String p : parts) {
                int pi = partIndex(p);
                if (pi >= 0) showModel[slot][pi] = true;
            }
        }
    }

    public void fixHatLayer(String... slots) {
        if (slots == null) return;
        for (String s : slots) {
            int idx = slotIndex(s);
            if (idx >= 0) fixHatLayer[idx] = true;
        }
    }

    public JSRendererProxies.JSResource createResource(String type, String key) {
        return new JSRendererProxies.JSResource(type, key);
    }

    public void unbindResource(Object resource) {}

    public JSRendererProxies.JSEffect createEffect(String type) {
        JSRendererProxies.JSEffect e = new JSRendererProxies.JSEffect(type);
        effects.add(e);
        return e;
    }

    public JSRendererProxies.JSProperty bindProperty(String type) {
        JSRendererProxies.JSProperty p = new JSRendererProxies.JSProperty(type);
        properties.put(type.toLowerCase(Locale.ROOT), p);
        if ("fiskheroes:trail".equalsIgnoreCase(type)) {
            trailProperties.add(p);
        }
        return p;
    }

    public void addCustomAnimation(String key, Object anim) {
        if (anim instanceof JSRendererProxies.JSResource res) {
            animations.put(key, res);
            sortedAnimations = null;
        } else if (anim instanceof String s) {
            animations.put(key, new JSRendererProxies.JSResource("ANIMATION", s));
            sortedAnimations = null;
        }
    }

    public void removeCustomAnimation(String key) {
        animations.remove(key);
        sortedAnimations = null;
    }

    public void reprioritizeDefaultAnimation(String key, double priority) {}

    public void addAnimationEvent(String key, Object event) {
        if (key == null || event == null) return;
        String normKey = key.toUpperCase(Locale.ROOT);
        if (event instanceof JSRendererProxies.JSResource res) {
            if (res.key != null && !res.key.isEmpty()) {
                animationEvents.put(normKey, res.key);
            } else if (!res.eventAnimKeys.isEmpty()) {
                animationEvents.put(normKey, res.eventAnimKeys.get(0));
            }
        } else if (event instanceof String s && !s.isEmpty()) {
            animationEvents.put(normKey, s);
        }
    }

    // --- Runtime queries used by HeroSuitLayer, HeroEffectsLayer, FskModelRunner ---

    public void invokeRender(LivingEntity entity, String renderLayer, boolean isFirstPersonArm) {
        for (JSRendererProxies.JSEffect e : effects) {
            e.resetRenderState();
        }
        if (renderFunc == null || entity == null) return;
        try {
            renderFunc.call(null, JSEntity.wrap(entity), renderLayer, isFirstPersonArm);
        } catch (Throwable ignored) {}
    }

    public ResourceLocation resolveBaseTexture(LivingEntity entity, int slotIndex) {
        String slotName = SLOT_NAMES[Math.max(0, Math.min(3, slotIndex))];
        String key = null;
        if (textureFunc != null) {
            try {
                Object res = textureFunc.call(null, JSEntity.wrap(entity), slotName);
                if (res != null) key = String.valueOf(res);
            } catch (Throwable ignored) {}
        }
        if (key == null || "null".equals(key)) {
            key = slotIndex == 2 ? "layer2" : "layer1";
        }
        ResourceLocation resolved = resolveTextureKey(key, entity);
        if (resolved != null) return resolved;

        for (String fallbackKey : new String[]{"base", "layer1", "layer2", "jacket", "suit", "reactor", "chestplate"}) {
            ResourceLocation fb = resolveTextureKey(fallbackKey, entity);
            if (fb != null) return fb;
        }
        for (String anyKey : textures.keySet()) {
            if (!anyKey.contains("light") && !anyKey.contains("cape") && !anyKey.contains("wing") && !anyKey.contains("mask")) {
                ResourceLocation fb = resolveTextureKey(anyKey, entity);
                if (fb != null) return fb;
            }
        }
        return null;
    }

    public ResourceLocation resolveLightsTexture(LivingEntity entity, int slotIndex) {
        if (lightsFunc == null) return null;
        String slotName = SLOT_NAMES[Math.max(0, Math.min(3, slotIndex))];
        try {
            Object res = lightsFunc.call(null, JSEntity.wrap(entity), slotName);
            if (res == null || "null".equals(String.valueOf(res))) return null;
            return resolveTextureKey(String.valueOf(res), entity);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public ResourceLocation resolveTextureKey(String key) {
        return resolveTextureKey(key, null);
    }

    public ResourceLocation resolveTextureKey(String key, LivingEntity entity) {
        if (key == null || key.isEmpty() || "null".equals(key)) return null;
        String raw = textures.getOrDefault(key, key);
        if (raw == null || raw.isEmpty() || "null".equals(raw)) return null;
        return resolveTexturePath(raw, entity);
    }

    public ResourceLocation resolveCapeTexture() {
        return resolveCapeTexture(null);
    }

    public ResourceLocation resolveCapeTexture(LivingEntity entity) {
        for (JSRendererProxies.JSEffect e : effects) {
            if ("fiskheroes:cape".equals(e.type) && e.texture.baseKey != null) {
                ResourceLocation rl = resolveTextureKey(e.texture.baseKey, entity);
                if (rl != null) return rl;
            }
        }
        if (textures.containsKey("cape")) {
            return resolveTextureKey("cape", entity);
        }
        return null;
    }

    public ResourceLocation resolveWingsTexture() {
        return resolveWingsTexture(null);
    }

    public ResourceLocation resolveWingsTexture(LivingEntity entity) {
        for (JSRendererProxies.JSEffect e : effects) {
            if (("fiskheroes:wingsuit".equals(e.type) || "fiskheroes:wings".equals(e.type)) && e.texture.baseKey != null) {
                ResourceLocation rl = resolveTextureKey(e.texture.baseKey, entity);
                if (rl != null) return rl;
            }
        }
        if (textures.containsKey("web_wings")) return resolveTextureKey("web_wings", entity);
        if (textures.containsKey("wings")) return resolveTextureKey("wings", entity);
        return null;
    }

    public int getBeamColor(String propName, int defaultRgb) {
        JSRendererProxies.JSProperty prop = properties.get(FiskHeroes.namespace(propName).toLowerCase(Locale.ROOT));
        if (prop != null && prop.color.value != 0xFFFFFF) {
            return prop.color.value;
        }
        return defaultRgb;
    }

    public int getSpellColor(int defaultRgb) {
        JSRendererProxies.JSProperty prop = properties.get("fiskheroes:spellcasting");
        if (prop != null) {
            if (prop.colorGeneric.value != 0xFFFFFF) return prop.colorGeneric.value;
            if (prop.color.value != 0xFFFFFF) return prop.color.value;
        }
        return defaultRgb;
    }

    public int getEquipmentWheelColor(int defaultRgb) {
        JSRendererProxies.JSProperty prop = properties.get("fiskheroes:equipment_wheel");
        if (prop != null && prop.color.value != 0xFFFFFF) {
            return prop.color.value;
        }
        return defaultRgb;
    }

    public String getTrailType() {
        JSRendererProxies.JSProperty prop = properties.get("fiskheroes:trail");
        return prop != null ? prop.trailKey : null;
    }

    public String getDefaultTrailKey() {
        for (JSRendererProxies.JSProperty prop : trailProperties) {
            if (prop.trailKey != null && !prop.trailKey.isEmpty()) {
                return prop.trailKey;
            }
        }
        return getTrailType();
    }

    public String resolveActiveTrailKey(LivingEntity entity) {
        if (trailProperties.isEmpty()) return null;
        JSEntity jsEnt = JSEntity.wrap(entity);
        for (int i = trailProperties.size() - 1; i >= 0; i--) {
            JSRendererProxies.JSProperty prop = trailProperties.get(i);
            if (prop.trailKey == null || prop.trailKey.isEmpty()) continue;
            if (prop.conditionFunc == null) {
                return prop.trailKey;
            }
            try {
                Object res = prop.conditionFunc.call(null, jsEnt);
                if (Boolean.TRUE.equals(res)) {
                    return prop.trailKey;
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    public List<JSRendererProxies.JSResource> getSortedAnimations() {
        if (sortedAnimations == null) {
            List<JSRendererProxies.JSResource> list = new ArrayList<>(animations.values());
            list.sort(Comparator.comparingDouble(a -> a.priority));
            sortedAnimations = Collections.unmodifiableList(list);
        }
        return sortedAnimations;
    }

    public static ResourceLocation resolveTexturePath(String rawPath) {
        return resolveTexturePath(rawPath, null);
    }

    public static ResourceLocation resolveTexturePath(String rawPath, LivingEntity entity) {
        if (rawPath == null || rawPath.isEmpty()) return null;
        String lower = rawPath.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".tx.json")) {
            TxJsonSpec txSpec = getTxJsonSpec(lower);
            if (txSpec != null) {
                String evaluated = txSpec.evaluate(entity);
                if (evaluated != null && !evaluated.isEmpty() && !evaluated.equalsIgnoreCase(rawPath)) {
                    ResourceLocation res = resolveTexturePath(evaluated, entity);
                    if (res != null) return res;
                }
            }
            String stripped = lower.substring(0, lower.length() - ".tx.json".length());
            return resolveStaticPng(stripped);
        }
        return resolveStaticPng(lower);
    }

    private static TxJsonSpec getTxJsonSpec(String rawLower) {
        return TX_JSON_CACHE.computeIfAbsent(rawLower, path -> {
            String nsPath = FiskHeroes.namespace(path);
            int colon = nsPath.indexOf(':');
            String domain = nsPath.substring(0, colon);
            String p = nsPath.substring(colon + 1);

            String jsonText = null;
            String[] candidatePaths = p.startsWith("textures/")
                    ? new String[]{p}
                    : new String[]{"textures/heroes/" + p, "textures/" + p, "textures/fisktag/" + p};
            for (String cand : candidatePaths) {
                jsonText = HeroPackResourceIndex.INSTANCE.readString(domain, cand);
                if (jsonText != null) break;
            }
            if (jsonText == null) return Optional.empty();

            try {
                JsonObject obj = JsonParser.parseString(HeroPackResourceIndex.stripBom(jsonText)).getAsJsonObject();
                String template = null;
                if (obj.has("texture")) {
                    JsonElement texEl = obj.get("texture");
                    if (texEl.isJsonPrimitive()) {
                        template = texEl.getAsString();
                    } else if (texEl.isJsonObject()) {
                        JsonObject texObj = texEl.getAsJsonObject();
                        if (texObj.has("in") && texObj.get("in").isJsonPrimitive()) {
                            template = texObj.get("in").getAsString();
                        }
                    }
                }
                Map<String, String> vars = new LinkedHashMap<>();
                if (obj.has("vars") && obj.get("vars").isJsonObject()) {
                    for (Map.Entry<String, JsonElement> e : obj.getAsJsonObject("vars").entrySet()) {
                        if (e.getValue().isJsonPrimitive()) {
                            vars.put(e.getKey(), e.getValue().getAsString());
                        }
                    }
                }
                List<TxGetter> getters = new ArrayList<>();
                if (obj.has("getters") && obj.get("getters").isJsonObject()) {
                    for (Map.Entry<String, JsonElement> e : obj.getAsJsonObject("getters").entrySet()) {
                        if (!e.getValue().isJsonObject()) continue;
                        JsonObject gObj = e.getValue().getAsJsonObject();
                        String gName = e.getKey();
                        String fallback = "0";
                        if (gObj.has("values")) {
                            JsonElement vEl = gObj.get("values");
                            if (vEl.isJsonArray() && vEl.getAsJsonArray().size() > 0) {
                                fallback = vEl.getAsJsonArray().get(0).getAsString();
                            } else if (vEl.isJsonObject() && vEl.getAsJsonObject().has("min")) {
                                fallback = vEl.getAsJsonObject().get("min").getAsString();
                            }
                        }
                        JSObject fn = null;
                        if (gObj.has("key") && gObj.get("key").isJsonPrimitive()) {
                            String keyExpr = gObj.get("key").getAsString();
                            try {
                                CompiledScript cs = JSExecutor.compile("function _g(entity){return (" + keyExpr + ");} _g;");
                                Object fnObj = cs.eval(JSExecutor.createBindings());
                                if (fnObj instanceof JSObject js && js.isFunction()) {
                                    fn = js;
                                }
                            } catch (Throwable ignored) {}
                        }
                        getters.add(new TxGetter(gName, fn, fallback));
                    }
                }
                if (template != null) {
                    return Optional.of(new TxJsonSpec(template, vars, getters));
                }
            } catch (Throwable ignored) {}
            return Optional.empty();
        }).orElse(null);
    }

    private static ResourceLocation resolveStaticPng(String rawLower) {
        return TX_RESOLVE_CACHE.computeIfAbsent(rawLower, path -> {
            String nsPath = FiskHeroes.namespace(path);
            int colon = nsPath.indexOf(':');
            String domain = nsPath.substring(0, colon);
            String p = nsPath.substring(colon + 1);
            String png = p.endsWith(".png") ? p : p + ".png";

            String[] candidates = png.startsWith("textures/")
                    ? new String[]{png}
                    : new String[]{"textures/heroes/" + png, "textures/" + png, "textures/fisktag/" + png};
            for (String cand : candidates) {
                if (HeroPackResourceIndex.INSTANCE.exists(domain, cand)) {
                    return Optional.of(ResourceLocation.fromNamespaceAndPath(domain, cand));
                }
            }
            return Optional.empty();
        }).orElse(null);
    }

    public static ResourceLocation resolveItemIcon(HeroIteration iter, HeroRendererSpec spec, int slotIndex) {
        if (iter == null || slotIndex < 0 || slotIndex > 3) return null;
        String specId = spec != null ? spec.id : "";
        String cacheKey = iter.getName() + "|" + specId + "|" + slotIndex;
        return ITEM_ICON_CACHE.computeIfAbsent(cacheKey, k -> {
            String iterPath = iter.getRegistryName().getPath().toLowerCase(Locale.ROOT);
            String heroPath = iter.hero.getPath().toLowerCase(Locale.ROOT);

            List<String> candidates = new ArrayList<>();
            if (spec != null && spec.itemIcons[slotIndex] != null && !spec.itemIcons[slotIndex].isEmpty()) {
                String pat = spec.itemIcons[slotIndex].trim();
                if (pat.contains("%s")) {
                    candidates.add(pat.replace("%s", iterPath));
                    if (!heroPath.equals(iterPath)) {
                        candidates.add(pat.replace("%s", heroPath));
                    }
                } else {
                    candidates.add(pat);
                }
            }
            candidates.add(iterPath + "_" + slotIndex);
            candidates.add(iterPath + "/" + slotIndex);
            if (!heroPath.equals(iterPath)) {
                candidates.add(heroPath + "_" + slotIndex);
                candidates.add(heroPath + "/" + slotIndex);
            }

            List<String> defaultDomains = new ArrayList<>();
            if (spec != null && spec.id != null) {
                int c = spec.id.indexOf(':');
                if (c > 0) defaultDomains.add(spec.id.substring(0, c).toLowerCase(Locale.ROOT));
            }
            String iterDomain = iter.getDomain().toLowerCase(Locale.ROOT);
            String heroDomain = iter.hero.getDomain().toLowerCase(Locale.ROOT);
            if (!defaultDomains.contains(iterDomain)) defaultDomains.add(iterDomain);
            if (!defaultDomains.contains(heroDomain)) defaultDomains.add(heroDomain);
            if (!defaultDomains.contains("fiskheroes")) defaultDomains.add("fiskheroes");

            for (String rawCand : candidates) {
                String cand = rawCand.trim().toLowerCase(Locale.ROOT).replace('\\', '/');
                if (cand.endsWith(".png")) cand = cand.substring(0, cand.length() - 4);
                if (cand.isEmpty() || "null".equals(cand)) continue;

                List<String> domainsToTry;
                String p;
                int colon = cand.indexOf(':');
                if (colon > 0) {
                    domainsToTry = List.of(cand.substring(0, colon));
                    p = cand.substring(colon + 1);
                } else {
                    domainsToTry = defaultDomains;
                    p = cand;
                }

                String[] pathTemplates = p.startsWith("textures/")
                        ? new String[]{p + ".png"}
                        : new String[]{
                                "textures/items/heroes/" + p + ".png",
                                "textures/item/heroes/" + p + ".png",
                                "textures/items/" + p + ".png"
                        };

                for (String domain : domainsToTry) {
                    for (String relPath : pathTemplates) {
                        if (HeroPackResourceIndex.INSTANCE.exists(domain, relPath)) {
                            return Optional.of(ResourceLocation.fromNamespaceAndPath(domain, relPath));
                        }
                    }
                }
            }
            return Optional.empty();
        }).orElse(null);
    }

    public static void clearCache() {
        TX_RESOLVE_CACHE.clear();
        TX_JSON_CACHE.clear();
        ITEM_ICON_CACHE.clear();
    }

    public static int slotIndex(String slotName) {
        if (slotName == null) return -1;
        return switch (slotName.toUpperCase(Locale.ROOT)) {
            case "HELMET" -> 0;
            case "CHESTPLATE" -> 1;
            case "LEGGINGS" -> 2;
            case "BOOTS" -> 3;
            default -> -1;
        };
    }

    public static int partIndex(String partName) {
        if (partName == null) return -1;
        return switch (partName) {
            case "head" -> PART_HEAD;
            case "headwear" -> PART_HEADWEAR;
            case "body" -> PART_BODY;
            case "rightArm" -> PART_RIGHT_ARM;
            case "leftArm" -> PART_LEFT_ARM;
            case "rightLeg" -> PART_RIGHT_LEG;
            case "leftLeg" -> PART_LEFT_LEG;
            default -> -1;
        };
    }
}
