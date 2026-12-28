package com.fiskmods.heroes;

import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.render.hero.JSRendererProxies;
import com.fiskmods.heroes.common.entity.EntityTentacle;
import com.fiskmods.heroes.common.entity.ModEntities;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.hero.Modifier;
import com.fiskmods.heroes.common.network.AbilityActionPayload;
import com.fiskmods.heroes.pack.HeroPackEngine;
import com.fiskmods.heroes.pack.accessor.entity.JSTentacle;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class R35TentacleOverhaulTest {
    private static final Path PROJECT_ROOT = findProjectRoot();
    private static final Path RES_ROOT = PROJECT_ROOT.resolve("src/main/resources");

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
        HeroRendererRegistry.INSTANCE.loadAll();
    }

    @Test
    void testVersionAndEntityRegistration() throws Exception {
        assertTrue(FiskHeroes.VERSION.startsWith("2.4.0-r"), "Expected 2.4.0-r* version, got " + FiskHeroes.VERSION);
        assertNotNull(ModEntities.TENTACLE);
        assertEquals((byte) 13, AbilityActionPayload.ACTION_TOGGLE_TENTACLE_LIFT);

        JsonObject lang = JsonParser.parseString(
                Files.readString(RES_ROOT.resolve("assets/fiskheroes/lang/en_us.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("Tentacle", lang.get("entity.fiskheroes.tentacle").getAsString());
    }

    @Test
    void testJSTentacleAccessorContract() {
        assertTrue(JSTentacle.NULL.is("TENTACLE"));
        assertSame(JSTentacle.NULL, JSTentacle.NULL.as("TENTACLE"));
        assertEquals("TENTACLE", JSTentacle.NULL.type());
        assertEquals(0, JSTentacle.NULL.getIndex());
        assertEquals(0.0F, JSTentacle.NULL.getGrabTimer(), 1e-4F);
        assertEquals(0.0F, JSTentacle.NULL.getStrikeTimer(), 1e-4F);
        assertEquals(0.0F, JSTentacle.NULL.getAnchorTimer(), 1e-4F);
    }

    @Test
    void testDoctorOctopusRendererParsesTentaclesAndModels() {
        Hero docOck = HeroRegistry.INSTANCE.getHero("fiskheroes:doctor_octopus");
        assertNotNull(docOck, "doctor_octopus must be registered");
        HeroIteration iter = docOck.getDefault();
        assertNotNull(iter);
        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
        assertNotNull(spec, "doctor_octopus renderer spec must load");

        List<JSRendererProxies.JSProperty> props = spec.getPropertiesByType("fiskheroes:tentacles");
        assertFalse(props.isEmpty(), "doctor_octopus must bind fiskheroes:tentacles property");
        JSRendererProxies.JSProperty tProp = props.get(0);

        assertEquals(4, tProp.tentacleSpecs.size(), "doctor_octopus must parse 4 TentacleSpec entries");
        assertEquals(4, tProp.tentacles.size(), "doctor_octopus must populate 4 legacy tentacle arrays");
        assertEquals(1.8, tProp.segmentLength, 1e-4);
        assertEquals(16, tProp.segments);

        assertNotNull(tProp.segmentModelResource, "segmentModelResource must be retained");
        assertEquals("fiskheroes:ock_arm", tProp.segmentModelResource.key);
        assertEquals("segment", tProp.segmentModelResource.texture.baseKey);

        assertNotNull(tProp.headModelResource, "headModelResource must be retained");
        assertEquals("fiskheroes:ock_claw", tProp.headModelResource.key);
        assertEquals("claw", tProp.headModelResource.texture.baseKey);
        assertEquals("claw_lights", tProp.headModelResource.texture.lightsKey);
        assertFalse(tProp.headModelResource.boundAnimations.isEmpty(), "ock_claw must retain bound animation");
    }

    @Test
    void testMechanicalSmartArmsAndTblAssetsExist() {
        assertTrue(Files.exists(RES_ROOT.resolve("assets/fiskheroes/models/tabula/ock_arm.tbl")));
        assertTrue(Files.exists(RES_ROOT.resolve("assets/fiskheroes/models/tabula/ock_claw.tbl")));
        assertTrue(Files.exists(RES_ROOT.resolve("assets/fiskheroes/models/animations/ock_claw.fsk")));
        assertTrue(Files.exists(RES_ROOT.resolve("assets/fiskheroes/textures/heroes/doctor_octopus_arm.png")));
        assertTrue(Files.exists(RES_ROOT.resolve("assets/fiskheroes/textures/heroes/doctor_octopus_claw.png")));
        assertTrue(Files.exists(RES_ROOT.resolve("assets/fiskheroes/textures/heroes/doctor_octopus_claw_lights.png")));

        Hero docOck = HeroRegistry.INSTANCE.getHero("fiskheroes:doctor_octopus");
        assertTrue(docOck.getPowers().stream().anyMatch(p -> p.contains(Modifier.TENTACLES)),
                "doctor_octopus power must define Modifier.TENTACLES");
        int[] zone = EntityTentacle.parseZone(JsonParser.parseString("[\"TOP\",\"RIGHT\",\"FRONT\"]"));
        assertArrayEquals(new int[]{-1, 1, 1}, zone);
    }
}
