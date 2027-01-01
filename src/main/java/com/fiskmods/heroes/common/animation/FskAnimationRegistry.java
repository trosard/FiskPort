package com.fiskmods.heroes.common.animation;

import com.fiskmods.fsk.Compiler;
import com.fiskmods.fsk.Script;
import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;

import java.io.StringReader;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loads and compiles all FiskHeroes `.fsk` skeletal animation scripts AND compound `.anim.json`
 * animations from ALL domains across both built-in and external HeroPacks (`assets/<domain>/models/animations/**`).
 */
public enum FskAnimationRegistry {
    INSTANCE;

    private final Map<String, Script> compiled = new ConcurrentHashMap<>();
    private final Map<String, String> rawSources = new ConcurrentHashMap<>();
    private final List<String> errors = new ArrayList<>();
    private Runnable clientCacheClearer;

    public void setClientCacheClearer(Runnable clearer) {
        this.clientCacheClearer = clearer;
    }

    public synchronized int loadAll() {
        compiled.clear();
        rawSources.clear();
        errors.clear();
        Runnable clearer = this.clientCacheClearer;
        if (clearer != null) {
            try {
                clearer.run();
            } catch (Throwable ignored) {}
        }

        Map<String, String> animJsons = new LinkedHashMap<>();
        try {
            // Pass 1: collect and compile all .fsk scripts across all packs/domains
            for (HeroPackResourceIndex.IndexedResource res : HeroPackResourceIndex.INSTANCE.list("models/animations/", ".fsk")) {
                String rel = res.relPath().substring("models/animations/".length());
                String key = res.domain() + ":" + rel.substring(0, rel.length() - 4);
                try {
                    String raw = HeroPackResourceIndex.stripBom(res.entry().readString());
                    rawSources.put(key, raw);
                    Script script = Compiler.compile(raw);
                    compiled.put(key, script);
                } catch (Exception ex) {
                    errors.add(key + ": " + ex.getMessage());
                }
            }

            // Collect all .anim.json compound animation manifests across all packs/domains
            for (HeroPackResourceIndex.IndexedResource res : HeroPackResourceIndex.INSTANCE.list("models/animations/", ".anim.json")) {
                String rel = res.relPath().substring("models/animations/".length());
                String key = res.domain() + ":" + rel;
                try {
                    animJsons.put(key, HeroPackResourceIndex.stripBom(res.entry().readString()));
                } catch (Exception ex) {
                    errors.add(key + ": " + ex.getMessage());
                }
            }

            // Pass 2: compile compound .anim.json files by concatenating their input .fsk scripts (cross-domain supported!)
            for (Map.Entry<String, String> e : animJsons.entrySet()) {
                String key = e.getKey();
                try {
                    JsonReader jr = new JsonReader(new StringReader(e.getValue()));
                    jr.setLenient(true);
                    JsonObject obj = JsonParser.parseReader(jr).getAsJsonObject();
                    JsonElement inputsEl = obj.get("inputs");
                    JsonElement seqEl = obj.get("sequence");
                    if (inputsEl != null && !inputsEl.isJsonNull()) {
                        // Parse inputs map: key -> list of .fsk script identifiers (concatenated per input key)
                        Map<String, List<String>> inputsByKey = new LinkedHashMap<>();
                        boolean inputError = false;
                        if (inputsEl.isJsonArray()) {
                            List<String> defList = new ArrayList<>();
                            for (JsonElement el : inputsEl.getAsJsonArray()) {
                                if (el != null && el.isJsonPrimitive()) {
                                    String s = el.getAsString();
                                    if (s.toLowerCase(Locale.ROOT).endsWith(".anim.json")) {
                                        errors.add(key + ": cannot reference anim.json as input: " + s);
                                        inputError = true;
                                        break;
                                    }
                                    defList.add(s);
                                }
                            }
                            if (!defList.isEmpty()) {
                                inputsByKey.put("DEFAULT", defList);
                            }
                        } else if (inputsEl.isJsonObject()) {
                            // Supports string-valued entries {"0": "domain:part1"} and array-valued entries {"A": ["file1", "file2"]}
                            Map<Double, Map.Entry<String, List<String>>> numericOrdered = new TreeMap<>();
                            List<Map.Entry<String, List<String>>> nonNumeric = new ArrayList<>();
                            for (Map.Entry<String, JsonElement> ie : inputsEl.getAsJsonObject().entrySet()) {
                                String inpName = ie.getKey();
                                JsonElement val = ie.getValue();
                                List<String> files = new ArrayList<>();
                                if (val != null && val.isJsonPrimitive()) {
                                    String s = val.getAsString();
                                    if (s.toLowerCase(Locale.ROOT).endsWith(".anim.json")) {
                                        errors.add(key + ": cannot reference anim.json as input: " + s);
                                        inputError = true;
                                        break;
                                    }
                                    files.add(s);
                                } else if (val != null && val.isJsonArray()) {
                                    for (JsonElement fe : val.getAsJsonArray()) {
                                        if (fe != null && fe.isJsonPrimitive()) {
                                            String s = fe.getAsString();
                                            if (s.toLowerCase(Locale.ROOT).endsWith(".anim.json")) {
                                                errors.add(key + ": cannot reference anim.json as input: " + s);
                                                inputError = true;
                                                break;
                                            }
                                            files.add(s);
                                        }
                                    }
                                    if (inputError) break;
                                }
                                if (!files.isEmpty()) {
                                    Map.Entry<String, List<String>> pair = new AbstractMap.SimpleEntry<>(inpName, files);
                                    try {
                                        numericOrdered.put(Double.parseDouble(inpName), pair);
                                    } catch (NumberFormatException nfe) {
                                        nonNumeric.add(pair);
                                    }
                                }
                            }
                            for (Map.Entry<String, List<String>> pair : numericOrdered.values()) {
                                inputsByKey.put(pair.getKey(), pair.getValue());
                            }
                            for (Map.Entry<String, List<String>> pair : nonNumeric) {
                                inputsByKey.put(pair.getKey(), pair.getValue());
                            }
                        }

                        if (!inputError && !inputsByKey.isEmpty()) {
                            // Resolve and concatenate raw .fsk source for each input key
                            Map<String, String> resolvedInputs = new LinkedHashMap<>();
                            boolean ok = true;
                            for (Map.Entry<String, List<String>> inp : inputsByKey.entrySet()) {
                                StringBuilder partSrc = new StringBuilder();
                                for (String rawFile : inp.getValue()) {
                                    String inpKey = normalizeKey(rawFile);
                                    String src = resolveRawSource(inpKey);
                                    if (src == null) {
                                        errors.add(key + ": missing input " + inpKey);
                                        ok = false;
                                        break;
                                    }
                                    partSrc.append(src).append('\n');
                                }
                                if (!ok) break;
                                resolvedInputs.put(inp.getKey(), partSrc.toString());
                            }

                            if (ok) {
                                List<SeqEntry> seqEntries = parseSequenceEntries(seqEl, resolvedInputs);
                                StringBuilder combined = new StringBuilder();
                                if (!seqEntries.isEmpty()) {
                                    // Save originals for every data index referenced by the sequence
                                    Set<Integer> remappedIndices = new LinkedHashSet<>();
                                    for (SeqEntry se : seqEntries) {
                                        if (se.remaps) {
                                            remappedIndices.add(se.index);
                                        }
                                    }
                                    for (int idx : remappedIndices) {
                                        if (idx == 0) {
                                            combined.append("{_seq_orig_data} = {data}\n");
                                        } else {
                                            combined.append("{_seq_orig_data_").append(idx).append("} = {data_").append(idx).append("}\n");
                                        }
                                    }

                                    boolean anyIncluded = false;
                                    for (SeqEntry se : seqEntries) {
                                        String src = resolvedInputs.get(se.inputKey);
                                        if (src == null) {
                                            errors.add(key + ": sequence references unknown input key '" + se.inputKey + "'");
                                            ok = false;
                                            break;
                                        }
                                        // Restore / remap all tracked indices for this sequence entry
                                        for (int idx : remappedIndices) {
                                            if (idx == se.index && se.remaps) {
                                                appendRemap(combined, idx, se.min, se.max);
                                            } else if (idx == 0) {
                                                combined.append("{data} = {_seq_orig_data}\n");
                                                combined.append("{data_0} = {_seq_orig_data}\n");
                                            } else {
                                                combined.append("{data_").append(idx).append("} = {_seq_orig_data_").append(idx).append("}\n");
                                            }
                                        }
                                        combined.append(src).append('\n');
                                        anyIncluded = true;
                                    }
                                    if (!anyIncluded && ok) {
                                        for (String src : resolvedInputs.values()) {
                                            combined.append(src).append('\n');
                                        }
                                    }
                                } else {
                                    for (String src : resolvedInputs.values()) {
                                        combined.append(src).append('\n');
                                    }
                                }

                                if (ok) {
                                    String finalSrc = combined.toString();
                                    Script script = Compiler.compile(finalSrc);
                                    compiled.put(key, script);
                                    rawSources.put(key, finalSrc);
                                    if (key.endsWith(".anim.json")) {
                                        String shortKey = key.substring(0, key.length() - ".anim.json".length());
                                        compiled.put(shortKey, script);
                                    }
                                }
                            }
                        }
                    }
                } catch (Exception ex) {
                    errors.add(key + ": " + ex.getMessage());
                }
            }
        } catch (Exception e) {
            errors.add("FSK scan failed: " + e.getMessage());
            FiskHeroes.LOGGER.warn("Failed loading FSK animations: {}", e.getMessage());
        }

        FiskHeroes.LOGGER.info("Compiled {} FiskHeroes .fsk/.anim.json animation script(s) ({} error(s))",
                compiled.size(), errors.size());
        return compiled.size();
    }

    private record SeqEntry(String inputKey, int index, double min, double max, boolean remaps) {}

    private static List<SeqEntry> parseSequenceEntries(JsonElement seqEl, Map<String, String> resolvedInputs) {
        List<SeqEntry> out = new ArrayList<>();
        if (seqEl == null || seqEl.isJsonNull()) {
            return out;
        }
        if (seqEl.isJsonPrimitive() && seqEl.getAsJsonPrimitive().isString()) {
            String seqKey = seqEl.getAsString();
            if (resolvedInputs.containsKey(seqKey)) {
                out.add(new SeqEntry(seqKey, 0, 0.0, 1.0, false));
            }
            // If "DEFAULT" (or unknown string with no matching key), fall back cleanly to running all inputs
            return out;
        }
        if (seqEl.isJsonArray()) {
            JsonArray arr = seqEl.getAsJsonArray();
            boolean hasObjects = false;
            boolean hasNumbers = false;
            for (JsonElement se : arr) {
                if (se != null && se.isJsonObject()) {
                    hasObjects = true;
                } else if (se != null && se.isJsonPrimitive() && se.getAsJsonPrimitive().isNumber()) {
                    hasNumbers = true;
                }
            }
            if (hasObjects) {
                // 1.7.10 AnimationSequence object-array format:
                // [{"input": "0", "data": {"index": 0, "range": [0.0, 0.4]}}, ...]
                for (JsonElement se : arr) {
                    if (se == null || !se.isJsonObject()) continue;
                    JsonObject so = se.getAsJsonObject();
                    JsonElement inpEl = so.get("input");
                    if (inpEl == null || !inpEl.isJsonPrimitive()) continue;
                    String inpKey = inpEl.getAsString();
                    int index = 0;
                    double min = 0.0;
                    double max = 1.0;
                    JsonElement dataEl = so.get("data");
                    if (dataEl != null && dataEl.isJsonObject()) {
                        JsonObject dataObj = dataEl.getAsJsonObject();
                        JsonElement idxEl = dataObj.get("index");
                        if (idxEl != null && idxEl.isJsonPrimitive() && idxEl.getAsJsonPrimitive().isNumber()) {
                            index = (int) idxEl.getAsDouble();
                        }
                        JsonElement rangeEl = dataObj.get("range");
                        if (rangeEl != null && rangeEl.isJsonArray()) {
                            JsonArray rArr = rangeEl.getAsJsonArray();
                            if (rArr.size() >= 1 && rArr.get(0).isJsonPrimitive()) {
                                min = rArr.get(0).getAsDouble();
                            }
                            if (rArr.size() >= 2 && rArr.get(1).isJsonPrimitive()) {
                                max = rArr.get(1).getAsDouble();
                            }
                        }
                    }
                    boolean remaps = (min != 0.0 || max != 1.0);
                    out.add(new SeqEntry(inpKey, index, min, max, remaps));
                }
                return out;
            }
            if (hasNumbers) {
                // Backwards-compatible numeric weight array: [w0, w1, ...]
                List<String> keys = new ArrayList<>(resolvedInputs.keySet());
                double total = 0.0;
                for (JsonElement se : arr) {
                    if (se != null && se.isJsonPrimitive() && se.getAsJsonPrimitive().isNumber()) {
                        total += Math.max(0.0, se.getAsDouble());
                    }
                }
                if (total > 0.0) {
                    double cursor = 0.0;
                    int count = Math.min(arr.size(), keys.size());
                    for (int i = 0; i < count; i++) {
                        JsonElement se = arr.get(i);
                        if (se != null && se.isJsonPrimitive() && se.getAsJsonPrimitive().isNumber()) {
                            double w = Math.max(0.0, se.getAsDouble()) / total;
                            out.add(new SeqEntry(keys.get(i), 0, cursor, cursor + w, w > 0.0));
                            cursor += w;
                        } else {
                            out.add(new SeqEntry(keys.get(i), 0, 0.0, 1.0, false));
                        }
                    }
                    for (int i = count; i < keys.size(); i++) {
                        out.add(new SeqEntry(keys.get(i), 0, 0.0, 1.0, false));
                    }
                }
                return out;
            }
        } else if (seqEl.isJsonObject()) {
            // Backwards-compatible object map: {"0": [min, max], "1": [min, max]}
            List<String> keys = new ArrayList<>(resolvedInputs.keySet());
            JsonObject seqObj = seqEl.getAsJsonObject();
            Map<Integer, double[]> byIndex = new LinkedHashMap<>();
            Map<String, double[]> byName = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> se : seqObj.entrySet()) {
                if (!se.getValue().isJsonArray()) continue;
                JsonArray arr = se.getValue().getAsJsonArray();
                if (arr.size() < 2) continue;
                double[] win = new double[]{arr.get(0).getAsDouble(), arr.get(1).getAsDouble()};
                if (resolvedInputs.containsKey(se.getKey())) {
                    byName.put(se.getKey(), win);
                }
                try {
                    byIndex.put(Integer.parseInt(se.getKey()), win);
                } catch (NumberFormatException ignored) {}
            }
            for (int i = 0; i < keys.size(); i++) {
                String k = keys.get(i);
                double[] win = byName.containsKey(k) ? byName.get(k) : byIndex.get(i);
                if (win != null && win[1] > win[0]) {
                    out.add(new SeqEntry(k, 0, win[0], win[1], true));
                } else {
                    out.add(new SeqEntry(k, 0, 0.0, 1.0, false));
                }
            }
        }
        return out;
    }

    private static void appendRemap(StringBuilder sb, int index, double min, double max) {
        String origVar = index == 0 ? "{_seq_orig_data}" : "{_seq_orig_data_" + index + "}";
        String expr;
        // Pre-compute into {_seq_tmp} because Script.compileArray expects single-token comma-separated arguments.
        if (max > min) {
            String start = String.format(Locale.ROOT, "%.6f", min);
            String span = String.format(Locale.ROOT, "%.6f", max - min);
            sb.append("{_seq_tmp} = (").append(origVar).append(" - ").append(start).append(") / ").append(span).append('\n');
            expr = "clamp({_seq_tmp}, 0.0, 1.0)";
        } else {
            String threshold = String.format(Locale.ROOT, "%.6f", min);
            sb.append("{_seq_tmp} = ").append(origVar).append(" >= ").append(threshold).append('\n');
            expr = "if({_seq_tmp}, 1.0, 0.0)";
        }
        if (index == 0) {
            sb.append("{data} = ").append(expr).append('\n');
            sb.append("{data_0} = ").append(expr).append('\n');
        } else {
            sb.append("{data_").append(index).append("} = ").append(expr).append('\n');
        }
    }

    public static String normalizeKey(String id) {
        if (id == null) return "";
        String norm = FiskHeroes.namespace(id.trim().toLowerCase(Locale.ROOT).replace('\\', '/'));
        if (norm.endsWith(".fsk")) {
            norm = norm.substring(0, norm.length() - 4);
        }
        return norm;
    }

    public Script get(String id) {
        if (id == null || id.isEmpty()) return null;
        String key = normalizeKey(id);
        Script s = compiled.get(key);
        if (s != null) return s;
        if (!key.endsWith(".anim.json")) {
            return compiled.get(key + ".anim.json");
        }
        return null;
    }

    private String resolveRawSource(String inpKey) {
        String src = rawSources.get(inpKey);
        if (src != null) return src;
        // Legacy FiskHeroes 1.x flight alias compatibility (e.g. fiskheroes:flight/iron_man_hover -> fiskheroes:flight/hover/iron_man)
        int colon = inpKey.indexOf(':');
        if (colon > 0) {
            String domain = inpKey.substring(0, colon);
            String path = inpKey.substring(colon + 1);
            if (path.startsWith("flight/")) {
                String tail = path.substring("flight/".length());
                if (tail.endsWith("_hover")) {
                    String name = tail.substring(0, tail.length() - "_hover".length());
                    if ("flight".equals(name)) name = "default";
                    src = rawSources.get(domain + ":flight/hover/" + name);
                    if (src != null) return src;
                    src = rawSources.get("fiskheroes:flight/hover/" + name);
                    if (src != null) return src;
                } else if (tail.endsWith("_boost")) {
                    String name = tail.substring(0, tail.length() - "_boost".length());
                    if ("flight".equals(name)) name = "default";
                    src = rawSources.get(domain + ":flight/boost/" + name);
                    if (src != null) return src;
                    src = rawSources.get("fiskheroes:flight/boost/" + name);
                    if (src != null) return src;
                }
            }
        }
        return null;
    }

    /** Compiles a fresh independent Script instance (useful when attaching a per-call output listener). */
    public Script createFresh(String id) {
        if (id == null || id.isEmpty()) return null;
        String key = normalizeKey(id);
        String src = rawSources.get(key);
        if (src == null && !key.endsWith(".anim.json")) {
            src = rawSources.get(key + ".anim.json");
        }
        if (src == null) return null;
        try {
            return Compiler.compile(src);
        } catch (Exception e) {
            return null;
        }
    }

    public int size() {
        return compiled.size();
    }

    public int fskScriptCount() {
        int c = 0;
        for (String k : rawSources.keySet()) {
            if (!k.endsWith(".anim.json")) c++;
        }
        return c;
    }

    public List<String> getErrors() {
        return Collections.unmodifiableList(errors);
    }

    public Set<String> getKeys() {
        return Collections.unmodifiableSet(compiled.keySet());
    }
}
