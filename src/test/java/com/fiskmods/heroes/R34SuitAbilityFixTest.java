package com.fiskmods.heroes;

import com.fiskmods.heroes.client.render.hero.JSRendererProxies;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.hero.ModifierEntry;
import com.fiskmods.heroes.pack.HeroPackEngine;
import com.fiskmods.heroes.pack.accessor.PackLoader;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

public class R34SuitAbilityFixTest {
    private static final Path PROJECT_ROOT = findProjectRoot();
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
    void testVersionIsR34() {
        assertTrue(FiskHeroes.VERSION.startsWith("2.4.0-r"), "Expected 2.4.0-r*, got " + FiskHeroes.VERSION);
    }

    @Test
    void testIncrementFloatZeroTicksSnapsImmediately() {
        HeroEntityData data = new HeroEntityData();
        data.setFloat("fiskheroes:test_timer", 0.25F);
        data.incrementFloat("fiskheroes:test_timer", 0.0F, 10.0F, true, false);
        assertEquals(1.0F, data.getFloat("fiskheroes:test_timer"), 1e-4F,
                "incrementFloat with ticksIncr == 0 must snap to 1.0F");
        data.incrementFloat("fiskheroes:test_timer", 10.0F, 0.0F, false, true);
        assertEquals(0.0F, data.getFloat("fiskheroes:test_timer"), 1e-4F,
                "incrementFloat with ticksDecr == 0 must snap to 0.0F");
    }

    @Test
    void testModifierEntryGetIntClampsOverflow() {
        var json = JsonParser.parseString("{\"duration\": 999999999999}").getAsJsonObject();
        ModifierEntry entry = new ModifierEntry(com.fiskmods.heroes.common.hero.Modifier.CHARGED_BEAM, "test", json);
        assertEquals(Integer.MAX_VALUE, entry.getInt("duration", 40),
                "Huge duration (999999999999) must clamp to Integer.MAX_VALUE instead of overflowing negative");
    }

    @Test
    void testJSEffectDefaults3AxisScaleRotationOrderAndAnimationSlots() {
        var lines = new JSRendererProxies.JSEffect("fiskheroes:lines");
        assertEquals(1.0, lines.progress, 1e-4);
        assertEquals("rightArm", lines.anchor.part);

        var shield = new JSRendererProxies.JSEffect("fiskheroes:shield");
        assertEquals(1.0, shield.unfold, 1e-4);
        assertEquals("rightArm", shield.anchor.part);

        var booster = new JSRendererProxies.JSEffect("fiskheroes:booster");
        assertEquals(1.0, booster.progress, 1e-4);
        assertEquals(1.0, booster.flutter, 1e-4);

        var wings = new JSRendererProxies.JSEffect("fiskheroes:wings");
        assertEquals(1.0, wings.unfold, 1e-4);

        var openingMask = new JSRendererProxies.JSEffect("fiskheroes:opening_mask");
        assertEquals(1.0, openingMask.progress, 1e-4);
        assertEquals("head", openingMask.anchor.part);

        var heat = new JSRendererProxies.JSEffect("fiskheroes:metal_heat");
        assertEquals(0xFFBFFF, heat.color.value);

        lines.setScale(-1.0, 2.5, 3.0);
        assertEquals(-1.0, lines.scaleX, 1e-4);
        assertEquals(2.5, lines.scaleY, 1e-4);
        assertEquals(3.0, lines.scaleZ, 1e-4);

        lines.setRotationOrder("ZYX");
        assertEquals("ZYX", lines.rotationOrder);

        var animData = new JSRendererProxies.AnimationData();
        assertTrue(animData.slots.length >= 24, "AnimationData must support >= 24 slots");
        animData.load(12, 0.42);
        assertEquals(0.42, animData.slots[12], 1e-4);

        var prop = new JSRendererProxies.JSProperty("fiskheroes:equipped_item");
        prop.slotIndex = 2;
        assertEquals(2, prop.slotIndex);
    }

    @Test
    void testHeroDamageProfileByNameAndFuncBoolean() {
        Hero shazam = HeroRegistry.INSTANCE.getHero("fiskheroes:shazam_dceu");
        assertNotNull(shazam);
        assertDoesNotThrow(() -> shazam.getDamageProfileByName("NON_EXISTENT"));
        assertTrue(shazam.getFuncBoolean(null, "non_existent_func", true));
        assertFalse(shazam.getFuncBoolean(null, "non_existent_func", false));
    }

    @Test
    void testPackLoaderAndResourcesSafety() throws Exception {
        String packLoader = Files.readString(SRC_ROOT.resolve("com/fiskmods/heroes/pack/accessor/PackLoader.java"), StandardCharsets.UTF_8);
        assertFalse(packLoader.contains("import net.minecraft.client."), "PackLoader must not import client classes");
        assertNotNull(PackLoader.class.getMethod("getItemIdFromNumerical", short.class));

        String heroPackRes = Files.readString(SRC_ROOT.resolve("com/fiskmods/heroes/client/pack/HeroPackResources.java"), StandardCharsets.UTF_8);
        assertTrue(heroPackRes.contains("models/animations/") && heroPackRes.contains("models/trails/"),
                "HeroPackResources must filter non-block/item model subdirectories from ModelManager scans");
    }

    @Test
    void testPowerSuffixPreservationAndResetOnDeathDefault() throws Exception {
        String powerSrc = Files.readString(SRC_ROOT.resolve("com/fiskmods/heroes/common/hero/Power.java"), StandardCharsets.UTF_8);
        assertTrue(powerSrc.contains("rawKey") || powerSrc.contains("entryKey"),
                "Power.java must key modifiers by full raw key rather than colliding |suffix IDs");

        String engineSrc = Files.readString(SRC_ROOT.resolve("com/fiskmods/heroes/pack/HeroPackEngine.java"), StandardCharsets.UTF_8);
        assertTrue(engineSrc.contains("!o.has(\"resetOnDeath\")")
                        || engineSrc.contains("resetOnDeath = true")
                        || engineSrc.contains("getBoolean(obj, \"resetOnDeath\", true)")
                        || engineSrc.contains("optBoolean(\"resetOnDeath\", true)"),
                "HeroPackEngine must default resetOnDeath to true per 1.7.10 IDynamic");
    }
}
