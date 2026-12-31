package com.fiskmods.heroes.common.menu;

import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.item.ItemSuitDrive;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;
import java.util.List;

/**
 * Suit Database Menu: place a Suit Data Drive in slot 0 and click any hero in the catalog
 * to download its blueprint onto the drive!
 */
public class SuitDatabaseMenu extends AbstractContainerMenu {
    private final ContainerLevelAccess access;
    private final SimpleContainer driveSlot = new SimpleContainer(1);
    private final List<Hero> catalog;

    public SuitDatabaseMenu(int id, Inventory playerInv) {
        this(id, playerInv, ContainerLevelAccess.NULL);
    }

    public SuitDatabaseMenu(int id, Inventory playerInv, ContainerLevelAccess access) {
        super(ModMenus.SUIT_DATABASE.get(), id);
        this.access = access;
        this.catalog = HeroRegistry.INSTANCE.getAllHeroes().stream()
                .filter(h -> !h.isHidden())
                .sorted(Comparator.comparing(Hero::getTier).thenComparing(Hero::getName))
                .toList();

        // Slot 0: Suit Data Drive
        addSlot(new Slot(driveSlot, 0, 148, 22) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(ModItems.SUIT_DATA_DRIVE.get());
            }
        });

        // Player Inventory
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 134 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 8 + col * 18, 192));
        }
    }

    public List<Hero> getCatalog() {
        return catalog;
    }

    public ItemStack getDriveStack() {
        return driveSlot.getItem(0);
    }

    @Override
    public boolean clickMenuButton(Player player, int heroIndex) {
        if (heroIndex < 0 || heroIndex >= catalog.size()) return false;
        ItemStack drive = driveSlot.getItem(0);
        if (drive.isEmpty() || !drive.is(ModItems.SUIT_DATA_DRIVE.get())) return false;

        Hero hero = catalog.get(heroIndex);
        if (!player.isCreative()) {
            com.fiskmods.heroes.common.fabricator.FabricatorPlayerData data =
                    player.getData(com.fiskmods.heroes.common.data.ModAttachments.FABRICATOR_DATA);
            if (!data.isSuitUnlocked(hero)) return false;
        }
        ItemSuitDrive.addOrSelectHero(drive, hero.getName());
        driveSlot.setChanged();
        access.execute((level, pos) ->
                level.playSound(null, pos, ModSounds.BLOCK_SUITDATABASE_UNLOCK.get(), SoundSource.BLOCKS, 0.9F, 1.0F));
        broadcastChanges();
        return true;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        access.execute((level, pos) -> clearContainer(player, driveSlot));
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.SUIT_DATABASE.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack copy = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            copy = stack.copy();
            if (index == 0) {
                if (!moveItemStackTo(stack, 1, slots.size(), true)) return ItemStack.EMPTY;
            } else if (stack.is(ModItems.SUIT_DATA_DRIVE.get())) {
                if (!moveItemStackTo(stack, 0, 1, false)) return ItemStack.EMPTY;
            } else {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();
        }
        return copy;
    }
}
