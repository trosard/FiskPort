package com.fiskmods.heroes;

import com.fiskmods.heroes.common.fabricator.FabricatorNode;
import com.fiskmods.heroes.common.fabricator.FabricatorRecipe;
import com.fiskmods.heroes.common.fabricator.FabricatorRegistry;
import com.fiskmods.heroes.common.fabricator.NodeSelector;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.pack.HeroPackEngine;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class R39SuitDatabaseParityTest {
    private static Path findExternalPacksDir() {
        Path cwd = Path.of("").toAbsolutePath().normalize();
        String[] candidates = {
                "run/fiskheroes",
                "../run/fiskheroes",
                "../../run/fiskheroes",
                "../../../run/fiskheroes",
                "fiskheroes"
        };
        for (String rel : candidates) {
            Path p = cwd.resolve(rel).normalize();
            if (Files.isDirectory(p)) {
                return p;
            }
        }
        return Path.of("C:/Users/yigit/.gemini/antigravity/scratch/fiskheroes-1.21.1/run/fiskheroes");
    }

    @BeforeAll
    static void loadAll() {
        HeroPackEngine.INSTANCE.reloadAll(findExternalPacksDir());
    }

    @Test
    void testVersionIsR39() {
        assertTrue(FiskHeroes.VERSION.startsWith("2.4.0-r"), "Unexpected version: " + FiskHeroes.VERSION);
    }

    @Test
    void testSpaceStoneAndAllVisibleHeroesHaveNodesAndRecipes() {
        Hero spaceStone = HeroRegistry.INSTANCE.getHero("infinitystones:space_stone");
        assertNotNull(spaceStone, "infinitystones:space_stone must be registered in HeroRegistry");
        assertFalse(spaceStone.isHidden(), "infinitystones:space_stone is not hidden");

        FabricatorNode spaceNode = FabricatorRegistry.INSTANCE.getNode("infinitystones:space_stone");
        assertNotNull(spaceNode, "infinitystones:space_stone must have a FabricatorNode");
        assertEquals("infinitystones:space_stone", spaceNode.suitName);
        assertTrue(spaceNode.requirements.contains("infinitystones:jmcthp"),
                "space_stone node should link to infinitystones:jmcthp hub, got: " + spaceNode.requirements);
        assertTrue(spaceNode.requirements.contains("fiskheroes:cosmic"),
                "space_stone node should require fiskheroes:cosmic, got: " + spaceNode.requirements);

        FabricatorRecipe spaceRecipe = FabricatorRegistry.INSTANCE.getRecipe("infinitystones:space_stone");
        assertNotNull(spaceRecipe, "infinitystones:space_stone must have a FabricatorRecipe");
        assertTrue(spaceRecipe.isCosmic, "space_stone recipe should be cosmic");
        assertFalse(spaceRecipe.getItems().isEmpty(), "space_stone recipe should have items");

        Set<String> suitsWithNode = new HashSet<>();
        for (FabricatorNode node : FabricatorRegistry.INSTANCE.getAllNodes()) {
            if (node.suitName != null) {
                suitsWithNode.add(FiskHeroes.namespace(node.suitName).toLowerCase(Locale.ROOT));
            }
        }

        List<String> missingNodes = new ArrayList<>();
        List<String> missingRecipes = new ArrayList<>();
        for (Hero hero : HeroRegistry.INSTANCE.getAllHeroes()) {
            if (hero.isHidden()) continue;
            String id = hero.getName().toLowerCase(Locale.ROOT);
            if (!suitsWithNode.contains(id)) {
                missingNodes.add(id);
            }
            if (FabricatorRegistry.INSTANCE.getRecipe(id) == null) {
                missingRecipes.add(id);
            }
        }
        assertTrue(missingNodes.isEmpty(), "Visible heroes missing FabricatorNode: " + missingNodes);
        assertTrue(missingRecipes.isEmpty(), "Visible heroes missing FabricatorRecipe: " + missingRecipes);
    }

    @Test
    void testFullHeroNamesNotTruncated() {
        Hero mark1 = HeroRegistry.INSTANCE.getHero("sind:mark1");
        Hero mark10 = HeroRegistry.INSTANCE.getHero("sind:mark10");
        assertNotNull(mark1);
        assertNotNull(mark10);
        String m1 = HeroIteration.formatHero(mark1.getDefault());
        String m10 = HeroIteration.formatHero(mark10.getDefault());
        assertEquals("Iron Man (Mark 01 (I), \u00A7eReforged)", m1);
        assertTrue(m10.startsWith("Iron Man (Mark 10 (X)"), "Unexpected mark10 name: " + m10);
        assertNotEquals(m1, m10, "Distinct Iron Man suits must not collapse to the same name");

        FabricatorNode powerStoneNode = FabricatorRegistry.INSTANCE.getNode("infinitystones:power_stone");
        assertNotNull(powerStoneNode);
        assertEquals("Power Stone (The Orb)", powerStoneNode.getLocalizedName());

        FabricatorNode spaceStoneNode = FabricatorRegistry.INSTANCE.getNode("infinitystones:space_stone");
        assertNotNull(spaceStoneNode);
        assertEquals("Space Stone", spaceStoneNode.getLocalizedName());

        // Check multiple sind Iron Man suits stay unique
        Set<String> seenMarkNames = new HashSet<>();
        for (Hero h : HeroRegistry.INSTANCE.getAllHeroes()) {
            if (h.getDomain().equals("sind") && h.getPath().startsWith("mark") && !h.isHidden()) {
                String formatted = HeroIteration.formatHero(h.getDefault());
                assertFalse(formatted.equals("Iron Man"), "Iron Man suit truncated: " + h.getName() + " -> " + formatted);
                seenMarkNames.add(formatted);
            }
        }
        assertTrue(seenMarkNames.size() >= 10, "Expected >=10 distinct formatted Iron Man names in sind, got " + seenMarkNames.size());
    }

    @Test
    void testNodeSelectorSearchAndDomainFilter() {
        FabricatorNode spaceNode = FabricatorRegistry.INSTANCE.getNode("infinitystones:space_stone");
        FabricatorNode mark1Node = FabricatorRegistry.INSTANCE.getNode("sind:mark1");
        assertNotNull(spaceNode);
        assertNotNull(mark1Node);

        assertTrue(NodeSelector.matches(spaceNode, ""));
        assertTrue(NodeSelector.matches(spaceNode, "Space Stone"));
        assertTrue(NodeSelector.matches(spaceNode, "@infinitystones"));
        assertTrue(NodeSelector.matches(spaceNode, "@infinity space"));
        assertFalse(NodeSelector.matches(spaceNode, "@sind"));

        assertTrue(NodeSelector.matches(mark1Node, "Mark 01"));
        assertTrue(NodeSelector.matches(mark1Node, "@sind mark 01"));
        assertFalse(NodeSelector.matches(mark1Node, "@infinitystones"));
    }

    @Test
    void testDedicatedServerSafetyFabricatorClasses() throws Exception {
        Class<?>[] commonClasses = {
                FabricatorRegistry.class,
                FabricatorNode.class,
                NodeSelector.class,
                HeroIteration.class
        };
        for (Class<?> c : commonClasses) {
            assertNotNull(c.getName());
            assertFalse(c.getName().contains(".client."), "Unexpected client class: " + c.getName());
        }
    }
}
