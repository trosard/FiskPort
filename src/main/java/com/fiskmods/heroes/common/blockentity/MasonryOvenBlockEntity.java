package com.fiskmods.heroes.common.blockentity;

import com.fiskmods.heroes.common.block.BlockMasonryOven;
import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class MasonryOvenBlockEntity extends BlockEntity {
    public static final int BAKE_TIME = 100;

    private int bakeProgress;
    private ItemStack input = ItemStack.EMPTY;
    private ItemStack output = ItemStack.EMPTY;

    public MasonryOvenBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MASONRY_OVEN.get(), pos, state);
    }

    public int getBakeProgress() {
        return bakeProgress;
    }

    public boolean isBaking() {
        return !input.isEmpty() && output.isEmpty();
    }

    public boolean hasOutput() {
        return !output.isEmpty();
    }

    public ItemStack getInput() {
        return input;
    }

    public ItemStack getOutput() {
        return output;
    }

    public static boolean isPizzaDough(ItemStack stack) {
        return stack.is(ModItems.PIZZA_DOUGH.get()) || stack.is(ModItems.PIZZA_BOTTOM.get());
    }

    public boolean tryInsertDough(ItemStack stack, boolean creative) {
        if (!input.isEmpty() || !output.isEmpty() || !isPizzaDough(stack)) {
            return false;
        }
        input = stack.copyWithCount(1);
        if (!creative) {
            stack.shrink(1);
        }
        bakeProgress = 0;
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            if (state.hasProperty(BlockMasonryOven.LIT) && !state.getValue(BlockMasonryOven.LIT)) {
                level.setBlock(worldPosition, state.setValue(BlockMasonryOven.LIT, true), 3);
            }
            level.playSound(null, worldPosition, SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, 0.9F, 1.0F);
            if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.FLAME,
                        worldPosition.getX() + 0.5, worldPosition.getY() + 0.9, worldPosition.getZ() + 0.5,
                        6, 0.2, 0.08, 0.2, 0.01);
            }
        }
        setChanged();
        syncToClient();
        return true;
    }

    public boolean tryCollectOutput(Player player) {
        if (output.isEmpty()) {
            return false;
        }
        ItemStack stack = output.copy();
        output = ItemStack.EMPTY;
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.7F, 1.0F);
        }
        setChanged();
        syncToClient();
        return true;
    }

    private void syncToClient() {
        if (level != null && !level.isClientSide) {
            BlockState st = getBlockState();
            level.sendBlockUpdated(worldPosition, st, st, 3);
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, MasonryOvenBlockEntity be) {
        if (be.isBaking()) {
            be.bakeProgress++;
            if (state.hasProperty(BlockMasonryOven.LIT) && !state.getValue(BlockMasonryOven.LIT)) {
                level.setBlock(pos, state.setValue(BlockMasonryOven.LIT, true), 3);
            }
            Direction facing = state.hasProperty(BlockMasonryOven.FACING)
                    ? state.getValue(BlockMasonryOven.FACING)
                    : Direction.NORTH;

            if (be.bakeProgress % 8 == 0 && level instanceof ServerLevel sl) {
                double fx = pos.getX() + 0.5 + facing.getStepX() * 0.55;
                double fz = pos.getZ() + 0.5 + facing.getStepZ() * 0.55;
                sl.sendParticles(ParticleTypes.FLAME, fx, pos.getY() + 0.45, fz, 2, 0.12, 0.06, 0.12, 0.005);
                sl.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 2, 0.15, 0.05, 0.15, 0.01);
            }

            if (be.bakeProgress >= BAKE_TIME) {
                be.bakeProgress = 0;
                be.input = ItemStack.EMPTY;
                be.output = new ItemStack(ModBlocks.PIZZA.get());
                level.playSound(null, pos, SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, 1.0F, 1.05F);
                if (level instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.FLAME,
                            pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                            10, 0.25, 0.1, 0.25, 0.02);
                    sl.sendParticles(ParticleTypes.SMOKE,
                            pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5,
                            6, 0.2, 0.1, 0.2, 0.01);
                }
                if (state.hasProperty(BlockMasonryOven.LIT) && state.getValue(BlockMasonryOven.LIT)) {
                    level.setBlock(pos, state.setValue(BlockMasonryOven.LIT, false), 3);
                }
                be.setChanged();
                be.syncToClient();
            }
        } else {
            if (be.bakeProgress != 0) {
                be.bakeProgress = 0;
                be.setChanged();
            }
            if (state.hasProperty(BlockMasonryOven.LIT) && state.getValue(BlockMasonryOven.LIT)) {
                level.setBlock(pos, state.setValue(BlockMasonryOven.LIT, false), 3);
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        NonNullList<ItemStack> items = NonNullList.withSize(2, ItemStack.EMPTY);
        items.set(0, input);
        items.set(1, output);
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putInt("BakeProgress", bakeProgress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        NonNullList<ItemStack> items = NonNullList.withSize(2, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        input = items.get(0);
        output = items.get(1);
        bakeProgress = Math.max(0, tag.getInt("BakeProgress"));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net,
                             net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket pkt,
                             HolderLookup.Provider lookupProvider) {
        CompoundTag tag = pkt.getTag();
        if (tag != null) {
            loadAdditional(tag, lookupProvider);
        }
    }
}
