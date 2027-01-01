package com.fiskmods.heroes.client.pack;

import com.fiskmods.heroes.FiskHeroes;
import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Exposes a cached external HeroPack sound archive (`.zip` or dev directory) as a native MC 1.21.1
 * {@link PackResources} under its own namespace, automatically rewriting legacy 1.7.10 {@code sounds.json}
 * entries to lowercase + namespaced format and serving `.ogg` files case-insensitively.
 */
public class HeroPackSoundResources implements PackResources {
    private static final Gson GSON = new GsonBuilder().create();
    private static final Pattern MULTI_COMMA = Pattern.compile(",\\s*,+");
    private static final Pattern TRAILING_COMMA = Pattern.compile(",(\\s*[}\\]])");

    private final PackLocationInfo locationInfo;
    private final String domain;
    private final Path sourcePath;
    private final boolean isZip;
    private final Map<String, ZipEntry> zipEntriesLower = new HashMap<>();
    private final Map<String, Path> dirFilesLower = new HashMap<>();
    private ZipFile zipFile;
    private byte[] rewrittenSoundsJson;

    public HeroPackSoundResources(PackLocationInfo locationInfo, String domain, Path sourcePath) {
        this.locationInfo = locationInfo;
        this.domain = domain.toLowerCase(Locale.ROOT);
        this.sourcePath = sourcePath;
        this.isZip = Files.isRegularFile(sourcePath);
        index();
    }

    private void index() {
        try {
            if (isZip) {
                this.zipFile = new ZipFile(sourcePath.toFile());
                Enumeration<? extends ZipEntry> en = zipFile.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    if (e.isDirectory()) continue;
                    String rel = normalizeSoundPath(e.getName());
                    if (rel.isEmpty()) continue;
                    zipEntriesLower.put(rel, e);
                }
                ZipEntry sj = zipEntriesLower.get("sounds.json");
                if (sj != null) {
                    try (InputStream is = zipFile.getInputStream(sj)) {
                        String raw = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                        this.rewrittenSoundsJson = rewriteSoundsJsonFor1211(domain, raw).getBytes(StandardCharsets.UTF_8);
                    }
                }
            } else if (Files.isDirectory(sourcePath)) {
                try (Stream<Path> walk = Files.walk(sourcePath)) {
                    for (Path f : walk.filter(Files::isRegularFile).toList()) {
                        String rel = normalizeSoundPath(sourcePath.relativize(f).toString());
                        if (rel.isEmpty()) continue;
                        dirFilesLower.put(rel, f);
                    }
                }
                Path sj = dirFilesLower.get("sounds.json");
                if (sj != null && Files.isRegularFile(sj)) {
                    String raw = Files.readString(sj, StandardCharsets.UTF_8);
                    this.rewrittenSoundsJson = rewriteSoundsJsonFor1211(domain, raw).getBytes(StandardCharsets.UTF_8);
                }
            }
        } catch (IOException ex) {
            FiskHeroes.LOGGER.warn("Failed indexing HeroPack sounds for {}: {}", domain, ex.getMessage());
        }
    }

    private static String normalizeSoundPath(String raw) {
        String p = raw.replace('\\', '/').toLowerCase(Locale.ROOT);
        while (p.startsWith("/")) p = p.substring(1);
        return p;
    }

    /**
     * Rewrites a legacy 1.7.10 {@code sounds.json} into MC 1.21.1 strict format:
     * lowercases event keys and sound paths, and prepends {@code domain:} to un-namespaced sound paths.
     */
    public static String rewriteSoundsJsonFor1211(String domain, String rawJson) {
        if (rawJson == null || rawJson.isBlank()) return "{}";
        String ns = domain.toLowerCase(Locale.ROOT);
        try {
            String stripped = rawJson;
            if (!stripped.isEmpty() && stripped.charAt(0) == '\uFEFF') {
                stripped = stripped.substring(1);
            }
            stripped = MULTI_COMMA.matcher(stripped).replaceAll(",");
            stripped = TRAILING_COMMA.matcher(stripped).replaceAll("$1");
            JsonReader jr = new JsonReader(new StringReader(stripped));
            jr.setLenient(true);
            JsonElement rootEl = JsonParser.parseReader(jr);
            if (rootEl == null || !rootEl.isJsonObject()) return "{}";
            JsonObject out = new JsonObject();
            for (Map.Entry<String, JsonElement> e : rootEl.getAsJsonObject().entrySet()) {
                if (e.getKey() == null || !e.getValue().isJsonObject()) continue;
                String eventKey = e.getKey().trim().toLowerCase(Locale.ROOT);
                if (!ResourceLocation.isValidPath(eventKey)) continue;
                JsonObject evObj = e.getValue().getAsJsonObject().deepCopy();
                if (evObj.has("sounds") && evObj.get("sounds").isJsonArray()) {
                    JsonArray rewrittenSounds = new JsonArray();
                    for (JsonElement se : evObj.getAsJsonArray("sounds")) {
                        if (se.isJsonPrimitive() && se.getAsJsonPrimitive().isString()) {
                            String rewritten = rewriteSoundPath(ns, se.getAsString());
                            if (ResourceLocation.tryParse(rewritten) != null) {
                                rewrittenSounds.add(rewritten);
                            }
                        } else if (se.isJsonObject()) {
                            JsonObject so = se.getAsJsonObject().deepCopy();
                            if (so.has("name") && so.get("name").isJsonPrimitive()) {
                                String rewritten = rewriteSoundPath(ns, so.get("name").getAsString());
                                if (ResourceLocation.tryParse(rewritten) != null) {
                                    so.addProperty("name", rewritten);
                                    rewrittenSounds.add(so);
                                }
                            }
                        }
                    }
                    evObj.add("sounds", rewrittenSounds);
                }
                out.add(eventKey, evObj);
            }
            return GSON.toJson(out);
        } catch (Throwable t) {
            FiskHeroes.LOGGER.warn("Failed rewriting sounds.json for {}: {}", ns, t.getMessage());
            return "{}";
        }
    }

    private static String rewriteSoundPath(String domain, String raw) {
        String s = raw.trim().replace('\\', '/').toLowerCase(Locale.ROOT);
        while (s.startsWith("/")) s = s.substring(1);
        if (s.endsWith(".ogg")) s = s.substring(0, s.length() - 4);
        if (!s.contains(":")) {
            s = domain + ":" + s;
        }
        return s;
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... elements) {
        return null;
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType packType, ResourceLocation location) {
        if (packType != PackType.CLIENT_RESOURCES) return null;
        if (!domain.equals(location.getNamespace().toLowerCase(Locale.ROOT))) return null;
        String rel = location.getPath().toLowerCase(Locale.ROOT);
        if ("sounds.json".equals(rel) && rewrittenSoundsJson != null) {
            byte[] data = rewrittenSoundsJson;
            return () -> new ByteArrayInputStream(data);
        }
        if (isZip) {
            ZipEntry entry = zipEntriesLower.get(rel);
            if (entry == null || zipFile == null) return null;
            return () -> {
                synchronized (zipFile) {
                    try (InputStream is = zipFile.getInputStream(entry)) {
                        return new ByteArrayInputStream(is.readAllBytes());
                    }
                }
            };
        } else {
            Path p = dirFilesLower.get(rel);
            if (p == null || !Files.isRegularFile(p)) return null;
            return IoSupplier.create(p);
        }
    }

    @Override
    public void listResources(PackType packType, String namespace, String path, ResourceOutput resourceOutput) {
        if (packType != PackType.CLIENT_RESOURCES) return;
        if (!domain.equals(namespace.toLowerCase(Locale.ROOT))) return;
        String normPath = path.toLowerCase(Locale.ROOT);
        if (!normPath.endsWith("/") && !normPath.isEmpty()) normPath += "/";

        Set<String> keys = isZip ? zipEntriesLower.keySet() : dirFilesLower.keySet();
        for (String rel : keys) {
            if (!normPath.isEmpty() && !rel.startsWith(normPath)) continue;
            if (rel.contains("..") || rel.endsWith("/")) continue;
            ResourceLocation loc = ResourceLocation.tryBuild(domain, rel);
            if (loc == null) continue;
            IoSupplier<InputStream> sup = getResource(packType, loc);
            if (sup != null) {
                resourceOutput.accept(loc, sup);
            }
        }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? Set.of(domain) : Collections.emptySet();
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T getMetadataSection(MetadataSectionSerializer<T> deserializer) {
        if (deserializer == PackMetadataSection.TYPE) {
            int version = SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES);
            return (T) new PackMetadataSection(Component.literal("FiskHeroes HeroPack Sounds: " + domain), version);
        }
        return null;
    }

    @Override
    public PackLocationInfo location() {
        return locationInfo;
    }

    @Override
    public void close() {
        if (zipFile != null) {
            try {
                zipFile.close();
            } catch (IOException ignored) {}
            zipFile = null;
        }
    }
}
