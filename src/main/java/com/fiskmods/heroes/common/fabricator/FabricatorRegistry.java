package com.fiskmods.heroes.common.fabricator;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.hero.Modifier;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public enum FabricatorRegistry {
    INSTANCE;

    private final Map<String, FabricatorRecipe> recipes = new ConcurrentHashMap<>();
    private final Map<String, FabricatorNode> nodes = new ConcurrentHashMap<>();

    public void clear() {
        recipes.clear();
        nodes.clear();
    }

    public void registerRecipe(FabricatorRecipe recipe) {
        recipes.put(recipe.heroId, recipe);
    }

    public void registerNode(FabricatorNode node) {
        nodes.put(node.id, node);
    }

    public FabricatorRecipe getRecipe(String heroId) {
        if (heroId == null) return null;
        return recipes.get(FiskHeroes.namespace(heroId));
    }

    public FabricatorNode getNode(String nodeId) {
        if (nodeId == null) return null;
        return nodes.get(FiskHeroes.namespace(nodeId));
    }

    public Collection<FabricatorRecipe> getAllRecipes() {
        return Collections.unmodifiableCollection(recipes.values());
    }

    public Collection<FabricatorNode> getAllNodes() {
        return Collections.unmodifiableCollection(nodes.values());
    }

    public int recipeCount() { return recipes.size(); }
    public int nodeCount() { return nodes.size(); }

    /**
     * Ensures every non-hidden hero across all loaded HeroPacks has both a FabricatorRecipe
     * and a FabricatorNode (e.g. fixes {@code infinitystones:space_stone}, whose pack ships the
     * hero/power/renderer/textures but omits its fabricator JSON files).
     */
    public void ensureNodesAndRecipesForVisibleHeroes() {
        Set<String> coveredSuits = new HashSet<>();
        Map<String, String> domainRootNode = new HashMap<>();

        for (FabricatorNode node : nodes.values()) {
            if (node.suitName != null && !node.suitName.isEmpty()) {
                coveredSuits.add(FiskHeroes.namespace(node.suitName).toLowerCase(Locale.ROOT));
            } else if (node.requirements.isEmpty() && !node.isLevelable) {
                int colon = node.id.indexOf(':');
                if (colon > 0) {
                    String dom = node.id.substring(0, colon).toLowerCase(Locale.ROOT);
                    domainRootNode.putIfAbsent(dom, node.id);
                }
            }
        }

        // Identify domains where every declared recipe is cosmic (e.g. infinitystones)
        Map<String, int[]> domainRecipeCounts = new HashMap<>();
        for (FabricatorRecipe recipe : recipes.values()) {
            int colon = recipe.heroId.indexOf(':');
            String dom = colon > 0 ? recipe.heroId.substring(0, colon).toLowerCase(Locale.ROOT) : FiskHeroes.MODID;
            int[] counts = domainRecipeCounts.computeIfAbsent(dom, k -> new int[2]);
            counts[0]++;
            if (recipe.isCosmic) counts[1]++;
        }
        Set<String> cosmicDomains = new HashSet<>();
        for (Map.Entry<String, int[]> e : domainRecipeCounts.entrySet()) {
            if (e.getValue()[0] > 0 && e.getValue()[0] == e.getValue()[1]) {
                cosmicDomains.add(e.getKey());
            }
        }

        for (Hero hero : HeroRegistry.INSTANCE.getAllHeroes()) {
            if (hero.isHidden()) continue;
            String heroId = hero.getName();
            String heroKey = heroId.toLowerCase(Locale.ROOT);
            int tier = hero.getTier() != null ? hero.getTier().tier : 1;
            String domain = hero.getDomain().toLowerCase(Locale.ROOT);
            boolean cosmic = cosmicDomains.contains(domain) || tier >= 10;

            if (getRecipe(heroId) == null) {
                Map<String, Integer> items = new LinkedHashMap<>();
                if (cosmic) {
                    items.put("fiskheroes:tutridium_gem", 25);
                    items.put("fiskheroes:eternium_shard", 15);
                } else if (tier >= 7) {
                    items.put("fiskheroes:tutridium_gem", 12);
                    items.put("minecraft:gold_ingot", 16);
                } else if (tier >= 4) {
                    items.put("fiskheroes:tutridium_gem", 6);
                    items.put("minecraft:iron_ingot", 16);
                } else {
                    items.put("minecraft:iron_ingot", 12);
                    items.put("minecraft:gold_ingot", 4);
                }
                registerRecipe(new FabricatorRecipe(heroId, cosmic, items));
            }

            if (!coveredSuits.contains(heroKey)) {
                Set<String> reqs = new TreeSet<>();
                String root = domainRootNode.get(domain);
                if (root != null && nodes.containsKey(root)) {
                    reqs.add(root);
                }
                String tierNode = tier <= 1 ? "fiskheroes:tier1"
                        : tier <= 3 ? "fiskheroes:tier2_3"
                        : tier <= 5 ? "fiskheroes:tier4_5"
                        : tier <= 7 ? "fiskheroes:tier6_7"
                        : tier <= 9 ? "fiskheroes:tier8_9"
                        : "fiskheroes:tier10";
                if (nodes.containsKey(tierNode)) {
                    reqs.add(tierNode);
                }
                if (cosmic && nodes.containsKey("fiskheroes:cosmic")) {
                    reqs.add("fiskheroes:cosmic");
                }
                boolean hasTeleport = hero.getModifierEntries().anyMatch(m -> m.modifier == Modifier.TELEPORTATION);
                if (hasTeleport && nodes.containsKey("fiskheroes:teleportation")) {
                    reqs.add("fiskheroes:teleportation");
                }
                boolean hasShield = hero.getModifierEntries().anyMatch(m -> m.modifier == Modifier.SHIELD);
                if (hasShield && nodes.containsKey("fiskheroes:defense")) {
                    reqs.add("fiskheroes:defense");
                }

                String nodeId = nodes.containsKey(heroId) ? heroId + "_suit" : heroId;
                FabricatorNode node = new FabricatorNode(
                        nodeId,
                        heroId,
                        null,
                        null,
                        null,
                        false,
                        false,
                        false,
                        reqs,
                        Collections.emptyMap(),
                        Collections.emptyList()
                );
                registerNode(node);
                coveredSuits.add(heroKey);
            }
        }
    }
}
