package com.fiskmods.heroes.common.hero;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.item.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class HeroIteration implements Comparable<HeroIteration> {
    private static final Map<String, HeroIteration> REGISTRY = new ConcurrentHashMap<>();

    public final Hero hero;
    public final String key;
    public final int id;
    private final String domain;
    private final String name;
    private final String[] armorOverrides = new String[4];
    public final String soundProfile;
    public final int maskToggleTicks;
    public final boolean disableMask;
    private final ResourceLocation registryName;
    private final String fullName;

    public HeroIteration(Hero hero, int id, String key, Candidate candidate) {
        this.hero = hero;
        this.id = id;
        this.key = key;
        this.domain = candidate != null && candidate.domain != null ? candidate.domain : hero.getDomain();
        if (candidate != null) {
            System.arraycopy(candidate.armor, 0, this.armorOverrides, 0, 4);
            this.name = candidate.name;
            this.soundProfile = candidate.soundProfile;
            this.maskToggleTicks = candidate.maskToggleTicks;
            this.disableMask = candidate.disableMask;
        } else {
            this.name = null;
            this.soundProfile = null;
            this.maskToggleTicks = 5;
            this.disableMask = false;
        }

        String heroId = hero.getName();
        this.registryName = isDefault() ? hero.getRegistryName() : ResourceLocation.parse(heroId + "_" + key);
        this.fullName = isDefault() ? heroId : heroId + "/" + key;
        REGISTRY.put(this.fullName, this);
    }

    public static void clearRegistry() {
        REGISTRY.clear();
    }

    public static Set<String> getKeys() {
        return Collections.unmodifiableSet(REGISTRY.keySet());
    }

    public static Collection<HeroIteration> getValues() {
        return Collections.unmodifiableCollection(REGISTRY.values());
    }

    public static HeroIteration get(String key) {
        if (key == null || key.isEmpty()) return null;
        return REGISTRY.get(FiskHeroes.namespace(key));
    }

    public static HeroIteration lookup(String key) {
        if (key == null || key.isEmpty()) return null;
        if (key.indexOf('/') != -1) {
            return get(key);
        }
        Hero h = HeroRegistry.INSTANCE.getHero(key);
        return h != null ? h.getDefault() : get(key);
    }

    public boolean isDefault() {
        return id < 0;
    }

    public String getDomain() {
        return domain;
    }

    public ResourceLocation getRegistryName() {
        return registryName;
    }

    public String getName() {
        return fullName;
    }

    public String getIterNameKey() {
        return name;
    }

    public String getSoundKey() {
        return soundProfile;
    }

    public boolean hasName() {
        return name != null || !isDefault();
    }

    public String getDisplayName() {
        String base = hero.getLocalizedName();
        return hasName() && key != null ? base + " (" + key + ")" : base;
    }

    public String getFormattedName() {
        return formatHero(this);
    }

    /**
     * Exact 1.7.10 {@code SHFormatHelper.formatHero(HeroIteration)} implementation.
     * Preserves subtitles after {@code /}, hero version, and iteration name.
     */
    public static String formatHero(HeroIteration iter) {
        if (iter == null || iter.hero == null) {
            return "";
        }
        String s = Component.translatable(iter.hero.getLocalizedName()).getString();
        List<String> args = new ArrayList<>();
        int slash = s.indexOf('/');
        if (slash != -1) {
            args.add(s.substring(slash + 1));
            s = s.substring(0, slash);
        }

        String version = iter.hero.getVersion();
        if (version != null && !version.isEmpty()) {
            args.add(Component.translatable(version).getString());
        }

        if (iter.hasName() && iter.getIterNameKey() != null && !iter.getIterNameKey().isEmpty()) {
            args.add(Component.translatable(iter.getIterNameKey()).getString());
        }

        if (!args.isEmpty()) {
            return s + " (" + String.join(", ", args) + ")";
        }
        return s;
    }

    public String getArmorOverride(int slot) {
        return slot >= 0 && slot < 4 ? armorOverrides[slot] : null;
    }

    public ItemStack createHelmet() {
        return createArmor(0);
    }

    public ItemStack createChestplate() {
        return createArmor(1);
    }

    public ItemStack createLeggings() {
        return createArmor(2);
    }

    public ItemStack createBoots() {
        return createArmor(3);
    }

    public ItemStack createArmor(int slot) {
        if (slot < 0 || slot > 3 || !hero.hasPieceOfSet(slot)) {
            return ItemStack.EMPTY;
        }
        return ItemHeroArmor.create(ModItems.getHeroArmor(slot), this);
    }

    @Override
    public int compareTo(HeroIteration o) {
        int c = this.hero.compareTo(o.hero);
        if (c != 0) return c;
        if (this.isDefault() != o.isDefault()) return this.isDefault() ? -1 : 1;
        return this.fullName.compareTo(o.fullName);
    }

    @Override
    public String toString() {
        return fullName;
    }

    public static class Candidate {
        public final String domain;
        public final String name;
        public final String[] armor = new String[4];
        public String vanity;
        public String soundProfile;
        public int maskToggleTicks = 5;
        public boolean disableMask;

        public Candidate(String domain, String name) {
            this.domain = domain;
            this.name = name;
        }
    }
}
