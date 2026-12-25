package com.fiskmods.heroes.common.block;

import com.fiskmods.heroes.common.blockentity.ModBlockEntities;
import com.fiskmods.heroes.common.blockentity.SuitDatabaseBlockEntity;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.network.ModNetworking;
import com.fiskmods.heroes.common.network.OpenSuitDatabaseScreenPayload;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

public class BlockSuitDatabase extends BaseEntityBlock {
    public static final MapCodec<BlockSuitDatabase> CODEC = simpleCodec(BlockSuitDatabase::new);

    public BlockSuitDatabase(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SuitDatabaseBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.SUIT_DATABASE.get(), SuitDatabaseBlockEntity::tick);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.is(ModItems.SUIT_DATA_DRIVE.get())) {
            if (!level.isClientSide && player instanceof ServerPlayer sp) {
                ModNetworking.syncFabricatorData(sp);
                PacketDistributor.sendToPlayer(sp, new OpenSuitDatabaseScreenPayload(pos, true, hand == InteractionHand.MAIN_HAND));
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            boolean mainDrive = player.getMainHandItem().is(ModItems.SUIT_DATA_DRIVE.get());
            boolean offDrive = player.getOffhandItem().is(ModItems.SUIT_DATA_DRIVE.get());
            ModNetworking.syncFabricatorData(sp);
            PacketDistributor.sendToPlayer(sp, new OpenSuitDatabaseScreenPayload(pos, mainDrive || offDrive, mainDrive));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
