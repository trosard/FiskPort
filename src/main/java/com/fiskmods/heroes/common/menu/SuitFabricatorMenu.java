package com.fiskmods.heroes.common.menu;

import com.fiskmods.heroes.common.block.BlockSuitFabricator;
import com.fiskmods.heroes.common.blockentity.SuitFabricatorBlockEntity;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.item.ItemSuitDrive;
import com.fiskmods.heroes.common.item.ModItems;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

public class SuitFabricatorMenu extends AbstractContainerMenu {
    public static final int BTN_PRINT = 0;
    public static final int BTN_CYCLE_HERO = 1;
    public static final int BTN_TAKE_SUIT = 2;

    private final SuitFabricatorBlockEntity blockEntity;
    private final Container container;
    private final ContainerData data;
    private final ContainerLevelAccess access;

    public SuitFabricatorMenu(int id, Inventory playerInv, FriendlyByteBuf extraData) {
        this(id, playerInv, getBe(playerInv, extraData), new SimpleContainerData(6));
    }

    private static SuitFabricatorBlockEntity getBe(Inventory playerInv, FriendlyByteBuf buf) {
        BlockEntity be = playerInv.player.level().getBlockEntity(buf.readBlockPos());
        return be instanceof SuitFabricatorBlockEntity f ? f : null;
    }

    public SuitFabricatorMenu(int id, Inventory playerInv, SuitFabricatorBlockEntity be, ContainerData data) {
        super(ModMenus.SUIT_FABRICATOR.get(), id);
        this.blockEntity = be;
        this.container = be != null ? be.getInventory() : new SimpleContainer(SuitFabricatorBlockEntity.TOTAL_SLOTS);
        this.data = data;
        this.access = be != null && be.getLevel() != null
                ? ContainerLevelAccess.create(be.getLevel(), be.getBlockPos())
                : ContainerLevelAccess.NULL;

        // Match exact original ContainerSuitFabricator.java coordinates on 176x182 suit_fabricator.png:
        // 0..9: 2x5 ingredient grid
        for (int i = 0; i < 10; i++) {
            addSlot(new Slot(container, i, 53 + (i % 5) * 18, 18 + (i / 5) * 18) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return !stack.is(ModItems.SUIT_DATA_DRIVE.get()) && !stack.is(ModItems.SUIT_CORE.get());
                }
            });
        }

        // 10: Suit Data Drive
        addSlot(new Slot(container, SuitFabricatorBlockEntity.SLOT_DRIVE, 13, 66) {
            @Override
            public int getMaxStackSize() {
                return 1;
            }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(ModItems.SUIT_DATA_DRIVE.get());
            }
        });

        // 11: Suit Core
        addSlot(new Slot(container, SuitFabricatorBlockEntity.SLOT_CORE, 147, 18) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(ModItems.SUIT_CORE.get());
            }
        });

        // Player Inventory (176x182 -> inv starts at y=100, hotbar y=158)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 100 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 8 + col * 18, 158));
        }

        addDataSlots(data);
    }

    public int getPrintTime() { return data.get(0); }
    public int getMaxPrintTime() { return Math.max(1, data.get(1)); }
    public boolean isPrinting() { return data.get(2) != 0; }
    public boolean canPrint() { return data.get(3) != 0; }
    public boolean isCosmic() { return data.get(4) != 0; }
    public boolean hasOutput() { return data.get(5) != 0; }

    public ItemStack getDriveStack() {
        return container.getItem(SuitFabricatorBlockEntity.SLOT_DRIVE);
    }

    public Hero getSelectedHero() {
        ItemStack drive = getDriveStack();
        if (drive.isEmpty() || !drive.is(ModItems.SUIT_DATA_DRIVE.get())) return null;
        return ItemSuitDrive.getSelectedHero(drive);
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (blockEntity == null) return false;
        if (buttonId == BTN_PRINT) {
            blockEntity.startPrint();
            return true;
        }
        if (buttonId == BTN_CYCLE_HERO) {
            blockEntity.cycleDriveHero();
            broadcastChanges();
            return true;
        }
        if (buttonId == BTN_TAKE_SUIT) {
            blockEntity.giveOutputToPlayer(player);
            broadcastChanges();
            return true;
        }
        return false;
    }

    @Override
    public boolean stillValid(Player player) {
        if (blockEntity == null || blockEntity.isRemoved()) {
            return false;
        }
        return access.evaluate((level, pos) ->
                level.getBlockEntity(pos) == blockEntity
                        && level.getBlockState(pos).getBlock() instanceof BlockSuitFabricator
                        && player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64.0, false);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        final int containerSlots = 12; // 0..11
        ItemStack copy = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            copy = stack.copy();
            if (index < containerSlots) {
                if (!moveItemStackTo(stack, containerSlots, slots.size(), true)) return ItemStack.EMPTY;
            } else {
                if (stack.is(ModItems.SUIT_DATA_DRIVE.get())) {
                    if (!moveItemStackTo(stack, SuitFabricatorBlockEntity.SLOT_DRIVE, SuitFabricatorBlockEntity.SLOT_DRIVE + 1, false)) return ItemStack.EMPTY;
                } else if (stack.is(ModItems.SUIT_CORE.get())) {
                    if (!moveItemStackTo(stack, SuitFabricatorBlockEntity.SLOT_CORE, SuitFabricatorBlockEntity.SLOT_CORE + 1, false)) return ItemStack.EMPTY;
                } else if (!moveItemStackTo(stack, 0, SuitFabricatorBlockEntity.INGREDIENT_SLOTS, false)) {
                    return ItemStack.EMPTY;
                }
            }
            if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();
            if (stack.getCount() == copy.getCount()) return ItemStack.EMPTY;
        }
        return copy;
    }
}
