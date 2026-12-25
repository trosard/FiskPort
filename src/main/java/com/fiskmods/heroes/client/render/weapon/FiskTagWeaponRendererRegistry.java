package com.fiskmods.heroes.client.render.weapon;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.pack.HeroPackEngine;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.fiskmods.heroes.pack.accessor.PackLoader;
import com.fiskmods.heroes.pack.js.JSExecutor;
import com.fiskmods.heroes.pack.js.JSScript;
import org.openjdk.nashorn.api.scripting.AbstractJSObject;
import org.openjdk.nashorn.api.scripting.JSObject;

import javax.script.Bindings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Loads and evaluates all FiskTag 3D weapon renderer JS scripts
 * ({@code assets/<domain>/renderers/fisktag/weapons/*.js}) across the built-in pack and
 * every external HeroPack. Kept free of {@code Minecraft.getInstance()} so it runs in JUnit tests.
 */
public enum FiskTagWeaponRendererRegistry {
    INSTANCE;

    private static final String RENDERER_PREFIX = "renderers/fisktag/weapons/";

    private final Map<String, FiskTagWeaponRendererSpec> specs = new ConcurrentHashMap<>();
    private final Map<String, String> rawScripts = new LinkedHashMap<>();
    private final Map<String, JSScript> compiledScripts = new ConcurrentHashMap<>();
    private final Map<String, String> externalRawScripts = new LinkedHashMap<>();
    private final Map<String, JSScript> externalScripts = new ConcurrentHashMap<>();
    private final List<String> errors = new ArrayList<>();

    public synchronized int loadAll() {
        specs.clear();
        rawScripts.clear();
        compiledScripts.clear();
        externalRawScripts.clear();
        externalScripts.clear();
        errors.clear();
        FiskTagWeaponRendererSpec.clearCache();

        HeroPackResourceIndex index = HeroPackResourceIndex.INSTANCE;
        index.ensureBuilt();

        // 1. Collect all weapon renderer scripts and external helper modules across all packs/domains
        for (HeroPackResourceIndex.IndexedResource res : index.list(RENDERER_PREFIX, ".js")) {
            String after = res.relPath().substring(RENDERER_PREFIX.length(), res.relPath().length() - 3);
            try {
                String content = HeroPackResourceIndex.stripBom(res.entry().readString());
                if (after.startsWith("external/")) {
                    String extId = res.domain().toLowerCase(Locale.ROOT) + ":" + after.substring("external/".length()).toLowerCase(Locale.ROOT);
                    externalRawScripts.put(extId, content);
                    rawScripts.put(res.domain().toLowerCase(Locale.ROOT) + ":" + after.toLowerCase(Locale.ROOT), content);
                    try {
                        externalScripts.put(extId, JSScript.compile(content));
                    } catch (Exception ex) {
                        errors.add("external/" + extId + ": " + ex.getMessage());
                    }
                } else {
                    String id = res.domain().toLowerCase(Locale.ROOT) + ":" + after.toLowerCase(Locale.ROOT);
                    rawScripts.put(id, content);
                }
            } catch (Exception ex) {
                errors.add(res.key() + ": " + ex.getMessage());
            }
        }

        // 2. Evaluate every non-external weapon renderer script
        for (String key : rawScripts.keySet()) {
            if (isExternalOrBase(key)) continue;
            try {
                FiskTagWeaponRendererSpec spec = buildRenderer(key);
                specs.put(key, spec);
            } catch (Throwable ex) {
                errors.add(key + ": " + ex.getMessage());
                FiskHeroes.LOGGER.warn("Failed initializing FiskTag weapon renderer {}: {}", key, ex.getMessage());
            }
        }

        rawScripts.clear();
        externalRawScripts.clear();
        compiledScripts.clear();
        externalScripts.clear();

        FiskHeroes.LOGGER.info("Loaded {} FiskTag 3D weapon renderer(s) ({} warning(s))", specs.size(), errors.size());
        return specs.size();
    }

    private static boolean isExternalOrBase(String key) {
        return key.contains(":external/");
    }

    private FiskTagWeaponRendererSpec buildRenderer(String id) throws Exception {
        FiskTagWeaponRendererSpec spec = new FiskTagWeaponRendererSpec(id);
        List<Bindings> chain = new ArrayList<>();
        evalWithParents(id, spec, id, chain, new HashSet<>());
        Bindings leaf = chain.get(chain.size() - 1);
        Object initFn = leaf.get("init");
        if (initFn instanceof JSObject js && js.isFunction()) {
            js.call(null, spec);
        }
        Object renderFn = leaf.get("render");
        if (renderFn instanceof JSObject js && js.isFunction()) {
            spec.setRenderFunc(js);
        }
        return spec;
    }

    private Bindings evalWithParents(String scriptId, FiskTagWeaponRendererSpec spec, String weaponName,
                                     List<Bindings> chain, Set<String> visited) throws Exception {
        String key = normalizeScriptKey(scriptId);
        if (!visited.add(key)) {
            throw new IllegalStateException("Circular weapon renderer extend: " + key);
        }
        String src = rawScripts.get(key);
        String resolvedKey = key;
        if (src == null) {
            String remapped = HeroPackEngine.INSTANCE.getRemaps().get(key);
            if (remapped != null && rawScripts.containsKey(remapped)) {
                resolvedKey = remapped;
                src = rawScripts.get(remapped);
            }
        }
        if (src == null) {
            src = externalRawScripts.get(key);
        }
        if (src == null) {
            throw new IllegalArgumentException("Parent weapon renderer not found: " + key);
        }

        JSScript compiled = compiledScripts.get(resolvedKey);
        if (compiled == null) {
            compiled = JSScript.compile(src);
            compiledScripts.put(resolvedKey, compiled);
        }

        Bindings bindings = JSExecutor.createBindings();
        bindings.put("PackLoader", PackLoader.INSTANCE);
        bindings.put("$WEAPON_NAME", weaponName);

        final Bindings[] parentLiveHolder = new Bindings[1];

        bindings.put("extend", (Consumer<String>) parentPath -> {
            try {
                Bindings parentB = evalWithParents(parentPath, spec, weaponName, chain, visited);
                parentLiveHolder[0] = parentB;
                Map<String, Object> snapshot = new HashMap<>(parentB);
                bindings.put("parent", new AbstractJSObject() {
                    @Override
                    public Object getMember(String name) { return snapshot.get(name); }
                    @Override
                    public boolean hasMember(String name) { return snapshot.containsKey(name); }
                });
                for (Map.Entry<String, Object> e : snapshot.entrySet()) {
                    String k = e.getKey();
                    if (!k.equals("parent") && !k.equals("extend") && !k.equals("loadTextures")
                            && !k.equals("implement") && !k.equals("$WEAPON_NAME") && !k.equals("PackLoader")
                            && !k.equals("nashorn.global")) {
                        if (!bindings.containsKey(k)) {
                            bindings.put(k, e.getValue());
                        }
                    }
                }
            } catch (Exception e) {
                throw new RuntimeException("extend(" + parentPath + ") failed", e);
            }
        });

        bindings.put("loadTextures", (Consumer<Map<?, ?>>) map -> {
            if (map != null) {
                for (Map.Entry<?, ?> e : map.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null) {
                        spec.textures.put(String.valueOf(e.getKey()), String.valueOf(e.getValue()));
                    }
                }
            }
        });

        bindings.put("implement", (Function<String, Bindings>) extPath -> {
            try {
                String norm = normalizeScriptKey(extPath);
                int colon = norm.indexOf(':');
                String ns = norm.substring(0, colon);
                String p = norm.substring(colon + 1);
                if (p.startsWith("external/")) p = p.substring("external/".length());
                String extKey = ns + ":" + p;
                JSScript ext = externalScripts.get(extKey);
                if (ext == null && "fisktag".equals(ns)) {
                    // Fallback if any pack mirrors fisktag external helpers
                    ext = externalScripts.get("unconventional:" + p);
                }
                if (ext == null) {
                    throw new RuntimeException("External weapon JS not found: " + extPath + " (resolved: " + extKey + ")");
                }
                Bindings extB = JSExecutor.createBindings();
                extB.put("PackLoader", PackLoader.INSTANCE);
                extB.put("$WEAPON_NAME", weaponName);
                extB.put("implement", bindings.get("implement"));
                return ext.evalWith(extB);
            } catch (Exception e) {
                throw new RuntimeException("implement(" + extPath + ") failed", e);
            }
        });

        compiled.evalWith(bindings);
        chain.add(bindings);
        if (parentLiveHolder[0] != null) {
            for (int i = 0; i < chain.size() - 1; i++) {
                propagateChildOverrides(chain.get(i), bindings);
            }
        }
        return bindings;
    }

    private static void propagateChildOverrides(Bindings ancestorLive, Bindings childB) {
        for (Map.Entry<String, Object> e : childB.entrySet()) {
            String k = e.getKey();
            if (k.equals("init") || k.equals("parent") || k.equals("extend")
                    || k.equals("loadTextures") || k.equals("implement") || k.equals("$WEAPON_NAME")) {
                continue;
            }
            if (e.getValue() instanceof JSObject js && js.isFunction() && ancestorLive.containsKey(k)) {
                ancestorLive.put(k, js);
            }
        }
    }

    private static String normalizeScriptKey(String raw) {
        String s = FiskHeroes.namespace(raw.trim().toLowerCase(Locale.ROOT).replace('\\', '/'));
        if (s.endsWith(".js")) {
            s = s.substring(0, s.length() - 3);
        }
        return s;
    }

    public FiskTagWeaponRendererSpec get(String weaponId) {
        if (weaponId == null || weaponId.isEmpty()) return null;
        return specs.get(FiskHeroes.namespace(weaponId.trim().toLowerCase(Locale.ROOT)));
    }

    public int size() {
        return specs.size();
    }

    public List<String> getErrors() {
        return Collections.unmodifiableList(errors);
    }
}
