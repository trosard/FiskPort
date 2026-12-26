package com.fiskmods.heroes.common.hero;

import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.config.Rule;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Shared client/server helper for FiskHeroes Intangibility (phasing through walls, ceilings, and floors).
 */
public final class IntangibilityHelper {
    private IntangibilityHelper() {}

    public static boolean isIntangible(Entity entity) {
        if (!(entity instanceof LivingEntity living) || !living.isAlive()) {
            return false;
        }
        HeroEntityData data = living.getData(ModAttachments.HERO_DATA);
        if (!data.getBool("fiskheroes:intangible")) {
            return false;
        }
        Hero hero = HeroTracker.get(living);
        return hero != null
                && Rule.ALLOW_INTANGIBILITY.get(living, hero)
                && hero.hasEnabledModifier(living, Modifier.INTANGIBILITY);
    }

    public static boolean isAbsoluteIntangible(LivingEntity entity) {
        if (!isIntangible(entity)) {
            return false;
        }
        Hero hero = HeroTracker.get(entity);
        if (hero == null) return false;
        ModifierEntry entry = hero.getEnabledModifier(entity, Modifier.INTANGIBILITY);
        return entry != null && entry.getBoolean("isAbsolute", false);
    }

    public static boolean isUnphaseableBlock(BlockState state) {
        if (state == null) return true;
        if (state.is(Blocks.BEDROCK)
                || state.is(Blocks.BARRIER)
                || state.is(Blocks.END_PORTAL_FRAME)
                || state.is(Blocks.END_PORTAL)
                || state.is(Blocks.END_GATEWAY)
                || state.is(Blocks.COMMAND_BLOCK)
                || state.is(Blocks.REPEATING_COMMAND_BLOCK)
                || state.is(Blocks.CHAIN_COMMAND_BLOCK)
                || state.is(Blocks.STRUCTURE_BLOCK)
                || state.is(Blocks.JIGSAW)
                || state.is(Blocks.REINFORCED_DEEPSLATE)) {
            return true;
        }
        if (ModBlocks.VIBRANIUM_BLOCK.isBound() && state.is(ModBlocks.VIBRANIUM_BLOCK.get())) return true;
        if (ModBlocks.DENSITY_ANOMALY.isBound() && state.is(ModBlocks.DENSITY_ANOMALY.get())) return true;
        if (ModBlocks.ETERNIUM_BLOCK.isBound() && state.is(ModBlocks.ETERNIUM_BLOCK.get())) return true;
        if (ModBlocks.SUPERCHARGED_ETERNIUM.isBound() && state.is(ModBlocks.SUPERCHARGED_ETERNIUM.get())) return true;
        return false;
    }

    public static boolean canPhaseThrough(Entity entity, BlockState state, BlockPos pos) {
        if (!isIntangible(entity) || isUnphaseableBlock(state)) {
            return false;
        }
        boolean flying = entity instanceof Player p
                && (p.getAbilities().flying || p.getData(ModAttachments.HERO_DATA).getBool("fiskheroes:flying"));
        if (flying) {
            return true;
        }
        // Walking on ground: keep floor solid unless player holds Shift to descend through the floor
        if (pos.getY() + 1 <= entity.getY() + 0.05 && !entity.isShiftKeyDown()) {
            return false;
        }
        return true;
    }
}
