package com.fiskmods.heroes;

import com.fiskmods.heroes.client.pack.HeroPackSoundManager;
import com.fiskmods.heroes.client.pack.HeroPackSoundResources;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.sound.HeroSoundRegistry;
import com.fiskmods.heroes.pack.HeroPackEngine;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class R37IconsSkinSoundsTest {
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
        HeroSoundRegistry.INSTANCE.loadAll();
    }

    @Test
    void testVersionIsR37() {
        assertTrue(FiskHeroes.VERSION.startsWith("2.4.0-r"));
    }

    @Test
    void testAnimatedItemIconUvSlicing() {
        String[] animatedIcons = {
                "jmctheroes:textures/items/heroes/venom_1.png",
                "secretheroes:textures/items/heroes/moon_knight_1.png",
                "secretheroes:textures/items/heroes/ghost_spider_0.png",
                "sind:textures/items/heroes/gantry_equip/0.png"
        };
        for (String id : animatedIcons) {
            float[] uv = HeroRendererSpec.resolveItemIconUv(ResourceLocation.parse(id));
            assertNotNull(uv);
            assertEquals(2, uv.length);
            assertTrue(uv[0] >= 0.0F && uv[1] <= 1.0F && uv[0] < uv[1],
                    "Invalid UV slice for " + id + ": [" + uv[0] + ", " + uv[1] + "]");
            assertTrue((uv[1] - uv[0]) < 1.0F,
                    "Expected animated spritesheet UV slice < 1.0 for " + id + ", got " + (uv[1] - uv[0]));
        }

        // Standard square 16x16 icon stays full [0, 1]
        float[] squareUv = HeroRendererSpec.resolveItemIconUv(
                ResourceLocation.parse("fiskheroes:textures/items/heroes/batman_dceu_1.png"));
        assertEquals(0.0F, squareUv[0], 1e-4F);
        assertEquals(1.0F, squareUv[1], 1e-4F);
    }

    @Test
    void testSoundsJsonRewriterLowercasesAndNamespaces() {
        String legacy = """
                {
                  "Symbiote.Transformation": {
                    "sounds": ["symbiote_transformation", {"name": "lugerGun", "stream": false}],
                    "category": "player"
                  }
                }
                """;
        String out = HeroPackSoundResources.rewriteSoundsJsonFor1211("jmctheroes", legacy);
        JsonObject root = JsonParser.parseString(out).getAsJsonObject();
        assertTrue(root.has("symbiote.transformation"));
        var arr = root.getAsJsonObject("symbiote.transformation").getAsJsonArray("sounds");
        assertEquals("jmctheroes:symbiote_transformation", arr.get(0).getAsString());
        assertEquals("jmctheroes:lugergun", arr.get(1).getAsJsonObject().get("name").getAsString());
        assertFalse(arr.get(1).getAsJsonObject().get("stream").getAsBoolean());
    }

    @Test
    void testHeroPackSoundReposDiscovered() {
        List<HeroPackSoundManager.SoundRepoSpec> repos =
                HeroPackSoundManager.parseSoundRepos(HeroPackResourceIndex.INSTANCE.getExternalPacks());
        assertTrue(repos.size() >= 6, "Expected >= 6 external HeroPack GitHub sound repos, got: " + repos);
        assertTrue(repos.stream().anyMatch(r -> r.domain().equals("jmctheroes") && r.version() == 0));
        assertTrue(repos.stream().anyMatch(r -> r.domain().equals("sind") && r.version() == 18));
        assertTrue(repos.stream().anyMatch(r -> r.domain().equals("secretheroes") && r.version() == 5));
    }

    @Test
    void testSoundRegistryLoadsSeparateConditionsWithZeroErrors() {
        assertTrue(HeroSoundRegistry.INSTANCE.count() > 500,
                "Expected > 500 sound events across all 8 packs, got " + HeroSoundRegistry.INSTANCE.count());
        assertTrue(HeroSoundRegistry.INSTANCE.getErrors().isEmpty(),
                "Sound registry errors: " + HeroSoundRegistry.INSTANCE.getErrors());
        HeroSoundRegistry.SoundSpec cowl = HeroSoundRegistry.INSTANCE.get("secretheroes:cowl_mask_close");
        assertNotNull(cowl);
        assertNotNull(cowl.startCondition);
        assertNotNull(cowl.continueCondition);
    }
}
