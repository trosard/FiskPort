package com.fiskmods.heroes.common.blockentity;

import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.menu.SuitAugmentorMenu;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Locale;

public class SuitAugmentorBlockEntity extends BlockEntity implements MenuProvider {
    public static final int SLOT_ARMOR = 0;
    public static final int SLOT_UPGRADE = 1;
    public static final int MAX_UPGRADES = 5;
    public static final int TRACK_COUNT = 6;
    public static final String TAG_AUGMENT_SLOTS = "AugmentSlots";

    public static final String[] TRACK_NAMES = {
            "Attack Damage",
            "Armor / Protection",
            "Sprint Speed",
            "Jump Height",
            "Fall Resistance",
            "Arrow / Power Mastery"
    };
    public static final String[] TRACK_SHORT = {
            "ATK", "ARM", "SPD", "JMP", "FAL", "PWR"
    };
    public static final String[] TRACK_PER_LEVEL = {
            "+0.75", "+1.0", "+4%", "+8%", "+1.5", "+8%"
    };
    public static final int[] TRACK_COLORS = {
            0xFFE55353, 0xFF53A8E5, 0xFF53E59B, 0xFFE5D153, 0xFFB873E5, 0xFFE59138
    };

    private int selectedTrack = 0;

    private final SimpleContainer inventory = new SimpleContainer(2) {
        @Override
        public void setChanged() {
            super.setChanged();
            SuitAugmentorBlockEntity.this.setChanged();
        }
    };

    public final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> getCurrentUpgrades();
                case 1 -> MAX_UPGRADES;
                case 2 -> selectedTrack;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            if (index == 2) {
                selectedTrack = Math.max(0, Math.min(TRACK_COUNT - 1, value));
            }
        }

        @Override
        public int getCount() {
            return 3;
        }
    };

    public SuitAugmentorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SUIT_AUGMENTOR.get(), pos, state);
    }

    public SimpleContainer getInventory() {
        return inventory;
    }

    public int getSelectedTrack() {
        return selectedTrack;
    }

    public void setSelectedTrack(int track) {
        int clamped = Math.max(0, Math.min(TRACK_COUNT - 1, track));
        if (this.selectedTrack != clamped) {
            this.selectedTrack = clamped;
            setChanged();
        }
    }

    public int getCurrentUpgrades() {
        ItemStack armor = inventory.getItem(SLOT_ARMOR);
        if (armor.isEmpty() || !(armor.getItem() instanceof ItemHeroArmor)) {
            return 0;
        }
        ModDataComponents.HeroSuitComponent comp = armor.get(ModDataComponents.HERO_SUIT.get());
        return comp != null ? comp.upgrades() : 0;
    }

    public static int[] getAugmentTrackLevels(ItemStack stack) {
        int[] out = new int[TRACK_COUNT];
        if (stack == null || stack.isEmpty()) {
            return out;
        }
        CustomData cd = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = cd.copyTag();
        int[] saved = tag.getIntArray(TAG_AUGMENT_SLOTS);
        for (int i = 0; i < Math.min(TRACK_COUNT, saved.length); i++) {
            out[i] = Math.max(0, saved[i]);
        }
        return out;
    }

    public static int getAugmentTrackLevel(ItemStack stack, int track) {
        if (stack == null || stack.isEmpty() || track < 0 || track >= TRACK_COUNT) {
            return 0;
        }
        CustomData cd = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = cd.copyTag();
        int[] saved = tag.getIntArray(TAG_AUGMENT_SLOTS);
        return track < saved.length ? Math.max(0, saved[track]) : 0;
    }

    public static String formatTrackBonus(int track, int level) {
        return switch (track) {
            case 0 -> String.format(Locale.ROOT, "+%.2f dmg", level * 0.75F);
            case 1 -> String.format(Locale.ROOT, "+%.1f armor", level * 1.0F);
            case 2 -> String.format(Locale.ROOT, "+%d%% speed", level * 4);
            case 3 -> String.format(Locale.ROOT, "+%d%% jump", level * 8);
            case 4 -> String.format(Locale.ROOT, "+%.1f fall res", level * 1.5F);
            case 5 -> String.format(Locale.ROOT, "+%d%% power", level * 8);
            default -> "+0";
        };
    }

    public static void applyTrackAugment(ItemStack armor, int track) {
        int clampedTrack = Math.max(0, Math.min(TRACK_COUNT - 1, track));
        int[] slots = getAugmentTrackLevels(armor);
        slots[clampedTrack] = slots[clampedTrack] + 1;

        CustomData cd = armor.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = cd.copyTag();
        tag.putIntArray(TAG_AUGMENT_SLOTS, slots);
        armor.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));

        ModDataComponents.HeroSuitComponent comp = armor.get(ModDataComponents.HERO_SUIT.get());
        if (comp != null) {
            armor.set(ModDataComponents.HERO_SUIT.get(), comp.withUpgrades(comp.upgrades() + 1));
        }
    }

    public boolean augment(Player player) {
        return augmentTrack(player, this.selectedTrack);
    }

    public boolean augmentTrack(Player player, int track) {
        ItemStack armor = inventory.getItem(SLOT_ARMOR);
        ItemStack upgrade = inventory.getItem(SLOT_UPGRADE);
        if (armor.isEmpty() || !(armor.getItem() instanceof ItemHeroArmor)) {
            return false;
        }
        ModDataComponents.HeroSuitComponent comp = armor.get(ModDataComponents.HERO_SUIT.get());
        if (comp == null || comp.upgrades() >= MAX_UPGRADES) {
            return false;
        }
        if (upgrade.isEmpty() || !upgrade.is(ModItems.SUIT_UPGRADE.get())) {
            return false;
        }

        upgrade.shrink(1);
        applyTrackAugment(armor, track);
        inventory.setChanged();
        setChanged();
        if (level != null) {
            level.playSound(null, worldPosition, ModSounds.BLOCK_SUITAUGMENTOR_UNLOCK.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        NonNullList<ItemStack> items = NonNullList.withSize(2, ItemStack.EMPTY);
        for (int i = 0; i < 2; i++) items.set(i, inventory.getItem(i));
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putInt("SelectedTrack", selectedTrack);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        NonNullList<ItemStack> items = NonNullList.withSize(2, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        for (int i = 0; i < 2; i++) inventory.setItem(i, items.get(i));
        selectedTrack = Math.max(0, Math.min(TRACK_COUNT - 1, tag.getInt("SelectedTrack")));
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.fiskheroes.suit_augmentor");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInv, Player player) {
        return new SuitAugmentorMenu(containerId, playerInv, this, dataAccess);
    }
}
