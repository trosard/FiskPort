package com.fiskmods.heroes.pack.accessor.entity;

import com.fiskmods.heroes.common.data.DataVarRegistry;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.sound.ModSounds;
import com.fiskmods.heroes.pack.accessor.JSItem;
import com.fiskmods.heroes.pack.accessor.JSVector2;
import com.fiskmods.heroes.pack.accessor.JSVector3;
import com.fiskmods.heroes.pack.accessor.JSWorld;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;
import java.util.Objects;

public class JSEntity {
    public static final JSEntity NULL = new JSEntity(null);
    private static final ThreadLocal<Float> PARTIAL_TICK = ThreadLocal.withInitial(() -> 1.0F);
    protected final Entity entity;

    public static void setRenderPartialTick(float pt) {
        PARTIAL_TICK.set(pt);
    }

    public static float getRenderPartialTick() {
        return PARTIAL_TICK.get();
    }

    protected JSEntity(Entity entity) {
        this.entity = entity;
    }

    public static JSEntity wrap(Entity entity) {
        if (entity == null) return NULL;
        if (entity instanceof Player p) return new JSPlayer(p);
        return new JSEntity(entity);
    }

    public Entity unwrap() {
        return entity;
    }

    public boolean exists() { return entity != null; }
    public String type() { return entity instanceof LivingEntity ? "LIVING" : "ENTITY"; }

    public boolean is(String type) {
        if (type == null) return false;
        String t = type.toUpperCase(Locale.ROOT);
        if ("ENTITY".equals(t)) return true;
        if ("LIVING".equals(t)) return entity instanceof LivingEntity;
        if ("PLAYER".equals(t)) return entity instanceof Player;
        return false;
    }

    public JSEntity as(String type) {
        if (type != null && "PLAYER".equalsIgnoreCase(type)) {
            return entity instanceof Player p ? new JSPlayer(p) : JSPlayer.NULL;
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
        HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
        if ("fiskheroes:velocity_nine".equalsIgnoreCase(key) || "velocity_nine".equalsIgnoreCase(key)) {
            return data.getVelocity9Ticks() > 0;
        }
        return false;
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
    public boolean isDisplayStand() { return false; }
    public boolean isStatic() { return false; }
    public String getDisplayType() { return ""; }
    public boolean isBookPlayer() { return false; }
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
        return entity != null ? BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString() : "null";
    }
    public String team() {
        return entity != null && entity.getTeam() != null ? entity.getTeam().getName() : "";
    }
    public int ticksExisted() { return entity != null ? entity.tickCount : 0; }

    public double posX() { return entity != null ? entity.getX() : 0.0; }
    public double posY() { return entity != null ? entity.getY() : 0.0; }
    public double posZ() { return entity != null ? entity.getZ() : 0.0; }
    public double eyeHeight() { return entity != null ? entity.getEyeHeight() : 0.0; }
    public JSVector3 pos() { return entity != null ? JSVector3.wrap(entity.position()) : JSVector3.ZERO; }
    public JSVector3 eyePos() { return entity != null ? JSVector3.wrap(entity.getEyePosition()) : JSVector3.ZERO; }

    public double motionX() { return entity != null ? entity.getDeltaMovement().x : 0.0; }
    public double motionY() { return entity != null ? entity.getDeltaMovement().y : 0.0; }
    public double motionZ() { return entity != null ? entity.getDeltaMovement().z : 0.0; }
    public JSVector3 motion() { return entity != null ? JSVector3.wrap(entity.getDeltaMovement()) : JSVector3.ZERO; }
    public JSVector3 motionInterpolated() { return motion(); }

    public double rotPitch() { return entity != null ? entity.getXRot() : 0.0; }
    public double rotYaw() { return entity != null ? entity.getYRot() : 0.0; }
    public double rotBodyYaw() { return entity instanceof LivingEntity l ? l.yBodyRot : rotYaw(); }
    public double rotBodyYawInterpolated() { return rotBodyYaw(); }
    public JSVector2 rotation() { return JSVector2.wrap(rotPitch(), rotYaw()); }
    public JSVector2 rotationInterpolated() { return rotation(); }
    public JSVector3 getLookVector() { return entity != null ? JSVector3.wrap(entity.getLookAngle()) : JSVector3.ZERO; }
    public double getPunchTimer() { return entity instanceof LivingEntity l ? l.attackAnim : 0.0; }
    public double getPunchTimerInterpolated() { return getPunchTimer(); }

    public Object getData(String key) {
        if (entity == null) return DataVarRegistry.getDefaultValue(key);
        return entity.getData(ModAttachments.HERO_DATA).getRaw(key);
    }

    public Object getInterpolatedData(String key) {
        if (entity == null) return DataVarRegistry.getDefaultValue(key);
        HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
        Object raw = data.getRaw(key);
        if (raw instanceof Number) {
            return data.getInterpolatedFloat(key, PARTIAL_TICK.get());
        }
        return raw;
    }

    public Object getDataOrDefault(String key, Object defVal) {
        if (entity == null) return defVal;
        Object val = entity.getData(ModAttachments.HERO_DATA).getRaw(key);
        return val != null ? val : defVal;
    }

    public Object getInterpolatedDataOrDefault(String key, Object defVal) {
        return getDataOrDefault(key, defVal);
    }

    public double loop(double ticks) {
        if (entity == null || ticks <= 0) return 0.0;
        return (entity.tickCount % ticks) / ticks;
    }

    public void playSound(String sound, double volume, double pitch) {
        if (entity == null || sound == null || sound.isEmpty()) return;
        entity.level().playSound(null, entity.blockPosition(), ModSounds.getOrCreateVariable(sound),
                SoundSource.PLAYERS, (float) volume, (float) pitch);
    }

    public void hurt(Object hero, String damageProfile, String deathMessage, float amount) {
        if (entity != null && !entity.level().isClientSide) {
            entity.hurt(entity.damageSources().generic(), amount);
        }
    }

    public void hurtByAttacker(Object hero, String damageProfile, String deathMessage, float amount, JSEntity attacker) {
        if (entity != null && !entity.level().isClientSide) {
            if (attacker != null && attacker.entity instanceof LivingEntity livingAttacker) {
                entity.hurt(entity.damageSources().mobAttack(livingAttacker), amount);
            } else {
                entity.hurt(entity.damageSources().generic(), amount);
            }
        }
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
