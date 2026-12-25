package com.fiskmods.heroes.client.render.model;

import com.fiskmods.fsk.Script;
import com.fiskmods.fsk.Var;
import com.fiskmods.heroes.common.animation.FskAnimationRegistry;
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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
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
    private int cubeCount = -1;
    private final List<ModelPart> allBakedParts = new ArrayList<>();
    private final Map<String, List<ModelPart>> partsByName = new LinkedHashMap<>();
    private final Map<String, float[]> partBaseOffsets = new LinkedHashMap<>();
    private final Map<String, Script> animScriptPool = new ConcurrentHashMap<>();

    private record PartNode(String uniqueName, String baseName, float rotPX, float rotPY, float rotPZ, List<PartNode> children) {}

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

        if (isV5Json(modelJson)) {
            if (modelJson.has("parts") && modelJson.get("parts").isJsonArray()) {
                addV5Parts(root, modelJson.getAsJsonArray("parts"), counters, tree);
            }
        } else {
            if (modelJson.has("cubes") && modelJson.get("cubes").isJsonArray()) {
                addV2Cubes(root, modelJson.getAsJsonArray("cubes"), counters, tree);
            }
            if (modelJson.has("cubeGroups") && modelJson.get("cubeGroups").isJsonArray()) {
                addV2Groups(root, modelJson.getAsJsonArray("cubeGroups"), counters, tree);
            }
        }

        ModelPart baked = LayerDefinition.create(mesh, textureWidth, textureHeight).bakeRoot();
        this.cubeCount = counters[1];
        this.allBakedParts.clear();
        this.partsByName.clear();
        this.partBaseOffsets.clear();
        indexBakedTree(baked, tree);
        return baked;
    }

    private void indexBakedTree(ModelPart parent, List<PartNode> nodes) {
        for (PartNode node : nodes) {
            if (!parent.hasChild(node.uniqueName())) continue;
            ModelPart part = parent.getChild(node.uniqueName());
            allBakedParts.add(part);
            if (node.baseName() != null && !node.baseName().isEmpty()) {
                partsByName.computeIfAbsent(node.baseName(), k -> new ArrayList<>()).add(part);
                partBaseOffsets.putIfAbsent(node.baseName(), new float[]{node.rotPX(), node.rotPY(), node.rotPZ()});
            }
            if (!node.children().isEmpty()) {
                indexBakedTree(part, node.children());
            }
        }
    }

    // --- Tabula v5 ("parts" / "boxes") ---

    private void addV5Parts(PartDefinition parent, JsonArray parts, int[] counters, List<PartNode> outNodes) {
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
                addV5Parts(child, p.getAsJsonArray("children"), counters, childNodes);
            }
            outNodes.add(new PartNode(uniqueName, baseName, rotPX, rotPY, rotPZ, childNodes));
        }
    }

    // --- Tabula v2 ("cubes" / "cubeGroups") ---

    private void addV2Groups(PartDefinition parent, JsonArray groups, int[] counters, List<PartNode> outNodes) {
        for (JsonElement el : groups) {
            if (!el.isJsonObject()) continue;
            JsonObject g = el.getAsJsonObject();
            if (g.has("cubes") && g.get("cubes").isJsonArray()) {
                addV2Cubes(parent, g.getAsJsonArray("cubes"), counters, outNodes);
            }
            if (g.has("cubeGroups") && g.get("cubeGroups").isJsonArray()) {
                addV2Groups(parent, g.getAsJsonArray("cubeGroups"), counters, outNodes);
            }
        }
    }

    private void addV2Cubes(PartDefinition parent, JsonArray cubes, int[] counters, List<PartNode> outNodes) {
        for (JsonElement el : cubes) {
            if (!el.isJsonObject()) continue;
            JsonObject c = el.getAsJsonObject();
            String baseName = getString(c, "name", "cube");
            String uniqueName = (baseName.isEmpty() ? "cube" : baseName) + "_" + (counters[0]++);

            float[] dims = getFloatArr(c, "dimensions", new float[]{1, 1, 1});
            float[] pos = getFloatArr(c, "position", new float[]{0, 0, 0});
            float[] off = getFloatArr(c, "offset", new float[]{0, 0, 0});
            float[] rot = getFloatArr(c, "rotation", new float[]{0, 0, 0});
            int[] txOff = getIntArr(c, "txOffset", new int[]{0, 0});
            boolean txMirror = getBoolean(c, "txMirror", false);
            float mcScale = getFloat(c, "mcScale", 0.0F);
            boolean hidden = getBoolean(c, "hidden", false);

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
                addV2Cubes(child, c.getAsJsonArray("children"), counters, childNodes);
            }
            outNodes.add(new PartNode(uniqueName, baseName, pos[0], pos[1], pos[2], childNodes));
        }
    }

    // --- Animation & Rendering ---

    public void resetPose() {
        getRoot();
        for (ModelPart part : allBakedParts) {
            part.resetPose();
        }
    }

    public void clearAnimationCache() {
        animScriptPool.clear();
    }

    /**
     * Evaluates an FSK animation script (e.g. {@code sabri:mjolnir}, {@code jmctheroes:pose/stormbreaker})
     * against this model's named {@link ModelPart}s ({@code <name>_posX/Y/Z}, {@code <name>_rotX/Y/Z}).
     */
    public void applyFskAnimation(String animKey, double[] slots, double singleValue, float ticks) {
        if (animKey == null || animKey.isEmpty()) return;
        getRoot();
        if (partsByName.isEmpty()) return;

        Script script = animScriptPool.computeIfAbsent(animKey, FskAnimationRegistry.INSTANCE::createFresh);
        if (script == null) return;

        synchronized (script) {
            Map<String, Var> vars = new HashMap<>();
            script.assign("ticks", ticks);
            script.assign("data", singleValue);
            if (slots != null) {
                for (int i = 0; i < slots.length; i++) {
                    script.assign("data_" + i, slots[i]);
                }
            }

            // Seed part position/rotation variables from current pose and record originals for delta application
            Map<String, float[]> originals = new HashMap<>();
            for (Map.Entry<String, List<ModelPart>> e : partsByName.entrySet()) {
                String name = e.getKey();
                ModelPart p = e.getValue().get(0);
                originals.put(name, new float[]{p.x, p.y, p.z, p.xRot, p.yRot, p.zRot});
                vars.put(name + "_posX", script.assign(name + "_posX", p.x));
                vars.put(name + "_posY", script.assign(name + "_posY", p.y));
                vars.put(name + "_posZ", script.assign(name + "_posZ", p.z));
                vars.put(name + "_rotX", script.assign(name + "_rotX", p.xRot));
                vars.put(name + "_rotY", script.assign(name + "_rotY", p.yRot));
                vars.put(name + "_rotZ", script.assign(name + "_rotZ", p.zRot));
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
                float dx = readDelta(vars, name + "_posX", orig[0]);
                float dy = readDelta(vars, name + "_posY", orig[1]);
                float dz = readDelta(vars, name + "_posZ", orig[2]);
                float drx = readDelta(vars, name + "_rotX", orig[3]);
                float dry = readDelta(vars, name + "_rotY", orig[4]);
                float drz = readDelta(vars, name + "_rotZ", orig[5]);
                if (Math.abs(dx) <= 1e-6F && Math.abs(dy) <= 1e-6F && Math.abs(dz) <= 1e-6F
                        && Math.abs(drx) <= 1e-6F && Math.abs(dry) <= 1e-6F && Math.abs(drz) <= 1e-6F) {
                    continue;
                }
                for (ModelPart p : e.getValue()) {
                    p.x += dx;
                    p.y += dy;
                    p.z += dz;
                    p.xRot += drx;
                    p.yRot += dry;
                    p.zRot += drz;
                }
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
