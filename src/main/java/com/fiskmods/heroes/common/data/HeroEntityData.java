package com.fiskmods.heroes.common.data;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.pack.accessor.JSDataManager;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.common.util.INBTSerializable;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Per-entity superhero data container replacing 1.7.10 SHEntityData / SHPlayerData / DataContainer.
 * Stores all built-in FiskHeroes DataVars and dynamic heropack DataVars (fiskheroes:dyn/*).
 */
public class HeroEntityData implements INBTSerializable<CompoundTag> {
    private final Map<String, Object> values = new HashMap<>();
    private final Map<String, Object> prevValues = new HashMap<>();
    private final Map<String, Integer> cooldowns = new HashMap<>();
    private final Map<String, Integer> statusEffects = new HashMap<>();
    private int velocity9Ticks = 0;
    private boolean dirty = false;
    private String lastHeroId = "";

    public HeroEntityData() {
        initDefaults();
    }

    private void initDefaults() {
        values.put("fiskheroes:speed", (byte) 4);
        values.put("fiskheroes:speed_experience_level", (byte) 0);
        values.put("fiskheroes:speed_experience_total", 0);
        values.put("fiskheroes:speed_experience_bar", 0.0F);
        values.put("fiskheroes:scale", 1.0F);
        prevValues.put("fiskheroes:scale", 1.0F);
    }

    public static String normalizeKey(String key) {
        return FiskHeroes.namespace(key.toLowerCase(Locale.ROOT));
    }

    public Object getRaw(String key) {
        String k = normalizeKey(key);
        switch (k) {
            case "fiskheroes:shooting" -> {
                return getBool("fiskheroes:heat_vision")
                        || getBool("fiskheroes:energy_projection")
                        || getBool("fiskheroes:sonic_waves");
            }
            case "fiskheroes:shooting_timer" -> {
                return Math.max(getFloat("fiskheroes:heat_vision_timer"), getFloat("fiskheroes:energy_projection_timer"));
            }
            case "fiskheroes:glide_flying_timer" -> {
                return getRaw("fiskheroes:gliding_timer");
            }
            case "fiskheroes:ticks_since_gliding" -> {
                return (short) 32767;
            }
            case "fiskheroes:ticks_gliding" -> {
                return 0;
            }
        }
        Object val = values.get(k);
        if (val != null) return val;
        String baseKey = DataVarRegistry.stripPrevPrefix(k);
        if (baseKey != null) {
            return getPrevRaw(baseKey);
        }
        return DataVarRegistry.getDefaultValue(k);
    }

    public Object getPrevRaw(String key) {
        String k = normalizeKey(key);
        switch (k) {
            case "fiskheroes:shooting" -> {
                return getBool("fiskheroes:heat_vision")
                        || getBool("fiskheroes:energy_projection")
                        || getBool("fiskheroes:sonic_waves");
            }
            case "fiskheroes:shooting_timer" -> {
                return Math.max(getPrevFloat("fiskheroes:heat_vision_timer"), getPrevFloat("fiskheroes:energy_projection_timer"));
            }
            case "fiskheroes:glide_flying_timer" -> {
                return getPrevRaw("fiskheroes:gliding_timer");
            }
            case "fiskheroes:ticks_since_gliding" -> {
                return (short) 32767;
            }
            case "fiskheroes:ticks_gliding" -> {
                return 0;
            }
        }
        Object val = prevValues.get(k);
        if (val != null) return val;
        return getRaw(k);
    }

    public boolean getBool(String key) {
        Object o = getRaw(key);
        return o instanceof Boolean b && b;
    }

    public float getFloat(String key) {
        Object o = getRaw(key);
        return o instanceof Number n ? n.floatValue() : 0.0F;
    }

    public float getPrevFloat(String key) {
        Object o = getPrevRaw(key);
        return o instanceof Number n ? n.floatValue() : getFloat(key);
    }

    public float getInterpolatedFloat(String key, float partialTick) {
        String k = normalizeKey(key);
        if ("fiskheroes:shooting_timer".equals(k)) {
            return Math.max(
                    getInterpolatedFloat("fiskheroes:heat_vision_timer", partialTick),
                    getInterpolatedFloat("fiskheroes:energy_projection_timer", partialTick)
            );
        }
        if ("fiskheroes:glide_flying_timer".equals(k)) {
            return getInterpolatedFloat("fiskheroes:gliding_timer", partialTick);
        }
        return Mth.lerp(partialTick, getPrevFloat(k), getFloat(k));
    }

    public double getDouble(String key) {
        Object o = getRaw(key);
        return o instanceof Number n ? n.doubleValue() : 0.0;
    }

    public double getPrevDouble(String key) {
        Object o = getPrevRaw(key);
        return o instanceof Number n ? n.doubleValue() : getDouble(key);
    }

    public double getInterpolatedDouble(String key, float partialTick) {
        return Mth.lerp(partialTick, getPrevDouble(key), getDouble(key));
    }

    public int getInt(String key) {
        Object o = getRaw(key);
        return o instanceof Number n ? n.intValue() : 0;
    }

    public byte getByte(String key) {
        Object o = getRaw(key);
        return o instanceof Number n ? n.byteValue() : 0;
    }

    public String getString(String key) {
        Object o = getRaw(key);
        return o != null ? String.valueOf(o) : "";
    }

    public void set(String key, Object value) {
        String k = normalizeKey(key);
        Object coerced = DataVarRegistry.coerceValue(k, value);
        Object old = values.get(k);
        if (coerced == null) {
            if (old != null) {
                values.remove(k);
                dirty = true;
            }
            return;
        }
        if (coerced instanceof JSDataManager.JSCompoundTag || coerced instanceof JSDataManager.JSTagList) {
            values.put(k, coerced);
            dirty = true;
            return;
        }
        if (!coerced.equals(old)) {
            values.put(k, coerced);
            dirty = true;
        }
    }

    public void setInterpolated(String key, Object value) {
        String k = normalizeKey(key);
        set(k, value);
        Object cur = values.get(k);
        if (cur != null) {
            prevValues.put(k, cur);
        }
    }

    public void setBool(String key, boolean v) { set(key, v); }
    public void setFloat(String key, float v) { set(key, v); }
    public void setInt(String key, int v) { set(key, v); }
    public void setByte(String key, byte v) { set(key, v); }

    public void incrementFloat(String key, float ticksIncr, float ticksDecr, boolean incr, boolean decr) {
        String k = normalizeKey(key);
        float cur = getFloat(k);
        prevValues.put(k, cur);
        float next = cur;
        if (incr) {
            if (ticksIncr <= 0.0F) {
                next = 1.0F;
            } else {
                next = Math.min(1.0F, cur + 1.0F / ticksIncr);
                if (next >= 1.0F - 1e-4F) {
                    next = 1.0F;
                }
            }
        } else if (decr) {
            if (ticksDecr <= 0.0F) {
                next = 0.0F;
            } else {
                next = Math.max(0.0F, cur - 1.0F / ticksDecr);
                if (next <= 1e-4F) {
                    next = 0.0F;
                }
            }
        }
        if (next != cur) {
            values.put(k, next);
            dirty = true;
        }
    }

    public void snapshotPrevValues() {
        for (Map.Entry<String, Object> e : values.entrySet()) {
            if (e.getValue() instanceof Number) {
                prevValues.put(e.getKey(), e.getValue());
            }
        }
    }

    public void resetSuitVars() {
        for (String key : DataVarRegistry.getResetWithoutSuitKeys()) {
            Object def = DataVarRegistry.getDefaultValue(key);
            if (def != null) {
                set(key, def);
            } else if (values.remove(key) != null) {
                dirty = true;
            }
        }
    }

    public void resetOnDeathVars() {
        for (String key : DataVarRegistry.getResetOnDeathKeys()) {
            Object def = DataVarRegistry.getDefaultValue(key);
            if (def != null) {
                set(key, def);
            } else if (values.remove(key) != null) {
                dirty = true;
            }
        }
        if (!statusEffects.isEmpty()) {
            statusEffects.clear();
            dirty = true;
        }
        if (!cooldowns.isEmpty()) {
            cooldowns.clear();
            dirty = true;
        }
        if (velocity9Ticks != 0) {
            velocity9Ticks = 0;
            dirty = true;
        }
    }

    private static String normalizeEffectId(String id) {
        if (id == null) return "";
        String norm = id.toLowerCase(Locale.ROOT);
        return norm.startsWith("fiskheroes:") ? norm.substring("fiskheroes:".length()) : norm;
    }

    public void setStatusEffect(String id, int ticks) {
        String key = normalizeEffectId(id);
        if (key.isEmpty()) return;
        if (ticks <= 0) {
            if (statusEffects.remove(key) != null) {
                dirty = true;
            }
            return;
        }
        Integer prev = statusEffects.put(key, ticks);
        if (prev == null || prev != ticks) {
            dirty = true;
        }
    }

    public int getStatusEffectTicks(String id) {
        String key = normalizeEffectId(id);
        if (key.isEmpty()) return 0;
        return statusEffects.getOrDefault(key, 0);
    }

    public boolean hasStatusEffect(String id) {
        return getStatusEffectTicks(id) > 0;
    }

    public void clearStatusEffect(String id) {
        String key = normalizeEffectId(id);
        if (!key.isEmpty() && statusEffects.remove(key) != null) {
            dirty = true;
        }
    }

    public void tickStatusEffects() {
        if (statusEffects.isEmpty()) return;
        var it = statusEffects.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Integer> e = it.next();
            int next = e.getValue() - 1;
            if (next <= 0) {
                it.remove();
                dirty = true;
            } else {
                e.setValue(next);
                if (next % 20 == 0) {
                    dirty = true;
                }
            }
        }
    }

    public Map<String, Integer> getStatusEffectsMap() {
        return Collections.unmodifiableMap(statusEffects);
    }

    public int getCooldown(String abilityId) {
        return cooldowns.getOrDefault(abilityId, 0);
    }

    public void setCooldown(String abilityId, int ticks) {
        if (ticks <= 0) cooldowns.remove(abilityId);
        else cooldowns.put(abilityId, ticks);
    }

    public void tickCooldowns() {
        if (!cooldowns.isEmpty()) {
            cooldowns.entrySet().removeIf(e -> {
                int next = e.getValue() - 1;
                if (next <= 0) return true;
                e.setValue(next);
                return false;
            });
        }
        if (velocity9Ticks > 0) {
            velocity9Ticks--;
        }
    }

    public int getVelocity9Ticks() {
        return velocity9Ticks;
    }

    public void setVelocity9Ticks(int ticks) {
        this.velocity9Ticks = Math.max(0, ticks);
        this.dirty = true;
    }

    public boolean isDirty() {
        return dirty;
    }

    public void clearDirty() {
        this.dirty = false;
    }

    public void markDirty() {
        this.dirty = true;
    }

    public String getLastHeroId() {
        return lastHeroId;
    }

    public void setLastHeroId(String id) {
        this.lastHeroId = id != null ? id : "";
    }

    public Map<String, Object> getAllValues() {
        return Collections.unmodifiableMap(values);
    }

    public void copyFrom(HeroEntityData other) {
        this.values.clear();
        this.values.putAll(other.values);
        this.prevValues.clear();
        this.prevValues.putAll(other.prevValues);
        this.statusEffects.clear();
        this.statusEffects.putAll(other.statusEffects);
        this.velocity9Ticks = other.velocity9Ticks;
        this.dirty = true;
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        return toTag();
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag) {
        fromTag(tag);
    }

    public CompoundTag toTag() {
        CompoundTag root = new CompoundTag();
        CompoundTag varsTag = new CompoundTag();
        ListTag boolKeys = new ListTag();
        for (Map.Entry<String, Object> e : values.entrySet()) {
            String k = e.getKey();
            Object v = e.getValue();
            if (v instanceof Boolean b) {
                varsTag.putBoolean(k, b);
                boolKeys.add(StringTag.valueOf(k));
            }
            else if (v instanceof Byte b) varsTag.putByte(k, b);
            else if (v instanceof Short s) varsTag.putShort(k, s);
            else if (v instanceof Integer i) varsTag.putInt(k, i);
            else if (v instanceof Long l) varsTag.putLong(k, l);
            else if (v instanceof Float f) varsTag.putFloat(k, f);
            else if (v instanceof Double d) varsTag.putDouble(k, d);
            else if (v instanceof String s) varsTag.putString(k, s);
            else if (v instanceof JSDataManager.JSCompoundTag ct) varsTag.put(k, ct.toCompoundTag());
            else if (v instanceof JSDataManager.JSTagList tl) varsTag.put(k, tl.toListTag());
            else if (v instanceof JSDataManager.JSCoords c) {
                CompoundTag coordTag = new CompoundTag();
                coordTag.putBoolean("__isCoords", true);
                coordTag.putInt("x", c.posX);
                coordTag.putInt("y", c.posY);
                coordTag.putInt("z", c.posZ);
                coordTag.putInt("dim", c.dimension);
                varsTag.put(k, coordTag);
            }
        }
        root.put("Vars", varsTag);
        if (!boolKeys.isEmpty()) {
            root.put("__boolKeys", boolKeys);
        }
        if (!statusEffects.isEmpty()) {
            CompoundTag effTag = new CompoundTag();
            for (Map.Entry<String, Integer> e : statusEffects.entrySet()) {
                if (e.getValue() != null && e.getValue() > 0) {
                    effTag.putInt(e.getKey(), e.getValue());
                }
            }
            if (!effTag.isEmpty()) {
                root.put("StatusEffects", effTag);
            }
        }
        if (!cooldowns.isEmpty()) {
            CompoundTag cdTag = new CompoundTag();
            for (Map.Entry<String, Integer> e : cooldowns.entrySet()) {
                if (e.getValue() != null && e.getValue() > 0) {
                    cdTag.putInt(e.getKey(), e.getValue());
                }
            }
            if (!cdTag.isEmpty()) {
                root.put("Cooldowns", cdTag);
            }
        }
        root.putInt("Velocity9Ticks", velocity9Ticks);
        return root;
    }

    public void fromTag(CompoundTag root) {
        // Preserve existing prevValues for numeric keys so client sync packets don't snap/flicker animations
        for (Map.Entry<String, Object> e : values.entrySet()) {
            if (e.getValue() instanceof Number) {
                prevValues.putIfAbsent(e.getKey(), e.getValue());
            }
        }
        values.clear();
        values.put("fiskheroes:speed", (byte) 4);
        values.put("fiskheroes:speed_experience_level", (byte) 0);
        values.put("fiskheroes:speed_experience_total", 0);
        values.put("fiskheroes:speed_experience_bar", 0.0F);
        values.put("fiskheroes:scale", 1.0F);
        prevValues.putIfAbsent("fiskheroes:scale", 1.0F);

        Set<String> boolKeys = new HashSet<>();
        if (root.contains("__boolKeys", Tag.TAG_LIST)) {
            ListTag bk = root.getList("__boolKeys", Tag.TAG_STRING);
            for (int i = 0; i < bk.size(); i++) {
                boolKeys.add(bk.getString(i));
            }
        }

        if (root.contains("Vars", Tag.TAG_COMPOUND)) {
            CompoundTag varsTag = root.getCompound("Vars");
            for (String k : varsTag.getAllKeys()) {
                byte type = varsTag.getTagType(k);
                switch (type) {
                    case Tag.TAG_BYTE -> {
                        if (DataVarRegistry.isBooleanKey(k) || boolKeys.contains(k)) {
                            values.put(k, varsTag.getBoolean(k));
                        } else {
                            values.put(k, varsTag.getByte(k));
                        }
                    }
                    case Tag.TAG_SHORT -> values.put(k, varsTag.getShort(k));
                    case Tag.TAG_INT -> values.put(k, varsTag.getInt(k));
                    case Tag.TAG_LONG -> values.put(k, varsTag.getLong(k));
                    case Tag.TAG_FLOAT -> values.put(k, varsTag.getFloat(k));
                    case Tag.TAG_DOUBLE -> values.put(k, varsTag.getDouble(k));
                    case Tag.TAG_STRING -> values.put(k, varsTag.getString(k));
                    case Tag.TAG_COMPOUND -> {
                        CompoundTag ct = varsTag.getCompound(k);
                        if (ct.getBoolean("__isCoords")) {
                            values.put(k, new JSDataManager.JSCoords(
                                    ct.getInt("x"), ct.getInt("y"), ct.getInt("z"), ct.getInt("dim")
                            ));
                        } else {
                            values.put(k, new JSDataManager.JSCompoundTag(ct.copy(), null, null));
                        }
                    }
                    case Tag.TAG_LIST -> {
                        Tag raw = varsTag.get(k);
                        if (raw instanceof ListTag lt) {
                            values.put(k, JSDataManager.JSTagList.fromListTag(lt.copy(), null));
                        }
                    }
                }
            }
        }
        statusEffects.clear();
        if (root.contains("StatusEffects", Tag.TAG_COMPOUND)) {
            CompoundTag effTag = root.getCompound("StatusEffects");
            for (String k : effTag.getAllKeys()) {
                int ticks = effTag.getInt(k);
                if (ticks > 0) {
                    statusEffects.put(normalizeEffectId(k), ticks);
                }
            }
        }
        cooldowns.clear();
        if (root.contains("Cooldowns", Tag.TAG_COMPOUND)) {
            CompoundTag cdTag = root.getCompound("Cooldowns");
            for (String k : cdTag.getAllKeys()) {
                int ticks = cdTag.getInt(k);
                if (ticks > 0) {
                    cooldowns.put(k, ticks);
                }
            }
        }
        velocity9Ticks = root.getInt("Velocity9Ticks");

        // Guard against 1-tick 360-degree backward snap when barrel_roll_timer starts (0 -> +/-1) or flips sign
        Object curBr = values.get("fiskheroes:barrel_roll_timer");
        Object prevBr = prevValues.get("fiskheroes:barrel_roll_timer");
        if (curBr instanceof Number cn) {
            float curF = cn.floatValue();
            float prevF = prevBr instanceof Number pn ? pn.floatValue() : curF;
            if ((Math.abs(prevF) < 1e-4F && Math.abs(curF) >= 0.5F) || (prevF * curF < 0.0F) || Math.abs(curF - prevF) > 0.85F) {
                prevValues.put("fiskheroes:barrel_roll_timer", curF);
            }
        }
    }
}
