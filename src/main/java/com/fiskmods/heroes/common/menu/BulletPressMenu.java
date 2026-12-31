package com.fiskmods.heroes.common.menu;

import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.blockentity.BulletPressBlockEntity;
import com.fiskmods.heroes.common.item.BulletRegistry;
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

public class BulletPressMenu extends AbstractContainerMenu {
    public static final int BTN_PREV_TIP = 0;
    public static final int BTN_NEXT_TIP = 1;
    public static final int BTN_PREV_CASING = 2;
    public static final int BTN_NEXT_CASING = 3;
    public static final int BTN_PREV_PROPELLANT = 4;
    public static final int BTN_NEXT_PROPELLANT = 5;
    public static final int BTN_PRESS = 6;

    private final Container container;
    private final ContainerData data;
    @Nullable
    private final BulletPressBlockEntity blockEntity;
    private final ContainerLevelAccess access;

    public BulletPressMenu(int id, Inventory playerInv) {
        this(id, playerInv, null, new SimpleContainerData(3));
    }

    public BulletPressMenu(int id, Inventory playerInv, FriendlyByteBuf extraData) {
        this(id, playerInv, getBe(playerInv, extraData), new SimpleContainerData(3));
    }

    private static BulletPressBlockEntity getBe(Inventory playerInv, FriendlyByteBuf buf) {
        BlockEntity be = playerInv.player.level().getBlockEntity(buf.readBlockPos());
        return be instanceof BulletPressBlockEntity bp ? bp : null;
    }

    public BulletPressMenu(int id, Inventory playerInv, @Nullable BulletPressBlockEntity be, ContainerData data) {
        super(ModMenus.BULLET_PRESS.get(), id);
        this.blockEntity = be;
        this.container = be != null ? be.getInventory() : new SimpleContainer(BulletPressBlockEntity.TOTAL_SLOTS);
        this.data = data;
        this.access = be != null && be.getLevel() != null
                ? ContainerLevelAccess.create(be.getLevel(), be.getBlockPos())
                : ContainerLevelAccess.NULL;

        // 220x204 panel layout: 3 input slots aligned with Tip / Case / Prop rows + output slot
        addSlot(new Slot(container, BulletPressBlockEntity.SLOT_TIP, 152, 25) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return BulletPressBlockEntity.isValidTip(stack);
            }
        });
        addSlot(new Slot(container, BulletPressBlockEntity.SLOT_CASING, 152, 45) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return BulletPressBlockEntity.isValidCasing(stack);
            }
        });
        addSlot(new Slot(container, BulletPressBlockEntity.SLOT_PROPELLANT, 152, 65) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return BulletPressBlockEntity.isValidPropellant(stack);
            }
        });
        addSlot(new Slot(container, BulletPressBlockEntity.SLOT_OUTPUT, 190, 45) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });

        // Centered player inventory inside 220px panel: (220 - 162)/2 = 29 -> 30
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 30 + col * 18, 122 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 30 + col * 18, 180));
        }

        addDataSlots(data);
    }

    public int getTipIdx() { return data.get(0); }
    public int getCasingIdx() { return data.get(1); }
    public int getPropellantIdx() { return data.get(2); }

    public BulletRegistry.Tip getDisplayTip() {
        return BulletRegistry.Tip.byId(data.get(0));
    }

    public BulletRegistry.Casing getDisplayCasing() {
        return BulletRegistry.Casing.byId(data.get(1));
    }

    public BulletRegistry.Propellant getDisplayPropellant() {
        return BulletRegistry.Propellant.byId(data.get(2));
    }

    public boolean isToleranceExceeded() {
        return getDisplayPropellant().power > getDisplayCasing().tolerance;
    }

    public boolean canPress(Player player) {
        if (blockEntity != null && blockEntity.getLevel() != null && !blockEntity.getLevel().isClientSide) {
            return blockEntity.canPress(player);
        }
        boolean creative = player != null && player.getAbilities().instabuild;
        BulletRegistry.Tip tip;
        BulletRegistry.Casing casing;
        BulletRegistry.Propellant propellant;
        if (creative) {
            tip = getDisplayTip();
            casing = getDisplayCasing();
            propellant = getDisplayPropellant();
        } else {
            tip = BulletPressBlockEntity.matchTip(container.getItem(BulletPressBlockEntity.SLOT_TIP));
            casing = BulletPressBlockEntity.matchCasing(container.getItem(BulletPressBlockEntity.SLOT_CASING));
            propellant = BulletPressBlockEntity.matchPropellant(container.getItem(BulletPressBlockEntity.SLOT_PROPELLANT));
            if (tip == null || casing == null || propellant == null) {
                return false;
            }
        }
        if (propellant.power > casing.tolerance) {
            return false;
        }
        ItemStack produced = BulletRegistry.createStack(tip, casing, propellant, BulletPressBlockEntity.PRESS_OUTPUT_COUNT);
        ItemStack out = container.getItem(BulletPressBlockEntity.SLOT_OUTPUT);
        if (!out.isEmpty()) {
            return ItemStack.isSameItemSameComponents(out, produced)
                    && out.getCount() + produced.getCount() <= out.getMaxStackSize();
        }
        return true;
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        switch (buttonId) {
            case BTN_PREV_TIP -> {
                if (blockEntity != null) blockEntity.cycleTip(-1);
                else data.set(0, Math.floorMod(data.get(0) - 1, BulletRegistry.Tip.values().length));
                playClick(player);
            }
            case BTN_NEXT_TIP -> {
                if (blockEntity != null) blockEntity.cycleTip(1);
                else data.set(0, Math.floorMod(data.get(0) + 1, BulletRegistry.Tip.values().length));
                playClick(player);
            }
            case BTN_PREV_CASING -> {
                if (blockEntity != null) blockEntity.cycleCasing(-1);
                else data.set(1, Math.floorMod(data.get(1) - 1, BulletRegistry.Casing.values().length));
                playClick(player);
            }
            case BTN_NEXT_CASING -> {
                if (blockEntity != null) blockEntity.cycleCasing(1);
                else data.set(1, Math.floorMod(data.get(1) + 1, BulletRegistry.Casing.values().length));
                playClick(player);
            }
            case BTN_PREV_PROPELLANT -> {
                if (blockEntity != null) blockEntity.cyclePropellant(-1);
                else data.set(2, Math.floorMod(data.get(2) - 1, BulletRegistry.Propellant.values().length));
                playClick(player);
            }
            case BTN_NEXT_PROPELLANT -> {
                if (blockEntity != null) blockEntity.cyclePropellant(1);
                else data.set(2, Math.floorMod(data.get(2) + 1, BulletRegistry.Propellant.values().length));
                playClick(player);
            }
            case BTN_PRESS -> {
                boolean ok;
                if (blockEntity != null) {
                    ok = blockEntity.pressBullets(player);
                } else {
                    ok = fallbackPress(player);
                }
                if (!ok) return false;
            }
            default -> {
                return false;
            }
        }
        broadcastChanges();
        return true;
    }

    private boolean fallbackPress(Player player) {
        boolean creative = player.getAbilities().instabuild;
        ItemStack tipStack = container.getItem(BulletPressBlockEntity.SLOT_TIP);
        ItemStack casingStack = container.getItem(BulletPressBlockEntity.SLOT_CASING);
        ItemStack propStack = container.getItem(BulletPressBlockEntity.SLOT_PROPELLANT);

        BulletRegistry.Tip tip;
        BulletRegistry.Casing casing;
        BulletRegistry.Propellant propellant;
        if (creative) {
            tip = getDisplayTip();
            casing = getDisplayCasing();
            propellant = getDisplayPropellant();
        } else {
            tip = BulletPressBlockEntity.matchTip(tipStack);
            casing = BulletPressBlockEntity.matchCasing(casingStack);
            propellant = BulletPressBlockEntity.matchPropellant(propStack);
            if (tip == null || casing == null || propellant == null) return false;
        }
        if (propellant.power > casing.tolerance) {
            return false;
        }

        ItemStack produced = BulletRegistry.createStack(tip, casing, propellant, BulletPressBlockEntity.PRESS_OUTPUT_COUNT);
        ItemStack out = container.getItem(BulletPressBlockEntity.SLOT_OUTPUT);
        if (!out.isEmpty() && (!ItemStack.isSameItemSameComponents(out, produced)
                || out.getCount() + produced.getCount() > out.getMaxStackSize())) {
            return false;
        }
        if (!creative) {
            tipStack.shrink(1);
            casingStack.shrink(1);
            propStack.shrink(1);
        }
        if (out.isEmpty()) container.setItem(BulletPressBlockEntity.SLOT_OUTPUT, produced);
        else out.grow(produced.getCount());
        container.setChanged();
        player.level().playSound(null, player.blockPosition(), ModSounds.BLOCK_BULLETPRESS_PRESS.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
        return true;
    }

    private static void playClick(Player player) {
        player.level().playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.5F, 1.1F);
    }

    @Override
    public boolean stillValid(Player player) {
        if (blockEntity == null || blockEntity.isRemoved()) {
            return false;
        }
        return access.evaluate((level, pos) ->
                level.getBlockEntity(pos) == blockEntity
                        && level.getBlockState(pos).is(ModBlocks.BULLET_PRESS.get())
                        && player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64.0, false);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack empty = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            empty = stack.copy();
            if (index < BulletPressBlockEntity.TOTAL_SLOTS) {
                if (!moveItemStackTo(stack, BulletPressBlockEntity.TOTAL_SLOTS, slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                boolean moved = false;
                if (BulletPressBlockEntity.isValidTip(stack)) {
                    moved = moveItemStackTo(stack, BulletPressBlockEntity.SLOT_TIP, BulletPressBlockEntity.SLOT_TIP + 1, false);
                }
                if (!moved && !stack.isEmpty() && BulletPressBlockEntity.isValidCasing(stack)) {
                    moved = moveItemStackTo(stack, BulletPressBlockEntity.SLOT_CASING, BulletPressBlockEntity.SLOT_CASING + 1, false);
                }
                if (!moved && !stack.isEmpty() && BulletPressBlockEntity.isValidPropellant(stack)) {
                    moved = moveItemStackTo(stack, BulletPressBlockEntity.SLOT_PROPELLANT, BulletPressBlockEntity.SLOT_PROPELLANT + 1, false);
                }
                if (!moved) {
                    return ItemStack.EMPTY;
                }
            }
            if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();
            if (stack.getCount() == empty.getCount()) return ItemStack.EMPTY;
        }
        return empty;
    }
}
