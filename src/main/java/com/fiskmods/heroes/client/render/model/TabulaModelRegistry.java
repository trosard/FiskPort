package com.fiskmods.heroes.client.render.model;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loads all Tabula {@code .tbl} 3D suit models across ALL built-in and external HeroPacks
 * (`assets/<domain>/models/**.tbl`).
 */
public enum TabulaModelRegistry {
    INSTANCE;

    private final Map<String, TabulaModel> models = new ConcurrentHashMap<>();
    private final List<String> errors = new ArrayList<>();

    public synchronized int loadAll() {
        models.clear();
        errors.clear();

        for (HeroPackResourceIndex.IndexedResource res : HeroPackResourceIndex.INSTANCE.list("models/", ".tbl")) {
            String rel = res.relPath().substring("models/".length(), res.relPath().length() - 4);
            String key = res.domain() + ":" + rel;
            try {
                byte[] bytes = res.entry().readBytes();
                TabulaModel model = TabulaModel.parseTblBytes(key, bytes);
                models.put(key, model);
            } catch (Exception ex) {
                errors.add(key + ": " + ex.getMessage());
            }
        }

        FiskHeroes.LOGGER.info("Loaded {} FiskHeroes Tabula (.tbl) model(s) ({} warning(s))", models.size(), errors.size());
        return models.size();
    }

    public TabulaModel get(String rawKey) {
        if (rawKey == null || rawKey.isEmpty()) return null;
        String norm = FiskHeroes.namespace(rawKey.trim().toLowerCase(Locale.ROOT).replace('\\', '/'));
        if (norm.endsWith(".tbl")) {
            norm = norm.substring(0, norm.length() - 4);
        }
        TabulaModel m = models.get(norm);
        if (m != null) return m;

        int colon = norm.indexOf(':');
        String domain = norm.substring(0, colon);
        String p = norm.substring(colon + 1);
        for (String prefix : new String[]{"heroes/", "tabula/", ""}) {
            m = models.get(domain + ":" + prefix + p);
            if (m != null) return m;
        }
        return null;
    }

    public int size() {
        return models.size();
    }

    public List<String> getErrors() {
        return Collections.unmodifiableList(errors);
    }
}
