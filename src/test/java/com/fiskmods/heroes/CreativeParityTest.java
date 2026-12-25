package com.fiskmods.heroes;

import com.fiskmods.heroes.common.item.BulletRegistry;
import com.fiskmods.heroes.common.item.ItemDisplayStand;
import com.fiskmods.heroes.common.item.TrickArrowType;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

public class CreativeParityTest {
    private static final Path RES = resolveResourcesDir();

    private static Path resolveResourcesDir() {
        Path cur = Path.of("").toAbsolutePath();
        for (int i = 0; i < 6 && cur != null; i++) {
            Path cand = cur.resolve("src/main/resources/assets/fiskheroes");
            if (Files.isDirectory(cand)) return cand;
            cur = cur.getParent();
        }
        return Path.of("src/main/resources/assets/fiskheroes");
    }

    @Test
    void noBrokenPlaceholderModelsRemain() throws IOException {
        String[] noTutridium = {
                "exclusivity_token.json", "sword_blade.json", "tachyon_device.json",
                "tachyon_prototype.json", "velocity_nine.json", "vibranium_disc.json"
        };
        for (String name : noTutridium) {
            String content = Files.readString(RES.resolve("models/item/" + name));
            assertFalse(content.contains("tutridium_gem"), name + " must not use tutridium_gem placeholder");
        }

        String[] noGunBase = {
                "desert_eagle.json", "beretta_93r.json", "rip_hunters_gun.json",
                "chronos_rifle.json", "cold_gun.json", "heat_gun.json", "grappling_gun.json"
        };
        for (String name : noGunBase) {
            String content = Files.readString(RES.resolve("models/item/" + name));
            assertFalse(content.contains("gun_base"), name + " must not use gun_base placeholder");
            assertFalse(content.contains("rifle_base"), name + " must not use rifle_base placeholder");
        }

        String scEternium = Files.readString(RES.resolve("models/block/supercharged_eternium.json"));
        assertFalse(scEternium.contains("tutridium_block"), "supercharged_eternium must not use tutridium_block placeholder");
        assertTrue(scEternium.contains("eternium_block"), "supercharged_eternium must use eternium_block core");
        assertTrue(scEternium.contains("nexus_bricks"), "supercharged_eternium must use nexus_bricks frame");
    }

    @Test
    void allTrickArrowModelsAndTexturesExist() {
        assertEquals(28, TrickArrowType.values().length);
        for (TrickArrowType type : TrickArrowType.values()) {
            assertTrue(Files.exists(RES.resolve("models/item/trick_arrow_" + type.key + ".json")),
                    "Missing model for trick arrow: " + type.key);
            assertTrue(Files.exists(RES.resolve("textures/" + type.texturePath() + ".png")),
                    "Missing texture for trick arrow: " + type.key);
        }
    }

    @Test
    void allBulletTexturesAndCombinationsValid() {
        assertEquals(7, BulletRegistry.Casing.values().length);
        assertEquals(15, BulletRegistry.Tip.values().length);
        assertEquals(7, BulletRegistry.Propellant.values().length);

        for (BulletRegistry.Casing c : BulletRegistry.Casing.values()) {
            assertTrue(Files.exists(RES.resolve("textures/item/bullets/bullet_casing_" + c.key + ".png")),
                    "Missing bullet casing texture: " + c.key);
        }
        for (BulletRegistry.Tip t : BulletRegistry.Tip.values()) {
            assertTrue(Files.exists(RES.resolve("textures/item/bullets/bullet_tip_" + t.key + ".png")),
                    "Missing bullet tip texture: " + t.key);
        }
        // Count pure combinations without touching Minecraft registries
        int count = 0;
        for (BulletRegistry.Tip t : BulletRegistry.Tip.values()) {
            for (BulletRegistry.Casing c : BulletRegistry.Casing.values()) {
                for (BulletRegistry.Propellant p : BulletRegistry.Propellant.values()) {
                    if (p.power <= c.tolerance) count++;
                }
            }
        }
        assertEquals(540, count);
    }

    @Test
    void allVariantItemModelsAndTexturesExist() {
        for (int i = 0; i < 5; i++) {
            assertTrue(Files.exists(RES.resolve("models/item/suit_upgrade_" + i + ".json")));
            assertTrue(Files.exists(RES.resolve("textures/item/suit_upgrade_" + i + ".png")));
        }
        String[] dyes = {"black","red","green","brown","blue","purple","cyan","silver","gray","pink","lime","yellow","light_blue","magenta","orange","white"};
        for (String d : dyes) {
            assertTrue(Files.exists(RES.resolve("models/item/suit_data_drive_" + d + ".json")));
            assertTrue(Files.exists(RES.resolve("textures/item/suit_data_drive_" + d + ".png")));
            assertTrue(Files.exists(RES.resolve("models/item/suit_data_drive_" + d + "_active.json")));
            assertTrue(Files.exists(RES.resolve("textures/item/suit_data_drive_" + d + "_active.png")));
        }
        for (String disc : new String[]{"normal", "red", "blue"}) {
            assertTrue(Files.exists(RES.resolve("models/item/vibranium_disc_" + disc + ".json")));
            assertTrue(Files.exists(RES.resolve("textures/item/vibranium_disc_" + disc + ".png")));
        }
        for (String blade : new String[]{"katana", "scimitar"}) {
            assertTrue(Files.exists(RES.resolve("models/item/sword_blade_" + blade + ".json")));
            assertTrue(Files.exists(RES.resolve("textures/item/sword_blade_" + blade + ".png")));
        }
        assertTrue(Files.exists(RES.resolve("models/item/quiver_auto.json")));
        assertTrue(Files.exists(RES.resolve("textures/item/quiver_auto.png")));
    }

    @Test
    void allDisplayStandMannequinTexturesExist() {
        Path ds = RES.resolve("textures/models/tiles/display_stand");
        assertTrue(Files.exists(ds.resolve("glass_display_mannequin.png")));
        assertTrue(Files.exists(ds.resolve("clay_display_mannequin.png")));
        for (String dye : ItemDisplayStand.DYE_TEXTURE_NAMES) {
            assertTrue(Files.exists(ds.resolve("display_mannequin_" + dye + ".png")), "Missing wool stand: " + dye);
            assertTrue(Files.exists(ds.resolve("clay_display_mannequin_" + dye + ".png")), "Missing clay stand: " + dye);
        }
        for (String wood : ItemDisplayStand.WOOD_NAMES) {
            assertTrue(Files.exists(ds.resolve("display_mannequin_" + wood + ".png")), "Missing wood stand: " + wood);
        }
    }
}
