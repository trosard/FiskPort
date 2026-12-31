package com.fiskmods.heroes.pack;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.config.Rule;
import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.hero.AttributeProfile;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.ModifierEntry;
import com.fiskmods.heroes.common.hero.Tier;
import com.fiskmods.heroes.pack.accessor.JSAttributeProfile;
import com.fiskmods.heroes.pack.accessor.JSDataManager;
import com.fiskmods.heroes.pack.accessor.JSItem;
import com.fiskmods.heroes.pack.accessor.JSModifier;
import com.fiskmods.heroes.pack.accessor.JSRule;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.fiskmods.heroes.pack.accessor.entity.JSPlayer;
import com.fiskmods.heroes.pack.js.JSJsonHelper;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.openjdk.nashorn.api.scripting.JSObject;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * JavaScript-facing builder exposed as the `hero` argument to every Heropack hero `init(hero)` script.
 */
public class JSHero {
    /** Optional diagnostic listener used by tests to assert zero JS exceptions across all heroes. */
    public static volatile BiConsumer<String, Throwable> ERROR_LISTENER = null;

    private static void reportError(String context, Throwable ex) {
        BiConsumer<String, Throwable> listener = ERROR_LISTENER;
        if (listener != null) {
            listener.accept(context, ex);
        }
    }

    private String name;
    private String version;
    private String[] aliases;
    private Tier tier = Tier.T1;
    private boolean hidden;
    private final String[] armor = new String[4];
    private final List<String> powers = new ArrayList<>();
    private final List<String> equipment = new ArrayList<>();
    private final List<Hero.WeaponEntry> primaryEquipment = new ArrayList<>();
    private final AttributeProfile defaultAttributes = new AttributeProfile();
    private final Map<String, AttributeProfile> attributes = new HashMap<>();
    private final Map<String, DamageProfile> damageProfiles = new HashMap<>();
    private final Map<String, JSObject> keyBindingFuncs = new HashMap<>();
    private final Map<String, Integer> keyBindings = new LinkedHashMap<>();
    private final Map<String, String> keyBindNames = new HashMap<>();
    private final Map<String, Object> functions = new HashMap<>();
    private final Map<String, Set<String>> soundEvents = new HashMap<>();
    private final Map<String, Hero.SoundOverrideProfile> soundOverrides = new LinkedHashMap<>();

    private JSObject hasPropertyFn;
    private JSObject hasPermissionFn;
    private JSObject isModifierEnabledFn;
    private JSObject isKeyBindEnabledFn;
    private JSObject ruleValueModifierFn;
    private JSObject onToggleMaskFn;
    private JSObject tickHandlerFn;
    private JSObject attributeProfileFn;
    private JSObject damageProfileFn;
    private Object defaultScaleSupplier;
    private JSObject tierOverrideFn;

    public void setName(String name) { this.name = name; }
    public void setVersion(String version) { this.version = version; }
    public void setAliases(String... aliases) { this.aliases = aliases; }

    public void setTier(int tier) {
        if (tier < 1 || tier > 10) {
            throw new IllegalArgumentException("tier (" + tier + ") must be between 1 and 10");
        }
        this.tier = Tier.get(tier);
    }

    public void hide() { this.hidden = true; }
    public void setCosmic() {}

    public void setHelmet(String name) { this.armor[0] = name; }
    public void setChestplate(String name) { this.armor[1] = name; }
    public void setLeggings(String name) { this.armor[2] = name; }
    public void setBoots(String name) { this.armor[3] = name; }

    public void addEquipment(String key) { this.equipment.add(key); }
    public void addEquipment(String id, int metadata) { this.equipment.add(id + "@" + metadata); }
    public void addEquipment(String id, String nbt) { this.equipment.add(id + nbt); }
    public void addEquipment(String id, int metadata, String nbt) { this.equipment.add(id + "@" + metadata + nbt); }

    public void addPrimaryEquipment(String key, boolean included) {
        addPrimaryEquipment(key, included, null);
    }

    public void addPrimaryEquipment(String key, boolean included, Object predicate) {
        this.equipment.add(key);
        Predicate<ItemStack> pred = null;
        if (predicate instanceof JSObject js && js.isFunction()) {
            pred = stack -> {
                try {
                    return toBool(js.call(null, JSItem.wrap(stack)), false);
                } catch (Throwable ex) {
                    reportError("primaryEquipment(" + key + ")", ex);
                    return false;
                }
            };
        }
        this.primaryEquipment.add(new Hero.WeaponEntry(key, included, pred));
    }

    public void setPrimaryEquipment(String key) {
        addPrimaryEquipment(key, true, null);
    }

    public void addPowers(String... names) {
        if (names != null) {
            Collections.addAll(this.powers, names);
        }
    }

    public void addAttribute(String key, double value, int operator) {
        this.defaultAttributes.addAttribute(key, value, operator);
    }

    public void addKeyBind(String id, String name, int key) {
        this.keyBindings.put(id, key);
        this.keyBindNames.put(id, name);
    }

    public void addKeyBindFunc(String id, Object func, String name, int key) {
        addKeyBind(id, name, key);
        if (func instanceof JSObject js && js.isFunction()) {
            this.keyBindingFuncs.put(id, js);
        }
    }

    public void addAttributeProfile(String key, Object func) {
        AttributeProfile profile = new AttributeProfile();
        if (func instanceof JSObject js && js.isFunction()) {
            js.call(null, JSAttributeProfile.wrap(profile));
        }
        this.attributes.put(key, profile);
    }

    public void setAttributeProfile(Object func) {
        this.attributeProfileFn = asFunction(func);
    }

    public void addDamageProfile(String key, Object obj) {
        if (key == null || obj == null) return;
        String json = JSJsonHelper.toJsonString(obj);
        this.damageProfiles.put(key, DamageProfile.fromJson(json));
    }

    public void setDamageProfile(Object func) {
        this.damageProfileFn = asFunction(func);
    }

    public void setHasProperty(Object func) { this.hasPropertyFn = asFunction(func); }
    public void setHasPermission(Object func) { this.hasPermissionFn = asFunction(func); }
    public void setModifierEnabled(Object func) { this.isModifierEnabledFn = asFunction(func); }
    public void setKeyBindEnabled(Object func) { this.isKeyBindEnabledFn = asFunction(func); }
    public void setOnToggleMask(Object func) { this.onToggleMaskFn = asFunction(func); }
    public void setDefaultScale(Object scaleOrFn) { this.defaultScaleSupplier = scaleOrFn; }
    public void setTierOverride(Object func) { this.tierOverrideFn = asFunction(func); }
    public void setRuleValueModifier(Object func) { this.ruleValueModifierFn = asFunction(func); }
    public void setTickHandler(Object func) { this.tickHandlerFn = asFunction(func); }

    public void supplyFunction(String key, Object fnOrValue) {
        if (fnOrValue instanceof JSObject js && !js.isFunction()) {
            JsonElement el = JSJsonHelper.toJsonElement(fnOrValue);
            this.functions.put(key, el);
        } else {
            this.functions.put(key, fnOrValue);
        }
    }

    public void addSoundEvent(String trigger, Object eventOrArray) {
        if (trigger == null || eventOrArray == null) return;
        Set<String> set = this.soundEvents.computeIfAbsent(trigger, k -> new LinkedHashSet<>());
        if (eventOrArray instanceof String s) {
            set.add(s);
        } else if (eventOrArray instanceof String[] arr) {
            Collections.addAll(set, arr);
        } else if (eventOrArray instanceof JSObject js && js.isArray()) {
            for (Object v : js.values()) {
                if (v != null) set.add(String.valueOf(v));
            }
        }
    }

    public void addSoundOverrides(String key, Object obj) {
        if (key == null || key.isBlank() || obj == null) return;
        try {
            JsonElement rootEl = JSJsonHelper.toJsonElement(obj);
            if (rootEl == null || !rootEl.isJsonObject()) return;
            JsonObject root = rootEl.getAsJsonObject();

            Map<String, Set<String>> suitMap = new LinkedHashMap<>();
            if (root.has("suit") && root.get("suit").isJsonObject()) {
                parseSoundTriggers(root.getAsJsonObject("suit"), suitMap);
            }

            Map<Hero.ModifierTarget, Map<String, Set<String>>> powersMap = new LinkedHashMap<>();
            if (root.has("powers") && root.get("powers").isJsonObject()) {
                JsonObject powersObj = root.getAsJsonObject("powers");
                for (Map.Entry<String, JsonElement> pe : powersObj.entrySet()) {
                    if (!pe.getValue().isJsonObject()) continue;
                    String powerId = FiskHeroes.namespace(pe.getKey().toLowerCase(Locale.ROOT));
                    JsonObject modsObj = pe.getValue().getAsJsonObject();
                    for (Map.Entry<String, JsonElement> me : modsObj.entrySet()) {
                        if (!me.getValue().isJsonObject()) continue;
                        String rawModKey = me.getKey();
                        String modId = rawModKey;
                        String subId = null;
                        int bar = rawModKey.indexOf('|');
                        if (bar >= 0) {
                            modId = rawModKey.substring(0, bar);
                            subId = rawModKey.substring(bar + 1).toLowerCase(Locale.ROOT);
                        }
                        String normModId = FiskHeroes.namespace(modId.toLowerCase(Locale.ROOT));
                        if (subId == null) {
                            subId = normModId;
                        }
                        Map<String, Set<String>> trigMap = new LinkedHashMap<>();
                        parseSoundTriggers(me.getValue().getAsJsonObject(), trigMap);
                        if (!trigMap.isEmpty()) {
                            powersMap.put(new Hero.ModifierTarget(powerId, normModId, subId), trigMap);
                        }
                    }
                }
            }

            if (!suitMap.isEmpty() || !powersMap.isEmpty()) {
                this.soundOverrides.put(key.toUpperCase(Locale.ROOT), new Hero.SoundOverrideProfile(suitMap, powersMap));
            }
        } catch (Throwable ex) {
            reportError("addSoundOverrides(" + key + ")", ex);
            FiskHeroes.LOGGER.debug("Failed parsing sound overrides '{}': {}", key, ex.getMessage());
        }
    }

    private static void parseSoundTriggers(JsonObject obj, Map<String, Set<String>> out) {
        for (Map.Entry<String, JsonElement> te : obj.entrySet()) {
            JsonElement val = te.getValue();
            if (val == null || val.isJsonNull()) continue;
            String trigKey = te.getKey().toUpperCase(Locale.ROOT);
            if (val.isJsonPrimitive()) {
                Set<String> events = out.computeIfAbsent(trigKey, k -> new LinkedHashSet<>());
                String s = val.getAsString();
                if (!s.isEmpty()) events.add(s);
            } else if (val.isJsonArray()) {
                Set<String> events = out.computeIfAbsent(trigKey, k -> new LinkedHashSet<>());
                for (JsonElement item : val.getAsJsonArray()) {
                    if (item != null && item.isJsonPrimitive()) {
                        String s = item.getAsString();
                        if (!s.isEmpty()) events.add(s);
                    }
                }
            }
        }
    }

    private static JSObject asFunction(Object obj) {
        return obj instanceof JSObject js && js.isFunction() ? js : null;
    }

    private static boolean toBool(Object res, boolean def) {
        if (res instanceof Boolean b) return b;
        if (res instanceof Number n) return n.doubleValue() != 0.0;
        return def;
    }

    public Hero build() {
        boolean hasAnyArmor = false;
        for (String a : armor) {
            if (a != null && !a.isEmpty()) {
                hasAnyArmor = true;
                break;
            }
        }
        if (!hasAnyArmor) {
            throw new IllegalArgumentException("Hero must specify at least one armor piece!");
        }
        return new HeroJS();
    }

    private class HeroJS extends Hero {
        private final Map<String, Predicate<Player>> funcKeyMap;
        private final Map<String, Set<String>> heroSoundEvents;

        HeroJS() {
            Map<String, Predicate<Player>> map = new LinkedHashMap<>();
            for (Map.Entry<String, JSObject> e : keyBindingFuncs.entrySet()) {
                JSObject fn = e.getValue();
                map.put(e.getKey(), player -> {
                    try {
                        Object res = fn.call(null, JSPlayer.wrapPlayer(player), JSDataManager.INSTANCE);
                        return toBool(res, false);
                    } catch (Throwable ex) {
                        reportError("keyBindFunc(" + getName() + ", " + e.getKey() + ")", ex);
                        FiskHeroes.LOGGER.debug("KeyBindFunc '{}' error on {}: {}", e.getKey(), getName(), ex.getMessage());
                        return false;
                    }
                });
            }
            this.funcKeyMap = Collections.unmodifiableMap(map);

            Map<String, Set<String>> sMap = new LinkedHashMap<>();
            for (Map.Entry<String, Set<String>> e : soundEvents.entrySet()) {
                if (e.getKey() != null && e.getValue() != null && !e.getValue().isEmpty()) {
                    sMap.put(e.getKey().toUpperCase(Locale.ROOT), Collections.unmodifiableSet(new LinkedHashSet<>(e.getValue())));
                }
            }
            this.heroSoundEvents = Collections.unmodifiableMap(sMap);
        }

        @Override
        protected void init() {
            for (int i = 0; i < 4; i++) {
                if (armor[i] != null) {
                    setArmor(i, armor[i]);
                }
            }
            for (AttributeProfile prof : attributes.values()) {
                prof.postInit(defaultAttributes);
            }
            for (String p : powers) {
                addPowerId(p);
            }
            for (String eq : equipment) {
                addEquipmentId(eq);
            }
            for (Hero.WeaponEntry we : primaryEquipment) {
                addWeaponEntry(we);
            }
            for (Map.Entry<String, Hero.SoundOverrideProfile> e : soundOverrides.entrySet()) {
                addSoundOverride(e.getKey(), e.getValue());
            }
        }

        @Override
        public String getNameKey() { return name; }

        @Override
        public Tier getTier() { return tier; }

        @Override
        public String getVersion() { return version; }

        @Override
        public String[] getAliases() { return aliases; }

        @Override
        public boolean isHidden() { return hidden; }

        @Override
        public int getKeyBinding(String keyId) {
            return keyBindings.getOrDefault(keyId, 0);
        }

        @Override
        public Map<String, Integer> getKeyBindings() {
            return Collections.unmodifiableMap(keyBindings);
        }

        @Override
        public Set<String> getKeyBindsMatching(int abilitySlot) {
            Set<String> result = new LinkedHashSet<>();
            for (Map.Entry<String, Integer> e : keyBindings.entrySet()) {
                if (e.getValue() == abilitySlot) result.add(e.getKey());
            }
            return result;
        }

        @Override
        public Map<String, Predicate<Player>> getKeyBindFuncs() {
            return funcKeyMap;
        }

        @Override
        public String getKeyName(String keyId) {
            return keyBindNames.getOrDefault(keyId, "Unknown");
        }

        @Override
        public Set<String> getSoundEvents(String trigger) {
            if (trigger == null) return Collections.emptySet();
            return heroSoundEvents.getOrDefault(trigger.toUpperCase(Locale.ROOT), Collections.emptySet());
        }

        @Override
        public void onTick(LivingEntity entity) {
            if (tickHandlerFn != null && entity != null) {
                try {
                    tickHandlerFn.call(null, JSEntity.wrap(entity), JSDataManager.INSTANCE);
                } catch (Throwable ex) {
                    reportError("onTick(" + getName() + ")", ex);
                    FiskHeroes.LOGGER.debug("TickHandler error on {}: {}", getName(), ex.getMessage());
                }
            }
        }

        @Override
        public boolean hasProperty(LivingEntity entity, Property property) {
            if (hasPropertyFn == null) return false;
            try {
                return toBool(hasPropertyFn.call(null, JSEntity.wrap(entity), property.name()), false);
            } catch (Throwable ex) {
                reportError("hasProperty(" + getName() + ", " + property.name() + ")", ex);
                return false;
            }
        }

        @Override
        public boolean hasPermission(LivingEntity entity, String permission) {
            if (hasPermissionFn == null) return false;
            try {
                return toBool(hasPermissionFn.call(null, JSEntity.wrap(entity), permission), false);
            } catch (Throwable ex) {
                reportError("hasPermission(" + getName() + ", " + permission + ")", ex);
                return false;
            }
        }

        @Override
        public boolean isModifierEnabled(LivingEntity entity, ModifierEntry entry) {
            if (isModifierEnabledFn == null) return true;
            try {
                return toBool(isModifierEnabledFn.call(null, JSEntity.wrap(entity), JSModifier.wrap(entry)), false);
            } catch (Throwable ex) {
                reportError("isModifierEnabled(" + getName() + ", " + entry.modifier.getName() + ")", ex);
                FiskHeroes.LOGGER.debug("isModifierEnabled error on {} ({}): {}", getName(), entry.modifier.getName(), ex.getMessage());
                return false;
            }
        }

        @Override
        public boolean isKeyBindEnabled(LivingEntity entity, String keyBind) {
            if (isKeyBindEnabledFn == null) return true;
            try {
                return toBool(isKeyBindEnabledFn.call(null, JSEntity.wrap(entity), keyBind), false);
            } catch (Throwable ex) {
                reportError("isKeyBindEnabled(" + getName() + ", " + keyBind + ")", ex);
                FiskHeroes.LOGGER.debug("isKeyBindEnabled error on {} ({}): {}", getName(), keyBind, ex.getMessage());
                return false;
            }
        }

        @Override
        public void onToggleMask(LivingEntity entity, boolean open) {
            if (onToggleMaskFn != null) {
                try {
                    onToggleMaskFn.call(null, JSEntity.wrap(entity), open);
                } catch (Throwable ignored) {}
            }
        }

        @Override
        public <T> Object modifyRuleValue(LivingEntity entity, Rule<T> rule, T value) {
            if (ruleValueModifierFn == null) return value;
            try {
                Object res = ruleValueModifierFn.call(null, JSEntity.wrap(entity), JSRule.wrap(rule, value));
                return res != null ? res : value;
            } catch (Throwable ex) {
                return value;
            }
        }

        @Override
        public float getDefaultScale(LivingEntity entity) {
            if (defaultScaleSupplier == null) return 1.0F;
            if (defaultScaleSupplier instanceof Number n) return n.floatValue();
            if (defaultScaleSupplier instanceof JSObject js && js.isFunction()) {
                try {
                    Object res = js.call(null, JSEntity.wrap(entity));
                    if (res instanceof Number n) return n.floatValue();
                } catch (Throwable ignored) {}
            }
            return 1.0F;
        }

        @Override
        public Object getFuncObject(LivingEntity entity, String key) {
            Object val = functions.get(key);
            if (val instanceof JSObject js && js.isFunction()) {
                try {
                    return js.call(null, JSEntity.wrap(entity));
                } catch (Throwable ex) {
                    return null;
                }
            }
            return val;
        }

        @Override
        public AttributeProfile getAttributeProfile(LivingEntity entity) {
            if (entity != null && attributeProfileFn != null) {
                try {
                    Object res = attributeProfileFn.call(null, JSEntity.wrap(entity));
                    if (res instanceof String profileName) {
                        AttributeProfile prof = attributes.get(profileName);
                        if (prof != null) return prof;
                    }
                } catch (Throwable ex) {
                    reportError("getAttributeProfile(" + getName() + ")", ex);
                }
            }
            return defaultAttributes;
        }

        @Override
        public Tier getEffectiveTier(LivingEntity entity) {
            if (entity != null && tierOverrideFn != null) {
                try {
                    Object res = tierOverrideFn.call(null, JSEntity.wrap(entity));
                    if (res instanceof Number n) {
                        int t = n.intValue();
                        return t <= 0 ? null : Tier.get(t);
                    }
                } catch (Throwable ex) {
                    reportError("getEffectiveTier(" + getName() + ")", ex);
                }
            }
            return getTier();
        }

        @Override
        public boolean getFuncBoolean(LivingEntity entity, String name, boolean fallback) {
            Object val = getFuncObject(entity, name);
            return val != null ? toBool(val, fallback) : fallback;
        }

        @Override
        public DamageProfile getMeleeDamageProfile(LivingEntity entity) {
            if (damageProfiles.isEmpty()) return null;
            if (damageProfileFn != null) {
                if (entity == null) return null;
                try {
                    Object res = damageProfileFn.call(null, JSEntity.wrap(entity));
                    return (res instanceof String key) ? damageProfiles.get(key) : null;
                } catch (Throwable ignored) {
                    return null;
                }
            }
            return damageProfiles.values().iterator().next();
        }

        @Override
        public DamageProfile getDamageProfileByName(String name) {
            if (name == null || damageProfiles.isEmpty()) return null;
            return damageProfiles.get(name);
        }
    }
}
