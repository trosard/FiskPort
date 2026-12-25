package com.fiskmods.heroes.common.config;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class Rule<T> {
    private static final Map<String, Rule<?>> REGISTRY = new ConcurrentHashMap<>();

    public static final Rule<Boolean> ALLOW_INTANGIBILITY = register("allow_intangibility", true, true);
    public static final Rule<Boolean> ALLOW_QR = register("allow_qr", true, true);
    public static final Rule<Boolean> ALLOW_SENTRYMODE = register("allow_sentrymode", true, true);
    public static final Rule<Boolean> DURABILITY_SCALED_PROT = register("durability_scaled_prot", false, true);
    public static final Rule<Float> DAMAGE_REDUCTION_BASELINE = register("damage_reduction_baseline", 75.0F, true);
    public static final Rule<Float> DAMAGE_REDUCTION_FACTOR = register("damage_reduction_factor", 1.3F, true);
    public static final Rule<Float> DMGMULT_ARROW = register("dmgmult_arrow", 1.25F, false);
    public static final Rule<Float> DMGMULT_BERETTA93R = register("dmgmult_beretta93r", 0.8F, false);
    public static final Rule<Float> DMGMULT_BULLET = register("dmgmult_bullet", 1.0F, false);
    public static final Rule<Float> DMGMULT_DESERTEAGLE = register("dmgmult_deserteagle", 1.2F, false);
    public static final Rule<Float> DMGMULT_LASERBOLT = register("dmgmult_laserbolt", 1.0F, false);
    public static final Rule<Float> DMG_COLDGUN = register("dmg_coldgun", 7.0F, false);
    public static final Rule<Float> DMG_ENERGYCHARGEBONUS = register("dmg_energychargebonus", 4.0F, false);
    public static final Rule<Float> DMG_HEATGUN = register("dmg_heatgun", 5.0F, false);
    public static final Rule<Integer> TICKS_QRTIMER = register("ticks_qrtimer", 1200, true);

    public final String name;
    public final T defaultValue;
    public final boolean requiresClientSync;
    private volatile T currentValue;

    public Rule(String name, T defaultValue, boolean requiresClientSync) {
        this.name = FiskHeroes.namespace(name.toLowerCase(Locale.ROOT));
        this.defaultValue = defaultValue;
        this.currentValue = defaultValue;
        this.requiresClientSync = requiresClientSync;
    }

    public static <T> Rule<T> register(String key, T defaultValue, boolean sync) {
        Rule<T> rule = new Rule<>(key, defaultValue, sync);
        REGISTRY.put(rule.name, rule);
        return rule;
    }

    public static Rule<?> getFromName(String key) {
        return REGISTRY.get(FiskHeroes.namespace(key.toLowerCase(Locale.ROOT)));
    }

    public static Map<String, Rule<?>> getAll() {
        return Collections.unmodifiableMap(REGISTRY);
    }

    public static void resetAll() {
        REGISTRY.values().forEach(Rule::reset);
    }

    public void reset() {
        this.currentValue = this.defaultValue;
    }

    public void set(T value) {
        this.currentValue = value;
    }

    public T get() {
        return this.currentValue;
    }

    @SuppressWarnings("unchecked")
    public T get(LivingEntity entity, Hero hero) {
        T val = this.currentValue;
        if (entity != null && hero != null) {
            Object mod = hero.modifyRuleValue(entity, this, val);
            if (mod != null) {
                if (defaultValue instanceof Float && mod instanceof Number n) return (T) Float.valueOf(n.floatValue());
                if (defaultValue instanceof Integer && mod instanceof Number n) return (T) Integer.valueOf(n.intValue());
                if (defaultValue instanceof Double && mod instanceof Number n) return (T) Double.valueOf(n.doubleValue());
                if (defaultValue instanceof Boolean && mod instanceof Boolean b) return (T) b;
            }
        }
        return val;
    }

    public T getHero(Entity entity) {
        if (entity instanceof LivingEntity living) {
            return get(living, HeroTracker.get(living));
        }
        return get();
    }

    public boolean ofType(Class<?> clazz) {
        return clazz.isInstance(this.defaultValue);
    }

    @Override
    public String toString() {
        return this.name;
    }
}
