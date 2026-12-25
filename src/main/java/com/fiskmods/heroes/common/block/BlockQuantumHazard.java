package com.fiskmods.heroes.common.block;

import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Quantum Realm hazard block used for Unstable Quantum Matter (unstable=true)
 * and Density Anomaly ambient effects (unstable=false).
 */
public class BlockQuantumHazard extends Block {
    private final boolean unstable;

    public BlockQuantumHazard(Properties properties, boolean unstable) {
        super(properties);
        this.unstable = unstable;
    }

    public boolean isUnstable() {
        return unstable;
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (unstable) {
            applyQuantumHazard(level, pos, entity);
        }
        super.stepOn(level, pos, state, entity);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (unstable) {
            applyQuantumHazard(level, pos, entity);
        }
    }

    private void applyQuantumHazard(Level level, BlockPos pos, Entity entity) {
        if (!(entity instanceof LivingEntity living) || living.isSpectator()) return;
        Hero hero = HeroTracker.get(living);
        if (hero != null && hero.hasEnabledModifier(living, Modifier.SIZE_MANIPULATION)) {
            return;
        }

        if (!level.isClientSide) {
            living.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 30, 0));
            living.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 40, 0));
            if (living.tickCount % 20 == 0) {
                living.hurt(level.damageSources().magic(), 1.0F);
            }
            if (level instanceof ServerLevel sl && living.tickCount % 5 == 0) {
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5,
                        4, 0.35, 0.15, 0.35, 0.04);
            }
        } else if (level.random.nextInt(4) == 0) {
            level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                    pos.getX() + level.random.nextDouble(),
                    pos.getY() + 1.02,
                    pos.getZ() + level.random.nextDouble(),
                    (level.random.nextDouble() - 0.5) * 0.08,
                    level.random.nextDouble() * 0.08,
                    (level.random.nextDouble() - 0.5) * 0.08);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!unstable) {
            if (random.nextInt(3) == 0) {
                double x = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 1.1;
                double y = pos.getY() + 0.5 + (random.nextDouble() - 0.5) * 1.1;
                double z = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 1.1;
                level.addParticle(ParticleTypes.PORTAL, x, y, z,
                        (random.nextDouble() - 0.5) * 0.4,
                        (random.nextDouble() - 0.5) * 0.4,
                        (random.nextDouble() - 0.5) * 0.4);
            }
            if (random.nextInt(5) == 0) {
                level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                        pos.getX() + random.nextDouble(),
                        pos.getY() + 1.02,
                        pos.getZ() + random.nextDouble(),
                        (random.nextDouble() - 0.5) * 0.05,
                        random.nextDouble() * 0.06,
                        (random.nextDouble() - 0.5) * 0.05);
            }
        }
    }
}
