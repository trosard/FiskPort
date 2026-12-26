package com.fiskmods.heroes.common.world;

import com.fiskmods.heroes.FiskHeroes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Set;

public class ModDimensions {
    public static final ResourceKey<Level> MOON = ResourceKey.create(Registries.DIMENSION, FiskHeroes.id("moon"));
    public static final ResourceKey<Level> QUANTUM_REALM = ResourceKey.create(Registries.DIMENSION, FiskHeroes.id("quantum_realm"));

    public static boolean teleportToDimension(ServerPlayer player, ResourceKey<Level> targetKey) {
        if (player.getServer() == null) return false;
        ServerLevel targetLevel = player.getServer().getLevel(targetKey);
        if (targetLevel == null) return false;

        // Returning from The Moon to Overworld: teleport to respawn position or world shared spawn
        if (player.level().dimension().equals(MOON) && targetKey.equals(Level.OVERWORLD)) {
            BlockPos respawn = player.getRespawnPosition();
            ResourceKey<Level> respawnDim = player.getRespawnDimension();
            boolean useRespawn = respawn != null && Level.OVERWORLD.equals(respawnDim);
            BlockPos dest = useRespawn ? respawn : targetLevel.getSharedSpawnPos();
            float yaw = useRespawn ? player.getRespawnAngle() : targetLevel.getSharedSpawnAngle();
            int x = dest.getX();
            int z = dest.getZ();
            targetLevel.getChunk(x >> 4, z >> 4);
            int y = dest.getY();
            if (!useRespawn || y <= targetLevel.getMinBuildHeight() + 1) {
                int surfaceY = targetLevel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (surfaceY > targetLevel.getMinBuildHeight() + 1) {
                    y = surfaceY;
                }
            }
            player.teleportTo(targetLevel, x + 0.5, y + 0.5, z + 0.5, Set.of(), yaw, player.getXRot());
            player.resetFallDistance();
            return true;
        }

        int x = player.blockPosition().getX();
        int z = player.blockPosition().getZ();
        targetLevel.getChunk(x >> 4, z >> 4);

        // Quantum Realm landing: locate nearby solid terrain without placing floating stone blocks unnecessarily
        if (targetKey.equals(QUANTUM_REALM)) {
            BlockPos safePos = findSafeLandingPos(targetLevel, x, z, 6);
            if (safePos == null) {
                int fallbackY = Math.max(targetLevel.getMinBuildHeight() + 16, 64);
                BlockPos platform = new BlockPos(x, fallbackY - 1, z);
                if (targetLevel.isEmptyBlock(platform)) {
                    targetLevel.setBlockAndUpdate(platform, Blocks.STONE.defaultBlockState());
                }
                safePos = new BlockPos(x, fallbackY, z);
            }
            player.teleportTo(targetLevel, safePos.getX() + 0.5, safePos.getY() + 0.1, safePos.getZ() + 0.5,
                    Set.of(), player.getYRot(), player.getXRot());
            player.resetFallDistance();
            return true;
        }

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

    private static BlockPos findSafeLandingPos(ServerLevel level, int centerX, int centerZ, int radius) {
        BlockPos direct = findSolidColumnLanding(level, centerX, centerZ);
        if (direct != null) {
            return direct;
        }
        for (int r = 1; r <= radius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
                    BlockPos candidate = findSolidColumnLanding(level, centerX + dx, centerZ + dz);
                    if (candidate != null) {
                        return candidate;
                    }
                }
            }
        }
        return null;
    }

    private static BlockPos findSolidColumnLanding(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        int topY = Math.min(level.getMaxBuildHeight() - 2,
                level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z));
        int minY = level.getMinBuildHeight() + 1;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = topY; y >= minY; y--) {
            cursor.set(x, y, z);
            BlockState floor = level.getBlockState(cursor);
            if (!floor.isAir() && !floor.getCollisionShape(level, cursor).isEmpty()) {
                BlockPos above1 = new BlockPos(x, y + 1, z);
                BlockPos above2 = new BlockPos(x, y + 2, z);
                if (isPassable(level, above1) && isPassable(level, above2)) {
                    return above1;
                }
            }
        }
        return null;
    }

    private static boolean isPassable(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || state.getCollisionShape(level, pos).isEmpty();
    }
}
