package com.fiskmods.heroes.common.hero;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.item.weapon.ItemFiskTagWeapon;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shared 1.21.1 definitions of FiskHeroes 1.7.10 {@code SpellType} (icons.png row v=83)
 * and {@code EquipmentType} (icons.png row v=65), plus hero power JSON loaders and
 * equipment ItemStack resolution for the Weapon Radial Wheel.
 */
public final class HeroSpellEquipment {
    private HeroSpellEquipment() {}

    public enum SpellType {
        EARTH_SWALLOWING(0, "fiskheroes:earth_swallowing", "Earth Swallowing", "wwadsw", 800, 8.0F),
        ATMOSPHERIC(1, "fiskheroes:atmospheric", "Atmospheric", "awds", 20, 2.0F),
        DUPLICATION(2, "fiskheroes:duplication", "Duplication", "adadaswad", 1200, 0.0F),
        WHIP(3, "fiskheroes:whip", "Eldritch Whip", "wssds", 50, 5.0F),
        BLINDNESS(4, "fiskheroes:blindness", "Blindness", "ssda", 100, 0.0F),
        DRONES(5, "fiskheroes:drones", "Drones", "dwasdsa", 600, 5.0F);

        public final int ordinalIdx;
        public final String id;
        public final String defaultName;
        public final String defaultSequence;
        public final int defaultCooldown;
        public final float defaultDamage;

        SpellType(int ordinalIdx, String id, String defaultName, String defaultSequence, int defaultCooldown, float defaultDamage) {
            this.ordinalIdx = ordinalIdx;
            this.id = id;
            this.defaultName = defaultName;
            this.defaultSequence = defaultSequence;
            this.defaultCooldown = defaultCooldown;
            this.defaultDamage = defaultDamage;
        }

        public String getTranslationKey() {
            return "spell." + id.replace(':', '.') + ".name";
        }

        public static SpellType byId(String raw) {
            if (raw == null || raw.isEmpty()) return null;
            String norm = FiskHeroes.namespace(raw.trim().toLowerCase(Locale.ROOT));
            for (SpellType t : values()) {
                if (t.id.equals(norm)) return t;
            }
            return null;
        }

        public static SpellType byOrdinal(int ord) {
            SpellType[] vals = values();
            return ord >= 0 && ord < vals.length ? vals[ord] : null;
        }
    }

    public record SpellEntry(SpellType type, String sequence, int maxCooldown, float damage, DamageProfile damageProfile) {
        public SpellEntry(SpellType type, String sequence, int maxCooldown, float damage) {
            this(type, sequence, maxCooldown, damage, new DamageProfile(damage));
        }
    }

    public enum EquipmentType {
        FISTS(0, "fiskheroes:fists", "Fists", 0, 0),
        BATARANG(1, "fiskheroes:batarang", "Batarang", 3, 40),
        FREEZE_GRENADE(2, "fiskheroes:freeze_grenade", "Freeze Grenade", 1, 400),
        SMOKE_PELLET(3, "fiskheroes:smoke_pellet", "Smoke Pellet", 2, 400),
        THROWING_STAR(4, "fiskheroes:throwing_star", "Throwing Star", 2, 60),
        GRENADE(5, "fiskheroes:grenade", "Grenade", 1, 400),
        STICKY_WEB(6, "fiskheroes:sticky_web", "Sticky Web", 6, 100),
        IMPACT_WEB(7, "fiskheroes:impact_web", "Impact Web", 6, 100),
        RAPID_WEBS(8, "fiskheroes:rapid_webs", "Rapid Webs", 6, 100),
        RICOCHET_WEB(9, "fiskheroes:ricochet_web", "Ricochet Web", 6, 100);

        public final int ordinalIdx;
        public final String id;
        public final String defaultName;
        public final int defaultUses;
        public final int defaultCooldown;

        EquipmentType(int ordinalIdx, String id, String defaultName, int defaultUses, int defaultCooldown) {
            this.ordinalIdx = ordinalIdx;
            this.id = id;
            this.defaultName = defaultName;
            this.defaultUses = defaultUses;
            this.defaultCooldown = defaultCooldown;
        }

        public String getTranslationKey() {
            return "equipment." + id.replace(':', '.') + ".name";
        }

        public static EquipmentType byId(String raw) {
            if (raw == null || raw.isEmpty()) return null;
            String norm = FiskHeroes.namespace(raw.trim().toLowerCase(Locale.ROOT));
            for (EquipmentType t : values()) {
                if (t.id.equals(norm)) return t;
            }
            return null;
        }
    }

    public record EquipmentEntry(EquipmentType type, int maxUses, int maxCooldown, DamageProfile damageProfile, int dissolveTime) {
        public EquipmentEntry(EquipmentType type, int maxUses, int maxCooldown) {
            this(type, maxUses, maxCooldown, null, 100);
        }
    }

    public static List<SpellEntry> getSpells(LivingEntity entity, Hero hero) {
        if (hero == null) return List.of();
        List<SpellEntry> list = new ArrayList<>();
        Set<SpellType> seen = EnumSet.noneOf(SpellType.class);

        for (ModifierEntry mod : hero.getEnabledModifiers(entity)) {
            if (mod.modifier != Modifier.SPELLCASTING) continue;
            JsonObject spellsObj = mod.getObject("spells");
            if (spellsObj == null) continue;
            for (Map.Entry<String, JsonElement> e : spellsObj.entrySet()) {
                SpellType st = SpellType.byId(e.getKey());
                if (st == null || !seen.add(st)) continue;
                String seq = st.defaultSequence;
                int cd = st.defaultCooldown;
                float dmg = st.defaultDamage;
                DamageProfile profile = null;
                if (e.getValue().isJsonObject()) {
                    JsonObject o = e.getValue().getAsJsonObject();
                    if (o.has("sequence") && o.get("sequence").isJsonPrimitive()) {
                        seq = o.get("sequence").getAsString().toLowerCase(Locale.ROOT);
                    }
                    if (o.has("cooldown") && o.get("cooldown").isJsonPrimitive()) {
                        cd = Math.max(0, o.get("cooldown").getAsInt());
                    }
                    if (o.has("damageProfile") && o.get("damageProfile").isJsonObject()) {
                        JsonObject dp = o.getAsJsonObject("damageProfile");
                        profile = DamageProfile.fromJson(dp);
                        if (dp.has("damage") && dp.get("damage").isJsonPrimitive()) {
                            dmg = dp.get("damage").getAsFloat();
                        }
                    }
                }
                if (profile == null) {
                    profile = new DamageProfile(dmg);
                }
                list.add(new SpellEntry(st, seq, cd, dmg, profile));
            }
        }
        return list;
    }

    public static List<EquipmentEntry> getEquipment(LivingEntity entity, Hero hero) {
        if (hero == null) return List.of();
        List<EquipmentEntry> list = new ArrayList<>();
        Set<EquipmentType> seen = EnumSet.noneOf(EquipmentType.class);
        boolean foundEquipmentModifier = false;

        for (ModifierEntry mod : hero.getEnabledModifiers(entity)) {
            if (mod.modifier != Modifier.EQUIPMENT) continue;
            foundEquipmentModifier = true;
            JsonObject eqObj = mod.getObject("equipment");
            if (eqObj == null) continue;
            for (Map.Entry<String, JsonElement> e : eqObj.entrySet()) {
                EquipmentType et = EquipmentType.byId(e.getKey());
                if (et == null || !seen.add(et)) continue;
                int uses = et.defaultUses;
                int cd = et.defaultCooldown;
                DamageProfile dp = null;
                int dissolveTime = 100;
                if (e.getValue().isJsonObject()) {
                    JsonObject o = e.getValue().getAsJsonObject();
                    if (o.has("uses") && o.get("uses").isJsonPrimitive()) {
                        uses = Math.max(1, o.get("uses").getAsInt());
                    }
                    if (o.has("cooldown") && o.get("cooldown").isJsonPrimitive()) {
                        cd = Math.max(1, o.get("cooldown").getAsInt());
                    }
                    if (o.has("dissolveTime") && o.get("dissolveTime").isJsonPrimitive()) {
                        dissolveTime = Math.max(0, o.get("dissolveTime").getAsInt());
                    }
                    if (o.has("damageProfile") && o.get("damageProfile").isJsonObject()) {
                        dp = DamageProfile.fromJson(o.getAsJsonObject("damageProfile"));
                    }
                }
                list.add(new EquipmentEntry(et, uses, cd, dp, dissolveTime));
            }
        }

        // Standard utility_belt.json omits an explicit "equipment" map -> default to Batman's classic trio
        if (list.isEmpty() && foundEquipmentModifier) {
            list.add(new EquipmentEntry(EquipmentType.BATARANG, EquipmentType.BATARANG.defaultUses, EquipmentType.BATARANG.defaultCooldown));
            list.add(new EquipmentEntry(EquipmentType.FREEZE_GRENADE, EquipmentType.FREEZE_GRENADE.defaultUses, EquipmentType.FREEZE_GRENADE.defaultCooldown));
            list.add(new EquipmentEntry(EquipmentType.SMOKE_PELLET, EquipmentType.SMOKE_PELLET.defaultUses, EquipmentType.SMOKE_PELLET.defaultCooldown));
        }
        return list;
    }

    private static final Pattern WEAPON_TYPE_PATTERN = Pattern.compile("WeaponType\\s*:\\s*\"?([a-zA-Z0-9_./:-]+)\"?");
    private static final Pattern HERO_TYPE_PATTERN = Pattern.compile("HeroType\\s*:\\s*\"?([a-zA-Z0-9_./:-]+)\"?");
    private static final Pattern DISPLAY_NAME_PATTERN = Pattern.compile("Name\\s*:\\s*(?:\"((?:\\\\.|[^\"])*)\"|([^,}]+))");
    private static final Pattern DISPLAY_LORE_PATTERN = Pattern.compile("Lore\\s*:\\s*\\[(.*?)]");
    private static final Pattern QUOTED_STRING_PATTERN = Pattern.compile("\"((?:\\\\.|[^\"])*)\"");
    private static final Pattern SUIT_TAG_PATTERN = Pattern.compile("Suit\\s*:\\s*\"?([a-zA-Z0-9_./:-]+)\"?");
    private static final Pattern DUAL_TAG_PATTERN = Pattern.compile("\\bDual\\s*:\\s*1b?\\b");
    private static final Pattern EMAG_TAG_PATTERN = Pattern.compile("\\bElectromagnetic\\s*:\\s*1b?\\b");

    /**
     * Resolves a HeroPack {@code addEquipment}/{@code addPrimaryEquipment} string (e.g.
     * {@code "fisktag:weapon{WeaponType:sabri:mjolnir}"},
     * {@code "fiskheroes:grappling_gun"}, or
     * {@code "fiskheroes:superhero_chestplate{HeroType:infinitystones:space_stone}"})
     * into a valid 1.21.1 {@link ItemStack} for suit {@code Equipment} NBT and the Weapon Radial Wheel.
     */
    public static ItemStack resolveEquipmentStack(String rawEquipId) {
        if (rawEquipId == null || rawEquipId.isEmpty()) return ItemStack.EMPTY;
        String base = rawEquipId.trim();
        String nbtPart = null;
        int brace = base.indexOf('{');
        if (brace >= 0) {
            nbtPart = base.substring(brace);
            base = base.substring(0, brace).trim();
        }
        int at = base.indexOf('@');
        if (at >= 0) {
            base = base.substring(0, at).trim();
        }

        String norm = FiskHeroes.namespace(base.toLowerCase(Locale.ROOT));

        // 1. Handle fisktag:weapon{WeaponType:domain:name, ...}
        if ("fisktag:weapon".equals(norm)) {
            if (nbtPart != null) {
                Matcher m = WEAPON_TYPE_PATTERN.matcher(nbtPart);
                if (m.find()) {
                    String wt = m.group(1).trim();
                    String customName = null;
                    Matcher nm = DISPLAY_NAME_PATTERN.matcher(nbtPart);
                    if (nm.find()) {
                        customName = unescapeNbtString(nm.group(1) != null ? nm.group(1) : nm.group(2).trim());
                    }
                    List<String> lore = new ArrayList<>();
                    Matcher lm = DISPLAY_LORE_PATTERN.matcher(nbtPart);
                    if (lm.find()) {
                        Matcher qm = QUOTED_STRING_PATTERN.matcher(lm.group(1));
                        while (qm.find()) {
                            lore.add(unescapeNbtString(qm.group(1)));
                        }
                    }
                    return ItemFiskTagWeapon.create(wt, customName, lore);
                }
            }
            return ItemStack.EMPTY;
        }

        // 2. Handle HeroType suit piece items (e.g. Infinity Stones, Mark 39 Jetpack)
        if (nbtPart != null && nbtPart.contains("HeroType:")) {
            Matcher hm = HERO_TYPE_PATTERN.matcher(nbtPart);
            if (hm.find()) {
                String heroType = hm.group(1).trim();
                HeroIteration iter = HeroIteration.lookup(heroType);
                if (iter != null) {
                    int slot = base.contains("helmet") ? 0 : base.contains("leggings") ? 2 : base.contains("boots") ? 3 : 1;
                    ItemStack suitPiece = iter.createArmor(slot);
                    if (!suitPiece.isEmpty()) {
                        CompoundTag cd = suitPiece.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
                        cd.putString("HeroType", iter.getName());
                        suitPiece.set(DataComponents.CUSTOM_DATA, CustomData.of(cd));
                        return suitPiece;
                    }
                }
            }
        }

        // 3. Handle fiskheroes:mini_suit{Suit:...}
        if ("fiskheroes:mini_suit".equals(norm)) {
            ItemStack mini = safeNewStack(ModItems.MINI_SUIT.get());
            if (!mini.isEmpty() && nbtPart != null) {
                Matcher sm = SUIT_TAG_PATTERN.matcher(nbtPart);
                if (sm.find()) {
                    String suitId = sm.group(1).trim();
                    mini.set(ModDataComponents.STORED_HERO.get(), suitId);
                    CompoundTag cd = new CompoundTag();
                    cd.putString("Suit", suitId);
                    mini.set(DataComponents.CUSTOM_DATA, CustomData.of(cd));
                }
            }
            return mini;
        }

        // 4. Known FiskHeroes 1.7.10 -> 1.21.1 mappings + vanilla/mod registry lookup
        try {
            Item item = switch (norm) {
                case "fiskheroes:captain_americas_shield", "fiskheroes:cap_shield" -> ModItems.CAPTAIN_AMERICAS_SHIELD.get();
                case "fiskheroes:compound_bow" -> ModItems.COMPOUND_BOW.get();
                case "fiskheroes:grappling_gun" -> ModItems.GRAPPLING_GUN.get();
                case "fiskheroes:cold_gun" -> ModItems.COLD_GUN.get();
                case "fiskheroes:heat_gun" -> ModItems.HEAT_GUN.get();
                case "fiskheroes:desert_eagle" -> ModItems.DESERT_EAGLE.get();
                case "fiskheroes:beretta_93r" -> ModItems.BERETTA_93R.get();
                case "fiskheroes:chronos_rifle" -> ModItems.CHRONOS_RIFLE.get();
                case "fiskheroes:rip_hunters_gun" -> ModItems.RIP_HUNTERS_GUN.get();
                default -> {
                    ResourceLocation rl = ResourceLocation.tryParse(norm);
                    Item reg = rl != null ? BuiltInRegistries.ITEM.getOptional(rl).orElse(Items.AIR) : Items.AIR;
                    if (reg != null && reg != Items.AIR) yield reg;
                    if (norm.contains("shield")) yield ModItems.CAPTAIN_AMERICAS_SHIELD.get();
                    if (norm.contains("bow")) yield ModItems.COMPOUND_BOW.get();
                    if (norm.contains("grapple")) yield ModItems.GRAPPLING_GUN.get();
                    if (norm.contains("sword") || norm.contains("katana") || norm.contains("blade")) yield Items.IRON_SWORD;
                    yield Items.AIR;
                }
            };
            if (item == Items.AIR) return ItemStack.EMPTY;
            ItemStack out = new ItemStack(item);
            if (nbtPart != null) {
                CompoundTag cd = out.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
                boolean changed = false;
                if (DUAL_TAG_PATTERN.matcher(nbtPart).find()) {
                    out.set(ModDataComponents.DUAL_WIELD.get(), true);
                    cd.putByte("Dual", (byte) 1);
                    changed = true;
                }
                if (EMAG_TAG_PATTERN.matcher(nbtPart).find()) {
                    out.set(ModDataComponents.ELECTROMAGNETIC.get(), true);
                    cd.putByte("Electromagnetic", (byte) 1);
                    changed = true;
                }
                Matcher nm = DISPLAY_NAME_PATTERN.matcher(nbtPart);
                if (nm.find()) {
                    String customName = unescapeNbtString(nm.group(1) != null ? nm.group(1) : nm.group(2).trim());
                    if (customName != null && !customName.isEmpty()) {
                        out.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal(customName));
                    }
                }
                if (changed) {
                    out.set(DataComponents.CUSTOM_DATA, CustomData.of(cd));
                }
            }
            return out;
        } catch (Throwable ignored) {
            return ItemStack.EMPTY;
        }
    }

    private static ItemStack safeNewStack(Item item) {
        try {
            return item != null ? new ItemStack(item) : ItemStack.EMPTY;
        } catch (Throwable ignored) {
            return ItemStack.EMPTY;
        }
    }

    private static String unescapeNbtString(String s) {
        if (s == null || s.indexOf('\\') < 0) return s;
        return s.replace("\\\"", "\"").replace("\\\\", "\\");
    }
}
