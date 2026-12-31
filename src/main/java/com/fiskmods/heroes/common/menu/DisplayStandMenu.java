package com.fiskmods.heroes.common.menu;

import com.fiskmods.heroes.common.block.BlockDisplayStand;
import com.fiskmods.heroes.common.blockentity.DisplayStandBlockEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class DisplayStandMenu extends AbstractContainerMenu {
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private final Container container;
    @Nullable
    private final DisplayStandBlockEntity blockEntity;
    private final ContainerLevelAccess access;

    public DisplayStandMenu(int id, Inventory playerInv, FriendlyByteBuf extraData) {
        this(id, playerInv, getBe(playerInv, extraData));
    }

    private static DisplayStandBlockEntity getBe(Inventory playerInv, FriendlyByteBuf buf) {
        BlockEntity be = playerInv.player.level().getBlockEntity(buf.readBlockPos());
        return be instanceof DisplayStandBlockEntity d ? d : null;
    }

    public DisplayStandMenu(int id, Inventory playerInv, DisplayStandBlockEntity be) {
        super(ModMenus.DISPLAY_STAND.get(), id);
        this.blockEntity = be;
        this.container = be != null ? be.getInventory() : new SimpleContainer(DisplayStandBlockEntity.TOTAL_SLOTS);
        this.access = be != null && be.getLevel() != null
                ? ContainerLevelAccess.create(be.getLevel(), be.getBlockPos())
                : ContainerLevelAccess.NULL;

        // Exact original ContainerDisplayStand.java coordinates on 176x176 display_stand.png:
        // 0..3: Stand Armor slots (71, 18 + i*18)
        for (int i = 0; i < 4; i++) {
            final EquipmentSlot expected = ARMOR_SLOTS[i];
            addSlot(new Slot(container, i, 71, 18 + i * 18) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return stack.getItem() instanceof ArmorItem a && a.getEquipmentSlot() == expected;
                }
            });
        }
        // 4: Stand back/extra equipment (46, 18), 5: Display casing/hand (16, 18)
        addSlot(new Slot(container, 4, 46, 18));
        addSlot(new Slot(container, 5, 16, 18) {
            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });

        // 6..9: Player Armor slots (152, 18 + i*18)
        for (int i = 0; i < 4; i++) {
            final EquipmentSlot expected = ARMOR_SLOTS[i];
            addSlot(new Slot(playerInv, 39 - i, 152, 18 + i * 18) {
                @Override
                public int getMaxStackSize() {
                    return 1;
                }

                @Override
                public boolean mayPlace(ItemStack stack) {
                    return stack.getItem() instanceof ArmorItem a && a.getEquipmentSlot() == expected;
                }
            });
        }

        // Player Inventory (y=94), Hotbar (y=152)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 94 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 8 + col * 18, 152));
        }
    }

    @Override
    public boolean stillValid(Player player) {
        if (blockEntity == null || blockEntity.isRemoved()) {
            return false;
        }
        return access.evaluate((level, pos) ->
                level.getBlockEntity(pos) == blockEntity
                        && level.getBlockState(pos).getBlock() instanceof BlockDisplayStand
                        && player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64.0, false);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack copy = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            copy = stack.copy();
            if (index < 6) {
                if (!moveItemStackTo(stack, 10, slots.size(), true)) return ItemStack.EMPTY;
            } else if (index < 10) {
                if (!moveItemStackTo(stack, 0, 4, false) && !moveItemStackTo(stack, 10, slots.size(), true)) return ItemStack.EMPTY;
            } else if (stack.getItem() instanceof ArmorItem a) {
                int sIdx = switch (a.getEquipmentSlot()) {
                    case HEAD -> 0;
                    case CHEST -> 1;
                    case LEGS -> 2;
                    case FEET -> 3;
                    default -> -1;
                };
                if (sIdx < 0 || !moveItemStackTo(stack, sIdx, sIdx + 1, false)) return ItemStack.EMPTY;
            } else if (stack.is(com.fiskmods.heroes.common.item.ModItems.DISPLAY_CASE.get())) {
                if (!moveItemStackTo(stack, 5, 6, false)) return ItemStack.EMPTY;
            } else if (!moveItemStackTo(stack, 4, 6, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();
            if (stack.getCount() == copy.getCount()) return ItemStack.EMPTY;
        }
        return copy;
    }
}
