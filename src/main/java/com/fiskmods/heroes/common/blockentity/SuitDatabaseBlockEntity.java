package com.fiskmods.heroes.common.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.UUID;

public class SuitDatabaseBlockEntity extends BlockEntity {
    private static final double MAX_VIEWER_DIST_SQ = 100.0;

    private final transient Set<UUID> activeUsers = new HashSet<>();
    private transient int legacyUsers;
    public int playersUsing;
    public float openTimer;
    public float prevOpenTimer;

    public SuitDatabaseBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SUIT_DATABASE.get(), pos, state);
    }

    public boolean isOpen() {
        return playersUsing > 0;
    }

    public int getPlayersUsing() {
        return playersUsing;
    }

    public void addUser() {
        legacyUsers++;
        updateUserCount();
    }

    public void removeUser() {
        legacyUsers = Math.max(0, legacyUsers - 1);
        updateUserCount();
    }

    public void addUser(UUID playerId) {
        if (playerId != null && activeUsers.add(playerId)) {
            updateUserCount();
        }
    }

    public void removeUser(UUID playerId) {
        if (playerId != null && activeUsers.remove(playerId)) {
            updateUserCount();
        }
    }

    private void updateUserCount() {
        int next = activeUsers.size() + legacyUsers;
        if (next != playersUsing) {
            playersUsing = next;
            syncToClients();
        }
    }

    private void syncToClients() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, SuitDatabaseBlockEntity be) {
        if (!level.isClientSide && level instanceof ServerLevel sl && level.getGameTime() % 20 == 0 && !be.activeUsers.isEmpty()) {
            boolean removedAny = false;
            double cx = pos.getX() + 0.5;
            double cy = pos.getY() + 0.5;
            double cz = pos.getZ() + 0.5;
            Iterator<UUID> it = be.activeUsers.iterator();
            while (it.hasNext()) {
                ServerPlayer player = sl.getServer().getPlayerList().getPlayer(it.next());
                if (player == null || player.isRemoved() || player.level() != sl
                        || player.distanceToSqr(cx, cy, cz) > MAX_VIEWER_DIST_SQ) {
                    it.remove();
                    removedAny = true;
                }
            }
            if (removedAny) {
                be.updateUserCount();
            }
        }

        be.prevOpenTimer = be.openTimer;
        if (be.isOpen()) {
            be.openTimer = Math.min(1.0F, be.openTimer + 0.1F);
        } else {
            be.openTimer = Math.max(0.0F, be.openTimer - 0.1F);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        // Intentionally do not persist transient viewer counts to disk.
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        activeUsers.clear();
        legacyUsers = 0;
        playersUsing = 0;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putInt("PlayersUsing", playersUsing);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider lookupProvider) {
        super.handleUpdateTag(tag, lookupProvider);
        playersUsing = Math.max(0, tag.getInt("PlayersUsing"));
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, ClientboundBlockEntityDataPacket pkt,
                             HolderLookup.Provider lookupProvider) {
        CompoundTag tag = pkt.getTag();
        if (tag != null) {
            handleUpdateTag(tag, lookupProvider);
        }
    }
}
