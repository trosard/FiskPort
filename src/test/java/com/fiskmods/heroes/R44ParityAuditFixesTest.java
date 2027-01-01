package com.fiskmods.heroes;

import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.fabricator.FabricatorRecipe;
import com.fiskmods.heroes.common.hero.HeroSpellEquipment;
import com.fiskmods.heroes.common.item.weapon.FiskTagWeaponRegistry;
import com.fiskmods.heroes.common.network.SaveSuitDrivePayload;
import com.fiskmods.heroes.pack.HeroPackEngine;
import com.fiskmods.heroes.pack.accessor.JSDataManager;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class R44ParityAuditFixesTest {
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
    static void initPacks() {
        HeroPackEngine.INSTANCE.reloadAll(findExternalPacksDir());
        FiskTagWeaponRegistry.INSTANCE.loadAll();
    }

    @Test
    void testVersionIsR44OrNewer() {
        assertTrue(FiskHeroes.VERSION.startsWith("2.4.0-r"), "Unexpected version: " + FiskHeroes.VERSION);
    }

    @Test
    void testSuitDatabaseLinesDoNotInterleaveTesselatorBuffers() throws IOException {
        Path treePath = Path.of("src/main/java/com/fiskmods/heroes/client/screen/nodes/DatabaseNodeTree.java");
        if (!Files.exists(treePath)) {
            treePath = Path.of("C:/Users/yigit/.gemini/antigravity/scratch/fiskheroes-1.21.1/src/main/java/com/fiskmods/heroes/client/screen/nodes/DatabaseNodeTree.java");
        }
        String src = Files.readString(treePath, StandardCharsets.UTF_8);
        int lineBegin = src.indexOf("BufferBuilder lineBuf = Tesselator.getInstance().begin(");
        int lineBuild = src.indexOf("lineBuf.build()", lineBegin);
        int triBegin = src.indexOf("BufferBuilder triBuf = Tesselator.getInstance().begin(");
        assertTrue(lineBegin > 0 && lineBuild > lineBegin && triBegin > lineBuild,
                "DatabaseNodeTree must finish lineBuf.build() before opening triBuf on shared Tesselator");
    }

    @Test
    void testHighSpeedFovCannotInvertCamera() {
        assertEquals(140.0, com.fiskmods.heroes.client.render.HeroWorldEffectsRenderer.clampSafeFov(220.0), 1e-6);
        assertEquals(140.0, com.fiskmods.heroes.client.render.HeroWorldEffectsRenderer.clampSafeFov(180.0), 1e-6);
        assertEquals(95.0, com.fiskmods.heroes.client.render.HeroWorldEffectsRenderer.clampSafeFov(95.0), 1e-6);
        assertEquals(5.0, com.fiskmods.heroes.client.render.HeroWorldEffectsRenderer.clampSafeFov(-30.0), 1e-6);
        assertEquals(70.0, com.fiskmods.heroes.client.render.HeroWorldEffectsRenderer.clampSafeFov(Double.NaN), 1e-6);

        assertEquals(1.35F, com.fiskmods.heroes.client.render.HeroWorldEffectsRenderer.clampFovModifier(4.5F), 1e-6F);
        assertEquals(1.15F, com.fiskmods.heroes.client.render.HeroWorldEffectsRenderer.clampFovModifier(1.15F), 1e-6F);
        assertEquals(1.0F, com.fiskmods.heroes.client.render.HeroWorldEffectsRenderer.clampFovModifier(Float.NaN), 1e-6F);
    }

    @Test
    void testAuthenticPowerHudSystemNoDuplicateHardcodedBars() throws IOException {
        com.fiskmods.heroes.client.hud.PowerHudRegistry.clearCache();

        // Built-in MK85 Nanites: 1 PROGRESS + 1 CIRCLE
        var mk85 = com.fiskmods.heroes.client.hud.PowerHudRegistry.getForPower("fiskheroes:mk85_nanites");
        assertEquals(2, mk85.size());
        assertEquals(com.fiskmods.heroes.client.hud.PowerHudRegistry.Type.PROGRESS, mk85.get(0).type);
        assertEquals("fiskheroes:textures/gui/bars/nanite_transformation.png", mk85.get(0).texture.toString());
        assertEquals(com.fiskmods.heroes.client.hud.PowerHudRegistry.Type.CIRCLE, mk85.get(1).type);

        // External HeroPack (sind:drone): CHARGE unibeam bar + PROGRESS bars, NO CIRCLE
        var sindDrone = com.fiskmods.heroes.client.hud.PowerHudRegistry.getForPower("sind:drone");
        assertFalse(sindDrone.isEmpty(), "sind:drone power HUD entries should load");
        assertEquals(com.fiskmods.heroes.client.hud.PowerHudRegistry.Type.CHARGE, sindDrone.get(0).type);
        assertEquals("sind:textures/gui/bars/unibeam.png", sindDrone.get(0).texture.toString());
        assertTrue(sindDrone.stream().noneMatch(e -> e.type == com.fiskmods.heroes.client.hud.PowerHudRegistry.Type.CIRCLE),
                "sind:drone declares CHARGE, not CIRCLE");

        // Exact 1.7.10 FskMath.animate fade curve
        assertEquals(0.0F, com.fiskmods.heroes.client.hud.PowerHudRegistry.animateFade(0.0F, 1.0F, 0.0F, 0.2F, 0.1F), 1e-5F);
        assertEquals(0.5F, com.fiskmods.heroes.client.hud.PowerHudRegistry.animateFade(0.1F, 1.0F, 0.0F, 0.2F, 0.1F), 1e-5F);
        assertEquals(1.0F, com.fiskmods.heroes.client.hud.PowerHudRegistry.animateFade(0.5F, 1.0F, 0.0F, 0.2F, 0.1F), 1e-5F);
        assertEquals(0.5F, com.fiskmods.heroes.client.hud.PowerHudRegistry.animateFade(0.95F, 1.0F, 0.0F, 0.2F, 0.1F), 1e-5F);
        assertEquals(0.0F, com.fiskmods.heroes.client.hud.PowerHudRegistry.animateFade(1.0F, 1.0F, 0.0F, 0.2F, 0.1F), 1e-5F);

        // Verify HeroHudOverlay removed duplicate hardcoded charge ring & generic ability progress bar
        Path overlayPath = Path.of("src/main/java/com/fiskmods/heroes/client/HeroHudOverlay.java");
        if (!Files.exists(overlayPath)) {
            overlayPath = Path.of("C:/Users/yigit/.gemini/antigravity/scratch/fiskheroes-1.21.1/src/main/java/com/fiskmods/heroes/client/HeroHudOverlay.java");
        }
        String src = Files.readString(overlayPath, StandardCharsets.UTF_8);
        assertFalse(src.contains("renderCrosshairChargeRing"), "Duplicate hardcoded charge ring must not exist");
        assertFalse(src.contains("renderAbilityProgressBar"), "Duplicate hardcoded ability progress bar must not exist");
    }

    @Test
    void testSpeedometerKmphConversionAndSideSeparatedVelocityMaps() throws IOException {
        assertEquals(72.0, com.fiskmods.heroes.client.HeroHudOverlay.blocksPerTickToKmph(1.0), 1e-6);
        assertEquals(360.0, com.fiskmods.heroes.client.HeroHudOverlay.blocksPerTickToKmph(5.0), 1e-6);
        assertEquals(0.0, com.fiskmods.heroes.client.HeroHudOverlay.blocksPerTickToKmph(-1.0), 1e-6);
        assertEquals(0.0, com.fiskmods.heroes.client.HeroHudOverlay.blocksPerTickToKmph(Double.NaN), 1e-6);

        Path enginePath = Path.of("src/main/java/com/fiskmods/heroes/common/event/HeroPowerEngine.java");
        if (!Files.exists(enginePath)) {
            enginePath = Path.of("C:/Users/yigit/.gemini/antigravity/scratch/fiskheroes-1.21.1/src/main/java/com/fiskmods/heroes/common/event/HeroPowerEngine.java");
        }
        String src = Files.readString(enginePath, StandardCharsets.UTF_8);
        assertTrue(src.contains("SERVER_ACTUAL_VELOCITIES") && src.contains("CLIENT_ACTUAL_VELOCITIES"),
                "HeroPowerEngine must separate client and server velocity maps to avoid singleplayer thread clobbering");
    }

    @Test
    void testDedicatedServerSafetyNoClientReferences() throws IOException {
        Path root = Path.of("src/main/java/com/fiskmods/heroes");
        if (!Files.isDirectory(root)) {
            root = Path.of("C:/Users/yigit/.gemini/antigravity/scratch/fiskheroes-1.21.1/src/main/java/com/fiskmods/heroes");
        }
        List<String> files = List.of(
                "common/network/SyncHeroDataPayload.java",
                "common/network/PlayHeroSoundPayload.java",
                "common/network/PlayHeroAnimationPayload.java",
                "common/animation/FskAnimationRegistry.java"
        );
        for (String rel : files) {
            Path p = root.resolve(rel);
            assertTrue(Files.exists(p), "Missing file: " + p);
            String src = Files.readString(p, StandardCharsets.UTF_8);
            assertFalse(src.contains("net.minecraft.client."), rel + " must not reference net.minecraft.client.*");
            assertFalse(src.contains("com.fiskmods.heroes.client."), rel + " must not reference com.fiskmods.heroes.client.*");
            assertFalse(src.contains("Minecraft.getInstance"), rel + " must not call Minecraft.getInstance");
        }
    }

    @Test
    void testJSHeroMeleeDamageProfileReturnsNullWhenCallbackReturnsNull() throws IOException {
        Path p = Path.of("src/main/java/com/fiskmods/heroes/pack/JSHero.java");
        if (!Files.exists(p)) {
            p = Path.of("C:/Users/yigit/.gemini/antigravity/scratch/fiskheroes-1.21.1/src/main/java/com/fiskmods/heroes/pack/JSHero.java");
        }
        String src = Files.readString(p, StandardCharsets.UTF_8);
        assertTrue(src.contains("return (res instanceof String key) ? damageProfiles.get(key) : null;"),
                "JSHero.getMeleeDamageProfile must return null when callback does not return a String key");
        assertTrue(src.contains("if (entity == null) return null;"),
                "JSHero.getMeleeDamageProfile must return null when entity is null and damageProfileFn is present");
    }

    @Test
    void testFabricatorLegacyItemIdMapping() {
        assertEquals("minecraft:lapis_lazuli", FabricatorRecipe.mapLegacyItemId("minecraft:dye@4"));
        assertEquals("minecraft:bone_meal", FabricatorRecipe.mapLegacyItemId("dye@15"));
        assertEquals("minecraft:red_wool", FabricatorRecipe.mapLegacyItemId("wool@14"));
        assertEquals("minecraft:charcoal", FabricatorRecipe.mapLegacyItemId("coal@1"));
    }

    @Test
    void testSuitUpgradeTierRecipesExistAndHaveValidVariant() throws IOException {
        Path dir = Path.of("src/main/resources/data/fiskheroes/recipe");
        if (!Files.isDirectory(dir)) {
            dir = Path.of("C:/Users/yigit/.gemini/antigravity/scratch/fiskheroes-1.21.1/src/main/resources/data/fiskheroes/recipe");
        }
        for (int tier = 1; tier <= 4; tier++) {
            Path f = dir.resolve("suit_upgrade_tier" + tier + ".json");
            assertTrue(Files.exists(f), "Missing recipe: " + f);
            JsonObject obj = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
            assertTrue(obj.has("result"), f.getFileName() + " missing result");
            JsonObject result = obj.getAsJsonObject("result");
            assertTrue(result.has("components"), f.getFileName() + " missing result.components");
            JsonObject comps = result.getAsJsonObject("components");
            assertEquals(tier, comps.get("fiskheroes:variant").getAsInt(),
                    f.getFileName() + " should output fiskheroes:variant=" + tier);
        }
    }

    @Test
    void testHeroEntityDataCooldownsRoundtripResetAndDirtyFlag() {
        HeroEntityData data = new HeroEntityData();
        data.setCooldown("spell_1", 45);
        data.setCooldown("gadget_2", 120);
        data.setStatusEffect("tutridium", 60);
        data.set("fiskheroes:velocity9_ticks", 200);

        CompoundTag saved = data.toTag();
        HeroEntityData loaded = new HeroEntityData();
        loaded.fromTag(saved);
        assertEquals(45, loaded.getCooldown("spell_1"));
        assertEquals(120, loaded.getCooldown("gadget_2"));

        loaded.resetOnDeathVars();
        assertEquals(0, loaded.getCooldown("spell_1"));
        assertEquals(0, loaded.getCooldown("gadget_2"));
        assertFalse(loaded.hasStatusEffect("tutridium"));

        data.clearDirty();
        assertFalse(data.isDirty());
        data.set("fiskheroes:test_compound", new JSDataManager.JSCompoundTag(new CompoundTag(), null, null));
        assertTrue(data.isDirty(), "Setting a JSCompoundTag must always mark HeroEntityData dirty");

        data.clearDirty();
        assertFalse(data.isDirty());
        data.set("fiskheroes:test_list", JSDataManager.JSTagList.fromListTag(new net.minecraft.nbt.ListTag(), null));
        assertTrue(data.isDirty(), "Setting a JSTagList must always mark HeroEntityData dirty");
    }

    @Test
    void testFiskTagWeaponObjectAmmoAndDualMelee() {
        assertTrue(FiskTagWeaponRegistry.INSTANCE.size() > 0, "FiskTag weapons should load");
        boolean foundDualMelee = false;
        boolean foundCustomAmmo = false;
        for (FiskTagWeaponRegistry.WeaponDef def : FiskTagWeaponRegistry.INSTANCE.getAll()) {
            if ("DUAL".equalsIgnoreCase(def.holdingPose()) && !def.hasProjectiles()) {
                foundDualMelee = true;
            }
            if (def.hasProjectiles() && (def.maxAmmo() != 12 || def.reloadTicks() != 24)) {
                foundCustomAmmo = true;
            }
        }
        assertTrue(foundDualMelee || FiskTagWeaponRegistry.INSTANCE.getAll().stream()
                .noneMatch(d -> "DUAL".equalsIgnoreCase(d.holdingPose()) && d.id().contains("blade")),
                "DUAL melee weapons must report hasProjectiles == false");
        assertTrue(foundCustomAmmo, "At least one FiskTag weapon should parse non-default ammo/reloadTime");
    }

    @Test
    void testEquipmentEntryPreservesDamageProfileAndDissolveTime() {
        DamageProfile dp = new DamageProfile(9.5F);
        HeroSpellEquipment.EquipmentEntry entry =
                new HeroSpellEquipment.EquipmentEntry(HeroSpellEquipment.EquipmentType.IMPACT_WEB, 4, 80, dp, 240);
        assertSame(dp, entry.damageProfile());
        assertEquals(240, entry.dissolveTime());

        HeroSpellEquipment.EquipmentEntry compat =
                new HeroSpellEquipment.EquipmentEntry(HeroSpellEquipment.EquipmentType.BATARANG, 2, 40);
        assertNull(compat.damageProfile());
        assertEquals(100, compat.dissolveTime());
    }

    @Test
    void testSaveSuitDrivePayloadClampsNegativeCount() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(-5);
        buf.writeBoolean(true);
        SaveSuitDrivePayload decoded = SaveSuitDrivePayload.STREAM_CODEC.decode(buf);
        assertNotNull(decoded);
        assertTrue(decoded.suitIds().isEmpty(), "Negative VarInt count must clamp to 0");
        assertTrue(decoded.mainHand());
    }

    @Test
    void testMoonEarthTeleportDirectionAlignment() {
        // Earth in MoonEffects sky sits at yaw=0 deg (South), pitch=-20 deg
        assertTrue(com.fiskmods.heroes.common.event.HeroPowerEngine.isLookingAtEarthFromMoon(0.0F, -20.0F));
        assertTrue(com.fiskmods.heroes.common.event.HeroPowerEngine.isLookingAtEarthFromMoon(360.0F, -20.0F));
        assertTrue(com.fiskmods.heroes.common.event.HeroPowerEngine.isLookingAtEarthFromMoon(-8.0F, -25.0F));
        // Looking straight up (where midnight Moon would be) must NOT trigger return to Earth
        assertFalse(com.fiskmods.heroes.common.event.HeroPowerEngine.isLookingAtEarthFromMoon(0.0F, -85.0F));
        // Looking opposite direction (North) must NOT trigger return to Earth
        assertFalse(com.fiskmods.heroes.common.event.HeroPowerEngine.isLookingAtEarthFromMoon(180.0F, -20.0F));

        // Earth direction vector must align with yaw=0, pitch=-20
        net.minecraft.world.phys.Vec3 earthDir = com.fiskmods.heroes.common.event.HeroPowerEngine.getMoonSkyEarthDirection();
        assertEquals(0.0, earthDir.x, 1e-6);
        assertEquals(Math.sin(Math.toRadians(20.0)), earthDir.y, 1e-6);
        assertEquals(Math.cos(Math.toRadians(20.0)), earthDir.z, 1e-6);

        // Overworld Moon at midnight (timeOfDay=0.5) is directly overhead (0, 1, 0)
        assertTrue(com.fiskmods.heroes.common.event.HeroPowerEngine.isLookingAtMoonInOverworld(
                new net.minecraft.world.phys.Vec3(0.0, 1.0, 0.0), 0.5F));
        // Overworld Moon at noon (timeOfDay=0.0) is below the horizon
        assertFalse(com.fiskmods.heroes.common.event.HeroPowerEngine.isLookingAtMoonInOverworld(
                new net.minecraft.world.phys.Vec3(0.0, 1.0, 0.0), 0.0F));
        // Early evening (timeOfDay=0.30): Moon is in the East (+X), not overhead
        net.minecraft.world.phys.Vec3 eveningMoon = com.fiskmods.heroes.common.event.HeroPowerEngine.getOverworldMoonDirection(0.30F);
        assertTrue(com.fiskmods.heroes.common.event.HeroPowerEngine.isLookingAtMoonInOverworld(eveningMoon, 0.30F));
        assertFalse(com.fiskmods.heroes.common.event.HeroPowerEngine.isLookingAtMoonInOverworld(
                new net.minecraft.world.phys.Vec3(0.0, 1.0, 0.0), 0.30F));
    }

    @Test
    void testResolveOpacityRespectsConditionFuncForHulkbuster() throws IOException {
        Path specPath = Path.of("src/main/java/com/fiskmods/heroes/client/render/hero/HeroRendererSpec.java");
        if (!Files.exists(specPath)) {
            specPath = Path.of("C:/Users/yigit/.gemini/antigravity/scratch/fiskheroes-1.21.1/src/main/java/com/fiskmods/heroes/client/render/hero/HeroRendererSpec.java");
        }
        String src = Files.readString(specPath, StandardCharsets.UTF_8);
        int idx = src.indexOf("public float resolveOpacity(LivingEntity entity, String renderLayer, float fallback)");
        assertTrue(idx > 0);
        String body = src.substring(idx, Math.min(src.length(), idx + 1200));
        assertTrue(body.contains("prop.conditionFunc"),
                "HeroRendererSpec.resolveOpacity must evaluate prop.conditionFunc so inactive opacity props (e.g. Hulkbuster human form) do not hide the player");
    }

    @Test
    void testCapsShieldThirdPersonBlockingWired() throws IOException {
        Path rendererPath = Path.of("src/main/java/com/fiskmods/heroes/client/render/tile/CapsShieldItemRenderer.java");
        if (!Files.exists(rendererPath)) {
            rendererPath = Path.of("C:/Users/yigit/.gemini/antigravity/scratch/fiskheroes-1.21.1/src/main/java/com/fiskmods/heroes/client/render/tile/CapsShieldItemRenderer.java");
        }
        String src = Files.readString(rendererPath, StandardCharsets.UTF_8);
        assertFalse(src.contains("Player player = isFirstPerson ? mc.player : null;"),
                "CapsShieldItemRenderer must resolve third-person holder instead of nulling player outside first person");
        assertTrue(src.contains("CURRENT_HOLDER.get()"),
                "CapsShieldItemRenderer must read CURRENT_HOLDER for third-person blocking and livery");

        Path mixinPath = Path.of("src/main/java/com/fiskmods/heroes/mixin/client/ItemInHandLayerMixin.java");
        if (!Files.exists(mixinPath)) {
            mixinPath = Path.of("C:/Users/yigit/.gemini/antigravity/scratch/fiskheroes-1.21.1/src/main/java/com/fiskmods/heroes/mixin/client/ItemInHandLayerMixin.java");
        }
        assertTrue(Files.exists(mixinPath), "ItemInHandLayerMixin must exist to bind CURRENT_HOLDER in third person");
    }

    @Test
    void testTentacleIdListRoundTripsAsIntegers() {
        JSDataManager.JSTagList orig = new JSDataManager.JSTagList();
        orig.appendTag(101);
        orig.appendTag(202);
        orig.appendTag(303);
        orig.appendTag(404);

        HeroEntityData data = new HeroEntityData();
        data.set("fiskheroes:tentacles", orig);
        CompoundTag saved = data.toTag();

        HeroEntityData restored = new HeroEntityData();
        restored.fromTag(saved);
        Object raw = restored.getRaw("fiskheroes:tentacles");
        assertInstanceOf(JSDataManager.JSTagList.class, raw);
        JSDataManager.JSTagList list = (JSDataManager.JSTagList) raw;
        assertEquals(4, list.size());
        assertInstanceOf(Integer.class, list.get(0), "Tentacle entity IDs must round-trip as Integer, not String");
        assertEquals(101, ((Number) list.get(0)).intValue());
        assertEquals(404, ((Number) list.get(3)).intValue());
    }

    @Test
    void testBulletSpriteAnimFrameSlicing() {
        int[] pingPong = {0, 1, 2, 3, 2, 1};
        var anim = new com.fiskmods.heroes.client.render.tile.BulletItemRenderer.SpriteAnimInfo(16, 2, pingPong);
        float[] t0 = anim.computeVRange(0L);
        assertEquals(0.0F, t0[0], 1e-6F);
        assertEquals(1.0F / 16.0F, t0[1], 1e-6F);

        float[] t6 = anim.computeVRange(6L); // step=3 -> frame 3
        assertEquals(3.0F / 16.0F, t6[0], 1e-6F);
        assertEquals(4.0F / 16.0F, t6[1], 1e-6F);

        float[] t8 = anim.computeVRange(8L); // step=4 -> frame 2
        assertEquals(2.0F / 16.0F, t8[0], 1e-6F);
        assertEquals(3.0F / 16.0F, t8[1], 1e-6F);

        float[] staticRange = com.fiskmods.heroes.client.render.tile.BulletItemRenderer.SpriteAnimInfo.STATIC.computeVRange(100L);
        assertEquals(0.0F, staticRange[0], 1e-6F);
        assertEquals(1.0F, staticRange[1], 1e-6F);
    }

    @Test
    void testR50ModelsBrandingHudAndCreativeScroll() throws IOException {
        Path root = Path.of("src/main/resources");
        if (!Files.exists(root)) {
            root = Path.of("C:/Users/yigit/.gemini/antigravity/scratch/fiskheroes-1.21.1/src/main/resources");
        }
        Path projRoot = root.getParent().getParent().getParent();

        // Supercharged Eternium block model inherits block/block for proper 3D isometric inventory icon
        String scEternium = Files.readString(root.resolve("assets/fiskheroes/models/block/supercharged_eternium.json"), StandardCharsets.UTF_8);
        assertTrue(scEternium.contains("\"parent\": \"minecraft:block/block\""), "supercharged_eternium block model must inherit minecraft:block/block");

        // Pizza & Boxed Pizza item models render crisp 2D generated icons
        String pizzaItem = Files.readString(root.resolve("assets/fiskheroes/models/item/pizza.json"), StandardCharsets.UTF_8);
        String boxedPizzaItem = Files.readString(root.resolve("assets/fiskheroes/models/item/boxed_pizza.json"), StandardCharsets.UTF_8);
        assertTrue(pizzaItem.contains("minecraft:item/generated") && pizzaItem.contains("fiskheroes:block/pizza"));
        assertTrue(boxedPizzaItem.contains("minecraft:item/generated") && boxedPizzaItem.contains("fiskheroes:block/boxed_pizza"));

        // Original Fisk's Superheroes branding & banner logo restored
        assertEquals("Fisk's Superheroes", FiskHeroes.NAME);
        assertTrue(Files.exists(root.resolve("fiskheroes-banner.png")));
        assertFalse(Files.exists(root.resolve("fiskport-big.png")));
        String modsToml = Files.readString(projRoot.resolve("src/main/templates/META-INF/neoforge.mods.toml"), StandardCharsets.UTF_8);
        assertTrue(modsToml.contains("logoFile=\"fiskheroes-banner.png\""));

        // Creative Inventory Filter-by-pack scroll wheel hook
        String creativeMixin = Files.readString(projRoot.resolve("src/main/java/com/fiskmods/heroes/mixin/client/CreativeModeInventoryScreenMixin.java"), StandardCharsets.UTF_8);
        assertTrue(creativeMixin.contains("method = \"mouseScrolled\""));

        // HUD keybinds uniform crisp white (no yellow weapon line)
        String hudSrc = Files.readString(projRoot.resolve("src/main/java/com/fiskmods/heroes/client/HeroHudOverlay.java"), StandardCharsets.UTF_8);
        assertFalse(hudSrc.contains("0xFFFFE599"), "HUD weapon keybind hint must be crisp white, not yellow");
    }
}
