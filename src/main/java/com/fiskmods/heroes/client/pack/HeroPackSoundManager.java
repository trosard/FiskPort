package com.fiskmods.heroes.client.pack;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Discovers, downloads, and caches external FiskHeroes HeroPack sound ZIP archives from GitHub
 * (matching 1.7.10 {@code SoundRepository} / {@code SoundIndexMap}), checking local dev sound
 * folders first and falling back gracefully when offline.
 */
public final class HeroPackSoundManager {
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 90000;
    private static final long FUTURE_TIMEOUT_SECONDS = 180L;

    public record SoundRepoSpec(String domain, String repository, int version, String packName) {}

    private HeroPackSoundManager() {}

    public static List<SoundRepoSpec> parseSoundRepos(List<HeroPackResourceIndex.ExternalPackSource> sources) {
        List<SoundRepoSpec> out = new ArrayList<>();
        if (sources == null || sources.isEmpty()) return out;
        Set<String> seenDomains = new HashSet<>();

        for (HeroPackResourceIndex.ExternalPackSource src : sources) {
            try {
                String json = readHeropackJson(src);
                if (json == null || json.isBlank()) continue;
                JsonReader jr = new JsonReader(new StringReader(HeroPackResourceIndex.stripBom(json)));
                jr.setLenient(true);
                JsonElement rootEl = JsonParser.parseReader(jr);
                if (rootEl == null || !rootEl.isJsonObject()) continue;
                JsonObject root = rootEl.getAsJsonObject();
                if (!root.has("sounds") || !root.get("sounds").isJsonObject()) continue;
                JsonObject soundsObj = root.getAsJsonObject("sounds");
                if (!soundsObj.has("download") || !soundsObj.get("download").isJsonObject()) continue;
                JsonObject dl = soundsObj.getAsJsonObject("download");
                if (!dl.has("repository") || !dl.get("repository").isJsonPrimitive()) continue;

                String repo = dl.get("repository").getAsString().trim();
                if (repo.isEmpty()) continue;
                int version = 0;
                if (dl.has("version") && dl.get("version").isJsonPrimitive()) {
                    version = (int) Math.floor(dl.get("version").getAsDouble());
                }
                String domain = src.domain() != null ? src.domain().toLowerCase(Locale.ROOT) : "";
                if (root.has("domain") && root.get("domain").isJsonPrimitive()) {
                    String d = root.get("domain").getAsString().trim().toLowerCase(Locale.ROOT);
                    if (!d.isEmpty()) domain = d;
                }
                if (domain.isEmpty() || !seenDomains.add(domain)) continue;
                out.add(new SoundRepoSpec(domain, repo, version, src.displayName()));
            } catch (Throwable t) {
                FiskHeroes.LOGGER.warn("Failed parsing sounds block in {}: {}", src.displayName(), t.getMessage());
            }
        }
        return out;
    }

    private static String readHeropackJson(HeroPackResourceIndex.ExternalPackSource src) throws IOException {
        if (src.isZip()) {
            try (ZipFile zf = new ZipFile(src.path().toFile())) {
                String prefix = src.zipPrefix() == null ? "" : src.zipPrefix();
                ZipEntry entry = zf.getEntry(prefix + "heropack.json");
                if (entry == null) {
                    Enumeration<? extends ZipEntry> en = zf.entries();
                    String target = (prefix + "heropack.json").toLowerCase(Locale.ROOT);
                    while (en.hasMoreElements()) {
                        ZipEntry e = en.nextElement();
                        if (!e.isDirectory() && e.getName().replace('\\', '/').toLowerCase(Locale.ROOT).equals(target)) {
                            entry = e;
                            break;
                        }
                    }
                }
                if (entry == null) return null;
                try (InputStream is = zf.getInputStream(entry)) {
                    return new String(is.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        } else {
            Path root = (src.zipPrefix() == null || src.zipPrefix().isEmpty())
                    ? src.path()
                    : src.path().resolve(src.zipPrefix());
            Path hp = root.resolve("heropack.json");
            if (Files.isRegularFile(hp)) {
                return Files.readString(hp, StandardCharsets.UTF_8);
            }
            return null;
        }
    }

    /**
     * Ensures every HeroPack sound archive is available locally (either dev folder or cached ZIP).
     * Returns a map of {@code domain -> Path} (directory for dev sounds, or cached `.zip` file).
     */
    public static Map<String, Path> ensureSoundsDownloaded(Path gameDir, List<SoundRepoSpec> repos) {
        Map<String, Path> resolved = new LinkedHashMap<>();
        if (gameDir == null || repos == null || repos.isEmpty()) return resolved;

        Path cacheDir = gameDir.resolve("fiskheroes").resolve(".sound_cache");
        Path devRoot = gameDir.resolve("sounds").resolve("fiskheroes").resolve("dev");
        try {
            Files.createDirectories(cacheDir);
        } catch (IOException ignored) {}

        List<SoundRepoSpec> toDownload = new ArrayList<>();
        for (SoundRepoSpec spec : repos) {
            Path devDir = devRoot.resolve(spec.domain());
            if (Files.isDirectory(devDir)) {
                resolved.put(spec.domain(), devDir);
                continue;
            }
            Path cachedZip = cacheDir.resolve(spec.domain() + "_v" + spec.version() + ".zip");
            try {
                if (Files.isRegularFile(cachedZip) && Files.size(cachedZip) > 0 && isValidZip(cachedZip)) {
                    resolved.put(spec.domain(), cachedZip);
                    continue;
                }
                if (Files.isRegularFile(cachedZip)) {
                    FiskHeroes.LOGGER.warn("Cached HeroPack sound zip for '{}' appears corrupted; re-downloading", spec.domain());
                    Files.deleteIfExists(cachedZip);
                }
            } catch (IOException ignored) {}
            toDownload.add(spec);
        }

        if (toDownload.isEmpty()) {
            return resolved;
        }

        int threads = Math.min(4, toDownload.size());
        ExecutorService pool = Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r, "FiskHeroes-SoundDownloader");
            t.setDaemon(true);
            return t;
        });
        Map<String, Future<Path>> futures = new LinkedHashMap<>();
        for (SoundRepoSpec spec : toDownload) {
            Path target = cacheDir.resolve(spec.domain() + "_v" + spec.version() + ".zip");
            futures.put(spec.domain(), pool.submit(() -> downloadRepoZip(spec, target)));
        }
        pool.shutdown();
        for (Map.Entry<String, Future<Path>> e : futures.entrySet()) {
            try {
                Path p = e.getValue().get(FUTURE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                if (p != null) {
                    resolved.put(e.getKey(), p);
                }
            } catch (Throwable t) {
                FiskHeroes.LOGGER.warn("HeroPack sound download skipped/failed for '{}': {}", e.getKey(), t.getMessage());
            }
        }
        return resolved;
    }

    private static boolean isValidZip(Path path) {
        try (ZipFile zf = new ZipFile(path.toFile())) {
            return zf.size() > 0;
        } catch (IOException ex) {
            return false;
        }
    }

    private static Path downloadRepoZip(SoundRepoSpec spec, Path target) {
        String[] branches = {"master", "main"};
        for (String branch : branches) {
            String url = String.format(Locale.ROOT,
                    "https://raw.githubusercontent.com/%s/%s/sounds/%d.zip",
                    spec.repository(), branch, spec.version());
            Path tmp = target.resolveSibling(target.getFileName().toString() + ".tmp");
            for (int attempt = 1; attempt <= 2; attempt++) {
                try {
                    HttpURLConnection conn = (HttpURLConnection) URI.create(url).toURL().openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
                    conn.setReadTimeout(READ_TIMEOUT_MS);
                    conn.setInstanceFollowRedirects(true);
                    conn.setRequestProperty("User-Agent", "FiskHeroes/1.21.1");
                    int code = conn.getResponseCode();
                    if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                        conn.disconnect();
                        break; // Try next branch
                    }
                    if (code < 200 || code >= 300) {
                        conn.disconnect();
                        FiskHeroes.LOGGER.warn("Failed downloading HeroPack sounds for {} (HTTP {}): {}", spec.domain(), code, url);
                        return null;
                    }
                    try (InputStream is = conn.getInputStream()) {
                        Files.copy(is, tmp, StandardCopyOption.REPLACE_EXISTING);
                    } finally {
                        conn.disconnect();
                    }
                    if (Files.isRegularFile(tmp) && Files.size(tmp) > 0 && isValidZip(tmp)) {
                        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                        FiskHeroes.LOGGER.info("Downloaded HeroPack sounds for {} ({} bytes) from {}",
                                spec.domain(), Files.size(target), url);
                        return target;
                    }
                    Files.deleteIfExists(tmp);
                } catch (Throwable t) {
                    try {
                        Files.deleteIfExists(tmp);
                    } catch (IOException ignored) {}
                    if (attempt == 2) {
                        FiskHeroes.LOGGER.warn("Offline or error downloading sounds for {} from {}: {}", spec.domain(), url, t.getMessage());
                        return null;
                    }
                }
            }
        }
        return null;
    }
}
