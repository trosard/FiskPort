package com.fiskmods.heroes;

import com.fiskmods.heroes.client.hud.PowerHudRegistry;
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
import com.fiskmods.heroes.common.hero.Power;
import com.fiskmods.heroes.common.item.weapon.FiskTagWeaponRegistry;
import com.fiskmods.heroes.pack.HeroPackEngine;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.fiskmods.heroes.pack.JSHero;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Full-stack compatibility audit across ALL 12 external HeroPacks (7 existing + 5 from Downloads/nhp)
 * plus the built-in fiskheroes pack.
 */
public class AllTwelveHeroPacksAuditTest {
    private static Path findRunPacksDir() {
        Path[] candidates = {
                Path.of("run/fiskheroes"),
                Path.of("C:/Users/yigit/.gemini/antigravity/scratch/fiskheroes-1.21.1/run/fiskheroes")
        };
        for (Path p : candidates) {
            if (Files.isDirectory(p)) return p;
        }
        return candidates[1];
    }

    @AfterEach
    void resetIndex() {
        HeroPackResourceIndex.INSTANCE.rebuild(null);
        PowerHudRegistry.clearCache();
    }

    @Test
    void auditAllTwelveExternalHeroPacks() {
        Path packsDir = findRunPacksDir();
        Assumptions.assumeTrue(Files.isDirectory(packsDir), "run/fiskheroes not found");
        Assumptions.assumeTrue(Files.isRegularFile(packsDir.resolve("tgheroes-5-1-0.zip")), "nhp packs not staged");

        PowerHudRegistry.clearCache();
        HeroPackEngine.LoadReport report = HeroPackEngine.INSTANCE.reloadAll(packsDir);
        int fskCount = FskAnimationRegistry.INSTANCE.loadAll();
        int rendCount = HeroRendererRegistry.INSTANCE.loadAll();
        TrailRegistry.INSTANCE.loadAll();
        int trailCount = TrailRegistry.INSTANCE.size();
        int soundCount = HeroSoundRegistry.INSTANCE.loadAll();
        int tblCount = TabulaModelRegistry.INSTANCE.loadAll();
        int weaponCount = FiskTagWeaponRegistry.INSTANCE.loadAll();
        int weaponRendCount = FiskTagWeaponRendererRegistry.INSTANCE.loadAll();

        System.out.println("=== ALL 12 EXTERNAL HEROPACKS AUDIT ===");
        System.out.println("Packs: " + report.packCount()
                + ", Heroes: " + report.heroCount()
                + ", Iterations: " + report.iterationCount()
                + ", Powers: " + report.powerCount());
        System.out.println("FSK/anim.json: " + fskCount + " (errors: " + FskAnimationRegistry.INSTANCE.getErrors().size() + ")");
        System.out.println("Renderers: " + rendCount + " (errors: " + HeroRendererRegistry.INSTANCE.getErrors().size() + ")");
        System.out.println("Trails: " + trailCount + " (errors: " + TrailRegistry.INSTANCE.getErrors().size() + ")");
        System.out.println("Sounds: " + soundCount + " (errors: " + HeroSoundRegistry.INSTANCE.getErrors().size() + ")");
        System.out.println("Tabula .tbl: " + tblCount + " (errors: " + TabulaModelRegistry.INSTANCE.getErrors().size() + ")");
        System.out.println("FiskTag weapons: " + weaponCount + ", 3D renderers: " + weaponRendCount
                + " (errors: " + FiskTagWeaponRendererRegistry.INSTANCE.getErrors().size() + ")");

        printList("HeroPackEngine", report.errors());
        printList("FskAnimationRegistry", FskAnimationRegistry.INSTANCE.getErrors());
        printList("HeroRendererRegistry", HeroRendererRegistry.INSTANCE.getErrors());
        printList("TrailRegistry", TrailRegistry.INSTANCE.getErrors());
        printList("HeroSoundRegistry", HeroSoundRegistry.INSTANCE.getErrors());
        printList("TabulaModelRegistry", TabulaModelRegistry.INSTANCE.getErrors());
        printList("FiskTagWeaponRendererRegistry", FiskTagWeaponRendererRegistry.INSTANCE.getErrors());

        // Check zero-cube Tabula models
        List<String> emptyTbls = new ArrayList<>();
        for (HeroPackResourceIndex.IndexedResource res : HeroPackResourceIndex.INSTANCE.list("models/", ".tbl")) {
            String rel = res.relPath().substring("models/".length(), res.relPath().length() - 4);
            String key = res.domain() + ":" + rel;
            TabulaModel m = TabulaModelRegistry.INSTANCE.get(key);
            if (m == null || m.getCubeCount() == 0) {
                emptyTbls.add(key + (m == null ? " (null)" : " (0 cubes, v" + m.projVersion + ")"));
            }
        }
        printList("Empty/Null Tabula Models", emptyTbls);

        // Check FiskTag 3D weapons coverage
        List<String> weaponGaps = new ArrayList<>();
        int weaponsWith3D = 0;
        for (FiskTagWeaponRegistry.WeaponDef wd : FiskTagWeaponRegistry.INSTANCE.getAll()) {
            FiskTagWeaponRendererSpec wSpec = FiskTagWeaponRendererRegistry.INSTANCE.get(wd.id());
            if (wSpec == null) {
                weaponGaps.add(wd.id() + " (no renderer spec)");
                continue;
            }
            FiskTagWeaponRendererSpec.WeaponModelResource mRes = wSpec.getModelFor3D();
            TabulaModel tbl = mRes != null ? wSpec.resolveTabulaModel(mRes) : null;
            ResourceLocation tex = mRes != null ? wSpec.resolveWeaponTexture(null, mRes.texture.baseKey) : null;
            if (tbl != null && tbl.getCubeCount() > 0 && tex != null) {
                weaponsWith3D++;
            } else {
                weaponGaps.add(wd.id() + " (model=" + (mRes == null ? "null" : mRes.key)
                        + ", tbl=" + (tbl == null ? "null" : tbl.getCubeCount() + " cubes")
                        + ", tex=" + tex + ")");
            }
        }
        System.out.println("FiskTag 3D weapon coverage: " + weaponsWith3D + " / " + weaponCount);
        printList("FiskTag Weapon 3D Gaps", weaponGaps);

        // Check Power HUD parsing across all loaded powers
        int hudEntriesTotal = 0;
        for (HeroPackResourceIndex.IndexedResource res : HeroPackResourceIndex.INSTANCE.list("data/powers/", ".json")) {
            String rel = res.relPath().substring("data/powers/".length(), res.relPath().length() - 5);
            hudEntriesTotal += PowerHudRegistry.getForPower(res.domain() + ":" + rel).size();
        }
        System.out.println("Total Power HUD entries parsed: " + hudEntriesTotal);

        // Check JS hero condition & renderer runtime exceptions across ALL heroes
        List<String> jsErrors = new ArrayList<>();
        JSHero.ERROR_LISTENER = (ctx, ex) -> jsErrors.add(ctx + " -> " + ex.getClass().getSimpleName() + ": " + ex.getMessage());
        int totalPieces = 0;
        int resolvedIcons = 0;
        try {
            for (Hero h : HeroRegistry.INSTANCE.getAllHeroes()) {
                for (String k : h.getKeyBindings().keySet()) {
                    h.isKeyBindActive(null, k);
                }
                h.getModifierEntries().forEach(m -> h.isModifierEnabled(null, m));
                h.hasProperty(null, Hero.Property.MASK_TOGGLE);
                h.getEffectiveTier(null);
                h.getAttributeProfile(null);

                HeroIteration iter = h.getDefault();
                HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
                if (!"fiskheroes".equals(h.getDomain())) {
                    for (int slot = 0; slot < 4; slot++) {
                        if (!h.hasPieceOfSet(slot)) continue;
                        totalPieces++;
                        ResourceLocation icon = HeroRendererSpec.resolveItemIcon(iter, spec, slot);
                        if (icon != null && icon.getPath().startsWith("textures/items/heroes/")) {
                            resolvedIcons++;
                        }
                    }
                }
            }
        } finally {
            JSHero.ERROR_LISTENER = null;
        }
        System.out.printf(java.util.Locale.ROOT, "12-pack item icon coverage: %d / %d (%.1f%%)%n",
                resolvedIcons, totalPieces, totalPieces > 0 ? resolvedIcons * 100.0 / totalPieces : 0.0);
        printList("JS Runtime Audit Exceptions", jsErrors);

        // Verify all 5 new nhp domains loaded & sound download repos parsed
        for (String domain : List.of("dhhp", "nameless", "tgheroes", "pwt", "tmf")) {
            long count = HeroRegistry.INSTANCE.getAllHeroes().stream()
                    .filter(h -> domain.equals(h.getDomain()))
                    .count();
            System.out.println("Domain '" + domain + "' hero count: " + count);
            assertTrue(count > 0, "Expected heroes loaded for domain: " + domain);
        }
        var soundRepos = com.fiskmods.heroes.client.pack.HeroPackSoundManager.parseSoundRepos(
                HeroPackResourceIndex.INSTANCE.getExternalPacks());
        System.out.println("Parsed external sound download repos: " + soundRepos.size());
        for (String domain : List.of("dhhp", "nameless", "tgheroes", "pwt", "tmf")) {
            assertTrue(soundRepos.stream().anyMatch(r -> domain.equals(r.domain())),
                    "Expected HeroPackSoundManager sound repo parsed for domain: " + domain);
        }

        assertEquals(13, report.packCount(), "Expected built-in + 12 external packs");
        assertTrue(report.errors().isEmpty(), "HeroPackEngine errors: " + report.errors());
        assertTrue(FskAnimationRegistry.INSTANCE.getErrors().isEmpty(), "FSK errors: " + FskAnimationRegistry.INSTANCE.getErrors());
        assertTrue(HeroRendererRegistry.INSTANCE.getErrors().isEmpty(), "Renderer errors: " + HeroRendererRegistry.INSTANCE.getErrors());
        assertTrue(TrailRegistry.INSTANCE.getErrors().isEmpty(), "Trail errors: " + TrailRegistry.INSTANCE.getErrors());
        assertTrue(HeroSoundRegistry.INSTANCE.getErrors().isEmpty(), "Sound errors: " + HeroSoundRegistry.INSTANCE.getErrors());
        assertTrue(TabulaModelRegistry.INSTANCE.getErrors().isEmpty(), "Tabula errors: " + TabulaModelRegistry.INSTANCE.getErrors());
        assertTrue(FiskTagWeaponRendererRegistry.INSTANCE.getErrors().isEmpty(), "Weapon renderer errors: " + FiskTagWeaponRendererRegistry.INSTANCE.getErrors());
        assertTrue(emptyTbls.isEmpty(), "Empty Tabula models: " + emptyTbls);
        assertTrue(jsErrors.isEmpty(), "JS runtime exceptions: " + jsErrors.subList(0, Math.min(10, jsErrors.size())));
    }

    private static void printList(String title, List<String> items) {
        if (items.isEmpty()) return;
        System.out.println("--- " + title + " (" + items.size() + ") ---");
        for (int i = 0; i < Math.min(50, items.size()); i++) {
            System.out.println("  " + items.get(i));
        }
        if (items.size() > 50) {
            System.out.println("  ... and " + (items.size() - 50) + " more");
        }
    }
}
