package com.fiskmods.heroes.client.render.hero;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.fiskmods.heroes.pack.js.JSExecutor;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.openjdk.nashorn.api.scripting.JSObject;

import javax.script.CompiledScript;
import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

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
    private static final Map<String, Optional<ResourceLocation>> TX_GENERATED_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Optional<ResourceLocation>> ITEM_ICON_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Optional<IconAnimMeta>> ICON_META_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Optional<IconAnimMeta>> ITEM_ICON_META_CACHE = new ConcurrentHashMap<>();
    private static final float[] FULL_UV = {0.0F, 1.0F};
    private static final Pattern DATAVAR_KEY_PATTERN = Pattern.compile("^[a-z0-9_.-]+:[a-z0-9_./-]+$");

    public record AnimatedIconSlice(ResourceLocation texture, float v0, float v1) {}
    private record IconAnimMeta(ResourceLocation texture, int frameCount, int frametime, int[] frames, int[] frameDurations, int totalTicks) {
        AnimatedIconSlice sample(float ageInTicks) {
            return sampleAtTick((long) Math.max(0.0F, ageInTicks));
        }

        AnimatedIconSlice sampleAtTick(long tick) {
            if (frameCount <= 1) return new AnimatedIconSlice(texture, 0.0F, 1.0F);
            int frameIdx;
            if (frames != null && frames.length > 0 && frameDurations != null && frameDurations.length == frames.length && totalTicks > 0) {
                long t = Math.floorMod(tick, totalTicks);
                long acc = 0;
                int chosen = frames[0];
                for (int i = 0; i < frames.length; i++) {
                    acc += frameDurations[i];
                    if (t < acc) {
                        chosen = frames[i];
                        break;
                    }
                }
                frameIdx = Mth.clamp(chosen, 0, frameCount - 1);
            } else {
                int ft = Math.max(1, frametime);
                int seqLen = (frames != null && frames.length > 0) ? frames.length : frameCount;
                int step = Math.floorMod((int) (tick / ft), seqLen);
                frameIdx = (frames != null && frames.length > 0)
                        ? Mth.clamp(frames[step], 0, frameCount - 1)
                        : step;
            }
            float v0 = (float) frameIdx / (float) frameCount;
            float v1 = (float) (frameIdx + 1) / (float) frameCount;
            return new AnimatedIconSlice(texture, v0, v1);
        }
    }

    private record TxTransform(String operation, String supplyTemplate) {}

    private record TxGetter(String name, JSObject keyFunc, String dataVarKey, List<String> valueList,
                            String fallbackValue, boolean hasRange, double rangeMin, double rangeMax) {}

    private static final class TxJsonSpec {
        final String textureTemplate;
        final String outTemplate;
        final List<TxTransform> transforms;
        final Map<String, String> vars;
        final List<TxGetter> getters;

        TxJsonSpec(String textureTemplate, String outTemplate, List<TxTransform> transforms,
                   Map<String, String> vars, List<TxGetter> getters) {
            this.textureTemplate = textureTemplate;
            this.outTemplate = outTemplate;
            this.transforms = transforms;
            this.vars = vars;
            this.getters = getters;
        }

        private String substitute(String template, Map<String, String> getterVals) {
            if (template == null || template.isEmpty()) return null;
            String out = template;
            for (Map.Entry<String, String> v : vars.entrySet()) {
                out = out.replace("<" + v.getKey() + ">", v.getValue());
            }
            for (Map.Entry<String, String> gv : getterVals.entrySet()) {
                if (gv.getValue() != null) {
                    out = out.replace("<" + gv.getKey() + ">", gv.getValue());
                }
            }
            return out;
        }

        Map<String, String> evaluateGetters(LivingEntity entity) {
            Map<String, String> getterVals = new LinkedHashMap<>();
            if (getters.isEmpty()) return getterVals;
            JSEntity jsEnt = entity != null ? JSEntity.wrap(entity) : null;
            HeroEntityData data = entity != null ? entity.getData(ModAttachments.HERO_DATA) : null;
            float pt = JSEntity.getRenderPartialTick();

            for (TxGetter g : getters) {
                String val = g.fallbackValue();
                if (g.dataVarKey() != null && data != null) {
                    try {
                        float f = data.getInterpolatedFloat(g.dataVarKey(), pt);
                        if (!g.valueList().isEmpty()) {
                            int idx = Mth.clamp(Math.round(f * (g.valueList().size() - 1)), 0, g.valueList().size() - 1);
                            val = g.valueList().get(idx);
                        } else {
                            double d = g.hasRange() ? Math.max(g.rangeMin(), Math.min(g.rangeMax(), f)) : f;
                            val = (Double.isFinite(d) && d == Math.rint(d)) ? String.valueOf((long) d) : String.valueOf(d);
                        }
                    } catch (Throwable ignored) {}
                } else if (jsEnt != null && g.keyFunc() != null) {
                    try {
                        Object r = g.keyFunc().call(null, jsEnt);
                        if (r != null) {
                            if (r instanceof Number n) {
                                double d = n.doubleValue();
                                if (g.hasRange() && Double.isFinite(d)) {
                                    d = Math.max(g.rangeMin(), Math.min(g.rangeMax(), d));
                                }
                                if (Double.isFinite(d) && d == Math.rint(d)) {
                                    val = String.valueOf((long) d);
                                } else {
                                    val = String.valueOf(d);
                                }
                            } else {
                                val = String.valueOf(r);
                            }
                        }
                    } catch (Throwable ignored) {}
                }
                getterVals.put(g.name(), val);
            }
            return getterVals;
        }

        String evaluate(LivingEntity entity) {
            return substitute(textureTemplate, evaluateGetters(entity));
        }

        ResourceLocation evaluateToResource(LivingEntity entity) {
            Map<String, String> getterVals = evaluateGetters(entity);
            String inPath = substitute(textureTemplate, getterVals);
            if (inPath == null || inPath.isEmpty()) return null;
            String inLower = inPath.toLowerCase(Locale.ROOT);
            if ("null".equals(inLower) || inLower.endsWith(":null")) return null;
            if (transforms.isEmpty()) {
                return resolveStaticPng(inLower);
            }
            String outKey = substitute(outTemplate, getterVals);
            if (outKey == null || outKey.isEmpty()) {
                StringBuilder sb = new StringBuilder(inPath);
                for (TxTransform t : transforms) {
                    sb.append('|').append(t.operation()).append(':').append(substitute(t.supplyTemplate(), getterVals));
                }
                outKey = sb.toString();
            }
            String cacheKey = outKey.toLowerCase(Locale.ROOT);
            Optional<ResourceLocation> cached = TX_GENERATED_CACHE.get(cacheKey);
            if (cached != null) {
                return cached.orElse(null);
            }
            List<TxTransform> resolvedTransforms = new ArrayList<>(transforms.size());
            for (TxTransform t : transforms) {
                resolvedTransforms.add(new TxTransform(t.operation(), substitute(t.supplyTemplate(), getterVals)));
            }
            ResourceLocation generated = TxDynamicTextureHelper.generate(cacheKey, inPath, resolvedTransforms);
            if (generated != null) {
                TX_GENERATED_CACHE.put(cacheKey, Optional.of(generated));
                return generated;
            }
            ResourceLocation fallbackIn = resolveStaticPng(inPath.toLowerCase(Locale.ROOT));
            TX_GENERATED_CACHE.put(cacheKey, Optional.ofNullable(fallbackIn));
            return fallbackIn;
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

    public record BeamOriginSpec(double x, double y, double z, int color, float radius) {}
    public record BeamOriginSpecEx(double x, double y, double z, int color, float radius,
                                   String anchor, double fpX, double fpY, double fpZ, boolean hasFirstPerson) {}

    public final Map<String, JSRendererProxies.JSResource> animations = new LinkedHashMap<>();
    private final Map<String, Double> defaultAnimPriorities = new LinkedHashMap<>();
    public final Map<String, String> animationEvents = new LinkedHashMap<>();
    public final List<JSRendererProxies.JSEffect> effects = new ArrayList<>();
    public final List<JSRendererProxies.EffectSnapshot> renderQueue = new ArrayList<>();
    public final Map<String, JSRendererProxies.JSProperty> properties = new LinkedHashMap<>();
    public final Map<String, List<JSRendererProxies.JSProperty>> propertiesByType = new LinkedHashMap<>();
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

    public boolean hasTextureFunc() {
        return this.textureFunc != null;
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
        String key = type.toLowerCase(Locale.ROOT);
        properties.put(key, p);
        propertiesByType.computeIfAbsent(key, k -> new ArrayList<>()).add(p);
        if ("fiskheroes:trail".equalsIgnoreCase(type)) {
            trailProperties.add(p);
        }
        return p;
    }

    public List<JSRendererProxies.JSProperty> getPropertiesByType(String type) {
        if (type == null || type.isEmpty()) return Collections.emptyList();
        String key = FiskHeroes.namespace(type).toLowerCase(Locale.ROOT);
        List<JSRendererProxies.JSProperty> list = propertiesByType.get(key);
        return list != null ? Collections.unmodifiableList(list) : Collections.emptyList();
    }

    public void addCustomAnimation(String key, Object anim) {
        JSRendererProxies.JSResource res = null;
        if (anim instanceof JSRendererProxies.JSResource r) {
            res = r;
        } else if (anim instanceof String s) {
            res = new JSRendererProxies.JSResource("ANIMATION", s);
        }
        if (res != null) {
            Double overrideP = findDefaultAnimPriority(key);
            if (overrideP != null && res.priority == 0.0) {
                res.priority = overrideP;
            }
            animations.put(key, res);
            sortedAnimations = null;
        }
    }

    public void removeCustomAnimation(String key) {
        animations.remove(key);
        sortedAnimations = null;
    }

    public void reprioritizeDefaultAnimation(String key, double priority) {
        if (key == null || key.isEmpty()) return;
        String upper = key.toUpperCase(Locale.ROOT);
        defaultAnimPriorities.put(upper, priority);
        for (Map.Entry<String, JSRendererProxies.JSResource> entry : animations.entrySet()) {
            String ek = entry.getKey().toUpperCase(Locale.ROOT);
            if (ek.equals(upper) || ek.equals("BASIC." + upper) || ek.endsWith("." + upper)) {
                entry.getValue().priority = priority;
            }
        }
        sortedAnimations = null;
    }

    private Double findDefaultAnimPriority(String key) {
        if (key == null || defaultAnimPriorities.isEmpty()) return null;
        String upper = key.toUpperCase(Locale.ROOT);
        Double exact = defaultAnimPriorities.get(upper);
        if (exact != null) return exact;
        int dot = upper.lastIndexOf('.');
        if (dot >= 0 && dot + 1 < upper.length()) {
            return defaultAnimPriorities.get(upper.substring(dot + 1));
        }
        return null;
    }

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
        renderQueue.clear();
        for (JSRendererProxies.JSEffect e : effects) {
            e.resetRenderState();
            e.renderQueueRef = renderQueue;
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
                // Honor an explicit null return from JS setTexture (do NOT fall back to layer1/layer2!)
                if (res == null || "null".equals(String.valueOf(res))) {
                    return null;
                }
                key = String.valueOf(res);
            } catch (Throwable ignored) {
                return null;
            }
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
        if (raw == null || raw.isEmpty() || "null".equals(raw) || raw.toLowerCase(Locale.ROOT).endsWith(":null")) return null;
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
        if (prop != null && (prop.color.set || prop.color.value != 0xFFFFFF)) {
            return prop.color.value;
        }
        return defaultRgb;
    }

    public String getBeamAnchor(String propName, String fallback) {
        if (propName == null || propName.isEmpty()) return fallback;
        List<JSRendererProxies.JSProperty> props = getPropertiesByType(propName);
        for (int i = props.size() - 1; i >= 0; i--) {
            JSRendererProxies.JSProperty prop = props.get(i);
            if (prop.anchor != null && prop.anchor.part != null && !prop.anchor.part.isEmpty()) {
                return prop.anchor.part;
            }
        }
        return fallback;
    }

    public List<BeamOriginSpecEx> getBeamConstellationEx(String propName) {
        if (propName == null || propName.isEmpty()) return Collections.emptyList();
        List<JSRendererProxies.JSProperty> props = getPropertiesByType(propName);
        if (props.isEmpty()) return Collections.emptyList();
        int fallbackRgb = getBeamColor(propName, 0xFFC462);
        for (int i = props.size() - 1; i >= 0; i--) {
            JSRendererProxies.JSProperty prop = props.get(i);
            int rgb = (prop.color.set || prop.color.value != 0xFFFFFF) ? prop.color.value : fallbackRgb;
            if (prop.constellationResource != null && !prop.constellationResource.beamEntries.isEmpty()) {
                List<BeamOriginSpecEx> out = new ArrayList<>(prop.constellationResource.beamEntries.size());
                for (JSRendererProxies.BeamEntry be : prop.constellationResource.beamEntries) {
                    float radius = (float) Math.max(0.015, Math.max(be.sx(), be.sy()) * 0.03);
                    double fpX = be.hasFirstPerson() ? be.firstPerson()[0] / 16.0 : 0.0;
                    double fpY = be.hasFirstPerson() ? be.firstPerson()[1] / 16.0 : 0.0;
                    double fpZ = be.hasFirstPerson() ? be.firstPerson()[2] / 16.0 : 0.0;
                    out.add(new BeamOriginSpecEx(be.ox() / 16.0, be.oy() / 16.0, be.oz() / 16.0,
                            rgb, radius, be.anchor(), fpX, fpY, fpZ, be.hasFirstPerson()));
                }
                return out;
            }
            if (prop.constellationKey != null && !prop.constellationKey.isEmpty()) {
                List<BeamOriginSpecEx> jsonSpecs = loadBeamConstellationJsonEx(prop.constellationKey, rgb);
                if (!jsonSpecs.isEmpty()) return jsonSpecs;
            }
        }
        return Collections.emptyList();
    }

    private static List<BeamOriginSpecEx> loadBeamConstellationJsonEx(String rawKey, int rgb) {
        try {
            String ns = FiskHeroes.namespace(rawKey.toLowerCase(Locale.ROOT));
            int colon = ns.indexOf(':');
            String domain = ns.substring(0, colon);
            String p = ns.substring(colon + 1);
            String[] candidates = p.endsWith(".json")
                    ? new String[]{p}
                    : new String[]{"renderers/beams/" + p + ".json", "models/beams/" + p + ".json", p + ".json"};
            String json = null;
            for (String cand : candidates) {
                json = HeroPackResourceIndex.INSTANCE.readString(domain, cand);
                if (json != null) break;
            }
            if (json == null) return Collections.emptyList();
            JsonObject obj = JsonParser.parseString(HeroPackResourceIndex.stripBom(json)).getAsJsonObject();
            if (!obj.has("beams") || !obj.get("beams").isJsonArray()) return Collections.emptyList();
            List<BeamOriginSpecEx> out = new ArrayList<>();
            for (JsonElement el : obj.getAsJsonArray("beams")) {
                if (!el.isJsonObject()) continue;
                JsonObject b = el.getAsJsonObject();
                double ox = 0, oy = 0, oz = 0;
                if (b.has("offset") && b.get("offset").isJsonArray()) {
                    var arr = b.getAsJsonArray("offset");
                    if (arr.size() > 0) ox = arr.get(0).getAsDouble();
                    if (arr.size() > 1) oy = arr.get(1).getAsDouble();
                    if (arr.size() > 2) oz = arr.get(2).getAsDouble();
                }
                double fpX = 0, fpY = 0, fpZ = 0;
                boolean hasFp = false;
                if (b.has("firstPerson") && b.get("firstPerson").isJsonArray()) {
                    var arr = b.getAsJsonArray("firstPerson");
                    if (arr.size() >= 3) {
                        fpX = arr.get(0).getAsDouble() / 16.0;
                        fpY = arr.get(1).getAsDouble() / 16.0;
                        fpZ = arr.get(2).getAsDouble() / 16.0;
                        hasFp = true;
                    }
                }
                String anchor = b.has("anchor") && b.get("anchor").isJsonPrimitive()
                        ? b.get("anchor").getAsString() : null;
                float radius = 0.055F;
                if (b.has("size") && b.get("size").isJsonArray()) {
                    var arr = b.getAsJsonArray("size");
                    if (arr.size() > 0) radius = (float) Math.max(0.015, arr.get(0).getAsDouble() * 0.03);
                }
                out.add(new BeamOriginSpecEx(ox / 16.0, oy / 16.0, oz / 16.0, rgb, radius, anchor, fpX, fpY, fpZ, hasFp));
            }
            return out;
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    public List<BeamOriginSpec> getBeamConstellation(String propName) {
        if (propName == null || propName.isEmpty()) return Collections.emptyList();
        List<JSRendererProxies.JSProperty> props = getPropertiesByType(propName);
        if (props.isEmpty()) return Collections.emptyList();
        int fallbackRgb = getBeamColor(propName, 0xFFC462);
        for (int i = props.size() - 1; i >= 0; i--) {
            JSRendererProxies.JSProperty prop = props.get(i);
            int rgb = (prop.color.set || prop.color.value != 0xFFFFFF) ? prop.color.value : fallbackRgb;
            if (prop.constellationResource != null && !prop.constellationResource.beamOffsets.isEmpty()) {
                List<BeamOriginSpec> out = new ArrayList<>(prop.constellationResource.beamOffsets.size());
                for (double[] off : prop.constellationResource.beamOffsets) {
                    float radius = (float) Math.max(0.015, Math.max(off[3], off[4]) * 0.03);
                    out.add(new BeamOriginSpec(off[0] / 16.0, off[1] / 16.0, off[2] / 16.0, rgb, radius));
                }
                return out;
            }
            if (prop.constellationKey != null && !prop.constellationKey.isEmpty()) {
                List<BeamOriginSpec> jsonSpecs = loadBeamConstellationJson(prop.constellationKey, rgb);
                if (!jsonSpecs.isEmpty()) return jsonSpecs;
            }
        }
        return Collections.emptyList();
    }

    private static List<BeamOriginSpec> loadBeamConstellationJson(String rawKey, int rgb) {
        try {
            String ns = FiskHeroes.namespace(rawKey.toLowerCase(Locale.ROOT));
            int colon = ns.indexOf(':');
            String domain = ns.substring(0, colon);
            String p = ns.substring(colon + 1);
            String[] candidates = p.endsWith(".json")
                    ? new String[]{p}
                    : new String[]{"renderers/beams/" + p + ".json", "models/beams/" + p + ".json", p + ".json"};
            String json = null;
            for (String cand : candidates) {
                json = HeroPackResourceIndex.INSTANCE.readString(domain, cand);
                if (json != null) break;
            }
            if (json == null) return Collections.emptyList();
            JsonObject obj = JsonParser.parseString(HeroPackResourceIndex.stripBom(json)).getAsJsonObject();
            if (!obj.has("beams") || !obj.get("beams").isJsonArray()) return Collections.emptyList();
            List<BeamOriginSpec> out = new ArrayList<>();
            for (JsonElement el : obj.getAsJsonArray("beams")) {
                if (!el.isJsonObject()) continue;
                JsonObject b = el.getAsJsonObject();
                double ox = 0, oy = 0, oz = 0;
                if (b.has("offset") && b.get("offset").isJsonArray()) {
                    var arr = b.getAsJsonArray("offset");
                    if (arr.size() > 0) ox = arr.get(0).getAsDouble();
                    if (arr.size() > 1) oy = arr.get(1).getAsDouble();
                    if (arr.size() > 2) oz = arr.get(2).getAsDouble();
                }
                float radius = 0.055F;
                if (b.has("size") && b.get("size").isJsonArray()) {
                    var arr = b.getAsJsonArray("size");
                    if (arr.size() > 0) radius = (float) Math.max(0.015, arr.get(0).getAsDouble() * 0.03);
                }
                out.add(new BeamOriginSpec(ox / 16.0, oy / 16.0, oz / 16.0, rgb, radius));
            }
            return out;
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    public boolean hasNightVision(LivingEntity entity) {
        List<JSRendererProxies.JSProperty> props = getPropertiesByType("fiskheroes:night_vision");
        if (props.isEmpty()) return false;
        JSEntity jsEnt = entity != null ? JSEntity.wrap(entity) : null;
        for (JSRendererProxies.JSProperty prop : props) {
            if (prop.conditionFunc != null && jsEnt != null) {
                try {
                    Object res = prop.conditionFunc.call(null, jsEnt);
                    if (Boolean.TRUE.equals(res) || (res instanceof Number n && n.doubleValue() > 0.0)) {
                        return true;
                    }
                } catch (Throwable ignored) {}
            } else if (prop.factor > 0.0 || prop.conditionFunc == null) {
                return true;
            }
        }
        return false;
    }

    public float resolveOpacity(LivingEntity entity, float fallback) {
        return resolveOpacity(entity, "CHESTPLATE", fallback);
    }

    public float resolveOpacity(LivingEntity entity, String renderLayer, float fallback) {
        List<JSRendererProxies.JSProperty> props = getPropertiesByType("fiskheroes:opacity");
        if (props.isEmpty()) return fallback;
        JSEntity jsEnt = entity != null ? JSEntity.wrap(entity) : null;
        String layer = (renderLayer != null && !renderLayer.isEmpty()) ? renderLayer : "CHESTPLATE";
        float result = fallback;
        boolean found = false;
        for (JSRendererProxies.JSProperty prop : props) {
            if (prop.conditionFunc != null) {
                if (jsEnt == null) continue;
                try {
                    Object cond = prop.conditionFunc.call(null, jsEnt);
                    boolean active = Boolean.TRUE.equals(cond)
                            || (cond instanceof Number cn && cn.doubleValue() != 0.0 && !Double.isNaN(cn.doubleValue()));
                    if (!active) continue;
                } catch (Throwable ignored) {
                    continue;
                }
            }
            if (prop.opacityFunc != null && jsEnt != null) {
                try {
                    Object res = prop.opacityFunc.call(null, jsEnt, layer);
                    if (res instanceof Number n) {
                        float val = Mth.clamp(n.floatValue(), 0.0F, 1.0F);
                        result = found ? result * val : val;
                        found = true;
                    }
                } catch (Throwable ignored) {}
            } else {
                float val = Mth.clamp((float) prop.opacity, 0.0F, 1.0F);
                result = found ? result * val : val;
                found = true;
            }
        }
        return found ? result : fallback;
    }

    public float resolveCameraShake(LivingEntity entity) {
        List<JSRendererProxies.JSProperty> props = getPropertiesByType("fiskheroes:camera_shake");
        if (props.isEmpty() || entity == null) return 0.0F;
        JSEntity jsEnt = JSEntity.wrap(entity);
        float maxShake = 0.0F;
        for (JSRendererProxies.JSProperty prop : props) {
            boolean active = true;
            if (prop.conditionFunc != null) {
                try {
                    Object res = prop.conditionFunc.call(null, jsEnt);
                    active = Boolean.TRUE.equals(res);
                } catch (Throwable ignored) {
                    active = false;
                }
            }
            if (!active) continue;
            float factor = (float) Math.max(0.0, prop.factor);
            float intensity = (float) Math.max(0.0, prop.intensity > 0.0 ? prop.intensity : 1.0);
            maxShake = Math.max(maxShake, factor * intensity);
        }
        return maxShake;
    }

    public int resolveWebColor(LivingEntity entity, int fallback) {
        List<JSRendererProxies.JSProperty> props = getPropertiesByType("fiskheroes:webs");
        for (int i = props.size() - 1; i >= 0; i--) {
            JSRendererProxies.JSProperty prop = props.get(i);
            if (prop.color.set || prop.color.value != 0xFFFFFF) {
                return prop.color.value;
            }
        }
        return fallback;
    }

    public int resolveForcefieldColor(LivingEntity entity, int fallback) {
        List<JSRendererProxies.JSProperty> props = getPropertiesByType("fiskheroes:forcefield");
        for (int i = props.size() - 1; i >= 0; i--) {
            JSRendererProxies.JSProperty prop = props.get(i);
            if (prop.colorForcefield.set || prop.colorForcefield.value != 0xFFFFFF) {
                return prop.colorForcefield.value;
            }
            if (prop.color.set || prop.color.value != 0xFFFFFF) {
                return prop.color.value;
            }
        }
        return fallback;
    }

    public JSRendererProxies.JSProperty getForcefieldProperty() {
        List<JSRendererProxies.JSProperty> props = getPropertiesByType("fiskheroes:forcefield");
        return props.isEmpty() ? null : props.get(props.size() - 1);
    }

    public boolean hasForcefield(LivingEntity entity) {
        List<JSRendererProxies.JSProperty> props = getPropertiesByType("fiskheroes:forcefield");
        if (props.isEmpty() || entity == null) return false;
        JSEntity jsEnt = JSEntity.wrap(entity);
        for (JSRendererProxies.JSProperty prop : props) {
            if (prop.conditionFunc != null) {
                try {
                    Object res = prop.conditionFunc.call(null, jsEnt);
                    if (Boolean.TRUE.equals(res)) {
                        if (prop.opacityFunc != null) {
                            Object op = prop.opacityFunc.call(null, jsEnt);
                            if (op instanceof Number n) return n.doubleValue() > 0.005;
                        }
                        return prop.opacity > 0.005;
                    }
                } catch (Throwable ignored) {}
            } else if (prop.opacityFunc != null) {
                try {
                    Object op = prop.opacityFunc.call(null, jsEnt);
                    if (op instanceof Number n && n.doubleValue() > 0.005) return true;
                } catch (Throwable ignored) {}
            } else if (prop.opacity > 0.005) {
                return true;
            }
        }
        return false;
    }

    public float resolveForcefieldOpacity(LivingEntity entity) {
        List<JSRendererProxies.JSProperty> props = getPropertiesByType("fiskheroes:forcefield");
        if (props.isEmpty() || entity == null) return 0.0F;
        JSEntity jsEnt = JSEntity.wrap(entity);
        float maxOp = 0.0F;
        for (JSRendererProxies.JSProperty prop : props) {
            if (prop.conditionFunc != null) {
                try {
                    Object res = prop.conditionFunc.call(null, jsEnt);
                    if (!Boolean.TRUE.equals(res)) continue;
                } catch (Throwable ignored) {
                    continue;
                }
            }
            if (prop.opacityFunc != null) {
                try {
                    Object op = prop.opacityFunc.call(null, jsEnt);
                    if (op instanceof Number n) maxOp = Math.max(maxOp, Mth.clamp(n.floatValue(), 0.0F, 1.0F));
                } catch (Throwable ignored) {}
            } else {
                maxOp = Math.max(maxOp, Mth.clamp((float) prop.opacity, 0.0F, 1.0F));
            }
        }
        return maxOp;
    }

    public ResourceLocation resolveShieldLivery(LivingEntity entity, ItemStack stack) {
        List<JSRendererProxies.JSProperty> props = getPropertiesByType("fiskheroes:livery");
        if (props.isEmpty()) return null;
        JSEntity jsEnt = entity != null ? JSEntity.wrap(entity) : null;
        for (int i = props.size() - 1; i >= 0; i--) {
            JSRendererProxies.JSProperty prop = props.get(i);
            if (prop.weaponType != null && !"SHIELD".equalsIgnoreCase(prop.weaponType)) continue;
            if (prop.conditionFunc != null && jsEnt != null) {
                try {
                    Object res = prop.conditionFunc.call(null, jsEnt);
                    if (!Boolean.TRUE.equals(res)) continue;
                } catch (Throwable ignored) {
                    continue;
                }
            }
            String texKey = prop.texture.baseKey != null ? prop.texture.baseKey : prop.liveryKey;
            if (texKey != null && !texKey.isEmpty()) {
                ResourceLocation rl = resolveTextureKey(texKey, entity);
                if (rl != null) return rl;
            }
        }
        return null;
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
        if ("null".equals(lower) || lower.endsWith(":null")) return null;
        if (lower.endsWith(".tx.json")) {
            TxJsonSpec txSpec = getTxJsonSpec(lower);
            if (txSpec != null) {
                if (!txSpec.transforms.isEmpty()) {
                    ResourceLocation dyn = txSpec.evaluateToResource(entity);
                    if (dyn != null) return dyn;
                }
                String evaluated = txSpec.evaluate(entity);
                if (evaluated != null && !evaluated.isEmpty() && !evaluated.equalsIgnoreCase(rawPath)) {
                    String evalLower = evaluated.toLowerCase(Locale.ROOT);
                    if ("null".equals(evalLower) || evalLower.endsWith(":null")) {
                        return null;
                    }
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
                    : new String[]{"textures/heroes/" + p, "textures/fisktag/weapons/" + p, "textures/fisktag/" + p, "textures/" + p};
            for (String cand : candidatePaths) {
                jsonText = HeroPackResourceIndex.INSTANCE.readString(domain, cand);
                if (jsonText != null) break;
            }
            if (jsonText == null) return Optional.empty();

            try {
                JsonReader jr = new JsonReader(new StringReader(HeroPackResourceIndex.stripBom(jsonText)));
                jr.setLenient(true);
                JsonObject obj = JsonParser.parseReader(jr).getAsJsonObject();
                String template = null;
                String outTemplate = null;
                List<TxTransform> transforms = new ArrayList<>();
                if (obj.has("texture")) {
                    JsonElement texEl = obj.get("texture");
                    if (texEl.isJsonPrimitive()) {
                        template = texEl.getAsString();
                    } else if (texEl.isJsonObject()) {
                        JsonObject texObj = texEl.getAsJsonObject();
                        if (texObj.has("in") && texObj.get("in").isJsonPrimitive()) {
                            template = texObj.get("in").getAsString();
                        }
                        if (texObj.has("out") && texObj.get("out").isJsonPrimitive()) {
                            outTemplate = texObj.get("out").getAsString();
                        }
                        if (texObj.has("transform") && texObj.get("transform").isJsonArray()) {
                            for (JsonElement te : texObj.getAsJsonArray("transform")) {
                                if (!te.isJsonObject()) continue;
                                JsonObject tObj = te.getAsJsonObject();
                                if (tObj.has("operation") && tObj.get("operation").isJsonPrimitive()) {
                                    String op = tObj.get("operation").getAsString().toUpperCase(Locale.ROOT);
                                    String supply = tObj.has("supply") && tObj.get("supply").isJsonPrimitive()
                                            ? tObj.get("supply").getAsString() : "";
                                    transforms.add(new TxTransform(op, supply));
                                }
                            }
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
                        List<String> valueList = new ArrayList<>();
                        boolean hasRange = false;
                        double rangeMin = 0.0;
                        double rangeMax = 0.0;
                        if (gObj.has("values")) {
                            JsonElement vEl = gObj.get("values");
                            if (vEl.isJsonArray()) {
                                JsonArray arr = vEl.getAsJsonArray();
                                for (JsonElement item : arr) {
                                    if (item.isJsonPrimitive()) valueList.add(item.getAsString());
                                }
                                if (!valueList.isEmpty()) fallback = valueList.get(0);
                            } else if (vEl.isJsonObject()) {
                                JsonObject vObj = vEl.getAsJsonObject();
                                if (vObj.has("min") && vObj.get("min").isJsonPrimitive()) {
                                    JsonElement minEl = vObj.get("min");
                                    double parsedMin = Double.NaN;
                                    if (minEl.getAsJsonPrimitive().isNumber()) {
                                        parsedMin = minEl.getAsDouble();
                                    } else {
                                        try { parsedMin = Double.parseDouble(minEl.getAsString()); } catch (NumberFormatException ignored) {}
                                    }
                                    if (Double.isFinite(parsedMin)) {
                                        rangeMin = parsedMin;
                                        fallback = (parsedMin == Math.rint(parsedMin))
                                                ? String.valueOf((long) parsedMin)
                                                : String.valueOf(parsedMin);
                                        if (vObj.has("max") && vObj.get("max").isJsonPrimitive()) {
                                            JsonElement maxEl = vObj.get("max");
                                            double parsedMax = Double.NaN;
                                            if (maxEl.getAsJsonPrimitive().isNumber()) {
                                                parsedMax = maxEl.getAsDouble();
                                            } else {
                                                try { parsedMax = Double.parseDouble(maxEl.getAsString()); } catch (NumberFormatException ignored) {}
                                            }
                                            if (Double.isFinite(parsedMax)) {
                                                rangeMax = Math.max(rangeMin, parsedMax);
                                                hasRange = true;
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        JSObject fn = null;
                        String dataVarKey = null;
                        if (gObj.has("key") && gObj.get("key").isJsonPrimitive()) {
                            String keyExpr = gObj.get("key").getAsString().trim();
                            if (DATAVAR_KEY_PATTERN.matcher(keyExpr).matches()) {
                                dataVarKey = keyExpr;
                            } else {
                                try {
                                    CompiledScript cs = JSExecutor.compile("function _g(entity){return (" + keyExpr + ");} _g;");
                                    Object fnObj = cs.eval(JSExecutor.createBindings());
                                    if (fnObj instanceof JSObject js && js.isFunction()) {
                                        fn = js;
                                    }
                                } catch (Throwable ignored) {}
                            }
                        }
                        getters.add(new TxGetter(gName, fn, dataVarKey, valueList, fallback, hasRange, rangeMin, rangeMax));
                    }
                }
                if (template != null) {
                    return Optional.of(new TxJsonSpec(template, outTemplate, transforms, vars, getters));
                }
            } catch (Throwable ignored) {}
            return Optional.empty();
        }).orElse(null);
    }

    /**
     * Lazy client-only helper so headless JUnit tests that call {@link HeroRendererSpec}
     * never touch {@code Minecraft.getInstance()} or {@code DynamicTexture}.
     */
    private static final class TxDynamicTextureHelper {
        private static final Map<String, DynamicTexture> REGISTERED = new ConcurrentHashMap<>();

        static ResourceLocation generate(String cacheKey, String inPath, List<TxTransform> transforms) {
            try {
                Minecraft mc = Minecraft.getInstance();
                if (mc == null || mc.getTextureManager() == null) return null;

                NativeImage base = readImage(inPath);
                if (base == null) return null;

                for (TxTransform t : transforms) {
                    String op = t.operation();
                    String supply = t.supplyTemplate();
                    if ("HUE".equals(op)) {
                        float deg = 0.0F;
                        try {
                            deg = Float.parseFloat(supply);
                        } catch (NumberFormatException ignored) {}
                        if (Math.abs(deg) > 0.001F) {
                            applyHueShift(base, deg / 360.0F);
                        }
                    } else if ("STITCH".equals(op)) {
                        base = applyStitchIfPresent(base, supply);
                    } else {
                        NativeImage other = readImage(supply);
                        if (other != null) {
                            try {
                                applyBinaryOp(base, other, op);
                            } finally {
                                other.close();
                            }
                        }
                    }
                }

                String sanitized = cacheKey.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_./:-]", "_");
                String nsPath = FiskHeroes.namespace(sanitized);
                int colon = nsPath.indexOf(':');
                String domain = nsPath.substring(0, colon);
                String p = "dynamic_tx/" + nsPath.substring(colon + 1) + ".png";
                ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(domain, p);

                DynamicTexture old = REGISTERED.remove(cacheKey);
                if (old != null) old.close();
                DynamicTexture dyn = new DynamicTexture(base);
                mc.getTextureManager().register(rl, dyn);
                REGISTERED.put(cacheKey, dyn);
                return rl;
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static NativeImage readImage(String rawPath) {
            if (rawPath == null || rawPath.isEmpty()) return null;
            String nsPath = FiskHeroes.namespace(rawPath.toLowerCase(Locale.ROOT));
            int colon = nsPath.indexOf(':');
            String domain = nsPath.substring(0, colon);
            String p = nsPath.substring(colon + 1);
            String png = p.endsWith(".png") ? p : p + ".png";
            String[] candidates = png.startsWith("textures/")
                    ? new String[]{png}
                    : new String[]{"textures/heroes/" + png, "textures/" + png, "textures/fisktag/" + png};
            for (String cand : candidates) {
                byte[] bytes = HeroPackResourceIndex.INSTANCE.readBytes(domain, cand);
                if (bytes != null && bytes.length > 0) {
                    try {
                        return NativeImage.read(new ByteArrayInputStream(bytes));
                    } catch (Throwable ignored) {}
                }
            }
            return null;
        }

        private static void applyBinaryOp(NativeImage src, NativeImage other, String op) {
            int w = Math.min(src.getWidth(), other.getWidth());
            int h = Math.min(src.getHeight(), other.getHeight());
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int s = src.getPixelRGBA(x, y);
                    int o = other.getPixelRGBA(x, y);
                    int out = switch (op) {
                        case "XOR" -> ((o >>> 24) & 0xFF) > 0 ? 0 : s;
                        case "OR" -> ((o >>> 24) & 0xFF) > 0 ? o : s;
                        case "AND" -> (s & 0xFF000000) | (s & 0x00FFFFFF) | (o & 0x00FFFFFF);
                        case "MULTIPLY" -> blendChannelOp(s, o, false);
                        case "ADD" -> blendChannelOp(s, o, true);
                        default -> s;
                    };
                    src.setPixelRGBA(x, y, out);
                }
            }
        }

        private static int blendChannelOp(int s, int o, boolean isAdd) {
            int sa = (s >>> 24) & 0xFF, sb = (s >>> 16) & 0xFF, sg = (s >>> 8) & 0xFF, sr = s & 0xFF;
            int oa = (o >>> 24) & 0xFF, ob = (o >>> 16) & 0xFF, og = (o >>> 8) & 0xFF, or = o & 0xFF;
            int ra, rb, rg, rr;
            if (isAdd) {
                ra = Math.min(255, sa + oa);
                rb = Math.min(255, sb + ob);
                rg = Math.min(255, sg + og);
                rr = Math.min(255, sr + or);
            } else {
                ra = Math.round((sa / 255.0F) * (oa / 255.0F) * 255.0F);
                rb = Math.round((sb / 255.0F) * (ob / 255.0F) * 255.0F);
                rg = Math.round((sg / 255.0F) * (og / 255.0F) * 255.0F);
                rr = Math.round((sr / 255.0F) * (or / 255.0F) * 255.0F);
            }
            return (ra << 24) | (rb << 16) | (rg << 8) | rr;
        }

        private static void applyHueShift(NativeImage img, float shift) {
            int w = img.getWidth();
            int h = img.getHeight();
            float[] hsb = new float[3];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int px = img.getPixelRGBA(x, y);
                    int a = (px >>> 24) & 0xFF;
                    if (a == 0) continue;
                    int b = (px >>> 16) & 0xFF;
                    int g = (px >>> 8) & 0xFF;
                    int r = px & 0xFF;
                    java.awt.Color.RGBtoHSB(r, g, b, hsb);
                    float newH = hsb[0] + shift;
                    newH -= (float) Math.floor(newH);
                    int rgb = java.awt.Color.HSBtoRGB(newH, hsb[1], hsb[2]);
                    int nr = (rgb >>> 16) & 0xFF;
                    int ng = (rgb >>> 8) & 0xFF;
                    int nb = rgb & 0xFF;
                    img.setPixelRGBA(x, y, (a << 24) | (nb << 16) | (ng << 8) | nr);
                }
            }
        }

        private record StitchEntry(int sw, int sh, int fx, int fy, int tx, int ty, List<String> transforms) {}

        private static final class StitchSpec {
            int[] dimensions;
            final List<StitchEntry> entries = new ArrayList<>();
        }

        private static StitchSpec loadStitchSpec(String rawKey, Set<String> visited) {
            if (rawKey == null || rawKey.isEmpty()) return null;
            String nsPath = FiskHeroes.namespace(rawKey.toLowerCase(Locale.ROOT));
            if (!visited.add(nsPath)) return null;
            int colon = nsPath.indexOf(':');
            String domain = nsPath.substring(0, colon);
            String p = nsPath.substring(colon + 1);
            String json = p.endsWith(".json") ? p : p + ".json";
            String raw = null;
            for (String cand : new String[]{"textures/stitchers/" + json, "models/stitchers/" + json, json}) {
                raw = HeroPackResourceIndex.INSTANCE.readString(domain, cand);
                if (raw != null) break;
            }
            if (raw == null) return null;

            JsonReader jr = new JsonReader(new StringReader(HeroPackResourceIndex.stripBom(raw)));
            jr.setLenient(true);
            JsonObject obj = JsonParser.parseReader(jr).getAsJsonObject();

            StitchSpec spec = new StitchSpec();
            if (obj.has("parent") && obj.get("parent").isJsonPrimitive()) {
                StitchSpec parentSpec = loadStitchSpec(obj.get("parent").getAsString(), visited);
                if (parentSpec != null) {
                    spec.dimensions = parentSpec.dimensions;
                    spec.entries.addAll(parentSpec.entries);
                }
            }
            if (obj.has("dimensions") && obj.get("dimensions").isJsonArray()) {
                JsonArray d = obj.getAsJsonArray("dimensions");
                if (d.size() >= 2) {
                    int w = d.get(0).getAsInt();
                    int h = d.get(1).getAsInt();
                    if (w > 0 && h > 0) {
                        spec.dimensions = new int[]{w, h};
                    }
                }
            }
            if (obj.has("stitch") && obj.get("stitch").isJsonArray()) {
                for (JsonElement el : obj.getAsJsonArray("stitch")) {
                    if (!el.isJsonObject()) continue;
                    JsonObject e = el.getAsJsonObject();
                    if (!e.has("size") || !e.has("from") || !e.has("to")) continue;
                    if (!e.get("size").isJsonArray() || !e.get("from").isJsonArray() || !e.get("to").isJsonArray()) continue;
                    JsonArray sizeA = e.getAsJsonArray("size");
                    JsonArray fromA = e.getAsJsonArray("from");
                    JsonArray toA = e.getAsJsonArray("to");
                    if (sizeA.size() < 2 || fromA.size() < 2 || toA.size() < 2) continue;
                    int sw = sizeA.get(0).getAsInt(), sh = sizeA.get(1).getAsInt();
                    int fx = fromA.get(0).getAsInt(), fy = fromA.get(1).getAsInt();
                    int tx = toA.get(0).getAsInt(), ty = toA.get(1).getAsInt();
                    List<String> trList = Collections.emptyList();
                    if (e.has("transforms") && e.get("transforms").isJsonArray()) {
                        JsonArray tArr = e.getAsJsonArray("transforms");
                        if (tArr.size() > 0) {
                            trList = new ArrayList<>(tArr.size());
                            for (JsonElement te : tArr) {
                                if (te.isJsonPrimitive()) {
                                    trList.add(te.getAsString().toUpperCase(Locale.ROOT));
                                }
                            }
                        }
                    }
                    spec.entries.add(new StitchEntry(sw, sh, fx, fy, tx, ty, trList));
                }
            }
            return spec;
        }

        private static void applyStitchTransform(String transform, int[] pos, int[] size) {
            switch (transform) {
                case "MIRROR_X", "FLIP_HORIZONTAL" -> pos[0] = size[0] - pos[0] - 1;
                case "MIRROR_Y", "FLIP_VERTICAL" -> pos[1] = size[1] - pos[1] - 1;
                case "ROTATE_180" -> {
                    pos[0] = size[0] - pos[0] - 1;
                    pos[1] = size[1] - pos[1] - 1;
                }
                case "ROTATE_RIGHT", "ROTATE_90" -> {
                    int x = pos[0];
                    int w = size[0];
                    pos[0] = pos[1];
                    pos[1] = x;
                    size[0] = size[1];
                    size[1] = w;
                    pos[0] = size[0] - pos[0] - 1;
                }
                case "ROTATE_LEFT", "ROTATE_270" -> {
                    int x = pos[0];
                    int w = size[0];
                    pos[0] = pos[1];
                    pos[1] = x;
                    size[0] = size[1];
                    size[1] = w;
                    pos[1] = size[1] - pos[1] - 1;
                }
                default -> {}
            }
        }

        private static NativeImage applyStitchIfPresent(NativeImage base, String rawKey) {
            if (rawKey == null || rawKey.isEmpty()) return base;
            NativeImage out = null;
            try {
                StitchSpec spec = loadStitchSpec(rawKey, new HashSet<>());
                if (spec == null || spec.entries.isEmpty()) return base;
                int dimW = (spec.dimensions != null && spec.dimensions[0] > 0) ? spec.dimensions[0] : 64;
                int dimH = (spec.dimensions != null && spec.dimensions[1] > 0) ? spec.dimensions[1] : 64;
                int inW = base.getWidth();
                int inH = base.getHeight();
                out = new NativeImage(dimW, dimH, true);
                int[] pos = new int[2];
                int[] curSize = new int[2];
                for (StitchEntry e : spec.entries) {
                    if (e.sw <= 0 || e.sh <= 0) continue;
                    for (int ly = 0; ly < e.sh; ly++) {
                        int sy = e.fy + ly;
                        if (sy < 0 || sy >= inH) continue;
                        for (int lx = 0; lx < e.sw; lx++) {
                            int sx = e.fx + lx;
                            if (sx < 0 || sx >= inW) continue;
                            pos[0] = lx;
                            pos[1] = ly;
                            if (!e.transforms.isEmpty()) {
                                curSize[0] = e.sw;
                                curSize[1] = e.sh;
                                for (String tr : e.transforms) {
                                    applyStitchTransform(tr, pos, curSize);
                                }
                            }
                            int dx = e.tx + pos[0];
                            int dy = e.ty + pos[1];
                            if (dx >= 0 && dx < dimW && dy >= 0 && dy < dimH) {
                                out.setPixelRGBA(dx, dy, base.getPixelRGBA(sx, sy));
                            }
                        }
                    }
                }
                base.close();
                return out;
            } catch (Throwable ignored) {
                if (out != null) {
                    try { out.close(); } catch (Throwable ignored2) {}
                }
                return base;
            }
        }

        static void clearAll() {
            for (DynamicTexture tex : REGISTERED.values()) {
                try { tex.close(); } catch (Throwable ignored) {}
            }
            REGISTERED.clear();
        }
    }

    private static ResourceLocation resolveStaticPng(String rawLower) {
        if (rawLower == null || rawLower.isEmpty() || "null".equals(rawLower) || rawLower.endsWith(":null")) {
            return null;
        }
        return TX_RESOLVE_CACHE.computeIfAbsent(rawLower, path -> {
            String nsPath = FiskHeroes.namespace(path);
            int colon = nsPath.indexOf(':');
            String domain = nsPath.substring(0, colon);
            String p = nsPath.substring(colon + 1);
            String png = p.endsWith(".png") ? p : p + ".png";

            String[] candidates = png.startsWith("textures/")
                    ? new String[]{png}
                    : new String[]{"textures/heroes/" + png, "textures/fisktag/weapons/" + png, "textures/fisktag/" + png, "textures/icons/" + png, "textures/" + png};
            for (String cand : candidates) {
                if (HeroPackResourceIndex.INSTANCE.exists(domain, cand)) {
                    return Optional.of(ResourceLocation.fromNamespaceAndPath(domain, cand));
                }
            }
            return Optional.empty();
        }).orElse(null);
    }

    /**
     * Resolves a booster {@code ICON} key (supporting {@code %s} formatted into {@code 0} and {@code 1})
     * and samples its {@code .mcmeta} vertical frame animation at {@code ageInTicks}.
     * Returns {@code null} if neither layer can be found in {@code textures/icons/} or fallback roots.
     */
    public AnimatedIconSlice[] resolveBoosterIcons(String iconKey, LivingEntity entity, float ageInTicks) {
        if (iconKey == null || iconKey.isEmpty()) return null;
        String raw = textures.getOrDefault(iconKey, iconKey);
        if (raw == null || raw.isEmpty() || "null".equals(raw)) return null;
        String key0 = raw.contains("%s") ? String.format(Locale.ROOT, raw, 0) : raw;
        String key1 = raw.contains("%s") ? String.format(Locale.ROOT, raw, 1) : raw;
        IconAnimMeta m0 = getIconAnimMeta(key0);
        IconAnimMeta m1 = getIconAnimMeta(key1);
        if (m0 == null && m1 == null) return null;
        if (m0 == null) m0 = m1;
        if (m1 == null) m1 = m0;
        return new AnimatedIconSlice[]{m0.sample(ageInTicks), m1.sample(ageInTicks)};
    }

    private static IconAnimMeta parseIconAnimMeta(ResourceLocation loc, byte[] bytes, String mcmeta) {
        if (bytes == null || bytes.length < 24) return null;
        int w = readPngIntBE(bytes, 16);
        int h = readPngIntBE(bytes, 20);
        int frameW = w;
        int frameH = w;
        int frametime = 1;
        int[] frames = null;
        int[] frameDurations = null;
        int totalTicks = 0;
        if (mcmeta != null && !mcmeta.isEmpty()) {
            try {
                JsonObject root = JsonParser.parseString(HeroPackResourceIndex.stripBom(mcmeta)).getAsJsonObject();
                if (root.has("animation") && root.get("animation").isJsonObject()) {
                    JsonObject anim = root.getAsJsonObject("animation");
                    if (anim.has("frametime") && anim.get("frametime").isJsonPrimitive()) {
                        frametime = Math.max(1, anim.get("frametime").getAsInt());
                    }
                    if (anim.has("width") && anim.get("width").isJsonPrimitive()) {
                        frameW = Math.max(1, anim.get("width").getAsInt());
                    }
                    if (anim.has("height") && anim.get("height").isJsonPrimitive()) {
                        frameH = Math.max(1, anim.get("height").getAsInt());
                    } else if (anim.has("width") && anim.get("width").isJsonPrimitive()) {
                        frameH = frameW;
                    }
                    if (anim.has("frames") && anim.get("frames").isJsonArray()) {
                        JsonArray fa = anim.getAsJsonArray("frames");
                        List<Integer> parsed = new ArrayList<>(fa.size());
                        List<Integer> durs = new ArrayList<>(fa.size());
                        for (JsonElement fe : fa) {
                            if (fe.isJsonPrimitive()) {
                                parsed.add(fe.getAsInt());
                                durs.add(frametime);
                            } else if (fe.isJsonObject()) {
                                JsonObject fo = fe.getAsJsonObject();
                                if (fo.has("index") && fo.get("index").isJsonPrimitive()) {
                                    parsed.add(fo.get("index").getAsInt());
                                    int dur = (fo.has("time") && fo.get("time").isJsonPrimitive())
                                            ? Math.max(1, fo.get("time").getAsInt()) : frametime;
                                    durs.add(dur);
                                }
                            }
                        }
                        if (!parsed.isEmpty()) {
                            frames = new int[parsed.size()];
                            frameDurations = new int[durs.size()];
                            for (int i = 0; i < parsed.size(); i++) {
                                frames[i] = parsed.get(i);
                                frameDurations[i] = durs.get(i);
                                totalTicks += durs.get(i);
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        int frameCount = (frameH > 0 && h > frameH) ? Math.max(1, h / frameH) : 1;
        return new IconAnimMeta(loc, frameCount, frametime, frames, frameDurations, totalTicks);
    }

    private static IconAnimMeta getIconAnimMeta(String rawKey) {
        if (rawKey == null || rawKey.isEmpty()) return null;
        String lower = rawKey.toLowerCase(Locale.ROOT);
        return ICON_META_CACHE.computeIfAbsent(lower, key -> {
            String nsPath = FiskHeroes.namespace(key);
            int colon = nsPath.indexOf(':');
            String domain = nsPath.substring(0, colon);
            String p = nsPath.substring(colon + 1);
            String png = p.endsWith(".png") ? p : p + ".png";
            String[] candidates = png.startsWith("textures/")
                    ? new String[]{png}
                    : new String[]{"textures/icons/" + png, "textures/heroes/" + png, "textures/" + png, "textures/fisktag/" + png};
            for (String cand : candidates) {
                byte[] bytes = HeroPackResourceIndex.INSTANCE.readBytes(domain, cand);
                if (bytes == null || bytes.length < 24) continue;
                String mcmeta = HeroPackResourceIndex.INSTANCE.readString(domain, cand + ".mcmeta");
                IconAnimMeta meta = parseIconAnimMeta(ResourceLocation.fromNamespaceAndPath(domain, cand), bytes, mcmeta);
                if (meta != null) return Optional.of(meta);
            }
            return Optional.empty();
        }).orElse(null);
    }

    /**
     * Resolves the active vertical UV slice {@code [v0, v1]} for an item icon texture (including
     * animated spritesheets with {@code .png.mcmeta} supporting integer frames and {@code {index, time}} objects).
     */
    public static float[] resolveItemIconUv(ResourceLocation iconTex) {
        if (iconTex == null) return FULL_UV;
        String cacheKey = iconTex.toString();
        IconAnimMeta meta = ITEM_ICON_META_CACHE.computeIfAbsent(cacheKey, k -> {
            String ns = iconTex.getNamespace().toLowerCase(Locale.ROOT);
            String path = iconTex.getPath().toLowerCase(Locale.ROOT);
            byte[] bytes = HeroPackResourceIndex.INSTANCE.readBytes(ns, path);
            String mcmeta = HeroPackResourceIndex.INSTANCE.readString(ns, path + ".mcmeta");
            if (bytes == null) {
                try {
                    Minecraft mc = Minecraft.getInstance();
                    if (mc != null && mc.getResourceManager() != null) {
                        var resOpt = mc.getResourceManager().getResource(iconTex);
                        if (resOpt.isPresent()) {
                            try (var is = resOpt.get().open()) {
                                bytes = is.readAllBytes();
                            }
                        }
                        if (mcmeta == null) {
                            var mOpt = mc.getResourceManager().getResource(
                                    ResourceLocation.fromNamespaceAndPath(ns, path + ".mcmeta"));
                            if (mOpt.isPresent()) {
                                try (var is = mOpt.get().open()) {
                                    mcmeta = new String(is.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                                }
                            }
                        }
                    }
                } catch (Throwable ignored) {}
            }
            IconAnimMeta parsed = parseIconAnimMeta(iconTex, bytes, mcmeta);
            return Optional.ofNullable(parsed);
        }).orElse(null);

        if (meta == null || meta.frameCount <= 1) {
            return FULL_UV;
        }
        long tick;
        try {
            Minecraft mc = Minecraft.getInstance();
            tick = (mc != null && mc.level != null) ? mc.level.getGameTime() : (System.currentTimeMillis() / 50L);
        } catch (Throwable ignored) {
            tick = System.currentTimeMillis() / 50L;
        }
        AnimatedIconSlice slice = meta.sampleAtTick(tick);
        return new float[]{slice.v0(), slice.v1()};
    }

    private static int readPngIntBE(byte[] b, int off) {
        return ((b[off] & 0xFF) << 24) | ((b[off + 1] & 0xFF) << 16) | ((b[off + 2] & 0xFF) << 8) | (b[off + 3] & 0xFF);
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
        TX_GENERATED_CACHE.clear();
        ITEM_ICON_CACHE.clear();
        ICON_META_CACHE.clear();
        ITEM_ICON_META_CACHE.clear();
        try {
            TxDynamicTextureHelper.clearAll();
        } catch (Throwable ignored) {}
        try {
            com.fiskmods.heroes.client.render.tile.HeroArmorItemRenderer.clearCache();
        } catch (Throwable ignored) {}
        try {
            BeamModelRenderer.clearCache();
        } catch (Throwable ignored) {}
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
