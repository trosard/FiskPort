package com.fiskmods.heroes.common.menu;

import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.blockentity.AlloySmelteryBlockEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.Nullable;

public class AlloySmelteryMenu extends AbstractContainerMenu {
    private final Container container;
    private final ContainerData data;
    @Nullable
    private final AlloySmelteryBlockEntity blockEntity;
    private final ContainerLevelAccess access;

    public AlloySmelteryMenu(int id, Inventory playerInv, FriendlyByteBuf extraData) {
        this(id, playerInv, getBe(playerInv, extraData), new SimpleContainerData(4));
    }

    private static AlloySmelteryBlockEntity getBe(Inventory playerInv, FriendlyByteBuf buf) {
        BlockEntity be = playerInv.player.level().getBlockEntity(buf.readBlockPos());
        return be instanceof AlloySmelteryBlockEntity a ? a : null;
    }

    public AlloySmelteryMenu(int id, Inventory playerInv, AlloySmelteryBlockEntity be, ContainerData data) {
        super(ModMenus.ALLOY_SMELTERY.get(), id);
        this.blockEntity = be;
        this.container = be != null ? be.getInventory() : new SimpleContainer(4);
        this.data = data;
        this.access = be != null && be.getLevel() != null
                ? ContainerLevelAccess.create(be.getLevel(), be.getBlockPos())
                : ContainerLevelAccess.NULL;

        // Exact original ContainerAlloySmeltery.java coordinates on 176x161 alloy_smeltery.png:
        addSlot(new Slot(container, 0, 67, 19));
        addSlot(new Slot(container, 1, 85, 19));
        addSlot(new Slot(container, 2, 116, 34) {
            @Override
            public boolean mayPlace(ItemStack stack) { return false; }

            @Override
            public void onTake(Player player, ItemStack stack) {
                handleOutputTaken(player, stack);
                super.onTake(player, stack);
            }
        });
        addSlot(new Slot(container, 3, 39, 39) {
            @Override
            public boolean mayPlace(ItemStack stack) { return stack.is(Items.BLAZE_POWDER); }
        });

        addPlayerSlots(playerInv, 8, 79);
        addDataSlots(data);
    }

    private void handleOutputTaken(Player player, ItemStack taken) {
        if (!player.level().isClientSide && !taken.isEmpty()) {
            EventHooks.firePlayerSmeltedEvent(player, taken);
            if (blockEntity != null) {
                blockEntity.awardStoredExperience(player, taken);
            }
        }
    }

    private void addPlayerSlots(Inventory inv, int startX, int startY) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col + row * 9 + 9, startX + col * 18, startY + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, startX + col * 18, startY + 58));
        }
    }

    public int getBurnTime() { return data.get(0); }
    public int getMaxBurnTime() { return Math.max(1, data.get(1)); }
    public int getFuelAmount() { return data.get(2); }
    public int getMaxFuelAmount() { return Math.max(1, data.get(3)); }

    @Override
    public boolean stillValid(Player player) {
        if (blockEntity == null || blockEntity.isRemoved()) {
            return false;
        }
        return access.evaluate((level, pos) ->
                level.getBlockEntity(pos) == blockEntity
                        && level.getBlockState(pos).is(ModBlocks.ALLOY_SMELTERY.get())
                        && player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64.0, false);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack empty = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            empty = stack.copy();
            if (index < 4) {
                if (!moveItemStackTo(stack, 4, slots.size(), true)) return ItemStack.EMPTY;
            } else {
                if (stack.is(Items.BLAZE_POWDER)) {
                    if (!moveItemStackTo(stack, 3, 4, false)) return ItemStack.EMPTY;
                } else if (!moveItemStackTo(stack, 0, 2, false)) {
                    return ItemStack.EMPTY;
                }
            }
            if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();
            if (stack.getCount() == empty.getCount()) return ItemStack.EMPTY;
            if (index == AlloySmelteryBlockEntity.SLOT_OUTPUT) {
                ItemStack taken = empty.copyWithCount(empty.getCount() - stack.getCount());
                slot.onQuickCraft(stack, empty);
                handleOutputTaken(player, taken);
            }
        }
        return empty;
    }
}
