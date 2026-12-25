package com.fiskmods.heroes.common.blockentity;

import com.fiskmods.heroes.common.menu.DisplayStandMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class DisplayStandBlockEntity extends BlockEntity implements MenuProvider {
    // 0=Helmet, 1=Chestplate, 2=Leggings, 3=Boots, 4=Hand Weapon, 5=Back Equipment
    public static final int TOTAL_SLOTS = 6;

    private final SimpleContainer inventory = new SimpleContainer(TOTAL_SLOTS) {
        @Override
        public void setChanged() {
            super.setChanged();
            DisplayStandBlockEntity.this.setChanged();
        }
    };

    public DisplayStandBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DISPLAY_STAND.get(), pos, state);
    }

    public SimpleContainer getInventory() {
        return inventory;
    }

    public void swapArmorWithPlayer(Player player) {
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            ItemStack standStack = inventory.getItem(i).copy();
            ItemStack playerStack = player.getItemBySlot(slots[i]).copy();
            inventory.setItem(i, playerStack);
            player.setItemSlot(slots[i], standStack);
        }
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        NonNullList<ItemStack> items = NonNullList.withSize(TOTAL_SLOTS, ItemStack.EMPTY);
        for (int i = 0; i < TOTAL_SLOTS; i++) items.set(i, inventory.getItem(i));
        ContainerHelper.saveAllItems(tag, items, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        NonNullList<ItemStack> items = NonNullList.withSize(TOTAL_SLOTS, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        for (int i = 0; i < TOTAL_SLOTS; i++) inventory.setItem(i, items.get(i));
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.fiskheroes.display_stand");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInv, Player player) {
        return new DisplayStandMenu(containerId, playerInv, this);
    }
}
