package com.fiskmods.heroes.common.hero;

import com.fiskmods.heroes.common.config.Rule;
import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.item.weapon.ItemFiskTagWeapon;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Stream;

public abstract class Hero implements Comparable<Hero> {
    public record WeaponEntry(String rawSpec, boolean included, Predicate<ItemStack> predicate) {
        public ItemStack resolveTemplate() {
            return HeroSpellEquipment.resolveEquipmentStack(rawSpec);
        }

        public boolean matches(ItemStack candidate) {
            if (candidate == null || candidate.isEmpty()) return false;
            String spec = rawSpec != null ? rawSpec.trim().toLowerCase(Locale.ROOT) : "";
            boolean isFiskTagSpec = spec.startsWith("fisktag:weapon");
            boolean isHeroPieceSpec = spec.contains("herotype:");

            if (isFiskTagSpec) {
                if (!(candidate.getItem() instanceof ItemFiskTagWeapon)) return false;
            } else if (isHeroPieceSpec) {
                if (!(candidate.getItem() instanceof ItemHeroArmor)) return false;
            } else {
                ItemStack tpl = resolveTemplate();
                if (!tpl.isEmpty() && candidate.getItem() != tpl.getItem()) {
                    return false;
                }
            }

            if (predicate != null) {
                return predicate.test(candidate);
            }

            ItemStack tpl = resolveTemplate();
            if (tpl.isEmpty()) return false;
            if (isFiskTagSpec) {
                String expectedWt = ItemFiskTagWeapon.getWeaponType(tpl);
                String actualWt = ItemFiskTagWeapon.getWeaponType(candidate);
                return !expectedWt.isEmpty() && expectedWt.equalsIgnoreCase(actualWt);
            }
            if (isHeroPieceSpec) {
                HeroIteration expectedIter = ItemHeroArmor.get(tpl);
                HeroIteration actualIter = ItemHeroArmor.get(candidate);
                return expectedIter != null && actualIter != null
                        && expectedIter.getName().equalsIgnoreCase(actualIter.getName());
            }
            return candidate.getItem() == tpl.getItem();
        }
    }

    public record ModifierTarget(String power, String modifier, String id) {
        public boolean matches(String powerId, String modifierId, String entryId) {
            if (!Objects.equals(this.power, powerId) || !Objects.equals(this.modifier, modifierId)) {
                return false;
            }
            if (this.id == null) {
                return true;
            }
            return Objects.equals(this.id, entryId);
        }
    }

    public static final class SoundOverrideProfile {
        public static final SoundOverrideProfile EMPTY = new SoundOverrideProfile(Collections.emptyMap(), Collections.emptyMap());

        private final Map<String, Set<String>> suitSounds;
        private final Map<ModifierTarget, Map<String, Set<String>>> powerSounds;

        public SoundOverrideProfile(Map<String, Set<String>> suitSounds, Map<ModifierTarget, Map<String, Set<String>>> powerSounds) {
            Map<String, Set<String>> sCopy = new LinkedHashMap<>();
            if (suitSounds != null) {
                for (Map.Entry<String, Set<String>> e : suitSounds.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null) {
                        sCopy.put(e.getKey().toUpperCase(Locale.ROOT), Collections.unmodifiableSet(new LinkedHashSet<>(e.getValue())));
                    }
                }
            }
            this.suitSounds = Collections.unmodifiableMap(sCopy);

            Map<ModifierTarget, Map<String, Set<String>>> pCopy = new LinkedHashMap<>();
            if (powerSounds != null) {
                for (Map.Entry<ModifierTarget, Map<String, Set<String>>> e : powerSounds.entrySet()) {
                    if (e.getKey() == null || e.getValue() == null || e.getValue().isEmpty()) continue;
                    Map<String, Set<String>> trigCopy = new LinkedHashMap<>();
                    for (Map.Entry<String, Set<String>> te : e.getValue().entrySet()) {
                        if (te.getKey() != null && te.getValue() != null) {
                            trigCopy.put(te.getKey().toUpperCase(Locale.ROOT), Collections.unmodifiableSet(new LinkedHashSet<>(te.getValue())));
                        }
                    }
                    if (!trigCopy.isEmpty()) {
                        pCopy.put(e.getKey(), Collections.unmodifiableMap(trigCopy));
                    }
                }
            }
            this.powerSounds = Collections.unmodifiableMap(pCopy);
        }

        public Map<String, Set<String>> suitSounds() {
            return suitSounds;
        }

        public Map<ModifierTarget, Map<String, Set<String>>> powerSounds() {
            return powerSounds;
        }

        public boolean hasSuitSoundOverride(String trigger) {
            return trigger != null && suitSounds.containsKey(trigger.toUpperCase(Locale.ROOT));
        }

        public Set<String> getSuitSounds(String trigger) {
            if (trigger == null) return Collections.emptySet();
            return suitSounds.getOrDefault(trigger.toUpperCase(Locale.ROOT), Collections.emptySet());
        }

        private Set<String> lookupModifierSounds(String powerId, String modifierId, String entryId, String trigger) {
            if (powerId == null || modifierId == null || trigger == null) return null;
            String normPower = com.fiskmods.heroes.FiskHeroes.namespace(powerId.toLowerCase(Locale.ROOT));
            String normMod = com.fiskmods.heroes.FiskHeroes.namespace(modifierId.toLowerCase(Locale.ROOT));
            String normId = entryId != null ? entryId.toLowerCase(Locale.ROOT) : null;
            String normTrig = trigger.toUpperCase(Locale.ROOT);

            // 1. Exact match (power, modifier, entryId)
            Map<String, Set<String>> exact = powerSounds.get(new ModifierTarget(normPower, normMod, normId));
            if (exact != null && exact.containsKey(normTrig)) {
                return exact.get(normTrig);
            }
            // 2. Fallback when entryId matches modifier name (e.g. "fiskheroes:super_speed")
            Map<String, Set<String>> selfId = powerSounds.get(new ModifierTarget(normPower, normMod, normMod));
            if (selfId != null && selfId.containsKey(normTrig) && (normId == null || normId.equals(normMod))) {
                return selfId.get(normTrig);
            }
            // 3. Explicit wildcard entry (power, modifier, null)
            if (normId != null) {
                Map<String, Set<String>> wild = powerSounds.get(new ModifierTarget(normPower, normMod, null));
                if (wild != null && wild.containsKey(normTrig)) {
                    return wild.get(normTrig);
                }
            }
            return null;
        }

        public boolean hasModifierSoundOverride(String powerId, String modifierId, String entryId, String trigger) {
            return lookupModifierSounds(powerId, modifierId, entryId, trigger) != null;
        }

        public Set<String> getModifierSounds(String powerId, String modifierId, String entryId, String trigger) {
            Set<String> found = lookupModifierSounds(powerId, modifierId, entryId, trigger);
            return found != null ? found : Collections.emptySet();
        }

        public boolean isEmpty() {
            return suitSounds.isEmpty() && powerSounds.isEmpty();
        }
    }

    private ResourceLocation registryName;
    private HeroIteration defaultIteration;
    private final Map<Integer, HeroIteration> iterations = new LinkedHashMap<>();
    private final Map<String, HeroIteration> iterationKeyMap = new LinkedHashMap<>();
    private final String[] armorTypes = new String[4];
    private byte armorSignature;
    private int armorCount;
    private final List<String> powerIds = new ArrayList<>();
    private final List<Power> resolvedPowers = new ArrayList<>();
    private final List<String> equipmentIds = new ArrayList<>();
    private final List<WeaponEntry> weaponEntries = new ArrayList<>();
    private final Map<String, SoundOverrideProfile> soundOverrides = new LinkedHashMap<>();

    void register(ResourceLocation id, Map<String, HeroIteration.Candidate> altMap) {
        if (this.registryName != null) return;
        this.registryName = id;
        HeroIteration.Candidate defCand = null;
        if (altMap != null) {
            defCand = altMap.get("$DEFAULT");
            if (defCand == null) defCand = altMap.get("$default");
        }
        this.defaultIteration = new HeroIteration(this, -1, null, defCand);
        this.iterations.put(-1, this.defaultIteration);
        if (altMap != null) {
            int idx = 0;
            for (Map.Entry<String, HeroIteration.Candidate> e : altMap.entrySet()) {
                if (!"$DEFAULT".equalsIgnoreCase(e.getKey())) {
                    HeroIteration iter = new HeroIteration(this, idx++, e.getKey(), e.getValue());
                    this.iterations.put(iter.id, iter);
                    if (iter.key != null) {
                        this.iterationKeyMap.put(iter.key, iter);
                    }
                }
            }
        }
        init();
        resolvePowers();
        postInit();
    }

    protected abstract void init();

    protected void postInit() {}

    protected final void setArmor(int slot, String armorType) {
        if (slot >= 0 && slot < 4 && armorType != null && !armorType.isEmpty()) {
            this.armorTypes[slot] = armorType;
            this.armorSignature = (byte) (this.armorSignature | (1 << slot));
            this.armorCount++;
        }
    }

    protected final void addPowerId(String powerId) {
        this.powerIds.add(powerId);
    }

    protected final void addEquipmentId(String equipId) {
        this.equipmentIds.add(equipId);
    }

    protected final void addWeaponEntry(WeaponEntry entry) {
        if (entry != null) {
            this.weaponEntries.add(entry);
        }
    }

    protected final void addSoundOverride(String key, SoundOverrideProfile profile) {
        if (key != null && !key.isEmpty() && profile != null && !profile.isEmpty()) {
            this.soundOverrides.put(key.toUpperCase(Locale.ROOT), profile);
        }
    }

    public SoundOverrideProfile getSoundOverride(String key) {
        if (key == null || key.isEmpty()) return null;
        return soundOverrides.get(key.toUpperCase(Locale.ROOT));
    }

    public Map<String, SoundOverrideProfile> getSoundOverrides() {
        return Collections.unmodifiableMap(soundOverrides);
    }

    public void resolvePowers() {
        resolvedPowers.clear();
        for (String pid : powerIds) {
            Power p = PowerRegistry.INSTANCE.get(pid);
            if (p != null) {
                resolvedPowers.add(p);
            }
        }
    }

    public ResourceLocation getRegistryName() {
        return registryName;
    }

    public String getName() {
        return registryName != null ? registryName.toString() : "fiskheroes:unknown";
    }

    public String getDomain() {
        return registryName != null ? registryName.getNamespace() : "fiskheroes";
    }

    public String getPath() {
        return registryName != null ? registryName.getPath() : "unknown";
    }

    public String getArmorType(int slot) {
        return slot >= 0 && slot < 4 ? armorTypes[slot] : null;
    }

    public boolean hasPieceOfSet(int slot) {
        int mask = 1 << slot;
        return (armorSignature & mask) == mask;
    }

    public int getFirstPieceOfSet() {
        for (int i = 0; i < 4; i++) {
            if (hasPieceOfSet(i)) return i;
        }
        return -1;
    }

    public int getCorePieceOfSet() {
        return hasPieceOfSet(1) ? 1 : getFirstPieceOfSet();
    }

    public int getPiecesToSet() {
        return armorCount;
    }

    public byte getArmorSignature() {
        return armorSignature;
    }

    public Collection<HeroIteration> getIterations() {
        return Collections.unmodifiableCollection(iterations.values());
    }

    public HeroIteration getDefault() {
        return defaultIteration;
    }

    public HeroIteration getIteration(String key) {
        return iterationKeyMap.getOrDefault(key, defaultIteration);
    }

    public List<Power> getPowers() {
        return Collections.unmodifiableList(resolvedPowers);
    }

    public List<String> getPowerIds() {
        return Collections.unmodifiableList(powerIds);
    }

    public List<String> getEquipmentIds() {
        return Collections.unmodifiableList(equipmentIds);
    }

    public boolean hasEquipmentId(String idSuffix) {
        if (idSuffix == null) return false;
        String needle = idSuffix.toLowerCase(Locale.ROOT);
        for (String eq : equipmentIds) {
            if (eq != null && eq.toLowerCase(Locale.ROOT).contains(needle)) {
                return true;
            }
        }
        return false;
    }

    public boolean hasKeyBinding(String keyId) {
        return keyId != null && getKeyBinding(keyId) != 0;
    }

    public List<WeaponEntry> getWeaponEntries() {
        return Collections.unmodifiableList(weaponEntries);
    }

    public int findMatchingWeaponSlot(ItemStack held, ItemStack[] currentWeapons) {
        if (held == null || held.isEmpty() || weaponEntries.isEmpty()) return -1;
        for (int i = 0; i < weaponEntries.size(); i++) {
            boolean slotEmpty = currentWeapons == null || i >= currentWeapons.length || currentWeapons[i] == null || currentWeapons[i].isEmpty();
            if (slotEmpty && weaponEntries.get(i).matches(held)) {
                return i;
            }
        }
        return -1;
    }

    public com.fiskmods.heroes.common.fabricator.FabricatorRecipe getFabricatorRecipe() {
        return com.fiskmods.heroes.common.fabricator.FabricatorRegistry.INSTANCE.getRecipe(getName());
    }

    public boolean isCosmic() {
        var r = getFabricatorRecipe();
        return r != null && r.isCosmic;
    }

    public Stream<ModifierEntry> getModifierEntries() {
        return resolvedPowers.stream().flatMap(p -> p.entries().stream());
    }

    public List<ModifierEntry> getEnabledModifiers(LivingEntity entity) {
        return getModifierEntries().filter(e -> isModifierEnabled(entity, e)).toList();
    }

    public ModifierEntry getEnabledModifier(LivingEntity entity, Modifier modifier) {
        return getModifierEntries()
                .filter(e -> e.modifier == modifier && isModifierEnabled(entity, e))
                .findFirst()
                .orElse(null);
    }

    public boolean hasEnabledModifier(LivingEntity entity, Modifier modifier) {
        return getEnabledModifier(entity, modifier) != null;
    }

    public String getUnlocalizedName() {
        return "hero." + getName().replace(':', '.');
    }

    public abstract String getNameKey();

    public String getLocalizedName() {
        String key = getNameKey();
        return key != null ? key : getUnlocalizedName() + ".name";
    }

    public abstract Tier getTier();

    public String getVersion() { return null; }

    public String[] getAliases() { return null; }

    public boolean isHidden() { return false; }

    public abstract int getKeyBinding(String keyId);

    public abstract Map<String, Integer> getKeyBindings();

    public abstract Set<String> getKeyBindsMatching(int abilitySlot);

    public abstract Map<String, Predicate<Player>> getKeyBindFuncs();

    public abstract String getKeyName(String keyId);

    public void onTick(LivingEntity entity) {}

    public boolean hasProperty(LivingEntity entity, Property property) { return false; }

    public boolean hasPermission(LivingEntity entity, String permission) { return false; }

    public boolean isModifierEnabled(LivingEntity entity, ModifierEntry entry) { return true; }

    public boolean isKeyBindEnabled(LivingEntity entity, String keyBind) { return true; }

    /**
     * Evaluates both the hero's JS {@code isKeyBindEnabled(entity, keyId)} callback AND
     * any backing {@link Modifier} or {@link Modifier#TRANSFORMATION} declared for that keybind.
     */
    public boolean isKeyBindActive(LivingEntity entity, String keyId) {
        if (keyId == null || !isKeyBindEnabled(entity, keyId)) return false;
        if ("AIM".equals(keyId) && !getFuncBoolean(entity, "canAim", true)) return false;
        if (getKeyBindFuncs().containsKey(keyId)) return true;

        boolean hasMatchingTransform = false;
        for (ModifierEntry e : getModifierEntries().toList()) {
            if (e.modifier == Modifier.TRANSFORMATION && keyId.equals(e.getString("key", ""))) {
                hasMatchingTransform = true;
                if (isModifierEnabled(entity, e)) {
                    return true;
                }
            }
        }
        if (hasMatchingTransform) return false;

        Modifier mapped = mapKeyBindToModifier(keyId);
        if (mapped != null) {
            boolean declaresModifier = getModifierEntries().anyMatch(e -> e.modifier == mapped);
            if (declaresModifier) {
                return hasEnabledModifier(entity, mapped);
            }
        }
        return true;
    }

    public static Modifier mapKeyBindToModifier(String keyId) {
        if (keyId == null) return null;
        return switch (keyId) {
            case "SUPER_SPEED" -> Modifier.SUPER_SPEED;
            case "SLOW_MOTION" -> Modifier.SLOW_MOTION;
            case "INTANGIBILITY" -> Modifier.INTANGIBILITY;
            case "INVISIBILITY" -> Modifier.INVISIBILITY;
            case "SHADOWFORM" -> Modifier.SHADOWFORM;
            case "SHADOWDOME" -> Modifier.SHADOWDOME;
            case "HOVER" -> Modifier.HOVER;
            case "GLIDING" -> Modifier.GLIDING;
            case "SHIELD" -> Modifier.SHIELD;
            case "BLADE" -> Modifier.BLADE;
            case "CHARGED_PUNCH" -> Modifier.CHARGED_PUNCH;
            case "HEAT_VISION" -> Modifier.HEAT_VISION;
            case "ENERGY_PROJECTION" -> Modifier.ENERGY_PROJECTION;
            case "CHARGED_BEAM" -> Modifier.CHARGED_BEAM;
            case "TELEPORT" -> Modifier.TELEPORTATION;
            case "TELEKINESIS" -> Modifier.TELEKINESIS;
            case "SONIC_WAVES" -> Modifier.SONIC_WAVES;
            case "SIZE_MANIPULATION" -> Modifier.SIZE_MANIPULATION;
            case "GRAVITY_MANIPULATION" -> Modifier.GRAVITY_MANIPULATION;
            case "SPELL_MENU" -> Modifier.SPELLCASTING;
            case "WEB_ZIP" -> Modifier.WEB_ZIP;
            case "UTILITY_BELT" -> Modifier.EQUIPMENT;
            case "SENTRY_MODE" -> Modifier.SENTRY_MODE;
            case "GROUND_SMASH" -> Modifier.GROUND_SMASH;
            case "EARTHQUAKE" -> Modifier.EARTHQUAKE;
            case "SHIELD_THROW", "SHIELD_THROWING" -> Modifier.SHIELD_THROWING;
            case "LIGHTNING_CAST" -> Modifier.LIGHTNING_CAST;
            case "SHOOT_SPIKES" -> Modifier.SPIKE_BURST;
            case "QUIVER_CYCLE", "HORIZONTAL_BOW" -> Modifier.ARCHERY;
            case "WEB_SWINGING" -> Modifier.WEB_SWINGING;
            case "CHARGE_ENERGY", "ENERGY_MANIPULATION" -> Modifier.ENERGY_MANIPULATION;
            case "CHARGE_ICE" -> Modifier.CRYO_CHARGE;
            case "SHAPE_SHIFT", "SHAPE_SHIFT_RESET", "SHAPE_SHIFTING" -> Modifier.SHAPE_SHIFTING;
            case "TENTACLES", "TENTACLE_JAB", "TENTACLE_GRAB", "TENTACLE_STRIKE" -> Modifier.TENTACLES;
            default -> null;
        };
    }

    public void onToggleMask(LivingEntity entity, boolean open) {}

    public Set<String> getSoundEvents(String trigger) {
        return Collections.emptySet();
    }

    public <T> Object modifyRuleValue(LivingEntity entity, Rule<T> rule, T value) { return value; }

    public float getDefaultScale(LivingEntity entity) { return 1.0F; }

    public Object getFuncObject(LivingEntity entity, String key) { return null; }

    public boolean getFuncBoolean(LivingEntity entity, String key, boolean def) {
        Object o = getFuncObject(entity, key);
        return o instanceof Boolean b ? b : def;
    }

    public AttributeProfile getAttributeProfile(LivingEntity entity) {
        return AttributeProfile.EMPTY;
    }

    public Tier getEffectiveTier(LivingEntity entity) {
        return getTier();
    }

    public DamageProfile getMeleeDamageProfile(LivingEntity entity) {
        return null;
    }

    public DamageProfile getDamageProfileByName(String name) {
        return null;
    }

    @Override
    public int compareTo(Hero o) {
        return this.getName().compareTo(o.getName());
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof Hero other && Objects.equals(this.getName(), other.getName());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(getName());
    }

    @Override
    public String toString() {
        return getName();
    }

    public enum Property {
        MASK_TOGGLE,
        BREATHE_SPACE
    }
}
