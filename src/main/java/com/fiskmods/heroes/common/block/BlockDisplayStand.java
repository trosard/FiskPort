package com.fiskmods.heroes.common.block;

import com.fiskmods.heroes.common.blockentity.DisplayStandBlockEntity;
import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.item.ItemDisplayStand;
import com.fiskmods.heroes.common.item.ModItems;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class BlockDisplayStand extends BaseEntityBlock {
    public static final MapCodec<BlockDisplayStand> CODEC = simpleCodec(BlockDisplayStand::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    public BlockDisplayStand(Properties properties) {
        super(properties);
        registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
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
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof DisplayStandBlockEntity be) {
            if (stack.getItem() instanceof ItemDisplayStand || stack.has(ModDataComponents.VARIANT.get())) {
                be.setVariant(ItemDisplayStand.getVariant(stack));
            }
        }
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        ItemStack stack = new ItemStack(this);
        if (stack.getItem() instanceof ItemDisplayStand && level.getBlockEntity(pos) instanceof DisplayStandBlockEntity be) {
            stack.set(ModDataComponents.VARIANT.get(), be.getVariant());
        }
        return stack;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        List<ItemStack> drops = super.getDrops(state, builder);
        BlockEntity be = builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (be instanceof DisplayStandBlockEntity stand) {
            int variant = stand.getVariant();
            for (ItemStack drop : drops) {
                if (drop.is(this.asItem()) && drop.getItem() instanceof ItemDisplayStand) {
                    drop.set(ModDataComponents.VARIANT.get(), variant);
                }
            }
        }
        return drops;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DisplayStandBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.is(ModItems.DISPLAY_CASE.get())) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof DisplayStandBlockEntity be) {
                ItemStack currentCase = be.getInventory().getItem(5).copy();
                if (!currentCase.isEmpty() && ItemStack.isSameItemSameComponents(stack, currentCase)) {
                    be.getInventory().setItem(5, ItemStack.EMPTY);
                    if (!player.getAbilities().instabuild && !player.getInventory().add(currentCase)) {
                        player.drop(currentCase, false);
                    }
                    level.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.4F, 1.4F);
                } else {
                    ItemStack placed = stack.copyWithCount(1);
                    be.getInventory().setItem(5, placed);
                    if (!player.getAbilities().instabuild) {
                        stack.shrink(1);
                        if (!currentCase.isEmpty()) {
                            if (stack.isEmpty()) {
                                player.setItemInHand(hand, currentCase);
                            } else if (!player.getInventory().add(currentCase)) {
                                player.drop(currentCase, false);
                            }
                        }
                    }
                    level.playSound(null, pos, SoundEvents.GLASS_PLACE, SoundSource.BLOCKS, 0.7F, 1.1F);
                }
                be.setChanged();
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof DisplayStandBlockEntity be) {
            if (player.isShiftKeyDown()) {
                be.swapArmorWithPlayer(player);
                level.playSound(null, pos, SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.BLOCKS, 1.0F, 1.1F);
                player.displayClientMessage(Component.literal("Swapped armor with Display Stand").withStyle(ChatFormatting.AQUA), true);
            } else {
                sp.openMenu(be, pos);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof DisplayStandBlockEntity be) {
            Containers.dropContents(level, pos, be.getInventory());
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
