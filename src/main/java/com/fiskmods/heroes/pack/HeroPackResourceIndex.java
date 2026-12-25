package com.fiskmods.heroes.pack;

import com.fiskmods.heroes.FiskHeroes;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModFileInfo;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Unified, case-insensitive multi-pack resource index covering both the built-in
 * FiskHeroes heropack AND every external `.zip` or unpacked folder in `<gameDir>/fiskheroes/`.
 */
public enum HeroPackResourceIndex {
    INSTANCE;

    public record ExternalPackSource(
            Path path,
            String id,
            String displayName,
            String domain,
            String zipPrefix,
            boolean isZip
    ) {}

    public interface PackEntry {
        byte[] readBytes() throws IOException;
        default String readString() throws IOException {
            return new String(readBytes(), StandardCharsets.UTF_8);
        }
        String originalRelPath();
        boolean isExternal();
    }

    public record IndexedResource(String domain, String relPath, PackEntry entry) {
        public String key() {
            return domain + ":" + relPath;
        }
    }

    public record HeropackMeta(String json, boolean external, String sourceName) {}

    private final List<ExternalPackSource> externalPacks = new ArrayList<>();
    private final List<HeropackMeta> heropackJsons = new ArrayList<>();
    private final Map<String, IndexedResource> assetsByKey = new LinkedHashMap<>();
    private final Set<String> allDomains = new LinkedHashSet<>();
    private final List<ZipFile> openZips = new ArrayList<>();
    private final List<FileSystem> openJarFilesystems = new ArrayList<>();
    private volatile boolean built = false;

    public synchronized void rebuild(Path externalPacksDir) {
        closeOpenArchives();
        externalPacks.clear();
        heropackJsons.clear();
        assetsByKey.clear();
        allDomains.clear();

        // 1. Index built-in mod resources first
        try {
            indexBuiltinClasspath();
        } catch (Throwable t) {
            FiskHeroes.LOGGER.warn("Failed indexing built-in heropack resources: {}", t.getMessage());
        }

        // 2. Discover & index external heropacks in sorted order (external overrides built-in on collision)
        List<ExternalPackSource> discovered = discoverExternalPacks(externalPacksDir);
        externalPacks.addAll(discovered);
        for (ExternalPackSource src : discovered) {
            try {
                if (src.isZip()) {
                    indexZipSource(src);
                } else {
                    indexDirectorySource(src);
                }
            } catch (Throwable t) {
                FiskHeroes.LOGGER.warn("Failed indexing external heropack {}: {}", src.path().getFileName(), t.getMessage());
            }
        }

        built = true;
        FiskHeroes.LOGGER.info("Indexed {} HeroPack source(s) ({} external), {} domain(s), {} asset entries",
                heropackJsons.size(), externalPacks.size(), allDomains.size(), assetsByKey.size());
    }

    public synchronized void ensureBuilt() {
        if (!built) {
            rebuild(null);
        }
    }

    public boolean isBuilt() {
        return built;
    }

    public synchronized List<HeropackMeta> getHeropackJsons() {
        ensureBuilt();
        return Collections.unmodifiableList(new ArrayList<>(heropackJsons));
    }

    public synchronized List<ExternalPackSource> getExternalPacks() {
        return Collections.unmodifiableList(new ArrayList<>(externalPacks));
    }

    public synchronized Set<String> getAllDomains() {
        ensureBuilt();
        return Collections.unmodifiableSet(new LinkedHashSet<>(allDomains));
    }

    public synchronized boolean exists(String domain, String relPath) {
        ensureBuilt();
        if (domain == null || relPath == null) return false;
        String key = domain.toLowerCase(Locale.ROOT) + ":" + normalizeRel(relPath);
        return assetsByKey.containsKey(key);
    }

    public synchronized byte[] readBytes(String domain, String relPath) {
        ensureBuilt();
        if (domain == null || relPath == null) return null;
        String key = domain.toLowerCase(Locale.ROOT) + ":" + normalizeRel(relPath);
        IndexedResource res = assetsByKey.get(key);
        if (res == null) return null;
        try {
            return res.entry().readBytes();
        } catch (IOException e) {
            FiskHeroes.LOGGER.debug("Failed reading resource {}: {}", key, e.getMessage());
            return null;
        }
    }

    public synchronized String readString(String domain, String relPath) {
        byte[] bytes = readBytes(domain, relPath);
        return bytes != null ? new String(bytes, StandardCharsets.UTF_8) : null;
    }

    public synchronized List<IndexedResource> list(String pathPrefix, String suffix) {
        ensureBuilt();
        String normPrefix = pathPrefix == null ? "" : normalizeRel(pathPrefix);
        String normSuffix = suffix == null ? "" : suffix.toLowerCase(Locale.ROOT);
        List<IndexedResource> out = new ArrayList<>();
        for (IndexedResource res : assetsByKey.values()) {
            if (res.relPath().startsWith(normPrefix) && res.relPath().endsWith(normSuffix)) {
                out.add(res);
            }
        }
        return out;
    }

    public synchronized List<IndexedResource> listInDomain(String domain, String pathPrefix, String suffix) {
        ensureBuilt();
        String normDomain = domain == null ? "" : domain.toLowerCase(Locale.ROOT);
        String normPrefix = pathPrefix == null ? "" : normalizeRel(pathPrefix);
        String normSuffix = suffix == null ? "" : suffix.toLowerCase(Locale.ROOT);
        List<IndexedResource> out = new ArrayList<>();
        for (IndexedResource res : assetsByKey.values()) {
            if (res.domain().equals(normDomain) && res.relPath().startsWith(normPrefix) && res.relPath().endsWith(normSuffix)) {
                out.add(res);
            }
        }
        return out;
    }

    /**
     * Stateless external pack scanner safe to invoke early during {@code AddPackFindersEvent}
     * before {@code FMLCommonSetupEvent} runs.
     */
    public static List<ExternalPackSource> discoverExternalPacks(Path externalPacksDir) {
        List<ExternalPackSource> result = new ArrayList<>();
        if (externalPacksDir == null || !Files.isDirectory(externalPacksDir)) {
            return result;
        }
        try (Stream<Path> stream = Files.list(externalPacksDir)) {
            List<Path> sorted = stream.sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT))).toList();
            for (Path p : sorted) {
                try {
                    if (Files.isDirectory(p)) {
                        String prefix = findDirectoryHeropackPrefix(p);
                        if (prefix != null) {
                            Path hpPath = prefix.isEmpty() ? p.resolve("heropack.json") : p.resolve(prefix).resolve("heropack.json");
                            String hpJson = Files.readString(hpPath, StandardCharsets.UTF_8);
                            result.add(buildSource(p, prefix, false, hpJson));
                        }
                    } else if (Files.isRegularFile(p) && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")) {
                        try (ZipFile zf = new ZipFile(p.toFile(), StandardCharsets.UTF_8)) {
                            ZipEntry hpEntry = findZipHeropackEntry(zf);
                            if (hpEntry != null) {
                                String entryName = hpEntry.getName().replace('\\', '/');
                                String prefix = entryName.equalsIgnoreCase("heropack.json")
                                        ? ""
                                        : entryName.substring(0, entryName.length() - "heropack.json".length());
                                String hpJson;
                                try (InputStream is = zf.getInputStream(hpEntry)) {
                                    hpJson = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                                }
                                result.add(buildSource(p, prefix, true, hpJson));
                            }
                        }
                    }
                } catch (Exception ex) {
                    FiskHeroes.LOGGER.warn("Skipping invalid external heropack {}: {}", p.getFileName(), ex.getMessage());
                }
            }
        } catch (IOException e) {
            FiskHeroes.LOGGER.warn("Failed scanning external heropacks dir {}: {}", externalPacksDir, e.getMessage());
        }
        return result;
    }

    private static String findDirectoryHeropackPrefix(Path dir) throws IOException {
        if (Files.isRegularFile(dir.resolve("heropack.json"))) {
            return "";
        }
        try (Stream<Path> children = Files.list(dir)) {
            for (Path c : children.filter(Files::isDirectory).sorted().toList()) {
                if (Files.isRegularFile(c.resolve("heropack.json"))) {
                    return c.getFileName().toString();
                }
            }
        }
        return null;
    }

    public static ZipEntry findZipHeropackEntry(ZipFile zf) {
        ZipEntry best = null;
        int bestDepth = Integer.MAX_VALUE;
        Enumeration<? extends ZipEntry> en = zf.entries();
        while (en.hasMoreElements()) {
            ZipEntry e = en.nextElement();
            if (e.isDirectory()) continue;
            String n = e.getName().replace('\\', '/');
            if (n.equalsIgnoreCase("heropack.json")) {
                return e;
            }
            if (n.toLowerCase(Locale.ROOT).endsWith("/heropack.json")) {
                int slashCount = 0;
                for (int i = 0; i < n.length(); i++) {
                    if (n.charAt(i) == '/') slashCount++;
                }
                if (slashCount == 1 && slashCount < bestDepth) {
                    best = e;
                    bestDepth = slashCount;
                }
            }
        }
        return best;
    }

    private static ExternalPackSource buildSource(Path p, String prefix, boolean isZip, String hpJson) {
        String fname = p.getFileName().toString();
        String safeId = fname.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_\\-]", "_");
        String displayName = fname;
        String domain = FiskHeroes.MODID;
        try {
            JsonObject obj = JsonParser.parseString(stripBom(hpJson)).getAsJsonObject();
            if (obj.has("domain") && obj.get("domain").isJsonPrimitive()) {
                domain = obj.get("domain").getAsString().toLowerCase(Locale.ROOT);
            }
            if (obj.has("name") && obj.get("name").isJsonPrimitive()) {
                displayName = obj.get("name").getAsString().replaceAll("§[0-9a-fk-orA-FK-OR]|&[0-9a-fk-orA-FK-OR]", "").trim();
                if (displayName.isEmpty()) displayName = fname;
            }
        } catch (Exception ignored) {}
        return new ExternalPackSource(p, safeId, displayName, domain, prefix, isZip);
    }

    private void indexBuiltinClasspath() throws Exception {
        try {
            ModList modList = ModList.get();
            if (modList != null) {
                IModFileInfo modFileInfo = modList.getModFileById(FiskHeroes.MODID);
                if (modFileInfo != null) {
                    Path modRoot = modFileInfo.getFile().findResource("");
                    if (Files.exists(modRoot.resolve("heropack.json"))) {
                        heropackJsons.add(new HeropackMeta(stripBom(Files.readString(modRoot.resolve("heropack.json"), StandardCharsets.UTF_8)), false, "builtin"));
                        indexAssetsDir(modRoot.resolve("assets"), false);
                        return;
                    }
                }
            }
        } catch (Throwable ignored) {
            // Standalone JUnit classpath fallback
        }

        URL marker = HeroPackResourceIndex.class.getResource("/heropack.json");
        if (marker == null) {
            FiskHeroes.LOGGER.warn("Built-in /heropack.json not found on classpath");
            return;
        }
        URI uri = marker.toURI();
        if ("jar".equals(uri.getScheme())) {
            String spec = uri.toString();
            int bang = spec.indexOf("!/");
            URI jarUri = URI.create(spec.substring(0, bang));
            FileSystem fs;
            try {
                fs = FileSystems.getFileSystem(jarUri);
            } catch (FileSystemNotFoundException notFound) {
                fs = FileSystems.newFileSystem(jarUri, Collections.emptyMap());
                openJarFilesystems.add(fs);
            }
            Path root = fs.getPath("/");
            heropackJsons.add(new HeropackMeta(stripBom(Files.readString(root.resolve("heropack.json"), StandardCharsets.UTF_8)), false, "builtin"));
            indexAssetsDir(root.resolve("assets"), false);
        } else {
            Path root = Paths.get(uri).getParent();
            heropackJsons.add(new HeropackMeta(stripBom(Files.readString(root.resolve("heropack.json"), StandardCharsets.UTF_8)), false, "builtin"));
            indexAssetsDir(root.resolve("assets"), false);
        }
    }

    private void indexDirectorySource(ExternalPackSource src) throws IOException {
        Path root = src.zipPrefix().isEmpty() ? src.path() : src.path().resolve(src.zipPrefix());
        Path hpPath = root.resolve("heropack.json");
        if (Files.isRegularFile(hpPath)) {
            heropackJsons.add(new HeropackMeta(stripBom(Files.readString(hpPath, StandardCharsets.UTF_8)), true, src.path().getFileName().toString()));
        }
        indexAssetsDir(root.resolve("assets"), true);
    }

    private void indexAssetsDir(Path assetsDir, boolean external) throws IOException {
        if (!Files.isDirectory(assetsDir)) return;
        try (Stream<Path> domains = Files.list(assetsDir)) {
            List<Path> sortedDomains = domains.filter(Files::isDirectory)
                    .sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .toList();
            for (Path domainDir : sortedDomains) {
                String domain = domainDir.getFileName().toString().toLowerCase(Locale.ROOT);
                allDomains.add(domain);
                try (Stream<Path> walk = Files.walk(domainDir)) {
                    List<Path> files = walk.filter(Files::isRegularFile)
                            .sorted(Comparator.comparing(Path::toString))
                            .toList();
                    for (Path f : files) {
                        String origRel = domainDir.relativize(f).toString().replace('\\', '/');
                        String lowerRel = origRel.toLowerCase(Locale.ROOT);
                        String key = domain + ":" + lowerRel;
                        final Path fileRef = f;
                        assetsByKey.put(key, new IndexedResource(domain, lowerRel, new PackEntry() {
                            @Override
                            public byte[] readBytes() throws IOException {
                                return Files.readAllBytes(fileRef);
                            }
                            @Override
                            public String originalRelPath() {
                                return origRel;
                            }
                            @Override
                            public boolean isExternal() {
                                return external;
                            }
                        }));
                    }
                }
            }
        }
    }

    private void indexZipSource(ExternalPackSource src) throws IOException {
        ZipFile zf = new ZipFile(src.path().toFile(), StandardCharsets.UTF_8);
        openZips.add(zf);
        String prefix = src.zipPrefix();
        ZipEntry hpEntry = zf.getEntry(prefix + "heropack.json");
        if (hpEntry == null) {
            hpEntry = findZipHeropackEntry(zf);
        }
        if (hpEntry != null) {
            try (InputStream is = zf.getInputStream(hpEntry)) {
                heropackJsons.add(new HeropackMeta(stripBom(new String(is.readAllBytes(), StandardCharsets.UTF_8)), true, src.path().getFileName().toString()));
            }
        }

        Enumeration<? extends ZipEntry> en = zf.entries();
        List<ZipEntry> entries = new ArrayList<>();
        while (en.hasMoreElements()) {
            ZipEntry e = en.nextElement();
            if (!e.isDirectory()) entries.add(e);
        }
        entries.sort(Comparator.comparing(ZipEntry::getName));

        for (ZipEntry e : entries) {
            String name = e.getName().replace('\\', '/');
            if (!prefix.isEmpty()) {
                if (!name.startsWith(prefix)) continue;
                name = name.substring(prefix.length());
            }
            if (!name.startsWith("assets/") && !name.startsWith("ASSETS/")) continue;
            String afterAssets = name.substring("assets/".length());
            int slash = afterAssets.indexOf('/');
            if (slash <= 0 || slash >= afterAssets.length() - 1) continue;
            String domain = afterAssets.substring(0, slash).toLowerCase(Locale.ROOT);
            String origRel = afterAssets.substring(slash + 1);
            String lowerRel = origRel.toLowerCase(Locale.ROOT);
            allDomains.add(domain);
            String key = domain + ":" + lowerRel;
            final ZipFile zipRef = zf;
            final ZipEntry entryRef = e;
            assetsByKey.put(key, new IndexedResource(domain, lowerRel, new PackEntry() {
                @Override
                public byte[] readBytes() throws IOException {
                    synchronized (zipRef) {
                        try (InputStream is = zipRef.getInputStream(entryRef)) {
                            return is.readAllBytes();
                        }
                    }
                }
                @Override
                public String originalRelPath() {
                    return origRel;
                }
                @Override
                public boolean isExternal() {
                    return true;
                }
            }));
        }
    }

    private void closeOpenArchives() {
        for (ZipFile zf : openZips) {
            try {
                zf.close();
            } catch (IOException ignored) {}
        }
        openZips.clear();
        for (FileSystem fs : openJarFilesystems) {
            try {
                fs.close();
            } catch (IOException ignored) {}
        }
        openJarFilesystems.clear();
    }

    private static String normalizeRel(String relPath) {
        String p = relPath.replace('\\', '/').toLowerCase(Locale.ROOT);
        while (p.startsWith("/")) p = p.substring(1);
        return p;
    }

    public static String stripBom(String s) {
        if (s != null && !s.isEmpty() && s.charAt(0) == '\uFEFF') {
            return s.substring(1);
        }
        return s;
    }
}
