package com.fiskmods.heroes.common.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class SuitDatabaseBlockEntity extends BlockEntity {
    public int playersUsing;
    public float openTimer;
    public float prevOpenTimer;

    public SuitDatabaseBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SUIT_DATABASE.get(), pos, state);
    }

    public void addUser() {
        playersUsing++;
        syncToClients();
    }

    public void removeUser() {
        playersUsing = Math.max(0, playersUsing - 1);
        syncToClients();
    }

    private void syncToClients() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, SuitDatabaseBlockEntity be) {
        be.prevOpenTimer = be.openTimer;
        if (be.playersUsing > 0) {
            be.openTimer = Math.min(1.0F, be.openTimer + 0.1F);
        } else {
            be.openTimer = Math.max(0.0F, be.openTimer - 0.1F);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("PlayersUsing", playersUsing);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        playersUsing = tag.getInt("PlayersUsing");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putInt("PlayersUsing", playersUsing);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
