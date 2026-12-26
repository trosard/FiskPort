package com.fiskmods.heroes.client.pack;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Custom 1.21.1 {@link PackResources} exposing an external FiskHeroes HeroPack (.zip or unpacked folder)
 * to Minecraft's native {@code ResourceManager}, with case-insensitive entry lookup and synthetic
 * {@link PackMetadataSection} so legacy 1.7.10 packs without {@code pack.mcmeta} load seamlessly.
 */
public class HeroPackResources implements PackResources {
    private final PackLocationInfo locationInfo;
    private final HeroPackResourceIndex.ExternalPackSource source;
    private final Set<String> namespaces = new LinkedHashSet<>();
    private final Map<String, ZipEntry> zipEntriesLower = new HashMap<>();
    private final Map<String, Path> dirFilesLower = new HashMap<>();
    private ZipFile zipFile;

    public HeroPackResources(PackLocationInfo locationInfo, HeroPackResourceIndex.ExternalPackSource source) {
        this.locationInfo = locationInfo;
        this.source = source;
        indexSource();
    }

    private void indexSource() {
        try {
            if (source.isZip()) {
                this.zipFile = new ZipFile(source.path().toFile());
                String prefix = source.zipPrefix();
                Enumeration<? extends ZipEntry> en = zipFile.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    if (e.isDirectory()) continue;
                    String name = e.getName().replace('\\', '/');
                    if (!prefix.isEmpty()) {
                        if (!name.startsWith(prefix)) continue;
                        name = name.substring(prefix.length());
                    }
                    if (!name.toLowerCase(Locale.ROOT).startsWith("assets/")) continue;
                    String after = name.substring("assets/".length());
                    int slash = after.indexOf('/');
                    if (slash <= 0 || slash >= after.length() - 1) continue;
                    String domain = after.substring(0, slash).toLowerCase(Locale.ROOT);
                    String rel = after.substring(slash + 1).toLowerCase(Locale.ROOT);
                    namespaces.add(domain);
                    zipEntriesLower.put(domain + ":" + rel, e);
                }
            } else {
                Path root = source.zipPrefix().isEmpty() ? source.path() : source.path().resolve(source.zipPrefix());
                Path assetsDir = root.resolve("assets");
                if (!Files.isDirectory(assetsDir)) return;
                try (Stream<Path> domains = Files.list(assetsDir)) {
                    for (Path domainDir : domains.filter(Files::isDirectory).toList()) {
                        String domain = domainDir.getFileName().toString().toLowerCase(Locale.ROOT);
                        namespaces.add(domain);
                        try (Stream<Path> walk = Files.walk(domainDir)) {
                            for (Path f : walk.filter(Files::isRegularFile).toList()) {
                                String rel = domainDir.relativize(f).toString().replace('\\', '/').toLowerCase(Locale.ROOT);
                                dirFilesLower.put(domain + ":" + rel, f);
                            }
                        }
                    }
                }
            }
        } catch (IOException ex) {
            FiskHeroes.LOGGER.warn("Failed indexing HeroPack client resources for {}: {}", source.displayName(), ex.getMessage());
        }
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... elements) {
        return null;
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType packType, ResourceLocation location) {
        if (packType != PackType.CLIENT_RESOURCES) return null;
        String key = location.getNamespace().toLowerCase(Locale.ROOT) + ":" + location.getPath().toLowerCase(Locale.ROOT);
        if (source.isZip()) {
            ZipEntry entry = zipEntriesLower.get(key);
            if (entry == null || zipFile == null) return null;
            return () -> {
                synchronized (zipFile) {
                    try (InputStream is = zipFile.getInputStream(entry)) {
                        return new ByteArrayInputStream(is.readAllBytes());
                    }
                }
            };
        } else {
            Path p = dirFilesLower.get(key);
            if (p == null || !Files.isRegularFile(p)) return null;
            return IoSupplier.create(p);
        }
    }

    @Override
    public void listResources(PackType packType, String namespace, String path, ResourceOutput resourceOutput) {
        if (packType != PackType.CLIENT_RESOURCES) return;
        String ns = namespace.toLowerCase(Locale.ROOT);
        String normPath = path.toLowerCase(Locale.ROOT);
        String prefix = ns + ":" + normPath;
        if (!prefix.endsWith("/")) prefix += "/";
        boolean isVanillaModelsScan = normPath.equals("models") || normPath.startsWith("models/");

        Set<String> keys = source.isZip() ? zipEntriesLower.keySet() : dirFilesLower.keySet();
        for (String key : keys) {
            if (!key.startsWith(prefix)) continue;
            String rel = key.substring(ns.length() + 1);
            if (isVanillaModelsScan && (rel.startsWith("models/animations/")
                    || rel.startsWith("models/trails/")
                    || rel.startsWith("models/beams/")
                    || rel.startsWith("models/shapes/")
                    || rel.startsWith("models/tabula/"))) {
                continue;
            }
            ResourceLocation loc = ResourceLocation.tryBuild(ns, rel);
            if (loc == null) continue;
            IoSupplier<InputStream> sup = getResource(packType, loc);
            if (sup != null) {
                resourceOutput.accept(loc, sup);
            }
        }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? Collections.unmodifiableSet(namespaces) : Collections.emptySet();
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T getMetadataSection(MetadataSectionSerializer<T> deserializer) {
        if (deserializer == PackMetadataSection.TYPE) {
            int version = SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES);
            return (T) new PackMetadataSection(Component.literal("FiskHeroes HeroPack: " + source.displayName()), version);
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
