package com.fiskmods.heroes.common.menu;

import com.fiskmods.heroes.common.item.ItemQuiver;
import net.minecraft.core.NonNullList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class QuiverMenu extends AbstractContainerMenu {
    private final InteractionHand hand;
    private final int lockedPlayerSlot;
    private final ItemStack quiverStack;
    private final SimpleContainer container;

    public QuiverMenu(int id, Inventory playerInv) {
        this(id, playerInv, detectHand(playerInv.player));
    }

    public QuiverMenu(int id, Inventory playerInv, FriendlyByteBuf buf) {
        this(id, playerInv, buf != null && buf.readableBytes() > 0 ? buf.readEnum(InteractionHand.class) : detectHand(playerInv.player));
    }

    private static InteractionHand detectHand(Player player) {
        if (player.getMainHandItem().getItem() instanceof ItemQuiver) {
            return InteractionHand.MAIN_HAND;
        }
        if (player.getOffhandItem().getItem() instanceof ItemQuiver) {
            return InteractionHand.OFF_HAND;
        }
        return InteractionHand.MAIN_HAND;
    }

    public QuiverMenu(int id, Inventory playerInv, InteractionHand hand) {
        super(ModMenus.QUIVER.get(), id);
        this.hand = hand;
        this.lockedPlayerSlot = hand == InteractionHand.MAIN_HAND ? playerInv.selected : -1;
        ItemStack held = playerInv.player.getItemInHand(hand);
        this.quiverStack = held.getItem() instanceof ItemQuiver ? held : ItemStack.EMPTY;

        this.container = new SimpleContainer(ItemQuiver.SLOT_COUNT) {
            @Override
            public void setChanged() {
                super.setChanged();
                saveBack();
            }
        };

        if (!this.quiverStack.isEmpty()) {
            NonNullList<ItemStack> items = ItemQuiver.loadContents(this.quiverStack);
            for (int i = 0; i < ItemQuiver.SLOT_COUNT; i++) {
                this.container.setItem(i, items.get(i));
            }
        }

        // Exact quiver.png (176x133) coordinates: 5 slots at inner=(44+i*18, 20)
        for (int i = 0; i < ItemQuiver.SLOT_COUNT; i++) {
            addSlot(new Slot(container, i, 44 + i * 18, 20) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return ItemQuiver.isArrow(stack);
                }
            });
        }

        // Player inventory inner=(8, 51), hotbar=(8, 109)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 51 + row * 18) {
                    @Override
                    public boolean mayPickup(Player p) {
                        return getItem() != quiverStack;
                    }
                });
            }
        }
        for (int col = 0; col < 9; col++) {
            final int slotIndex = col;
            addSlot(new Slot(playerInv, col, 8 + col * 18, 109) {
                @Override
                public boolean mayPickup(Player p) {
                    return slotIndex != lockedPlayerSlot && getItem() != quiverStack;
                }
            });
        }
    }

    private void saveBack() {
        if (quiverStack.isEmpty()) return;
        NonNullList<ItemStack> items = NonNullList.withSize(ItemQuiver.SLOT_COUNT, ItemStack.EMPTY);
        for (int i = 0; i < ItemQuiver.SLOT_COUNT; i++) {
            items.set(i, container.getItem(i));
        }
        ItemQuiver.saveContents(quiverStack, items);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        saveBack();
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (!quiverStack.isEmpty()) {
            if (clickType == ClickType.SWAP && (button == lockedPlayerSlot || (hand == InteractionHand.OFF_HAND && button == 40))) {
                return;
            }
            if (slotId >= 0 && slotId < slots.size() && slots.get(slotId).getItem() == quiverStack) {
                return;
            }
        }
        super.clicked(slotId, button, clickType, player);
    }

    @Override
    public boolean stillValid(Player player) {
        return !quiverStack.isEmpty() && player.getItemInHand(hand) == quiverStack;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack empty = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            empty = stack.copy();
            if (index < ItemQuiver.SLOT_COUNT) {
                if (!moveItemStackTo(stack, ItemQuiver.SLOT_COUNT, slots.size(), true)) return ItemStack.EMPTY;
            } else if (ItemQuiver.isArrow(stack)) {
                if (!moveItemStackTo(stack, 0, ItemQuiver.SLOT_COUNT, false)) return ItemStack.EMPTY;
            } else {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();
        }
        return empty;
    }
}
