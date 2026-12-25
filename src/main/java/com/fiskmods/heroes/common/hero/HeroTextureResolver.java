package com.fiskmods.heroes.common.hero;

import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class HeroTextureResolver {
    private static final Map<String, ResourceLocation> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Optional<ResourceLocation>> EMISSIVE_CACHE = new ConcurrentHashMap<>();

    public static ResourceLocation resolveArmorTexture(HeroIteration iter, EquipmentSlot slot) {
        if (iter == null) {
            return ResourceLocation.fromNamespaceAndPath("fiskheroes", "textures/heroes/the_flash_layer1.png");
        }
        String suffix = (slot == EquipmentSlot.LEGS) ? "_layer2.png" : "_layer1.png";
        String cacheKey = iter.getName() + "|" + suffix;
        return CACHE.computeIfAbsent(cacheKey, k -> {
            String[] domains = { iter.getDomain(), iter.hero.getDomain() };
            String[] bases = { iter.getRegistryName().getPath(), iter.hero.getPath() };
            String[] suffixes = { suffix, "_layer1.png", ".png", "_suit.png", "_base.png", "_jacket.png", "_reactor.png" };
            for (int b = 0; b < bases.length; b++) {
                for (String sfx : suffixes) {
                    String p = "textures/heroes/" + bases[b] + sfx;
                    if (resourceExists(domains[b], p)) {
                        return ResourceLocation.fromNamespaceAndPath(domains[b], p);
                    }
                }
            }
            return ResourceLocation.fromNamespaceAndPath("fiskheroes", "textures/heroes/the_flash_layer1.png");
        });
    }

    /**
     * Resolves an optional full-bright emissive lights texture (`_lights_layer1/2`, `_layer1/2_lights`, or `_lights`)
     * for a hero armor slot, or returns {@code null} if the suit has no emissive map.
     */
    public static ResourceLocation resolveEmissiveArmorTexture(HeroIteration iter, EquipmentSlot slot) {
        if (iter == null) return null;
        String layerTag = (slot == EquipmentSlot.LEGS) ? "layer2" : "layer1";
        String cacheKey = iter.getName() + "|" + layerTag;
        return EMISSIVE_CACHE.computeIfAbsent(cacheKey, k -> {
            String[] bases = { iter.getRegistryName().getPath(), iter.hero.getPath() };
            String[] domains = { iter.getDomain(), iter.hero.getDomain() };
            String[] suffixes = {
                    "_lights_" + layerTag + ".png",
                    "_" + layerTag + "_lights.png",
                    "_lights.png"
            };
            for (int b = 0; b < bases.length; b++) {
                String domain = domains[b];
                String base = bases[b];
                for (String sfx : suffixes) {
                    String path = "textures/heroes/" + base + sfx;
                    if (resourceExists(domain, path)) {
                        return Optional.of(ResourceLocation.fromNamespaceAndPath(domain, path));
                    }
                }
            }
            return Optional.empty();
        }).orElse(null);
    }

    private static boolean resourceExists(String domain, String path) {
        return HeroPackResourceIndex.INSTANCE.exists(domain, path);
    }

    public static void clearCache() {
        CACHE.clear();
        EMISSIVE_CACHE.clear();
    }
}
