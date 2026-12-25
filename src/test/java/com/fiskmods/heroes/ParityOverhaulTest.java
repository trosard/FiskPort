package com.fiskmods.heroes;

import com.fiskmods.heroes.client.render.hero.JSRendererProxies;
import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.data.DataVarRegistry;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.fabricator.FabricatorNode;
import com.fiskmods.heroes.pack.accessor.JSDataManager;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

public class ParityOverhaulTest {

    @Test
    void testAnimationDataSlotLoadedDistinguishesUnloadedVsZero() {
        JSRendererProxies.AnimationData anim = new JSRendererProxies.AnimationData();
        assertFalse(anim.isSlotLoaded(2), "Slot 2 should start unloaded");
        assertFalse(anim.isSlotLoaded(0), "Slot 0 should start unloaded");

        anim.load(2, 0.0);
        assertTrue(anim.isSlotLoaded(2), "Slot 2 must be marked loaded even when value is 0.0");
        assertEquals(0.0, anim.slots[2], 1e-6);
        assertFalse(anim.isSlotLoaded(1), "Unloaded sibling slot 1 must remain false");

        anim.load(0.0);
        assertTrue(anim.isSlotLoaded(0), "Single load(double) must mark slot 0 loaded");

        anim.reset();
        assertFalse(anim.isSlotLoaded(2), "reset() must clear slot 2 loaded flag");
        assertFalse(anim.isSlotLoaded(0), "reset() must clear slot 0 loaded flag");
    }

    @Test
    void testDamageProfileRunWithTypesSetsAndRestores() {
        assertTrue(DamageProfile.getActiveDamageTypes().isEmpty(), "ThreadLocal damage types should start empty");

        DamageProfile outer = new DamageProfile(10.0F).putType("ENERGY", 1.0F);
        DamageProfile inner = new DamageProfile(5.0F).putType("COLD", 0.5F).putType("BLUNT", 0.5F);

        AtomicReference<Set<String>> outerSeen = new AtomicReference<>();
        AtomicReference<Set<String>> innerSeen = new AtomicReference<>();
        AtomicReference<Set<String>> afterInner = new AtomicReference<>();

        DamageProfile.runWithTypes(outer, () -> {
            outerSeen.set(DamageProfile.getActiveDamageTypes());
            DamageProfile.runWithTypes(inner, () -> innerSeen.set(DamageProfile.getActiveDamageTypes()));
            afterInner.set(DamageProfile.getActiveDamageTypes());
        });

        assertEquals(Set.of("ENERGY"), outerSeen.get());
        assertEquals(Set.of("COLD", "BLUNT"), innerSeen.get());
        assertEquals(Set.of("ENERGY"), afterInner.get(), "Nested runWithTypes must restore previous set");
        assertTrue(DamageProfile.getActiveDamageTypes().isEmpty(), "Exiting runWithTypes must restore empty set");

        assertThrows(IllegalStateException.class, () -> DamageProfile.runWithTypes(outer, () -> {
            assertEquals(Set.of("ENERGY"), DamageProfile.getActiveDamageTypes());
            throw new IllegalStateException("boom");
        }));
        assertTrue(DamageProfile.getActiveDamageTypes().isEmpty(), "Exception must still restore previous ThreadLocal state");
    }

    @Test
    void testDataVarRegistryCustomDefaultAndResetOnDeathAndNbtRoundTrip() {
        DataVarRegistry.registerDynamic("testpack", "custom_energy", "FLOAT", false, true, 0.75F);
        DataVarRegistry.registerDynamic("testpack", "tag_payload", "COMPOUND_TAG", false, false, null);
        DataVarRegistry.registerDynamic("testpack", "list_payload", "TAG_LIST", false, false, null);
        DataVarRegistry.registerDynamic("testpack", "home_coords", "COORDS", false, false, null);

        assertEquals(0.75F, DataVarRegistry.getDefaultValue("testpack:dyn/custom_energy"));
        assertTrue(DataVarRegistry.getResetOnDeathKeys().contains("testpack:dyn/custom_energy"));

        HeroEntityData original = new HeroEntityData();

        JSDataManager.JSCompoundTag compound = new JSDataManager.JSCompoundTag();
        compound.setString("mode", "quantum");
        compound.setInteger("charge", 42);
        original.set("testpack:dyn/tag_payload", compound);

        JSDataManager.JSTagList list = new JSDataManager.JSTagList();
        list.appendTag("alpha");
        list.appendTag("beta");
        original.set("testpack:dyn/list_payload", list);

        JSDataManager.JSCoords coords = new JSDataManager.JSCoords(12, 64, -38, 2594);
        original.set("testpack:dyn/home_coords", coords);

        CompoundTag saved = original.toTag();
        HeroEntityData loaded = new HeroEntityData();
        loaded.fromTag(saved);

        Object rawCompound = loaded.getRaw("testpack:dyn/tag_payload");
        assertInstanceOf(JSDataManager.JSCompoundTag.class, rawCompound);
        JSDataManager.JSCompoundTag loadedCompound = (JSDataManager.JSCompoundTag) rawCompound;
        assertEquals("quantum", loadedCompound.getString("mode"));
        assertEquals(42, loadedCompound.getInteger("charge"));

        Object rawList = loaded.getRaw("testpack:dyn/list_payload");
        assertInstanceOf(JSDataManager.JSTagList.class, rawList);
        JSDataManager.JSTagList loadedList = (JSDataManager.JSTagList) rawList;
        assertEquals(2, loadedList.tagCount());
        assertEquals("alpha", loadedList.getStringTagAt(0));
        assertEquals("beta", loadedList.getStringTagAt(1));

        Object rawCoords = loaded.getRaw("testpack:dyn/home_coords");
        assertInstanceOf(JSDataManager.JSCoords.class, rawCoords);
        JSDataManager.JSCoords loadedCoords = (JSDataManager.JSCoords) rawCoords;
        assertEquals(12, loadedCoords.posX);
        assertEquals(64, loadedCoords.posY);
        assertEquals(-38, loadedCoords.posZ);
        assertEquals(2594, loadedCoords.dimension);
    }

    @Test
    void testJSRendererProxySettersStoreNonDefaultValues() {
        JSRendererProxies.JSEffect effect = new JSRendererProxies.JSEffect("BEAM");
        effect.setSize(3.5, 5.25);
        effect.setExtrude(0.42);
        effect.setShape("fiskheroes:repulsor");
        effect.setColor(0x12AB34);
        effect.setOpacity(0.65);

        assertEquals(3.5, effect.sizeX, 1e-6);
        assertEquals(5.25, effect.sizeY, 1e-6);
        assertEquals(0.42, effect.extrude, 1e-6);
        assertEquals("fiskheroes:repulsor", effect.shapeKey);
        assertEquals(0x12AB34, effect.color.get());
        assertTrue(effect.color.set);
        assertEquals(0.65, effect.opacity, 1e-6);

        JSRendererProxies.JSProperty prop = new JSRendererProxies.JSProperty("test_prop");
        prop.setItems("item_a", "item_b");
        prop.setColor("forcefield", 0x3366FF);
        prop.setOpacity(0.4);
        prop.setShape(12, 24);

        assertEquals(2, prop.items.size());
        assertEquals("item_a", prop.items.get(0));
        assertEquals("item_b", prop.items.get(1));
        assertEquals(0x3366FF, prop.colorForcefield.get());
        assertEquals(0.4, prop.opacity, 1e-6);
        assertEquals("sphere:12x24", prop.shapeKey);
    }

    @Test
    void testFabricatorNodePreservesRawCriterionJson() {
        String raw = """
                {
                  "suit": "fiskheroes:iron_man",
                  "criteria": {
                    "craft_core": {
                      "trigger": "fiskheroes:item_crafted",
                      "description": "Craft a suit core",
                      "minSuccessCount": 2,
                      "condition": {
                        "item": "fiskheroes:suit_core",
                        "count": 2
                      }
                    }
                  }
                }
                """;
        FabricatorNode node = FabricatorNode.parse("fiskheroes:test_node", raw);
        assertEquals(1, node.criteria.size());
        FabricatorNode.CriterionInfo crit = node.criteria.get(0);
        assertEquals("craft_core", crit.key());
        assertEquals("fiskheroes:item_crafted", crit.trigger());
        assertEquals(2, crit.minSuccessCount());
        assertNotNull(crit.conditionJson(), "Raw criterion condition JSON must be preserved");
        assertEquals("fiskheroes:suit_core", crit.conditionJson().get("item").getAsString());
        assertEquals(2, crit.conditionJson().get("count").getAsInt());
    }

    @Test
    void testMoonBiomeContainsMoonshroomAndCreetle() throws Exception {
        String json;
        try (var in = ParityOverhaulTest.class.getResourceAsStream("/data/fiskheroes/worldgen/biome/moon.json")) {
            assertNotNull(in, "moon.json must be present on classpath under /data/fiskheroes/worldgen/biome/moon.json");
            json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        assertTrue(json.contains("fiskheroes:patch_moonshroom"), "moon.json must reference fiskheroes:patch_moonshroom");
        assertTrue(json.contains("fiskheroes:creetle"), "moon.json must spawn fiskheroes:creetle");
        assertTrue(root.has("features") && root.getAsJsonArray("features").size() > 9, "moon.json must have vegetal_decoration slot");
        assertTrue(root.has("spawners") && root.getAsJsonObject("spawners").has("creature"), "moon.json must declare creature spawners");
    }
}
