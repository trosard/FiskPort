package com.fiskmods.heroes.client.render.model;

import com.fiskmods.fsk.Script;
import com.fiskmods.fsk.Var;
import com.fiskmods.heroes.client.render.hero.JSRendererProxies;
import com.fiskmods.heroes.common.animation.FskAnimationRegistry;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 1.21.1 Blaze3D loader/renderer for both Tabula v2 ({@code cubes}/{@code cubeGroups}) and
 * Tabula v5 ({@code projVersion: 5}, {@code parts}/{@code boxes}) {@code .tbl} 3D models,
 * with nested named-part lookup and FSK skeletal animation support.
 */
public class TabulaModel {
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);

    public final String id;
    public final int projVersion;
    public final int textureWidth;
    public final int textureHeight;
    public final float scaleX, scaleY, scaleZ;
    private final JsonObject modelJson;

    private ModelPart bakedRoot;
    private ModelPart mirroredRoot;
    private int cubeCount = -1;
    private final List<ModelPart> allBakedParts = new ArrayList<>();
    private final List<ModelPart> mirroredBakedParts = new ArrayList<>();
    private final Map<String, List<ModelPart>> partsByName = new LinkedHashMap<>();
    private final Map<String, float[]> partBaseOffsets = new LinkedHashMap<>();
    private final Map<ModelPart, float[]> partBaseScales = new IdentityHashMap<>();
    private final Map<String, ScriptWithListener> animScriptPool = new ConcurrentHashMap<>();

    private record PartNode(String uniqueName, String baseName, float rotPX, float rotPY, float rotPZ,
                            float scaleX, float scaleY, float scaleZ, List<PartNode> children) {}

    private record OutCmd(String channel, double[] args) {}

    private static final class ScriptWithListener {
        final Script script;
        final List<OutCmd> captured = new ArrayList<>();
        final List<OutCmd> firstPersonCaptured = new ArrayList<>();
        boolean firstPerson = false;

        ScriptWithListener(Script script) {
            this.script = script;
            this.script.addListener((channel, args) -> {
                if ("firstPerson".equals(channel)) {
                    this.firstPerson = args.length > 0 && args[0] != 0.0;
                } else if ("pivot".equals(channel) || "rotate".equals(channel) || "translate".equals(channel)) {
                    if (this.firstPerson) {
                        this.firstPersonCaptured.add(new OutCmd(channel, args.clone()));
                    } else {
                        this.captured.add(new OutCmd(channel, args.clone()));
                    }
                }
            });
        }

        void resetCapture() {
            captured.clear();
            firstPersonCaptured.clear();
            firstPerson = false;
        }
    }

    public TabulaModel(String id, JsonObject modelJson) {
        this.id = id;
        this.modelJson = modelJson;
        this.projVersion = getInt(modelJson, "projVersion", 2);

        boolean isV5 = isV5Json(modelJson);
        if (isV5) {
            this.textureWidth = Math.max(1, getInt(modelJson, "texWidth", getInt(modelJson, "textureWidth", 64)));
            this.textureHeight = Math.max(1, getInt(modelJson, "texHeight", getInt(modelJson, "textureHeight", 64)));
            this.scaleX = getFloat(modelJson, "scaleX", 1.0F);
            this.scaleY = getFloat(modelJson, "scaleY", 1.0F);
            this.scaleZ = getFloat(modelJson, "scaleZ", 1.0F);
        } else {
            this.textureWidth = Math.max(1, getInt(modelJson, "textureWidth", getInt(modelJson, "texWidth", 64)));
            this.textureHeight = Math.max(1, getInt(modelJson, "textureHeight", getInt(modelJson, "texHeight", 64)));
            float[] sc = getFloatArr(modelJson, "scale", new float[]{1.0F, 1.0F, 1.0F});
            this.scaleX = sc[0];
            this.scaleY = sc[1];
            this.scaleZ = sc[2];
        }
    }

    private static boolean isV5Json(JsonObject obj) {
        if (getInt(obj, "projVersion", 0) >= 5) return true;
        return obj.has("parts") && obj.get("parts").isJsonArray();
    }

    public static TabulaModel parseTblBytes(String id, byte[] tblBytes) throws IOException {
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(tblBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if ("model.json".equalsIgnoreCase(entry.getName())) {
                    String json = new String(zis.readAllBytes(), StandardCharsets.UTF_8);
                    JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
                    return new TabulaModel(id, obj);
                }
            }
        }
        throw new IOException("No model.json found inside .tbl archive: " + id);
    }

    public synchronized ModelPart getRoot() {
        if (bakedRoot == null) {
            bakedRoot = bake();
        }
        return bakedRoot;
    }

    public int getCubeCount() {
        if (cubeCount < 0) {
            getRoot();
        }
        return cubeCount;
    }

    public float[] getCubeOffset(String name) {
        getRoot();
        if (name == null || name.isEmpty()) return new float[]{0.0F, 0.0F, 0.0F};
        float[] off = partBaseOffsets.get(name);
        return off != null ? off.clone() : new float[]{0.0F, 0.0F, 0.0F};
    }

    public List<String> getPartNames() {
        getRoot();
        return Collections.unmodifiableList(new ArrayList<>(partsByName.keySet()));
    }

    public List<ModelPart> getPartsByName(String name) {
        getRoot();
        List<ModelPart> list = partsByName.get(name);
        return list != null ? Collections.unmodifiableList(list) : List.of();
    }

    private ModelPart bake() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        int[] counters = new int[]{0, 0}; // [0] = unique part counter, [1] = visible box/cube counter
        List<PartNode> tree = new ArrayList<>();

        buildTree(root, counters, tree, false);

        ModelPart baked = LayerDefinition.create(mesh, textureWidth, textureHeight).bakeRoot();
        this.cubeCount = counters[1];
        this.allBakedParts.clear();
        this.partsByName.clear();
        this.partBaseOffsets.clear();
        this.partBaseScales.clear();
        indexBakedTree(baked, tree, this.allBakedParts, true);
        return baked;
    }

    private synchronized ModelPart getMirroredRoot() {
        getRoot();
        if (mirroredRoot == null) {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            int[] counters = new int[]{0, 0};
            List<PartNode> tree = new ArrayList<>();
            buildTree(root, counters, tree, true);
            mirroredRoot = LayerDefinition.create(mesh, textureWidth, textureHeight).bakeRoot();
            mirroredBakedParts.clear();
            indexBakedTree(mirroredRoot, tree, mirroredBakedParts, false);
        }
        return mirroredRoot;
    }

    private void buildTree(PartDefinition root, int[] counters, List<PartNode> tree, boolean inverted) {
        if (isV5Json(modelJson)) {
            if (modelJson.has("parts") && modelJson.get("parts").isJsonArray()) {
                addV5Parts(root, modelJson.getAsJsonArray("parts"), counters, tree, inverted);
            }
        } else {
            if (modelJson.has("cubes") && modelJson.get("cubes").isJsonArray()) {
                addV2Cubes(root, modelJson.getAsJsonArray("cubes"), counters, tree, inverted);
            }
            if (modelJson.has("cubeGroups") && modelJson.get("cubeGroups").isJsonArray()) {
                addV2Groups(root, modelJson.getAsJsonArray("cubeGroups"), counters, tree, inverted);
            }
        }
    }

    private void indexBakedTree(ModelPart parent, List<PartNode> nodes, List<ModelPart> outList, boolean indexNames) {
        for (PartNode node : nodes) {
            if (!parent.hasChild(node.uniqueName())) continue;
            ModelPart part = parent.getChild(node.uniqueName());
            part.xScale = node.scaleX();
            part.yScale = node.scaleY();
            part.zScale = node.scaleZ();
            outList.add(part);
            if (indexNames) {
                if (node.scaleX() != 1.0F || node.scaleY() != 1.0F || node.scaleZ() != 1.0F) {
                    partBaseScales.put(part, new float[]{node.scaleX(), node.scaleY(), node.scaleZ()});
                }
                if (node.baseName() != null && !node.baseName().isEmpty()) {
                    partsByName.computeIfAbsent(node.baseName(), k -> new ArrayList<>()).add(part);
                    partBaseOffsets.putIfAbsent(node.baseName(), new float[]{node.rotPX(), node.rotPY(), node.rotPZ()});
                }
            }
            if (!node.children().isEmpty()) {
                indexBakedTree(part, node.children(), outList, indexNames);
            }
        }
    }

    // --- Tabula v5 ("parts" / "boxes") ---

    private void addV5Parts(PartDefinition parent, JsonArray parts, int[] counters, List<PartNode> outNodes, boolean inverted) {
        for (JsonElement el : parts) {
            if (!el.isJsonObject()) continue;
            JsonObject p = el.getAsJsonObject();

            String baseName = getString(p, "name", "part");
            String uniqueName = (baseName.isEmpty() ? "part" : baseName) + "_" + (counters[0]++);

            int pTexOffX = getInt(p, "texOffX", 0);
            int pTexOffY = getInt(p, "texOffY", 0);
            float rotPX = getFloat(p, "rotPX", 0.0F);
            float rotPY = getFloat(p, "rotPY", 0.0F);
            float rotPZ = getFloat(p, "rotPZ", 0.0F);
            float rotAX = getFloat(p, "rotAX", 0.0F);
            float rotAY = getFloat(p, "rotAY", 0.0F);
            float rotAZ = getFloat(p, "rotAZ", 0.0F);
            boolean mirror = getBoolean(p, "mirror", false);
            boolean showModel = getBoolean(p, "showModel", true);

            if (inverted) {
                rotPX = -rotPX;
                rotAY = -rotAY;
                rotAZ = -rotAZ;
                mirror = !mirror;
            }

            CubeListBuilder builder = CubeListBuilder.create();
            if (showModel && p.has("boxes") && p.get("boxes").isJsonArray()) {
                for (JsonElement be : p.getAsJsonArray("boxes")) {
                    if (!be.isJsonObject()) continue;
                    JsonObject box = be.getAsJsonObject();
                    int bTexOffX = pTexOffX + getInt(box, "texOffX", 0);
                    int bTexOffY = pTexOffY + getInt(box, "texOffY", 0);
                    float posX = getFloat(box, "posX", 0.0F);
                    float posY = getFloat(box, "posY", 0.0F);
                    float posZ = getFloat(box, "posZ", 0.0F);
                    float dimX = getFloat(box, "dimX", 1.0F);
                    float dimY = getFloat(box, "dimY", 1.0F);
                    float dimZ = getFloat(box, "dimZ", 1.0F);
                    float expandX = getFloat(box, "expandX", 0.0F);
                    float expandY = getFloat(box, "expandY", 0.0F);
                    float expandZ = getFloat(box, "expandZ", 0.0F);

                    if (inverted) {
                        posX = -(dimX + posX);
                    }

                    builder.texOffs(bTexOffX, bTexOffY).mirror(mirror)
                            .addBox(posX, posY, posZ, dimX, dimY, dimZ, new CubeDeformation(expandX, expandY, expandZ));
                    counters[1]++;
                }
            }

            PartPose pose = PartPose.offsetAndRotation(
                    rotPX, rotPY, rotPZ,
                    rotAX * DEG_TO_RAD, rotAY * DEG_TO_RAD, rotAZ * DEG_TO_RAD
            );
            PartDefinition child = parent.addOrReplaceChild(uniqueName, builder, pose);

            List<PartNode> childNodes = new ArrayList<>();
            if (showModel && p.has("children") && p.get("children").isJsonArray()) {
                addV5Parts(child, p.getAsJsonArray("children"), counters, childNodes, inverted);
            }
            outNodes.add(new PartNode(uniqueName, baseName, rotPX, rotPY, rotPZ, 1.0F, 1.0F, 1.0F, childNodes));
        }
    }

    // --- Tabula v2 ("cubes" / "cubeGroups") ---

    private void addV2Groups(PartDefinition parent, JsonArray groups, int[] counters, List<PartNode> outNodes, boolean inverted) {
        for (JsonElement el : groups) {
            if (!el.isJsonObject()) continue;
            JsonObject g = el.getAsJsonObject();
            if (g.has("cubes") && g.get("cubes").isJsonArray()) {
                addV2Cubes(parent, g.getAsJsonArray("cubes"), counters, outNodes, inverted);
            }
            if (g.has("cubeGroups") && g.get("cubeGroups").isJsonArray()) {
                addV2Groups(parent, g.getAsJsonArray("cubeGroups"), counters, outNodes, inverted);
            }
        }
    }

    private void addV2Cubes(PartDefinition parent, JsonArray cubes, int[] counters, List<PartNode> outNodes, boolean inverted) {
        for (JsonElement el : cubes) {
            if (!el.isJsonObject()) continue;
            JsonObject c = el.getAsJsonObject();
            String baseName = getString(c, "name", "cube");
            String uniqueName = (baseName.isEmpty() ? "cube" : baseName) + "_" + (counters[0]++);

            float[] dims = getFloatArr(c, "dimensions", new float[]{1, 1, 1});
            float[] pos = getFloatArr(c, "position", new float[]{0, 0, 0});
            float[] off = getFloatArr(c, "offset", new float[]{0, 0, 0});
            float[] rot = getFloatArr(c, "rotation", new float[]{0, 0, 0});
            float[] sc = getFloatArr(c, "scale", new float[]{1.0F, 1.0F, 1.0F});
            int[] txOff = getIntArr(c, "txOffset", new int[]{0, 0});
            boolean txMirror = getBoolean(c, "txMirror", false);
            float mcScale = getFloat(c, "mcScale", 0.0F);
            boolean hidden = getBoolean(c, "hidden", false);

            if (inverted) {
                off[0] = -(dims[0] + off[0]);
                pos[0] = -pos[0];
                rot[1] = -rot[1];
                rot[2] = -rot[2];
                txMirror = !txMirror;
            }

            CubeListBuilder builder = CubeListBuilder.create();
            if (!hidden) {
                builder.texOffs(txOff[0], txOff[1]).mirror(txMirror)
                        .addBox(off[0], off[1], off[2], dims[0], dims[1], dims[2], new CubeDeformation(mcScale));
                counters[1]++;
            }
            PartPose pose = PartPose.offsetAndRotation(
                    pos[0], pos[1], pos[2],
                    rot[0] * DEG_TO_RAD, rot[1] * DEG_TO_RAD, rot[2] * DEG_TO_RAD
            );
            PartDefinition child = parent.addOrReplaceChild(uniqueName, builder, pose);

            List<PartNode> childNodes = new ArrayList<>();
            if (c.has("children") && c.get("children").isJsonArray()) {
                addV2Cubes(child, c.getAsJsonArray("children"), counters, childNodes, inverted);
            }
            outNodes.add(new PartNode(uniqueName, baseName, pos[0], pos[1], pos[2], sc[0], sc[1], sc[2], childNodes));
        }
    }

    // --- Animation & Rendering ---

    public void resetPose() {
        getRoot();
        for (ModelPart part : allBakedParts) {
            part.resetPose();
            part.visible = true;
            float[] sc = partBaseScales.get(part);
            if (sc != null) {
                part.xScale = sc[0];
                part.yScale = sc[1];
                part.zScale = sc[2];
            }
        }
    }

    public void clearAnimationCache() {
        animScriptPool.clear();
    }

    private ScriptWithListener getPooledScript(String animKey) {
        return animScriptPool.computeIfAbsent(animKey, k -> {
            Script s = FskAnimationRegistry.INSTANCE.createFresh(k);
            return s != null ? new ScriptWithListener(s) : null;
        });
    }

    /**
     * Evaluates an FSK animation script (e.g. {@code sabri:mjolnir}, {@code jmctheroes:pose/stormbreaker})
     * against this model's named {@link ModelPart}s ({@code <name>_posX/Y/Z}, {@code <name>_rotX/Y/Z}).
     */
    public void applyFskAnimation(String animKey, double[] slots, double singleValue, float ticks) {
        if (animKey == null || animKey.isEmpty()) return;
        getRoot();
        if (partsByName.isEmpty()) return;

        ScriptWithListener entry = getPooledScript(animKey);
        if (entry == null) return;

        synchronized (entry) {
            entry.resetCapture();
            Script script = entry.script;
            Map<String, Var> vars = new HashMap<>();
            script.assign("ticks", ticks);
            script.assign("data", singleValue);
            if (slots != null) {
                for (int i = 0; i < slots.length; i++) {
                    script.assign("data_" + i, slots[i]);
                }
            }

            runPartScript(script, vars);
        }
    }

    /**
     * Kinematics-aware FSK animation overload matching {@code FskModelRunner} bindings
     * ({@code limbSwing}, {@code limbSwingAmount}, {@code yaw}, {@code pitch}, {@code bodyYaw},
     * {@code motX/Y/Z}, {@code vel}, {@code lookX/Y/Z}, {@code ticks}, {@code data}, {@code data_0..N})
     * and applying captured {@code out "pivot"}, {@code out "rotate"}, and {@code out "translate"}
     * commands onto {@code poseStack}.
     */
    public void applyFskAnimation(String animKey, JSRendererProxies.AnimationData data, LivingEntity entity,
                                  float partialTick, float limbSwing, float limbSwingAmount, PoseStack poseStack) {
        if (animKey == null || animKey.isEmpty()) return;
        getRoot();

        ScriptWithListener entry = getPooledScript(animKey);
        if (entry == null) return;

        synchronized (entry) {
            entry.resetCapture();
            Script script = entry.script;

            float entityScale = 1.0F;
            double mx = 0.0, my = 0.0, mz = 0.0;
            float pitch = 0.0F, yaw = 0.0F, bodyYaw = 0.0F;
            double lookX = 0.0, lookY = 0.0, lookZ = 0.0;
            float ticks = partialTick;

            if (entity != null) {
                mx = entity.getX() - entity.xo;
                my = entity.getY() - entity.yo;
                mz = entity.getZ() - entity.zo;
                Vec3 dm = entity.getDeltaMovement();
                if (mx * mx + my * my + mz * mz < 1e-6 && dm.lengthSqr() > 1e-6) {
                    mx = dm.x;
                    my = dm.y;
                    mz = dm.z;
                }
                Vec3 look = entity.getViewVector(partialTick);
                lookX = look.x;
                lookY = look.y;
                lookZ = look.z;
                pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
                yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
                bodyYaw = Mth.lerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
                ticks = entity.tickCount + partialTick;
                try {
                    HeroEntityData hData = entity.getData(ModAttachments.HERO_DATA);
                    if (hData != null) {
                        entityScale = Math.max(0.0625F, hData.getInterpolatedFloat("fiskheroes:scale", partialTick));
                    }
                } catch (Throwable ignored) {}
            }

            script.assign("data", data != null ? data.singleValue : 0.0);
            if (data != null && data.slots != null) {
                for (int i = 0; i < data.slots.length; i++) {
                    script.assign("data_" + i, data.slots[i]);
                }
            }
            script.assign("limbSwing", limbSwing);
            script.assign("limbSwingAmount", limbSwingAmount);
            script.assign("ticks", ticks);
            script.assign("pitch", pitch);
            script.assign("yaw", yaw);
            script.assign("bodyYaw", bodyYaw);
            script.assign("motX", mx);
            script.assign("motY", my);
            script.assign("motZ", mz);
            script.assign("vel", Math.sqrt(mx * mx + my * my + mz * mz));
            script.assign("lookX", lookX);
            script.assign("lookY", lookY);
            script.assign("lookZ", lookZ);

            Map<String, Var> vars = new HashMap<>();
            runPartScript(script, vars);

            if (poseStack != null && !entry.captured.isEmpty()) {
                applyOps(poseStack, entry.captured, entityScale);
            }
        }
    }

    private void runPartScript(Script script, Map<String, Var> vars) {
        // Seed part position/rotation/scale/visibility variables from current pose and record originals for delta application
        Map<String, float[]> originals = new HashMap<>();
        Map<String, Boolean> origVis = new HashMap<>();
        for (Map.Entry<String, List<ModelPart>> e : partsByName.entrySet()) {
            String name = e.getKey();
            ModelPart p = e.getValue().get(0);
            originals.put(name, new float[]{p.x, p.y, p.z, p.xRot, p.yRot, p.zRot, p.xScale, p.yScale, p.zScale});
            origVis.put(name, p.visible);
            vars.put(name + "_posX", script.assign(name + "_posX", p.x));
            vars.put(name + "_posY", script.assign(name + "_posY", p.y));
            vars.put(name + "_posZ", script.assign(name + "_posZ", p.z));
            vars.put(name + "_rotX", script.assign(name + "_rotX", p.xRot));
            vars.put(name + "_rotY", script.assign(name + "_rotY", p.yRot));
            vars.put(name + "_rotZ", script.assign(name + "_rotZ", p.zRot));
            vars.put(name + "_scaleX", script.assign(name + "_scaleX", p.xScale));
            vars.put(name + "_scaleY", script.assign(name + "_scaleY", p.yScale));
            vars.put(name + "_scaleZ", script.assign(name + "_scaleZ", p.zScale));
            vars.put(name + "_visible", script.assign(name + "_visible", p.visible ? 1.0 : 0.0));
            vars.put(name + "_showModel", script.assign(name + "_showModel", p.visible ? 1.0 : 0.0));
        }

        try {
            script.run();
        } catch (Throwable ignored) {
            return;
        }

        // Apply only non-zero deltas for variables actually referenced by the script
        for (Map.Entry<String, List<ModelPart>> e : partsByName.entrySet()) {
            String name = e.getKey();
            float[] orig = originals.get(name);
            boolean baseVis = origVis.getOrDefault(name, true);
            float dx = readDelta(vars, name + "_posX", orig[0]);
            float dy = readDelta(vars, name + "_posY", orig[1]);
            float dz = readDelta(vars, name + "_posZ", orig[2]);
            float drx = readDelta(vars, name + "_rotX", orig[3]);
            float dry = readDelta(vars, name + "_rotY", orig[4]);
            float drz = readDelta(vars, name + "_rotZ", orig[5]);
            float dsx = readDelta(vars, name + "_scaleX", orig[6]);
            float dsy = readDelta(vars, name + "_scaleY", orig[7]);
            float dsz = readDelta(vars, name + "_scaleZ", orig[8]);
            Var visVar = vars.get(name + "_visible");
            Var showVar = vars.get(name + "_showModel");
            boolean newVis = baseVis;
            if (visVar != null && visVar.getAsDouble() != (baseVis ? 1.0 : 0.0)) {
                newVis = visVar.getAsDouble() != 0.0;
            } else if (showVar != null && showVar.getAsDouble() != (baseVis ? 1.0 : 0.0)) {
                newVis = showVar.getAsDouble() != 0.0;
            }
            if (Math.abs(dx) <= 1e-6F && Math.abs(dy) <= 1e-6F && Math.abs(dz) <= 1e-6F
                    && Math.abs(drx) <= 1e-6F && Math.abs(dry) <= 1e-6F && Math.abs(drz) <= 1e-6F
                    && Math.abs(dsx) <= 1e-6F && Math.abs(dsy) <= 1e-6F && Math.abs(dsz) <= 1e-6F
                    && newVis == baseVis) {
                continue;
            }
            for (ModelPart p : e.getValue()) {
                p.x += dx;
                p.y += dy;
                p.z += dz;
                p.xRot += drx;
                p.yRot += dry;
                p.zRot += drz;
                p.xScale += dsx;
                p.yScale += dsy;
                p.zScale += dsz;
                p.visible = newVis;
            }
        }
    }

    private static void applyOps(PoseStack poseStack, List<OutCmd> ops, float scale) {
        if (ops.isEmpty()) return;
        float pivotX = 0.0F, pivotY = 0.0F, pivotZ = 0.0F;
        boolean hasPivot = false;
        for (OutCmd op : ops) {
            switch (op.channel) {
                case "pivot" -> {
                    if (op.args.length >= 3) {
                        pivotX = (float) op.args[0] * 0.6F * scale;
                        pivotY = (float) op.args[1] * 1.8F * scale;
                        pivotZ = (float) op.args[2] * 0.6F * scale;
                        hasPivot = true;
                    }
                }
                case "rotate" -> {
                    if (op.args.length >= 4) {
                        float deg = (float) op.args[0];
                        float ax = (float) op.args[1];
                        float ay = (float) op.args[2];
                        float az = (float) op.args[3];
                        float len = Mth.sqrt(ax * ax + ay * ay + az * az);
                        if (Math.abs(deg) > 0.01F && len > 1e-4F) {
                            if (hasPivot) poseStack.translate(pivotX, pivotY, pivotZ);
                            poseStack.mulPose(new Quaternionf().fromAxisAngleDeg(new Vector3f(ax / len, ay / len, az / len), deg));
                            if (hasPivot) poseStack.translate(-pivotX, -pivotY, -pivotZ);
                        }
                    }
                }
                case "translate" -> {
                    if (op.args.length >= 3) {
                        poseStack.translate((float) op.args[0] * scale, (float) op.args[1] * scale, (float) op.args[2] * scale);
                    }
                }
                default -> {}
            }
        }
    }

    private static float readDelta(Map<String, Var> vars, String key, float orig) {
        Var v = vars.get(key);
        return v != null ? ((float) v.getAsDouble() - orig) : 0.0F;
    }

    public void render(PoseStack poseStack, VertexConsumer vc, int packedLight, int packedOverlay, int color) {
        poseStack.pushPose();
        if (scaleX != 1.0F || scaleY != 1.0F || scaleZ != 1.0F) {
            poseStack.scale(scaleX, scaleY, scaleZ);
        }
        getRoot().render(poseStack, vc, packedLight, packedOverlay, color);
        poseStack.popPose();
    }

    /**
     * Renders a geometrically mirrored copy of this Tabula model matching 1.7.10 {@code TblCube.invert()}
     * / {@code Tbl5Part.invert()} (flips X positions/offsets, negates Y/Z rotations, and toggles UV mirroring)
     * without applying negative scale so backface culling and normals remain outward-facing.
     */
    public void renderMirrored(PoseStack poseStack, VertexConsumer vc, int packedLight, int packedOverlay, int color) {
        ModelPart mRoot = getMirroredRoot();
        int count = Math.min(allBakedParts.size(), mirroredBakedParts.size());
        for (int i = 0; i < count; i++) {
            ModelPart src = allBakedParts.get(i);
            ModelPart dst = mirroredBakedParts.get(i);
            dst.x = -src.x;
            dst.y = src.y;
            dst.z = src.z;
            dst.xRot = src.xRot;
            dst.yRot = -src.yRot;
            dst.zRot = -src.zRot;
            dst.xScale = src.xScale;
            dst.yScale = src.yScale;
            dst.zScale = src.zScale;
            dst.visible = src.visible;
        }
        poseStack.pushPose();
        if (scaleX != 1.0F || scaleY != 1.0F || scaleZ != 1.0F) {
            poseStack.scale(scaleX, scaleY, scaleZ);
        }
        mRoot.render(poseStack, vc, packedLight, packedOverlay, color);
        poseStack.popPose();
    }

    private static String getString(JsonObject o, String k, String def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : def;
    }

    private static boolean getBoolean(JsonObject o, String k, boolean def) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isBoolean()
                ? o.get(k).getAsBoolean() : def;
    }

    private static int getInt(JsonObject o, String k, int def) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isNumber()
                ? o.get(k).getAsInt() : def;
    }

    private static float getFloat(JsonObject o, String k, float def) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isNumber()
                ? o.get(k).getAsFloat() : def;
    }

    private static int[] getIntArr(JsonObject o, String k, int[] def) {
        if (!o.has(k) || !o.get(k).isJsonArray()) return def;
        JsonArray arr = o.getAsJsonArray(k);
        int[] out = def.clone();
        for (int i = 0; i < Math.min(arr.size(), out.length); i++) {
            out[i] = arr.get(i).getAsInt();
        }
        return out;
    }

    private static float[] getFloatArr(JsonObject o, String k, float[] def) {
        if (!o.has(k) || !o.get(k).isJsonArray()) return def;
        JsonArray arr = o.getAsJsonArray(k);
        float[] out = def.clone();
        for (int i = 0; i < Math.min(arr.size(), out.length); i++) {
            out[i] = arr.get(i).getAsFloat();
        }
        return out;
    }
}
