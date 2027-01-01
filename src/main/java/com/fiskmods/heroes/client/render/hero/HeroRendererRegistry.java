package com.fiskmods.heroes.client.render.hero;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.pack.HeroPackEngine;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.fiskmods.heroes.pack.accessor.PackLoader;
import com.fiskmods.heroes.pack.js.JSExecutor;
import com.fiskmods.heroes.pack.js.JSScript;
import org.openjdk.nashorn.api.scripting.AbstractJSObject;
import org.openjdk.nashorn.api.scripting.JSObject;

import javax.script.Bindings;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Loads and evaluates ALL FiskHeroes client `renderers/heroes/**` scripts across ALL domains
 * (built-in + external HeroPacks), including cross-domain `extend`, `parent`, `implement`,
 * `loadTextures`, `showModel`, `setTexture`, `setLights`, custom animations, capes, wings,
 * Tabula models, and beam/trail color properties.
 */
public enum HeroRendererRegistry {
    INSTANCE;

    private static final Pattern DIRECT_TEXTURE_ASSIGN =
            Pattern.compile("\\b([A-Za-z_]\\w*)\\.texture\\s*=\\s*(\"[^\"]*\"|'[^']*')\\s*;");

    private final Map<String, HeroRendererSpec> specs = new ConcurrentHashMap<>();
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
        HeroRendererSpec.clearCache();

        try {
            // 1. Collect ALL renderer JS scripts and external JS modules across ALL packs/domains
            for (HeroPackResourceIndex.IndexedResource res : HeroPackResourceIndex.INSTANCE.list("renderers/heroes/", ".js")) {
                String after = res.relPath().substring("renderers/heroes/".length(), res.relPath().length() - 3);
                try {
                    String content = HeroPackResourceIndex.stripBom(res.entry().readString());
                    if (after.startsWith("external/")) {
                        String extId = res.domain() + ":" + after.substring("external/".length());
                        externalRawScripts.put(extId, content);
                        rawScripts.put(res.domain() + ":" + after, content);
                    } else {
                        String id = res.domain() + ":" + after;
                        rawScripts.put(id, content);
                    }
                } catch (Exception ex) {
                    errors.add(res.key() + ": " + ex.getMessage());
                }
            }

            // 2. Evaluate every non-abstract hero renderer script
            for (String key : rawScripts.keySet()) {
                if (isAbstractBase(key)) continue;
                try {
                    HeroRendererSpec spec = buildRenderer(key);
                    specs.put(key, spec);
                } catch (Throwable ex) {
                    errors.add(key + ": " + ex.getMessage());
                    FiskHeroes.LOGGER.warn("Failed initializing hero renderer {}: {}", key, ex.getMessage());
                }
            }
            // Free raw script sources & compiled cache once all specs are built
            rawScripts.clear();
            externalRawScripts.clear();
            compiledScripts.clear();
            externalScripts.clear();
        } catch (Exception e) {
            errors.add("Renderer scan failed: " + e.getMessage());
            FiskHeroes.LOGGER.warn("Failed loading hero renderers: {}", e.getMessage());
        }

        FiskHeroes.LOGGER.info("Loaded {} FiskHeroes client renderer(s) ({} warning(s))", specs.size(), errors.size());
        return specs.size();
    }

    private static boolean isAbstractBase(String key) {
        return key.endsWith("_base")
                || key.endsWith(":hero_basic")
                || key.endsWith(":hero_basic_base")
                || key.contains(":external/");
    }

    private HeroRendererSpec buildRenderer(String id) throws Exception {
        HeroRendererSpec spec = new HeroRendererSpec(id);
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

    private Bindings evalWithParents(String scriptId, HeroRendererSpec spec, String suitName,
                                     List<Bindings> chain, Set<String> visited) throws Exception {
        String key = normalizeScriptKey(scriptId);
        if (!visited.add(key)) {
            throw new IllegalStateException("Circular renderer extend: " + key);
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
            int colon = key.indexOf(':');
            if (colon > 0) {
                String p = key.substring(colon + 1);
                if (p.startsWith("external/")) {
                    String ek = key.substring(0, colon) + ":" + p.substring("external/".length());
                    src = externalRawScripts.get(ek);
                    if (src != null) resolvedKey = ek;
                }
            }
        }
        if (src == null) {
            throw new IllegalArgumentException("Parent renderer not found: " + key);
        }

        JSScript compiled = compiledScripts.get(resolvedKey);
        if (compiled == null) {
            compiled = JSScript.compile(preprocessRendererJs(src));
            compiledScripts.put(resolvedKey, compiled);
        }
        Bindings bindings = JSExecutor.createBindings();
        bindings.put("PackLoader", PackLoader.INSTANCE);
        bindings.put("$SUIT_NAME", suitName);

        final Bindings[] parentLiveHolder = new Bindings[1];

        bindings.put("extend", (Consumer<String>) parentPath -> {
            try {
                Bindings parentB = evalWithParents(parentPath, spec, suitName, chain, visited);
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
                            && !k.equals("implement") && !k.equals("$SUIT_NAME") && !k.equals("PackLoader")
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
                if (ext == null) {
                    String extSrc = externalRawScripts.get(extKey);
                    if (extSrc != null) {
                        ext = JSScript.compile(preprocessRendererJs(extSrc));
                        externalScripts.put(extKey, ext);
                    }
                }
                if (ext == null) {
                    throw new RuntimeException("External renderer JS not found: " + extPath + " (resolved: " + extKey + ")");
                }
                Bindings extB = JSExecutor.createBindings();
                extB.put("PackLoader", PackLoader.INSTANCE);
                extB.put("$SUIT_NAME", suitName);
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

    private static String preprocessRendererJs(String src) {
        if (src == null || src.isEmpty()) return src;
        return DIRECT_TEXTURE_ASSIGN.matcher(src).replaceAll("$1.texture.set($2);");
    }

    private static String normalizeScriptKey(String raw) {
        String s = FiskHeroes.namespace(raw.trim().toLowerCase(Locale.ROOT).replace('\\', '/'));
        if (s.endsWith(".js")) {
            s = s.substring(0, s.length() - 3);
        }
        return s;
    }

    private void propagateChildOverrides(Bindings ancestorLive, Bindings childB) {
        for (Map.Entry<String, Object> e : childB.entrySet()) {
            String k = e.getKey();
            if (k.equals("init") || k.equals("parent") || k.equals("extend")
                    || k.equals("loadTextures") || k.equals("implement") || k.equals("$SUIT_NAME")) {
                continue;
            }
            if (e.getValue() instanceof JSObject js && js.isFunction() && ancestorLive.containsKey(k)) {
                ancestorLive.put(k, js);
            }
        }
    }

    public HeroRendererSpec get(HeroIteration iter) {
        if (iter == null) return null;
        String iterKey = iter.getRegistryName().toString().toLowerCase(Locale.ROOT);
        HeroRendererSpec s = specs.get(iterKey);
        if (s != null) return s;
        if (!iter.isDefault() && iter.key != null) {
            String altDomainKey = iter.getDomain().toLowerCase(Locale.ROOT) + ":"
                    + iter.hero.getPath().toLowerCase(Locale.ROOT) + "_" + iter.key.toLowerCase(Locale.ROOT);
            s = specs.get(altDomainKey);
            if (s != null) return s;
        }
        String heroKey = iter.hero.getRegistryName().toString().toLowerCase(Locale.ROOT);
        return specs.get(heroKey);
    }

    public HeroRendererSpec get(String id) {
        return specs.get(FiskHeroes.namespace(id.toLowerCase(Locale.ROOT)));
    }

    public int size() {
        return specs.size();
    }

    public List<String> getErrors() {
        return Collections.unmodifiableList(errors);
    }
}
