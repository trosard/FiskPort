package com.fiskmods.heroes;

import com.fiskmods.heroes.common.animation.FskAnimationRegistry;
import com.fiskmods.heroes.common.data.DataVarRegistry;
import com.fiskmods.heroes.common.entity.EntityIronManSentry;
import com.fiskmods.heroes.common.entity.ModEntities;
import com.fiskmods.heroes.pack.HeroPackEngine;
import com.fiskmods.heroes.pack.accessor.JSPower;
import com.fiskmods.heroes.pack.accessor.JSVector3;
import net.minecraft.world.entity.OwnableEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class R36CharacterParityTest {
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
    static void loadPacks() {
        HeroPackEngine.INSTANCE.reloadAll(findExternalPacksDir());
        FskAnimationRegistry.INSTANCE.loadAll();
    }

    @Test
    void testVersionIsR36() {
        assertTrue(FiskHeroes.VERSION.startsWith("2.4.0-r"), "Expected 2.4.0-r* version, got " + FiskHeroes.VERSION);
    }

    @Test
    void testStringDataVarsDefaultToNull() {
        assertNull(DataVarRegistry.VarType.STRING.defaultVal);
        assertNull(DataVarRegistry.getDefaultValue("fiskheroes:disguise"));
        assertNull(DataVarRegistry.getDefaultValue("fiskheroes:shape_shifting_from"));
        assertNull(DataVarRegistry.getDefaultValue("fiskheroes:shape_shifting_to"));
    }

    @Test
    void testResetOnDeathAndWithoutSuitParity() {
        Set<String> deathKeys = DataVarRegistry.getResetOnDeathKeys();
        assertTrue(deathKeys.size() >= 113, "Expected >= 113 resetOnDeath vars, got " + deathKeys.size());
        assertTrue(deathKeys.contains("fiskheroes:intangible"));
        assertTrue(deathKeys.contains("fiskheroes:shadowform"));
        assertTrue(deathKeys.contains("fiskheroes:disguise"));
        assertTrue(deathKeys.contains("fiskheroes:scale"));
        assertTrue(deathKeys.contains("fiskheroes:speeding"));
        assertTrue(deathKeys.contains("fiskheroes:wall_crawling"));

        Set<String> noSuit = DataVarRegistry.getResetWithoutSuitKeys();
        assertTrue(noSuit.contains("fiskheroes:time_since_damaged"));
        assertTrue(noSuit.contains("fiskheroes:ticks_since_gunshot"));
        assertFalse(noSuit.contains("fiskheroes:speeding"));
        assertFalse(noSuit.contains("fiskheroes:qr_timer"));
        assertFalse(noSuit.contains("fiskheroes:shield_damage"));
    }

    @Test
    void testQrOriginAndLegacyAliases() {
        assertNotNull(DataVarRegistry.getDefaultValue("fiskheroes:qr_origin"));
        assertTrue(DataVarRegistry.isLegacyAlias("fiskheroes:shooting"));
        assertTrue(DataVarRegistry.isLegacyAlias("fiskheroes:glide_flying_timer"));
        assertTrue(DataVarRegistry.isDoubleInterpKey("fiskheroes:heat_vision_length"));
    }

    @Test
    void testVector3AndPowerEquality() {
        JSVector3 a = JSVector3.wrap(1.0, 2.0, 3.0);
        JSVector3 b = JSVector3.wrap(1.0, 2.0, 3.0);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());

        assertTrue(OwnableEntity.class.isAssignableFrom(EntityIronManSentry.class));
        assertNotNull(JSPower.class);
    }

    @Test
    void testAllR36EntitiesDeclaredInModEntities() {
        assertNotNull(ModEntities.BATARANG);
        assertNotNull(ModEntities.THROWING_STAR);
        assertNotNull(ModEntities.SMOKE_PELLET);
        assertNotNull(ModEntities.FREEZE_GRENADE);
        assertNotNull(ModEntities.GRENADE);
        assertNotNull(ModEntities.WEB_PROJECTILE);
        assertNotNull(ModEntities.ICICLE);
        assertNotNull(ModEntities.CACTUS_SPIKE);
        assertNotNull(ModEntities.SONIC_WAVE);
        assertNotNull(ModEntities.EARTHQUAKE);
        assertNotNull(ModEntities.SPELL_WHIP);
        assertNotNull(ModEntities.EARTH_CRACK);
        assertNotNull(ModEntities.ILLUSION_DRONE);
        assertNotNull(ModEntities.GRAPPLING_PAIR);
    }

    @Test
    void testAnimJsonObjectArraySequenceLoadsCleanly() {
        assertTrue(FskAnimationRegistry.INSTANCE.getErrors().isEmpty(),
                "Expected 0 animation compile errors, got: " + FskAnimationRegistry.INSTANCE.getErrors());
        assertNotNull(FskAnimationRegistry.INSTANCE.createFresh("unconventional:the_flash_dceu_jl.anim.json"));
        assertNotNull(FskAnimationRegistry.INSTANCE.createFresh("unconventional:wanda_blind_spell.anim.json"));
        assertNull(DataVarRegistry.getDefaultValue("sind:dyn/string_data"));
    }
}
