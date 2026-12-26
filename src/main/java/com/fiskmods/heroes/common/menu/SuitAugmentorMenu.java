package com.fiskmods.heroes.common.menu;

import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.blockentity.SuitAugmentorBlockEntity;
import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import org.jetbrains.annotations.Nullable;

public class SuitAugmentorMenu extends AbstractContainerMenu {
    public static final int BTN_AUGMENT = 0;
    public static final int BTN_SELECT_TRACK_BASE = 10;

    private final Container container;
    private final ContainerData data;
    private final Player player;
    @Nullable
    private final SuitAugmentorBlockEntity blockEntity;
    private final ContainerLevelAccess access;

    public SuitAugmentorMenu(int id, Inventory playerInv) {
        this(id, playerInv, null, new SimpleContainerData(3));
    }

    public SuitAugmentorMenu(int id, Inventory playerInv, FriendlyByteBuf extraData) {
        this(id, playerInv, getBe(playerInv, extraData), new SimpleContainerData(3));
    }

    private static SuitAugmentorBlockEntity getBe(Inventory playerInv, FriendlyByteBuf buf) {
        BlockEntity be = playerInv.player.level().getBlockEntity(buf.readBlockPos());
        return be instanceof SuitAugmentorBlockEntity s ? s : null;
    }

    public SuitAugmentorMenu(int id, Inventory playerInv, @Nullable SuitAugmentorBlockEntity be, ContainerData data) {
        super(ModMenus.SUIT_AUGMENTOR.get(), id);
        this.player = playerInv.player;
        this.blockEntity = be;
        this.container = be != null ? be.getInventory() : new SimpleContainer(2);
        this.data = data;
        this.access = be != null && be.getLevel() != null
                ? ContainerLevelAccess.create(be.getLevel(), be.getBlockPos())
                : ContainerLevelAccess.NULL;

        // Coordinates match suit_augmentor.png (176x218):
        // Upper slot (armor) inner=(148, 72), lower slot (upgrade) inner=(148, 98)
        addSlot(new Slot(container, SuitAugmentorBlockEntity.SLOT_ARMOR, 148, 72) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.getItem() instanceof ItemHeroArmor;
            }
        });
        addSlot(new Slot(container, SuitAugmentorBlockEntity.SLOT_UPGRADE, 148, 98) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(ModItems.SUIT_UPGRADE.get());
            }
        });

        // Player inventory inner=(8, 133), hotbar=(8, 191)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 133 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 8 + col * 18, 191));
        }

        addDataSlots(data);
    }

    public int getUpgrades() {
        return data.get(0);
    }

    public int getMaxUpgrades() {
        int max = data.get(1);
        return max > 0 ? max : SuitAugmentorBlockEntity.MAX_UPGRADES;
    }

    public int getSelectedTrack() {
        return Math.max(0, Math.min(SuitAugmentorBlockEntity.TRACK_COUNT - 1, data.get(2)));
    }

    public ItemStack getArmorStack() {
        return container.getItem(SuitAugmentorBlockEntity.SLOT_ARMOR);
    }

    public boolean canAugment() {
        ItemStack armor = container.getItem(SuitAugmentorBlockEntity.SLOT_ARMOR);
        ItemStack upgrade = container.getItem(SuitAugmentorBlockEntity.SLOT_UPGRADE);
        boolean creative = player != null && player.getAbilities().instabuild;
        return SuitAugmentorBlockEntity.canAugmentTrack(armor, upgrade, getSelectedTrack(), creative);
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (buttonId >= BTN_SELECT_TRACK_BASE && buttonId < BTN_SELECT_TRACK_BASE + SuitAugmentorBlockEntity.TRACK_COUNT) {
            int track = buttonId - BTN_SELECT_TRACK_BASE;
            if (blockEntity != null) {
                blockEntity.setSelectedTrack(track);
            }
            data.set(2, track);
            player.level().playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.45F, 1.15F);
            broadcastChanges();
            return true;
        }
        if (buttonId != BTN_AUGMENT) return false;
        boolean success;
        int track = getSelectedTrack();
        if (blockEntity != null) {
            success = blockEntity.augmentTrack(player, track);
        } else {
            ItemStack armor = container.getItem(SuitAugmentorBlockEntity.SLOT_ARMOR);
            ItemStack upgrade = container.getItem(SuitAugmentorBlockEntity.SLOT_UPGRADE);
            boolean creative = player.getAbilities().instabuild;
            if (!SuitAugmentorBlockEntity.canAugmentTrack(armor, upgrade, track, creative)) {
                return false;
            }
            if (!creative) {
                upgrade.shrink(1);
            }
            SuitAugmentorBlockEntity.applyTrackAugment(armor, track);
            container.setChanged();
            player.level().playSound(null, player.blockPosition(), ModSounds.BLOCK_SUITAUGMENTOR_UNLOCK.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
            success = true;
        }
        if (success) {
            broadcastChanges();
        }
        return success;
    }

    @Override
    public boolean stillValid(Player player) {
        if (blockEntity == null || blockEntity.isRemoved()) {
            return false;
        }
        return access.evaluate((level, pos) ->
                level.getBlockEntity(pos) == blockEntity
                        && level.getBlockState(pos).is(ModBlocks.SUIT_AUGMENTOR.get())
                        && player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64.0, false);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack empty = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            empty = stack.copy();
            if (index < 2) {
                if (!moveItemStackTo(stack, 2, slots.size(), true)) return ItemStack.EMPTY;
            } else if (stack.getItem() instanceof ItemHeroArmor) {
                if (!moveItemStackTo(stack, 0, 1, false)) return ItemStack.EMPTY;
            } else if (stack.is(ModItems.SUIT_UPGRADE.get())) {
                if (!moveItemStackTo(stack, 1, 2, false)) return ItemStack.EMPTY;
            } else {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();
            if (stack.getCount() == empty.getCount()) return ItemStack.EMPTY;
        }
        return empty;
    }
}
