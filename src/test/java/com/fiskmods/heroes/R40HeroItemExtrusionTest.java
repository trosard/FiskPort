package com.fiskmods.heroes;

import com.fiskmods.heroes.client.render.tile.HeroArmorItemRenderer;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class R40HeroItemExtrusionTest {

    @Test
    void testHeroDynamicIconHasVanillaDisplayTransforms() throws Exception {
        try (InputStream is = getClass().getClassLoader()
                .getResourceAsStream("assets/fiskheroes/models/item/hero_dynamic_icon.json")) {
            assertNotNull(is, "hero_dynamic_icon.json must exist on classpath");
            String json = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            assertEquals("builtin/entity", root.get("parent").getAsString());
            assertTrue(root.has("display"), "display transforms missing from hero_dynamic_icon.json");

            JsonObject display = root.getAsJsonObject("display");
            assertScale(display, "ground", 0.5F);
            assertScale(display, "head", 1.0F);
            assertScale(display, "thirdperson_righthand", 0.55F);
            assertScale(display, "firstperson_righthand", 0.68F);
            assertScale(display, "fixed", 1.0F);
        }
    }

    private static void assertScale(JsonObject display, String key, float expected) {
        assertTrue(display.has(key), "Missing display context: " + key);
        JsonArray scale = display.getAsJsonObject(key).getAsJsonArray("scale");
        assertEquals(3, scale.size());
        for (int i = 0; i < 3; i++) {
            assertEquals(expected, scale.get(i).getAsFloat(), 1e-4F, key + " scale[" + i + "]");
        }
    }

    @Test
    void testSinglePixelProducesFourSideEdgeQuadsWithVanillaThickness() {
        List<HeroArmorItemRenderer.EdgeQuad> quads = HeroArmorItemRenderer.buildEdgeQuads(1, 1, 0, 1, new boolean[]{true});
        assertEquals(4, quads.size(), "Single opaque pixel must emit TOP, BOTTOM, LEFT, RIGHT edge quads");

        boolean hasTop = false, hasBot = false, hasLeft = false, hasRight = false;
        for (HeroArmorItemRenderer.EdgeQuad q : quads) {
            float minZ = Math.min(Math.min(q.z0(), q.z1()), Math.min(q.z2(), q.z3()));
            float maxZ = Math.max(Math.max(q.z0(), q.z1()), Math.max(q.z2(), q.z3()));
            assertEquals(HeroArmorItemRenderer.Z_BACK, minZ, 1e-5F);
            assertEquals(HeroArmorItemRenderer.Z_FRONT, maxZ, 1e-5F);

            if (q.ny() > 0.5F) hasTop = true;
            if (q.ny() < -0.5F) hasBot = true;
            if (q.nx() < -0.5F) hasLeft = true;
            if (q.nx() > 0.5F) hasRight = true;
        }
        assertTrue(hasTop && hasBot && hasLeft && hasRight, "Missing one or more cardinal edge normals");
    }

    @Test
    void testContiguousBlockMergesRunsAndAnimatedFrameUv() {
        // 4x4 active frame inside a 4x16 spritesheet (frameY = 8)
        boolean[] opaque = new boolean[16];
        // solid 2x2 block at (1,1)..(2,2)
        opaque[1 * 4 + 1] = true;
        opaque[1 * 4 + 2] = true;
        opaque[2 * 4 + 1] = true;
        opaque[2 * 4 + 2] = true;

        List<HeroArmorItemRenderer.EdgeQuad> quads = HeroArmorItemRenderer.buildEdgeQuads(4, 4, 8, 16, opaque);
        assertEquals(4, quads.size(), "2x2 opaque block should merge into exactly 4 edge quads");
        for (HeroArmorItemRenderer.EdgeQuad q : quads) {
            float minV = Math.min(Math.min(q.v0(), q.v1()), Math.min(q.v2(), q.v3()));
            float maxV = Math.max(Math.max(q.v0(), q.v1()), Math.max(q.v2(), q.v3()));
            assertTrue(minV >= 8.0F / 16.0F - 1e-5F && maxV <= 12.0F / 16.0F + 1e-5F,
                    "Edge UV V must lie strictly within active frame [0.5, 0.75], got [" + minV + ", " + maxV + "]");
        }
    }
}
