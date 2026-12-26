package com.fiskmods.heroes.common.menu;

import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.List;

/**
 * Suit Iterator Menu: place superhero armor pieces into slots 0..3 and cycle between
 * `$DEFAULT` and all `alts` defined in heropack.json (e.g., Iron Man MK45/MK46c/MK47, Flash S1/S2/Earth-X).
 */
public class SuitIteratorMenu extends AbstractContainerMenu {
    public static final int BTN_PREV = 0;
    public static final int BTN_NEXT = 1;

    private final ContainerLevelAccess access;
    private final SimpleContainer armorContainer = new SimpleContainer(4);

    public SuitIteratorMenu(int id, Inventory playerInv) {
        this(id, playerInv, ContainerLevelAccess.NULL);
    }

    public SuitIteratorMenu(int id, Inventory playerInv, ContainerLevelAccess access) {
        super(ModMenus.SUIT_ITERATOR.get(), id);
        this.access = access;

        for (int i = 0; i < 4; i++) {
            final int slotIdx = i;
            addSlot(new Slot(armorContainer, i, 15, 18 + i * 18) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return stack.getItem() instanceof ItemHeroArmor armor && armor.armorSlotIndex == slotIdx;
                }
            });
        }

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 106 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 8 + col * 18, 164));
        }
    }

    public HeroIteration getCurrentIteration() {
        for (int i = 0; i < 4; i++) {
            ItemStack s = armorContainer.getItem(i);
            if (!s.isEmpty() && s.getItem() instanceof ItemHeroArmor) {
                HeroIteration iter = ItemHeroArmor.get(s);
                if (iter != null) return iter;
            }
        }
        return null;
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        HeroIteration current = getCurrentIteration();
        if (current == null) return false;

        Hero hero = current.hero;
        List<HeroIteration> all = new ArrayList<>(hero.getIterations());
        if (all.size() <= 1) return false;

        int nextIdx;
        if (buttonId >= 100) {
            nextIdx = Math.floorMod(buttonId - 100, all.size());
        } else if (buttonId == BTN_PREV || buttonId == BTN_NEXT) {
            int idx = all.indexOf(current);
            if (idx < 0) idx = 0;
            nextIdx = Math.floorMod(idx + (buttonId == BTN_NEXT ? 1 : -1), all.size());
        } else {
            return false;
        }
        HeroIteration target = all.get(nextIdx);

        for (int i = 0; i < 4; i++) {
            ItemStack s = armorContainer.getItem(i);
            if (!s.isEmpty() && s.getItem() instanceof ItemHeroArmor) {
                HeroIteration pieceIter = ItemHeroArmor.get(s);
                if (pieceIter != null && pieceIter.hero.equals(hero)) {
                    ModDataComponents.HeroSuitComponent old = s.get(ModDataComponents.HERO_SUIT.get());
                    ModDataComponents.HeroSuitComponent updated = old != null
                            ? old.withHeroType(target.getName())
                            : new ModDataComponents.HeroSuitComponent(target.getName(), 0, false, 0);
                    s.set(ModDataComponents.HERO_SUIT.get(), updated);
                    CustomData customData = s.get(DataComponents.CUSTOM_DATA);
                    if (customData != null && !customData.isEmpty()) {
                        CompoundTag tag = customData.copyTag();
                        if (tag.contains("HeroType")) {
                            tag.remove("HeroType");
                            if (tag.isEmpty()) {
                                s.remove(DataComponents.CUSTOM_DATA);
                            } else {
                                s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
                            }
                        }
                    }
                }
            }
        }
        armorContainer.setChanged();
        access.execute((level, pos) ->
                level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.8F, 1.2F));
        broadcastChanges();
        return true;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        access.execute((level, pos) -> clearContainer(player, armorContainer));
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.SUIT_ITERATOR.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack copy = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            copy = stack.copy();
            if (index < 4) {
                if (!moveItemStackTo(stack, 4, slots.size(), true)) return ItemStack.EMPTY;
            } else if (stack.getItem() instanceof ItemHeroArmor armor) {
                int targetSlot = armor.armorSlotIndex;
                if (!moveItemStackTo(stack, targetSlot, targetSlot + 1, false)) return ItemStack.EMPTY;
            } else {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();
            if (stack.getCount() == copy.getCount()) return ItemStack.EMPTY;
        }
        return copy;
    }
}
