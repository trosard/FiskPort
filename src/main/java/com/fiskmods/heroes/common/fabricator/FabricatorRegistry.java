package com.fiskmods.heroes.common.fabricator;

import com.fiskmods.heroes.FiskHeroes;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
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
}
