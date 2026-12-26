package com.fiskmods.heroes.common.damage;

import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class DamageProfile {
    public record EffectEntry(String id, int duration, int amplifier, float chance) {
        public EffectEntry(String id, int duration, int amplifier) {
            this(id, duration, amplifier, 1.0F);
        }
    }

    private static final ThreadLocal<Map<String, Float>> ACTIVE_TYPES = new ThreadLocal<>();

    private final float damage;
    private final Map<String, Float> types = new HashMap<>();
    private final Map<String, Object> properties = new HashMap<>();
    private final List<EffectEntry> effects = new ArrayList<>();

    public static Set<String> getActiveDamageTypes() {
        Map<String, Float> map = ACTIVE_TYPES.get();
        return map != null ? map.keySet() : Collections.emptySet();
    }

    public static Map<String, Float> getActiveDamageTypeMap() {
        Map<String, Float> map = ACTIVE_TYPES.get();
        return map != null ? map : Collections.emptyMap();
    }

    public static float getActiveTypeFraction(String type) {
        if (type == null || type.isEmpty()) return 0.0F;
        Map<String, Float> map = ACTIVE_TYPES.get();
        if (map == null) return 0.0F;
        return map.getOrDefault(type.toUpperCase(Locale.ROOT), 0.0F);
    }

    public static void runWithTypes(DamageProfile profile, Runnable action) {
        Map<String, Float> prev = ACTIVE_TYPES.get();
        Map<String, Float> next = (profile != null && !profile.types.isEmpty())
                ? Collections.unmodifiableMap(new HashMap<>(profile.types))
                : Collections.emptyMap();
        ACTIVE_TYPES.set(next);
        try {
            action.run();
        } finally {
            if (prev == null) {
                ACTIVE_TYPES.remove();
            } else {
                ACTIVE_TYPES.set(prev);
            }
        }
    }

    public DamageProfile(float damage) {
        this.damage = damage;
    }

    public DamageProfile putType(String type, float fraction) {
        types.put(type.toUpperCase(Locale.ROOT), Math.max(0.0F, Math.min(1.0F, fraction)));
        return this;
    }

    public DamageProfile putProperty(String key, Object value) {
        properties.put(key.toUpperCase(Locale.ROOT), value);
        return this;
    }

    public DamageProfile addEffect(String id, int duration, int amplifier) {
        return addEffect(id, duration, amplifier, 1.0F);
    }

    public DamageProfile addEffect(String id, int duration, int amplifier, float chance) {
        if (id != null && !id.isEmpty()) {
            effects.add(new EffectEntry(id, Math.max(1, duration), Math.max(0, amplifier), Math.max(0.0F, Math.min(1.0F, chance))));
        }
        return this;
    }

    public float getDamage() {
        return damage;
    }

    public Map<String, Float> getTypes() {
        return Collections.unmodifiableMap(types);
    }

    public Map<String, Object> getProperties() {
        return Collections.unmodifiableMap(properties);
    }

    public List<EffectEntry> getEffects() {
        return Collections.unmodifiableList(effects);
    }

    public float getFloatProperty(String key, float def) {
        Object o = properties.get(key.toUpperCase(Locale.ROOT));
        return o instanceof Number n ? n.floatValue() : def;
    }

    public int getIntProperty(String key, int def) {
        Object o = properties.get(key.toUpperCase(Locale.ROOT));
        return o instanceof Number n ? n.intValue() : def;
    }

    public boolean getBoolProperty(String key, boolean def) {
        Object o = properties.get(key.toUpperCase(Locale.ROOT));
        return o instanceof Boolean b ? b : def;
    }

    public void applyEffects(LivingEntity target) {
        if (target == null || effects.isEmpty()) return;
        for (EffectEntry eff : effects) {
            if (eff.chance() <= 0.0F) continue;
            if (eff.chance() < 1.0F && target.getRandom().nextFloat() >= eff.chance()) continue;
            String normId = eff.id() != null ? eff.id().trim().toLowerCase(Locale.ROOT) : "";
            if (applyCustomEffect(target, normId, eff.duration(), eff.amplifier())) {
                continue;
            }
            Holder<MobEffect> holder = resolveMobEffect(eff.id());
            if (holder != null) {
                target.addEffect(new MobEffectInstance(holder, eff.duration(), eff.amplifier()));
            }
        }
    }

    private static boolean applyCustomEffect(LivingEntity target, String normId, int duration, int amplifier) {
        String key = normId.contains(":") ? normId : "fiskheroes:" + normId;
        return switch (key) {
            case "fiskheroes:flashbang" -> {
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, duration, amplifier));
                target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, duration, amplifier));
                yield true;
            }
            case "fiskheroes:disable_speed" -> {
                CompoundTag tag = target.getPersistentData();
                tag.putInt("fiskheroes_effect_speed_dampener", Math.max(tag.getInt("fiskheroes_effect_speed_dampener"), duration));
                HeroEntityData data = target.getData(ModAttachments.HERO_DATA);
                if (data.getBool("fiskheroes:speeding")) {
                    data.setBool("fiskheroes:speeding", false);
                }
                yield true;
            }
            case "fiskheroes:disable_phasing" -> {
                CompoundTag tag = target.getPersistentData();
                tag.putInt("fiskheroes_effect_phase_suppressant", Math.max(tag.getInt("fiskheroes_effect_phase_suppressant"), duration));
                HeroEntityData data = target.getData(ModAttachments.HERO_DATA);
                if (data.getBool("fiskheroes:intangible")) {
                    data.setBool("fiskheroes:intangible", false);
                }
                yield true;
            }
            case "fiskheroes:eternium" -> {
                CompoundTag tag = target.getPersistentData();
                tag.putInt("fiskheroes_effect_eternium", Math.max(tag.getInt("fiskheroes_effect_eternium"), duration));
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, Math.max(1, amplifier)));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, amplifier));
                yield true;
            }
            case "fiskheroes:speed_sickness" -> {
                CompoundTag tag = target.getPersistentData();
                tag.putInt("fiskheroes_effect_speed_sickness", Math.max(tag.getInt("fiskheroes_effect_speed_sickness"), duration));
                target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, duration, amplifier));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, amplifier));
                yield true;
            }
            case "fiskheroes:tutridium" -> {
                CompoundTag tag = target.getPersistentData();
                tag.putInt("fiskheroes_effect_tutridium", Math.max(tag.getInt("fiskheroes_effect_tutridium"), duration));
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, amplifier));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, amplifier));
                yield true;
            }
            default -> false;
        };
    }

    public static Holder<MobEffect> resolveMobEffect(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String trimmed = raw.trim();
        try {
            int num = Integer.parseInt(trimmed);
            return switch (num) {
                case 1 -> MobEffects.MOVEMENT_SPEED;
                case 2 -> MobEffects.MOVEMENT_SLOWDOWN;
                case 3 -> MobEffects.DIG_SPEED;
                case 4 -> MobEffects.DIG_SLOWDOWN;
                case 5 -> MobEffects.DAMAGE_BOOST;
                case 6 -> MobEffects.HEAL;
                case 7 -> MobEffects.HARM;
                case 8 -> MobEffects.JUMP;
                case 9 -> MobEffects.CONFUSION;
                case 10 -> MobEffects.REGENERATION;
                case 11 -> MobEffects.DAMAGE_RESISTANCE;
                case 12 -> MobEffects.FIRE_RESISTANCE;
                case 13 -> MobEffects.WATER_BREATHING;
                case 14 -> MobEffects.INVISIBILITY;
                case 15 -> MobEffects.BLINDNESS;
                case 16 -> MobEffects.NIGHT_VISION;
                case 17 -> MobEffects.HUNGER;
                case 18 -> MobEffects.WEAKNESS;
                case 19 -> MobEffects.POISON;
                case 20 -> MobEffects.WITHER;
                case 21 -> MobEffects.HEALTH_BOOST;
                case 22 -> MobEffects.ABSORPTION;
                case 23 -> MobEffects.SATURATION;
                default -> null;
            };
        } catch (NumberFormatException ignored) {}
        ResourceLocation rl = ResourceLocation.tryParse(trimmed.toLowerCase(Locale.ROOT));
        if (rl == null) return null;
        return BuiltInRegistries.MOB_EFFECT.getHolder(rl).orElse(null);
    }

    public boolean apply(Entity target, LivingEntity attacker, DamageSource source, float multiplier) {
        if (target == null || !target.isAlive()) return false;
        float amount = Math.max(0.0F, this.damage * multiplier);
        if (amount <= 0.0F) return false;

        int hitCooldown = getIntProperty("HIT_COOLDOWN", -1);
        if (hitCooldown == 0 && target instanceof LivingEntity living) {
            living.invulnerableTime = 0;
        }

        Vec3 prevVel = target.getDeltaMovement();
        boolean[] hurtResult = {false};
        runWithTypes(this, () -> hurtResult[0] = target.hurt(source, amount));
        boolean hurt = hurtResult[0];
        if (hurt) {
            if (hitCooldown > 0 && target instanceof LivingEntity living) {
                living.invulnerableTime = Math.min(living.invulnerableTime, hitCooldown);
            }
            float reduceKb = getFloatProperty("REDUCE_KNOCKBACK", 0.0F);
            if (reduceKb > 0.0F) {
                float keep = Math.max(0.0F, 1.0F - reduceKb);
                Vec3 postVel = target.getDeltaMovement();
                Vec3 delta = postVel.subtract(prevVel).scale(keep);
                target.setDeltaMovement(prevVel.add(delta));
                target.hurtMarked = true;
            }
            int ignite = getIntProperty("IGNITE", 0);
            if (ignite > 0) {
                target.igniteForSeconds(ignite);
            } else if (getBoolProperty("COOK_ENTITY", false)) {
                target.igniteForSeconds(5);
            }
            float addKb = getFloatProperty("ADD_KNOCKBACK", 0.0F);
            if (addKb > 0.0F && attacker != null) {
                Vec3 diff = target.position().subtract(attacker.position());
                Vec3 dir = diff.lengthSqr() > 1e-6 ? diff.normalize() : attacker.getLookAngle();
                target.push(dir.x * addKb * 0.6, Math.max(0.2, dir.y * addKb * 0.4), dir.z * addKb * 0.6);
                target.hurtMarked = true;
            }
            float lightningChance = getFloatProperty("LIGHTNING_STRIKE", 0.0F);
            if (lightningChance > 0.0F && target.level() instanceof ServerLevel sl && sl.random.nextFloat() < lightningChance) {
                LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(sl);
                if (bolt != null) {
                    bolt.moveTo(target.position());
                    bolt.setVisualOnly(true);
                    sl.addFreshEntity(bolt);
                }
            }
            if (target instanceof LivingEntity living) {
                int heatTransfer = getIntProperty("HEAT_TRANSFER", 0);
                if (heatTransfer > 0) {
                    Hero targetHero = HeroTracker.get(living);
                    if (targetHero != null && targetHero.hasEnabledModifier(living, Modifier.METAL_SKIN)) {
                        HeroEntityData tData = living.getData(ModAttachments.HERO_DATA);
                        float curHeat = tData.getFloat("fiskheroes:metal_heat");
                        tData.setFloat("fiskheroes:metal_heat", Math.min(1.0F, curHeat + 1.0F / heatTransfer));
                    }
                }
                applyEffects(living);
            }
        }
        return hurt;
    }

    public static DamageProfile fromJson(String json) {
        JsonElement el = JsonParser.parseString(json);
        return el.isJsonObject() ? fromJson(el.getAsJsonObject()) : new DamageProfile(1.0F);
    }

    public static DamageProfile fromJson(JsonObject obj) {
        float dmg = obj.has("damage") && obj.get("damage").isJsonPrimitive() ? obj.get("damage").getAsFloat() : 1.0F;
        DamageProfile profile = new DamageProfile(dmg);
        if (obj.has("types") && obj.get("types").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : obj.getAsJsonObject("types").entrySet()) {
                if (e.getValue().isJsonPrimitive()) {
                    profile.putType(e.getKey(), e.getValue().getAsFloat());
                }
            }
        }
        if (obj.has("properties") && obj.get("properties").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : obj.getAsJsonObject("properties").entrySet()) {
                String k = e.getKey().toUpperCase(Locale.ROOT);
                JsonElement v = e.getValue();
                if ("EFFECTS".equals(k)) {
                    parseEffectsElement(profile, v);
                    profile.putProperty(k, v);
                } else if (v.isJsonPrimitive()) {
                    var prim = v.getAsJsonPrimitive();
                    if (prim.isBoolean()) profile.putProperty(k, prim.getAsBoolean());
                    else if (prim.isNumber()) profile.putProperty(k, prim.getAsDouble());
                    else profile.putProperty(k, prim.getAsString());
                } else {
                    profile.putProperty(k, v);
                }
            }
        }
        if (obj.has("effects")) {
            parseEffectsElement(profile, obj.get("effects"));
        }
        if (obj.has("EFFECTS")) {
            parseEffectsElement(profile, obj.get("EFFECTS"));
        }
        return profile;
    }

    private static void parseEffectsElement(DamageProfile profile, JsonElement el) {
        if (el == null || el.isJsonNull()) return;
        if (el.isJsonArray()) {
            JsonArray arr = el.getAsJsonArray();
            for (JsonElement item : arr) {
                parseSingleEffect(profile, item);
            }
        } else if (el.isJsonObject()) {
            parseSingleEffect(profile, el);
        }
    }

    private static void parseSingleEffect(DamageProfile profile, JsonElement item) {
        if (item == null || !item.isJsonObject()) return;
        JsonObject o = item.getAsJsonObject();
        String id = null;
        if (o.has("id") && o.get("id").isJsonPrimitive()) id = o.get("id").getAsString();
        else if (o.has("effect") && o.get("effect").isJsonPrimitive()) id = o.get("effect").getAsString();
        if (id == null || id.isEmpty()) return;
        int dur = o.has("duration") && o.get("duration").isJsonPrimitive() ? o.get("duration").getAsInt() : 60;
        int amp = o.has("amplifier") && o.get("amplifier").isJsonPrimitive() ? o.get("amplifier").getAsInt() : 0;
        float chance = o.has("chance") && o.get("chance").isJsonPrimitive() ? o.get("chance").getAsFloat() : 1.0F;
        profile.addEffect(id, dur, amp, chance);
    }
}
