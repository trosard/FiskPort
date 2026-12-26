package com.fiskmods.heroes.common.blockentity;

import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.item.BulletRegistry;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.menu.BulletPressMenu;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class BulletPressBlockEntity extends BlockEntity implements MenuProvider {
    public static final int SLOT_TIP = 0;
    public static final int SLOT_CASING = 1;
    public static final int SLOT_PROPELLANT = 2;
    public static final int SLOT_OUTPUT = 3;
    public static final int TOTAL_SLOTS = 4;
    public static final int PRESS_OUTPUT_COUNT = 8;

    private final SimpleContainer inventory = new SimpleContainer(TOTAL_SLOTS) {
        @Override
        public void setChanged() {
            super.setChanged();
            if (!loading) {
                syncResolvedFromSlots();
                BulletPressBlockEntity.this.setChanged();
            }
        }
    };

    private int tipIdx = 0;
    private int casingIdx = 0;
    private int propellantIdx = 0;
    @Nullable
    private BulletRegistry.Tip lastSlotTip = null;
    @Nullable
    private BulletRegistry.Casing lastSlotCasing = null;
    @Nullable
    private BulletRegistry.Propellant lastSlotPropellant = null;
    private boolean loading = false;

    public final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> tipIdx;
                case 1 -> casingIdx;
                case 2 -> propellantIdx;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            switch (index) {
                case 0 -> tipIdx = Math.floorMod(value, BulletRegistry.Tip.values().length);
                case 1 -> casingIdx = Math.floorMod(value, BulletRegistry.Casing.values().length);
                case 2 -> propellantIdx = Math.floorMod(value, BulletRegistry.Propellant.values().length);
            }
        }

        @Override
        public int getCount() {
            return 3;
        }
    };

    public BulletPressBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BULLET_PRESS.get(), pos, state);
    }

    public SimpleContainer getInventory() {
        return inventory;
    }

    public int getTipIdx() { return getEffectiveTip().id; }
    public int getCasingIdx() { return getEffectiveCasing().id; }
    public int getPropellantIdx() { return getEffectivePropellant().id; }

    public BulletRegistry.Tip getEffectiveTip() {
        return BulletRegistry.Tip.byId(tipIdx);
    }

    public BulletRegistry.Casing getEffectiveCasing() {
        return BulletRegistry.Casing.byId(casingIdx);
    }

    public BulletRegistry.Propellant getEffectivePropellant() {
        return BulletRegistry.Propellant.byId(propellantIdx);
    }

    private void syncResolvedFromSlots() {
        BulletRegistry.Tip t = matchTip(inventory.getItem(SLOT_TIP));
        if (t != lastSlotTip) {
            lastSlotTip = t;
            if (t != null) tipIdx = t.id;
        }
        BulletRegistry.Casing c = matchCasing(inventory.getItem(SLOT_CASING));
        if (c != lastSlotCasing) {
            lastSlotCasing = c;
            if (c != null) casingIdx = c.id;
        }
        BulletRegistry.Propellant p = matchPropellant(inventory.getItem(SLOT_PROPELLANT));
        if (p != lastSlotPropellant) {
            lastSlotPropellant = p;
            if (p != null) propellantIdx = p.id;
        }
    }

    public void cycleTip(int delta) {
        tipIdx = Math.floorMod(tipIdx + delta, BulletRegistry.Tip.values().length);
        setChanged();
    }

    public void cycleCasing(int delta) {
        casingIdx = Math.floorMod(casingIdx + delta, BulletRegistry.Casing.values().length);
        setChanged();
    }

    public void cyclePropellant(int delta) {
        propellantIdx = Math.floorMod(propellantIdx + delta, BulletRegistry.Propellant.values().length);
        setChanged();
    }

    @Nullable
    public static BulletRegistry.Tip matchTip(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.is(Items.IRON_INGOT)) return BulletRegistry.Tip.IRON;
        if (stack.is(Items.GOLD_INGOT)) return BulletRegistry.Tip.GOLD;
        if (stack.is(Items.DIAMOND)) return BulletRegistry.Tip.DIAMOND;
        if (stack.is(Items.EMERALD)) return BulletRegistry.Tip.EMERALD;
        if (stack.is(ItemTags.PLANKS)) return BulletRegistry.Tip.WOOD;
        if (stack.is(Items.FLINT)) return BulletRegistry.Tip.FLINT;
        if (stack.is(Items.BONE)) return BulletRegistry.Tip.BONE;
        if (stack.is(Items.QUARTZ)) return BulletRegistry.Tip.QUARTZ;
        if (stack.is(ModItems.TUTRIDIUM_GEM.get())) return BulletRegistry.Tip.TUTRIDIUM;
        if (stack.is(ModItems.TITANIUM_INGOT.get())) return BulletRegistry.Tip.TITANIUM;
        if (stack.is(ModItems.GOLD_TITANIUM_INGOT.get())) return BulletRegistry.Tip.GOLD_TITANIUM;
        if (stack.is(ModItems.VIBRANIUM_INGOT.get())) return BulletRegistry.Tip.VIBRANIUM;
        if (stack.is(ModItems.ETERNIUM_SHARD.get())) return BulletRegistry.Tip.ETERNIUM;
        if (stack.is(ModItems.RAW_DWARF_STAR.get())) return BulletRegistry.Tip.DWARF_STAR;
        if (stack.is(ModItems.RAW_TUTRITE.get())) return BulletRegistry.Tip.TUTRITE;
        return null;
    }

    @Nullable
    public static BulletRegistry.Casing matchCasing(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.is(Items.IRON_INGOT)) return BulletRegistry.Casing.IRON;
        if (stack.is(Items.GOLD_INGOT)) return BulletRegistry.Casing.GOLD;
        if (stack.is(ItemTags.PLANKS)) return BulletRegistry.Casing.WOOD;
        if (stack.is(ModItems.TITANIUM_INGOT.get())) return BulletRegistry.Casing.TITANIUM;
        if (stack.is(ModItems.GOLD_TITANIUM_INGOT.get())) return BulletRegistry.Casing.GOLD_TITANIUM;
        if (stack.is(ModItems.VIBRANIUM_INGOT.get())) return BulletRegistry.Casing.VIBRANIUM;
        if (stack.is(ModItems.DWARF_STAR_ALLOY.get())) return BulletRegistry.Casing.DWARF_STAR;
        return null;
    }

    @Nullable
    public static BulletRegistry.Propellant matchPropellant(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.is(Items.GUNPOWDER)) return BulletRegistry.Propellant.GUNPOWDER;
        if (stack.is(Items.GLOWSTONE_DUST)) return BulletRegistry.Propellant.GLOWSTONE;
        if (stack.is(Items.REDSTONE)) return BulletRegistry.Propellant.REDSTONE;
        if (stack.is(Items.BLAZE_POWDER)) return BulletRegistry.Propellant.BLAZE_POWDER;
        if (stack.is(ModItems.RADIANT_OLIVINE_DUST.get())) return BulletRegistry.Propellant.RADIANT_OLIVINE;
        if (stack.is(ModBlocks.NEXUS_SOIL.get().asItem())) return BulletRegistry.Propellant.NEXUS_SOIL;
        if (stack.is(ModItems.RAW_DWARF_STAR.get())) return BulletRegistry.Propellant.DWARF_STAR;
        return null;
    }

    public static boolean isValidTip(ItemStack stack) {
        return matchTip(stack) != null;
    }

    public static boolean isValidCasing(ItemStack stack) {
        return matchCasing(stack) != null;
    }

    public static boolean isValidPropellant(ItemStack stack) {
        return matchPropellant(stack) != null;
    }

    public boolean canPress(Player player) {
        boolean creative = player != null && player.getAbilities().instabuild;
        BulletRegistry.Tip tip;
        BulletRegistry.Casing casing;
        BulletRegistry.Propellant propellant;
        if (creative) {
            tip = getEffectiveTip();
            casing = getEffectiveCasing();
            propellant = getEffectivePropellant();
        } else {
            tip = matchTip(inventory.getItem(SLOT_TIP));
            casing = matchCasing(inventory.getItem(SLOT_CASING));
            propellant = matchPropellant(inventory.getItem(SLOT_PROPELLANT));
            if (tip == null || casing == null || propellant == null) {
                return false;
            }
        }
        if (propellant.power > casing.tolerance) {
            return false;
        }
        ItemStack produced = BulletRegistry.createStack(tip, casing, propellant, PRESS_OUTPUT_COUNT);
        ItemStack out = inventory.getItem(SLOT_OUTPUT);
        if (!out.isEmpty()) {
            return ItemStack.isSameItemSameComponents(out, produced)
                    && out.getCount() + produced.getCount() <= out.getMaxStackSize();
        }
        return true;
    }

    public boolean pressBullets(Player player) {
        boolean creative = player.getAbilities().instabuild;
        ItemStack tipStack = inventory.getItem(SLOT_TIP);
        ItemStack casingStack = inventory.getItem(SLOT_CASING);
        ItemStack propStack = inventory.getItem(SLOT_PROPELLANT);

        BulletRegistry.Tip tip;
        BulletRegistry.Casing casing;
        BulletRegistry.Propellant propellant;
        if (creative) {
            tip = getEffectiveTip();
            casing = getEffectiveCasing();
            propellant = getEffectivePropellant();
        } else {
            tip = matchTip(tipStack);
            casing = matchCasing(casingStack);
            propellant = matchPropellant(propStack);
            if (tip == null || casing == null || propellant == null) {
                return false;
            }
        }

        if (propellant.power > casing.tolerance) {
            return false;
        }

        ItemStack produced = BulletRegistry.createStack(tip, casing, propellant, PRESS_OUTPUT_COUNT);
        ItemStack out = inventory.getItem(SLOT_OUTPUT);
        if (!out.isEmpty()) {
            if (!ItemStack.isSameItemSameComponents(out, produced)) {
                return false;
            }
            if (out.getCount() + produced.getCount() > out.getMaxStackSize()) {
                return false;
            }
        }

        if (!creative) {
            tipStack.shrink(1);
            casingStack.shrink(1);
            propStack.shrink(1);
        }
        if (out.isEmpty()) {
            inventory.setItem(SLOT_OUTPUT, produced);
        } else {
            out.grow(produced.getCount());
        }
        inventory.setChanged();
        setChanged();
        if (level != null) {
            level.playSound(null, worldPosition, ModSounds.BLOCK_BULLETPRESS_PRESS.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        NonNullList<ItemStack> items = NonNullList.withSize(TOTAL_SLOTS, ItemStack.EMPTY);
        for (int i = 0; i < TOTAL_SLOTS; i++) items.set(i, inventory.getItem(i));
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putInt("TipIdx", tipIdx);
        tag.putInt("CasingIdx", casingIdx);
        tag.putInt("PropellantIdx", propellantIdx);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        loading = true;
        try {
            NonNullList<ItemStack> items = NonNullList.withSize(TOTAL_SLOTS, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(tag, items, registries);
            for (int i = 0; i < TOTAL_SLOTS; i++) inventory.setItem(i, items.get(i));
            tipIdx = Math.floorMod(tag.getInt("TipIdx"), BulletRegistry.Tip.values().length);
            casingIdx = Math.floorMod(tag.getInt("CasingIdx"), BulletRegistry.Casing.values().length);
            propellantIdx = Math.floorMod(tag.getInt("PropellantIdx"), BulletRegistry.Propellant.values().length);
            lastSlotTip = matchTip(inventory.getItem(SLOT_TIP));
            lastSlotCasing = matchCasing(inventory.getItem(SLOT_CASING));
            lastSlotPropellant = matchPropellant(inventory.getItem(SLOT_PROPELLANT));
        } finally {
            loading = false;
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.fiskheroes.bullet_press");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInv, Player player) {
        return new BulletPressMenu(containerId, playerInv, this, dataAccess);
    }
}
