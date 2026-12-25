package com.fiskmods.heroes.client.render.hero;

import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import org.openjdk.nashorn.api.scripting.JSObject;

import java.util.*;

/**
 * Fluent Nashorn proxy objects matching FiskHeroes 1.7.10 client renderer JS API
 * (`createResource`, `createEffect`, `bindProperty`, `AnimationData`).
 */
public final class JSRendererProxies {
    private JSRendererProxies() {}

    public static class ColorHolder {
        public int value = 0xFFFFFF;
        public ColorHolder set(Object rgb) {
            if (rgb instanceof Number n) {
                this.value = n.intValue() & 0xFFFFFF;
            }
            return this;
        }
        public int get() { return value; }
    }

    public static class TextureHolder {
        public String baseKey;
        public String lightsKey;
        public TextureHolder set(String base) {
            this.baseKey = base;
            return this;
        }
        public TextureHolder set(String base, String lights) {
            this.baseKey = base;
            this.lightsKey = lights;
            return this;
        }
    }

    public static class AnchorHolder {
        public String part = "body";
        public AnchorHolder set(String part) {
            if (part != null) this.part = part;
            return this;
        }
        public AnchorHolder set(String part, Object offset) {
            if (part != null) this.part = part;
            return this;
        }
        public AnchorHolder ignoreAnchor(boolean ignore) { return this; }
    }

    public static class AnimationData {
        public final double[] slots = new double[8];
        public double singleValue = 0.0;
        public boolean hasSingle = false;

        public void load(double v) {
            this.singleValue = v;
            this.slots[0] = v;
            this.hasSingle = true;
        }

        public void load(int index, double v) {
            if (index >= 0 && index < slots.length) {
                slots[index] = v;
                if (index == 0) singleValue = v;
            }
        }

        public void reset() {
            Arrays.fill(slots, 0.0);
            singleValue = 0.0;
            hasSingle = false;
        }
    }

    public static class JSResource {
        public final String type;
        public final String key;
        public final TextureHolder texture = new TextureHolder();
        public double priority = 0.0;
        public JSObject dataFunc;
        public JSObject conditionFunc;

        // Cape physics fields
        public double maxFlare = 0.4;
        public double flareDegree = 1.5;
        public double flareFactor = 1.2;
        public double flareElasticity = 5.0;
        public double flutter = 0.0;

        public final List<String> eventAnimKeys = new ArrayList<>();

        public JSResource(String type, String key) {
            this.type = type;
            this.key = key;
        }

        public JSResource setData(Object fnOrMap) {
            if (fnOrMap instanceof JSObject js && js.isFunction()) {
                this.dataFunc = js;
            }
            return this;
        }

        public JSResource setCondition(Object fn) {
            if (fn instanceof JSObject js && js.isFunction()) {
                this.conditionFunc = js;
            }
            return this;
        }

        public JSResource setPriority(double p) {
            this.priority = p;
            return this;
        }

        public JSResource setTickHandler(Object... args) { return this; }
        public JSResource bindAnimation(Object anim, Object... rest) {
            if (anim instanceof JSResource r && r.key != null) {
                eventAnimKeys.add(r.key);
            } else if (anim instanceof String s) {
                eventAnimKeys.add(s);
            }
            return this;
        }

        public JSResource bindBeam(Object... args) { return this; }
        public JSResource bindLine(Object... args) { return this; }
        public JSResource bindShape(Object... args) { return this; }
        public JSResource setOffset(Object... args) { return this; }
        public JSResource setRotation(Object... args) { return this; }
        public JSResource setScale(Object... args) { return this; }
        public JSResource generateAnimation(Object... args) { return this; }
        public JSResource generateMirror(Object... args) { return this; }
        public JSResource setTexture(Object... args) { return this; }
        public double[] getCubeOffset(Object... args) { return new double[]{0.0, 0.0, 0.0}; }
        public double getFlutter(JSEntity entity) { return 0.1; }
        public double getFlare(JSEntity entity) { return 0.2; }
        public double getFlutter(Object entity) { return 0.1; }
        public double getFlare(Object entity) { return 0.2; }
    }

    public static class JSEffect {
        public final String type;
        public final TextureHolder texture = new TextureHolder();
        public final TextureHolder textureRope = new TextureHolder();
        public final TextureHolder textureRopeBase = new TextureHolder();
        public final TextureHolder textureSmall = new TextureHolder();
        public final TextureHolder textureLarge = new TextureHolder();
        public final TextureHolder textureLights = new TextureHolder();
        public final AnchorHolder anchor = new AnchorHolder();
        public final ColorHolder color = new ColorHolder();
        public double opacity = 1.0;
        public double unfold = 0.0;
        public double shieldUnfold = 0.0;
        public double length = 24.0;
        public double width = 12.0;
        public double rigid = 0.0;
        public double scale = 1.0;
        public double extrude = 0.0;
        public double rotation = 0.0;
        public double progress = 0.0;
        public double speed = 1.0;
        public double speedScale = 1.0;
        public double flutter = 0.0;
        public double flare = 0.0;
        public double size = 1.0;
        public boolean large = false;
        public boolean mirror = false;
        public boolean isToggle = false;
        public boolean rendered = false;
        public double offsetX, offsetY, offsetZ;
        public double rotX, rotY, rotZ;
        public double curveX, curveY;
        public String side = "RIGHT";
        public Object mesh;
        public String modelKey;
        public JSObject conditionFunc;

        public JSEffect(String type) {
            this.type = type;
        }

        public void resetRenderState() {
            this.rendered = false;
        }

        public JSEffect setMesh(Object mesh) { this.mesh = mesh; return this; }
        public JSEffect setModel(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                if (args[0] instanceof JSResource r && r.key != null) {
                    this.modelKey = r.key;
                } else if (args[0] instanceof String s) {
                    this.modelKey = s;
                }
            }
            return this;
        }
        public JSEffect setShape(Object... args) { return this; }
        public JSEffect setConstellation(Object... args) { return this; }
        public JSEffect setRenderer(Object... args) { return this; }
        public JSEffect setIcon(Object... args) { return this; }
        public JSEffect setSegments(Object... args) { return this; }
        public JSEffect setExtrude(Object... args) { return this; }
        public JSEffect setYOffset(Object... args) { return this; }
        public JSEffect setXOffset(Object... args) { return this; }
        public JSEffect setZOffset(Object... args) { return this; }
        public JSEffect setSide(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                this.side = String.valueOf(args[0]).toUpperCase(Locale.ROOT);
            }
            return this;
        }
        public JSEffect setSize(Object... args) { return this; }
        public JSEffect setSpeed(Object... args) { return this; }
        public JSEffect setRange(Object... args) { return this; }
        public JSEffect setAngle(Object... args) { return this; }
        public JSEffect setSpread(Object... args) { return this; }
        public JSEffect setAlpha(Object... args) { return this; }
        public JSEffect setThickness(Object... args) { return this; }
        public JSEffect setCondition(Object... args) {
            if (args != null && args.length > 0 && args[0] instanceof JSObject js && js.isFunction()) {
                this.conditionFunc = js;
            }
            return this;
        }
        public JSEffect ignoreAnchor(Object... args) { return this; }
        public JSEffect setOffset(double x, double y, double z) { this.offsetX = x; this.offsetY = y; this.offsetZ = z; return this; }
        public JSEffect setOffset(Object... args) {
            if (args != null && args.length >= 3) {
                this.offsetX = toDouble(args[0], 0.0);
                this.offsetY = toDouble(args[1], 0.0);
                this.offsetZ = toDouble(args[2], 0.0);
            }
            return this;
        }
        public JSEffect setRotation(double x, double y, double z) { this.rotX = x; this.rotY = y; this.rotZ = z; return this; }
        public JSEffect setRotation(Object... args) {
            if (args != null && args.length >= 3) {
                this.rotX = toDouble(args[0], 0.0);
                this.rotY = toDouble(args[1], 0.0);
                this.rotZ = toDouble(args[2], 0.0);
            }
            return this;
        }
        public JSEffect setCurve(Object... args) {
            if (args != null && args.length >= 2) {
                this.curveX = toDouble(args[0], 0.0);
                this.curveY = toDouble(args[1], 0.0);
            }
            return this;
        }
        public JSEffect setScale(double s) { this.scale = s; return this; }
        public JSEffect setScale(Object... args) {
            if (args != null && args.length >= 1) {
                this.scale = toDouble(args[0], 1.0);
            }
            return this;
        }

        private static double toDouble(Object o, double def) {
            if (o instanceof Number n) return n.doubleValue();
            if (o != null) {
                try { return Double.parseDouble(String.valueOf(o)); } catch (NumberFormatException ignored) {}
            }
            return def;
        }
        public JSEffect setColor(Object c) { this.color.set(c); return this; }
        public JSEffect setOpacity(double o) { this.opacity = o; return this; }
        public JSEffect setAnchor(String a) { this.anchor.set(a); return this; }
        public JSEffect includeEffects(Object... effects) { return this; }
        public JSEffect add(Object... args) { return this; }
        public JSEffect addBox(Object... args) { return this; }
        public JSEffect addCloud(Object... args) { return this; }
        public JSEffect setCloud(Object... args) { return this; }
        public JSEffect setParticles(Object... args) { return this; }
        public JSEffect setList(Object... args) { return this; }
        public JSResource bindAnimation(String key) { return new JSResource("ANIMATION", key); }
        public void render() { this.rendered = true; }
        public void render(Object... args) { this.rendered = true; }
    }

    public static class JSProperty {
        public final String type;
        public final ColorHolder color = new ColorHolder();
        public final ColorHolder colorGeneric = new ColorHolder();
        public final ColorHolder colorWhip = new ColorHolder();
        public final ColorHolder colorShield = new ColorHolder();
        public final ColorHolder colorAtmosphere = new ColorHolder();
        public final ColorHolder colorEarthCrack = new ColorHolder();
        public final ColorHolder colorLightning = new ColorHolder();
        public final ColorHolder colorForcefield = new ColorHolder();
        public final TextureHolder texture = new TextureHolder();
        public final TextureHolder textureRope = new TextureHolder();
        public final TextureHolder textureRopeBase = new TextureHolder();
        public final TextureHolder textureSmall = new TextureHolder();
        public final TextureHolder textureLarge = new TextureHolder();
        public final TextureHolder textureLights = new TextureHolder();
        public final AnchorHolder anchor = new AnchorHolder();
        public double factor = 0.0;
        public double intensity = 0.0;
        public double opacity = 1.0;
        public double width = 1.0;
        public double length = 1.0;
        public String weaponType;
        public String trailKey;
        public JSObject conditionFunc;
        public JSObject opacityFunc;

        public JSProperty(String type) {
            this.type = type;
        }

        public JSProperty setAnchor(String a) { this.anchor.set(a); return this; }
        public JSProperty setConstellation(Object... args) { return this; }
        public JSProperty setRenderer(Object... args) { return this; }
        public JSProperty setParticles(Object... args) { return this; }
        public JSProperty setCloud(Object... args) { return this; }
        public JSProperty setTrail(Object t) {
            if (t instanceof JSResource r) this.trailKey = r.key;
            else if (t instanceof String s) this.trailKey = s;
            return this;
        }
        public JSProperty setCondition(Object fn) {
            if (fn instanceof JSObject js && js.isFunction()) this.conditionFunc = js;
            return this;
        }
        public JSProperty setOpacity(Object fn) {
            if (fn instanceof JSObject js && js.isFunction()) this.opacityFunc = js;
            else if (fn instanceof Number n) this.opacity = n.doubleValue();
            return this;
        }
        public JSProperty setItems(Object... args) { return this; }
        public JSProperty addOffset(Object... args) { return this; }
        public JSProperty setColor(Object c) { this.color.set(c); return this; }
        public JSProperty setColor(String key, Object c) { this.color.set(c); return this; }
        public JSProperty setShape(Object... args) { return this; }
        public JSProperty setOffset(Object... args) { return this; }
        public JSProperty setRotation(Object... args) { return this; }
        public JSProperty setScale(Object... args) { return this; }
        public JSProperty setFirstPerson(Object... args) { return this; }
        public JSProperty setHeadPart(Object... args) { return this; }
        public JSProperty setArmPart(Object... args) { return this; }
        public JSProperty setHeadModel(Object... args) { return this; }
        public JSProperty setSegmentModel(Object... args) { return this; }
        public JSProperty setArmModel(Object... args) { return this; }
        public JSProperty setTentacles(Object... args) { return this; }
        public JSProperty headModel(Object... args) { return this; }
        public JSProperty segmentModel(Object... args) { return this; }
        public JSProperty setGeneric(Object... args) { return this; }
        public JSProperty setWhip(Object... args) { return this; }
        public JSProperty setShield(Object... args) { return this; }
        public JSProperty setAtmosphere(Object... args) { return this; }
        public JSProperty setForcefield(Object... args) { return this; }
        public JSProperty setWeb(Object... args) { return this; }
        public JSProperty setSpell(Object... args) { return this; }
    }
}
