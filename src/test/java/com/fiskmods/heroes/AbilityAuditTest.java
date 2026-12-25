package com.fiskmods.heroes;

import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.hero.Modifier;
import com.fiskmods.heroes.common.hero.ModifierEntry;
import com.fiskmods.heroes.common.hero.Power;
import com.fiskmods.heroes.common.hero.PowerRegistry;
import com.fiskmods.heroes.pack.HeroPackEngine;
import com.fiskmods.heroes.pack.JSHero;
import com.fiskmods.heroes.pack.accessor.JSDataManager;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.openjdk.nashorn.api.scripting.JSObject;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class AbilityAuditTest {
    private static Path resolveProjectRoot() {
        Path cur = Path.of("").toAbsolutePath();
        for (int i = 0; i < 6 && cur != null; i++) {
            if (Files.isDirectory(cur.resolve("src/main/resources/assets/fiskheroes"))) {
                return cur;
            }
            cur = cur.getParent();
        }
        return Path.of("").toAbsolutePath();
    }

    @Test
    void allKeyBindToModifierMappingsMatchHeroPackKeys() {
        assertEquals(Modifier.ENERGY_MANIPULATION, Hero.mapKeyBindToModifier("CHARGE_ENERGY"));
        assertEquals(Modifier.ENERGY_MANIPULATION, Hero.mapKeyBindToModifier("ENERGY_MANIPULATION"));
        assertEquals(Modifier.CRYO_CHARGE, Hero.mapKeyBindToModifier("CHARGE_ICE"));
        assertEquals(Modifier.SHAPE_SHIFTING, Hero.mapKeyBindToModifier("SHAPE_SHIFT"));
        assertEquals(Modifier.SHAPE_SHIFTING, Hero.mapKeyBindToModifier("SHAPE_SHIFT_RESET"));
        assertEquals(Modifier.TENTACLES, Hero.mapKeyBindToModifier("TENTACLES"));
        assertEquals(Modifier.TENTACLES, Hero.mapKeyBindToModifier("TENTACLE_JAB"));
        assertEquals(Modifier.TENTACLES, Hero.mapKeyBindToModifier("TENTACLE_GRAB"));
        assertEquals(Modifier.TENTACLES, Hero.mapKeyBindToModifier("TENTACLE_STRIKE"));
        assertEquals(Modifier.LIGHTNING_CAST, Hero.mapKeyBindToModifier("LIGHTNING_CAST"));
        assertEquals(Modifier.SPIKE_BURST, Hero.mapKeyBindToModifier("SHOOT_SPIKES"));
        assertEquals(Modifier.ARCHERY, Hero.mapKeyBindToModifier("QUIVER_CYCLE"));
        assertEquals(Modifier.ARCHERY, Hero.mapKeyBindToModifier("HORIZONTAL_BOW"));
        assertEquals(Modifier.WEB_SWINGING, Hero.mapKeyBindToModifier("WEB_SWINGING"));
    }

    @Test
    void jsEntityEqualityAndLegacySnbtParsing() {
        assertEquals(JSEntity.NULL, JSEntity.wrap(null));
        assertEquals(JSEntity.NULL.hashCode(), JSEntity.wrap(null).hashCode());

        // Legacy 1.7.10 indexed list SNBT format used in sind2.2.0.zip
        String legacyList = "[0:{Item:{id:4100s,Count:1b,tag:{HeroType:\"sind:mark42\"}}},1:{Item:{id:4101s,Count:1b}}]";
        JSDataManager.JSTagList parsedList = JSDataManager.INSTANCE.newTagList(legacyList);
        assertEquals(2, parsedList.tagCount(), "Legacy indexed SNBT list must parse both entries");
        assertEquals("sind:mark42", parsedList.getCompoundTag(0).getCompoundTag("Item").getCompoundTag("tag").getString("HeroType"));
        parsedList.removeTag(0);
        assertEquals(1, parsedList.tagCount(), "removeTag must reduce tagCount");

        String legacyCompound = "{Item:{id:4100s,Count:1b,tag:{HeroType:\"sind:tony\"}}}";
        JSDataManager.JSCompoundTag parsedTag = JSDataManager.INSTANCE.newCompoundTag(legacyCompound);
        assertEquals("sind:tony", parsedTag.getCompoundTag("Item").getCompoundTag("tag").getString("HeroType"));
    }

    @Test
    void jsTagListAndCompoundTagBackingMutationSyncs() {
        // Test rebinding a detached child JSCompoundTag when passed to setCompoundTag
        JSDataManager.JSCompoundTag root = JSDataManager.INSTANCE.newCompoundTag("{}");
        JSDataManager.JSCompoundTag child = JSDataManager.INSTANCE.newCompoundTag();
        root.setCompoundTag("display", child);
        child.setString("Name", "TestEDITH");
        assertEquals("TestEDITH", root.getCompoundTag("display").getString("Name"));

        // Test backing JSTagList removeTag/appendTag updates parent CompoundTag
        JSDataManager.JSCompoundTag withList = JSDataManager.INSTANCE.newCompoundTag("{Equipment:[{Index:0b},{Index:1b}]}");
        JSDataManager.JSTagList eq = withList.getTagList("Equipment");
        assertEquals(2, eq.tagCount());
        eq.removeTag(0);
        assertEquals(1, withList.getTagList("Equipment").tagCount());
        eq.appendTag(JSDataManager.INSTANCE.newCompoundTag("{Index:2b}"));
        assertEquals(2, withList.getTagList("Equipment").tagCount());
        assertEquals((byte) 2, withList.getTagList("Equipment").getCompoundTag(1).getByte("Index"));
    }

    @Test
    void auditAllHeroPacksModifiersCooldownExpressionsAndGauntlet() {
        Path root = resolveProjectRoot();
        Path externalPacks = root.resolve("run/fiskheroes");
        List<String> jsErrors = new ArrayList<>();
        JSHero.ERROR_LISTENER = (ctx, ex) -> jsErrors.add(ctx + ": " + ex.getMessage());
        try {
            HeroPackEngine.INSTANCE.reloadAll(Files.isDirectory(externalPacks) ? externalPacks : null);

            Collection<Power> powers = PowerRegistry.INSTANCE.getAll();
            Collection<Hero> heroes = HeroRegistry.INSTANCE.getAllHeroes();
            assertTrue(powers.size() > 50, "Expected built-in + external powers to load, got " + powers.size());
            assertTrue(heroes.size() > 30, "Expected built-in + external heroes to load, got " + heroes.size());

            int cooldownExprCount = 0;
            int unknownModifierCount = 0;
            List<String> failedCooldowns = new ArrayList<>();

            for (Power power : powers) {
                for (ModifierEntry entry : power.entries()) {
                    if (entry.modifier == null) {
                        unknownModifierCount++;
                    }
                    if (entry.modifier == Modifier.COOLDOWN) {
                        JsonObject c = entry.getObject("cooldown");
                        if (c != null && c.has("toggleData")) {
                            String raw = c.get("toggleData").getAsString();
                            if (!ModifierEntry.isCooldownToggleDataVar(raw)) {
                                cooldownExprCount++;
                                JSObject compiled = ModifierEntry.compileCooldownExpression(raw);
                                if (compiled == null) {
                                    failedCooldowns.add(power.getName() + ": " + raw);
                                }
                            }
                        }
                    }
                }
            }

            assertEquals(0, unknownModifierCount, "All power modifiers must resolve");
            assertTrue(failedCooldowns.isEmpty(), "Failed cooldown JS expressions: " + failedCooldowns);
            System.out.println("AbilityAuditTest: loaded " + heroes.size() + " heroes, "
                    + powers.size() + " powers, compiled " + cooldownExprCount + " cooldown JS expressions with 0 errors.");

            // If InfinityStones external pack is present, verify both gauntlets declare all 6 stone weapon slots
            Hero ig = HeroRegistry.INSTANCE.getHero("infinitystones:infinity_gauntlet");
            if (ig != null) {
                assertEquals(6, ig.getWeaponEntries().size(), "Infinity Gauntlet must expose all 6 stone equipment slots");
                assertTrue(ig.getKeyBindings().containsKey("keybind_space") || ig.getKeyBindings().containsKey("SHIELD"));
            }
            Hero ng = HeroRegistry.INSTANCE.getHero("infinitystones:nano_gauntlet");
            if (ng != null) {
                assertEquals(6, ng.getWeaponEntries().size(), "Nano Gauntlet must expose all 6 stone equipment slots");
            }
        } finally {
            JSHero.ERROR_LISTENER = null;
        }
        assertTrue(jsErrors.isEmpty(), "JS errors during audit: " + jsErrors);
    }
}
