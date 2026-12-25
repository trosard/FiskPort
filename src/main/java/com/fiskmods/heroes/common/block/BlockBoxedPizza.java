package com.fiskmods.heroes.common.block;

import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class BlockBoxedPizza extends Block {
    public static final int MAX_BITES = 5;
    public static final BooleanProperty OPEN = BooleanProperty.create("open");
    public static final IntegerProperty BITES = IntegerProperty.create("bites", 0, MAX_BITES);
    private static final VoxelShape SHAPE = Block.box(0.0, 0.0, 0.0, 16.0, 3.0, 16.0);

    public BlockBoxedPizza(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(OPEN, false).setValue(BITES, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OPEN, BITES);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        boolean open = state.getValue(OPEN);
        if (!open || player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                boolean nextOpen = !open;
                level.setBlock(pos, state.setValue(OPEN, nextOpen), 3);
                level.playSound(null, pos,
                        nextOpen ? ModSounds.BLOCK_PIZZABOX_OPEN.get() : ModSounds.BLOCK_PIZZABOX_CLOSE.get(),
                        SoundSource.BLOCKS, 0.9F, 1.0F);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (!player.canEat(false)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            player.getFoodData().eat(3, 0.4F);
            level.playSound(null, pos, ModSounds.BLOCK_PIZZA_DIG.get(), SoundSource.BLOCKS, 0.8F, 1.0F);
            int bites = state.getValue(BITES);
            if (bites >= MAX_BITES) {
                level.removeBlock(pos, false);
            } else {
                level.setBlock(pos, state.setValue(BITES, bites + 1), 3);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
