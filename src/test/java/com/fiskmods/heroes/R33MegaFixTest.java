package com.fiskmods.heroes;

import com.fiskmods.heroes.common.data.DataVarRegistry;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.hero.AttributeProfile;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.pack.HeroPackEngine;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.fiskmods.heroes.pack.accessor.entity.JSTeam;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class R33MegaFixTest {
    private static final Path PROJECT_ROOT = findProjectRoot();
    private static final Path RES_ROOT = PROJECT_ROOT.resolve("src/main/resources");
    private static final Path SRC_ROOT = PROJECT_ROOT.resolve("src/main/java");

    private static Path findProjectRoot() {
        Path cur = Path.of("").toAbsolutePath();
        while (cur != null) {
            if (Files.isDirectory(cur.resolve("src/main/resources")) && Files.isDirectory(cur.resolve("src/main/java"))) {
                return cur;
            }
            cur = cur.getParent();
        }
        return Path.of("C:/Users/yigit/.gemini/antigravity/scratch/fiskheroes-1.21.1");
    }

    @BeforeAll
    static void initPacks() {
        HeroPackEngine.INSTANCE.reloadAll(null);
    }

    @Test
    void testCopiedTabulaAndShapeAssetsPresent() throws Exception {
        try (var s = Files.list(RES_ROOT.resolve("assets/fiskheroes/models/tabula"))) {
            assertTrue(s.filter(p -> p.toString().endsWith(".tbl")).count() >= 13,
                    "Expected at least 13 fiskheroes .tbl models");
        }
        try (var s = Files.list(RES_ROOT.resolve("assets/fisktag/models/tabula"))) {
            assertTrue(s.filter(p -> p.toString().endsWith(".tbl")).count() >= 15,
                    "Expected at least 15 fisktag .tbl models");
        }
        try (var s = Files.list(RES_ROOT.resolve("assets/fiskheroes/models/shapes"))) {
            assertTrue(s.filter(p -> p.toString().endsWith(".json")).count() >= 6,
                    "Expected at least 6 shape JSONs");
        }
        assertTrue(Files.exists(RES_ROOT.resolve("assets/fiskheroes/textures/stitchers/mk46_helmet.json")),
                "mk46_helmet.json stitcher must be present");
    }

    @Test
    void testDedicatedServerSafetyNoClientImportsInCommonItems() throws Exception {
        String bullet = Files.readString(SRC_ROOT.resolve("com/fiskmods/heroes/common/item/ItemBullet.java"), StandardCharsets.UTF_8);
        String armor = Files.readString(SRC_ROOT.resolve("com/fiskmods/heroes/common/hero/ItemHeroArmor.java"), StandardCharsets.UTF_8);
        assertFalse(bullet.contains("import net.minecraft.client."), "ItemBullet must not import client classes");
        assertFalse(armor.contains("import net.minecraft.client."), "ItemHeroArmor must not import client classes");
    }

    @Test
    void testJSTeamAndDisplayTypeContext() {
        assertEquals("null", JSTeam.NULL.name());
        JSEntity.setDisplayType("DISPLAY_STAND");
        try {
            assertEquals("DISPLAY_STAND", JSEntity.getCurrentDisplayType());
        } finally {
            JSEntity.clearDisplayType();
        }
        assertNull(JSEntity.getCurrentDisplayType());
    }

    @Test
    void testDataVarPrevResolutionAndNullableVars() {
        assertNotNull(DataVarRegistry.getDefaultValue("fiskheroes:flight_roll_timer"));
        HeroEntityData data = new HeroEntityData();
        data.setInterpolated("fiskheroes:flight_timer", 0.75F);
        assertEquals(0.75F, data.getFloat("fiskheroes:flight_timer"), 1e-4F);
        assertEquals(0.75F, data.getFloat("fiskheroes:prev_flight_timer"), 1e-4F);
        assertNull(data.getRaw("fiskheroes:tentacles"), "Unset tentacles must be null, not 0.0F");
        assertNull(data.getRaw("fiskheroes:equipped_quiver"), "Unset equipped_quiver must be null, not 0.0F");
    }

    @Test
    void testAttributeProfileInheritReplacesInsteadOfStacking() {
        AttributeProfile base = new AttributeProfile();
        base.addAttribute("PUNCH_DAMAGE", 10.5, 0);
        base.addAttribute("FALL_RESISTANCE", 1.0, 1);

        AttributeProfile weak = new AttributeProfile();
        weak.addAttribute("PUNCH_DAMAGE", 6.5, 0);
        weak.inheritDefaults();
        weak.postInit(base);

        // ETERNIUM profile must replace punch damage (6.5) rather than summing with default (10.5)
        double basePunch = base.compute(com.fiskmods.heroes.common.hero.ArmorAttribute.PUNCH_DAMAGE, 0.0,
                com.fiskmods.heroes.common.hero.Tier.get(9));
        double weakPunch = weak.compute(com.fiskmods.heroes.common.hero.ArmorAttribute.PUNCH_DAMAGE, 0.0,
                com.fiskmods.heroes.common.hero.Tier.get(6));
        assertEquals(10.5, basePunch, 1e-4);
        assertEquals(6.5, weakPunch, 1e-4, "inheritDefaults must replace overridden attributes instead of stacking");
        assertEquals(1.0, weak.computeFallReductionFraction(), 1e-4, "Non-overridden op-1 FALL_RESISTANCE must still inherit");
    }

    @Test
    void testSurvivalTagsLootTablesAndBiomeModifiersValid() throws Exception {
        // Pickaxe tag includes formerly missing blocks
        JsonObject pick = JsonParser.parseString(
                Files.readString(RES_ROOT.resolve("data/minecraft/tags/block/mineable/pickaxe.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        String pickStr = pick.toString();
        assertTrue(pickStr.contains("fiskheroes:compacted_lunar_soil"));
        assertTrue(pickStr.contains("fiskheroes:chiseled_lunar_rock_bricks"));
        assertTrue(pickStr.contains("fiskheroes:polished_lunar_rock_bricks"));

        assertTrue(Files.exists(RES_ROOT.resolve("data/minecraft/tags/block/needs_stone_tool.json")));
        assertTrue(Files.exists(RES_ROOT.resolve("data/minecraft/tags/block/mineable/shovel.json")));
        assertTrue(Files.exists(RES_ROOT.resolve("data/minecraft/tags/block/mineable/axe.json")));

        // Creetle Overworld spawns & entity loot table
        assertTrue(Files.exists(RES_ROOT.resolve("data/fiskheroes/tags/worldgen/biome/has_creetles.json")));
        assertTrue(Files.exists(RES_ROOT.resolve("data/fiskheroes/neoforge/biome_modifier/add_creetle_spawns.json")));
        JsonObject creetleLoot = JsonParser.parseString(
                Files.readString(RES_ROOT.resolve("data/fiskheroes/loot_table/entities/creetle.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        assertTrue(creetleLoot.toString().contains("fiskheroes:creetle_shell"));

        // Fabricator anti-dupe condition
        for (String fab : List.of("suit_fabricator.json", "cosmic_suit_fabricator.json")) {
            String raw = Files.readString(RES_ROOT.resolve("data/fiskheroes/loot_table/blocks/" + fab), StandardCharsets.UTF_8);
            assertTrue(raw.contains("block_state_property") && raw.contains("\"front\": \"false\""),
                    fab + " must check front=false to prevent explosion duplication");
        }

        // All biome modifiers use valid HolderSet syntax
        Path bmDir = RES_ROOT.resolve("data/fiskheroes/neoforge/biome_modifier");
        try (var stream = Files.list(bmDir)) {
            for (Path p : stream.filter(x -> x.toString().endsWith(".json")).toList()) {
                JsonObject obj = JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonObject();
                JsonElement b = obj.get("biomes");
                if (b != null && b.isJsonPrimitive() && b.getAsString().startsWith("#")) {
                    String tagId = b.getAsString().substring(1);
                    String[] parts = tagId.split(":", 2);
                    if (!"minecraft".equals(parts[0])) {
                        Path tagPath = RES_ROOT.resolve("data/" + parts[0] + "/tags/worldgen/biome/" + parts[1] + ".json");
                        assertTrue(Files.exists(tagPath), "Missing biome tag " + tagId + " referenced by " + p.getFileName());
                    }
                }
            }
        }

        // Key recipes use 1.21.1 syntax
        for (String r : List.of("eternium_stone.json", "supercharged_eternium.json", "nexus_soil.json",
                "moonshroom_bricks_from_moonshroom.json", "unstable_quantum_matter_bricks.json",
                "suit_core_tutrite.json", "katana_from_chokuto.json", "pizza_dough.json", "tomato_sauce.json")) {
            Path p = RES_ROOT.resolve("data/fiskheroes/recipe/" + r);
            assertTrue(Files.exists(p), "Missing r33 recipe: " + r);
            String raw = Files.readString(p, StandardCharsets.UTF_8);
            assertFalse(raw.contains("\"forge:"), "Legacy forge: tag found in " + r);
        }

        // HeroEmissiveArmorLayer dead class deleted
        assertFalse(Files.exists(SRC_ROOT.resolve("com/fiskmods/heroes/client/render/HeroEmissiveArmorLayer.java")));

        // Keybind -1 allowed on Hero
        assertFalse(HeroRegistry.INSTANCE.getHero("fiskheroes:doctor_strange").getKeyBindsMatching(-1).isEmpty()
                && HeroRegistry.INSTANCE.getHero("fiskheroes:captain_cold").getKeyBindsMatching(-1).isEmpty(),
                "At least one hero with slot -1 AIM keybind must return it from getKeyBindsMatching(-1)");
        assertTrue(HeroRegistry.INSTANCE.getHero("fiskheroes:captain_cold").hasKeyBinding("AIM")
                || HeroRegistry.INSTANCE.getHero("fiskheroes:doctor_strange").hasKeyBinding("AIM"),
                "Hero.hasKeyBinding(String) must accept slot -1 bindings");
    }

    @Test
    void testDeadVersionMatchesR33() {
        assertTrue(FiskHeroes.VERSION.startsWith("2.4.0-r"), "Expected 2.4.0-r* version, got " + FiskHeroes.VERSION);
    }
}
