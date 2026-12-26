package com.fiskmods.heroes.common.blockentity;

import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import com.fiskmods.heroes.common.hero.ModifierEntry;
import com.fiskmods.heroes.common.network.ModNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Cosmic Treadmill: standing or sprinting on the treadmill in a Speedster suit rapidly builds Speed XP (0..30).
 */
public class TreadmillBlockEntity extends BlockEntity {
    public TreadmillBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TREADMILL.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, TreadmillBlockEntity be) {
        if (!(level instanceof ServerLevel sl) || level.getGameTime() % 5 != 0) return;

        AABB box = new AABB(pos).inflate(0.25, 1.2, 0.25);
        List<Player> players = level.getEntitiesOfClass(Player.class, box);
        for (Player player : players) {
            Hero hero = HeroTracker.get(player);
            if (hero == null) continue;
            ModifierEntry speed = hero.getEnabledModifier(player, Modifier.SUPER_SPEED);
            if (speed == null || !speed.getBoolean("canUseTreadmill", true)) continue;

            HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
            if (!data.getBool("fiskheroes:speeding")) continue;

            int lvl = Math.max(0, Math.min(30, data.getByte("fiskheroes:speed_experience_level")));
            int total = data.getInt("fiskheroes:speed_experience_total");
            float prevBar = data.getFloat("fiskheroes:speed_experience_bar");

            if (lvl >= 30) {
                if (total != 300 || prevBar != 0.0F) {
                    data.setInt("fiskheroes:speed_experience_total", 300);
                    data.setFloat("fiskheroes:speed_experience_bar", 0.0F);
                    ModNetworking.syncToTracking(player);
                }
                continue;
            }

            // Re-sync total with level if a command changed speed_experience_level out of band
            int minTotalForLevel = lvl * 10;
            int maxTotalForLevel = (lvl + 1) * 10;
            if (total < minTotalForLevel || total >= maxTotalForLevel) {
                total = minTotalForLevel;
            }

            total += 2;
            data.setInt("fiskheroes:speed_experience_total", total);

            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 0.5, player.getZ(), 4, 0.35, 0.4, 0.35, 0.04);

            if (total >= maxTotalForLevel) {
                int newLvl = Math.min(30, lvl + 1);
                data.setByte("fiskheroes:speed_experience_level", (byte) newLvl);
                data.setInt("fiskheroes:speed_experience_total", newLvl * 10);
                data.setFloat("fiskheroes:speed_experience_bar", 0.0F);
                player.displayClientMessage(Component.literal("Cosmic Treadmill: Speed Level " + newLvl + " / 30!")
                        .withStyle(ChatFormatting.YELLOW), true);
                ModNetworking.syncToTracking(player);
            } else {
                float progress = Math.max(0.0F, Math.min(1.0F, (float) (total - minTotalForLevel) / 10.0F));
                data.setFloat("fiskheroes:speed_experience_bar", progress);
                if (Math.abs(progress - prevBar) >= 0.02F) {
                    ModNetworking.syncToTracking(player);
                }
            }
        }
    }
}
