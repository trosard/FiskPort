package com.fiskmods.heroes;

import com.fiskmods.heroes.common.data.DataVarRegistry;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.item.BulletRegistry;
import com.fiskmods.heroes.pack.HeroPackEngine;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

public class R30AuditFixesTest {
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
    void testSoundOverridesParsedAndResolved() {
        Hero ironMan = HeroRegistry.INSTANCE.getHero("fiskheroes:iron_man");
        assertNotNull(ironMan, "iron_man must be loaded");
        Hero.SoundOverrideProfile mk46 = ironMan.getSoundOverride("MK46");
        assertNotNull(mk46, "iron_man MK46 sound override must be parsed");
        assertTrue(mk46.getSuitSounds("MASK_OPEN").contains("fiskheroes:iron_man_mk46_mask_open"),
                "MK46 MASK_OPEN override must resolve to fiskheroes:iron_man_mk46_mask_open");
        assertTrue(mk46.getSuitSounds("MASK_CLOSE").contains("fiskheroes:iron_man_mk46_mask_close"),
                "MK46 MASK_CLOSE override must resolve to fiskheroes:iron_man_mk46_mask_close");

        Hero reverseFlash = HeroRegistry.INSTANCE.getHero("fiskheroes:reverse_flash");
        assertNotNull(reverseFlash, "reverse_flash must be loaded");
        Hero.SoundOverrideProfile neg = reverseFlash.getSoundOverride("NEGATIVE");
        assertNotNull(neg, "reverse_flash NEGATIVE sound override must be parsed");
        assertFalse(neg.isEmpty(), "NEGATIVE sound override profile must be non-empty");
    }

    @Test
    void testResetOnDeathAndBarrelRollVarsRegistered() {
        DataVarRegistry.registerDynamic("r30test", "transient_charge", "FLOAT", false, true, 0.0F);
        Set<String> resetKeys = DataVarRegistry.getResetOnDeathKeys();
        assertFalse(resetKeys.isEmpty(), "resetOnDeath keys must not be empty");
        assertTrue(resetKeys.contains("r30test:dyn/transient_charge"), "Dynamic resetOnDeath var must be tracked");
        assertNotNull(DataVarRegistry.getDefaultValue("fiskheroes:flight_roll_timer"),
                "fiskheroes:flight_roll_timer must be registered");
        assertNotNull(DataVarRegistry.getDefaultValue("fiskheroes:flight_roll_dir"),
                "fiskheroes:flight_roll_dir must be registered");
    }

    @Test
    void testAllRegisteredBlocksHaveLootTables() throws Exception {
        String modBlocksSrc = Files.readString(SRC_ROOT.resolve("com/fiskmods/heroes/common/block/ModBlocks.java"), StandardCharsets.UTF_8);
        Pattern pat = Pattern.compile("register(?:Block|DisplayBlock|DisplayStandBlock)\\(\\s*\"([a-z0-9_]+)\"");
        Matcher m = pat.matcher(modBlocksSrc);
        List<String> missing = new ArrayList<>();
        int count = 0;
        while (m.find()) {
            count++;
            String blockId = m.group(1);
            Path lt = RES_ROOT.resolve("data/fiskheroes/loot_table/blocks/" + blockId + ".json");
            if (!Files.exists(lt)) {
                missing.add(blockId);
            } else {
                JsonObject obj = JsonParser.parseString(Files.readString(lt, StandardCharsets.UTF_8)).getAsJsonObject();
                assertNotNull(obj.get("pools"), "Loot table must have pools: " + blockId);
            }
        }
        assertTrue(count >= 66, "Expected at least 66 registered blocks, found " + count);
        assertTrue(missing.isEmpty(), "Missing block loot tables: " + missing);
    }

    @Test
    void testAllEntityAndKeyItemBlockTranslationsPresent() throws Exception {
        String langRaw = Files.readString(RES_ROOT.resolve("assets/fiskheroes/lang/en_us.json"), StandardCharsets.UTF_8);
        JsonObject lang = JsonParser.parseString(langRaw).getAsJsonObject();

        String modEntitiesSrc = Files.readString(SRC_ROOT.resolve("com/fiskmods/heroes/common/entity/ModEntities.java"), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("register\\(\\s*\"([a-z0-9_]+)\"").matcher(modEntitiesSrc);
        List<String> missingEntities = new ArrayList<>();
        int entCount = 0;
        while (m.find()) {
            entCount++;
            String key = "entity.fiskheroes." + m.group(1);
            if (!lang.has(key)) missingEntities.add(key);
        }
        assertTrue(entCount >= 15, "Expected at least 15 entities, found " + entCount);
        assertTrue(missingEntities.isEmpty(), "Missing entity translations: " + missingEntities);

        assertTrue(lang.has("item.fiskheroes.fisktag_weapon"), "Missing item.fiskheroes.fisktag_weapon");
        assertTrue(lang.has("block.fiskheroes.heart_shaped_herb_plant"), "Missing block.fiskheroes.heart_shaped_herb_plant");
    }

    @Test
    void testNewRecipesAdvancementAndDimensionTypesValidJson() throws Exception {
        String[] recipes = {
                "treadmill.json", "pizza.json", "boxed_pizza.json", "nexus_soil.json",
                "rotten_tomato.json", "chiseled_lunar_rock_bricks.json", "polished_lunar_rock_bricks.json"
        };
        for (String r : recipes) {
            Path p = RES_ROOT.resolve("data/fiskheroes/recipe/" + r);
            assertTrue(Files.exists(p), "Missing recipe: " + r);
            JsonObject obj = JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonObject();
            assertTrue(obj.has("result"), "Recipe missing result: " + r);
            JsonObject res = obj.getAsJsonObject("result");
            assertTrue(res.has("id"), "1.21.1 recipe result must use 'id': " + r);
        }

        Path adv = RES_ROOT.resolve("data/fiskheroes/advancement/spodermen.json");
        assertTrue(Files.exists(adv), "Missing spodermen advancement");
        JsonObject advObj = JsonParser.parseString(Files.readString(adv, StandardCharsets.UTF_8)).getAsJsonObject();
        assertTrue(advObj.has("criteria"), "Advancement must define criteria");

        JsonObject moonDim = JsonParser.parseString(
                Files.readString(RES_ROOT.resolve("data/fiskheroes/dimension_type/moon.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("fiskheroes:moon", moonDim.get("effects").getAsString());

        JsonObject qrDim = JsonParser.parseString(
                Files.readString(RES_ROOT.resolve("data/fiskheroes/dimension_type/quantum_realm.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("fiskheroes:quantum_realm", qrDim.get("effects").getAsString());

        JsonObject qrBiome = JsonParser.parseString(
                Files.readString(RES_ROOT.resolve("data/fiskheroes/worldgen/biome/quantum_realm.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        String qrBiomeStr = qrBiome.toString();
        assertTrue(qrBiomeStr.contains("fiskheroes:patch_nexus_soil"), "quantum_realm biome must include patch_nexus_soil");
    }

    @Test
    void testBulletToleranceInvariantAndCreativeCount() {
        int valid = 0;
        for (BulletRegistry.Casing c : BulletRegistry.Casing.values()) {
            for (BulletRegistry.Propellant p : BulletRegistry.Propellant.values()) {
                if (p.power <= c.tolerance) {
                    valid++;
                }
            }
        }
        assertEquals(540, valid * BulletRegistry.Tip.values().length, "Valid bullet combinations must total 540");
        assertTrue(BulletRegistry.Propellant.DWARF_STAR.power > BulletRegistry.Casing.WOOD.tolerance,
                "Wood casing must reject Dwarf Star propellant");
    }

    @Test
    void testFabricatorTrackerAndHeartShapedHerbAssetsExist() throws Exception {
        Path herbBlock = RES_ROOT.resolve("assets/fiskheroes/blockstates/heart_shaped_herb_plant.json");
        assertTrue(Files.exists(herbBlock), "Missing heart_shaped_herb_plant blockstate");
        JsonObject bs = JsonParser.parseString(Files.readString(herbBlock, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject variants = bs.getAsJsonObject("variants");
        for (int age = 0; age <= 4; age++) {
            JsonElement v = variants.get("age=" + age);
            assertNotNull(v, "Missing age=" + age + " variant in heart_shaped_herb_plant blockstate");
            assertTrue(Files.exists(RES_ROOT.resolve("assets/fiskheroes/models/block/heart_shaped_herb_plant_stage" + age + ".json")),
                    "Missing model for heart_shaped_herb_plant_stage" + age);
        }

        // Verify CriterionPos.add & CriterionWorld.getBlock / getBlockMetadata exist via reflection
        Class<?> trackerCls = Class.forName("com.fiskmods.heroes.common.fabricator.FabricatorCriteriaTracker");
        assertNotNull(trackerCls);
        Class<?> posCls = Class.forName("com.fiskmods.heroes.common.fabricator.FabricatorCriteriaTracker$CriterionPos");
        assertNotNull(posCls.getMethod("add", double.class, double.class, double.class));
        Class<?> worldCls = Class.forName("com.fiskmods.heroes.common.fabricator.FabricatorCriteriaTracker$CriterionWorld");
        assertNotNull(worldCls.getMethod("getBlock", posCls));
        assertNotNull(worldCls.getMethod("getBlockMetadata", posCls));
    }

    @Test
    void testBiomeModifiersUseValidHolderSetSyntax() throws Exception {
        Path bmDir = RES_ROOT.resolve("data/fiskheroes/neoforge/biome_modifier");
        assertTrue(Files.isDirectory(bmDir), "Missing biome_modifier directory");
        try (var stream = Files.list(bmDir)) {
            List<Path> files = stream.filter(p -> p.toString().endsWith(".json")).toList();
            assertFalse(files.isEmpty(), "Expected at least one biome_modifier json");
            for (Path p : files) {
                JsonObject obj = JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonObject();
                assertTrue(obj.has("biomes"), "biome_modifier missing 'biomes': " + p.getFileName());
                JsonElement biomes = obj.get("biomes");
                if (biomes.isJsonArray()) {
                    for (JsonElement el : biomes.getAsJsonArray()) {
                        assertTrue(el.isJsonPrimitive() && !el.getAsString().startsWith("#"),
                                "NeoForge 1.21.1 HolderSet<Biome> rejects '#tag' strings inside an array in " + p.getFileName() + ": " + el);
                    }
                } else {
                    assertTrue(biomes.isJsonPrimitive() || biomes.isJsonObject(),
                            "Invalid 'biomes' element in " + p.getFileName());
                }
            }
        }

        Path tagFile = RES_ROOT.resolve("data/fiskheroes/tags/worldgen/biome/has_heart_shaped_herb.json");
        assertTrue(Files.exists(tagFile), "Missing has_heart_shaped_herb biome tag");
        JsonObject tagObj = JsonParser.parseString(Files.readString(tagFile, StandardCharsets.UTF_8)).getAsJsonObject();
        assertTrue(tagObj.has("values") && tagObj.get("values").isJsonArray(), "Invalid biome tag json");
    }

    @Test
    void testInactiveBoosterAndLinesEffectsSkipRendering() {
        var booster = new com.fiskmods.heroes.client.render.hero.JSRendererProxies.JSEffect("fiskheroes:booster");
        booster.progress = 0.0;
        assertDoesNotThrow(() -> com.fiskmods.heroes.client.render.HeroSuitLayer.renderBoosterEffect(
                null, null, booster, null, false, 1.0F, 10.0F),
                "renderBoosterEffect must return immediately when progress == 0");

        var lines = new com.fiskmods.heroes.client.render.hero.JSRendererProxies.JSEffect("fiskheroes:lines");
        lines.progress = 0.0;
        assertDoesNotThrow(() -> com.fiskmods.heroes.client.render.HeroSuitLayer.renderLinesEffect(
                null, null, lines, null, 1.0F, 10.0F),
                "renderLinesEffect must return immediately when progress == 0");
    }
}
