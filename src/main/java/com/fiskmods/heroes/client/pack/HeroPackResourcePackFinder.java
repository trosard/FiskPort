package com.fiskmods.heroes.client.pack;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Automatically mounts every external FiskHeroes HeroPack (`.zip` or folder) found in
 * `<gameDir>/fiskheroes/` AND downloads/mounts their external GitHub sound archives as always-enabled
 * client resource packs so Minecraft's {@code ResourceManager} and {@code SoundManager} natively serve them.
 */
public class HeroPackResourcePackFinder implements RepositorySource {
    @Override
    public void loadPacks(Consumer<Pack> consumer) {
        Path gameDir = FMLPaths.GAMEDIR.get();
        Path externalDir = gameDir.resolve("fiskheroes");
        List<HeroPackResourceIndex.ExternalPackSource> sources = HeroPackResourceIndex.discoverExternalPacks(externalDir);
        for (HeroPackResourceIndex.ExternalPackSource src : sources) {
            PackLocationInfo info = new PackLocationInfo(
                    "fiskheroes_heropack_" + src.id(),
                    Component.literal("HeroPack: " + src.displayName()),
                    PackSource.BUILT_IN,
                    Optional.empty()
            );
            Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
                @Override
                public PackResources openPrimary(PackLocationInfo location) {
                    return new HeroPackResources(location, src);
                }

                @Override
                public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) {
                    return new HeroPackResources(location, src);
                }
            };
            PackSelectionConfig config = new PackSelectionConfig(true, Pack.Position.TOP, false);
            Pack pack = Pack.readMetaAndCreate(info, supplier, PackType.CLIENT_RESOURCES, config);
            if (pack != null) {
                consumer.accept(pack);
                FiskHeroes.LOGGER.info("Mounted external HeroPack resource pack: {} ({})", src.displayName(), src.path().getFileName());
            }
        }

        // Download (once, cached) & mount external HeroPack custom sound archives
        List<HeroPackSoundManager.SoundRepoSpec> soundRepos = HeroPackSoundManager.parseSoundRepos(sources);
        Map<String, Path> soundPaths = HeroPackSoundManager.ensureSoundsDownloaded(gameDir, soundRepos);
        for (Map.Entry<String, Path> e : soundPaths.entrySet()) {
            String domain = e.getKey();
            Path soundPath = e.getValue();
            PackLocationInfo info = new PackLocationInfo(
                    "fiskheroes_heropack_sounds_" + domain,
                    Component.literal("HeroPack Sounds: " + domain),
                    PackSource.BUILT_IN,
                    Optional.empty()
            );
            Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
                @Override
                public PackResources openPrimary(PackLocationInfo location) {
                    return new HeroPackSoundResources(location, domain, soundPath);
                }

                @Override
                public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) {
                    return new HeroPackSoundResources(location, domain, soundPath);
                }
            };
            PackSelectionConfig config = new PackSelectionConfig(true, Pack.Position.TOP, false);
            Pack pack = Pack.readMetaAndCreate(info, supplier, PackType.CLIENT_RESOURCES, config);
            if (pack != null) {
                consumer.accept(pack);
                FiskHeroes.LOGGER.info("Mounted external HeroPack sound pack: {} ({})", domain, soundPath.getFileName());
            }
        }
    }
}
