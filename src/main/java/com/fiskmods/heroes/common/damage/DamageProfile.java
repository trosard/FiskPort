package com.fiskmods.heroes.common.damage;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class DamageProfile {
    private static final ThreadLocal<Set<String>> ACTIVE_TYPES = new ThreadLocal<>();

    private final float damage;
    private final Map<String, Float> types = new HashMap<>();
    private final Map<String, Object> properties = new HashMap<>();

    public static Set<String> getActiveDamageTypes() {
        Set<String> set = ACTIVE_TYPES.get();
        return set != null ? set : Collections.emptySet();
    }

    public static void runWithTypes(DamageProfile profile, Runnable action) {
        Set<String> prev = ACTIVE_TYPES.get();
        Set<String> next = (profile != null && !profile.types.isEmpty())
                ? Collections.unmodifiableSet(new HashSet<>(profile.types.keySet()))
                : Collections.emptySet();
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

    public float getDamage() {
        return damage;
    }

    public Map<String, Float> getTypes() {
        return Collections.unmodifiableMap(types);
    }

    public Map<String, Object> getProperties() {
        return Collections.unmodifiableMap(properties);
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

    public boolean apply(Entity target, LivingEntity attacker, DamageSource source, float multiplier) {
        if (target == null || !target.isAlive()) return false;
        float amount = Math.max(0.0F, this.damage * multiplier);
        if (amount <= 0.0F) return false;

        int hitCooldown = getIntProperty("HIT_COOLDOWN", -1);
        if (hitCooldown == 0 && target instanceof LivingEntity living) {
            living.invulnerableTime = 0;
        }

        boolean[] hurtResult = {false};
        runWithTypes(this, () -> hurtResult[0] = target.hurt(source, amount));
        boolean hurt = hurtResult[0];
        if (hurt) {
            if (hitCooldown > 0 && target instanceof LivingEntity living) {
                living.invulnerableTime = Math.min(living.invulnerableTime, hitCooldown);
            }
            int ignite = getIntProperty("IGNITE", 0);
            if (ignite > 0) {
                target.igniteForSeconds(ignite);
            }
            float addKb = getFloatProperty("ADD_KNOCKBACK", 0.0F);
            if (addKb > 0.0F && attacker != null) {
                Vec3 dir = target.position().subtract(attacker.position()).normalize();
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
                JsonElement v = e.getValue();
                if (v.isJsonPrimitive()) {
                    var prim = v.getAsJsonPrimitive();
                    if (prim.isBoolean()) profile.putProperty(e.getKey(), prim.getAsBoolean());
                    else if (prim.isNumber()) profile.putProperty(e.getKey(), prim.getAsDouble());
                    else profile.putProperty(e.getKey(), prim.getAsString());
                }
            }
        }
        return profile;
    }
}
