package com.fiskmods.heroes.common.hero;

import com.fiskmods.heroes.FiskHeroes;
import net.minecraft.resources.ResourceLocation;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public enum HeroRegistry {
    INSTANCE;

    /** Predicate value mapped to {@code fiskheroes:item/hero_dynamic_icon} for external HeroPack suits. */
    public static final int EXTERNAL_ICON_INDEX = 1000;

    private final Map<String, Hero> heroes = new LinkedHashMap<>();
    private final Map<String, List<Hero>> aliases = new ConcurrentHashMap<>();
    private final Map<String, Integer> iconIndices = new LinkedHashMap<>();

    public synchronized void clear() {
        heroes.clear();
        aliases.clear();
        iconIndices.clear();
        HeroIteration.clearRegistry();
    }

    public synchronized void register(ResourceLocation id, Hero hero, Map<String, HeroIteration.Candidate> alts) {
        hero.register(id, alts);
        heroes.put(id.toString(), hero);
        String[] heroAliases = hero.getAliases();
        if (heroAliases != null) {
            for (String alias : heroAliases) {
                aliases.computeIfAbsent(alias.toLowerCase(Locale.ROOT), k -> new ArrayList<>()).add(hero);
            }
        }
    }

    public synchronized void rebuildIconIndices() {
        iconIndices.clear();
        // ONLY built-in fiskheroes:* heroes participate in sequential 1..67 baked predicate indices!
        // External HeroPack suits always map to EXTERNAL_ICON_INDEX (1000 -> dynamic 2D skin icon).
        List<String> builtinKeys = new ArrayList<>();
        for (String key : heroes.keySet()) {
            if (key.startsWith("fiskheroes:")) {
                Hero h = heroes.get(key);
                if (h != null && hasBakedIcon(h.getPath())) {
                    builtinKeys.add(key);
                } else {
                    iconIndices.put(key, EXTERNAL_ICON_INDEX);
                }
            } else {
                iconIndices.put(key, EXTERNAL_ICON_INDEX);
            }
        }
        Collections.sort(builtinKeys);
        int idx = 1;
        for (String key : builtinKeys) {
            iconIndices.put(key, idx++);
        }
    }

    private static boolean hasBakedIcon(String heroPath) {
        for (int slot = 0; slot < 4; slot++) {
            String cp = "/assets/fiskheroes/models/item/heroes/" + heroPath + "_" + slot + ".json";
            if (HeroRegistry.class.getResource(cp) != null) {
                return true;
            }
        }
        return false;
    }

    public int getIconIndex(Hero hero) {
        if (hero == null) return 0;
        return iconIndices.getOrDefault(hero.getName(), EXTERNAL_ICON_INDEX);
    }

    public Hero getHero(String key) {
        if (key == null || key.isEmpty()) return null;
        return heroes.get(FiskHeroes.namespace(key.toLowerCase(Locale.ROOT)));
    }

    public Collection<Hero> getAllHeroes() {
        return Collections.unmodifiableCollection(heroes.values());
    }

    public Set<String> getKeys() {
        return Collections.unmodifiableSet(heroes.keySet());
    }

    public Set<String> getAliases() {
        return Collections.unmodifiableSet(aliases.keySet());
    }

    public int size() {
        return heroes.size();
    }
}
