package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import java.util.Comparator;
import java.util.List;

/**
 * Flash Ring: right-click to store your currently worn superhero suit inside the ring,
 * or deploy/swap the stored suit directly onto your armor slots!
 */
public class ItemFlashRing extends Item {
    public ItemFlashRing(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static List<Hero> getEligibleHeroes() {
        return HeroRegistry.INSTANCE.getAllHeroes().stream()
                .filter(h -> !h.isHidden() && h.hasEquipmentId("flash_ring"))
                .sorted(Comparator.comparing(Hero::getTier).thenComparing(Hero::getLocalizedName))
                .toList();
    }

    public static ItemStack createForHero(HeroIteration iter) {
        ItemStack stack = new ItemStack(ModItems.FLASH_RING.get());
        if (iter != null) {
            stack.set(ModDataComponents.STORED_HERO.get(), iter.getName());
        }
        return stack;
    }

    public static HeroIteration getStoredHero(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        String stored = stack.get(ModDataComponents.STORED_HERO.get());
        return (stored != null && !stored.isEmpty()) ? HeroIteration.lookup(stored) : null;
    }

    protected static final String TAG_CONTAINED_ARMOR = "ContainedArmor";
    protected static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    protected static void saveArmorToTag(ItemStack container, ItemStack[] stacks, Level level) {
        ListTag list = new ListTag();
        for (int i = 0; i < 4; i++) {
            ItemStack piece = stacks[i];
            if (piece != null && !piece.isEmpty()) {
                CompoundTag entry = new CompoundTag();
                entry.putByte("Slot", (byte) i);
                entry.put("Item", piece.saveOptional(level.registryAccess()));
                list.add(entry);
            }
        }
        CompoundTag cd = container.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        cd.put(TAG_CONTAINED_ARMOR, list);
        container.set(DataComponents.CUSTOM_DATA, CustomData.of(cd));
    }

    protected static void clearContainedArmor(ItemStack container) {
        CustomData existing = container.get(DataComponents.CUSTOM_DATA);
        if (existing == null || existing.isEmpty()) return;
        CompoundTag cd = existing.copyTag();
        if (cd.contains(TAG_CONTAINED_ARMOR)) {
            cd.remove(TAG_CONTAINED_ARMOR);
            if (cd.isEmpty()) {
                container.remove(DataComponents.CUSTOM_DATA);
            } else {
                container.set(DataComponents.CUSTOM_DATA, CustomData.of(cd));
            }
        }
    }

    protected static ItemStack[] loadArmorFromTag(ItemStack container, Level level) {
        CustomData existing = container.get(DataComponents.CUSTOM_DATA);
        if (existing == null || existing.isEmpty()) return null;
        CompoundTag cd = existing.copyTag();
        if (!cd.contains(TAG_CONTAINED_ARMOR, Tag.TAG_LIST)) return null;
        ListTag list = cd.getList(TAG_CONTAINED_ARMOR, Tag.TAG_COMPOUND);
        if (list.isEmpty()) return null;
        ItemStack[] out = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
        boolean any = false;
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            int slot = entry.getByte("Slot") & 0xFF;
            if (slot >= 0 && slot < 4 && entry.contains("Item", Tag.TAG_COMPOUND)) {
                ItemStack parsed = ItemStack.parseOptional(level.registryAccess(), entry.getCompound("Item"));
                if (!parsed.isEmpty()) {
                    out[slot] = parsed;
                    any = true;
                }
            }
        }
        return any ? out : null;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack ring = player.getItemInHand(hand);
        if (!level.isClientSide) {
            HeroIteration storedIter = getStoredHero(ring);
            HeroIteration worn = HeroTracker.iter(player);

            if (storedIter == null) {
                if (worn != null && worn.hero.hasEquipmentId("flash_ring")) {
                    ItemStack[] wornStacks = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
                    for (int i = 0; i < 4; i++) {
                        ItemStack armor = player.getItemBySlot(ARMOR_SLOTS[i]);
                        if (armor.getItem() instanceof ItemHeroArmor) {
                            wornStacks[i] = armor.copy();
                            player.setItemSlot(ARMOR_SLOTS[i], ItemStack.EMPTY);
                        }
                    }
                    ring.set(ModDataComponents.STORED_HERO.get(), worn.getName());
                    saveArmorToTag(ring, wornStacks, level);
                    level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.7F, 1.4F);
                    player.displayClientMessage(Component.literal("Stored suit: " + worn.getDisplayName()).withStyle(ChatFormatting.YELLOW), true);
                    return InteractionResultHolder.sidedSuccess(ring, false);
                }
            } else {
                // Read exact stored stacks BEFORE overwriting ring data during swap
                ItemStack[] storedStacks = loadArmorFromTag(ring, level);
                boolean hasContained = storedStacks != null;

                if (worn != null && worn.hero.hasEquipmentId("flash_ring")) {
                    // Save ALL worn non-empty armor pieces (including non-hero armor or Elytra) before swapping
                    ItemStack[] wornStacks = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
                    for (int i = 0; i < 4; i++) {
                        ItemStack armor = player.getItemBySlot(ARMOR_SLOTS[i]);
                        if (!armor.isEmpty()) {
                            wornStacks[i] = armor.copy();
                        }
                    }
                    ring.set(ModDataComponents.STORED_HERO.get(), worn.getName());
                    saveArmorToTag(ring, wornStacks, level);
                } else {
                    // Move ANY currently worn non-empty armor/Elytra into inventory (or drop if full) before overwriting slots
                    for (int i = 0; i < 4; i++) {
                        ItemStack old = player.getItemBySlot(ARMOR_SLOTS[i]);
                        if (!old.isEmpty()) {
                            if (!player.getInventory().add(old.copy())) {
                                player.drop(old.copy(), false);
                            }
                            player.setItemSlot(ARMOR_SLOTS[i], ItemStack.EMPTY);
                        }
                    }
                    ring.remove(ModDataComponents.STORED_HERO.get());
                    clearContainedArmor(ring);
                }
                for (int i = 0; i < 4; i++) {
                    ItemStack piece = hasContained ? storedStacks[i] : storedIter.createArmor(i);
                    player.setItemSlot(ARMOR_SLOTS[i], piece);
                }
                level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.PLAYERS, 1.0F, 1.2F);
                player.displayClientMessage(Component.literal("Equipped suit: " + storedIter.getDisplayName()).withStyle(ChatFormatting.GREEN), true);
                return InteractionResultHolder.sidedSuccess(ring, false);
            }
        }
        return InteractionResultHolder.pass(ring);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String stored = stack.get(ModDataComponents.STORED_HERO.get());
        if (stored != null && !stored.isEmpty()) {
            HeroIteration iter = HeroIteration.lookup(stored);
            tooltip.add(Component.literal("Stored: " + (iter != null ? iter.getDisplayName() : stored)).withStyle(ChatFormatting.GOLD));
        } else {
            tooltip.add(Component.literal("Right-click while wearing a full suit to store it").withStyle(ChatFormatting.GRAY));
        }
    }
}
