package com.fiskmods.heroes.pack.accessor.entity;

import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.data.DataVarRegistry;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.entity.EntityCactus;
import com.fiskmods.heroes.common.entity.EntityShadowDome;
import com.fiskmods.heroes.common.event.HeroPowerEngine;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.sound.ModSounds;
import com.fiskmods.heroes.pack.JSHero;
import com.fiskmods.heroes.pack.accessor.JSItem;
import com.fiskmods.heroes.pack.accessor.JSVector2;
import com.fiskmods.heroes.pack.accessor.JSVector3;
import com.fiskmods.heroes.pack.accessor.JSWorld;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class JSEntity {
    public static final JSEntity NULL = new JSEntity(null);
    private static final ThreadLocal<Float> PARTIAL_TICK = ThreadLocal.withInitial(() -> 1.0F);
    private static final ThreadLocal<String> DISPLAY_TYPE = new ThreadLocal<>();
    private static volatile Field JS_HERO_DAMAGE_PROFILES_FIELD;
    private static volatile boolean jsHeroDamageProfilesResolved;
    private static final Set<String> BUILTIN_ZERO_FLOAT_NON_RESET = Set.of(
            "fiskheroes:swing_progress",
            "fiskheroes:tachyon_charge",
            "fiskheroes:vel9_convert"
    );
    private static final Map<String, String> LEGACY_ENTITY_NAMES = Map.ofEntries(
            Map.entry("minecraft:zombie", "Zombie"),
            Map.entry("minecraft:skeleton", "Skeleton"),
            Map.entry("minecraft:creeper", "Creeper"),
            Map.entry("minecraft:spider", "Spider"),
            Map.entry("minecraft:cave_spider", "CaveSpider"),
            Map.entry("minecraft:wither", "WitherBoss"),
            Map.entry("minecraft:ender_dragon", "EnderDragon"),
            Map.entry("minecraft:magma_cube", "LavaSlime"),
            Map.entry("minecraft:tnt", "PrimedTnt"),
            Map.entry("minecraft:arrow", "Arrow"),
            Map.entry("minecraft:zombified_piglin", "PigZombie"),
            Map.entry("minecraft:iron_golem", "VillagerGolem"),
            Map.entry("minecraft:snow_golem", "SnowMan"),
            Map.entry("minecraft:enderman", "Enderman"),
            Map.entry("minecraft:blaze", "Blaze"),
            Map.entry("minecraft:ghast", "Ghast"),
            Map.entry("minecraft:slime", "Slime"),
            Map.entry("minecraft:witch", "Witch"),
            Map.entry("minecraft:silverfish", "Silverfish"),
            Map.entry("minecraft:player", "Player"),
            Map.entry("fiskheroes:iron_man_sentry", "fiskheroes.IronMan"),
            Map.entry("fiskheroes:creetle", "fiskheroes.Creetle"),
            Map.entry("fiskheroes:cactus", "fiskheroes.Cactus"),
            Map.entry("fiskheroes:cactus_minion", "fiskheroes.Cactus"),
            Map.entry("fiskheroes:tentacle", "fiskheroes.Tentacle"),
            Map.entry("fiskheroes:trick_arrow", "fiskheroes.fiskheroes:arrow")
    );
    protected final Entity entity;

    public static void setRenderPartialTick(float pt) {
        PARTIAL_TICK.set(pt);
    }

    public static float getRenderPartialTick() {
        return PARTIAL_TICK.get();
    }

    public static void setDisplayType(String type) {
        if (type == null || type.isEmpty()) {
            DISPLAY_TYPE.remove();
        } else {
            DISPLAY_TYPE.set(type.toUpperCase(Locale.ROOT));
        }
    }

    public static void clearDisplayType() {
        DISPLAY_TYPE.remove();
    }

    public static String getCurrentDisplayType() {
        return DISPLAY_TYPE.get();
    }

    protected JSEntity(Entity entity) {
        this.entity = entity;
    }

    public static JSEntity wrap(Entity entity) {
        if (entity == null) return NULL;
        if (entity instanceof com.fiskmods.heroes.common.entity.EntityTentacle t) return new JSTentacle(t);
        if (entity instanceof Player p) return new JSPlayer(p);
        return new JSEntity(entity);
    }

    public Entity unwrap() {
        return entity;
    }

    public boolean exists() { return entity != null; }
    public String type() {
        if (entity == null && DISPLAY_TYPE.get() != null) return "DISPLAY";
        if (entity instanceof Player) return "PLAYER";
        return entity instanceof LivingEntity ? "LIVING" : "ENTITY";
    }

    public boolean is(String type) {
        if (type == null) return false;
        String t = type.toUpperCase(Locale.ROOT);
        if ("ENTITY".equals(t)) return true;
        if ("LIVING".equals(t)) return entity instanceof LivingEntity;
        if ("PLAYER".equals(t)) return entity instanceof Player;
        if ("DISPLAY".equals(t)) return entity == null || DISPLAY_TYPE.get() != null;
        if ("OWNABLE".equals(t)) return entity instanceof OwnableEntity;
        if ("TENTACLE".equals(t)) return entity instanceof com.fiskmods.heroes.common.entity.EntityTentacle;
        if ("ANIMAL".equals(t)) return entity instanceof Animal;
        if ("TAMEABLE".equals(t)) return entity instanceof TamableAnimal;
        if ("SHEEP".equals(t)) return entity instanceof Sheep;
        if ("SKELETON".equals(t)) return entity instanceof AbstractSkeleton;
        if ("SLIME".equals(t)) return entity instanceof Slime;
        if ("CACTUS".equals(t)) return entity instanceof EntityCactus;
        if ("SHADOWDOME".equals(t)) return entity instanceof EntityShadowDome;
        return false;
    }

    public JSEntity as(String type) {
        if (type == null) return NULL;
        String t = type.toUpperCase(Locale.ROOT);
        if ("PLAYER".equals(t)) {
            return entity instanceof Player p ? new JSPlayer(p) : JSPlayer.NULL;
        }
        if ("DISPLAY".equals(t)) {
            return is("DISPLAY") ? this : NULL;
        }
        if ("OWNABLE".equals(t)) {
            return is("OWNABLE") ? this : NULL;
        }
        if ("TENTACLE".equals(t)) {
            return entity instanceof com.fiskmods.heroes.common.entity.EntityTentacle tent ? new JSTentacle(tent) : JSTentacle.NULL;
        }
        if ("ANIMAL".equals(t) || "TAMEABLE".equals(t) || "SHEEP".equals(t)
                || "SKELETON".equals(t) || "SLIME".equals(t)
                || "CACTUS".equals(t) || "SHADOWDOME".equals(t)) {
            return is(t) ? this : NULL;
        }
        return is(type) ? this : NULL;
    }

    public JSWorld world() {
        return entity != null ? JSWorld.wrap(entity.level()) : JSWorld.NULL;
    }

    public JSItem getEquipmentInSlot(int slot) {
        if (!(entity instanceof LivingEntity living)) return JSItem.EMPTY;
        return switch (slot) {
            case 0 -> JSItem.wrap(living.getMainHandItem());
            case 1 -> JSItem.wrap(living.getItemBySlot(EquipmentSlot.FEET));
            case 2 -> JSItem.wrap(living.getItemBySlot(EquipmentSlot.LEGS));
            case 3 -> JSItem.wrap(living.getItemBySlot(EquipmentSlot.CHEST));
            case 4 -> JSItem.wrap(living.getItemBySlot(EquipmentSlot.HEAD));
            default -> JSItem.EMPTY;
        };
    }

    public JSItem getWornHelmet() { return getEquipmentInSlot(4); }
    public JSItem getWornChestplate() { return getEquipmentInSlot(3); }
    public JSItem getWornLeggings() { return getEquipmentInSlot(2); }
    public JSItem getWornBoots() { return getEquipmentInSlot(1); }
    public JSItem getHeldItem() { return getEquipmentInSlot(0); }

    public boolean hasPotionEffect(int id) {
        if (!(entity instanceof LivingEntity living)) return false;
        Holder<MobEffect> eff = switch (id) {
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
        return eff != null && living.hasEffect(eff);
    }

    public boolean hasStatusEffect(String key) {
        if (entity == null || key == null) return false;
        String norm = key.toLowerCase(Locale.ROOT);
        if (norm.startsWith("fiskheroes:")) {
            norm = norm.substring("fiskheroes:".length());
        }
        HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
        if (data.hasStatusEffect(norm)) {
            return true;
        }
        if ("velocity_nine".equals(norm) && data.getVelocity9Ticks() > 0) {
            return true;
        }
        return entity.getPersistentData().getInt("fiskheroes_effect_" + norm) > 0;
    }

    public double getHealth() { return entity instanceof LivingEntity l ? l.getHealth() : 0.0; }
    public double getMaxHealth() { return entity instanceof LivingEntity l ? l.getMaxHealth() : 0.0; }
    public double getAbsorptionAmount() { return entity instanceof LivingEntity l ? l.getAbsorptionAmount() : 0.0; }
    public int getAir() { return entity != null ? entity.getAirSupply() : 0; }
    public boolean isChild() { return entity instanceof LivingEntity l && l.isBaby(); }
    public boolean isSneaking() { return entity != null && entity.isShiftKeyDown(); }
    public boolean isSprinting() { return entity != null && entity.isSprinting(); }
    public boolean isBurning() { return entity != null && entity.isOnFire(); }
    public boolean isOnGround() { return entity != null && entity.onGround(); }
    public boolean isAlive() { return entity != null && entity.isAlive(); }
    public boolean isInvulnerable() { return entity != null && entity.isInvulnerable(); }
    public boolean isInWater() { return entity != null && entity.isInWater(); }
    public boolean isWet() { return entity != null && entity.isInWaterRainOrBubble(); }
    public boolean isPunching() { return entity instanceof LivingEntity l && l.swinging; }
    public boolean isWearingFullSuit() { return entity instanceof LivingEntity l && HeroTracker.has(l); }
    public boolean isLivingEntity() { return entity instanceof LivingEntity; }
    public boolean isDisplayStand() {
        return isStatic();
    }

    public boolean isStatic() {
        String dt = DISPLAY_TYPE.get();
        if (dt == null) return false;
        return switch (dt) {
            case "BOOK_PREVIEW", "HOLOGRAM" -> false;
            case "DATABASE_PREVIEW", "DISPLAY_STAND", "FABRICATOR_PREVIEW",
                 "FABRICATOR_RESULT", "ITERATOR_PREVIEW", "MINI_SUIT_ITEM" -> true;
            default -> true;
        };
    }

    public String getDisplayType() {
        String dt = DISPLAY_TYPE.get();
        return dt != null ? dt : "null";
    }

    public boolean isBookPlayer() {
        return "BOOK_PREVIEW".equals(DISPLAY_TYPE.get());
    }

    public boolean isSkinShown() {
        return "BOOK_PREVIEW".equals(DISPLAY_TYPE.get());
    }

    public boolean isInGui() {
        String dt = DISPLAY_TYPE.get();
        if (dt == null) return false;
        return "BOOK_PREVIEW".equals(dt) || "DATABASE_PREVIEW".equals(dt)
                || "FABRICATOR_PREVIEW".equals(dt) || "ITERATOR_PREVIEW".equals(dt);
    }

    public JSEntity getOwner() {
        if (entity instanceof OwnableEntity ownable) {
            return JSEntity.wrap(ownable.getOwner());
        }
        return JSEntity.NULL;
    }

    public JSEntity getCaster() {
        return getOwner();
    }
    public boolean isPlayer() { return entity instanceof Player; }
    public JSPlayer asPlayer() { return entity instanceof Player p ? new JSPlayer(p) : JSPlayer.NULL; }
    public boolean isArthropod() { return entity != null && entity.getType().is(EntityTypeTags.ARTHROPOD); }
    public boolean isUndead() { return entity != null && entity.getType().is(EntityTypeTags.UNDEAD); }

    public boolean canSee(JSEntity other) {
        if (entity instanceof LivingEntity l && other != null && other.entity != null) {
            return l.hasLineOfSight(other.entity);
        }
        return false;
    }

    public String getName() { return entity != null ? entity.getName().getString() : "null"; }
    public String getUUID() { return entity != null ? entity.getStringUUID() : "null"; }
    public String getEntityName() {
        if (entity == null) return "null";
        String key = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
        String legacy = LEGACY_ENTITY_NAMES.get(key);
        if (legacy != null) return legacy;
        if (key.startsWith("minecraft:")) {
            return toPascalCase(key.substring("minecraft:".length()));
        }
        return key;
    }

    private static String toPascalCase(String snake) {
        if (snake == null || snake.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(snake.length());
        boolean capNext = true;
        for (int i = 0; i < snake.length(); i++) {
            char c = snake.charAt(i);
            if (c == '_' || c == '-') {
                capNext = true;
            } else if (capNext) {
                sb.append(String.valueOf(c).toUpperCase(Locale.ROOT));
                capNext = false;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
    public JSTeam team() {
        return entity != null ? JSTeam.wrap(entity.getTeam()) : JSTeam.NULL;
    }
    public int ticksExisted() { return entity != null ? entity.tickCount : 0; }

    public double posX() { return entity != null ? entity.getX() : 0.0; }
    public double posY() { return entity != null ? entity.getY() : 0.0; }
    public double posZ() { return entity != null ? entity.getZ() : 0.0; }
    public double eyeHeight() { return entity != null ? entity.getEyeHeight() : 0.0; }
    public JSVector3 pos() { return entity != null ? JSVector3.wrap(entity.position()) : JSVector3.ZERO; }
    public JSVector3 eyePos() { return entity != null ? JSVector3.wrap(entity.getEyePosition()) : JSVector3.ZERO; }

    public double motionX() { return entity != null ? HeroPowerEngine.getActualVelocity(entity).x : 0.0; }
    public double motionY() { return entity != null ? HeroPowerEngine.getActualVelocity(entity).y : 0.0; }
    public double motionZ() { return entity != null ? HeroPowerEngine.getActualVelocity(entity).z : 0.0; }
    public JSVector3 motion() { return entity != null ? JSVector3.wrap(HeroPowerEngine.getActualVelocity(entity)) : JSVector3.ZERO; }
    public JSVector3 motionInterpolated() {
        if (entity == null) return JSVector3.ZERO;
        float pt = PARTIAL_TICK.get();
        Vec3 cur = entity.getDeltaMovement();
        Vec3 prev = new Vec3(entity.getX() - entity.xo, entity.getY() - entity.yo, entity.getZ() - entity.zo);
        if (prev.lengthSqr() > 16.0) {
            return JSVector3.wrap(cur);
        }
        return JSVector3.wrap(
                Mth.lerp(pt, prev.x, cur.x),
                Mth.lerp(pt, prev.y, cur.y),
                Mth.lerp(pt, prev.z, cur.z)
        );
    }

    public double rotPitch() { return entity != null ? entity.getXRot() : 0.0; }
    public double rotYaw() { return entity != null ? entity.getYRot() : 0.0; }
    public double rotBodyYaw() { return entity instanceof LivingEntity l ? l.yBodyRot : rotYaw(); }
    public double rotBodyYawInterpolated() {
        if (entity == null) return 0.0;
        float pt = PARTIAL_TICK.get();
        if (entity instanceof LivingEntity l) {
            return Mth.rotLerp(pt, l.yBodyRotO, l.yBodyRot);
        }
        return Mth.rotLerp(pt, entity.yRotO, entity.getYRot());
    }
    public JSVector2 rotation() { return JSVector2.wrap(rotPitch(), rotYaw()); }
    public JSVector2 rotationInterpolated() {
        if (entity == null) return JSVector2.ZERO;
        float pt = PARTIAL_TICK.get();
        return JSVector2.wrap(
                Mth.lerp(pt, entity.xRotO, entity.getXRot()),
                Mth.rotLerp(pt, entity.yRotO, entity.getYRot())
        );
    }
    public JSVector3 getLookVector() { return entity != null ? JSVector3.wrap(entity.getLookAngle()) : JSVector3.ZERO; }
    public double getPunchTimer() { return entity instanceof LivingEntity l ? l.attackAnim : 0.0; }
    public double getPunchTimerInterpolated() {
        return entity instanceof LivingEntity l ? l.getAttackAnim(PARTIAL_TICK.get()) : 0.0;
    }

    public Object getData(String key) {
        if (entity == null) return DataVarRegistry.getDefaultValue(key);
        return entity.getData(ModAttachments.HERO_DATA).getRaw(key);
    }

    public Object getInterpolatedData(String key) {
        if (entity == null) return DataVarRegistry.getDefaultValue(key);
        HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
        String norm = HeroEntityData.normalizeKey(key);
        Object raw = data.getRaw(norm);
        if (raw instanceof Double || (raw instanceof Number && DataVarRegistry.isDoubleInterpKey(norm))) {
            return data.getInterpolatedDouble(norm, PARTIAL_TICK.get());
        }
        if (raw instanceof Number) {
            return data.getInterpolatedFloat(norm, PARTIAL_TICK.get());
        }
        return raw;
    }

    private static boolean isRegisteredKey(HeroEntityData data, String normKey) {
        if (data.getAllValues().containsKey(normKey)) return true;
        if (DataVarRegistry.isRegisteredKey(normKey)
                || BUILTIN_ZERO_FLOAT_NON_RESET.contains(normKey)) {
            return true;
        }
        return false;
    }

    public Object getDataOrDefault(String key, Object defVal) {
        if (entity == null || key == null) return defVal;
        HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
        String norm = HeroEntityData.normalizeKey(key);
        if (!isRegisteredKey(data, norm)) {
            return defVal;
        }
        Object val = data.getRaw(norm);
        return val != null ? val : defVal;
    }

    public Object getInterpolatedDataOrDefault(String key, Object defVal) {
        if (entity == null || key == null) return defVal;
        HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
        String norm = HeroEntityData.normalizeKey(key);
        if (!isRegisteredKey(data, norm)) {
            return defVal;
        }
        Object raw = data.getRaw(norm);
        if (raw instanceof Double || (raw instanceof Number && DataVarRegistry.isDoubleInterpKey(norm))) {
            return data.getInterpolatedDouble(norm, PARTIAL_TICK.get());
        }
        if (raw instanceof Number) {
            return data.getInterpolatedFloat(norm, PARTIAL_TICK.get());
        }
        return raw != null ? raw : defVal;
    }

    public double loop(double ticks) {
        if (entity == null || ticks <= 0) return 0.0;
        return ((entity.tickCount + PARTIAL_TICK.get()) / ticks) % 1.0;
    }

    public void playSound(String sound, double volume, double pitch) {
        if (entity == null || sound == null || sound.isEmpty() || entity.level().isClientSide) return;
        float vol = (float) Math.max(0.0, volume);
        float pit = (float) Math.max(0.1, Math.min(2.5, pitch));
        entity.level().playSound(null, entity.blockPosition(), ModSounds.getOrCreateVariable(sound),
                SoundSource.PLAYERS, vol, pit);
    }

    public void hurt(Object source, float amount) {
        applyHurt(null, source != null ? String.valueOf(source) : null, null, amount, null);
    }

    public void hurt(Object hero, String damageProfile, String deathMessage, float amount) {
        applyHurt(hero, damageProfile, deathMessage, amount, null);
    }

    public void hurtByAttacker(Object hero, String source, float amount) {
        applyHurt(hero, source, null, amount, null);
    }

    public void hurtByAttacker(Object hero, String damageProfile, String deathMessage, float amount, JSEntity attacker) {
        applyHurt(hero, damageProfile, deathMessage, amount, attacker);
    }

    private static DamageProfile resolveDamageProfile(Object hero, String damageProfile) {
        if (hero == null || damageProfile == null) return null;
        if (hero instanceof Hero h) {
            return h.getDamageProfileByName(damageProfile);
        }
        if (hero instanceof JSHero jsHero) {
            try {
                if (!jsHeroDamageProfilesResolved) {
                    Field f = JSHero.class.getDeclaredField("damageProfiles");
                    f.setAccessible(true);
                    JS_HERO_DAMAGE_PROFILES_FIELD = f;
                    jsHeroDamageProfilesResolved = true;
                }
                Field f = JS_HERO_DAMAGE_PROFILES_FIELD;
                if (f != null) {
                    @SuppressWarnings("unchecked")
                    Map<String, DamageProfile> map = (Map<String, DamageProfile>) f.get(jsHero);
                    if (map != null) {
                        return map.get(damageProfile);
                    }
                }
            } catch (Throwable ignored) {
                jsHeroDamageProfilesResolved = true;
            }
        }
        return null;
    }

    private void applyHurt(Object hero, String damageProfile, String deathMessage, float amount, JSEntity attacker) {
        if (entity == null || entity.level().isClientSide || amount <= 0.0F) return;
        Entity attackerEntity = attacker != null ? attacker.entity : null;
        LivingEntity livingAttacker = attackerEntity instanceof LivingEntity l ? l : null;

        DamageProfile base = resolveDamageProfile(hero, damageProfile);

        DamageProfile profile;
        if (base != null) {
            profile = new DamageProfile(amount);
            for (Map.Entry<String, Float> e : base.getTypes().entrySet()) {
                profile.putType(e.getKey(), e.getValue());
            }
            for (Map.Entry<String, Object> e : base.getProperties().entrySet()) {
                profile.putProperty(e.getKey(), e.getValue());
            }
            for (DamageProfile.EffectEntry eff : base.getEffects()) {
                profile.addEffect(eff.id(), eff.duration(), eff.amplifier());
            }
            if (!profile.getProperties().containsKey("HERO")) {
                profile.putProperty("HERO", String.valueOf(hero));
            }
        } else {
            profile = new DamageProfile(amount);
            if (damageProfile != null && !damageProfile.isBlank()) {
                profile.putType(damageProfile, 1.0F);
            }
            if (hero != null) {
                profile.putProperty("HERO", String.valueOf(hero));
            }
        }

        String sourceHint = damageProfile;
        if (base != null && !base.getTypes().isEmpty()) {
            String hint = resolveSourceHintFromTypes(base.getTypes());
            if (hint != null) {
                sourceHint = (damageProfile != null ? damageProfile + " " : "") + hint;
            }
        }
        DamageSource baseSource = resolveDamageSource(entity.damageSources(), sourceHint, attackerEntity);
        DamageSource finalSource = (deathMessage != null && !deathMessage.isBlank())
                ? wrapWithDeathMessage(baseSource, attackerEntity, deathMessage)
                : baseSource;

        if (base != null) {
            profile.apply(entity, livingAttacker, finalSource, 1.0F);
        } else {
            DamageProfile.runWithTypes(profile, () -> entity.hurt(finalSource, amount));
        }
    }

    private static String resolveSourceHintFromTypes(Map<String, Float> types) {
        String bestKey = null;
        float bestVal = -1.0F;
        for (Map.Entry<String, Float> e : types.entrySet()) {
            if (e.getValue() != null && e.getValue() > bestVal) {
                bestVal = e.getValue();
                bestKey = e.getKey();
            }
        }
        return bestKey;
    }

    private static DamageSource resolveDamageSource(DamageSources sources, String damageProfile, Entity attacker) {
        String key = damageProfile != null ? damageProfile.toLowerCase(Locale.ROOT) : "";
        if (key.contains("fire") || key.contains("burn") || key.contains("heat") || key.contains("thermal")
                || key.contains("flame") || key.contains("lava")) {
            return sources.onFire();
        }
        if (key.contains("cold") || key.contains("freeze") || key.contains("frost") || key.contains("cryo")
                || key.contains("ice")) {
            return sources.freeze();
        }
        if (key.contains("lightning") || key.contains("electric") || key.contains("shock")
                || key.contains("speedforce") || key.contains("speed_force") || key.contains("volt")) {
            return sources.lightningBolt();
        }
        if (key.contains("explosion") || key.contains("blast") || key.contains("boom")) {
            return sources.explosion(attacker, attacker);
        }
        if (key.contains("fall")) {
            return sources.fall();
        }
        if (key.contains("drown")) {
            return sources.drown();
        }
        if (key.contains("void") || key.contains("out_of_world")) {
            return sources.fellOutOfWorld();
        }
        if (key.contains("thorns") || key.contains("cactus")) {
            return attacker != null ? sources.thorns(attacker) : sources.generic();
        }
        if (key.contains("sonic") || key.contains("sound")) {
            return attacker != null ? sources.sonicBoom(attacker) : sources.magic();
        }
        if (key.contains("magic") || key.contains("arcane") || key.contains("spell") || key.contains("mystic")
                || key.contains("eldritch") || key.contains("soul") || key.contains("eternium")
                || key.contains("energy") || key.contains("laser") || key.contains("plasma")
                || key.contains("repulsor") || key.contains("beam")) {
            return attacker != null ? sources.indirectMagic(attacker, attacker) : sources.magic();
        }
        if (attacker instanceof Player p) {
            return sources.playerAttack(p);
        }
        if (attacker instanceof LivingEntity livingAttacker) {
            return sources.mobAttack(livingAttacker);
        }
        return sources.generic();
    }

    private static DamageSource wrapWithDeathMessage(DamageSource base, Entity attacker, String deathMessage) {
        return new DamageSource(base.typeHolder(), base.getDirectEntity(), base.getEntity()) {
            @Override
            public Component getLocalizedDeathMessage(LivingEntity victim) {
                String victimName = victim != null ? victim.getDisplayName().getString() : "";
                String attackerName = attacker != null ? attacker.getDisplayName().getString() : "";
                String formatted = deathMessage
                        .replace("%1$s", victimName)
                        .replace("%2$s", attackerName)
                        .replace("%s", victimName);
                return Component.literal(formatted);
            }
        };
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        return obj instanceof JSEntity other && Objects.equals(this.entity, other.entity);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(this.entity);
    }
}
