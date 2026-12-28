package com.fiskmods.heroes.pack.accessor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.List;

public class JSBlock {
    public static final JSBlock EMPTY = new JSBlock(null, null, null);
    private final Level level;
    private final BlockPos pos;
    private final BlockState state;

    private JSBlock(Level level, BlockPos pos, BlockState state) {
        this.level = level;
        this.pos = pos;
        this.state = state;
    }

    public static JSBlock wrap(Level level, int x, int y, int z) {
        if (level == null) return EMPTY;
        BlockPos p = new BlockPos(x, y, z);
        BlockState s = level.getBlockState(p);
        return s.isAir() ? EMPTY : new JSBlock(level, p, s);
    }

    public boolean isEmpty() {
        return state == null || state.isAir();
    }

    public String name() {
        if (isEmpty()) return "minecraft:air";
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    public int metadata() {
        if (isEmpty() || state == state.getBlock().defaultBlockState()) {
            return 0;
        }
        try {
            if (state.hasProperty(BlockStateProperties.AGE_7)) {
                return state.getValue(BlockStateProperties.AGE_7);
            }
            if (state.hasProperty(BlockStateProperties.AGE_15)) {
                return state.getValue(BlockStateProperties.AGE_15);
            }
            if (state.hasProperty(BlockStateProperties.AGE_4)) {
                return state.getValue(BlockStateProperties.AGE_4);
            }
            if (state.hasProperty(BlockStateProperties.AGE_3)) {
                return state.getValue(BlockStateProperties.AGE_3);
            }
            if (state.hasProperty(BlockStateProperties.AGE_2)) {
                return state.getValue(BlockStateProperties.AGE_2);
            }
            if (state.hasProperty(BlockStateProperties.AGE_1)) {
                return state.getValue(BlockStateProperties.AGE_1);
            }
            if (state.hasProperty(BlockStateProperties.POWER)) {
                return state.getValue(BlockStateProperties.POWER);
            }
            if (state.hasProperty(BlockStateProperties.LEVEL)) {
                return state.getValue(BlockStateProperties.LEVEL);
            }
            if (state.hasProperty(BlockStateProperties.LAYERS)) {
                return Math.max(0, state.getValue(BlockStateProperties.LAYERS) - 1);
            }
            if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                return state.getValue(BlockStateProperties.HORIZONTAL_FACING).get2DDataValue();
            }
            if (state.hasProperty(BlockStateProperties.FACING)) {
                return state.getValue(BlockStateProperties.FACING).get3DDataValue();
            }
        } catch (Throwable ignored) {
            return 0;
        }
        return 0;
    }

    public float hardness() {
        if (isEmpty() || level == null || pos == null) return 0.0F;
        return state.getDestroySpeed(level, pos);
    }

    public boolean isSolid() {
        if (isEmpty() || level == null || pos == null) return false;
        return !state.getCollisionShape(level, pos).isEmpty();
    }

    public JSItem item() {
        if (isEmpty()) return JSItem.EMPTY;
        return JSItem.wrap(new ItemStack(state.getBlock()));
    }

    public JSItem itemDropped() {
        if (isEmpty() || level == null || pos == null) return JSItem.EMPTY;
        if (level instanceof ServerLevel sl) {
            List<ItemStack> drops = Block.getDrops(state, sl, pos, level.getBlockEntity(pos));
            if (!drops.isEmpty()) {
                return JSItem.wrap(drops.get(0));
            }
        }
        return JSItem.wrap(new ItemStack(state.getBlock().asItem()));
    }

    public boolean matches(JSBlock other) {
        if (other == null) return false;
        return this.name().equals(other.name()) && this.metadata() == other.metadata();
    }

    @Override
    public String toString() {
        return name() + "@" + metadata();
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj instanceof String s && name().equals(s)) return true;
        return toString().equals(String.valueOf(obj));
    }

    @Override
    public int hashCode() {
        return toString().hashCode();
    }
}
