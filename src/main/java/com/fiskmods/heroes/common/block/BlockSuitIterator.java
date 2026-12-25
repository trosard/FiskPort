package com.fiskmods.heroes.common.block;

import com.fiskmods.heroes.common.menu.SuitIteratorMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class BlockSuitIterator extends Block {
    public BlockSuitIterator(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            sp.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new SuitIteratorMenu(id, inv, ContainerLevelAccess.create(level, pos)),
                    Component.translatable("block.fiskheroes.suit_iterator")
            ));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
