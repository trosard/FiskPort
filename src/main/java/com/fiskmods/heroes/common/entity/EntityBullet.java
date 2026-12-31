package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import com.fiskmods.heroes.common.item.BulletRegistry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

public class EntityBullet extends ThrowableProjectile {
    private float damage = 7.0F;
    private int tipId = 0;
    private int casingId = 0;
    private int propellantId = 0;
    private int maxLifeTicks = 40;
    private float recoil = 1.0F;
    private boolean piercing = false;
    private boolean penetrating = false;
    private boolean explode = false;
    private boolean eternium = false;
    private boolean tutridium = false;
    private boolean exploded = false;
    private final Set<Integer> hitEntityIds = new HashSet<>();

    public EntityBullet(EntityType<? extends EntityBullet> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public EntityBullet(Level level, LivingEntity shooter, float damage) {
        super(ModEntities.BULLET.get(), shooter, level);
        this.damage = damage;
        this.setNoGravity(true);
    }

    public void configureBullet(ModDataComponents.BulletData data) {
        if (data == null) return;
        this.tipId = data.tip();
        this.casingId = data.casing();
        this.propellantId = data.propellant();
        BulletRegistry.Tip tip = BulletRegistry.Tip.byId(tipId);
        BulletRegistry.Propellant propellant = BulletRegistry.Propellant.byId(propellantId);
        this.maxLifeTicks = Math.max(12, Math.round(40.0F * BulletRegistry.calculateRange(data)));
        this.recoil = propellant.recoil;
        this.piercing = false;
        this.penetrating = false;
        this.explode = false;
        this.eternium = false;
        this.tutridium = false;
        for (String mod : tip.modifiers) {
            switch (mod) {
                case "piercing" -> this.piercing = true;
                case "penetrating" -> this.penetrating = true;
                case "explode" -> this.explode = true;
                case "eternium" -> this.eternium = true;
                case "tutridium" -> this.tutridium = true;
                default -> {}
            }
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected double getDefaultGravity() {
        return 0.0;
    }

    @Override
    public void tick() {
        super.tick();
        if (tickCount > maxLifeTicks) discard();
    }

    private void triggerExplosion() {
        if (explode && !exploded && !level().isClientSide) {
            exploded = true;
            level().explode(this, getX(), getY(), getZ(), 2.2F, Level.ExplosionInteraction.NONE);
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        Entity owner = getOwner();
        if (target == owner) return;
        if (!level().isClientSide) {
            if (!hitEntityIds.add(target.getId())) {
                return;
            }
            if (target instanceof LivingEntity living) {
                living.invulnerableTime = 0;
            }
            float hitDamage = damage;
            if (eternium && target instanceof LivingEntity living) {
                Hero targetHero = HeroTracker.get(living);
                if (targetHero != null && targetHero.hasEnabledModifier(living, Modifier.ETERNIUM_WEAKNESS)) {
                    hitDamage *= 1.5F;
                }
            }
            if (penetrating) {
                target.hurt(damageSources().thrown(this, owner), hitDamage * 0.6F);
                if (target instanceof LivingEntity living) {
                    living.invulnerableTime = 0;
                }
                target.hurt(damageSources().indirectMagic(this, owner), hitDamage * 0.4F);
            } else {
                target.hurt(damageSources().thrown(this, owner), hitDamage);
            }
            if (target instanceof LivingEntity living) {
                if (tutridium) {
                    HeroEntityData hData = living.getData(ModAttachments.HERO_DATA);
                    hData.setStatusEffect("tutridium", Math.max(hData.getStatusEffectTicks("tutridium"), 80));
                    living.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0));
                    living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 0));
                    if (level() instanceof ServerLevel sl) {
                        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, living.getX(), living.getY() + living.getBbHeight() * 0.5, living.getZ(), 8, 0.25, 0.25, 0.25, 0.05);
                    }
                }
                if (eternium) {
                    HeroEntityData hData = living.getData(ModAttachments.HERO_DATA);
                    hData.setStatusEffect("eternium", Math.max(hData.getStatusEffectTicks("eternium"), 80));
                    living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0));
                }
            }
            if (recoil > 1.0F) {
                Vec3 dir = getDeltaMovement();
                if (dir.lengthSqr() > 1e-4) {
                    Vec3 norm = dir.normalize().scale(0.18 * (recoil - 0.5));
                    target.push(norm.x, 0.08, norm.z);
                    target.hurtMarked = true;
                }
            }
            triggerExplosion();
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!level().isClientSide) {
            if (result.getType() == HitResult.Type.BLOCK) {
                triggerExplosion();
                discard();
            } else if (!piercing || hitEntityIds.size() >= 3) {
                discard();
            }
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Damage", damage);
        tag.putInt("TipId", tipId);
        tag.putInt("CasingId", casingId);
        tag.putInt("PropellantId", propellantId);
        tag.putInt("MaxLifeTicks", maxLifeTicks);
        tag.putFloat("Recoil", recoil);
        tag.putBoolean("Piercing", piercing);
        tag.putBoolean("Penetrating", penetrating);
        tag.putBoolean("Explode", explode);
        tag.putBoolean("Eternium", eternium);
        tag.putBoolean("Tutridium", tutridium);
        tag.putBoolean("Exploded", exploded);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Damage")) damage = tag.getFloat("Damage");
        tipId = tag.getInt("TipId");
        casingId = tag.getInt("CasingId");
        propellantId = tag.getInt("PropellantId");
        if (tag.contains("MaxLifeTicks")) maxLifeTicks = tag.getInt("MaxLifeTicks");
        if (tag.contains("Recoil")) recoil = tag.getFloat("Recoil");
        piercing = tag.getBoolean("Piercing");
        penetrating = tag.getBoolean("Penetrating");
        explode = tag.getBoolean("Explode");
        eternium = tag.getBoolean("Eternium");
        tutridium = tag.getBoolean("Tutridium");
        exploded = tag.getBoolean("Exploded");
    }
}
