package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.damage.DamageProfile;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/**
 * Spinning shuriken projectile ported from Fisk's Superheroes 1.7.10.
 * Extends {@link EntityBatarang} with smaller hitbox and lower base velocity factor.
 */
public class EntityThrowingStar extends EntityBatarang {
    public EntityThrowingStar(EntityType<? extends EntityThrowingStar> type, Level level) {
        super(type, level);
        this.damageProfile = new DamageProfile(2.5F);
    }

    public EntityThrowingStar(Level level, double x, double y, double z) {
        super(ModEntities.THROWING_STAR.get(), level, x, y, z);
        this.damageProfile = new DamageProfile(2.5F);
    }

    public EntityThrowingStar(Level level, LivingEntity shooter) {
        this(level, shooter, null);
    }

    public EntityThrowingStar(Level level, LivingEntity shooter, DamageProfile profile) {
        super(ModEntities.THROWING_STAR.get(), level, shooter, profile != null ? profile : new DamageProfile(2.5F));
    }

    @Override
    public float getVelocityFactor() {
        return 2.5F;
    }
}
