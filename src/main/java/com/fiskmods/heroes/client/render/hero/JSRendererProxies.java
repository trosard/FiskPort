package com.fiskmods.heroes.client.render.hero;

import com.fiskmods.heroes.client.render.model.TabulaModel;
import com.fiskmods.heroes.client.render.model.TabulaModelRegistry;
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
        public boolean set = false;
        public ColorHolder set(Object rgb) {
            if (rgb instanceof Number n) {
                this.value = n.intValue() & 0xFFFFFF;
                this.set = true;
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
            this.lightsKey = null;
            return this;
        }
        public TextureHolder set(String base, String lights) {
            this.baseKey = base;
            this.lightsKey = lights;
            return this;
        }
    }

    public static final class CubeOffsetRef {
        public final String modelKey;
        public final JSResource modelResource;
        public final String cubeName;
        public final String mirrorCubeName;
        public final double x, y, z;

        public CubeOffsetRef(String modelKey, JSResource modelResource, String cubeName, String mirrorCubeName,
                             double x, double y, double z) {
            this.modelKey = modelKey;
            this.modelResource = modelResource;
            this.cubeName = cubeName;
            this.mirrorCubeName = mirrorCubeName;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    public static class AnchorHolder {
        public String part = "body";
        public double[] offset = new double[]{0.0, 0.0, 0.0};
        public boolean hasOffset = false;
        public boolean ignoreAnchor = false;
        public String cubeModelKey;
        public JSResource cubeModelResource;
        public String cubeName;
        public String mirrorCubeName;
        JSEffect owner;

        private void syncOwner() {
            if (owner != null) {
                owner.anchorHasOffset = this.hasOffset;
                owner.anchorOffsetX = this.offset[0];
                owner.anchorOffsetY = this.offset[1];
                owner.anchorOffsetZ = this.offset[2];
            }
        }

        public AnchorHolder set(String part) {
            if (part != null) this.part = part;
            this.offset[0] = 0.0;
            this.offset[1] = 0.0;
            this.offset[2] = 0.0;
            this.hasOffset = false;
            this.cubeModelKey = null;
            this.cubeModelResource = null;
            this.cubeName = null;
            this.mirrorCubeName = null;
            syncOwner();
            return this;
        }
        public AnchorHolder set(String part, Object offset) {
            if (part != null) this.part = part;
            if (offset instanceof CubeOffsetRef ref) {
                this.cubeModelKey = ref.modelKey;
                this.cubeModelResource = ref.modelResource;
                this.cubeName = ref.cubeName;
                this.mirrorCubeName = ref.mirrorCubeName;
                this.offset[0] = ref.x;
                this.offset[1] = ref.y;
                this.offset[2] = ref.z;
                this.hasOffset = true;
            } else {
                this.cubeModelKey = null;
                this.cubeModelResource = null;
                this.cubeName = null;
                this.mirrorCubeName = null;
                double[] arr = toDoubleArray(offset);
                if (arr != null && arr.length >= 3) {
                    this.offset[0] = arr[0];
                    this.offset[1] = arr[1];
                    this.offset[2] = arr[2];
                    this.hasOffset = true;
                }
            }
            syncOwner();
            return this;
        }
        public AnchorHolder ignoreAnchor(boolean ignore) {
            this.ignoreAnchor = ignore;
            return this;
        }
    }

    public record BeamEntry(double ox, double oy, double oz, float sx, float sy,
                            String anchor, double[] firstPerson, boolean hasFirstPerson) {}

    public record LineEntry(double x0, double y0, double z0,
                            double x1, double y1, double z1,
                            float sx, float sy, Long seed) {}

    public static final class EffectSnapshot {
        public final JSEffect source;
        public final String type;
        public final String baseTexKey;
        public final String lightsTexKey;
        public final String anchorPart;
        public final double anchorOffX, anchorOffY, anchorOffZ;
        public final double anchorOffsetX, anchorOffsetY, anchorOffsetZ;
        public final boolean anchorHasOffset;
        public final boolean ignoreAnchor;
        public final String anchorCubeModelKey;
        public final JSResource anchorCubeModelResource;
        public final String anchorCubeName;
        public final String anchorMirrorCubeName;
        public final JSResource boundAnimation;
        public final int colorRgb;
        public final boolean colorSet;
        public final double opacity;
        public final double unfold;
        public final double shieldUnfold;
        public final double length;
        public final double width;
        public final double rigid;
        public final double scale;
        public final double scaleX, scaleY, scaleZ;
        public final String rotationOrder;
        public final boolean generateMirror;
        public final double extrude;
        public final double rotation;
        public final double progress;
        public final double speed;
        public final double speedScale;
        public final double flutter;
        public final double flare;
        public final double size;
        public final double sizeX;
        public final double sizeY;
        public final double range;
        public final double angle;
        public final double spread;
        public final double alpha;
        public final double thickness;
        public final double offset;
        public final double inset;
        public final int segments;
        public final boolean large;
        public final boolean mirror;
        public final boolean isToggle;
        public final double offsetX, offsetY, offsetZ;
        public final double rotX, rotY, rotZ;
        public final double curveX, curveY;
        public final String side;
        public final String modelKey;
        public final String shapeKey;
        public final String rendererKey;
        public final String iconKey;
        public final JSResource modelResource;
        public final JSResource shapeResource;
        public final JSResource rendererResource;
        public final JSResource capePhysics;
        public final Object mesh;
        public final boolean meshHasMapData;
        public final double meshFlutter, meshFlare, meshUnfold, meshWind;

        public EffectSnapshot(JSEffect eff) {
            this.source = eff;
            this.type = eff.type;
            String bk = eff.texture.baseKey;
            String lk = eff.texture.lightsKey;
            if (bk == null && lk == null && eff.modelResource != null) {
                bk = eff.modelResource.texture.baseKey;
                lk = eff.modelResource.texture.lightsKey;
            }
            this.baseTexKey = bk;
            this.lightsTexKey = lk;
            this.anchorPart = eff.anchor.part;
            this.anchorOffX = eff.anchor.hasOffset ? eff.anchor.offset[0] : eff.anchorOffsetX;
            this.anchorOffY = eff.anchor.hasOffset ? eff.anchor.offset[1] : eff.anchorOffsetY;
            this.anchorOffZ = eff.anchor.hasOffset ? eff.anchor.offset[2] : eff.anchorOffsetZ;
            this.anchorOffsetX = this.anchorOffX;
            this.anchorOffsetY = this.anchorOffY;
            this.anchorOffsetZ = this.anchorOffZ;
            this.anchorHasOffset = eff.anchor.hasOffset || eff.anchorHasOffset;
            this.ignoreAnchor = eff.ignoreAnchor || eff.anchor.ignoreAnchor;
            this.anchorCubeModelKey = eff.anchor.cubeModelKey;
            this.anchorCubeModelResource = eff.anchor.cubeModelResource;
            this.anchorCubeName = eff.anchor.cubeName;
            this.anchorMirrorCubeName = eff.anchor.mirrorCubeName;
            this.boundAnimation = eff.boundAnimation;
            this.colorRgb = eff.color.value;
            this.colorSet = eff.color.set;
            this.opacity = eff.opacity;
            this.unfold = eff.unfold;
            this.shieldUnfold = eff.shieldUnfold;
            this.length = eff.length;
            this.width = eff.width;
            this.rigid = eff.rigid;
            this.scale = eff.scale;
            this.scaleX = eff.scaleX;
            this.scaleY = eff.scaleY;
            this.scaleZ = eff.scaleZ;
            this.rotationOrder = eff.rotationOrder != null ? eff.rotationOrder : "XYZ";
            this.generateMirror = eff.modelResource != null && eff.modelResource.generateMirror;
            this.extrude = eff.extrude;
            this.rotation = eff.rotation;
            this.progress = eff.progress;
            this.speed = eff.speed;
            this.speedScale = eff.speedScale;
            this.flutter = eff.flutter;
            this.flare = eff.flare;
            this.size = eff.size;
            this.sizeX = eff.sizeX;
            this.sizeY = eff.sizeY;
            this.range = eff.range;
            this.angle = eff.angle;
            this.spread = eff.spread;
            this.alpha = eff.alpha;
            this.thickness = eff.thickness;
            this.offset = eff.offset;
            this.inset = eff.inset;
            this.segments = eff.segments;
            this.large = eff.large;
            this.mirror = eff.mirror;
            this.isToggle = eff.isToggle;
            this.offsetX = eff.offsetX;
            this.offsetY = eff.offsetY;
            this.offsetZ = eff.offsetZ;
            this.rotX = eff.rotX;
            this.rotY = eff.rotY;
            this.rotZ = eff.rotZ;
            this.curveX = eff.curveX;
            this.curveY = eff.curveY;
            this.side = eff.side;
            this.modelKey = eff.modelKey;
            this.shapeKey = eff.shapeKey;
            this.rendererResource = eff.rendererResource;
            this.rendererKey = eff.rendererKey != null ? eff.rendererKey
                    : (eff.rendererResource != null
                            ? (eff.rendererResource.key != null ? eff.rendererResource.key : eff.rendererResource.beamKey)
                            : null);
            this.iconKey = eff.iconKey;
            this.modelResource = eff.modelResource;
            this.shapeResource = eff.shapeResource;
            this.capePhysics = eff.capePhysics;
            this.mesh = eff.mesh;
            if (eff.mesh instanceof JSResource mr && mr.hasMapData) {
                this.meshHasMapData = true;
                this.meshFlutter = mr.lastFlutter;
                this.meshFlare = mr.lastFlare;
                this.meshUnfold = mr.lastUnfold;
                this.meshWind = mr.lastWind;
            } else {
                this.meshHasMapData = false;
                this.meshFlutter = 0.0;
                this.meshFlare = 0.0;
                this.meshUnfold = 0.0;
                this.meshWind = 1.0;
            }
        }
    }

    public static class AnimationData {
        public double[] slots = new double[24];
        public boolean[] slotsLoaded = new boolean[24];
        public double singleValue = 0.0;
        public boolean hasSingle = false;

        private void ensureCapacity(int index) {
            if (index >= slots.length && index < 256) {
                int newCap = Math.max(index + 1, slots.length * 2);
                newCap = Math.min(newCap, 256);
                slots = Arrays.copyOf(slots, newCap);
                slotsLoaded = Arrays.copyOf(slotsLoaded, newCap);
            }
        }

        public void load(double v) {
            this.singleValue = v;
            this.slots[0] = v;
            this.slotsLoaded[0] = true;
            this.hasSingle = true;
        }

        public void load(int index, double v) {
            if (index < 0) return;
            ensureCapacity(index);
            if (index < slots.length) {
                slots[index] = v;
                slotsLoaded[index] = true;
                if (index == 0) singleValue = v;
            }
        }

        public boolean isSlotLoaded(int index) {
            return index >= 0 && index < slotsLoaded.length && slotsLoaded[index];
        }

        public void reset() {
            Arrays.fill(slots, 0.0);
            Arrays.fill(slotsLoaded, false);
            singleValue = 0.0;
            hasSingle = false;
        }
    }

    private static double toDouble(Object o, double def) {
        if (o instanceof Number n) return n.doubleValue();
        if (o != null) {
            try { return Double.parseDouble(String.valueOf(o)); } catch (NumberFormatException ignored) {}
        }
        return def;
    }

    private static double[] toDoubleArray(Object obj) {
        if (obj == null) return null;
        if (obj instanceof double[] da) return da;
        if (obj instanceof List<?> list) {
            double[] out = new double[list.size()];
            for (int i = 0; i < list.size(); i++) out[i] = toDouble(list.get(i), 0.0);
            return out;
        }
        if (obj instanceof JSObject js && js.isArray()) {
            Object lenObj = js.getMember("length");
            int len = lenObj instanceof Number n ? n.intValue() : 0;
            double[] out = new double[len];
            for (int i = 0; i < len; i++) out[i] = toDouble(js.getSlot(i), 0.0);
            return out;
        }
        if (obj instanceof Object[] arr) {
            double[] out = new double[arr.length];
            for (int i = 0; i < arr.length; i++) out[i] = toDouble(arr[i], 0.0);
            return out;
        }
        return null;
    }

    private static Object getMapOrJSMember(Object container, String key) {
        if (container instanceof Map<?, ?> map) return map.get(key);
        if (container instanceof JSObject js && js.hasMember(key)) return js.getMember(key);
        return null;
    }

    private static String extractKey(Object arg) {
        if (arg == null) return null;
        if (arg instanceof JSResource r) {
            if (r.key != null) return r.key;
            if (r.textureKey != null) return r.textureKey;
            return r.texture.baseKey;
        }
        if (arg instanceof String s) return s;
        return String.valueOf(arg);
    }

    public static class JSResource {
        public final String type;
        public final String key;
        public final TextureHolder texture = new TextureHolder();
        public double priority = 0.0;
        public JSObject dataFunc;
        public JSObject conditionFunc;
        public JSObject tickHandler;

        public String beamKey;
        public String lineKey;
        public String shapeKey;
        public String textureKey;
        public double offsetX, offsetY, offsetZ;
        public double rotX, rotY, rotZ;
        public double scale = 1.0;

        // Cape physics / mesh data map fields
        public double maxFlare = 0.4;
        public double flareDegree = 1.5;
        public double flareFactor = 1.2;
        public double flareElasticity = 5.0;
        public double flutter = 0.0;
        public double weight = 0.0, flutterSpeed = 1.0, headingAngle = 0.0, idleFlutter = 0.0, restAngle = 0.0, restFlare = 0.0;
        public String slotName;
        public boolean generateMirror = false;
        public boolean hasMapData = false;
        public double lastFlutter = 0.0;
        public double lastFlare = 0.0;
        public double lastUnfold = 0.0;
        public double lastWind = 1.0;

        public final List<String> eventAnimKeys = new ArrayList<>();
        public final List<double[]> beamOffsets = new ArrayList<>();
        public final List<BeamEntry> beamEntries = new ArrayList<>();
        public final List<double[]> lineEntries = new ArrayList<>();
        public final List<LineEntry> boundLines = new ArrayList<>();
        public final List<JSResource> boundShapes = new ArrayList<>();
        public final List<JSResource> boundAnimations = new ArrayList<>();
        public JSResource boundAnimation;
        private List<List<JSResource>> boundOwnerLists;

        public JSResource(String type, String key) {
            this.type = type;
            this.key = key;
        }

        public JSResource setData(Object fnOrMap) {
            if (fnOrMap instanceof JSObject js && js.isFunction()) {
                this.dataFunc = js;
            } else if (fnOrMap instanceof Map<?, ?> || fnOrMap instanceof JSObject) {
                Object fl = getMapOrJSMember(fnOrMap, "flutter");
                Object fr = getMapOrJSMember(fnOrMap, "flare");
                Object uf = getMapOrJSMember(fnOrMap, "unfold");
                Object wd = getMapOrJSMember(fnOrMap, "wind");
                if (fl != null) this.lastFlutter = toDouble(fl, 0.0);
                if (fr != null) this.lastFlare = toDouble(fr, 0.0);
                if (uf != null) this.lastUnfold = toDouble(uf, 0.0);
                if (wd != null) this.lastWind = toDouble(wd, 1.0);
                this.hasMapData = true;
            }
            return this;
        }

        public JSResource setCondition(Object fn) {
            if (fn instanceof JSObject js && js.isFunction()) {
                this.conditionFunc = js;
            }
            return this;
        }

        public JSResource setSlot(Object slot) {
            if (slot != null) {
                this.slotName = String.valueOf(slot).trim().toUpperCase(Locale.ROOT);
            }
            return this;
        }

        public JSResource setPriority(double p) {
            this.priority = p;
            if (this.boundOwnerLists != null) {
                for (List<JSResource> list : this.boundOwnerLists) {
                    list.sort(Comparator.comparingDouble(a -> a.priority));
                }
            }
            return this;
        }

        public JSResource setTickHandler(Object... args) {
            if (args != null && args.length > 0 && args[0] instanceof JSObject js && js.isFunction()) {
                this.tickHandler = js;
            }
            return this;
        }

        public JSResource bindAnimation(Object anim, Object... rest) {
            JSResource animRes = null;
            if (anim instanceof JSResource r && r.key != null) {
                eventAnimKeys.add(r.key);
                animRes = r;
            } else if (anim instanceof String s) {
                eventAnimKeys.add(s);
                animRes = new JSResource("ANIMATION", s);
            }
            if (animRes != null) {
                this.boundAnimations.add(animRes);
                this.boundAnimations.sort(Comparator.comparingDouble(a -> a.priority));
                if (animRes.boundOwnerLists == null) {
                    animRes.boundOwnerLists = new ArrayList<>(1);
                }
                if (!animRes.boundOwnerLists.contains(this.boundAnimations)) {
                    animRes.boundOwnerLists.add(this.boundAnimations);
                }
                this.boundAnimation = animRes;
                return animRes;
            }
            return this;
        }

        public JSResource bindBeam(Object... args) {
            if (args == null || args.length == 0) return this;
            Object first = args[0];
            if (first instanceof String s) {
                this.beamKey = s;
            } else if (first instanceof JSResource r) {
                this.beamKey = r.key != null ? r.key : r.beamKey;
            } else if (first instanceof Map<?, ?> || first instanceof JSObject) {
                double[] off = toDoubleArray(getMapOrJSMember(first, "offset"));
                double[] size = toDoubleArray(getMapOrJSMember(first, "size"));
                double[] fp = toDoubleArray(getMapOrJSMember(first, "firstPerson"));
                Object anchorObj = getMapOrJSMember(first, "anchor");
                String anchorOverride = anchorObj != null ? String.valueOf(anchorObj) : null;
                double ox = off != null && off.length > 0 ? off[0] : 0.0;
                double oy = off != null && off.length > 1 ? off[1] : 0.0;
                double oz = off != null && off.length > 2 ? off[2] : 0.0;
                float sx = size != null && size.length > 0 ? (float) size[0] : 1.0F;
                float sy = size != null && size.length > 1 ? (float) size[1] : sx;
                boolean hasFp = fp != null && fp.length >= 3;
                double[] fpCopy = hasFp ? new double[]{fp[0], fp[1], fp[2]} : null;
                beamOffsets.add(new double[]{ox, oy, oz, sx, sy});
                beamEntries.add(new BeamEntry(ox, oy, oz, sx, sy, anchorOverride, fpCopy, hasFp));
            }
            return this;
        }

        public JSResource bindLine(Object... args) {
            if (args == null || args.length == 0) return this;
            Object first = args[0];
            if (first instanceof String s) {
                this.lineKey = s;
            } else if (first instanceof JSResource r) {
                this.lineKey = r.key != null ? r.key : r.lineKey;
            } else if (first instanceof Map<?, ?> || first instanceof JSObject) {
                double[] start = toDoubleArray(getMapOrJSMember(first, "start"));
                double[] end = toDoubleArray(getMapOrJSMember(first, "end"));
                double[] size = toDoubleArray(getMapOrJSMember(first, "size"));
                double x0 = start != null && start.length > 0 ? start[0] : 0.0;
                double y0 = start != null && start.length > 1 ? start[1] : 0.0;
                double z0 = start != null && start.length > 2 ? start[2] : 0.0;
                double x1 = end != null && end.length > 0 ? end[0] : 0.0;
                double y1 = end != null && end.length > 1 ? end[1] : 0.0;
                double z1 = end != null && end.length > 2 ? end[2] : 0.0;
                double sx = size != null && size.length > 0 ? size[0] : 1.0;
                double sy = size != null && size.length > 1 ? size[1] : sx;
                Object seedObj = getMapOrJSMember(first, "seed");
                Long seed = null;
                if (seedObj instanceof Number n) {
                    seed = n.longValue();
                } else if (seedObj != null) {
                    try {
                        seed = Long.parseLong(String.valueOf(seedObj).trim());
                    } catch (NumberFormatException ignored) {}
                }
                lineEntries.add(new double[]{x0, y0, z0, x1, y1, z1, sx, sy});
                boundLines.add(new LineEntry(x0, y0, z0, x1, y1, z1, (float) sx, (float) sy, seed));
            }
            return this;
        }

        public JSResource bindShape(Object... args) {
            if (args == null || args.length == 0) return this;
            Object first = args[0];
            if (first instanceof JSResource r) {
                this.boundShapes.add(r);
                if (this.shapeKey == null) this.shapeKey = r.key;
            } else if (first instanceof String s) {
                this.shapeKey = s;
            }
            return this;
        }

        public JSResource setOffset(Object... args) {
            if (args != null && args.length >= 3) {
                this.offsetX = toDouble(args[0], 0.0);
                this.offsetY = toDouble(args[1], 0.0);
                this.offsetZ = toDouble(args[2], 0.0);
            } else if (args != null && args.length == 1) {
                double[] arr = toDoubleArray(args[0]);
                if (arr != null && arr.length >= 3) {
                    this.offsetX = arr[0];
                    this.offsetY = arr[1];
                    this.offsetZ = arr[2];
                }
            }
            return this;
        }

        public JSResource setRotation(Object... args) {
            if (args != null && args.length >= 3) {
                this.rotX = toDouble(args[0], 0.0);
                this.rotY = toDouble(args[1], 0.0);
                this.rotZ = toDouble(args[2], 0.0);
            } else if (args != null && args.length == 1) {
                double[] arr = toDoubleArray(args[0]);
                if (arr != null && arr.length >= 3) {
                    this.rotX = arr[0];
                    this.rotY = arr[1];
                    this.rotZ = arr[2];
                }
            }
            return this;
        }

        public JSResource setScale(Object... args) {
            if (args != null && args.length >= 1) {
                this.scale = toDouble(args[0], 1.0);
            }
            return this;
        }

        public JSResource generateAnimation(Object... args) {
            if (args != null && args.length > 0) {
                String k = extractKey(args[0]);
                if (k != null && !k.isEmpty()) eventAnimKeys.add(k);
            }
            return this;
        }

        public JSResource generateMirror(Object... args) {
            this.generateMirror = true;
            return this;
        }

        public JSResource setTexture(Object... args) {
            if (args != null && args.length >= 1 && args[0] != null) {
                String base = String.valueOf(args[0]);
                this.textureKey = base;
                if (args.length >= 2 && args[1] != null) {
                    this.texture.set(base, String.valueOf(args[1]));
                } else {
                    this.texture.set(base);
                }
            }
            return this;
        }

        public CubeOffsetRef getCubeOffset(Object... args) {
            String primary = (args != null && args.length > 0 && args[0] != null) ? String.valueOf(args[0]) : null;
            String mirror = (args != null && args.length > 1 && args[1] != null) ? String.valueOf(args[1]) : primary;
            double x = offsetX, y = offsetY, z = offsetZ;
            if (primary != null && this.key != null && !this.key.isEmpty()) {
                try {
                    TabulaModel tbl = TabulaModelRegistry.INSTANCE.get(this.key);
                    if (tbl != null) {
                        float[] off = tbl.getCubeOffset(primary);
                        x = off[0];
                        y = off[1];
                        z = off[2];
                    }
                } catch (Throwable ignored) {}
            }
            return new CubeOffsetRef(this.key, this, primary, mirror, x, y, z);
        }

        public double getFlutter(JSEntity entity) {
            if (entity == null || !entity.exists()) return flutter > 0.0 ? flutter : 0.1;
            double ticks = entity.ticksExisted() + JSEntity.getRenderPartialTick();
            double mx = entity.motionX();
            double mz = entity.motionZ();
            double speed = Math.min(2.0, Math.sqrt(mx * mx + mz * mz) * 4.0);
            double amp = (flutter > 0.0 ? flutter : 0.08) + speed * 0.12;
            return Math.sin(ticks * 0.28) * amp;
        }

        public double getFlare(JSEntity entity) {
            if (entity == null || !entity.exists()) return Math.min(maxFlare, 0.2);
            double mx = entity.motionX();
            double mz = entity.motionZ();
            double my = entity.motionY();
            double hSpeed = Math.sqrt(mx * mx + mz * mz);
            double raw = Math.max(0.0, hSpeed * flareFactor + Math.max(0.0, -my) * 0.35);
            double degScale = Math.max(0.1, flareDegree) / 1.5;
            double clamped = Math.min(maxFlare > 0.0 ? maxFlare : 1.0, raw * degScale);
            double elastic = Math.max(0.2, flareElasticity / 5.0);
            return Math.min(maxFlare > 0.0 ? maxFlare : 1.0, clamped / Math.sqrt(elastic));
        }

        public double getFlutter(Object entity) {
            return entity instanceof JSEntity je ? getFlutter(je) : 0.1;
        }

        public double getFlare(Object entity) {
            return entity instanceof JSEntity je ? getFlare(je) : 0.2;
        }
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
        public double scaleX = 1.0, scaleY = 1.0, scaleZ = 1.0;
        public String rotationOrder = "XYZ";
        public boolean anchorHasOffset;
        public double anchorOffsetX, anchorOffsetY, anchorOffsetZ;
        public double extrude = 0.0;
        public double rotation = 0.0;
        public double progress = 0.0;
        public double speed = 1.0;
        public double speedScale = 1.0;
        public double flutter = 0.0;
        public double flare = 0.0;
        public double size = 1.0;
        public double sizeX = 1.0;
        public double sizeY = 1.0;
        public double range = 1.0;
        public double angle = 90.0;
        public double spread = 0.0;
        public double alpha = 1.0;
        public double thickness = 1.0;
        public double offset = 0.0;
        public double inset = 0.0;
        public int segments = 8;
        public boolean large = false;
        public boolean mirror = false;
        public boolean isToggle = false;
        public boolean ignoreAnchor = false;
        public boolean rendered = false;
        public List<EffectSnapshot> renderQueueRef;
        public double offsetX, offsetY, offsetZ;
        public double rotX, rotY, rotZ;
        public double curveX, curveY;
        public String side = "RIGHT";
        public Object mesh;
        public String modelKey;
        public String shapeKey;
        public String constellationKey;
        public String rendererKey;
        public String iconKey;
        public String cloudKey;
        public String particlesKey;
        public JSResource modelResource;
        public JSResource boundAnimation;
        public JSResource shapeResource;
        public JSResource rendererResource;
        public JSResource constellationResource;
        public JSResource capePhysics;
        public JSObject conditionFunc;
        public final List<String> listItems = new ArrayList<>();
        public final List<double[]> boxes = new ArrayList<>();
        public final List<JSEffect> includedEffects = new ArrayList<>();

        public JSEffect(String type) {
            this.type = type;
            this.anchor.owner = this;
            if (type != null) {
                switch (type) {
                    case "fiskheroes:lines" -> {
                        this.progress = 1.0;
                        this.anchor.set("rightArm");
                    }
                    case "fiskheroes:booster" -> {
                        this.progress = 1.0;
                        this.sizeX = 2.0;
                        this.sizeY = 4.0;
                        this.size = 4.0;
                        this.flutter = 1.0;
                    }
                    case "fiskheroes:arm_overlay" -> {
                        this.progress = 1.0;
                    }
                    case "fiskheroes:shield" -> {
                        this.unfold = 1.0;
                        this.anchor.set("rightArm");
                    }
                    case "fiskheroes:wings", "fiskheroes:wingsuit" -> {
                        this.unfold = 1.0;
                    }
                    case "fiskheroes:opening_mask" -> {
                        this.progress = 1.0;
                        this.anchor.set("head");
                    }
                    case "fiskheroes:ears", "fiskheroes:antennae" -> {
                        this.anchor.set("head");
                        this.angle = 0.0;
                    }
                    case "fiskheroes:cape" -> {
                        this.width = 14.0;
                    }
                    case "fiskheroes:metal_heat" -> {
                        this.color.value = 0xFFBFFF;
                        this.color.set = true;
                        this.opacity = 1.0;
                    }
                    default -> {}
                }
            }
        }

        public void resetRenderState() {
            this.rendered = false;
        }

        public JSEffect setMesh(Object mesh) { this.mesh = mesh; return this; }

        public JSEffect setModel(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                if (args[0] instanceof JSResource r) {
                    this.modelResource = r;
                    this.modelKey = r.key != null ? r.key : r.textureKey;
                } else {
                    this.modelKey = extractKey(args[0]);
                }
            }
            return this;
        }

        public JSEffect setTexture(Object... args) {
            if (args != null && args.length >= 1) {
                if (args[0] == null) {
                    if (args.length >= 2 && args[1] != null) {
                        this.texture.set(null, String.valueOf(args[1]));
                    } else {
                        this.texture.set(null);
                    }
                } else if (args.length >= 2 && args[1] != null) {
                    this.texture.set(String.valueOf(args[0]), String.valueOf(args[1]));
                } else {
                    this.texture.set(String.valueOf(args[0]));
                }
            }
            return this;
        }

        public JSEffect setShape(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                if (args[0] instanceof JSResource r) {
                    this.shapeResource = r;
                    this.shapeKey = r.key != null ? r.key : r.shapeKey;
                } else {
                    this.shapeKey = extractKey(args[0]);
                }
            }
            return this;
        }

        public JSEffect setConstellation(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                if (args[0] instanceof JSResource r) {
                    this.constellationResource = r;
                    this.constellationKey = r.key;
                } else {
                    this.constellationKey = extractKey(args[0]);
                }
            }
            return this;
        }

        public JSEffect setRenderer(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                if (args[0] instanceof JSResource r) {
                    this.rendererResource = r;
                    this.rendererKey = r.key != null ? r.key : r.beamKey;
                } else {
                    this.rendererKey = extractKey(args[0]);
                }
            }
            return this;
        }

        public JSEffect setIcon(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                this.iconKey = extractKey(args[0]);
            }
            return this;
        }

        public JSEffect setSegments(Object... args) {
            if (args != null && args.length > 0) {
                this.segments = Math.max(1, (int) Math.round(toDouble(args[0], 8.0)));
            }
            return this;
        }

        public JSEffect setExtrude(Object... args) {
            if (args != null && args.length > 0) {
                this.extrude = toDouble(args[0], 0.0);
            }
            return this;
        }

        public JSEffect setYOffset(Object... args) {
            if (args != null && args.length > 0) {
                this.offsetY = toDouble(args[0], 0.0);
            }
            return this;
        }

        public JSEffect setXOffset(Object... args) {
            if (args != null && args.length > 0) {
                this.offsetX = toDouble(args[0], 0.0);
            }
            return this;
        }

        public JSEffect setZOffset(Object... args) {
            if (args != null && args.length > 0) {
                this.offsetZ = toDouble(args[0], 0.0);
            }
            return this;
        }

        public JSEffect setSide(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                this.side = String.valueOf(args[0]).toUpperCase(Locale.ROOT);
            }
            return this;
        }

        public JSEffect setSize(Object... args) {
            if (args != null && args.length >= 2) {
                this.sizeX = toDouble(args[0], 1.0);
                this.sizeY = toDouble(args[1], 1.0);
                this.size = Math.max(this.sizeX, this.sizeY);
            } else if (args != null && args.length == 1) {
                double s = toDouble(args[0], 1.0);
                this.size = s;
                this.sizeX = s;
                this.sizeY = s;
            }
            return this;
        }

        public JSEffect setSpeed(Object... args) {
            if (args != null && args.length > 0) {
                this.speed = toDouble(args[0], 1.0);
            }
            return this;
        }

        public JSEffect setRange(Object... args) {
            if (args != null && args.length > 0) {
                this.range = toDouble(args[0], 1.0);
            }
            return this;
        }

        public JSEffect setAngle(Object... args) {
            if (args != null && args.length > 0) {
                this.angle = toDouble(args[0], 90.0);
            }
            return this;
        }

        public JSEffect setSpread(Object... args) {
            if (args != null && args.length > 0) {
                this.spread = toDouble(args[0], 0.0);
            }
            return this;
        }

        public JSEffect setAlpha(Object... args) {
            if (args != null && args.length > 0) {
                this.alpha = toDouble(args[0], 1.0);
            }
            return this;
        }

        public JSEffect setThickness(Object... args) {
            if (args != null && args.length > 0) {
                this.thickness = toDouble(args[0], 1.0);
            }
            return this;
        }

        public JSEffect setCondition(Object... args) {
            if (args != null && args.length > 0 && args[0] instanceof JSObject js && js.isFunction()) {
                this.conditionFunc = js;
            }
            return this;
        }

        public JSEffect ignoreAnchor(Object... args) {
            this.ignoreAnchor = args == null || args.length == 0 || Boolean.TRUE.equals(args[0]);
            this.anchor.ignoreAnchor(this.ignoreAnchor);
            return this;
        }

        public JSEffect setOffset(double x, double y, double z) { this.offsetX = x; this.offsetY = y; this.offsetZ = z; return this; }
        public JSEffect setOffset(Object... args) {
            if (args != null && args.length >= 3) {
                this.offsetX = toDouble(args[0], 0.0);
                this.offsetY = toDouble(args[1], 0.0);
                this.offsetZ = toDouble(args[2], 0.0);
            } else if (args != null && args.length == 1) {
                double[] arr = toDoubleArray(args[0]);
                if (arr != null && arr.length >= 3) {
                    this.offsetX = arr[0];
                    this.offsetY = arr[1];
                    this.offsetZ = arr[2];
                } else {
                    this.offset = toDouble(args[0], 0.0);
                }
            }
            return this;
        }

        public JSEffect setRotation(double x, double y, double z) { this.rotX = x; this.rotY = y; this.rotZ = z; return this; }
        public JSEffect setRotation(Object... args) {
            if (args != null && args.length >= 3) {
                this.rotX = toDouble(args[0], 0.0);
                this.rotY = toDouble(args[1], 0.0);
                this.rotZ = toDouble(args[2], 0.0);
            } else if (args != null && args.length == 1) {
                double[] arr = toDoubleArray(args[0]);
                if (arr != null && arr.length >= 3) {
                    this.rotX = arr[0];
                    this.rotY = arr[1];
                    this.rotZ = arr[2];
                }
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

        public JSEffect setScale(double s) {
            this.scale = s;
            this.scaleX = s;
            this.scaleY = s;
            this.scaleZ = s;
            return this;
        }
        public JSEffect setScale(Object... args) {
            if (args != null && args.length >= 3) {
                this.scaleX = toDouble(args[0], 1.0);
                this.scaleY = toDouble(args[1], 1.0);
                this.scaleZ = toDouble(args[2], 1.0);
                this.scale = this.scaleX;
            } else if (args != null && args.length == 2) {
                this.scaleX = toDouble(args[0], 1.0);
                this.scaleY = toDouble(args[1], 1.0);
                this.scaleZ = 1.0;
                this.scale = this.scaleX;
            } else if (args != null && args.length == 1) {
                double[] arr = toDoubleArray(args[0]);
                if (arr != null && arr.length >= 3) {
                    this.scaleX = arr[0];
                    this.scaleY = arr[1];
                    this.scaleZ = arr[2];
                    this.scale = this.scaleX;
                } else {
                    double s = toDouble(args[0], 1.0);
                    this.scale = s;
                    this.scaleX = s;
                    this.scaleY = s;
                    this.scaleZ = s;
                }
            }
            return this;
        }

        public JSEffect setRotationOrder(String order) {
            if (order != null && !order.isEmpty()) {
                this.rotationOrder = order.toUpperCase(Locale.ROOT);
            }
            return this;
        }

        public JSEffect setColor(Object c) { this.color.set(c); return this; }
        public JSEffect setOpacity(double o) { this.opacity = o; return this; }
        public JSEffect setOpacity(Object... args) {
            if (args != null && args.length > 0) this.opacity = toDouble(args[0], 1.0);
            return this;
        }
        public JSEffect setAnchor(String a) { this.anchor.set(a); return this; }
        public JSEffect setAnchor(String a, Object offset) { this.anchor.set(a, offset); return this; }
        public JSEffect setPhysics(Object physics) {
            if (physics instanceof JSResource r) this.capePhysics = r;
            return this;
        }

        public JSEffect includeEffects(Object... effects) {
            if (effects != null) {
                for (Object o : effects) {
                    if (o instanceof JSEffect eff) {
                        includedEffects.add(eff);
                    }
                }
            }
            return this;
        }

        public JSEffect add(Object... args) {
            if (args != null) {
                for (Object o : args) {
                    if (o instanceof JSEffect eff) includedEffects.add(eff);
                    else if (o != null) listItems.add(String.valueOf(o));
                }
            }
            return this;
        }

        public JSEffect addBox(Object... args) {
            if (args != null && args.length > 0) {
                double[] box = new double[args.length];
                for (int i = 0; i < args.length; i++) box[i] = toDouble(args[i], 0.0);
                boxes.add(box);
            }
            return this;
        }

        public JSEffect addCloud(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                String k = extractKey(args[0]);
                if (k != null) {
                    this.cloudKey = k;
                    this.listItems.add(k);
                }
            }
            return this;
        }

        public JSEffect setCloud(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                this.cloudKey = extractKey(args[0]);
            }
            return this;
        }

        public JSEffect setParticles(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                this.particlesKey = extractKey(args[0]);
            }
            return this;
        }

        public JSEffect setList(Object... args) {
            listItems.clear();
            if (args != null) {
                for (Object arg : args) {
                    if (arg instanceof List<?> l) {
                        for (Object o : l) if (o != null) listItems.add(String.valueOf(o));
                    } else if (arg instanceof JSObject js && js.isArray()) {
                        Object lenObj = js.getMember("length");
                        int len = lenObj instanceof Number n ? n.intValue() : 0;
                        for (int i = 0; i < len; i++) {
                            Object o = js.getSlot(i);
                            if (o != null) listItems.add(String.valueOf(o));
                        }
                    } else if (arg != null) {
                        listItems.add(String.valueOf(arg));
                    }
                }
            }
            return this;
        }

        public JSResource bindAnimation(String key) {
            JSResource anim = new JSResource("ANIMATION", key);
            this.boundAnimation = anim;
            return anim;
        }
        public JSResource bindAnimation(Object anim) {
            JSResource res = anim instanceof JSResource r ? r : new JSResource("ANIMATION", extractKey(anim));
            this.boundAnimation = res;
            return res;
        }
        public void render() {
            this.rendered = true;
            if (this.renderQueueRef != null) {
                this.renderQueueRef.add(new EffectSnapshot(this));
            }
        }
        public void render(Object... args) {
            render();
        }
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
        public double offsetX, offsetY, offsetZ;
        public double rotX, rotY, rotZ;
        public double scale = 1.0;
        public double segmentLength = 1.8;
        public int segments = 16;
        public int tentaclesCount = 0;
        public boolean firstPerson = false;
        public int slotIndex = 0;
        public boolean firstPersonOnly = false;
        public double fogStrength = 0.0;
        public boolean underwaterOnly = false;
        public String weaponType;
        public String liveryKey;
        public String trailKey;
        public String constellationKey;
        public String rendererKey;
        public String particlesKey;
        public String cloudKey;
        public String shapeKey;
        public String headModelKey;
        public String segmentModelKey;
        public String armModelKey;
        public JSResource headModelResource;
        public JSResource segmentModelResource;
        public JSResource armModelResource;
        public String headPart;
        public String armPart;
        public JSResource constellationResource;
        public JSResource rendererResource;
        public JSObject conditionFunc;
        public JSObject opacityFunc;
        public final List<Object> items = new ArrayList<>();
        public final List<double[]> offsets = new ArrayList<>();
        public final Map<String, double[]> offsetsByType = new LinkedHashMap<>();
        public final List<double[]> tentacles = new ArrayList<>();
        public final List<TentacleSpec> tentacleSpecs = new ArrayList<>();

        public static class TentacleSpec {
            public final double[] offset;
            public final double[] firstPerson;
            public final double[] direction;
            public final String anchor;

            public TentacleSpec(double[] offset, double[] firstPerson, double[] direction, String anchor) {
                this.offset = offset;
                this.firstPerson = firstPerson;
                this.direction = direction;
                this.anchor = anchor;
            }
        }

        public JSProperty(String type) {
            this.type = type;
            if ("fiskheroes:forcefield".equalsIgnoreCase(type)) {
                this.opacity = 0.0;
            }
        }

        public JSProperty setAnchor(String a) { this.anchor.set(a); return this; }

        public JSProperty setConstellation(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                if (args[0] instanceof JSResource r) {
                    this.constellationResource = r;
                    this.constellationKey = r.key;
                } else {
                    this.constellationKey = extractKey(args[0]);
                }
            }
            return this;
        }

        public JSProperty setRenderer(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                if (args[0] instanceof JSResource r) {
                    this.rendererResource = r;
                    this.rendererKey = r.key != null ? r.key : r.beamKey;
                } else {
                    this.rendererKey = extractKey(args[0]);
                }
            }
            return this;
        }

        public JSProperty setParticles(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                this.particlesKey = extractKey(args[0]);
            }
            return this;
        }

        public JSProperty setCloud(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                this.cloudKey = extractKey(args[0]);
            }
            return this;
        }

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

        public JSProperty setItems(Object... args) {
            if (args == null) return this;
            for (Object arg : args) {
                if (arg instanceof List<?> list) {
                    items.addAll(list);
                } else if (arg instanceof JSObject js && js.isArray()) {
                    Object lenObj = js.getMember("length");
                    int len = lenObj instanceof Number n ? n.intValue() : 0;
                    for (int i = 0; i < len; i++) {
                        Object el = js.getSlot(i);
                        if (el != null) items.add(el);
                    }
                } else if (arg != null) {
                    items.add(arg);
                }
            }
            return this;
        }

        public JSProperty addOffset(Object... args) {
            if (args == null || args.length == 0) return this;
            if (args.length >= 4 && args[0] instanceof String wType) {
                double[] off = new double[]{toDouble(args[1], 0.0), toDouble(args[2], 0.0), toDouble(args[3], 0.0)};
                offsets.add(off);
                offsetsByType.put(wType.toUpperCase(Locale.ROOT), off);
            } else if (args.length >= 3) {
                offsets.add(new double[]{toDouble(args[0], 0.0), toDouble(args[1], 0.0), toDouble(args[2], 0.0)});
            } else {
                double[] arr = toDoubleArray(args[0]);
                if (arr != null && arr.length >= 3) offsets.add(arr);
            }
            return this;
        }

        public JSProperty setColor(Object c) {
            this.color.set(c);
            return this;
        }

        public JSProperty setColor(String key, Object c) {
            if (key == null) {
                this.color.set(c);
                return this;
            }
            switch (key.toLowerCase(Locale.ROOT)) {
                case "generic", "default" -> {
                    this.colorGeneric.set(c);
                    this.color.set(c);
                }
                case "whip" -> this.colorWhip.set(c);
                case "shield" -> this.colorShield.set(c);
                case "atmosphere" -> this.colorAtmosphere.set(c);
                case "forcefield" -> {
                    this.colorForcefield.set(c);
                    this.color.set(c);
                }
                case "lightning" -> this.colorLightning.set(c);
                case "earth_crack", "earthcrack" -> this.colorEarthCrack.set(c);
                default -> this.color.set(c);
            }
            return this;
        }

        public JSProperty setShape(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                if (args[0] instanceof Number n) {
                    this.shapeKey = "sphere:" + n.intValue() + (args.length > 1 ? "x" + (int) toDouble(args[1], 18.0) : "");
                } else {
                    this.shapeKey = extractKey(args[0]);
                }
            }
            return this;
        }

        public JSProperty setOffset(Object... args) {
            if (args != null && args.length >= 3) {
                this.offsetX = toDouble(args[0], 0.0);
                this.offsetY = toDouble(args[1], 0.0);
                this.offsetZ = toDouble(args[2], 0.0);
            } else if (args != null && args.length == 1) {
                double[] arr = toDoubleArray(args[0]);
                if (arr != null && arr.length >= 3) {
                    this.offsetX = arr[0];
                    this.offsetY = arr[1];
                    this.offsetZ = arr[2];
                }
            }
            return this;
        }

        public JSProperty setRotation(Object... args) {
            if (args != null && args.length >= 3) {
                this.rotX = toDouble(args[0], 0.0);
                this.rotY = toDouble(args[1], 0.0);
                this.rotZ = toDouble(args[2], 0.0);
            } else if (args != null && args.length == 1) {
                double[] arr = toDoubleArray(args[0]);
                if (arr != null && arr.length >= 3) {
                    this.rotX = arr[0];
                    this.rotY = arr[1];
                    this.rotZ = arr[2];
                }
            }
            return this;
        }

        public JSProperty setScale(Object... args) {
            if (args != null && args.length >= 1) {
                this.scale = toDouble(args[0], 1.0);
            }
            return this;
        }

        public JSProperty setFirstPerson(Object... args) {
            this.firstPerson = args == null || args.length == 0 || Boolean.TRUE.equals(args[0]);
            return this;
        }

        public JSProperty setHeadPart(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) this.headPart = String.valueOf(args[0]);
            return this;
        }

        public JSProperty setArmPart(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) this.armPart = String.valueOf(args[0]);
            return this;
        }

        public JSProperty setHeadModel(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                this.headModelKey = extractKey(args[0]);
                this.headModelResource = args[0] instanceof JSResource r ? r : null;
            }
            return this;
        }

        public JSProperty setSegmentModel(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                this.segmentModelKey = extractKey(args[0]);
                this.segmentModelResource = args[0] instanceof JSResource r ? r : null;
            }
            return this;
        }

        public JSProperty setArmModel(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                this.armModelKey = extractKey(args[0]);
                this.armModelResource = args[0] instanceof JSResource r ? r : null;
            }
            return this;
        }

        public JSProperty setTentacles(Object arg) {
            return setTentaclesInternal(arg);
        }

        public JSProperty setTentacles(Object... args) {
            tentacles.clear();
            tentacleSpecs.clear();
            if (args != null && args.length > 0) {
                if (args.length == 1) {
                    return setTentaclesInternal(args[0]);
                }
                for (Object el : args) {
                    parseTentacleEntry(el);
                }
                this.tentaclesCount = tentacles.size();
            }
            return this;
        }

        private JSProperty setTentaclesInternal(Object first) {
            tentacles.clear();
            tentacleSpecs.clear();
            if (first == null) return this;
            if (first instanceof Number n) {
                this.tentaclesCount = Math.max(0, n.intValue());
            } else if (first instanceof List<?> list) {
                for (Object el : list) parseTentacleEntry(el);
                this.tentaclesCount = tentacles.size();
            } else if (first instanceof JSObject js && js.isArray()) {
                Object lenObj = js.getMember("length");
                int len = lenObj instanceof Number n ? n.intValue() : 0;
                for (int i = 0; i < len; i++) parseTentacleEntry(js.getSlot(i));
                this.tentaclesCount = tentacles.size();
            } else if (first instanceof Map<?, ?> map && map.containsKey("length")) {
                Object lenObj = map.get("length");
                int len = lenObj instanceof Number n ? n.intValue() : 0;
                for (int i = 0; i < len; i++) parseTentacleEntry(map.get(String.valueOf(i)));
                this.tentaclesCount = tentacles.size();
            } else {
                parseTentacleEntry(first);
                this.tentaclesCount = tentacles.size();
            }
            return this;
        }

        private void parseTentacleEntry(Object el) {
            if (el == null) return;
            double[] off = toDoubleArray(getMapOrJSMember(el, "offset"));
            double[] fp = toDoubleArray(getMapOrJSMember(el, "firstPerson"));
            double[] dir = toDoubleArray(getMapOrJSMember(el, "direction"));
            Object anchorObj = getMapOrJSMember(el, "anchor");
            String anchorPart = anchorObj != null ? String.valueOf(anchorObj) : null;
            double ox = off != null && off.length > 0 ? off[0] : 0.0;
            double oy = off != null && off.length > 1 ? off[1] : 0.0;
            double oz = off != null && off.length > 2 ? off[2] : 0.0;
            double dx = dir != null && dir.length > 0 ? dir[0] : 0.0;
            double dy = dir != null && dir.length > 1 ? dir[1] : 0.0;
            double dz = dir != null && dir.length > 2 ? dir[2] : -1.0;
            double[] fpVec = (fp != null && fp.length >= 3) ? new double[]{fp[0], fp[1], fp[2]} : null;
            tentacles.add(new double[]{ox, oy, oz, dx, dy, dz});
            tentacleSpecs.add(new TentacleSpec(new double[]{ox, oy, oz}, fpVec, new double[]{dx, dy, dz}, anchorPart));
        }

        public JSProperty headModel(Object... args) { return setHeadModel(args); }
        public JSProperty segmentModel(Object... args) { return setSegmentModel(args); }

        public JSProperty setGeneric(Object... args) {
            if (args != null && args.length > 0) this.colorGeneric.set(args[0]);
            return this;
        }

        public JSProperty setWhip(Object... args) {
            if (args != null && args.length > 0) this.colorWhip.set(args[0]);
            return this;
        }

        public JSProperty setShield(Object... args) {
            if (args != null && args.length > 0) this.colorShield.set(args[0]);
            return this;
        }

        public JSProperty setAtmosphere(Object... args) {
            if (args != null && args.length > 0) this.colorAtmosphere.set(args[0]);
            return this;
        }

        public JSProperty setForcefield(Object... args) {
            if (args != null && args.length > 0) this.colorForcefield.set(args[0]);
            return this;
        }

        public JSProperty setWeb(Object... args) {
            if (args != null && args.length > 0) this.color.set(args[0]);
            return this;
        }

        public JSProperty setSpell(Object... args) {
            if (args != null && args.length > 0) this.colorGeneric.set(args[0]);
            return this;
        }

        public JSProperty setTexture(Object... args) {
            if (args != null && args.length > 0 && args[0] != null) {
                String k = String.valueOf(args[0]);
                this.liveryKey = k;
                if (args.length >= 2 && args[1] != null) {
                    this.texture.set(k, String.valueOf(args[1]));
                } else {
                    this.texture.set(k);
                }
            }
            return this;
        }
    }
}
