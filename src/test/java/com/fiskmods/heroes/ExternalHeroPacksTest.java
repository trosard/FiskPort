package com.fiskmods.heroes;

import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.render.model.TabulaModel;
import com.fiskmods.heroes.client.render.model.TabulaModelRegistry;
import com.fiskmods.heroes.client.render.trail.TrailRegistry;
import com.fiskmods.heroes.client.render.weapon.FiskTagWeaponRendererRegistry;
import com.fiskmods.heroes.client.render.weapon.FiskTagWeaponRendererSpec;
import com.fiskmods.heroes.client.sound.HeroSoundRegistry;
import com.fiskmods.heroes.common.animation.FskAnimationRegistry;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.hero.Modifier;
import com.fiskmods.heroes.common.hero.ModifierEntry;
import com.fiskmods.heroes.common.item.weapon.FiskTagWeaponRegistry;
import com.fiskmods.heroes.pack.HeroPackEngine;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.fiskmods.heroes.pack.JSHero;
import com.fiskmods.heroes.pack.accessor.PackLoader;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class ExternalHeroPacksTest {
    private static final Path UPLOAD_DIR = Path.of("C:/Users/yigit/.gemini/antigravity/brain/11bee79a-dba8-4263-a37d-febe222825ea/.user_uploaded");

    private static final Map<String, String> PACKS = Map.of(
            "media_1798139773030_0cde727f.zip", "jmcthp-v3.3.0.zip",
            "media_1798139773038_eb8d5cf5.zip", "Sabri_Enhanced_HP_2.0.6.zip",
            "media_1798139773032_4f12de79.zip", "SecretHeroes-5.1.6.zip",
            "media_1798139773038_c1201743.zip", "sind2.2.0.zip",
            "media_1798139773039_e2bc89ff.zip", "Skarlet_4.2.zip",
            "media_1798139773043_2ff9ead7.zip", "unconventional_2.3.0_release_final_update.zip",
            "media_1798139773033_516d8bcd.zip", "InfinityStones-v3.1.zip"
    );

    @AfterEach
    void cleanupIndex() {
        // Release open ZipFile handles on Windows so JUnit @TempDir can delete temp ZIPs cleanly,
        // and reset index back to built-in pack for subsequent unit tests.
        HeroPackResourceIndex.INSTANCE.rebuild(null);
    }

    @Test
    void allSevenExternalPacksLoadCleanly(@TempDir Path tempDir) throws Exception {
        Assumptions.assumeTrue(Files.isDirectory(UPLOAD_DIR), "Uploaded HeroPack ZIPs not present");
        for (Map.Entry<String, String> e : PACKS.entrySet()) {
            Path src = UPLOAD_DIR.resolve(e.getKey());
            Assumptions.assumeTrue(Files.isRegularFile(src), "Missing " + e.getValue());
            Files.copy(src, tempDir.resolve(e.getValue()), StandardCopyOption.REPLACE_EXISTING);
        }

        HeroPackEngine.LoadReport report = HeroPackEngine.INSTANCE.reloadAll(tempDir);
        int fskCount = FskAnimationRegistry.INSTANCE.loadAll();
        int rendCount = HeroRendererRegistry.INSTANCE.loadAll();
        TrailRegistry.INSTANCE.loadAll();
        int trailCount = TrailRegistry.INSTANCE.size();
        int soundCount = HeroSoundRegistry.INSTANCE.loadAll();
        int tblCount = TabulaModelRegistry.INSTANCE.loadAll();
        int weaponRendCount = FiskTagWeaponRendererRegistry.INSTANCE.loadAll();

        System.out.println("=== EXTERNAL HEROPACKS SUMMARY ===");
        System.out.println("Packs: " + report.packCount() + ", Heroes: " + report.heroCount()
                + ", Iterations: " + report.iterationCount() + ", Powers: " + report.powerCount());
        System.out.println("FSK/anim.json: " + fskCount + " (errors: " + FskAnimationRegistry.INSTANCE.getErrors().size() + ")");
        System.out.println("Renderers: " + rendCount + " (errors: " + HeroRendererRegistry.INSTANCE.getErrors().size() + ")");
        System.out.println("Trails: " + trailCount + " (errors: " + TrailRegistry.INSTANCE.getErrors().size() + ")");
        System.out.println("Sounds: " + soundCount + " (errors: " + HeroSoundRegistry.INSTANCE.getErrors().size() + ")");
        System.out.println("Tabula .tbl: " + tblCount + " (errors: " + TabulaModelRegistry.INSTANCE.getErrors().size() + ")");
        System.out.println("FiskTag 3D weapon renderers: " + weaponRendCount + " (errors: " + FiskTagWeaponRendererRegistry.INSTANCE.getErrors().size() + ")");

        printErrors("HeroPackEngine", report.errors());
        printErrors("FskAnimationRegistry", FskAnimationRegistry.INSTANCE.getErrors());
        printErrors("HeroRendererRegistry", HeroRendererRegistry.INSTANCE.getErrors());
        printErrors("TrailRegistry", TrailRegistry.INSTANCE.getErrors());
        printErrors("HeroSoundRegistry", HeroSoundRegistry.INSTANCE.getErrors());
        printErrors("TabulaModelRegistry", TabulaModelRegistry.INSTANCE.getErrors());
        printErrors("FiskTagWeaponRendererRegistry", FiskTagWeaponRendererRegistry.INSTANCE.getErrors());

        assertEquals(8, report.packCount(), "Expected built-in + 7 external packs");
        assertTrue(report.heroCount() >= 320, "Expected >= 320 heroes, got " + report.heroCount());
        assertTrue(report.powerCount() >= 400, "Expected >= 400 powers, got " + report.powerCount());

        // Built-in icon index must stay pinned to 58 for The Flash
        Hero flash = HeroRegistry.INSTANCE.getHero("fiskheroes:the_flash");
        assertNotNull(flash);
        assertEquals(58, HeroRegistry.INSTANCE.getIconIndex(flash), "The Flash baked icon index must stay 58");

        // External hero icon index must map to EXTERNAL_ICON_INDEX (1000)
        Hero gauntlet = HeroRegistry.INSTANCE.getHero("infinitystones:infinity_gauntlet");
        assertNotNull(gauntlet, "infinitystones:infinity_gauntlet should be loaded");
        assertEquals(HeroRegistry.EXTERNAL_ICON_INDEX, HeroRegistry.INSTANCE.getIconIndex(gauntlet));

        // Verify .tx.json static/dynamic resolution across external pack domains
        assertNotNull(HeroRendererSpec.resolveTexturePath("jmctheroes:arkham/arkham_knight_mask.tx.json", null),
                "Dynamic .tx.json should resolve fallback texture");
        assertNotNull(HeroRendererSpec.resolveTexturePath("jmctheroes:blue_beetle/beetle_wings_base.tx.json", null),
                "Range .tx.json should resolve min texture");

        // Verify authentic original pixel-art item icons across all 7 external HeroPacks
        assertIcon("jmctheroes:anissa", 1, "jmctheroes:textures/items/heroes/anissa_1.png");
        assertIcon("jmctheroes:anissa", 2, "jmctheroes:textures/items/heroes/conquest_2.png");
        assertIcon("sind:mark1", 0, "sind:textures/items/heroes/mark1/0.png");
        assertIcon("sind:mark1", 1, "sind:textures/items/heroes/mark1/1.png");
        assertIcon("skarlet:gwenpool", 0, "skarlet:textures/items/heroes/gwenpool_0.png");
        assertIcon("sabri:black_widow", 1, "sabri:textures/items/heroes/black_widow_1.png");
        assertIcon("infinitystones:infinity_gauntlet", 1, "infinitystones:textures/items/heroes/infinity_gauntlet_1.png");
        assertIconPresent("secretheroes:the_flash", 0);
        assertIconPresent("unconventional:the_flash_dceu", 1);

        int totalPieces = 0;
        int resolvedItemIcons = 0;
        for (Hero h : HeroRegistry.INSTANCE.getAllHeroes()) {
            if ("fiskheroes".equals(h.getDomain())) continue;
            HeroIteration iter = h.getDefault();
            HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
            for (int slot = 0; slot < 4; slot++) {
                if (!h.hasPieceOfSet(slot)) continue;
                totalPieces++;
                ResourceLocation icon = HeroRendererSpec.resolveItemIcon(iter, spec, slot);
                if (icon != null && icon.getPath().startsWith("textures/items/heroes/")) {
                    resolvedItemIcons++;
                }
            }
        }
        double pct = totalPieces > 0 ? (resolvedItemIcons * 100.0 / totalPieces) : 0.0;
        System.out.printf(java.util.Locale.ROOT, "External HeroPack item icon coverage: %d / %d (%.1f%%)%n",
                resolvedItemIcons, totalPieces, pct);
        assertTrue(pct >= 95.0, "Expected >= 95% authentic item icon coverage, got " + pct + "%");

        // Verify FiskTag weapon definitions loaded across all packs
        int weaponCount = FiskTagWeaponRegistry.INSTANCE.size();
        System.out.println("FiskTag weapons: " + weaponCount);
        assertTrue(weaponCount >= 43, "Expected >= 43 FiskTag weapons, got " + weaponCount);
        FiskTagWeaponRegistry.WeaponDef mjolnirDef = FiskTagWeaponRegistry.INSTANCE.get("sabri:mjolnir");
        assertNotNull(mjolnirDef, "sabri:mjolnir weapon definition must be loaded");
        assertTrue(mjolnirDef.displayName().contains("Mj"), "Mjolnir displayName mismatch: " + mjolnirDef.displayName());
        assertNotNull(mjolnirDef.iconTexture(), "Mjolnir iconTexture must be resolved");
        assertEquals("sabri:textures/fisktag/weapons/inventory/mjolnir.png", mjolnirDef.iconTexture().toString());

        // Verify PackLoader numerical item ID parity & deterministic fallback
        int miniSuitId = PackLoader.INSTANCE.getNumericalItemId("fiskheroes:mini_suit");
        assertTrue(miniSuitId > 0, "PackLoader.getNumericalItemId must return a positive id");
        assertEquals(miniSuitId, PackLoader.INSTANCE.getNumericalItemId("fiskheroes:mini_suit"));
        assertTrue(PackLoader.INSTANCE.isPackLoaded("sind"), "PackLoader.isPackLoaded('sind') must be true");
        assertNotNull(PackLoader.INSTANCE.getSide());

        // Verify Thor (sabri:thor) has structured included Mjolnir primary weapon entry
        Hero thor = HeroRegistry.INSTANCE.getHero("sabri:thor");
        assertNotNull(thor, "sabri:thor must exist");
        assertEquals(1, thor.getWeaponEntries().size(), "Thor must have 1 primary weapon entry (Mjolnir)");
        assertTrue(thor.getWeaponEntries().get(0).included(), "Thor's Mjolnir must be included=true");
        assertTrue(thor.getWeaponEntries().get(0).rawSpec().contains("sabri:mjolnir"));

        // Verify Thanos (infinitystones:infinity_gauntlet) has 6 excluded Infinity Stone entries & hides keys when empty
        Hero thanos = HeroRegistry.INSTANCE.getHero("infinitystones:infinity_gauntlet");
        assertNotNull(thanos, "infinitystones:infinity_gauntlet must exist");
        assertEquals(6, thanos.getWeaponEntries().size(), "Thanos must have 6 primary weapon entries (Infinity Stones)");
        assertTrue(thanos.getWeaponEntries().stream().noneMatch(Hero.WeaponEntry::included),
                "All 6 Infinity Stone entries on Thanos must be included=false");
        long thanosActiveKeys = thanos.getKeyBindings().keySet().stream()
                .filter(k -> thanos.isKeyBindActive(null, k))
                .count();
        assertEquals(0, thanosActiveKeys, "Thanos must have 0 active keybinds when no stones are slotted");

        // Verify Kite Man (jmctheroes:kite_man) has enabled powered GLIDING modifier
        Hero kiteMan = HeroRegistry.INSTANCE.getHero("jmctheroes:kite_man");
        assertNotNull(kiteMan, "jmctheroes:kite_man must exist");
        ModifierEntry kiteGlide = kiteMan.getEnabledModifier(null, Modifier.GLIDING);
        assertNotNull(kiteGlide, "Kite Man must have enabled GLIDING modifier");
        assertTrue(kiteGlide.getBoolean("isPowered", false), "Kite Man's gliding must be powered");

        Hero mk85 = HeroRegistry.INSTANCE.getHero("fiskheroes:iron_man_mk85");
        assertNotNull(mk85, "fiskheroes:iron_man_mk85 must exist");
        assertFalse(mk85.isKeyBindActive(null, "BLADE"), "Iron Man MK85 must hide BLADE when nanites are off");

        // Full 322-hero JS condition exception audit!
        List<String> jsErrors = new java.util.ArrayList<>();
        JSHero.ERROR_LISTENER = (ctx, ex) -> jsErrors.add(ctx + " -> " + ex.getClass().getSimpleName() + ": " + ex.getMessage());
        try {
            int heroesWithZeroActiveKeys = 0;
            for (Hero h : HeroRegistry.INSTANCE.getAllHeroes()) {
                long activeKeys = 0;
                for (String k : h.getKeyBindings().keySet()) {
                    if (h.isKeyBindActive(null, k)) activeKeys++;
                }
                if (!h.getKeyBindings().isEmpty() && activeKeys == 0) {
                    heroesWithZeroActiveKeys++;
                }
                h.getModifierEntries().forEach(m -> h.isModifierEnabled(null, m));
                h.hasProperty(null, Hero.Property.MASK_TOGGLE);
                h.getEffectiveTier(null);
                h.getAttributeProfile(null);
            }
            System.out.println("322-hero JS audit: exceptions=" + jsErrors.size()
                    + ", heroesWithDeclaredKeysButZeroActive=" + heroesWithZeroActiveKeys);
            if (!jsErrors.isEmpty()) {
                printErrors("JS Condition Audit", jsErrors);
            }
            // Verify sind Iron Man suits now evaluate active keybinds cleanly
            for (String suitId : List.of("sind:mark7", "sind:mark9", "sind:mark39")) {
                Hero suit = HeroRegistry.INSTANCE.getHero(suitId);
                assertNotNull(suit, suitId + " must exist");
                long suitActive = suit.getKeyBindings().keySet().stream()
                        .filter(k -> suit.isKeyBindActive(null, k)).count();
                System.out.println(suitId + " active keybinds (null entity): " + suitActive + " / " + suit.getKeyBindings().size());
                assertTrue(suitActive > 0, suitId + " must have active keybinds (PackLoader fix)");
            }
        } finally {
            JSHero.ERROR_LISTENER = null;
        }
        assertTrue(jsErrors.isEmpty(), "Expected 0 JS exceptions across all heroes, got " + jsErrors.size() + ": " + jsErrors.subList(0, Math.min(10, jsErrors.size())));

        // Verify first-person arm coverage & dynamic arm effects metadata
        for (String armHeroId : List.of("fiskheroes:iron_man_mk85", "fiskheroes:the_flash", "fiskheroes:spider_man", "sabri:thor")) {
            Hero ah = HeroRegistry.INSTANCE.getHero(armHeroId);
            assertNotNull(ah, armHeroId + " must exist");
            HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(ah.getDefault());
            assertNotNull(spec, armHeroId + " renderer spec must exist");
            assertTrue(spec.showModel[1][HeroRendererSpec.PART_RIGHT_ARM], armHeroId + " chestplate must cover rightArm");
            assertTrue(spec.showModel[1][HeroRendererSpec.PART_LEFT_ARM], armHeroId + " chestplate must cover leftArm");
        }

        // Verify JSRendererProxies records side, curve, offset, rotation for arm_overlay & shield effects
        var testEff = new com.fiskmods.heroes.client.render.hero.JSRendererProxies.JSEffect("fiskheroes:shield");
        testEff.setSide("both");
        testEff.setCurve((Object) 15.0, (Object) 50.0);
        testEff.setOffset(3.5, 7.0, -3.0);
        testEff.setRotation(55.0, -20.0, 20.0);
        assertEquals("BOTH", testEff.side);
        assertEquals(15.0, testEff.curveX, 1e-4);
        assertEquals(50.0, testEff.curveY, 1e-4);
        assertEquals(3.5, testEff.offsetX, 1e-4);
        assertEquals(55.0, testEff.rotX, 1e-4);

        // Verify core FSK firstPerson hand animation scripts emit firstPerson translate/rotate outputs
        for (String fpScriptId : List.of("fiskheroes:aiming", "fiskheroes:blocking", "fiskheroes:dual_hand_beam", "fiskheroes:web_aim_right")) {
            com.fiskmods.fsk.Script script = FskAnimationRegistry.INSTANCE.createFresh(fpScriptId);
            assertNotNull(script, "Missing FSK script: " + fpScriptId);
            boolean[] sawFp = {false};
            int[] fpOps = {0};
            script.addListener((ch, args) -> {
                if ("firstPerson".equals(ch)) {
                    sawFp[0] = args.length > 0 && args[0] != 0.0;
                } else if (sawFp[0] && ("translate".equals(ch) || "rotate".equals(ch))) {
                    fpOps[0]++;
                }
            });
            script.assign("data", 1.0);
            script.run();
            assertTrue(fpOps[0] > 0, fpScriptId + " must emit firstPerson translate/rotate commands");
        }

        // Verify Tabula v5 .tbl models and FiskTag 3D weapon renderers resolve non-empty geometry + textures
        assertTrue(weaponRendCount >= 40, "Expected >= 40 FiskTag 3D weapon renderers, got " + weaponRendCount);
        for (String wId : List.of("sabri:mjolnir", "jmctheroes:stormbreaker", "sabri:double_edged_sword", "unconventional:wonder_woman_dceu_sword")) {
            FiskTagWeaponRendererSpec wSpec = FiskTagWeaponRendererRegistry.INSTANCE.get(wId);
            assertNotNull(wSpec, "Missing 3D weapon renderer spec: " + wId);
            FiskTagWeaponRendererSpec.WeaponModelResource mRes = wSpec.getModelFor3D();
            assertNotNull(mRes, "Missing 3D model resource for weapon: " + wId);
            TabulaModel tbl = wSpec.resolveTabulaModel(mRes);
            assertNotNull(tbl, "Missing TabulaModel for weapon: " + wId + " (model key: " + mRes.key + ")");
            assertTrue(tbl.getCubeCount() > 0, "TabulaModel has 0 cubes for weapon: " + wId + " (projVersion=" + tbl.projVersion + ")");
            ResourceLocation baseTex = wSpec.resolveWeaponTexture(null, mRes.texture.baseKey);
            assertNotNull(baseTex, "Missing base texture for weapon: " + wId + " (key: " + mRes.texture.baseKey + ")");
            System.out.println("Verified 3D weapon " + wId + " -> model=" + tbl.id + " (v" + tbl.projVersion + ", cubes=" + tbl.getCubeCount() + "), tex=" + baseTex);
        }

        // Verify ALL 43 FiskTag weapon definitions coverage for 3D models + textures
        int weaponsWith3D = 0;
        int weaponsWith3DTotal = 0;
        for (FiskTagWeaponRegistry.WeaponDef wd : FiskTagWeaponRegistry.INSTANCE.getAll()) {
            weaponsWith3DTotal++;
            FiskTagWeaponRendererSpec wSpec = FiskTagWeaponRendererRegistry.INSTANCE.get(wd.id());
            if (wSpec == null) continue;
            FiskTagWeaponRendererSpec.WeaponModelResource mRes = wSpec.getModelFor3D();
            if (mRes == null) continue;
            TabulaModel tbl = wSpec.resolveTabulaModel(mRes);
            ResourceLocation baseTex = wSpec.resolveWeaponTexture(null, mRes.texture.baseKey);
            if (tbl != null && tbl.getCubeCount() > 0 && baseTex != null) {
                weaponsWith3D++;
            } else {
                System.out.println("  [3D gap] " + wd.id() + " model=" + (tbl == null ? "null" : tbl.id + "(cubes=" + tbl.getCubeCount() + ")") + " tex=" + baseTex);
            }
        }
        System.out.println("FiskTag 3D weapon coverage (model+tex): " + weaponsWith3D + " / " + weaponsWith3DTotal);

        // Verify ALL 721 .tbl models have >0 cubes (proves both Tabula v2 and v5 bake cleanly)
        int zeroCubeModels = 0;
        for (com.fiskmods.heroes.pack.HeroPackResourceIndex.IndexedResource res : HeroPackResourceIndex.INSTANCE.list("models/", ".tbl")) {
            String rel = res.relPath().substring("models/".length(), res.relPath().length() - 4);
            String key = res.domain() + ":" + rel;
            TabulaModel m = TabulaModelRegistry.INSTANCE.get(key);
            if (m != null && m.getCubeCount() == 0) {
                zeroCubeModels++;
            }
        }
        System.out.println("Tabula .tbl models with 0 cubes: " + zeroCubeModels + " / " + tblCount);
        assertEquals(0, zeroCubeModels, "Expected 0 empty Tabula models after v5 support");

        // Regression test: animating sabri:weapons/mjolnir must NOT collapse its duplicate-named "cube" children!
        TabulaModel mjolnirModel = TabulaModelRegistry.INSTANCE.get("sabri:weapons/mjolnir");
        assertNotNull(mjolnirModel, "sabri:weapons/mjolnir must exist");
        mjolnirModel.resetPose();
        List<net.minecraft.client.model.geom.ModelPart> mjCubes = mjolnirModel.getPartsByName("cube");
        assertTrue(mjCubes.size() >= 10, "Expected >= 10 'cube' child parts in mjolnir.tbl, got " + mjCubes.size());
        float[][] beforePoses = new float[mjCubes.size()][6];
        for (int i = 0; i < mjCubes.size(); i++) {
            var p = mjCubes.get(i);
            beforePoses[i] = new float[]{p.x, p.y, p.z, p.xRot, p.yRot, p.zRot};
        }
        mjolnirModel.applyFskAnimation("sabri:mjolnir", new double[8], 0.0, 0.0F);
        for (int i = 0; i < mjCubes.size(); i++) {
            var p = mjCubes.get(i);
            assertEquals(beforePoses[i][0], p.x, 1e-5F, "mjolnir cube[" + i + "].x collapsed!");
            assertEquals(beforePoses[i][1], p.y, 1e-5F, "mjolnir cube[" + i + "].y collapsed!");
            assertEquals(beforePoses[i][2], p.z, 1e-5F, "mjolnir cube[" + i + "].z collapsed!");
            assertEquals(beforePoses[i][3], p.xRot, 1e-5F, "mjolnir cube[" + i + "].xRot collapsed!");
            assertEquals(beforePoses[i][4], p.yRot, 1e-5F, "mjolnir cube[" + i + "].yRot collapsed!");
            assertEquals(beforePoses[i][5], p.zRot, 1e-5F, "mjolnir cube[" + i + "].zRot collapsed!");
        }
        mjolnirModel.resetPose();

        // Assert zero errors across every subsystem
        assertTrue(report.errors().isEmpty(), "HeroPackEngine errors: " + report.errors());
        assertTrue(FskAnimationRegistry.INSTANCE.getErrors().isEmpty(), "FSK errors: " + FskAnimationRegistry.INSTANCE.getErrors());
        assertTrue(HeroRendererRegistry.INSTANCE.getErrors().isEmpty(), "Renderer errors: " + HeroRendererRegistry.INSTANCE.getErrors());
        assertTrue(TrailRegistry.INSTANCE.getErrors().isEmpty(), "Trail errors: " + TrailRegistry.INSTANCE.getErrors());
        assertTrue(HeroSoundRegistry.INSTANCE.getErrors().isEmpty(), "Sound errors: " + HeroSoundRegistry.INSTANCE.getErrors());
        assertTrue(TabulaModelRegistry.INSTANCE.getErrors().isEmpty(), "Tabula errors: " + TabulaModelRegistry.INSTANCE.getErrors());
        assertTrue(FiskTagWeaponRendererRegistry.INSTANCE.getErrors().isEmpty(), "FiskTag weapon renderer errors: " + FiskTagWeaponRendererRegistry.INSTANCE.getErrors());
    }

    private static void assertIcon(String heroId, int slot, String expected) {
        Hero h = HeroRegistry.INSTANCE.getHero(heroId);
        assertNotNull(h, "Missing hero: " + heroId);
        HeroIteration iter = h.getDefault();
        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
        ResourceLocation loc = HeroRendererSpec.resolveItemIcon(iter, spec, slot);
        assertNotNull(loc, "Expected item icon for " + heroId + " slot " + slot);
        assertEquals(expected, loc.toString(), "Item icon mismatch for " + heroId + " slot " + slot);
    }

    private static void assertIconPresent(String heroId, int slot) {
        Hero h = HeroRegistry.INSTANCE.getHero(heroId);
        assertNotNull(h, "Missing hero: " + heroId);
        HeroIteration iter = h.getDefault();
        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
        ResourceLocation loc = HeroRendererSpec.resolveItemIcon(iter, spec, slot);
        assertNotNull(loc, "Expected item icon for " + heroId + " slot " + slot);
        assertTrue(loc.getPath().startsWith("textures/items/heroes/"),
                "Expected textures/items/heroes/ icon for " + heroId + " slot " + slot + ", got " + loc);
    }

    private static void printErrors(String name, List<String> errors) {
        if (errors.isEmpty()) return;
        System.out.println("--- " + name + " ERRORS (" + errors.size() + ") ---");
        for (int i = 0; i < Math.min(40, errors.size()); i++) {
            System.out.println("  " + errors.get(i));
        }
        if (errors.size() > 40) {
            System.out.println("  ... and " + (errors.size() - 40) + " more");
        }
    }
}
