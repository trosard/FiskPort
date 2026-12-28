package com.fiskmods.heroes.common.item.weapon;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Bo Staff: 360-degree AOE sweep melee attack, repaired with Iron Ingots.
 */
public class ItemBoStaff extends SwordItem {
    private static final ThreadLocal<Boolean> SWEEPING = ThreadLocal.withInitial(() -> false);

    public ItemBoStaff(Tier tier, Properties properties) {
        super(tier, properties);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!attacker.level().isClientSide && !Boolean.TRUE.equals(SWEEPING.get())) {
            SWEEPING.set(true);
            try {
                float radius = Math.max(2.2F, attacker.getBbWidth() * 2.5F);
                AABB area = attacker.getBoundingBox().inflate(radius, 0.75, radius);
                List<LivingEntity> nearby = attacker.level().getEntitiesOfClass(
                        LivingEntity.class,
                        area,
                        e -> e != attacker && e != target && e.isAlive() && e.isAttackable() && !attacker.isAlliedTo(e)
                );
                float baseDmg = (float) attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
                float sweepDmg = Math.max(1.0F, baseDmg * 0.85F);
                for (LivingEntity other : nearby) {
                    boolean hit = attacker instanceof Player player
                            ? other.hurt(attacker.damageSources().playerAttack(player), sweepDmg)
                            : other.hurt(attacker.damageSources().mobAttack(attacker), sweepDmg);
                    if (hit) {
                        Vec3 push = other.position().subtract(attacker.position());
                        double len = push.horizontalDistance();
                        if (len > 1e-4) {
                            other.push(push.x / len * 0.45, 0.15, push.z / len * 0.45);
                            other.hurtMarked = true;
                        }
                    }
                }
                if (attacker.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.SWEEP_ATTACK,
                            attacker.getX(), attacker.getY() + attacker.getBbHeight() * 0.5, attacker.getZ(),
                            3, 0.9, 0.1, 0.9, 0.0);
                }
                attacker.level().playSound(null, attacker.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP,
                        SoundSource.PLAYERS, 0.9F, 0.9F);
            } finally {
                SWEEPING.set(false);
            }
        }
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public boolean isValidRepairItem(ItemStack toRepair, ItemStack repair) {
        return repair.is(Items.IRON_INGOT) || super.isValidRepairItem(toRepair, repair);
    }
}
