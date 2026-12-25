package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.item.ModItems;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Thrown Rotten Tomato projectile: deals 1.0F damage, inflicts brief nausea (60 ticks),
 * and bursts into tomato item particles with a squishy splat on impact.
 */
public class EntityRottenTomato extends ThrowableItemProjectile {
    public EntityRottenTomato(EntityType<? extends EntityRottenTomato> type, Level level) {
        super(type, level);
    }

    public EntityRottenTomato(Level level, LivingEntity shooter) {
        super(ModEntities.ROTTEN_TOMATO.get(), shooter, level);
    }

    public EntityRottenTomato(Level level, double x, double y, double z) {
        super(ModEntities.ROTTEN_TOMATO.get(), x, y, z, level);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.ROTTEN_TOMATO.get();
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        Entity target = result.getEntity();
        if (!level().isClientSide) {
            target.hurt(damageSources().thrown(this, getOwner()), 1.0F);
            if (target instanceof LivingEntity living) {
                living.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 60, 0));
            }
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!level().isClientSide) {
            if (level() instanceof ServerLevel sl) {
                sl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, getItem()),
                        getX(), getY(), getZ(), 12, 0.2, 0.2, 0.2, 0.12);
            }
            level().playSound(null, getX(), getY(), getZ(),
                    SoundEvents.SLIME_SQUISH, SoundSource.NEUTRAL, 0.8F, 0.9F + random.nextFloat() * 0.2F);
            discard();
        }
    }
}
