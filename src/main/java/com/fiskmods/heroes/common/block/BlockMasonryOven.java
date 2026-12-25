package com.fiskmods.heroes.common.block;

import com.fiskmods.heroes.common.blockentity.MasonryOvenBlockEntity;
import com.fiskmods.heroes.common.blockentity.ModBlockEntities;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public class BlockMasonryOven extends BaseEntityBlock {
    public static final MapCodec<BlockMasonryOven> CODEC = simpleCodec(BlockMasonryOven::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty LIT = BooleanProperty.create("lit");

    public BlockMasonryOven(Properties properties) {
        super(properties);
        registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(LIT, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState()
                .setValue(FACING, ctx.getHorizontalDirection().getOpposite())
                .setValue(LIT, false);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MasonryOvenBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.MASONRY_OVEN.get(), MasonryOvenBlockEntity::serverTick);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof MasonryOvenBlockEntity oven) {
            if (oven.hasOutput()) {
                if (!level.isClientSide) {
                    oven.tryCollectOutput(player);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            if (MasonryOvenBlockEntity.isPizzaDough(stack)) {
                if (oven.isBaking()) {
                    if (!level.isClientSide) {
                        int pct = (oven.getBakeProgress() * 100) / MasonryOvenBlockEntity.BAKE_TIME;
                        player.displayClientMessage(Component.literal("Baking pizza... " + pct + "%").withStyle(ChatFormatting.GOLD), true);
                    }
                    return ItemInteractionResult.sidedSuccess(level.isClientSide);
                }
                if (!level.isClientSide) {
                    oven.tryInsertDough(stack, player.getAbilities().instabuild);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof MasonryOvenBlockEntity oven) {
            if (oven.hasOutput()) {
                if (!level.isClientSide) {
                    oven.tryCollectOutput(player);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            if (oven.isBaking()) {
                if (!level.isClientSide) {
                    int pct = (oven.getBakeProgress() * 100) / MasonryOvenBlockEntity.BAKE_TIME;
                    player.displayClientMessage(Component.literal("Baking pizza... " + pct + "%").withStyle(ChatFormatting.GOLD), true);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof MasonryOvenBlockEntity oven) {
            if (!oven.getInput().isEmpty()) {
                Block.popResource(level, pos, oven.getInput().copy());
            }
            if (!oven.getOutput().isEmpty()) {
                Block.popResource(level, pos, oven.getOutput().copy());
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
