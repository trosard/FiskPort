package com.fiskmods.heroes.common.menu;

import com.fiskmods.heroes.common.item.ItemAmmoBag;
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

public class AmmoBagMenu extends AbstractContainerMenu {
    private final InteractionHand hand;
    private final int lockedPlayerSlot;
    private final ItemStack bagStack;
    private final SimpleContainer container;

    public AmmoBagMenu(int id, Inventory playerInv) {
        this(id, playerInv, detectHand(playerInv.player));
    }

    public AmmoBagMenu(int id, Inventory playerInv, FriendlyByteBuf buf) {
        this(id, playerInv, buf != null && buf.readableBytes() > 0 ? buf.readEnum(InteractionHand.class) : detectHand(playerInv.player));
    }

    private static InteractionHand detectHand(Player player) {
        if (player.getMainHandItem().getItem() instanceof ItemAmmoBag) {
            return InteractionHand.MAIN_HAND;
        }
        if (player.getOffhandItem().getItem() instanceof ItemAmmoBag) {
            return InteractionHand.OFF_HAND;
        }
        return InteractionHand.MAIN_HAND;
    }

    public AmmoBagMenu(int id, Inventory playerInv, InteractionHand hand) {
        super(ModMenus.AMMO_BAG.get(), id);
        this.hand = hand;
        this.lockedPlayerSlot = hand == InteractionHand.MAIN_HAND ? playerInv.selected : -1;
        ItemStack held = playerInv.player.getItemInHand(hand);
        this.bagStack = held.getItem() instanceof ItemAmmoBag ? held : ItemStack.EMPTY;

        this.container = new SimpleContainer(ItemAmmoBag.SLOT_COUNT) {
            @Override
            public void setChanged() {
                super.setChanged();
                saveBack();
            }
        };

        if (!this.bagStack.isEmpty()) {
            NonNullList<ItemStack> items = ItemAmmoBag.loadContents(this.bagStack);
            for (int i = 0; i < ItemAmmoBag.SLOT_COUNT; i++) {
                this.container.setItem(i, items.get(i));
            }
        }

        // 9 bullet slots centered cleanly above player inventory on 176x133 panel
        for (int i = 0; i < ItemAmmoBag.SLOT_COUNT; i++) {
            addSlot(new Slot(container, i, 8 + i * 18, 20) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return ItemAmmoBag.isBullet(stack);
                }
            });
        }

        // Player inventory inner=(8, 51), hotbar=(8, 109)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 51 + row * 18) {
                    @Override
                    public boolean mayPickup(Player p) {
                        return getItem() != bagStack;
                    }
                });
            }
        }
        for (int col = 0; col < 9; col++) {
            final int slotIndex = col;
            addSlot(new Slot(playerInv, col, 8 + col * 18, 109) {
                @Override
                public boolean mayPickup(Player p) {
                    return slotIndex != lockedPlayerSlot && getItem() != bagStack;
                }
            });
        }
    }

    private void saveBack() {
        if (bagStack.isEmpty()) return;
        NonNullList<ItemStack> items = NonNullList.withSize(ItemAmmoBag.SLOT_COUNT, ItemStack.EMPTY);
        for (int i = 0; i < ItemAmmoBag.SLOT_COUNT; i++) {
            items.set(i, container.getItem(i));
        }
        ItemAmmoBag.saveContents(bagStack, items);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        saveBack();
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (!bagStack.isEmpty()) {
            if (clickType == ClickType.SWAP && (button == lockedPlayerSlot || (hand == InteractionHand.OFF_HAND && button == 40))) {
                return;
            }
            if (slotId >= 0 && slotId < slots.size() && slots.get(slotId).getItem() == bagStack) {
                return;
            }
        }
        super.clicked(slotId, button, clickType, player);
    }

    @Override
    public boolean stillValid(Player player) {
        return !bagStack.isEmpty() && player.getItemInHand(hand) == bagStack;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack empty = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            empty = stack.copy();
            if (index < ItemAmmoBag.SLOT_COUNT) {
                if (!moveItemStackTo(stack, ItemAmmoBag.SLOT_COUNT, slots.size(), true)) return ItemStack.EMPTY;
            } else if (ItemAmmoBag.isBullet(stack)) {
                if (!moveItemStackTo(stack, 0, ItemAmmoBag.SLOT_COUNT, false)) return ItemStack.EMPTY;
            } else {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();
        }
        return empty;
    }
}
