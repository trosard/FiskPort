package com.fiskmods.heroes.mixin;

import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.IntangibilityHelper;
import com.fiskmods.heroes.common.hero.Modifier;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
    private static final VoxelShape WATER_WALK_SHAPE = Shapes.box(0.0, 0.0, 0.0, 1.0, 1.0, 1.0);

    @Inject(
            method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void fiskheroes$phaseThroughBlocks(BlockGetter level, BlockPos pos, CollisionContext context,
                                               CallbackInfoReturnable<VoxelShape> cir) {
        if (!(context instanceof EntityCollisionContext ecc) || ecc.getEntity() == null) {
            return;
        }
        Entity entity = ecc.getEntity();
        BlockState self = (BlockState) (Object) this;
        if (IntangibilityHelper.canPhaseThrough(entity, self, pos)) {
            cir.setReturnValue(Shapes.empty());
            return;
        }
        if (!(entity instanceof LivingEntity living)) {
            return;
        }
        Hero hero = HeroTracker.get(living);
        if (hero == null) {
            return;
        }
        HeroEntityData data = living.getData(ModAttachments.HERO_DATA);

        // Shadowform can slip through leaves, fences, iron bars, and panes
        if (data.getBool("fiskheroes:shadowform") && hero.hasEnabledModifier(living, Modifier.SHADOWFORM)) {
            if (self.getBlock() instanceof LeavesBlock
                    || self.getBlock() instanceof FenceBlock
                    || self.getBlock() instanceof IronBarsBlock
                    || self.is(BlockTags.LEAVES)
                    || self.is(BlockTags.FENCES)) {
                cir.setReturnValue(Shapes.empty());
                return;
            }
        }

        // Shrunk heroes can pass through iron bars, panes, and fence gaps (<= 0.25) and ignore pressure plates (<= 0.125)
        float scale = data.getFloat("fiskheroes:scale");
        if (scale > 0.0F && scale <= 0.25F && hero.hasEnabledModifier(living, Modifier.SIZE_MANIPULATION)) {
            if (self.getBlock() instanceof IronBarsBlock
                    || self.getBlock() instanceof FenceBlock
                    || self.is(BlockTags.FENCES)) {
                cir.setReturnValue(Shapes.empty());
                return;
            }
            if (scale <= 0.125F && self.getBlock() instanceof BasePressurePlateBlock) {
                cir.setReturnValue(Shapes.empty());
                return;
            }
        }

        // Speedsters running on water (speed >= 4, speeding, sprinting, not sneaking, above fluid surface)
        if (living instanceof Player p
                && data.getBool("fiskheroes:speeding")
                && data.getByte("fiskheroes:speed") >= 4
                && p.isSprinting()
                && !p.isShiftKeyDown()
                && !self.getFluidState().isEmpty()
                && self.getFluidState().is(net.minecraft.tags.FluidTags.WATER)
                && hero.hasEnabledModifier(p, Modifier.SUPER_SPEED)
                && p.getY() >= pos.getY() + 0.85) {
            cir.setReturnValue(WATER_WALK_SHAPE);
        }
    }
}
