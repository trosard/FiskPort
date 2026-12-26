package com.fiskmods.heroes.common.animation;

import com.fiskmods.fsk.Compiler;
import com.fiskmods.fsk.Script;
import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.animation.FskModelRunner;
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

    public synchronized int loadAll() {
        compiled.clear();
        rawSources.clear();
        errors.clear();
        try {
            FskModelRunner.clearCache();
        } catch (Throwable ignored) {
            // Safe when running headless server / JUnit without client classes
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
                        List<String> inputKeys = new ArrayList<>();
                        if (inputsEl.isJsonArray()) {
                            for (JsonElement el : inputsEl.getAsJsonArray()) {
                                if (el != null && el.isJsonPrimitive()) {
                                    inputKeys.add(el.getAsString());
                                }
                            }
                        } else if (inputsEl.isJsonObject()) {
                            // Sequenced animation map: {"0": "domain:part1", "1": "domain:part2"}
                            Map<Double, String> ordered = new TreeMap<>();
                            List<String> unordered = new ArrayList<>();
                            for (Map.Entry<String, JsonElement> ie : inputsEl.getAsJsonObject().entrySet()) {
                                if (ie.getValue() != null && ie.getValue().isJsonPrimitive()) {
                                    try {
                                        ordered.put(Double.parseDouble(ie.getKey()), ie.getValue().getAsString());
                                    } catch (NumberFormatException nfe) {
                                        unordered.add(ie.getValue().getAsString());
                                    }
                                }
                            }
                            inputKeys.addAll(ordered.values());
                            inputKeys.addAll(unordered);
                        }
                        if (!inputKeys.isEmpty()) {
                            // Check optional "sequence" timing block (maps stage index/key -> [start, end] or weight)
                            Map<Integer, double[]> seqWindows = new LinkedHashMap<>();
                            if (seqEl != null && seqEl.isJsonArray()) {
                                JsonArray seqArr = seqEl.getAsJsonArray();
                                double cursor = 0.0;
                                double total = 0.0;
                                for (JsonElement se : seqArr) {
                                    if (se != null && se.isJsonPrimitive() && se.getAsJsonPrimitive().isNumber()) {
                                        total += Math.max(0.0, se.getAsDouble());
                                    }
                                }
                                if (total > 0.0) {
                                    for (int i = 0; i < seqArr.size(); i++) {
                                        JsonElement se = seqArr.get(i);
                                        if (se != null && se.isJsonPrimitive() && se.getAsJsonPrimitive().isNumber()) {
                                            double w = Math.max(0.0, se.getAsDouble()) / total;
                                            seqWindows.put(i, new double[]{cursor, cursor + w});
                                            cursor += w;
                                        }
                                    }
                                }
                            } else if (seqEl != null && seqEl.isJsonObject()) {
                                for (Map.Entry<String, JsonElement> se : seqEl.getAsJsonObject().entrySet()) {
                                    try {
                                        int idx = Integer.parseInt(se.getKey());
                                        if (se.getValue().isJsonArray()) {
                                            JsonArray arr = se.getValue().getAsJsonArray();
                                            if (arr.size() >= 2) {
                                                seqWindows.put(idx, new double[]{arr.get(0).getAsDouble(), arr.get(1).getAsDouble()});
                                            }
                                        }
                                    } catch (NumberFormatException ignored) {}
                                }
                            }

                            StringBuilder combined = new StringBuilder();
                            boolean hasWindows = !seqWindows.isEmpty();
                            if (hasWindows) {
                                combined.append("{_seq_orig_data} = {data}\n");
                            }
                            boolean ok = true;
                            for (int i = 0; i < inputKeys.size(); i++) {
                                String rawInp = inputKeys.get(i);
                                String inpKey = normalizeKey(rawInp);
                                String src = rawSources.get(inpKey);
                                if (src == null) {
                                    errors.add(key + ": missing input " + inpKey);
                                    ok = false;
                                    break;
                                }
                                double[] win = seqWindows.get(i);
                                if (win != null && win[1] > win[0]) {
                                    String span = String.format(Locale.ROOT, "%.6f", win[1] - win[0]);
                                    String start = String.format(Locale.ROOT, "%.6f", win[0]);
                                    combined.append("{data} = clamp(({_seq_orig_data} - ").append(start).append(") / ").append(span).append(", 0.0, 1.0)\n");
                                    combined.append(src).append('\n');
                                } else {
                                    if (hasWindows) {
                                        combined.append("{data} = {_seq_orig_data}\n");
                                    }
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
