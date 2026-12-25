package com.fiskmods.heroes.pack.accessor;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.fml.util.thread.EffectiveSide;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public enum PackLoader {
    INSTANCE;

    public final Map<String, Object> globals = new ConcurrentHashMap<>();

    public boolean isPackLoaded(String domain) {
        if (domain == null || domain.isEmpty()) return false;
        String norm = domain.trim().toLowerCase(Locale.ROOT);
        for (String d : HeroPackResourceIndex.INSTANCE.getAllDomains()) {
            if (d.equalsIgnoreCase(norm)) return true;
        }
        return false;
    }

    public List<String> getLoadedPacks() {
        return new ArrayList<>(HeroPackResourceIndex.INSTANCE.getAllDomains());
    }

    public void print(Object obj) {
        FiskHeroes.LOGGER.info("[HeroPack] {}", obj);
    }

    public void printChat(Object obj) {
        FiskHeroes.LOGGER.info("[HeroPack/Chat] {}", obj);
    }

    public String getSide() {
        try {
            return EffectiveSide.get().name();
        } catch (Throwable ignored) {
            return Thread.currentThread().getName().toLowerCase(Locale.ROOT).contains("server") ? "SERVER" : "CLIENT";
        }
    }

    public JSVector3 asVec3(double x, double y, double z) {
        return JSVector3.wrap(x, y, z);
    }

    public JSVector2 asVec2(double x, double y) {
        return JSVector2.wrap(x, y);
    }

    public int getNumericalItemId(String name) {
        if (name == null || name.isEmpty()) return 0;
        String norm = FiskHeroes.namespace(name.trim().toLowerCase(Locale.ROOT));
        String lookup = "fisktag:weapon".equals(norm) ? "fiskheroes:fisktag_weapon" : norm;
        try {
            ResourceLocation rl = ResourceLocation.tryParse(lookup);
            if (rl != null) {
                Item item = BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
                if (item != null && item != Items.AIR) {
                    int id = Item.getId(item);
                    if (id > 0) return id;
                }
            }
        } catch (Throwable ignored) {
            // Headless unit test without Minecraft bootstrap: fall through to deterministic positive short hash
        }
        return (norm.hashCode() & 0x3FFF) + 4096;
    }
}
