package com.fiskmods.heroes.common.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Stackable 8-layer slippery ice sheet placed by the Cold Gun and Freeze Grenade.
 * Gradually decays/melts over time via random ticks.
 */
public class BlockIceLayer extends Block {
    public static final int MAX_LAYERS = 8;
    public static final IntegerProperty LAYERS = BlockStateProperties.LAYERS;

    protected static final VoxelShape[] SHAPE_BY_LAYER = new VoxelShape[]{
            Shapes.empty(),
            Block.box(0.0, 0.0, 0.0, 16.0, 2.0, 16.0),
            Block.box(0.0, 0.0, 0.0, 16.0, 4.0, 16.0),
            Block.box(0.0, 0.0, 0.0, 16.0, 6.0, 16.0),
            Block.box(0.0, 0.0, 0.0, 16.0, 8.0, 16.0),
            Block.box(0.0, 0.0, 0.0, 16.0, 10.0, 16.0),
            Block.box(0.0, 0.0, 0.0, 16.0, 12.0, 16.0),
            Block.box(0.0, 0.0, 0.0, 16.0, 14.0, 16.0),
            Block.box(0.0, 0.0, 0.0, 16.0, 16.0, 16.0)
    };

    public BlockIceLayer(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(LAYERS, 1));
    }

    /**
     * Places a 1-layer ice sheet at {@code pos}, stacks an existing ice layer up to 8,
     * or freezes a water source block into frosted ice.
     *
     * @return {@code true} if the world state changed.
     */
    public static boolean placeOrStack(Level level, BlockPos pos) {
        if (level == null || level.isClientSide || !level.isInWorldBounds(pos)) {
            return false;
        }
        BlockState existing = level.getBlockState(pos);
        if (existing.is(ModBlocks.ICE_LAYER.get())) {
            int layers = existing.getValue(LAYERS);
            if (layers < MAX_LAYERS) {
                level.setBlockAndUpdate(pos, existing.setValue(LAYERS, layers + 1));
                return true;
            }
            return false;
        }
        if (existing.is(Blocks.WATER) && existing.getFluidState().isSource()) {
            level.setBlockAndUpdate(pos, Blocks.FROSTED_ICE.defaultBlockState());
            return true;
        }
        if (existing.isAir() || (existing.canBeReplaced() && existing.getFluidState().isEmpty())) {
            level.setBlockAndUpdate(pos, ModBlocks.ICE_LAYER.get().defaultBlockState().setValue(LAYERS, 1));
            return true;
        }
        return false;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LAYERS);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE_BY_LAYER[state.getValue(LAYERS)];
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE_BY_LAYER[state.getValue(LAYERS)];
    }

    @Override
    protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE_BY_LAYER[state.getValue(LAYERS)];
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return type == PathComputationType.LAND && state.getValue(LAYERS) < 5;
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacentState, Direction side) {
        if (adjacentState.is(this)) {
            int here = state.getValue(LAYERS);
            int other = adjacentState.getValue(LAYERS);
            if (side == Direction.UP || side == Direction.DOWN) {
                return here == MAX_LAYERS && other == MAX_LAYERS;
            }
            return other >= here;
        }
        return super.skipRendering(state, adjacentState, side);
    }

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        int layers = state.getValue(LAYERS);
        if (context.getItemInHand().is(this.asItem()) && layers < MAX_LAYERS) {
            return !context.replacingClickedOnBlock() || context.getClickedFace() == Direction.UP;
        }
        return layers == 1;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState existing = context.getLevel().getBlockState(context.getClickedPos());
        if (existing.is(this)) {
            int layers = existing.getValue(LAYERS);
            return existing.setValue(LAYERS, Math.min(MAX_LAYERS, layers + 1));
        }
        return this.defaultBlockState().setValue(LAYERS, 1);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int blockLight = level.getBrightness(LightLayer.BLOCK, pos);
        if (blockLight > 11 || random.nextInt(4) == 0) {
            int layers = state.getValue(LAYERS);
            if (layers > 1) {
                level.setBlockAndUpdate(pos, state.setValue(LAYERS, layers - 1));
            } else {
                level.removeBlock(pos, false);
            }
        }
    }
}
