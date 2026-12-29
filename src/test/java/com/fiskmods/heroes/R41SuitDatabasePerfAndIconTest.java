package com.fiskmods.heroes;

import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.fabricator.FabricatorNode;
import com.fiskmods.heroes.common.fabricator.FabricatorPlayerData;
import com.fiskmods.heroes.common.fabricator.FabricatorPriceType;
import com.fiskmods.heroes.common.fabricator.FabricatorRegistry;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.pack.HeroPackEngine;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class R41SuitDatabasePerfAndIconTest {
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
    static void loadAll() {
        HeroPackEngine.INSTANCE.reloadAll(findExternalPacksDir());
    }

    @Test
    void testCanUnlockCachedPricesMatchesExpected() {
        Map<FabricatorPriceType, Integer> prices = new EnumMap<>(FabricatorPriceType.class);
        prices.put(FabricatorPriceType.IRID_GOLD, 3);
        prices.put(FabricatorPriceType.XP_LEVELS, 10);

        FabricatorNode node = new FabricatorNode(
                "fiskheroes:__test_r41_node__",
                null,
                "Test Node",
                null,
                null,
                false,
                false,
                false,
                Collections.emptySet(),
                prices,
                Collections.emptyList()
        );
        FabricatorPlayerData data = new FabricatorPlayerData();
        int[] zeroPrices = {0, 0, 0};
        int[] richPrices = {10, 10, 30};

        assertFalse(data.canUnlock(null, node, zeroPrices), "Should respect precomputed zero prices");
        assertTrue(data.canUnlock(null, node), "Null player bypasses price checks in existing contract");
        assertTrue(data.canUnlock(null, node, richPrices), "Rich prices should allow unlock");

        int[] snap = FabricatorPlayerData.snapshotPlayerPrices(null);
        assertEquals(FabricatorPriceType.values().length, snap.length);
        assertEquals(Integer.MAX_VALUE, snap[0]);
        assertTrue(data.canUnlock(null, node, snap), "Snapshot for null player should allow unlock");
    }

    @Test
    void testDatabaseNodeHasNoDarkSquareOverlayAndUsesBatchedHexGeometry() throws Exception {
        Path nodeFile = Path.of("src/main/java/com/fiskmods/heroes/client/screen/nodes/DatabaseNode.java");
        if (!Files.exists(nodeFile)) {
            nodeFile = Path.of("C:/Users/yigit/.gemini/antigravity/scratch/fiskheroes-1.21.1/src/main/java/com/fiskmods/heroes/client/screen/nodes/DatabaseNode.java");
        }
        String src = Files.readString(nodeFile);
        assertFalse(src.contains("0x55000000"), "Dark square fill overlay (0x55000000) must be removed");
        assertFalse(src.contains("gui.fill(-8, -8, 8, 8"), "Locked icon must not draw a solid square over the hexagon");
        assertTrue(src.contains("appendHexGeometry"), "DatabaseNode must emit batched hex geometry");
        assertTrue(src.contains("isVisible("), "DatabaseNode must frustum-cull offscreen nodes");
    }

    @Test
    void testAllBuiltInSuitNodesResolveDirectItemIcons() {
        int checked = 0;
        int resolved = 0;
        for (FabricatorNode node : FabricatorRegistry.INSTANCE.getAllNodes()) {
            Hero suit = node.getSuit();
            if (suit == null || !suit.getDomain().equals("fiskheroes")) continue;
            int slot = suit.getCorePieceOfSet();
            if (slot < 0 || slot > 3) continue;
            checked++;
            HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(suit.getDefault());
            ResourceLocation icon = HeroRendererSpec.resolveItemIcon(suit.getDefault(), spec, slot);
            if (icon != null) resolved++;
        }
        assertTrue(checked > 50, "Expected >50 built-in suit nodes, checked=" + checked);
        assertTrue(resolved > 50, "Expected >50 built-in suit nodes to resolve direct icon PNGs, resolved=" + resolved + "/" + checked);
    }
}
