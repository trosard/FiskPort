package com.fiskmods.heroes.common.block;

import com.fiskmods.heroes.common.blockentity.ModBlockEntities;
import com.fiskmods.heroes.common.blockentity.SuitFabricatorBlockEntity;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Authentic 2-block capsule Suit Fabricator / Cosmic Suit Fabricator matching original 1.7.10 BlockSuitFabricator.
 * Supports both horizontal (2 blocks long) and vertical (2 blocks tall) capsule orientations.
 */
public class BlockSuitFabricator extends BaseEntityBlock {
    public static final MapCodec<BlockSuitFabricator> CODEC = simpleCodec(BlockSuitFabricator::new);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty VERTICAL = BooleanProperty.create("vertical");
    public static final BooleanProperty FRONT = BooleanProperty.create("front");

    private static final VoxelShape SHAPE_HORIZ = Block.box(0.0, 0.0, 0.0, 16.0, 14.0, 16.0);
    private static final VoxelShape SHAPE_VERT_NORTH = Block.box(0.0, 0.0, 2.0, 16.0, 16.0, 16.0);
    private static final VoxelShape SHAPE_VERT_SOUTH = Block.box(0.0, 0.0, 0.0, 16.0, 16.0, 14.0);
    private static final VoxelShape SHAPE_VERT_WEST = Block.box(2.0, 0.0, 0.0, 16.0, 16.0, 16.0);
    private static final VoxelShape SHAPE_VERT_EAST = Block.box(0.0, 0.0, 0.0, 14.0, 16.0, 16.0);

    public BlockSuitFabricator(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(VERTICAL, false)
                .setValue(FRONT, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, VERTICAL, FRONT);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (!state.getValue(VERTICAL)) {
            return SHAPE_HORIZ;
        }
        return switch (state.getValue(FACING)) {
            case SOUTH -> SHAPE_VERT_SOUTH;
            case WEST -> SHAPE_VERT_WEST;
            case EAST -> SHAPE_VERT_EAST;
            default -> SHAPE_VERT_NORTH;
        };
    }

    public static BlockPos getPartnerPos(BlockPos pos, BlockState state) {
        if (state.getValue(VERTICAL)) {
            return state.getValue(FRONT) ? pos.below() : pos.above();
        }
        Direction facing = state.getValue(FACING);
        return state.getValue(FRONT) ? pos.relative(facing.getOpposite()) : pos.relative(facing);
    }

    public static BlockPos getBasePos(BlockPos pos, BlockState state) {
        return state.getValue(FRONT) ? getPartnerPos(pos, state) : pos;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        Player player = ctx.getPlayer();
        Direction facing = ctx.getHorizontalDirection();

        boolean preferVertical = false;
        if (player != null) {
            if (player.isShiftKeyDown()) {
                preferVertical = true;
            } else if (Math.abs(player.getX() - pos.getX()) < 2.0 && Math.abs(player.getZ() - pos.getZ()) < 2.0) {
                double eyeY = player.getEyeY();
                if (eyeY - pos.getY() > 2.0 || pos.getY() - eyeY > 0.0) {
                    preferVertical = true;
                }
            }
        }
        if (ctx.getClickedFace().getAxis().isHorizontal()) {
            preferVertical = true;
            facing = ctx.getClickedFace();
        }

        if (preferVertical) {
            if (canPlaceAt(level, pos.above(), ctx)) {
                return defaultBlockState().setValue(FACING, facing).setValue(VERTICAL, true).setValue(FRONT, false);
            }
            if (canPlaceAt(level, pos.relative(facing), ctx)) {
                return defaultBlockState().setValue(FACING, facing).setValue(VERTICAL, false).setValue(FRONT, false);
            }
        } else {
            if (canPlaceAt(level, pos.relative(facing), ctx)) {
                return defaultBlockState().setValue(FACING, facing).setValue(VERTICAL, false).setValue(FRONT, false);
            }
            if (canPlaceAt(level, pos.above(), ctx)) {
                return defaultBlockState().setValue(FACING, facing).setValue(VERTICAL, true).setValue(FRONT, false);
            }
        }
        return null;
    }

    private boolean canPlaceAt(Level level, BlockPos target, BlockPlaceContext ctx) {
        return target.getY() < level.getMaxBuildHeight() && level.getBlockState(target).canBeReplaced(ctx);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && !state.getValue(FRONT)) {
            BlockPos partner = getPartnerPos(pos, state);
            level.setBlock(partner, state.setValue(FRONT, true), Block.UPDATE_ALL);
        }
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighborState,
                                     LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        BlockPos partner = getPartnerPos(pos, state);
        if (neighborPos.equals(partner) && !neighborState.is(this)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, dir, neighborState, level, pos, neighborPos);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && state.getValue(FRONT)) {
            BlockPos basePos = getBasePos(pos, state);
            BlockState baseState = level.getBlockState(basePos);
            if (baseState.is(this) && !baseState.getValue(FRONT)) {
                if (!player.isCreative() && (!baseState.requiresCorrectToolForDrops() || player.hasCorrectToolForDrops(baseState))) {
                    Block.dropResources(baseState, level, basePos, level.getBlockEntity(basePos), player, player.getMainHandItem());
                }
                level.setBlock(basePos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                level.levelEvent(player, LevelEvent.PARTICLES_DESTROY_BLOCK, basePos, Block.getId(baseState));
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(FRONT) ? null : new SuitFabricatorBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return state.getValue(FRONT) ? null : createTickerHelper(type, ModBlockEntities.SUIT_FABRICATOR.get(), SuitFabricatorBlockEntity::tick);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos basePos = getBasePos(pos, state);
        if (!level.isClientSide && player instanceof ServerPlayer sp && level.getBlockEntity(basePos) instanceof SuitFabricatorBlockEntity be) {
            if (be.hasOutputItems()) {
                be.giveOutputToPlayer(sp);
                return InteractionResult.CONSUME;
            }
            sp.openMenu(be, basePos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock())) {
            if (!state.getValue(FRONT) && level.getBlockEntity(pos) instanceof SuitFabricatorBlockEntity be) {
                Containers.dropContents(level, pos, be.getInventory());
            }
            BlockPos partner = getPartnerPos(pos, state);
            BlockState partnerState = level.getBlockState(partner);
            if (partnerState.is(this) && partnerState.getValue(FRONT) != state.getValue(FRONT)) {
                level.setBlock(partner, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
