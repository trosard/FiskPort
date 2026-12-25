package com.fiskmods.heroes.common.blockentity;

import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.fabricator.FabricatorRecipe;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.item.ItemSuitDrive;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.menu.SuitFabricatorMenu;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public class SuitFabricatorBlockEntity extends BlockEntity implements MenuProvider {
    public static final int INGREDIENT_SLOTS = 10; // 0..9
    public static final int SLOT_DRIVE = 10;
    public static final int SLOT_CORE = 11;
    public static final int SLOT_OUTPUT_START = 12; // 12..15 (Helmet, Chest, Legs, Boots)
    public static final int TOTAL_SLOTS = 16;
    public static final int MAX_PRINT_TIME = 200;

    private final SimpleContainer inventory = new SimpleContainer(TOTAL_SLOTS) {
        @Override
        public void setChanged() {
            super.setChanged();
            SuitFabricatorBlockEntity.this.syncAndSave();
        }
    };

    private boolean printing;
    private int printTime;
    public float warmup;
    public float prevWarmup;

    public final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> printTime;
                case 1 -> MAX_PRINT_TIME;
                case 2 -> printing ? 1 : 0;
                case 3 -> canPrint() ? 1 : 0;
                case 4 -> isCosmic() ? 1 : 0;
                case 5 -> hasOutputItems() ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            switch (index) {
                case 0 -> printTime = value;
                case 2 -> printing = value != 0;
            }
        }

        @Override
        public int getCount() {
            return 6;
        }
    };

    public SuitFabricatorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SUIT_FABRICATOR.get(), pos, state);
    }

    public SimpleContainer getInventory() {
        return inventory;
    }

    public boolean isCosmic() {
        return getBlockState().is(ModBlocks.COSMIC_SUIT_FABRICATOR.get());
    }

    public boolean isPrinting() {
        return printing;
    }

    public int getPrintTime() {
        return printTime;
    }

    public float getPrintProgress(float partialTick) {
        return Math.min(1.0F, Math.max(0.0F, (printTime + (printing ? partialTick : 0.0F)) / MAX_PRINT_TIME));
    }

    public Hero getSelectedHero() {
        ItemStack drive = inventory.getItem(SLOT_DRIVE);
        if (drive.isEmpty() || !drive.is(ModItems.SUIT_DATA_DRIVE.get())) return null;
        return ItemSuitDrive.getSelectedHero(drive);
    }

    public boolean hasOutputItems() {
        for (int i = 0; i < 4; i++) {
            if (!inventory.getItem(SLOT_OUTPUT_START + i).isEmpty()) return true;
        }
        return false;
    }

    public void giveOutputToPlayer(Player player) {
        boolean any = false;
        for (int i = 0; i < 4; i++) {
            ItemStack stack = inventory.getItem(SLOT_OUTPUT_START + i);
            if (!stack.isEmpty()) {
                any = true;
                ItemStack copy = stack.copy();
                if (!player.getInventory().add(copy)) {
                    player.drop(copy, false);
                }
                inventory.setItem(SLOT_OUTPUT_START + i, ItemStack.EMPTY);
            }
        }
        if (any) {
            if (level != null) {
                level.playSound(null, worldPosition, SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.BLOCKS, 1.0F, 1.0F);
            }
            syncAndSave();
        }
    }

    public boolean canPrint() {
        if (hasOutputItems()) return false;
        Hero hero = getSelectedHero();
        if (hero == null) return false;
        FabricatorRecipe recipe = hero.getFabricatorRecipe();
        if (recipe == null) return false;
        if (recipe.isCosmic && !isCosmic()) return false;

        ItemStack core = inventory.getItem(SLOT_CORE);
        if (core.isEmpty() || !core.is(ModItems.SUIT_CORE.get())) return false;

        Map<String, Integer> needed = new LinkedHashMap<>(recipe.getItems());
        for (int i = 0; i < INGREDIENT_SLOTS && !needed.isEmpty(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty()) continue;
            int available = stack.getCount();
            Iterator<Map.Entry<String, Integer>> it = needed.entrySet().iterator();
            while (it.hasNext() && available > 0) {
                Map.Entry<String, Integer> e = it.next();
                if (FabricatorRecipe.matchesKey(stack, e.getKey())) {
                    int take = Math.min(available, e.getValue());
                    available -= take;
                    int rem = e.getValue() - take;
                    if (rem <= 0) it.remove();
                    else e.setValue(rem);
                }
            }
        }
        return needed.isEmpty();
    }

    public void startPrint() {
        if (!printing && canPrint()) {
            printing = true;
            printTime = 0;
            if (level != null) {
                level.playSound(null, worldPosition, ModSounds.BLOCK_SUITFABRICATOR_PRINT.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
            }
            syncAndSave();
        }
    }

    public void cycleDriveHero() {
        if (printing) return;
        ItemStack drive = inventory.getItem(SLOT_DRIVE);
        if (!drive.isEmpty() && drive.is(ModItems.SUIT_DATA_DRIVE.get())) {
            ItemSuitDrive.cycleIndex(drive);
            syncAndSave();
        }
    }

    private void syncAndSave() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, SuitFabricatorBlockEntity be) {
        be.prevWarmup = be.warmup;
        if (be.printing) {
            be.warmup = Math.min(1.0F, be.warmup + 0.08F);
        } else {
            be.warmup = Math.max(0.0F, be.warmup - 0.1F);
        }

        if (level.isClientSide) {
            if (be.printing && be.printTime < MAX_PRINT_TIME) {
                be.printTime++;
            }
            return;
        }

        if (!be.printing) return;

        if (!be.canPrint()) {
            be.printing = false;
            be.printTime = 0;
            be.syncAndSave();
            return;
        }

        be.printTime++;
        if (be.printTime >= MAX_PRINT_TIME) {
            Hero hero = be.getSelectedHero();
            if (hero != null && hero.getFabricatorRecipe() != null) {
                Map<String, Integer> needed = new LinkedHashMap<>(hero.getFabricatorRecipe().getItems());
                for (int i = INGREDIENT_SLOTS - 1; i >= 0 && !needed.isEmpty(); i--) {
                    ItemStack stack = be.inventory.getItem(i);
                    if (stack.isEmpty()) continue;
                    Iterator<Map.Entry<String, Integer>> it = needed.entrySet().iterator();
                    while (it.hasNext() && !stack.isEmpty()) {
                        Map.Entry<String, Integer> e = it.next();
                        if (FabricatorRecipe.matchesKey(stack, e.getKey())) {
                            int take = Math.min(stack.getCount(), e.getValue());
                            stack.shrink(take);
                            int rem = e.getValue() - take;
                            if (rem <= 0) it.remove();
                            else e.setValue(rem);
                        }
                    }
                }
                be.inventory.getItem(SLOT_CORE).shrink(1);

                HeroIteration iter = hero.getDefault();
                for (int slot = 0; slot < 4; slot++) {
                    be.inventory.setItem(SLOT_OUTPUT_START + slot, iter.createArmor(slot));
                }
            }
            be.printing = false;
            be.printTime = 0;
            be.syncAndSave();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        NonNullList<ItemStack> items = NonNullList.withSize(TOTAL_SLOTS, ItemStack.EMPTY);
        for (int i = 0; i < TOTAL_SLOTS; i++) items.set(i, inventory.getItem(i));
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putBoolean("Printing", printing);
        tag.putInt("PrintTime", printTime);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        NonNullList<ItemStack> items = NonNullList.withSize(TOTAL_SLOTS, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        for (int i = 0; i < TOTAL_SLOTS; i++) inventory.setItem(i, items.get(i));
        printing = tag.getBoolean("Printing");
        printTime = tag.getInt("PrintTime");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        saveAdditional(tag, registries);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(isCosmic() ? "block.fiskheroes.cosmic_suit_fabricator" : "block.fiskheroes.suit_fabricator");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInv, Player player) {
        return new SuitFabricatorMenu(containerId, playerInv, this, dataAccess);
    }
}
