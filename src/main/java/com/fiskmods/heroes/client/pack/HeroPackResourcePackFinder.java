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
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Automatically mounts every external FiskHeroes HeroPack (`.zip` or folder) found in
 * `<gameDir>/fiskheroes/` as an always-enabled client resource pack so Minecraft's
 * {@code ResourceManager} natively serves all external textures, icons, `.tx.json`, and lang files.
 */
public class HeroPackResourcePackFinder implements RepositorySource {
    @Override
    public void loadPacks(Consumer<Pack> consumer) {
        Path externalDir = FMLPaths.GAMEDIR.get().resolve("fiskheroes");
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
    }
}
