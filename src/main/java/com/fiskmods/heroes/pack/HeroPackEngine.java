package com.fiskmods.heroes.pack;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.damage.DamageType;
import com.fiskmods.heroes.common.data.DataVarRegistry;
import com.fiskmods.heroes.common.fabricator.FabricatorCriteriaTracker;
import com.fiskmods.heroes.common.fabricator.FabricatorNode;
import com.fiskmods.heroes.common.fabricator.FabricatorRecipe;
import com.fiskmods.heroes.common.fabricator.FabricatorRegistry;
import com.fiskmods.heroes.common.hero.*;
import com.fiskmods.heroes.pack.accessor.PackLoader;
import com.fiskmods.heroes.pack.js.JSScript;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;

import javax.script.Bindings;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

/**
 * Loads the built-in FiskHeroes heropack from the mod JAR/classpath AND any external
 * FiskHeroes-compatible heropacks (.zip or folder) placed in `<gameDir>/fiskheroes/`.
 */
public enum HeroPackEngine {
    INSTANCE;

    public record LoadReport(int packCount, int heroCount, int iterationCount, int powerCount, List<String> errors) {}
    public record PackFilterEntry(String domain, String name) {}

    private volatile boolean initialized = false;
    private LoadReport lastReport = new LoadReport(0, 0, 0, 0, List.of());
    private final Map<String, String> remaps = new LinkedHashMap<>();
    private final Map<String, String> packNamesByDomain = new LinkedHashMap<>();

    public synchronized LoadReport reloadAll(Path externalPacksDir) {
        List<String> errors = new ArrayList<>();
        HeroRegistry.INSTANCE.clear();
        PowerRegistry.INSTANCE.clear();
        FabricatorRegistry.INSTANCE.clear();
        FabricatorCriteriaTracker.clearCache();
        HeroTextureResolver.clearCache();
        remaps.clear();
        packNamesByDomain.clear();

        if (externalPacksDir != null) {
            try {
                if (externalPacksDir.getParent() != null && Files.exists(externalPacksDir.getParent())) {
                    Files.createDirectories(externalPacksDir);
                }
            } catch (Exception ignored) {}
        }

        // 1. Rebuild unified multi-pack index (built-in + external ZIPs/dirs, case-insensitive)
        HeroPackResourceIndex.INSTANCE.rebuild(externalPacksDir);
        com.fiskmods.heroes.common.item.weapon.FiskTagWeaponRegistry.INSTANCE.loadAll();

        Map<ResourceLocation, String> externalScripts = new LinkedHashMap<>();
        Map<ResourceLocation, String> heroScripts = new LinkedHashMap<>();
        Map<ResourceLocation, String> powerJsons = new LinkedHashMap<>();
        Map<ResourceLocation, String> fabRecipeJsons = new LinkedHashMap<>();
        Map<ResourceLocation, String> fabNodeJsons = new LinkedHashMap<>();
        Map<String, Map<String, HeroIteration.Candidate>> altsByHero = new LinkedHashMap<>();

        List<HeroPackResourceIndex.HeropackMeta> metas = HeroPackResourceIndex.INSTANCE.getHeropackJsons();
        int packCount = metas.size();
        for (HeroPackResourceIndex.HeropackMeta meta : metas) {
            try {
                parseHeropackJson(meta.json(), altsByHero);
            } catch (Exception e) {
                errors.add("heropack.json (" + meta.sourceName() + "): " + e.getMessage());
                FiskHeroes.LOGGER.warn("Failed parsing heropack.json for {}: {}", meta.sourceName(), e.getMessage());
            }
        }

        // 2. Collect all powers, fabricator recipes/nodes, external hero JS, and hero scripts across ALL domains & nested depths
        for (HeroPackResourceIndex.IndexedResource res : HeroPackResourceIndex.INSTANCE.list("data/powers/", ".json")) {
            String id = res.relPath().substring("data/powers/".length(), res.relPath().length() - 5);
            try {
                powerJsons.put(ResourceLocation.fromNamespaceAndPath(res.domain(), id), res.entry().readString());
            } catch (Exception e) {
                errors.add("Reading power " + res.key() + ": " + e.getMessage());
            }
        }
        for (HeroPackResourceIndex.IndexedResource res : HeroPackResourceIndex.INSTANCE.list("data/fabricator/recipes/", ".json")) {
            String id = res.relPath().substring("data/fabricator/recipes/".length(), res.relPath().length() - 5);
            try {
                fabRecipeJsons.put(ResourceLocation.fromNamespaceAndPath(res.domain(), id), res.entry().readString());
            } catch (Exception e) {
                errors.add("Reading fabricator recipe " + res.key() + ": " + e.getMessage());
            }
        }
        for (HeroPackResourceIndex.IndexedResource res : HeroPackResourceIndex.INSTANCE.list("data/fabricator/nodes/", ".json")) {
            String id = res.relPath().substring("data/fabricator/nodes/".length(), res.relPath().length() - 5);
            try {
                fabNodeJsons.put(ResourceLocation.fromNamespaceAndPath(res.domain(), id), res.entry().readString());
            } catch (Exception e) {
                errors.add("Reading fabricator node " + res.key() + ": " + e.getMessage());
            }
        }
        for (HeroPackResourceIndex.IndexedResource res : HeroPackResourceIndex.INSTANCE.list("data/heroes/", ".js")) {
            String afterHeroes = res.relPath().substring("data/heroes/".length(), res.relPath().length() - 3);
            try {
                String content = HeroPackResourceIndex.stripBom(res.entry().readString());
                if (afterHeroes.startsWith("external/")) {
                    String extId = afterHeroes.substring("external/".length());
                    externalScripts.put(ResourceLocation.fromNamespaceAndPath(res.domain(), extId), content);
                } else {
                    heroScripts.put(ResourceLocation.fromNamespaceAndPath(res.domain(), afterHeroes), content);
                }
            } catch (Exception e) {
                errors.add("Reading hero JS " + res.key() + ": " + e.getMessage());
            }
        }

        // 3. Parse all Powers & Fabricator Recipes/Nodes FIRST
        for (Map.Entry<ResourceLocation, String> entry : powerJsons.entrySet()) {
            try {
                Power power = Power.parse(entry.getKey().toString(), entry.getValue());
                PowerRegistry.INSTANCE.register(power);
            } catch (Exception e) {
                errors.add("Power " + entry.getKey() + ": " + e.getMessage());
                FiskHeroes.LOGGER.warn("Failed parsing power {}: {}", entry.getKey(), e.getMessage());
            }
        }
        for (Map.Entry<ResourceLocation, String> entry : fabRecipeJsons.entrySet()) {
            try {
                FabricatorRegistry.INSTANCE.registerRecipe(FabricatorRecipe.parse(entry.getKey().toString(), entry.getValue()));
            } catch (Exception e) {
                errors.add("FabricatorRecipe " + entry.getKey() + ": " + e.getMessage());
            }
        }
        for (Map.Entry<ResourceLocation, String> entry : fabNodeJsons.entrySet()) {
            try {
                FabricatorRegistry.INSTANCE.registerNode(FabricatorNode.parse(entry.getKey().toString(), entry.getValue()));
            } catch (Exception e) {
                errors.add("FabricatorNode " + entry.getKey() + ": " + e.getMessage());
            }
        }

        // 4. Pre-compile External Hero JS libraries
        Map<ResourceLocation, JSScript> compiledExternals = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, String> entry : externalScripts.entrySet()) {
            try {
                compiledExternals.put(entry.getKey(), JSScript.compile(entry.getValue()));
            } catch (Exception e) {
                errors.add("External JS " + entry.getKey() + ": " + e.getMessage());
                FiskHeroes.LOGGER.warn("Failed compiling external JS {}: {}", entry.getKey(), e.getMessage());
            }
        }

        // 5. Compile & Execute every Hero JS script
        for (Map.Entry<ResourceLocation, String> entry : heroScripts.entrySet()) {
            ResourceLocation heroId = entry.getKey();
            try {
                JSScript script = JSScript.compile(entry.getValue());
                JSHero jsHero = new JSHero();
                AtomicBoolean evaluated = new AtomicBoolean(false);
                script.requireBindings();
                script.bind("PackLoader", PackLoader.INSTANCE);
                script.bind("implement", (Function<String, Bindings>) path ->
                        implementExternal(path, compiledExternals, evaluated));
                script.eval();
                evaluated.set(true);
                script.invoke("init", jsHero);
                Hero hero = jsHero.build();
                HeroRegistry.INSTANCE.register(heroId, hero, altsByHero.get(heroId.toString()));
            } catch (Exception e) {
                errors.add("Hero " + heroId + ": " + e.getMessage());
                FiskHeroes.LOGGER.warn("Failed loading hero {}: {}", heroId, e.getMessage());
            }
        }

        FabricatorRegistry.INSTANCE.ensureNodesAndRecipesForVisibleHeroes();
        HeroRegistry.INSTANCE.rebuildIconIndices();
        this.initialized = true;
        this.lastReport = new LoadReport(
                packCount,
                HeroRegistry.INSTANCE.size(),
                HeroIteration.getValues().size(),
                PowerRegistry.INSTANCE.size(),
                Collections.unmodifiableList(errors)
        );
        FiskHeroes.LOGGER.info("Loaded {} HeroPack(s): {} heroes ({} iterations), {} powers, {} warning(s)",
                lastReport.packCount(), lastReport.heroCount(), lastReport.iterationCount(),
                lastReport.powerCount(), errors.size());
        return lastReport;
    }

    public boolean isInitialized() {
        return initialized;
    }

    public LoadReport getLastReport() {
        return lastReport;
    }

    public Map<String, String> getRemaps() {
        return Collections.unmodifiableMap(remaps);
    }

    /**
     * Returns every HeroPack domain that contains at least 1 non-hidden hero, with built-in
     * {@code fiskheroes} listed first as "Fisk's Superheroes".
     */
    public synchronized List<PackFilterEntry> getVisiblePacks() {
        Set<String> activeDomains = new LinkedHashSet<>();
        for (Hero h : HeroRegistry.INSTANCE.getAllHeroes()) {
            if (!h.isHidden()) {
                activeDomains.add(h.getDomain().toLowerCase(Locale.ROOT));
            }
        }
        List<PackFilterEntry> list = new ArrayList<>();
        if (activeDomains.remove(FiskHeroes.MODID)) {
            list.add(new PackFilterEntry(FiskHeroes.MODID, "Fisk's Superheroes"));
        }
        List<String> rest = new ArrayList<>(activeDomains);
        Collections.sort(rest);
        for (String d : rest) {
            list.add(new PackFilterEntry(d, packNamesByDomain.getOrDefault(d, d)));
        }
        return list;
    }

    private Bindings implementExternal(String rawPath, Map<ResourceLocation, JSScript> externals, AtomicBoolean evaluated) {
        if (evaluated.get()) {
            throw new IllegalStateException("implement() cannot be invoked dynamically!");
        }
        ResourceLocation loc = ResourceLocation.parse(FiskHeroes.namespace(rawPath.toLowerCase(Locale.ROOT)));
        String p = loc.getPath();
        if (p.endsWith(".js")) {
            p = p.substring(0, p.length() - 3);
        }
        if (p.startsWith("external/")) {
            p = p.substring("external/".length());
        }
        ResourceLocation key = ResourceLocation.fromNamespaceAndPath(loc.getNamespace(), p);
        JSScript ext = externals.get(key);
        if (ext == null) {
            throw new RuntimeException("External hero JS file not found: " + rawPath + " (resolved: " + key + ")");
        }
        try {
            Bindings b = com.fiskmods.heroes.pack.js.JSExecutor.createBindings();
            b.put("PackLoader", PackLoader.INSTANCE);
            b.put("implement", (Function<String, Bindings>) subPath -> implementExternal(subPath, externals, evaluated));
            return ext.evalWith(b);
        } catch (Exception e) {
            throw new RuntimeException("Failed instantiating external " + rawPath, e);
        }
    }

    private String parseHeropackJson(String raw, Map<String, Map<String, HeroIteration.Candidate>> altsByHero) {
        JsonObject root = JsonParser.parseString(HeroPackResourceIndex.stripBom(raw)).getAsJsonObject();
        String domain = root.has("domain") ? root.get("domain").getAsString().toLowerCase(Locale.ROOT) : FiskHeroes.MODID;
        if (root.has("name") && root.get("name").isJsonPrimitive()) {
            packNamesByDomain.putIfAbsent(domain, root.get("name").getAsString());
        }

        if (root.has("dataVars") && root.get("dataVars").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("dataVars").entrySet()) {
                String varName = e.getKey();
                if (e.getValue().isJsonPrimitive()) {
                    DataVarRegistry.registerDynamic(domain, varName, e.getValue().getAsString(), false, true, null);
                } else if (e.getValue().isJsonObject()) {
                    JsonObject o = e.getValue().getAsJsonObject();
                    String type = o.has("type") ? o.get("type").getAsString() : "FLOAT";
                    boolean reset = o.has("resetWithoutSuit") && o.get("resetWithoutSuit").getAsBoolean();
                    boolean resetOnDeath = !o.has("resetOnDeath") || !o.get("resetOnDeath").isJsonPrimitive() || o.get("resetOnDeath").getAsBoolean();
                    Object customDefault = null;
                    if (o.has("default") && o.get("default").isJsonPrimitive()) {
                        var prim = o.get("default").getAsJsonPrimitive();
                        if (prim.isBoolean()) customDefault = prim.getAsBoolean();
                        else if (prim.isNumber()) customDefault = prim.getAsDouble();
                        else customDefault = prim.getAsString();
                    }
                    DataVarRegistry.registerDynamic(domain, varName, type, reset, resetOnDeath, customDefault);
                }
            }
        }

        if (root.has("damageTypes") && root.get("damageTypes").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("damageTypes").entrySet()) {
                if (e.getValue().isJsonPrimitive()) {
                    DamageType.register(e.getKey(), e.getValue().getAsString());
                }
            }
        }

        if (root.has("remap") && root.get("remap").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("remap").entrySet()) {
                if (e.getValue().isJsonPrimitive()) {
                    remaps.put(FiskHeroes.namespace(e.getKey().toLowerCase(Locale.ROOT)),
                            FiskHeroes.namespace(e.getValue().getAsString().toLowerCase(Locale.ROOT)));
                }
            }
        }

        if (root.has("alts") && root.get("alts").isJsonObject()) {
            for (Map.Entry<String, JsonElement> heroEntry : root.getAsJsonObject("alts").entrySet()) {
                if (!heroEntry.getValue().isJsonObject()) continue;
                String heroKey = FiskHeroes.namespace(heroEntry.getKey().toLowerCase(Locale.ROOT));
                Map<String, HeroIteration.Candidate> candMap = altsByHero.computeIfAbsent(heroKey, k -> new LinkedHashMap<>());
                for (Map.Entry<String, JsonElement> altEntry : heroEntry.getValue().getAsJsonObject().entrySet()) {
                    String altKey = altEntry.getKey().toLowerCase(Locale.ROOT);
                    JsonElement val = altEntry.getValue();
                    if (val.isJsonPrimitive()) {
                        candMap.put(altKey, new HeroIteration.Candidate(domain, val.getAsString()));
                    } else if (val.isJsonObject()) {
                        JsonObject obj = val.getAsJsonObject();
                        String altName = obj.has("name") ? obj.get("name").getAsString() : null;
                        HeroIteration.Candidate c = new HeroIteration.Candidate(domain, altName);
                        if (obj.has("vanity")) c.vanity = obj.get("vanity").getAsString();
                        if (obj.has("soundProfile")) c.soundProfile = obj.get("soundProfile").getAsString();
                        if (obj.has("maskToggleTicks")) c.maskToggleTicks = obj.get("maskToggleTicks").getAsInt();
                        if (obj.has("disableMaskToggle")) c.disableMask = obj.get("disableMaskToggle").getAsBoolean();
                        if (obj.has("armor") && obj.get("armor").isJsonObject()) {
                            JsonObject armorObj = obj.getAsJsonObject("armor");
                            if (armorObj.has("HELMET")) c.armor[0] = armorObj.get("HELMET").getAsString();
                            if (armorObj.has("CHESTPLATE")) c.armor[1] = armorObj.get("CHESTPLATE").getAsString();
                            if (armorObj.has("LEGGINGS")) c.armor[2] = armorObj.get("LEGGINGS").getAsString();
                            if (armorObj.has("BOOTS")) c.armor[3] = armorObj.get("BOOTS").getAsString();
                        }
                        candMap.put(altKey, c);
                    }
                }
            }
        }

        return domain;
    }
}
