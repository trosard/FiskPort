package com.fiskmods.heroes.client.render.weapon;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.render.hero.JSRendererProxies;
import com.fiskmods.heroes.client.render.model.TabulaModel;
import com.fiskmods.heroes.client.render.model.TabulaModelRegistry;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.openjdk.nashorn.api.scripting.JSObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runtime 3D weapon renderer specification built by executing a FiskTag weapon script
 * ({@code assets/<domain>/renderers/fisktag/weapons/<name>.js}).
 * Kept free of {@code Minecraft.getInstance()} and {@code RenderType} so it can run cleanly
 * in headless JUnit tests.
 */
public class FiskTagWeaponRendererSpec {
    private static final Map<String, Optional<ResourceLocation>> TEX_CACHE = new ConcurrentHashMap<>();

    public final String id;
    public final String domain;
    public final Map<String, String> textures = new LinkedHashMap<>();
    public final WeaponCrosshair crosshair = new WeaponCrosshair();
    public final List<JSRendererProxies.JSEffect> beams = new ArrayList<>();
    public final List<JSRendererProxies.JSEffect> overlays = new ArrayList<>();
    public final List<WeaponLineEffect> lineEffects = new ArrayList<>();
    public final List<JSRendererProxies.JSResource> playerAnimations = new ArrayList<>();

    public double opacity = 1.0;

    private WeaponModelResource activeModel;
    private WeaponModelResource defaultModel;
    private JSObject renderFunc;

    public FiskTagWeaponRendererSpec(String id) {
        this.id = id;
        int colon = id.indexOf(':');
        this.domain = colon > 0 ? id.substring(0, colon).toLowerCase(Locale.ROOT) : FiskHeroes.MODID;
    }

    public static void clearCache() {
        TEX_CACHE.clear();
    }

    // --- JS API methods ---

    public void setModel(Object obj) {
        if (obj instanceof WeaponModelResource wm) {
            this.activeModel = wm;
            if (!isInventoryIconModel(wm.key)) {
                this.defaultModel = wm;
            }
        } else if (obj == null) {
            this.activeModel = null;
        }
    }

    public void setRenderFunc(Object fn) {
        if (fn instanceof JSObject js && js.isFunction()) {
            this.renderFunc = js;
        }
    }

    public JSRendererProxies.JSResource createResource(String type, String key) {
        String normType = type == null ? "" : type.toUpperCase(Locale.ROOT);
        if ("MODEL".equals(normType)) {
            WeaponModelResource res = new WeaponModelResource(normType, key);
            if (this.defaultModel == null && !isInventoryIconModel(key)) {
                this.defaultModel = res;
            }
            return res;
        }
        return new JSRendererProxies.JSResource(normType, key);
    }

    public JSRendererProxies.JSEffect bindBeamProperty() {
        JSRendererProxies.JSEffect prop = new JSRendererProxies.JSEffect("BEAM_PROPERTY");
        beams.add(prop);
        return prop;
    }

    public JSRendererProxies.JSEffect bindOverlay() {
        JSRendererProxies.JSEffect overlay = new JSRendererProxies.JSEffect("OVERLAY");
        overlays.add(overlay);
        return overlay;
    }

    public WeaponLineEffect createLineEffect() {
        WeaponLineEffect eff = new WeaponLineEffect();
        lineEffects.add(eff);
        return eff;
    }

    public void addPlayerAnimation(Object anim) {
        if (anim instanceof JSRendererProxies.JSResource r) {
            playerAnimations.add(r);
        } else if (anim instanceof String s) {
            playerAnimations.add(new JSRendererProxies.JSResource("ANIMATION", s));
        }
    }

    // --- Runtime helpers ---

    public WeaponModelResource getActiveModel() {
        return activeModel;
    }

    public WeaponModelResource getDefaultModel() {
        return defaultModel;
    }

    public WeaponModelResource getModelFor3D() {
        if (activeModel != null && !isInventoryIconModel(activeModel.key)) {
            return activeModel;
        }
        return defaultModel;
    }

    public static boolean isInventoryIconModel(String key) {
        return key != null && key.toLowerCase(Locale.ROOT).contains("inventory_icon");
    }

    public void invokeRender(LivingEntity entity, PoseStackGLProxy glProxy, String renderType,
                             float scopeTimer, float recoil, boolean isLeftSide) {
        if (renderFunc == null) return;
        JSEntity jsEnt = entity != null ? JSEntity.wrap(entity) : null;
        try {
            renderFunc.call(null, this, jsEnt, glProxy, renderType, scopeTimer, recoil, isLeftSide);
        } catch (Throwable t) {
            FiskHeroes.LOGGER.debug("Weapon renderer {} render() error: {}", id, t.getMessage());
        }
    }

    public TabulaModel resolveTabulaModel(WeaponModelResource res) {
        if (res == null || res.key == null || res.key.isEmpty()) return null;
        return TabulaModelRegistry.INSTANCE.get(res.key);
    }

    public ResourceLocation resolveWeaponTexture(LivingEntity entity, String key) {
        if (key == null || key.isEmpty()) return null;
        String mapped = textures.getOrDefault(key, key);
        if (mapped == null || mapped.isEmpty() || "null".equals(mapped)) return null;

        // Dynamic .tx.json weapon textures depend on entity state; resolve via HeroRendererSpec (handles JS/DataVar keys + transforms)
        if (mapped.toLowerCase(Locale.ROOT).endsWith(".tx.json")) {
            ResourceLocation dynamic = HeroRendererSpec.resolveTexturePath(mapped, entity);
            if (dynamic != null) return dynamic;
        }

        String cacheKey = this.domain + "|" + mapped;
        Optional<ResourceLocation> cached = TEX_CACHE.get(cacheKey);
        if (cached != null) {
            return cached.orElse(null);
        }

        ResourceLocation resolved = resolveWeaponTextureUncached(entity, mapped);
        TEX_CACHE.put(cacheKey, Optional.ofNullable(resolved));
        return resolved;
    }

    private ResourceLocation resolveWeaponTextureUncached(LivingEntity entity, String rawPath) {
        String s = rawPath.trim().replace('\\', '/');
        String texDomain = this.domain;
        String path = s;
        int colon = s.indexOf(':');
        if (colon > 0) {
            texDomain = s.substring(0, colon).toLowerCase(Locale.ROOT);
            path = s.substring(colon + 1);
        }
        String lower = path.toLowerCase(Locale.ROOT);
        HeroPackResourceIndex index = HeroPackResourceIndex.INSTANCE;

        // 1. Support .tx.json (entity-aware via HeroRendererSpec, then static/fallback texture)
        if (lower.endsWith(".tx.json")) {
            ResourceLocation heroDynamic = HeroRendererSpec.resolveTexturePath(rawPath, entity);
            if (heroDynamic != null) return heroDynamic;
            ResourceLocation txRes = resolveTxJsonFallback(index, texDomain, lower);
            if (txRes != null) return txRes;
            lower = lower.substring(0, lower.length() - ".tx.json".length());
        }
        if (lower.endsWith(".png")) {
            lower = lower.substring(0, lower.length() - 4);
        }

        String[] prefixes = lower.startsWith("textures/")
                ? new String[]{""}
                : new String[]{
                        "textures/fisktag/weapons/",
                        "textures/fisktag/",
                        "textures/heroes/",
                        "textures/"
                };
        String[] domains = texDomain.equals(this.domain)
                ? new String[]{texDomain, "fiskheroes"}
                : new String[]{texDomain, this.domain, "fiskheroes"};

        for (String d : domains) {
            for (String prefix : prefixes) {
                String rel = prefix + lower + ".png";
                if (index.exists(d, rel)) {
                    return ResourceLocation.tryBuild(d, rel);
                }
            }
        }
        // Fallback to HeroRendererSpec resolver (handles other .tx.json patterns)
        ResourceLocation heroFallback = HeroRendererSpec.resolveTexturePath(rawPath, null);
        if (heroFallback != null) return heroFallback;
        return null;
    }

    private static ResourceLocation resolveTxJsonFallback(HeroPackResourceIndex index, String domain, String lowerPath) {
        String[] prefixes = lowerPath.startsWith("textures/")
                ? new String[]{""}
                : new String[]{
                        "textures/fisktag/weapons/",
                        "textures/fisktag/",
                        "textures/heroes/",
                        "textures/"
                };
        for (String prefix : prefixes) {
            String rel = prefix + lowerPath;
            if (!index.exists(domain, rel)) continue;
            try {
                String rawJson = index.readString(domain, rel);
                if (rawJson == null) continue;
                String json = HeroPackResourceIndex.stripBom(rawJson);
                JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
                JsonElement texEl = obj.get("texture");
                if (texEl != null && texEl.isJsonPrimitive()) {
                    String inner = texEl.getAsString();
                    if (inner.contains("<")) {
                        if (obj.has("vars") && obj.get("vars").isJsonObject()) {
                            for (Map.Entry<String, JsonElement> ve : obj.getAsJsonObject("vars").entrySet()) {
                                if (ve.getValue().isJsonPrimitive()) {
                                    inner = inner.replace("<" + ve.getKey() + ">", ve.getValue().getAsString());
                                }
                            }
                        }
                        if (obj.has("getters") && obj.get("getters").isJsonObject()) {
                            for (Map.Entry<String, JsonElement> ge : obj.getAsJsonObject("getters").entrySet()) {
                                if (ge.getValue().isJsonObject()) {
                                    JsonObject g = ge.getValue().getAsJsonObject();
                                    String fallback = "0";
                                    if (g.has("min") && g.get("min").isJsonPrimitive()) {
                                        fallback = String.valueOf(g.get("min").getAsInt());
                                    } else if (g.has("values")) {
                                        JsonElement vals = g.get("values");
                                        if (vals.isJsonArray() && vals.getAsJsonArray().size() > 0) {
                                            JsonElement last = vals.getAsJsonArray().get(vals.getAsJsonArray().size() - 1);
                                            if (last.isJsonPrimitive()) fallback = last.getAsString();
                                        } else if (vals.isJsonObject() && vals.getAsJsonObject().has("min")) {
                                            fallback = String.valueOf(vals.getAsJsonObject().get("min").getAsInt());
                                        }
                                    }
                                    inner = inner.replace("<" + ge.getKey() + ">", fallback);
                                }
                            }
                        }
                    }
                    if (!inner.contains("<")) {
                        String innerDomain = domain;
                        String innerPath = inner;
                        int c = inner.indexOf(':');
                        if (c > 0) {
                            innerDomain = inner.substring(0, c).toLowerCase(Locale.ROOT);
                            innerPath = inner.substring(c + 1);
                        }
                        String innerLower = innerPath.toLowerCase(Locale.ROOT);
                        if (innerLower.endsWith(".png")) innerLower = innerLower.substring(0, innerLower.length() - 4);
                        for (String p2 : new String[]{"textures/fisktag/weapons/", "textures/fisktag/", "textures/heroes/", "textures/"}) {
                            String r2 = p2 + innerLower + ".png";
                            if (index.exists(innerDomain, r2)) {
                                return ResourceLocation.tryBuild(innerDomain, r2);
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    // --- Nested JS Proxy Types ---

    public static class WeaponModelResource extends JSRendererProxies.JSResource {
        public String boundAnimKey;
        public JSObject boundAnimDataFunc;

        public WeaponModelResource(String type, String key) {
            super(type, key);
        }

        @Override
        public JSRendererProxies.JSResource bindAnimation(Object anim, Object... rest) {
            if (anim instanceof JSRendererProxies.JSResource r && r.key != null) {
                this.boundAnimKey = r.key;
                eventAnimKeys.add(r.key);
            } else if (anim instanceof String s) {
                this.boundAnimKey = s;
                eventAnimKeys.add(s);
            }
            return this;
        }

        @Override
        public JSRendererProxies.JSResource setData(Object fnOrMap) {
            if (fnOrMap instanceof JSObject js && js.isFunction()) {
                this.dataFunc = js;
                this.boundAnimDataFunc = js;
            }
            return this;
        }

        @Override
        public JSRendererProxies.CubeOffsetRef getCubeOffset(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                TabulaModel tbl = TabulaModelRegistry.INSTANCE.get(this.key);
                if (tbl != null) {
                    String primary = String.valueOf(args[0]);
                    String mirror = args.length > 1 && args[1] != null ? String.valueOf(args[1]) : primary;
                    float[] off = tbl.getCubeOffset(primary);
                    return new JSRendererProxies.CubeOffsetRef(this.key, this, primary, mirror, off[0], off[1], off[2]);
                }
            }
            return new JSRendererProxies.CubeOffsetRef(this.key, this, null, null, 0.0, 0.0, 0.0);
        }
    }

    public static class WeaponLineEffect {
        public final WeaponLineEffect effect = this;
        public final JSRendererProxies.ColorHolder color = new JSRendererProxies.ColorHolder();
        public double opacity = 1.0;
        public double offsetX, offsetY, offsetZ;
        public double[] anchorCube = new double[]{0, 0, 0};
        public Object shape;
        public Object renderer;

        public WeaponLineEffect setShape(Object shape) {
            this.shape = shape;
            return this;
        }

        public WeaponLineEffect setRenderer(Object renderer) {
            this.renderer = renderer;
            return this;
        }

        public WeaponLineEffect setOffset(double x, double y, double z) {
            this.offsetX = x;
            this.offsetY = y;
            this.offsetZ = z;
            return this;
        }

        public WeaponLineEffect setOffset(Object... args) {
            if (args != null && args.length >= 3) {
                this.offsetX = toDouble(args[0], 0.0);
                this.offsetY = toDouble(args[1], 0.0);
                this.offsetZ = toDouble(args[2], 0.0);
            }
            return this;
        }

        public WeaponLineEffect setAnchorCube(Object... args) {
            if (args != null && args.length == 1 && args[0] instanceof double[] arr && arr.length >= 3) {
                this.anchorCube = new double[]{arr[0], arr[1], arr[2]};
            } else if (args != null && args.length >= 3) {
                this.anchorCube = new double[]{toDouble(args[0], 0.0), toDouble(args[1], 0.0), toDouble(args[2], 0.0)};
            }
            return this;
        }

        public double scaleX = 1.0, scaleY = 1.0, scaleZ = 1.0;

        public WeaponLineEffect setScale(double s) {
            this.scaleX = s;
            this.scaleY = s;
            this.scaleZ = s;
            return this;
        }

        public WeaponLineEffect setScale(double x, double y, double z) {
            this.scaleX = x;
            this.scaleY = y;
            this.scaleZ = z;
            return this;
        }

        public WeaponLineEffect setScale(Object... args) {
            if (args != null && args.length == 1) {
                return setScale(toDouble(args[0], 1.0));
            } else if (args != null && args.length >= 3) {
                return setScale(toDouble(args[0], 1.0), toDouble(args[1], 1.0), toDouble(args[2], 1.0));
            }
            return this;
        }

        public WeaponLineEffect setRotation(Object... args) { return this; }
        public WeaponLineEffect setOpacity(double o) { this.opacity = o; return this; }

        public void render() {
            // Line lightning glow hook (rendered cleanly when active)
        }
    }

    public static class WeaponCrosshair {
        public final JSRendererProxies.TextureHolder texture = new JSRendererProxies.TextureHolder();
        public double width = 16;
        public double height = 16;
        public double baseDistance = 0;
        public double dilationDistance = 0;
        public double compressionDistance = 0;
        public double opacity = 1.0;

        public void setCutouts(Object... args) {}
    }

    /**
     * Blaze3D implementation of FiskHeroes 1.7.10 {@code GLProxy} for weapon {@code render()} callbacks.
     */
    public static class PoseStackGLProxy {
        private final PoseStack poseStack;
        private final boolean mirrorX;

        public PoseStackGLProxy(PoseStack poseStack, boolean mirrorX) {
            this.poseStack = poseStack;
            this.mirrorX = mirrorX;
        }

        public void translate(double x, double y, double z) {
            poseStack.translate(mirrorX ? -x : x, y, z);
        }

        public void rotate(double angle, double x, double y, double z) {
            float deg = (float) angle;
            float ax = (float) x;
            float ay = (float) (mirrorX ? -y : y);
            float az = (float) (mirrorX ? -z : z);
            if (ax == 0.0F && ay == 0.0F && az == 0.0F) return;
            if (Math.abs(ax) == 1.0F && ay == 0.0F && az == 0.0F) {
                poseStack.mulPose(Axis.XP.rotationDegrees(deg * ax));
            } else if (ax == 0.0F && Math.abs(ay) == 1.0F && az == 0.0F) {
                poseStack.mulPose(Axis.YP.rotationDegrees(deg * ay));
            } else if (ax == 0.0F && ay == 0.0F && Math.abs(az) == 1.0F) {
                poseStack.mulPose(Axis.ZP.rotationDegrees(deg * az));
            } else {
                float len = (float) Math.sqrt(ax * ax + ay * ay + az * az);
                poseStack.mulPose(new org.joml.Quaternionf().fromAxisAngleDeg(ax / len, ay / len, az / len, deg));
            }
        }

        public void scale(double s) {
            float f = (float) s;
            poseStack.scale(f, f, f);
        }

        public void scale(double x, double y, double z) {
            poseStack.scale((float) x, (float) y, (float) z);
        }
    }

    private static double toDouble(Object o, double def) {
        if (o instanceof Number n) return n.doubleValue();
        if (o instanceof String s) {
            try { return Double.parseDouble(s); } catch (NumberFormatException ignored) {}
        }
        return def;
    }
}
