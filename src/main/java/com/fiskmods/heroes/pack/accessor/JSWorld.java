package com.fiskmods.heroes.pack.accessor;

import com.fiskmods.heroes.common.world.ModDimensions;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.List;

public class JSWorld {
    public static final JSWorld NULL = new JSWorld(null);
    private final Level level;

    private JSWorld(Level level) {
        this.level = level;
    }

    public static JSWorld wrap(Level level) {
        return level != null ? new JSWorld(level) : NULL;
    }

    public int getDimension() {
        if (level == null) return 0;
        if (level.dimension() == Level.OVERWORLD) return 0;
        if (level.dimension() == Level.NETHER) return -1;
        if (level.dimension() == Level.END) return 1;
        if (level.dimension() == ModDimensions.MOON) return 2595;
        if (level.dimension() == ModDimensions.QUANTUM_REALM) return 2594;
        return level.dimension().location().hashCode();
    }

    public String name() {
        return level != null ? level.dimension().location().toString() : "null";
    }

    public boolean isDaytime() {
        return level != null && level.isDay();
    }

    public boolean isRaining() {
        return level != null && level.isRaining();
    }

    public boolean isThundering() {
        return level != null && level.isThundering();
    }

    public JSBlock blockAt(int x, int y, int z) {
        return level != null ? JSBlock.wrap(level, x, y, z) : JSBlock.EMPTY;
    }

    public JSBlock blockAt(JSVector3 vector) {
        if (vector == null) return JSBlock.EMPTY;
        int[] i = vector.toIntArray();
        return blockAt(i[0], i[1], i[2]);
    }

    public String getBlock(int x, int y, int z) {
        return blockAt(x, y, z).name();
    }

    public String getBlock(JSVector3 vector) {
        return blockAt(vector).name();
    }

    public int getBlockMetadata(int x, int y, int z) {
        return 0;
    }

    public int getBlockMetadata(JSVector3 vector) {
        return 0;
    }

    public JSEntity getEntityById(int id) {
        if (level == null) return JSEntity.NULL;
        return JSEntity.wrap(level.getEntity(id));
    }

    public List<JSEntity> getEntitiesInRangeOf(JSVector3 pos, float radius) {
        if (level == null || pos == null) return Collections.emptyList();
        AABB aabb = new AABB(
                pos.x() - radius, pos.y() - radius, pos.z() - radius,
                pos.x() + radius, pos.y() + radius, pos.z() + radius
        );
        List<Entity> list = level.getEntities((Entity) null, aabb);
        double r2 = radius * radius;
        return list.stream()
                .filter(e -> e.distanceToSqr(pos.x(), pos.y(), pos.z()) < r2)
                .map(JSEntity::wrap)
                .toList();
    }

    public static class JSLocation {
        private final String biomeName;
        private final float temperature;

        public JSLocation(String biomeName, float temperature) {
            this.biomeName = biomeName != null ? biomeName : "unknown";
            this.temperature = temperature;
        }

        public String biome() { return biomeName; }
        public float getTemperature() { return temperature; }
    }

    public JSLocation getLocation(int x, int y, int z) {
        if (level == null) return new JSLocation("unknown", 0.5F);
        try {
            var holder = level.getBiome(new BlockPos(x, y, z));
            String biomeId = holder.unwrapKey()
                    .map(k -> k.location().toString())
                    .orElse("unknown");
            Biome b = holder.value();
            return new JSLocation(biomeId, b != null ? b.getBaseTemperature() : 0.5F);
        } catch (Throwable ignored) {
            return new JSLocation("unknown", 0.5F);
        }
    }

    public JSLocation getLocation(JSVector3 pos) {
        if (pos == null) return new JSLocation("unknown", 0.5F);
        int[] i = pos.toIntArray();
        return getLocation(i[0], i[1], i[2]);
    }

    public boolean isUnobstructed(JSVector3 from, JSVector3 to) {
        if (level == null || from == null || to == null) return true;
        ClipContext ctx = new ClipContext(
                new Vec3(from.x(), from.y(), from.z()),
                new Vec3(to.x(), to.y(), to.z()),
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                net.minecraft.world.phys.shapes.CollisionContext.empty()
        );
        return level.clip(ctx).getType() == HitResult.Type.MISS;
    }
}
