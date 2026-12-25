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
            case "ENERGY_MANIPULATION" -> Modifier.ENERGY_MANIPULATION;
            case "SHAPE_SHIFTING" -> Modifier.SHAPE_SHIFTING;
            case "TENTACLES" -> Modifier.TENTACLES;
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
