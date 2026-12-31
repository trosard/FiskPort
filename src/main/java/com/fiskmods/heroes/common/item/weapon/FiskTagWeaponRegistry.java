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
            ResourceLocation iconTexture,
            int pelletCount,
            float spread,
            float projectileSpeed,
            String projectileType,
            boolean canScope,
            float scopeZoom,
            int maxAmmo,
            int reloadTicks
    ) {
        public WeaponDef(
                String id,
                String displayName,
                String permission,
                String holdingPose,
                int cooldown,
                float damage,
                float meleeAttackDamage,
                boolean hasProjectiles,
                ResourceLocation iconTexture
        ) {
            this(id, displayName, permission, holdingPose, cooldown, damage, meleeAttackDamage,
                    hasProjectiles, iconTexture, 1, 0.35F, 3.0F, "BULLET", false, 0.5F, 12, 24);
        }
    }

    private final Map<String, WeaponDef> weapons = new LinkedHashMap<>();
    private final Map<String, Map<String, String>> weaponSounds = new LinkedHashMap<>();

    public synchronized void clear() {
        weapons.clear();
        weaponSounds.clear();
    }

    public synchronized int loadAll() {
        weapons.clear();
        weaponSounds.clear();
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
                JsonObject firstProj = null;
                if (obj.has("projectiles") && obj.get("projectiles").isJsonArray()) {
                    JsonArray arr = obj.getAsJsonArray("projectiles");
                    hasProjectiles = !arr.isEmpty();
                    if (hasProjectiles && arr.get(0).isJsonObject()) {
                        firstProj = arr.get(0).getAsJsonObject();
                    }
                }

                float meleeDmg = hasProjectiles ? 4.0F : 7.0F;
                if (obj.has("melee") && obj.get("melee").isJsonObject()) {
                    JsonObject melee = obj.getAsJsonObject("melee");
                    if (melee.has("attackDamage") && melee.get("attackDamage").isJsonPrimitive()) {
                        meleeDmg = Math.max(1.0F, melee.get("attackDamage").getAsFloat());
                    }
                }

                String lowerId = id.toLowerCase(Locale.ROOT);
                boolean isShotgun = lowerId.contains("shotgun") || lowerId.contains("scatter");
                boolean isSniper = lowerId.contains("sniper") || lowerId.contains("rifle");
                boolean isEnergyId = lowerId.contains("plasma") || lowerId.contains("laser") || lowerId.contains("beam");

                int pelletCount = isShotgun ? 6 : 1;
                if (obj.has("pelletCount") && obj.get("pelletCount").isJsonPrimitive()) {
                    pelletCount = Math.max(1, obj.get("pelletCount").getAsInt());
                } else if (firstProj != null && firstProj.has("count") && firstProj.get("count").isJsonPrimitive()) {
                    pelletCount = Math.max(1, firstProj.get("count").getAsInt());
                }

                float spread = isShotgun ? 5.5F : 0.35F;
                if (obj.has("spread") && obj.get("spread").isJsonPrimitive()) {
                    spread = Math.max(0.0F, obj.get("spread").getAsFloat());
                } else if (firstProj != null && firstProj.has("spread") && firstProj.get("spread").isJsonPrimitive()) {
                    spread = Math.max(0.0F, firstProj.get("spread").getAsFloat());
                }

                float projectileSpeed = 3.0F;
                if (obj.has("projectileSpeed") && obj.get("projectileSpeed").isJsonPrimitive()) {
                    projectileSpeed = Math.max(0.5F, obj.get("projectileSpeed").getAsFloat());
                } else if (firstProj != null && firstProj.has("speed") && firstProj.get("speed").isJsonPrimitive()) {
                    float rawSpd = firstProj.get("speed").getAsFloat();
                    projectileSpeed = rawSpd > 10.0F ? Math.min(4.5F, rawSpd / 10.0F) : Math.max(0.5F, rawSpd);
                }

                String projectileType = isEnergyId ? "LASER" : "BULLET";
                if (obj.has("projectileType") && obj.get("projectileType").isJsonPrimitive()) {
                    projectileType = obj.get("projectileType").getAsString().toUpperCase(Locale.ROOT);
                } else if (firstProj != null && firstProj.has("type") && firstProj.get("type").isJsonPrimitive()) {
                    String rawType = firstProj.get("type").getAsString().toUpperCase(Locale.ROOT);
                    boolean isBulletDamage = false;
                    if (obj.has("damageProfile") && obj.get("damageProfile").isJsonObject()) {
                        JsonObject dp = obj.getAsJsonObject("damageProfile");
                        if (dp.has("types") && dp.get("types").isJsonObject() && dp.getAsJsonObject("types").has("BULLET")) {
                            isBulletDamage = true;
                        }
                    }
                    if (!isBulletDamage && (rawType.contains("LASER") || rawType.contains("BEAM") || rawType.contains("PLASMA"))) {
                        projectileType = rawType.contains("PLASMA") ? "PLASMA"
                                : rawType.contains("BEAM") ? "BEAM" : "LASER";
                    } else if (isBulletDamage) {
                        projectileType = "BULLET";
                    }
                }

                boolean canScope = isSniper;
                float scopeZoom = isSniper ? 0.30F : 0.5F;
                if (obj.has("canScope") && obj.get("canScope").isJsonPrimitive()) {
                    canScope = obj.get("canScope").getAsBoolean();
                } else if (obj.has("scope")) {
                    if (obj.get("scope").isJsonPrimitive() && obj.get("scope").getAsJsonPrimitive().isBoolean()) {
                        canScope = obj.get("scope").getAsBoolean();
                    } else if (obj.get("scope").isJsonObject()) {
                        canScope = true;
                        JsonObject sc = obj.getAsJsonObject("scope");
                        if (sc.has("zoom") && sc.get("zoom").isJsonPrimitive()) {
                            scopeZoom = Math.max(0.1F, Math.min(1.0F, sc.get("zoom").getAsFloat()));
                        }
                    }
                }
                if (obj.has("scopeZoom") && obj.get("scopeZoom").isJsonPrimitive()) {
                    scopeZoom = Math.max(0.1F, Math.min(1.0F, obj.get("scopeZoom").getAsFloat()));
                }

                int maxAmmo = isShotgun ? 6 : (isSniper ? 5 : 12);
                int reloadTicks = 24;
                if (obj.has("maxAmmo") && obj.get("maxAmmo").isJsonPrimitive()) {
                    maxAmmo = Math.max(1, obj.get("maxAmmo").getAsInt());
                } else if (obj.has("ammo")) {
                    if (obj.get("ammo").isJsonPrimitive()) {
                        maxAmmo = Math.max(1, obj.get("ammo").getAsInt());
                    } else if (obj.get("ammo").isJsonObject()) {
                        JsonObject ao = obj.getAsJsonObject("ammo");
                        if (ao.has("amount") && ao.get("amount").isJsonPrimitive()) {
                            maxAmmo = Math.max(1, ao.get("amount").getAsInt());
                        }
                        if (ao.has("reloadTime") && ao.get("reloadTime").isJsonPrimitive()) {
                            reloadTicks = Math.max(4, ao.get("reloadTime").getAsInt());
                        }
                    }
                } else if (obj.has("magazine") && obj.get("magazine").isJsonPrimitive()) {
                    maxAmmo = Math.max(1, obj.get("magazine").getAsInt());
                }

                if (obj.has("reloadTicks") && obj.get("reloadTicks").isJsonPrimitive()) {
                    reloadTicks = Math.max(4, obj.get("reloadTicks").getAsInt());
                } else if (obj.has("reloadTime") && obj.get("reloadTime").isJsonPrimitive()) {
                    reloadTicks = Math.max(4, obj.get("reloadTime").getAsInt());
                }

                ResourceLocation icon = resolveWeaponIcon(index, domain, path);
                weapons.put(id, new WeaponDef(id, displayName, permission, holdingPose, cooldown, damage, meleeDmg,
                        hasProjectiles, icon, pelletCount, spread, projectileSpeed, projectileType,
                        canScope, scopeZoom, maxAmmo, reloadTicks));
                if (obj.has("soundEvents") && obj.get("soundEvents").isJsonObject()) {
                    Map<String, String> soundMap = new LinkedHashMap<>();
                    for (var entry : obj.getAsJsonObject("soundEvents").entrySet()) {
                        if (entry.getValue().isJsonPrimitive()) {
                            soundMap.put(entry.getKey().toUpperCase(Locale.ROOT), entry.getValue().getAsString());
                        } else if (entry.getValue().isJsonArray() && !entry.getValue().getAsJsonArray().isEmpty()
                                && entry.getValue().getAsJsonArray().get(0).isJsonPrimitive()) {
                            soundMap.put(entry.getKey().toUpperCase(Locale.ROOT),
                                    entry.getValue().getAsJsonArray().get(0).getAsString());
                        }
                    }
                    if (!soundMap.isEmpty()) {
                        weaponSounds.put(id, soundMap);
                    }
                }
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

    public synchronized String getSoundEvent(String weaponType, String trigger) {
        if (weaponType == null || trigger == null) return null;
        Map<String, String> map = weaponSounds.get(FiskHeroes.namespace(weaponType.trim().toLowerCase(Locale.ROOT)));
        return map != null ? map.get(trigger.toUpperCase(Locale.ROOT)) : null;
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
