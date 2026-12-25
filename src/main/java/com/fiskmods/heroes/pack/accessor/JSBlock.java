package com.fiskmods.heroes.pack.accessor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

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

    public boolean matches(JSBlock other) {
        if (other == null) return false;
        return this.name().equals(other.name());
    }

    @Override
    public String toString() {
        return name();
    }
}
