package com.fiskmods.heroes;

import com.fiskmods.heroes.client.render.EnergyBoltRenderer;
import com.fiskmods.heroes.client.render.entity.BulletTracerRenderer;
import com.fiskmods.heroes.client.render.hero.BeamModelRenderer;
import com.fiskmods.heroes.client.render.hero.JSRendererProxies;
import com.fiskmods.heroes.pack.HeroPackEngine;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class R42LinesAndBeamRendererTest {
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
        BeamModelRenderer.clearCache();
        HeroPackEngine.INSTANCE.reloadAll(findExternalPacksDir());
    }

    @Test
    void testVersionIsR42() {
        assertTrue(FiskHeroes.VERSION.startsWith("2.4.0-r"), "Unexpected version: " + FiskHeroes.VERSION);
    }

    @Test
    void testUnconventionalAuraBeamParsing() {
        BeamModelRenderer.BeamModelDef def = BeamModelRenderer.load("unconventional:aura_beam");
        assertNotNull(def);
        assertFalse(def.aspects().isEmpty());
        BeamModelRenderer.AspectDef a = def.aspects().get(0);
        assertEquals(BeamModelRenderer.BeamType.LASER, a.type());
        assertEquals(0.8F, a.opacityStart(), 1e-4F);
        assertEquals(0.8F, a.opacityEnd(), 1e-4F);
        assertEquals(1.0F, a.scale(), 1e-4F);
        assertNull(a.core(), "aura_beam has core: null and must NOT synthesize a white core");
        assertNotNull(a.bloom());
        assertEquals(0.75F, a.bloom().strength(), 1e-4F);
        assertEquals(4.0, a.bloom().spread(), 1e-4);
        assertEquals(2.0, a.bloom().dropoff(), 1e-4);
        assertFalse(a.bloom().scaleToSize());
    }

    @Test
    void testDoctorDoomHandsBeamParsing() {
        BeamModelRenderer.BeamModelDef def = BeamModelRenderer.load("sabri:doctor_doom_comics_hands");
        assertNotNull(def);
        assertFalse(def.aspects().isEmpty());
        BeamModelRenderer.AspectDef a = def.aspects().get(0);
        assertEquals(BeamModelRenderer.BeamType.LIGHTNING, a.type());
        assertEquals(1.0F, a.opacityStart(), 1e-4F);
        assertEquals(0.75F, a.scale(), 1e-4F);
        assertEquals(7, a.amount());
        assertTrue(a.dynamicSegments());
        assertEquals(4, a.minSegments());
        assertEquals(1.5, a.segmentSpacing(), 1e-4);
        assertEquals(0.1, a.intensity(), 1e-4);
        assertEquals(2.0, a.changeRate(), 1e-4);
        assertNotNull(a.bounds());
        assertEquals(0.35F, a.bounds()[0], 1e-4F);
        assertEquals(0.35F, a.bounds()[1], 1e-4F);
        assertNull(a.core(), "doctor_doom_comics_hands has core: null and must NOT synthesize a white core");
        assertNotNull(a.bloom());
        assertEquals(5.0, a.bloom().spread(), 1e-4);
    }

    @Test
    void testDoctorDoomF4ChargeCoreParsing() {
        BeamModelRenderer.BeamModelDef def = BeamModelRenderer.load("sabri:doctor_doom_f4_charge");
        assertNotNull(def);
        assertFalse(def.aspects().isEmpty());
        BeamModelRenderer.AspectDef a = def.aspects().get(0);
        assertEquals(BeamModelRenderer.BeamType.LASER, a.type());
        assertEquals(0.7F, a.opacityStart(), 1e-4F);
        assertEquals(0.0F, a.opacityEnd(), 1e-4F);
        assertNotNull(a.core(), "doctor_doom_f4_charge explicitly defines a core object");
        assertEquals(0xFFFFFF, a.core().colorRgb());
        assertTrue(a.core().additiveBlending());
    }

    @Test
    void testBindLinePreservesBothSizeAxesAndRendererKey() {
        JSRendererProxies.JSResource shape = new JSRendererProxies.JSResource("SHAPE", "test:shape");
        shape.bindLine(Map.of(
                "start", List.of(0.0, 1.0, 2.0),
                "end", List.of(0.0, 10.0, 2.0),
                "size", List.of(64.0, 128.0),
                "seed", 42L
        ));
        assertEquals(1, shape.boundLines.size());
        JSRendererProxies.LineEntry le = shape.boundLines.get(0);
        assertEquals(64.0F, le.sx(), 1e-4F);
        assertEquals(128.0F, le.sy(), 1e-4F);
        assertEquals(42L, le.seed());
        assertEquals(8, shape.lineEntries.get(0).length);
        assertEquals(128.0, shape.lineEntries.get(0)[7], 1e-4);

        JSRendererProxies.JSResource beamRes = new JSRendererProxies.JSResource("BEAM_RENDERER", "unconventional:aura_beam");
        JSRendererProxies.JSEffect eff = new JSRendererProxies.JSEffect("fiskheroes:lines");
        eff.setShape(shape);
        eff.setRenderer(beamRes);
        JSRendererProxies.EffectSnapshot snap = new JSRendererProxies.EffectSnapshot(eff);
        assertEquals("unconventional:aura_beam", snap.rendererKey);
        assertSame(beamRes, snap.rendererResource);
    }

    @Test
    void testExact1710BeamHalfExtentMath() {
        double halfDepth = BeamModelRenderer.computeHalfExtent(64.0F, 1.0F, 0.0, 1.0, BeamModelRenderer.HERO_LINES_RENDER_SCALE);
        double halfWidth = BeamModelRenderer.computeHalfExtent(128.0F, 1.0F, 0.0, 1.0, BeamModelRenderer.HERO_LINES_RENDER_SCALE);
        assertEquals(0.125, halfDepth, 1e-6);
        assertEquals(0.25, halfWidth, 1e-6);
    }

    @Test
    void testFaceVecOrientationMatchesTargetDirection() {
        double[][] dirs = {
                {1.0, 0.0, 0.0},
                {0.0, 1.0, 0.0},
                {0.0, 0.0, -1.0},
                {1.0, 1.0, 1.0},
                {-2.0, 0.5, 3.0}
        };
        for (double[] d : dirs) {
            PoseStack ps = new PoseStack();
            BeamModelRenderer.faceVec(ps, d[0], d[1], d[2]);
            Vector3f v = new Vector3f(0.0F, 0.0F, 1.0F);
            ps.last().pose().transformDirection(v).normalize();
            Vector3f expected = new Vector3f((float) d[0], (float) d[1], (float) d[2]).normalize();
            assertEquals(expected.x, v.x, 1e-4F, "X mismatch for dir");
            assertEquals(expected.y, v.y, 1e-4F, "Y mismatch for dir");
            assertEquals(expected.z, v.z, 1e-4F, "Z mismatch for dir");
        }
    }

    @Test
    void test3DPrismAndConeHelpersEmitFullVolumetricGeometry() {
        RecordingVertexConsumer vc = new RecordingVertexConsumer();
        Matrix4f mat = new Matrix4f();

        EnergyBoltRenderer.emitPrismBox(vc, mat, 0.1F, 0.1F, -0.5F, 0.5F, 255, 128, 0, 200);
        assertEquals(24, vc.vertices.size(), "EnergyBolt prism box must emit 6 quads (24 vertices)");
        // Confirm vertices span full +/-0.1 on BOTH X and Y (not collapsed to 0 like '+' crossed quads)
        assertTrue(vc.vertices.stream().allMatch(v -> Math.abs(v.x) > 0.05F && Math.abs(v.y) > 0.05F));

        vc.vertices.clear();
        BulletTracerRenderer.emitTracerCone(vc, mat, 0.0F, 0.0F, -1.0F,
                new Vec3(1, 0, 0), new Vec3(0, 1, 0), 0.012F, 0.048F, 255, 195, 70, 210);
        assertEquals(BulletTracerRenderer.CONE_SIDES * 4, vc.vertices.size(),
                "BulletTracer cone must emit 6 quads (24 vertices)");

        vc.vertices.clear();
        PoseStack ps = new PoseStack();
        BeamModelRenderer.emitColorPrism(vc, ps.last(), 0.05F, 0.05F, 0.05F, 0.05F, 0.0F, 1.0F,
                0, 255, 0, 128, 128, true, true);
        assertEquals(24, vc.vertices.size(), "BeamModelRenderer color prism must emit 6 quads (24 vertices)");
    }

    private static final class RecordingVertexConsumer implements VertexConsumer {
        final List<Vector3f> vertices = new ArrayList<>();
        private Vector3f current;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            current = new Vector3f(x, y, z);
            vertices.add(current);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float normalX, float normalY, float normalZ) {
            return this;
        }
    }
}
