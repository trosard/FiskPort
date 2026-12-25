package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Loads all FiskTag weapon definitions ({@code assets/<domain>/data/fisktag/weapons/*.json})
 * across the built-in pack and every external HeroPack.
 */
public enum FiskTagWeaponRegistry {
    INSTANCE;

    public record WeaponDef(
            String id,
            String displayName,
            String permission,
            String holdingPose,
            int cooldown,
            float damage,
            float meleeAttackDamage,
            boolean hasProjectiles,
            ResourceLocation iconTexture
    ) {}

    private final Map<String, WeaponDef> weapons = new LinkedHashMap<>();

    public synchronized void clear() {
        weapons.clear();
    }

    public synchronized int loadAll() {
        weapons.clear();
        HeroPackResourceIndex index = HeroPackResourceIndex.INSTANCE;
        index.ensureBuilt();
        for (HeroPackResourceIndex.IndexedResource res : index.list("data/fisktag/weapons/", ".json")) {
            String path = res.relPath().substring("data/fisktag/weapons/".length(), res.relPath().length() - 5);
            String domain = res.domain().toLowerCase(Locale.ROOT);
            String id = domain + ":" + path.toLowerCase(Locale.ROOT);
            try {
                String raw = HeroPackResourceIndex.stripBom(res.entry().readString());
                JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();

                String displayName = obj.has("name") && obj.get("name").isJsonPrimitive()
                        ? obj.get("name").getAsString()
                        : formatWeaponName(path);
                String permission = obj.has("permission") && obj.get("permission").isJsonPrimitive()
                        ? obj.get("permission").getAsString()
                        : null;
                String holdingPose = obj.has("holdingPose") && obj.get("holdingPose").isJsonPrimitive()
                        ? obj.get("holdingPose").getAsString().toUpperCase(Locale.ROOT)
                        : "SINGLE";
                int cooldown = obj.has("cooldown") && obj.get("cooldown").isJsonPrimitive()
                        ? Math.max(1, (int) obj.get("cooldown").getAsDouble())
                        : 10;

                float damage = 6.0F;
                if (obj.has("damage") && obj.get("damage").isJsonPrimitive()) {
                    damage = Math.max(0.0F, obj.get("damage").getAsFloat());
                } else if (obj.has("damageProfile") && obj.get("damageProfile").isJsonObject()) {
                    JsonObject dp = obj.getAsJsonObject("damageProfile");
                    if (dp.has("damage") && dp.get("damage").isJsonPrimitive()) {
                        damage = Math.max(0.0F, dp.get("damage").getAsFloat());
                    }
                }

                boolean hasProjectiles = false;
                if (obj.has("projectiles") && obj.get("projectiles").isJsonArray()) {
                    JsonArray arr = obj.getAsJsonArray("projectiles");
                    hasProjectiles = !arr.isEmpty();
                }

                float meleeDmg = hasProjectiles ? 4.0F : 7.0F;
                if (obj.has("melee") && obj.get("melee").isJsonObject()) {
                    JsonObject melee = obj.getAsJsonObject("melee");
                    if (melee.has("attackDamage") && melee.get("attackDamage").isJsonPrimitive()) {
                        meleeDmg = Math.max(1.0F, melee.get("attackDamage").getAsFloat());
                    }
                }

                ResourceLocation icon = resolveWeaponIcon(index, domain, path);
                weapons.put(id, new WeaponDef(id, displayName, permission, holdingPose, cooldown, damage, meleeDmg, hasProjectiles, icon));
            } catch (Throwable t) {
                FiskHeroes.LOGGER.debug("Failed loading FiskTag weapon {}: {}", id, t.getMessage());
            }
        }
        FiskHeroes.LOGGER.info("Loaded {} FiskTag weapon definition(s)", weapons.size());
        return weapons.size();
    }

    private static ResourceLocation resolveWeaponIcon(HeroPackResourceIndex index, String domain, String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        String[] candidates = {
                "textures/fisktag/weapons/inventory/" + lower + ".png",
                "textures/fisktag/weapons/" + lower + ".png",
                "textures/items/" + lower + ".png"
        };
        for (String rel : candidates) {
            if (index.exists(domain, rel)) {
                return ResourceLocation.tryBuild(domain, rel);
            }
        }
        return null;
    }

    public synchronized WeaponDef get(String weaponType) {
        if (weaponType == null || weaponType.isEmpty()) return null;
        return weapons.get(FiskHeroes.namespace(weaponType.trim().toLowerCase(Locale.ROOT)));
    }

    public synchronized Collection<WeaponDef> getAll() {
        return Collections.unmodifiableCollection(weapons.values());
    }

    public synchronized int size() {
        return weapons.size();
    }

    public static String formatWeaponName(String rawPath) {
        if (rawPath == null || rawPath.isEmpty()) return "Weapon";
        String base = rawPath.contains(":") ? rawPath.substring(rawPath.indexOf(':') + 1) : rawPath;
        int slash = base.lastIndexOf('/');
        if (slash >= 0) base = base.substring(slash + 1);
        String[] parts = base.replace('_', ' ').replace('-', ' ').trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) sb.append(p.substring(1).toLowerCase(Locale.ROOT));
        }
        return sb.isEmpty() ? "Weapon" : sb.toString();
    }
}
