package com.fiskmods.heroes.common.world;

import com.fiskmods.heroes.FiskHeroes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Set;

public class ModDimensions {
    public static final ResourceKey<Level> MOON = ResourceKey.create(Registries.DIMENSION, FiskHeroes.id("moon"));
    public static final ResourceKey<Level> QUANTUM_REALM = ResourceKey.create(Registries.DIMENSION, FiskHeroes.id("quantum_realm"));

    public static boolean teleportToDimension(ServerPlayer player, ResourceKey<Level> targetKey) {
        if (player.getServer() == null) return false;
        ServerLevel targetLevel = player.getServer().getLevel(targetKey);
        if (targetLevel == null) return false;

        int x = player.blockPosition().getX();
        int z = player.blockPosition().getZ();
        targetLevel.getChunk(x >> 4, z >> 4);
        int y = targetLevel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (y <= targetLevel.getMinBuildHeight() + 2) {
            y = 80;
            BlockPos platform = new BlockPos(x, y - 1, z);
            if (targetLevel.isEmptyBlock(platform)) {
                targetLevel.setBlockAndUpdate(platform, Blocks.STONE.defaultBlockState());
            }
        }
        player.teleportTo(targetLevel, x + 0.5, y + 1.0, z + 0.5, Set.of(), player.getYRot(), player.getXRot());
        player.resetFallDistance();
        return true;
    }
}
