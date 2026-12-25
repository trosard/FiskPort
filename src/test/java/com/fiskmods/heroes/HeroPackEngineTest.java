package com.fiskmods.heroes;

import com.fiskmods.fsk.Script;
import com.fiskmods.fsk.Var;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.sound.HeroSoundRegistry;
import com.fiskmods.heroes.common.animation.FskAnimationRegistry;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.entity.EntityTrickArrow;
import com.fiskmods.heroes.common.entity.ModEntities;
import com.fiskmods.heroes.common.fabricator.FabricatorRecipe;
import com.fiskmods.heroes.common.fabricator.FabricatorRegistry;
import com.fiskmods.heroes.common.hero.*;
import com.fiskmods.heroes.common.recipe.AlloyRecipes;
import com.fiskmods.heroes.pack.HeroPackEngine;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import org.junit.jupiter.api.BeforeEach;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

public class HeroPackEngineTest {

    @BeforeEach
    void ensureBuiltinOnly() {
        HeroPackResourceIndex.INSTANCE.rebuild(null);
    }

    @Test
    void loadsBuiltinFiskHeroesPackCleanly() {
        HeroPackEngine.LoadReport report = HeroPackEngine.INSTANCE.reloadAll(null);

        assertEquals(1, report.packCount(), "Built-in FiskHeroes pack should load");
        assertTrue(report.errors().isEmpty(), () -> "Expected 0 heropack load errors, got: " + report.errors());
        assertEquals(67, report.heroCount(), "Expected all 67 built-in heroes loaded");
        assertEquals(97, report.powerCount(), "Expected all 97 built-in powers loaded");
        assertTrue(report.iterationCount() > report.heroCount(), "Expected suit alt iterations to be loaded");

        // Phase 2 Fabricator Recipes & Nodes verification
        assertEquals(67, FabricatorRegistry.INSTANCE.recipeCount(), "Expected all 67 fabricator recipes loaded");
        assertEquals(102, FabricatorRegistry.INSTANCE.nodeCount(), "Expected all 102 fabricator nodes loaded");
        FabricatorRecipe ironManRecipe = FabricatorRegistry.INSTANCE.getRecipe("fiskheroes:iron_man");
        assertNotNull(ironManRecipe, "Iron Man fabricator recipe must exist");
        assertFalse(ironManRecipe.isCosmic);
        assertEquals(39, ironManRecipe.getItems().get("fiskheroes:tutridium_gem"));
        assertEquals(16, ironManRecipe.getItems().get("fiskheroes:gold_titanium_ingot"));

        FabricatorRecipe antiMonitorRecipe = FabricatorRegistry.INSTANCE.getRecipe("fiskheroes:anti_monitor");
        assertNotNull(antiMonitorRecipe, "Anti-Monitor cosmic recipe must exist");
        assertTrue(antiMonitorRecipe.isCosmic, "Anti-Monitor must require Cosmic Suit Fabricator");

        // Phase 2 Alloy Smeltery Recipes verification
        assertEquals(6, AlloyRecipes.getAll().size(), "Expected all 6 Alloy Smeltery recipes");

        // Spot-check Iron Man
        Hero ironMan = HeroRegistry.INSTANCE.getHero("fiskheroes:iron_man");
        assertNotNull(ironMan, "Iron Man hero must exist");
        assertEquals(Tier.T7, ironMan.getTier());
        assertTrue(ironMan.hasPieceOfSet(0) && ironMan.hasPieceOfSet(1) && ironMan.hasPieceOfSet(2) && ironMan.hasPieceOfSet(3));
        assertTrue(ironMan.hasEnabledModifier(null, Modifier.CONTROLLED_FLIGHT), "Iron Man must have controlled_flight");
        assertTrue(ironMan.hasEnabledModifier(null, Modifier.REPULSOR_BLAST), "Iron Man must have repulsor_blast");
        assertNotNull(HeroIteration.lookup("fiskheroes:iron_man/mk45"), "Iron Man MK45 iteration must exist");

        // Spot-check The Flash
        Hero flash = HeroRegistry.INSTANCE.getHero("fiskheroes:the_flash");
        assertNotNull(flash, "The Flash hero must exist");
        assertEquals(Tier.T5, flash.getTier());
        assertTrue(flash.hasEnabledModifier(null, Modifier.SUPER_SPEED), "The Flash must have super_speed");
        assertTrue(flash.hasEnabledModifier(null, Modifier.SLOW_MOTION), "The Flash must have slow_motion");
        assertTrue(flash.hasProperty(null, Hero.Property.MASK_TOGGLE), "The Flash must support MASK_TOGGLE");
        assertNotNull(HeroIteration.lookup("fiskheroes:the_flash/s1"), "Flash S1 iteration must exist");

        // Spot-check Spider-Man
        Hero spidey = HeroRegistry.INSTANCE.getHero("fiskheroes:spider_man");
        assertNotNull(spidey, "Spider-Man hero must exist");
        assertTrue(spidey.hasEnabledModifier(null, Modifier.WEB_SWINGING), "Spider-Man must have web_swinging");
        assertNotNull(HeroIteration.lookup("fiskheroes:spider_man/stark"), "Spider-Man Stark iteration must exist");

        // Spot-check Ant-Man
        Hero antMan = HeroRegistry.INSTANCE.getHero("fiskheroes:ant_man");
        assertNotNull(antMan, "Ant-Man hero must exist");
        assertTrue(antMan.hasEnabledModifier(null, Modifier.SIZE_MANIPULATION), "Ant-Man must have size_manipulation");

        // Verify every single hero resolves powers & has >= 1 armor piece & safe callback execution
        for (Hero h : HeroRegistry.INSTANCE.getAllHeroes()) {
            assertTrue(h.getPiecesToSet() >= 1, h.getName() + " should have >= 1 armor piece");
            assertNotNull(h.getDefault(), h.getName() + " must have default iteration");
            assertDoesNotThrow(() -> h.getAttributeProfile(null));
            assertDoesNotThrow(() -> h.getDefaultScale(null));
            assertDoesNotThrow(() -> h.hasProperty(null, Hero.Property.MASK_TOGGLE));
        }
    }

    @Test
    void tierProtectionMatchesOriginalFormula() {
        assertEquals(0.75, Tier.T1.getProtection(), 0.001);
        assertTrue(Tier.T10.getProtection() > 0.95 && Tier.T10.getProtection() < 0.99);
    }

    @Test
    void heroEntityDataRoundTripsNbt() {
        HeroEntityData original = new HeroEntityData();
        original.setBool("fiskheroes:flying", true);
        original.setBool("fiskheroes:speeding", true);
        original.setByte("fiskheroes:speed", (byte) 7);
        original.setFloat("fiskheroes:scale", 0.25F);
        original.setBool("fiskheroes:dyn/nanites", true);
        original.setVelocity9Ticks(400);

        CompoundTag tag = original.toTag();
        HeroEntityData restored = new HeroEntityData();
        restored.fromTag(tag);

        assertTrue(restored.getBool("fiskheroes:flying"));
        assertTrue(restored.getBool("fiskheroes:speeding"));
        assertEquals((byte) 7, restored.getByte("fiskheroes:speed"));
        assertEquals(0.25F, restored.getFloat("fiskheroes:scale"), 1e-5F);
        assertTrue(restored.getBool("fiskheroes:dyn/nanites"));
        assertEquals(400, restored.getVelocity9Ticks());
    }

    @Test
    void compilesAndExecutesAll74FskScripts() {
        int count = FskAnimationRegistry.INSTANCE.loadAll();
        assertEquals(74, FskAnimationRegistry.INSTANCE.fskScriptCount(), "Expected all 74 FiskHeroes .fsk scripts compiled");
        assertTrue(count >= 84, "Expected all 74 .fsk + 10 compound .anim.json scripts compiled, got " + count);
        assertTrue(FskAnimationRegistry.INSTANCE.getErrors().isEmpty(),
                () -> "Expected 0 FSK compile errors, got: " + FskAnimationRegistry.INSTANCE.getErrors());

        // Verify compound flight/iron_man.anim.json compiles and outputs body rotation!
        Script ironManFlight = FskAnimationRegistry.INSTANCE.createFresh("fiskheroes:flight/iron_man.anim.json");
        assertNotNull(ironManFlight, "flight/iron_man.anim.json must compile");
        final boolean[] sawRotate = {false};
        ironManFlight.addListener((ch, args) -> {
            if ("rotate".equals(ch) && args.length >= 4 && Math.abs(args[0]) > 10.0) {
                sawRotate[0] = true;
            }
        });
        ironManFlight.assign("data_0", 1.0);
        ironManFlight.assign("data_1", 1.0);
        ironManFlight.assign("data_2", 1.0);
        ironManFlight.assign("pitch", 0.0);
        ironManFlight.assign("motZ", 1.0);
        ironManFlight.assign("lookZ", 1.0);
        ironManFlight.run();
        assertTrue(sawRotate[0], "Boosted Iron Man flight animation must emit >10 deg body pitch rotation");

        // Execute aiming.fsk and verify right arm raises to head_rotX - pi/2
        Script aiming = FskAnimationRegistry.INSTANCE.get("fiskheroes:aiming");
        assertNotNull(aiming, "aiming.fsk must be registered");
        aiming.assign("data", 1.0);
        aiming.assign("head_rotX", 0.0);
        aiming.assign("head_rotY", 0.5);
        aiming.assign("head_rotZ", 0.0);
        Var rArmX = aiming.assign("rightArm_rotX", 0.0);
        Var rArmY = aiming.assign("rightArm_rotY", 0.0);
        aiming.assign("rightArm_rotZ", 0.0);
        aiming.run();
        assertEquals(-Math.PI / 2.0, rArmX.getAsDouble(), 0.001, "Aiming should raise rightArm_rotX to -pi/2");
        assertEquals(0.5, rArmY.getAsDouble(), 0.001, "Aiming should align rightArm_rotY to head_rotY");

        // Verify blocking, flight_lean, crawl_wall, dual_hand_beam, speedster_sprint execute cleanly
        for (String id : new String[]{
                "fiskheroes:blocking", "fiskheroes:flight_lean", "fiskheroes:crawl_wall",
                "fiskheroes:dual_hand_beam", "fiskheroes:speedster_sprint"
        }) {
            Script s = FskAnimationRegistry.INSTANCE.get(id);
            assertNotNull(s, "Expected FSK script " + id);
            s.assign("data", 1.0);
            s.assign("motX", 0.6);
            s.assign("motZ", 0.6);
            s.assign("limbSwing", 1.5);
            s.assign("limbSwingAmount", 0.8);
            assertDoesNotThrow(s::run, "Script " + id + " must run without errors");
        }
    }

    @Test
    void loadsAllHeroRenderersAndResolvesEverySuitTexture() {
        HeroPackEngine.INSTANCE.reloadAll(null);
        int rendererCount = HeroRendererRegistry.INSTANCE.loadAll();
        assertTrue(rendererCount >= 100, "Expected >= 100 client hero renderers loaded, got " + rendererCount);
        assertTrue(HeroRendererRegistry.INSTANCE.getErrors().isEmpty(),
                () -> "Expected 0 hero renderer load errors, got: " + HeroRendererRegistry.INSTANCE.getErrors());

        // Spot-check Iron Man MK85 (single chestplate showing full 7-part suit!)
        HeroRendererSpec mk85 = HeroRendererRegistry.INSTANCE.get("fiskheroes:iron_man_mk85");
        assertNotNull(mk85, "iron_man_mk85 renderer must load");
        assertTrue(mk85.showModel[1][HeroRendererSpec.PART_HEAD], "MK85 CHESTPLATE must show head");
        assertTrue(mk85.showModel[1][HeroRendererSpec.PART_LEFT_LEG], "MK85 CHESTPLATE must show legs");
        assertNotNull(mk85.resolveBaseTexture(null, 1), "MK85 must resolve a valid existing base texture");
        assertTrue(mk85.getSortedAnimations().stream().anyMatch(a -> "fiskheroes:flight/iron_man.anim.json".equals(a.key)),
                "MK85 must register iron_man flight animation");

        // Spot-check Captain Cold (was purple-black before fix!)
        HeroRendererSpec cold = HeroRendererRegistry.INSTANCE.get("fiskheroes:captain_cold");
        assertNotNull(cold, "captain_cold renderer must load");
        assertNotNull(cold.resolveBaseTexture(null, 1), "Captain Cold jacket texture must resolve");
        assertNotNull(cold.resolveBaseTexture(null, 2), "Captain Cold pants texture must resolve");
        assertNotNull(cold.resolveBaseTexture(null, 3), "Captain Cold boots texture must resolve");

        // Spot-check capes (Batman DCEU & Martian Manhunter)
        HeroRendererSpec mm = HeroRendererRegistry.INSTANCE.get("fiskheroes:martian_manhunter");
        assertNotNull(mm, "martian_manhunter renderer must load");
        assertNotNull(mm.resolveCapeTexture(), "Martian Manhunter cape texture must resolve");
        HeroRendererSpec batman = HeroRendererRegistry.INSTANCE.get("fiskheroes:batman_dceu");
        assertNotNull(batman, "batman_dceu renderer must load");
        assertNotNull(batman.resolveCapeTexture(), "Batman DCEU cape texture must resolve");

        // Verify ALL 110 hero iterations resolve a real existing PNG texture for every armor piece!
        for (HeroIteration iter : HeroIteration.getValues()) {
            HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
            assertNotNull(spec, "Missing client renderer for " + iter.getName());
            for (int slot = 0; slot < 4; slot++) {
                if (!iter.hero.hasPieceOfSet(slot)) continue;
                ResourceLocation tex = spec.resolveBaseTexture(null, slot);
                assertNotNull(tex, "Missing base texture for " + iter.getName() + " slot " + slot);
                String cp = "/assets/" + tex.getNamespace() + "/" + tex.getPath();
                assertNotNull(HeroPackEngineTest.class.getResource(cp),
                        "Resolved texture does not exist on classpath: " + cp + " for " + iter.getName());
            }
        }
    }

    @Test
    void resolvesEmissiveTexturesAndTrickArrows() {
        HeroPackEngine.INSTANCE.reloadAll(null);
        HeroTextureResolver.clearCache();

        assertNotNull(HeroTextureResolver.resolveEmissiveArmorTexture(
                HeroIteration.lookup("fiskheroes:atom"), EquipmentSlot.CHEST), "Atom _lights_layer1 must resolve");
        assertNotNull(HeroTextureResolver.resolveEmissiveArmorTexture(
                HeroIteration.lookup("fiskheroes:black_lightning"), EquipmentSlot.CHEST), "Black Lightning _layer1_lights must resolve");
        assertNotNull(HeroTextureResolver.resolveEmissiveArmorTexture(
                HeroIteration.lookup("fiskheroes:ant_man"), EquipmentSlot.CHEST), "Ant-Man _lights must resolve");

        assertEquals(8, EntityTrickArrow.Mode.values().length, "Expected 8 Trick Arrow modes");
        assertEquals(EntityTrickArrow.Mode.NORMAL, EntityTrickArrow.Mode.byOrdinal(8), "Ordinal wrap should return NORMAL");
    }

    @Test
    void incrementFloatSnapsCleanlyToExactEndpoints() {
        HeroEntityData data = new HeroEntityData();
        String key = "fiskheroes:dyn/nanite_timer";
        for (int i = 0; i < 10; i++) {
            data.incrementFloat(key, 10.0F, 10.0F, true, false);
        }
        assertEquals(1.0F, data.getFloat(key), 0.0F, "10 ticks of increment(10.0F) must snap to exact 1.0F");

        for (int i = 0; i < 10; i++) {
            data.incrementFloat(key, 10.0F, 10.0F, false, true);
        }
        assertEquals(0.0F, data.getFloat(key), 0.0F, "10 ticks of decrement(10.0F) must snap to exact 0.0F");
    }

    @Test
    void all18AbilitySoundsMappedAndWebRopeRegistered() throws Exception {
        String[] expected = {
                "ability.flight.start", "ability.flight.boost",
                "ability.beam.charge", "ability.beam.fire", "ability.beam.loop",
                "ability.heat_vision", "ability.repulsor",
                "ability.speed.start", "ability.speed.stop",
                "ability.transform.on", "ability.transform.off",
                "ability.shield.toggle", "ability.blade.toggle",
                "ability.web.shoot", "ability.web.release",
                "ability.size.change", "ability.phase.toggle", "ability.sonic_wave"
        };
        try (InputStream is = HeroPackEngineTest.class.getResourceAsStream("/assets/fiskheroes/sounds.json")) {
            assertNotNull(is, "sounds.json must exist on classpath");
            JsonObject json = JsonParser.parseReader(new InputStreamReader(is, StandardCharsets.UTF_8)).getAsJsonObject();
            for (String key : expected) {
                assertTrue(json.has(key), "Missing sound mapping in sounds.json: " + key);
            }
        }
        assertNotNull(ModEntities.WEB_ROPE, "WEB_ROPE DeferredHolder must be registered in ModEntities");
    }

    @Test
    void loadsAllOriginalSoundEventsAndAudioAssets() throws Exception {
        HeroPackEngine.INSTANCE.reloadAll(null);
        HeroRendererRegistry.INSTANCE.loadAll();

        int soundCount = HeroSoundRegistry.INSTANCE.loadAll();
        assertTrue(soundCount >= 240, "Expected >= 240 original sound events loaded, got " + soundCount);
        assertTrue(HeroSoundRegistry.INSTANCE.getErrors().isEmpty(),
                () -> "Expected 0 sound event load errors, got: " + HeroSoundRegistry.INSTANCE.getErrors());

        // Verify EVERY entry in sounds.json has an explicit namespace and every fiskheroes .ogg exists
        try (InputStream is = HeroPackEngineTest.class.getResourceAsStream("/assets/fiskheroes/sounds.json")) {
            assertNotNull(is, "sounds.json must exist on classpath");
            JsonObject root = JsonParser.parseReader(new InputStreamReader(is, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var entry : root.entrySet()) {
                var soundsArr = entry.getValue().getAsJsonObject().getAsJsonArray("sounds");
                if (soundsArr == null) continue;
                for (var el : soundsArr) {
                    String name;
                    boolean isEvent = false;
                    if (el.isJsonPrimitive()) {
                        name = el.getAsString();
                    } else {
                        var obj = el.getAsJsonObject();
                        name = obj.get("name").getAsString();
                        isEvent = obj.has("type") && "event".equals(obj.get("type").getAsString());
                    }
                    assertTrue(name.contains(":"),
                            "sounds.json entry '" + entry.getKey() + "' has un-namespaced sound path: " + name);
                    if (!isEvent && name.startsWith("fiskheroes:")) {
                        String oggCp = "/assets/fiskheroes/sounds/" + name.substring("fiskheroes:".length()) + ".ogg";
                        assertNotNull(HeroPackEngineTest.class.getResource(oggCp),
                                "Missing .ogg referenced by sounds.json '" + entry.getKey() + "': " + oggCp);
                    }
                }
            }
        }

        // Verify original .ogg assets exist on classpath for core sounds
        for (String ogg : new String[]{
                "/assets/fiskheroes/sounds/suit/iron_man/flight_enable.ogg",
                "/assets/fiskheroes/sounds/ambient/flight_loop.ogg",
                "/assets/fiskheroes/sounds/suit/charged_beam_loop.ogg"
        }) {
            assertNotNull(HeroPackEngineTest.class.getResource(ogg), "Original .ogg must exist on classpath: " + ogg);
        }

        // Verify hero & modifier sound events resolve cleanly on Iron Man MK85
        Hero mk85 = HeroRegistry.INSTANCE.getHero("fiskheroes:iron_man_mk85");
        assertNotNull(mk85, "iron_man_mk85 must exist");
        assertTrue(mk85.getSoundEvents("MASK_OPEN").contains("fiskheroes:mk50_mask_open"),
                "MK85 MASK_OPEN must resolve to fiskheroes:mk50_mask_open");
        ModifierEntry cb = mk85.getModifierEntries().filter(e -> e.modifier == Modifier.CHARGED_BEAM).findFirst().orElse(null);
        assertNotNull(cb, "MK85 must have CHARGED_BEAM modifier");
        assertTrue(cb.getSoundEvents("SHOOT").contains("fiskheroes:mk85_beam_start"),
                "MK85 CHARGED_BEAM SHOOT must resolve to fiskheroes:mk85_beam_start");

        // Verify animationEvents populated on HeroRendererSpec
        HeroRendererSpec mk85Spec = HeroRendererRegistry.INSTANCE.get("fiskheroes:iron_man_mk85");
        assertNotNull(mk85Spec);
        assertEquals("fiskheroes:iron_man_dive", mk85Spec.animationEvents.get("FLIGHT_DIVE"),
                "MK85 renderer must register FLIGHT_DIVE animation event");
    }

    @Test
    void fabricatorNodesAndMachineAssetsExist() {
        HeroPackEngine.INSTANCE.reloadAll(null);

        var tier1 = FabricatorRegistry.INSTANCE.getNode("fiskheroes:tier1");
        assertNotNull(tier1, "tier1 node must exist");
        assertTrue(tier1.autoUnlock, "tier1 must autoUnlock");
        assertNotNull(tier1.icon, "tier1 must have icon data");
        assertEquals("1", tier1.icon.text());

        var defense = FabricatorRegistry.INSTANCE.getNode("fiskheroes:defense");
        assertNotNull(defense, "defense node must exist");
        assertNotNull(defense.icon, "defense must have icon data");
        assertNotNull(defense.icon.texture(), "defense icon texture must be parsed");

        var ironMan = FabricatorRegistry.INSTANCE.getNode("fiskheroes:iron_man");
        assertNotNull(ironMan, "iron_man node must exist");
        assertNotNull(ironMan.getSuit(), "iron_man node must resolve to Hero");
        assertTrue(ironMan.hasAnyPrice(), "iron_man node must have default suit tier price");

        // Verify all 2-block Suit Fabricator model & machine GUI textures exist
        for (String asset : new String[]{
                "/assets/fiskheroes/textures/models/tiles/suit_fabricator.png",
                "/assets/fiskheroes/textures/models/tiles/suit_fabricator_lights.png",
                "/assets/fiskheroes/textures/models/tiles/cosmic_suit_fabricator.png",
                "/assets/fiskheroes/textures/models/tiles/cosmic_suit_fabricator_lights.png",
                "/assets/fiskheroes/textures/gui/container/suit_fabricator.png",
                "/assets/fiskheroes/textures/gui/container/suit_iterator.png",
                "/assets/fiskheroes/textures/gui/container/alloy_smeltery.png",
                "/assets/fiskheroes/textures/gui/container/display_stand.png",
                "/assets/fiskheroes/textures/gui/widgets.png"
        }) {
            assertNotNull(HeroPackEngineTest.class.getResource(asset), "Missing required machine/GUI texture: " + asset);
        }
    }

    @Test
    void ironManBoostFlightRotationIsNotDoublePitched() {
        FskAnimationRegistry.INSTANCE.loadAll();
        Script flight = FskAnimationRegistry.INSTANCE.createFresh("fiskheroes:flight/iron_man.anim.json");
        assertNotNull(flight, "flight/iron_man.anim.json must compile");

        java.util.List<Double> xRotAngles = new java.util.ArrayList<>();
        flight.addListener((ch, args) -> {
            if ("rotate".equals(ch) && args.length >= 4 && args[1] == 1.0 && args[2] == 0.0 && args[3] == 0.0) {
                xRotAngles.add(args[0]);
            }
        });
        flight.assign("data_0", 1.0);
        flight.assign("data_1", 1.0);
        flight.assign("data_2", 1.0);
        flight.assign("pitch", 0.0);
        flight.assign("motX", 0.0);
        flight.assign("motY", 0.0);
        flight.assign("motZ", 1.0);
        flight.assign("lookX", 0.0);
        flight.assign("lookY", 0.0);
        flight.assign("lookZ", 1.0);
        flight.run();

        double totalX = xRotAngles.stream().mapToDouble(Double::doubleValue).sum();
        assertTrue(totalX <= -75.0 && totalX >= -85.0,
                "Iron Man level boost flight X rotation should be ~-80 deg (not double-pitched to -140), got: " + totalX);

        // Verify flight_lean emits 0 rotation when data = 0 (controlled flight heroes keep flight_animation = 0)
        Script lean = FskAnimationRegistry.INSTANCE.createFresh("fiskheroes:flight_lean");
        assertNotNull(lean, "flight_lean must compile");
        final double[] leanX = {0.0};
        lean.addListener((ch, args) -> {
            if ("rotate".equals(ch) && args.length >= 4 && args[1] == 1.0) {
                leanX[0] += args[0];
            }
        });
        lean.assign("data", 0.0);
        lean.assign("motX", 0.0);
        lean.assign("motZ", 1.0);
        lean.run();
        assertEquals(0.0, leanX[0], 1e-5, "flight_lean must emit 0 rotation when flight_animation == 0");
    }

    @Test
    void loadsAll17SpeedsterTrailsWithExactOriginalColors() {
        var trailReg = com.fiskmods.heroes.client.render.trail.TrailRegistry.INSTANCE;
        trailReg.loadAll();
        assertTrue(trailReg.getErrors().isEmpty(), () -> "Expected 0 trail load errors, got: " + trailReg.getErrors());
        assertTrue(trailReg.size() >= 18, "Expected 17 JSON trails + builtin/lightning_rgb_6, got " + trailReg.size());

        // Verify exact parent inheritance & @COLOR substitution for every speedster variant
        assertEquals(0xFF4D00, trailReg.get("fiskheroes:lightning_gold").lightning.color);
        assertEquals(0xFF9B00, trailReg.get("fiskheroes:lightning_amber").lightning.color);
        assertEquals(0xFF2300, trailReg.get("fiskheroes:lightning_orange").lightning.color);
        assertEquals(0xFF0000, trailReg.get("fiskheroes:lightning_red").lightning.color);
        assertEquals(0xFFD53A, trailReg.get("fiskheroes:lightning_yellow").lightning.color);
        assertEquals(0xE0FFFF, trailReg.get("fiskheroes:lightning_white").lightning.color);
        assertEquals(0x0059FF, trailReg.get("fiskheroes:velocity_nine").lightning.color);
        assertEquals(0xFFFF68, trailReg.get("fiskheroes:lightning_comics_yellow").lightning.color);
        assertEquals(0x9BFF38, trailReg.get("fiskheroes:lightning_comics_lime").lightning.color);

        var zoom = trailReg.get("fiskheroes:lightning_zoom");
        assertNotNull(zoom.lightning);
        assertEquals(0x0059FF, zoom.lightning.color);
        assertNotNull(zoom.flicker);
        assertFalse(zoom.flicker.confined, "Zoom flicker must be unconfined (crackles while idle)");

        var zoomPink = trailReg.get("fiskheroes:lightning_zoom_pink");
        assertEquals(0xFF6BFF, zoomPink.lightning.color);
        assertNotNull(zoomPink.particles, "Zoom Pink must include floating heart particles");

        var shazam = trailReg.get("fiskheroes:shazam");
        assertEquals(0xFFF56D, shazam.lightning.color);
        assertNotNull(shazam.blur);
        assertEquals(0x85100B, shazam.blur.color);

        var rgb = trailReg.get("builtin/lightning_rgb_6");
        assertNotNull(rgb);
        assertTrue(rgb.lightning.isRgb);
        assertEquals(6, rgb.lightning.density);

        // Verify distinct hero renderer trail bindings
        HeroRendererRegistry.INSTANCE.loadAll();
        assertEquals("fiskheroes:lightning_gold", HeroRendererRegistry.INSTANCE.get("fiskheroes:the_flash").getDefaultTrailKey());
        assertEquals("fiskheroes:lightning_amber", HeroRendererRegistry.INSTANCE.get("fiskheroes:kid_flash").getDefaultTrailKey());
        assertEquals("fiskheroes:lightning_red", HeroRendererRegistry.INSTANCE.get("fiskheroes:reverse_flash").getDefaultTrailKey());
        assertEquals("fiskheroes:lightning_zoom", HeroRendererRegistry.INSTANCE.get("fiskheroes:zoom").getDefaultTrailKey());
        assertEquals("fiskheroes:lightning_comics_yellow", HeroRendererRegistry.INSTANCE.get("fiskheroes:godspeed_comics").getDefaultTrailKey());
        assertEquals(2, HeroRendererRegistry.INSTANCE.get("fiskheroes:trajectory").trailProperties.size(),
                "Trajectory must preserve both yellow and Velocity-9 blue trail bindings");
    }

    @Test
    void intangibilityHeroesAndBlockRulesWork() {
        HeroPackEngine.INSTANCE.reloadAll(null);

        Hero vision = HeroRegistry.INSTANCE.getHero("fiskheroes:vision");
        assertNotNull(vision, "Vision must exist");
        assertTrue(vision.getKeyBinding("INTANGIBILITY") >= 1, "Vision must have INTANGIBILITY keybind");
        ModifierEntry visIntang = vision.getModifierEntries().filter(e -> e.modifier == Modifier.INTANGIBILITY).findFirst().orElse(null);
        assertNotNull(visIntang, "Vision must have INTANGIBILITY modifier");
        assertTrue(visIntang.getBoolean("isAbsolute", false), "Vision intangibility must be absolute");

        Hero mmh = HeroRegistry.INSTANCE.getHero("fiskheroes:martian_manhunter");
        assertNotNull(mmh, "Martian Manhunter must exist");
        assertTrue(mmh.getKeyBinding("INTANGIBILITY") >= 1, "Martian Manhunter must have INTANGIBILITY keybind");
        ModifierEntry mmhIntang = mmh.getModifierEntries().filter(e -> e.modifier == Modifier.INTANGIBILITY).findFirst().orElse(null);
        assertNotNull(mmhIntang, "Martian Manhunter must have INTANGIBILITY modifier");
        assertFalse(mmhIntang.getBoolean("isAbsolute", true), "Martian Manhunter intangibility must be non-absolute");
    }

    @Test
    void spellWheelAndUtilityBeltDefinitionsMatchOriginal() {
        HeroPackEngine.INSTANCE.reloadAll(null);
        HeroRendererRegistry.INSTANCE.loadAll();

        // icons.png must exist for Spell Wheel (v=83) and Utility Belt Wheel (v=65)
        assertNotNull(getClass().getResource("/assets/fiskheroes/textures/gui/icons.png"),
                "assets/fiskheroes/textures/gui/icons.png must exist");

        // Doctor Strange spells
        Hero strange = HeroRegistry.INSTANCE.getHero("fiskheroes:doctor_strange");
        assertNotNull(strange, "Doctor Strange must exist");
        var spells = HeroSpellEquipment.getSpells(null, strange);
        assertTrue(spells.size() >= 4, "Doctor Strange should have >= 4 spells, got " + spells.size());
        var whip = spells.stream().filter(s -> s.type() == HeroSpellEquipment.SpellType.WHIP).findFirst().orElse(null);
        assertNotNull(whip, "Doctor Strange must have WHIP spell");
        assertEquals("wssds", whip.sequence());
        assertEquals(50, whip.maxCooldown());
        assertNotNull(HeroRendererRegistry.INSTANCE.get("fiskheroes:doctor_strange"));

        // Spider-Man webs
        Hero spidey = HeroRegistry.INSTANCE.getHero("fiskheroes:spider_man");
        assertNotNull(spidey);
        var webs = HeroSpellEquipment.getEquipment(null, spidey);
        assertEquals(4, webs.size(), "Spider-Man must have 4 web types");
        assertEquals(HeroSpellEquipment.EquipmentType.STICKY_WEB, webs.get(0).type());

        // Batman utility belt default trio
        Hero batman = HeroRegistry.INSTANCE.getHero("fiskheroes:batman_dceu");
        assertNotNull(batman);
        var belt = HeroSpellEquipment.getEquipment(null, batman);
        assertEquals(3, belt.size(), "Batman must resolve default utility belt trio");
        assertEquals(HeroSpellEquipment.EquipmentType.BATARANG, belt.get(0).type());
        assertEquals(HeroSpellEquipment.EquipmentType.FREEZE_GRENADE, belt.get(1).type());
        assertEquals(HeroSpellEquipment.EquipmentType.SMOKE_PELLET, belt.get(2).type());
    }
}
