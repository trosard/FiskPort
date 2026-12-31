package com.fiskmods.heroes.common.blockentity;

import com.fiskmods.heroes.common.block.BlockAlloySmeltery;
import com.fiskmods.heroes.common.menu.AlloySmelteryMenu;
import com.fiskmods.heroes.common.recipe.AlloyRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class AlloySmelteryBlockEntity extends BlockEntity implements MenuProvider {
    public static final int SLOT_INPUT_1 = 0;
    public static final int SLOT_INPUT_2 = 1;
    public static final int SLOT_OUTPUT = 2;
    public static final int SLOT_FUEL = 3;
    public static final int MAX_FUEL_AMOUNT = 8;
    public static final int MAX_BURN_TIME = 200;

    private final SimpleContainer inventory = new SimpleContainer(4) {
        @Override
        public void setChanged() {
            super.setChanged();
            AlloySmelteryBlockEntity.this.setChanged();
        }
    };

    private int fuelAmount;
    private int burnTime;
    private float storedXp;

    public final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> burnTime;
                case 1 -> MAX_BURN_TIME;
                case 2 -> fuelAmount;
                case 3 -> MAX_FUEL_AMOUNT;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            switch (index) {
                case 0 -> burnTime = value;
                case 2 -> fuelAmount = value;
            }
        }

        @Override
        public int getCount() {
            return 4;
        }
    };

    public AlloySmelteryBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ALLOY_SMELTERY.get(), pos, state);
    }

    public SimpleContainer getInventory() {
        return inventory;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, AlloySmelteryBlockEntity be) {
        boolean dirty = false;
        boolean wasLit = be.burnTime > 0;

        ItemStack fuel = be.inventory.getItem(SLOT_FUEL);
        if (be.fuelAmount <= 0 && !fuel.isEmpty() && fuel.is(Items.BLAZE_POWDER)) {
            fuel.shrink(1);
            be.fuelAmount = MAX_FUEL_AMOUNT;
            dirty = true;
        }

        ItemStack in1 = be.inventory.getItem(SLOT_INPUT_1);
        ItemStack in2 = be.inventory.getItem(SLOT_INPUT_2);
        AlloyRecipes.AlloyRecipe recipe = AlloyRecipes.findMatch(in1, in2);

        if (be.fuelAmount > 0 && recipe != null && canAcceptOutput(be.inventory.getItem(SLOT_OUTPUT), recipe.createOutput())) {
            be.burnTime++;
            dirty = true;
            if (be.burnTime >= MAX_BURN_TIME) {
                be.burnTime = 0;
                if (recipe.matchesDirect(in1, in2)) {
                    in1.shrink(recipe.count1());
                    in2.shrink(recipe.count2());
                } else {
                    in1.shrink(recipe.count2());
                    in2.shrink(recipe.count1());
                }
                ItemStack out = be.inventory.getItem(SLOT_OUTPUT);
                ItemStack produced = recipe.createOutput();
                if (out.isEmpty()) {
                    be.inventory.setItem(SLOT_OUTPUT, produced);
                } else {
                    out.grow(produced.getCount());
                }
                be.storedXp += recipe.xp();
                be.fuelAmount--;
            }
        } else if (be.burnTime > 0) {
            be.burnTime = 0;
            dirty = true;
        }

        boolean isLit = be.burnTime > 0;
        if (wasLit != isLit && state.hasProperty(BlockAlloySmeltery.LIT)) {
            level.setBlock(pos, state.setValue(BlockAlloySmeltery.LIT, isLit), 3);
            dirty = true;
        }

        if (dirty) {
            be.setChanged();
        }
    }

    public void awardStoredExperience(Player player, ItemStack takenStack) {
        if (level instanceof ServerLevel serverLevel && storedXp > 0.0F) {
            float xp = storedXp;
            storedXp = 0.0F;
            setChanged();
            int whole = Mth.floor(xp);
            float frac = Mth.frac(xp);
            if (frac != 0.0F && Math.random() < (double) frac) {
                whole++;
            }
            if (whole > 0) {
                ExperienceOrb.award(serverLevel, player.position(), whole);
            }
        }
    }

    public void dropStoredExperience(ServerLevel serverLevel, net.minecraft.world.phys.Vec3 pos) {
        if (storedXp > 0.0F) {
            float xp = storedXp;
            storedXp = 0.0F;
            int whole = Mth.floor(xp);
            float frac = Mth.frac(xp);
            if (frac != 0.0F && Math.random() < (double) frac) {
                whole++;
            }
            if (whole > 0) {
                ExperienceOrb.award(serverLevel, pos, whole);
            }
        }
    }

    private static boolean canAcceptOutput(ItemStack current, ItemStack produced) {
        if (current.isEmpty()) return true;
        if (!ItemStack.isSameItemSameComponents(current, produced)) return false;
        return current.getCount() + produced.getCount() <= current.getMaxStackSize();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        NonNullList<ItemStack> items = NonNullList.withSize(4, ItemStack.EMPTY);
        for (int i = 0; i < 4; i++) items.set(i, inventory.getItem(i));
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putInt("FuelAmount", fuelAmount);
        tag.putInt("BurnTime", burnTime);
        tag.putFloat("StoredXp", storedXp);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        NonNullList<ItemStack> items = NonNullList.withSize(4, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        for (int i = 0; i < 4; i++) inventory.setItem(i, items.get(i));
        fuelAmount = tag.getInt("FuelAmount");
        burnTime = tag.getInt("BurnTime");
        storedXp = Math.max(0.0F, tag.getFloat("StoredXp"));
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.fiskheroes.alloy_smeltery");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInv, Player player) {
        return new AlloySmelteryMenu(containerId, playerInv, this, dataAccess);
    }
}
