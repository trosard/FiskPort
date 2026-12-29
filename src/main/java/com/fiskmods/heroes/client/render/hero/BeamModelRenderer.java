package com.fiskmods.heroes.client.render.hero;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.render.HeroRenderTypes;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code models/beams/*.json} beam rendering
 * ({@code BeamRendererLaser}, {@code BeamRendererLightning}, {@code BeamRendererLine}).
 * <p>
 * All parsing and math helpers are pure Java and safe for headless unit testing.
 */
public final class BeamModelRenderer {
    public static final ResourceLocation BEAM_TEXTURE = FiskHeroes.id("textures/entity/beam.png");
    public static final float HERO_LINES_RENDER_SCALE = 1.0F / 256.0F;

    public enum BeamType {
        LASER,
        LIGHTNING,
        LINE
    }

    public record BloomDef(float strength, double spread, double dropoff, double quality, boolean scaleToSize) {}

    public record CoreDef(int colorRgb, boolean additiveBlending) {}

    public record PulseDef(double length, double size, double frequency) {}

    public record AspectDef(
            BeamType type,
            float opacityStart,
            float opacityEnd,
            float scale,
            BloomDef bloom,
            CoreDef core,
            float spin,
            PulseDef pulse,
            int amount,
            int minSegments,
            double segmentSpacing,
            boolean dynamicSegments,
            double intensity,
            double changeRate,
            float[] bounds,
            boolean isGlowing
    ) {}

    public record BeamModelDef(List<AspectDef> aspects) {}

    private static final BeamModelDef DEFAULT_BEAM = new BeamModelDef(List.of(
            new AspectDef(
                    BeamType.LASER,
                    1.0F, 1.0F, 1.0F,
                    new BloomDef(0.75F, 2.5, 1.0, 1.0, false),
                    new CoreDef(0xFFFFFF, true),
                    0.0F, null,
                    1, 3, 3.0, false,
                    1.0, 0.5, null, true
            )
    ));

    private static final Map<String, BeamModelDef> CACHE = new ConcurrentHashMap<>();

    private BeamModelRenderer() {}

    public static void clearCache() {
        CACHE.clear();
    }

    public static BeamModelDef load(String rawKey) {
        String key = (rawKey == null || rawKey.isBlank())
                ? "fiskheroes:heat_vision"
                : rawKey.trim().toLowerCase(Locale.ROOT);
        return CACHE.computeIfAbsent(key, k -> loadUncached(k, new HashSet<>()));
    }

    private static BeamModelDef loadUncached(String key, Set<String> visited) {
        if (!visited.add(key)) {
            return DEFAULT_BEAM;
        }
        int colon = key.indexOf(':');
        String domain = colon > 0 ? key.substring(0, colon) : FiskHeroes.MODID;
        String path = colon > 0 ? key.substring(colon + 1) : key;
        if (path.endsWith(".json")) {
            path = path.substring(0, path.length() - 5);
        }
        String relPath = "models/beams/" + path + ".json";
        String json = HeroPackResourceIndex.INSTANCE.readString(domain, relPath);
        if (json == null && !FiskHeroes.MODID.equals(domain)) {
            json = HeroPackResourceIndex.INSTANCE.readString(FiskHeroes.MODID, relPath);
        }
        if (json == null) {
            return DEFAULT_BEAM;
        }
        return parseJson(json, visited);
    }

    public static BeamModelDef parseJson(String json) {
        return parseJson(json, new HashSet<>());
    }

    private static BeamModelDef parseJson(String json, Set<String> visited) {
        if (json == null || json.isBlank()) {
            return DEFAULT_BEAM;
        }
        try {
            JsonElement parsed = JsonParser.parseString(HeroPackResourceIndex.stripBom(json));
            if (!parsed.isJsonObject()) {
                return DEFAULT_BEAM;
            }
            JsonObject obj = parsed.getAsJsonObject();
            List<AspectDef> aspects = new ArrayList<>();
            if (obj.has("aspects") && obj.get("aspects").isJsonArray()) {
                JsonArray arr = obj.getAsJsonArray("aspects");
                for (JsonElement elem : arr) {
                    if (elem.isJsonObject()) {
                        AspectDef a = parseAspect(elem.getAsJsonObject());
                        if (a != null) aspects.add(a);
                    }
                }
            } else if (obj.has("type") && obj.get("type").isJsonPrimitive()) {
                AspectDef a = parseAspect(obj);
                if (a != null) aspects.add(a);
            } else if (obj.has("parent") && obj.get("parent").isJsonPrimitive()) {
                String parentKey = obj.get("parent").getAsString().trim().toLowerCase(Locale.ROOT);
                return loadUncached(parentKey, visited);
            }
            if (aspects.isEmpty() && obj.has("parent") && obj.get("parent").isJsonPrimitive()) {
                String parentKey = obj.get("parent").getAsString().trim().toLowerCase(Locale.ROOT);
                return loadUncached(parentKey, visited);
            }
            return aspects.isEmpty() ? DEFAULT_BEAM : new BeamModelDef(List.copyOf(aspects));
        } catch (Throwable ignored) {
            return DEFAULT_BEAM;
        }
    }

    private static AspectDef parseAspect(JsonObject obj) {
        BeamType type = BeamType.LASER;
        if (obj.has("type") && obj.get("type").isJsonPrimitive()) {
            String rawType = obj.get("type").getAsString().trim().toUpperCase(Locale.ROOT);
            try {
                type = BeamType.valueOf(rawType);
            } catch (IllegalArgumentException ignored) {
                if (rawType.contains("LIGHTNING")) type = BeamType.LIGHTNING;
                else if (rawType.contains("LINE")) type = BeamType.LINE;
                else type = BeamType.LASER;
            }
        }

        float opacity0 = 1.0F;
        float opacity1 = 1.0F;
        if (obj.has("opacity")) {
            JsonElement opEl = obj.get("opacity");
            if (opEl.isJsonPrimitive() && opEl.getAsJsonPrimitive().isNumber()) {
                opacity0 = opacity1 = opEl.getAsFloat();
            } else if (opEl.isJsonArray()) {
                JsonArray arr = opEl.getAsJsonArray();
                if (arr.size() >= 1 && arr.get(0).isJsonPrimitive()) opacity0 = arr.get(0).getAsFloat();
                if (arr.size() >= 2 && arr.get(1).isJsonPrimitive()) opacity1 = arr.get(1).getAsFloat();
                else opacity1 = opacity0;
            } else if (opEl.isJsonObject()) {
                JsonObject opObj = opEl.getAsJsonObject();
                if (opObj.has("start") && opObj.get("start").isJsonPrimitive()) opacity0 = opObj.get("start").getAsFloat();
                if (opObj.has("end") && opObj.get("end").isJsonPrimitive()) opacity1 = opObj.get("end").getAsFloat();
            }
        }

        float scale = 1.0F;
        if (obj.has("scale") && obj.get("scale").isJsonPrimitive() && obj.get("scale").getAsJsonPrimitive().isNumber()) {
            scale = obj.get("scale").getAsFloat();
        }

        BloomDef bloom = null;
        if (obj.has("bloom") && obj.get("bloom").isJsonObject()) {
            JsonObject bo = obj.getAsJsonObject("bloom");
            float strength = getFloat(bo, "strength", 0.75F);
            double spread = getDouble(bo, "spread", 2.5);
            double dropoff = getDouble(bo, "dropoff", 1.0);
            double quality = getDouble(bo, "quality", 1.0);
            boolean scaleToSize = getBool(bo, "scaleToSize", false);
            bloom = new BloomDef(strength, spread, dropoff, quality, scaleToSize);
        }

        // CRITICAL: In 1.7.10 core defaults to NULL (core: null or omitted = no solid white core!)
        CoreDef core = null;
        if (obj.has("core") && obj.get("core").isJsonObject()) {
            JsonObject co = obj.getAsJsonObject("core");
            int colorRgb = parseColor(co.get("color"), 0xFFFFFF);
            boolean additive = getBool(co, "additiveBlending", true);
            core = new CoreDef(colorRgb, additive);
        }

        float spin = getFloat(obj, "spin", 0.0F);

        PulseDef pulse = null;
        if (obj.has("pulse") && obj.get("pulse").isJsonObject()) {
            JsonObject po = obj.getAsJsonObject("pulse");
            pulse = new PulseDef(
                    getDouble(po, "length", 1.0),
                    getDouble(po, "size", 0.5),
                    getDouble(po, "frequency", 0.25)
            );
        }

        int amount = Math.max(1, getInt(obj, "amount", 1));

        int minSegments = 3;
        double segmentSpacing = 3.0;
        boolean dynamicSegments = false;
        if (obj.has("segments")) {
            JsonElement segEl = obj.get("segments");
            if (segEl.isJsonPrimitive() && segEl.getAsJsonPrimitive().isNumber()) {
                minSegments = Math.max(1, segEl.getAsInt());
                dynamicSegments = false;
            } else if (segEl.isJsonObject()) {
                JsonObject so = segEl.getAsJsonObject();
                minSegments = Math.max(1, getInt(so, "min", 3));
                segmentSpacing = Math.max(0.05, getDouble(so, "spacing", 3.0));
                dynamicSegments = true;
            }
        }

        double intensity = getDouble(obj, "intensity", 1.0);
        double changeRate = getDouble(obj, "changeRate", 0.5);

        float[] bounds = null;
        if (obj.has("bounds") && obj.get("bounds").isJsonArray()) {
            JsonArray ba = obj.getAsJsonArray("bounds");
            if (ba.size() >= 2 && ba.get(0).isJsonPrimitive() && ba.get(1).isJsonPrimitive()) {
                bounds = new float[]{ba.get(0).getAsFloat(), ba.get(1).getAsFloat()};
            }
        }

        boolean isGlowing = getBool(obj, "isGlowing", true);

        return new AspectDef(
                type, opacity0, opacity1, scale, bloom, core,
                spin, pulse, amount, minSegments, segmentSpacing, dynamicSegments,
                intensity, changeRate, bounds, isGlowing
        );
    }

    public static double computeHalfExtent(float sizeDim, float aspectScale, double bloomAdd, double bScale, float renderScale) {
        return ((double) sizeDim * aspectScale + bloomAdd * bScale) * renderScale * 0.5;
    }

    /**
     * Exact 1.7.10 {@code SHRenderHelper.faceVec(src, dst)} orientation: aligns local {@code +Z}
     * along {@code (dx, dy, dz)}.
     */
    public static void faceVec(PoseStack poseStack, double dx, double dy, double dz) {
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
        float pitch = (float) (-Math.atan2(dy, horiz) * (180.0 / Math.PI));
        poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
    }

    public static void renderBeam(PoseStack poseStack, MultiBufferSource buffer,
                                  BeamModelDef def, float sizeX, float sizeY, Long seed,
                                  double sx, double sy, double sz,
                                  double ex, double ey, double ez,
                                  int rgb, float effectOpacity, float ageInTicks, float renderScale) {
        double dx = ex - sx;
        double dy = ey - sy;
        double dz = ez - sz;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq < 1e-8 || effectOpacity <= 0.002F) {
            return;
        }
        BeamModelDef model = (def != null && !def.aspects().isEmpty()) ? def : DEFAULT_BEAM;
        double dist = Math.sqrt(distSq);
        int baseR = (rgb >> 16) & 0xFF;
        int baseG = (rgb >> 8) & 0xFF;
        int baseB = rgb & 0xFF;

        for (AspectDef aspect : model.aspects()) {
            float width = sizeX * aspect.scale();
            float height = sizeY * aspect.scale();
            float op0 = Mth.clamp(effectOpacity * aspect.opacityStart(), 0.0F, 1.0F);
            float op1 = Mth.clamp(effectOpacity * aspect.opacityEnd(), 0.0F, 1.0F);
            if (op0 <= 0.002F && op1 <= 0.002F) {
                continue;
            }
            switch (aspect.type()) {
                case LASER -> renderLaser(poseStack, buffer, aspect, width, height, sx, sy, sz, dx, dy, dz, dist,
                        baseR, baseG, baseB, op0, op1, ageInTicks, renderScale);
                case LIGHTNING -> renderLightning(poseStack, buffer, aspect, sizeX, sizeY, width, height, seed,
                        sx, sy, sz, dx, dy, dz, dist, baseR, baseG, baseB, op0, op1, ageInTicks, renderScale);
                case LINE -> renderLine(poseStack, buffer, aspect, width, height, sx, sy, sz, dx, dy, dz, dist,
                        baseR, baseG, baseB, op0, op1, renderScale);
            }
        }
    }

    private static void renderLaser(PoseStack poseStack, MultiBufferSource buffer, AspectDef aspect,
                                    float width, float height,
                                    double sx, double sy, double sz,
                                    double dx, double dy, double dz, double dist,
                                    int baseR, int baseG, int baseB,
                                    float op0, float op1, float ageInTicks, float renderScale) {
        poseStack.pushPose();
        poseStack.translate(sx, sy, sz);
        faceVec(poseStack, dx, dy, dz);
        if (aspect.spin() != 0.0F) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(ageInTicks * aspect.spin()));
        }

        BloomDef bloom = aspect.bloom();
        int layers = bloom != null
                ? Math.max((int) Math.floor(8.0 * bloom.quality()), 2)
                : 1;
        double bScale = (bloom != null && bloom.scaleToSize()) ? Math.min(width, height) : 1.0;

        float t = Mth.floor(ageInTicks * 0.1F) - ageInTicks * 0.2F;
        float minV = t * 2.0F;
        PoseStack.Pose pose = poseStack.last();

        for (int layer = 1; layer <= layers; layer++) {
            double sizeAdd;
            float layerAlpha;
            int r, g, b;
            boolean additive;

            if (layer >= layers) {
                if (aspect.core() == null) {
                    break;
                }
                sizeAdd = 0.0;
                layerAlpha = 1.0F;
                int cRgb = aspect.core().colorRgb();
                r = (cRgb >> 16) & 0xFF;
                g = (cRgb >> 8) & 0xFF;
                b = cRgb & 0xFF;
                additive = aspect.core().additiveBlending();
            } else {
                sizeAdd = Math.pow((double) layer / layers, bloom.dropoff()) * bloom.spread();
                layerAlpha = (1.0F / layers) * bloom.strength();
                r = baseR;
                g = baseG;
                b = baseB;
                additive = true;
            }

            float w = (float) computeHalfExtent(width, 1.0F, sizeAdd, bScale, renderScale);
            float h = (float) computeHalfExtent(height, 1.0F, sizeAdd, bScale, renderScale);
            float maxV = (float) (dist / Math.max(1e-4, Math.min(w, h)) * 0.5) + minV;

            VertexConsumer vc = buffer.getBuffer(additive
                    ? HeroRenderTypes.emissiveAdditive(BEAM_TEXTURE)
                    : HeroRenderTypes.emissiveTranslucent(BEAM_TEXTURE));

            if (layer < layers && aspect.pulse() != null) {
                PulseDef pulse = aspect.pulse();
                int segs = Mth.clamp((int) Math.ceil(dist / Math.max(pulse.length(), 0.5) * 2.0), 1, 24);
                for (int seg = 0; seg < segs; seg++) {
                    float f0 = (float) seg / segs;
                    float f1 = (float) (seg + 1) / segs;
                    float z0 = (float) (dist * f0);
                    float z1 = (float) (dist * f1);
                    float p0 = (float) (1.0 + Math.max(Math.sin((ageInTicks * pulse.frequency() - f0 * dist / renderScale / 16.0) / pulse.length()) * pulse.size(), 0.0));
                    float p1 = (float) (1.0 + Math.max(Math.sin((ageInTicks * pulse.frequency() - f1 * dist / renderScale / 16.0) / pulse.length()) * pulse.size(), 0.0));
                    float a0 = Mth.clamp(layerAlpha * Mth.lerp(f0, op0, op1), 0.0F, 1.0F);
                    float a1 = Mth.clamp(layerAlpha * Mth.lerp(f1, op0, op1), 0.0F, 1.0F);
                    emitTexturedPrism(vc, pose, w * p0, h * p0, w * p1, h * p1, z0, z1,
                            minV, maxV, r, g, b, a0, a1, additive, seg == 0, seg == segs - 1);
                }
            } else {
                float a0 = Mth.clamp(layerAlpha * op0, 0.0F, 1.0F);
                float a1 = Mth.clamp(layerAlpha * op1, 0.0F, 1.0F);
                emitTexturedPrism(vc, pose, w, h, w, h, 0.0F, (float) dist,
                        minV, maxV, r, g, b, a0, a1, additive, true, true);
            }
        }

        poseStack.popPose();
    }

    private static void renderLightning(PoseStack poseStack, MultiBufferSource buffer, AspectDef aspect,
                                        float sizeX, float sizeY, float width, float height, Long seed,
                                        double sx, double sy, double sz,
                                        double dx, double dy, double dz, double dist,
                                        int baseR, int baseG, int baseB,
                                        float op0, float op1, float ageInTicks, float renderScale) {
        poseStack.pushPose();
        poseStack.translate(sx, sy, sz);
        faceVec(poseStack, dx, dy, dz);
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));

        int segs;
        if (aspect.dynamicSegments()) {
            segs = Math.max((int) Math.floor(dist / aspect.segmentSpacing() / Math.max(1e-4, renderScale * 16.0)), aspect.minSegments());
            segs = Mth.clamp(segs, 1, 32);
        } else {
            segs = Mth.clamp(aspect.minSegments(), 1, 32);
        }

        BloomDef bloom = aspect.bloom();
        int layers = bloom != null
                ? Math.max((int) Math.floor(5.0 * bloom.quality()), 2)
                : 1;
        double bScale = (bloom != null && bloom.scaleToSize()) ? Math.min(width, height) : 1.0;

        RandFunc rand = new RandFunc();
        rand.set(seed, ageInTicks, aspect.changeRate());

        Vector3d segDst = new Vector3d();
        for (int i = 0; i < aspect.amount(); i++) {
            double srcX = 0.0, srcY = 0.0, srcZ = 0.0;
            for (int seg = 0; seg < segs; seg++) {
                if (seg < segs - 1) {
                    float f = (float) ((Math.PI * 0.5) * aspect.intensity() * (1.0 - (double) seg / segs) / Math.max(dist, 0.05));
                    segDst.set(0.0, (double) (seg + 1) * dist / segs, 0.0);
                    segDst.rotateX(rand.next() * f);
                    segDst.rotateZ(rand.next() * f);
                } else {
                    segDst.set(0.0, dist, 0.0);
                }

                if (aspect.bounds() != null) {
                    double bw = (sizeX + sizeY) * 0.5 * renderScale;
                    segDst.x = Mth.clamp(segDst.x, -aspect.bounds()[0] * bw, aspect.bounds()[0] * bw);
                    segDst.z = Mth.clamp(segDst.z, -aspect.bounds()[1] * bw, aspect.bounds()[1] * bw);
                }
                segDst.y = Mth.clamp(segDst.y, 0.0, dist);

                double sdx = segDst.x - srcX;
                double sdy = segDst.y - srcY;
                double sdz = segDst.z - srcZ;
                double segLen = Math.sqrt(sdx * sdx + sdy * sdy + sdz * sdz);
                if (segLen > 1e-6) {
                    poseStack.pushPose();
                    poseStack.translate(srcX, srcY, srcZ);
                    faceVec(poseStack, sdx, sdy, sdz);
                    PoseStack.Pose pose = poseStack.last();

                    for (int layer = 1; layer <= layers; layer++) {
                        double sizeAdd;
                        float layerAlpha;
                        int r, g, b;
                        boolean additive;

                        if (layer >= layers) {
                            if (aspect.core() == null) {
                                break;
                            }
                            sizeAdd = 0.0;
                            layerAlpha = 1.0F;
                            int cRgb = aspect.core().colorRgb();
                            r = (cRgb >> 16) & 0xFF;
                            g = (cRgb >> 8) & 0xFF;
                            b = cRgb & 0xFF;
                            additive = aspect.core().additiveBlending();
                        } else {
                            sizeAdd = Math.pow((double) layer / layers, bloom.dropoff()) * bloom.spread();
                            layerAlpha = (1.0F / layers) * bloom.strength();
                            r = baseR;
                            g = baseG;
                            b = baseB;
                            additive = true;
                        }

                        float w = (float) computeHalfExtent(width, 1.0F, sizeAdd, bScale, renderScale);
                        float h = (float) computeHalfExtent(height, 1.0F, sizeAdd, bScale, renderScale);
                        int a0 = Math.round(Mth.clamp(layerAlpha * op0, 0.0F, 1.0F) * 255.0F);
                        int a1 = Math.round(Mth.clamp(layerAlpha * op1, 0.0F, 1.0F) * 255.0F);
                        if (a0 <= 1 && a1 <= 1) continue;

                        VertexConsumer vc = buffer.getBuffer(additive
                                ? HeroRenderTypes.emissiveAdditiveColorQuads()
                                : HeroRenderTypes.emissiveColorQuads());
                        emitColorPrism(vc, pose, w, h, w, h, 0.0F, (float) segLen,
                                r, g, b, a0, a1,
                                layer >= layers || seg == 0,
                                layer >= layers || seg == segs - 1);
                    }
                    poseStack.popPose();
                }

                srcX = segDst.x;
                srcY = segDst.y;
                srcZ = segDst.z;
            }
        }

        poseStack.popPose();
    }

    private static void renderLine(PoseStack poseStack, MultiBufferSource buffer, AspectDef aspect,
                                   float width, float height,
                                   double sx, double sy, double sz,
                                   double dx, double dy, double dz, double dist,
                                   int baseR, int baseG, int baseB,
                                   float op0, float op1, float renderScale) {
        poseStack.pushPose();
        poseStack.translate(sx, sy, sz);
        faceVec(poseStack, dx, dy, dz);
        PoseStack.Pose pose = poseStack.last();

        BloomDef bloom = aspect.bloom();
        int layers = bloom != null
                ? Math.max((int) Math.floor(6.0 * bloom.quality()), 2)
                : 1;
        VertexConsumer vc = buffer.getBuffer(aspect.isGlowing()
                ? HeroRenderTypes.emissiveAdditiveColorQuads()
                : HeroRenderTypes.emissiveColorQuads());

        for (int layer = 1; layer <= layers; layer++) {
            double sizeAdd = 0.0;
            float layerAlpha = 1.0F;
            if (bloom != null) {
                if (layer < layers) {
                    sizeAdd = Math.pow((double) layer / layers, bloom.dropoff()) * bloom.spread();
                    layerAlpha = (1.0F / layers) * bloom.strength();
                } else {
                    sizeAdd = 0.0;
                    layerAlpha = 1.0F;
                }
            }
            float hw = (float) Math.max(0.0025, (((double) width + height) * 0.5 + sizeAdd) * renderScale * 0.5);
            int a0 = Math.round(Mth.clamp(layerAlpha * op0, 0.0F, 1.0F) * 255.0F);
            int a1 = Math.round(Mth.clamp(layerAlpha * op1, 0.0F, 1.0F) * 255.0F);
            if (a0 <= 1 && a1 <= 1) continue;
            emitColorPrism(vc, pose, hw, hw, hw, hw, 0.0F, (float) dist, baseR, baseG, baseB, a0, a1, true, true);
        }

        poseStack.popPose();
    }

    private static void emitTexturedPrism(VertexConsumer vc, PoseStack.Pose pose,
                                          float w0, float h0, float w1, float h1,
                                          float z0, float z1, float minV, float maxV,
                                          int r, int g, int b, float a0, float a1,
                                          boolean premultiply, boolean startCap, boolean endCap) {
        int r0 = premultiply ? Math.round(r * a0) : r;
        int g0 = premultiply ? Math.round(g * a0) : g;
        int b0 = premultiply ? Math.round(b * a0) : b;
        int ia0 = Math.round(a0 * 255.0F);

        int r1 = premultiply ? Math.round(r * a1) : r;
        int g1 = premultiply ? Math.round(g * a1) : g;
        int b1 = premultiply ? Math.round(b * a1) : b;
        int ia1 = Math.round(a1 * 255.0F);

        // +Y face
        tv(vc, pose,  w0,  h0, z0, 1.0F, minV, r0, g0, b0, ia0);
        tv(vc, pose,  w1,  h1, z1, 1.0F, maxV, r1, g1, b1, ia1);
        tv(vc, pose, -w1,  h1, z1, 0.0F, maxV, r1, g1, b1, ia1);
        tv(vc, pose, -w0,  h0, z0, 0.0F, minV, r0, g0, b0, ia0);

        // -Y face
        tv(vc, pose, -w1, -h1, z1, 0.0F, maxV, r1, g1, b1, ia1);
        tv(vc, pose,  w1, -h1, z1, 1.0F, maxV, r1, g1, b1, ia1);
        tv(vc, pose,  w0, -h0, z0, 1.0F, minV, r0, g0, b0, ia0);
        tv(vc, pose, -w0, -h0, z0, 0.0F, minV, r0, g0, b0, ia0);

        // -X face
        tv(vc, pose, -w1,  h1, z1, 1.0F, maxV, r1, g1, b1, ia1);
        tv(vc, pose, -w1, -h1, z1, 0.0F, maxV, r1, g1, b1, ia1);
        tv(vc, pose, -w0, -h0, z0, 0.0F, minV, r0, g0, b0, ia0);
        tv(vc, pose, -w0,  h0, z0, 1.0F, minV, r0, g0, b0, ia0);

        // +X face
        tv(vc, pose,  w0, -h0, z0, 0.0F, minV, r0, g0, b0, ia0);
        tv(vc, pose,  w1, -h1, z1, 0.0F, maxV, r1, g1, b1, ia1);
        tv(vc, pose,  w1,  h1, z1, 1.0F, maxV, r1, g1, b1, ia1);
        tv(vc, pose,  w0,  h0, z0, 1.0F, minV, r0, g0, b0, ia0);

        if (startCap) {
            tv(vc, pose,  w0, -h0, z0, 0.0F, 0.0F, r0, g0, b0, ia0);
            tv(vc, pose,  w0,  h0, z0, 0.0F, 0.0F, r0, g0, b0, ia0);
            tv(vc, pose, -w0,  h0, z0, 0.0F, 0.0F, r0, g0, b0, ia0);
            tv(vc, pose, -w0, -h0, z0, 0.0F, 0.0F, r0, g0, b0, ia0);
        }
        if (endCap) {
            tv(vc, pose, -w1,  h1, z1, 0.0F, 0.0F, r1, g1, b1, ia1);
            tv(vc, pose,  w1,  h1, z1, 0.0F, 0.0F, r1, g1, b1, ia1);
            tv(vc, pose,  w1, -h1, z1, 0.0F, 0.0F, r1, g1, b1, ia1);
            tv(vc, pose, -w1, -h1, z1, 0.0F, 0.0F, r1, g1, b1, ia1);
        }
    }

    private static void tv(VertexConsumer vc, PoseStack.Pose pose,
                           float x, float y, float z, float u, float v,
                           int r, int g, int b, int a) {
        vc.addVertex(pose, x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    /**
     * Emits a 3D rectangular prism (4 longitudinal faces + optional start/end caps)
     * in {@code POSITION_COLOR} format.
     */
    public static void emitColorPrism(VertexConsumer vc, PoseStack.Pose pose,
                                      float w0, float h0, float w1, float h1,
                                      float z0, float z1,
                                      int r, int g, int b, int a0, int a1,
                                      boolean startCap, boolean endCap) {
        // +Y face
        vc.addVertex(pose,  w0,  h0, z0).setColor(r, g, b, a0);
        vc.addVertex(pose,  w1,  h1, z1).setColor(r, g, b, a1);
        vc.addVertex(pose, -w1,  h1, z1).setColor(r, g, b, a1);
        vc.addVertex(pose, -w0,  h0, z0).setColor(r, g, b, a0);

        // -Y face
        vc.addVertex(pose, -w1, -h1, z1).setColor(r, g, b, a1);
        vc.addVertex(pose,  w1, -h1, z1).setColor(r, g, b, a1);
        vc.addVertex(pose,  w0, -h0, z0).setColor(r, g, b, a0);
        vc.addVertex(pose, -w0, -h0, z0).setColor(r, g, b, a0);

        // -X face
        vc.addVertex(pose, -w1,  h1, z1).setColor(r, g, b, a1);
        vc.addVertex(pose, -w1, -h1, z1).setColor(r, g, b, a1);
        vc.addVertex(pose, -w0, -h0, z0).setColor(r, g, b, a0);
        vc.addVertex(pose, -w0,  h0, z0).setColor(r, g, b, a0);

        // +X face
        vc.addVertex(pose,  w0, -h0, z0).setColor(r, g, b, a0);
        vc.addVertex(pose,  w1, -h1, z1).setColor(r, g, b, a1);
        vc.addVertex(pose,  w1,  h1, z1).setColor(r, g, b, a1);
        vc.addVertex(pose,  w0,  h0, z0).setColor(r, g, b, a0);

        if (startCap) {
            vc.addVertex(pose,  w0, -h0, z0).setColor(r, g, b, a0);
            vc.addVertex(pose,  w0,  h0, z0).setColor(r, g, b, a0);
            vc.addVertex(pose, -w0,  h0, z0).setColor(r, g, b, a0);
            vc.addVertex(pose, -w0, -h0, z0).setColor(r, g, b, a0);
        }
        if (endCap) {
            vc.addVertex(pose, -w1,  h1, z1).setColor(r, g, b, a1);
            vc.addVertex(pose,  w1,  h1, z1).setColor(r, g, b, a1);
            vc.addVertex(pose,  w1, -h1, z1).setColor(r, g, b, a1);
            vc.addVertex(pose, -w1, -h1, z1).setColor(r, g, b, a1);
        }
    }

    /**
     * Exact 1.7.10 {@code com.fiskmods.heroes.common.RandFunc} smooth deterministic RNG.
     */
    private static final class RandFunc {
        private final Random curr = new Random();
        private final Random prev = new Random();
        private float pt;

        void set(Long seed, float ageInTicks, double rate) {
            long s = seed != null ? seed : 0L;
            long tick = (long) Math.floor(ageInTicks);
            this.pt = ageInTicks - tick;
            curr.setSeed(s + (long) (tick * rate) * 44133L);
            prev.setSeed(s + (long) ((tick - 1L) * rate) * 44133L);
        }

        float next() {
            return Mth.lerp(pt, prev.nextFloat(), curr.nextFloat()) * 2.0F - 1.0F;
        }
    }

    private static float getFloat(JsonObject o, String key, float def) {
        if (o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsJsonPrimitive().isNumber()) {
            return o.get(key).getAsFloat();
        }
        return def;
    }

    private static double getDouble(JsonObject o, String key, double def) {
        if (o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsJsonPrimitive().isNumber()) {
            return o.get(key).getAsDouble();
        }
        return def;
    }

    private static int getInt(JsonObject o, String key, int def) {
        if (o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsJsonPrimitive().isNumber()) {
            return o.get(key).getAsInt();
        }
        return def;
    }

    private static boolean getBool(JsonObject o, String key, boolean def) {
        if (o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsJsonPrimitive().isBoolean()) {
            return o.get(key).getAsBoolean();
        }
        return def;
    }

    private static int parseColor(JsonElement el, int def) {
        if (el == null || el.isJsonNull()) return def;
        if (el.isJsonPrimitive()) {
            if (el.getAsJsonPrimitive().isNumber()) {
                return el.getAsInt() & 0xFFFFFF;
            }
            String s = el.getAsString().trim();
            if (s.startsWith("0x") || s.startsWith("0X")) {
                try {
                    return Integer.parseInt(s.substring(2), 16) & 0xFFFFFF;
                } catch (NumberFormatException ignored) {}
            } else if (s.startsWith("#")) {
                try {
                    return Integer.parseInt(s.substring(1), 16) & 0xFFFFFF;
                } catch (NumberFormatException ignored) {}
            } else {
                try {
                    return Integer.parseInt(s) & 0xFFFFFF;
                } catch (NumberFormatException ignored) {}
            }
        }
        return def;
    }
}
