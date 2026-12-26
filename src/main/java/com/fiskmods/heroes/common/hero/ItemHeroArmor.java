package com.fiskmods.heroes.common.hero;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.blockentity.SuitAugmentorBlockEntity;
import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.item.ModArmorMaterials;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.item.weapon.ItemFiskTagWeapon;
import com.fiskmods.heroes.pack.accessor.PackLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;

public class ItemHeroArmor extends ArmorItem {
    public static final String TAG_EQUIPMENT = "Equipment";
    private static volatile boolean shiftMethodResolved = false;
    private static volatile Method shiftDownMethod = null;
    public final int armorSlotIndex; // 0=helmet, 1=chestplate, 2=leggings, 3=boots

    private static boolean hasShiftDownSafe() {
        if (!FMLEnvironment.dist.isClient()) {
            return false;
        }
        if (!shiftMethodResolved) {
            try {
                Class<?> screenClass = Class.forName("net.minecraft.client.gui.screens.Screen");
                shiftDownMethod = screenClass.getMethod("hasShiftDown");
            } catch (Throwable ignored) {
                shiftDownMethod = null;
            }
            shiftMethodResolved = true;
        }
        Method m = shiftDownMethod;
        if (m == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(m.invoke(null));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static HolderLookup.Provider resolveProvider(HolderLookup.Provider explicit) {
        if (explicit != null) {
            return explicit;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            return server.registryAccess();
        }
        return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    public ItemHeroArmor(Type type, int armorSlotIndex) {
        super(ModArmorMaterials.SUPERHERO, type, new Properties().durability(1024));
        this.armorSlotIndex = armorSlotIndex;
    }

    public static ItemStack create(ItemHeroArmor item, HeroIteration iter) {
        if (item == null || iter == null || !iter.hero.hasPieceOfSet(item.armorSlotIndex)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(item);
        stack.set(ModDataComponents.HERO_SUIT.get(), new ModDataComponents.HeroSuitComponent(iter.getName(), 0, false, 0));

        // Pre-populate authentic 1.7.10 Equipment NBT on the core suit piece for included primary weapons
        if (item.armorSlotIndex == iter.hero.getCorePieceOfSet()) {
            List<Hero.WeaponEntry> entries = iter.hero.getWeaponEntries();
            if (!entries.isEmpty()) {
                ItemStack[] initial = new ItemStack[entries.size()];
                for (int i = 0; i < entries.size(); i++) {
                    Hero.WeaponEntry entry = entries.get(i);
                    initial[i] = entry.included() ? entry.resolveTemplate() : ItemStack.EMPTY;
                }
                setWeapons(stack, initial);
            }
        }
        return stack;
    }

    public static ItemStack create(ItemHeroArmor item, Hero hero) {
        return hero != null ? create(item, hero.getDefault()) : ItemStack.EMPTY;
    }

    public static HeroIteration get(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        ModDataComponents.HeroSuitComponent comp = stack.get(ModDataComponents.HERO_SUIT.get());
        if (comp == null || comp.heroType() == null || comp.heroType().isEmpty()) {
            return null;
        }
        return HeroIteration.lookup(comp.heroType());
    }

    /**
     * Reads the suit's slotted primary equipment from {@code DataComponents.CUSTOM_DATA} `"Equipment"` ListTag,
     * falling back to the hero's {@code included == true} default weapon entries if unset.
     */
    public static ItemStack[] getWeapons(ItemStack coreStack) {
        return getWeapons(coreStack, null);
    }

    public static ItemStack[] getWeapons(ItemStack coreStack, HolderLookup.Provider registries) {
        HeroIteration iter;
        if (coreStack == null || coreStack.isEmpty() || (iter = get(coreStack)) == null) {
            return null;
        }
        List<Hero.WeaponEntry> entries = iter.hero.getWeaponEntries();
        if (entries.isEmpty()) {
            return null;
        }
        ItemStack[] weapons = new ItemStack[entries.size()];
        for (int i = 0; i < weapons.length; i++) {
            weapons[i] = ItemStack.EMPTY;
        }

        HolderLookup.Provider provider = resolveProvider(registries);
        CustomData cd = coreStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag root = cd.copyTag();
        if (root.contains(TAG_EQUIPMENT, Tag.TAG_LIST)) {
            ListTag list = root.getList(TAG_EQUIPMENT, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entryTag = list.getCompound(i);
                int idx = entryTag.getByte("Index") & 0xFF;
                if (idx >= 0 && idx < weapons.length) {
                    ItemStack reconstructed = ItemStack.EMPTY;
                    if (entryTag.contains("FullItem", Tag.TAG_COMPOUND)) {
                        try {
                            reconstructed = ItemStack.parseOptional(provider, entryTag.getCompound("FullItem"));
                            if (!reconstructed.isEmpty() && entryTag.contains("Item", Tag.TAG_COMPOUND)) {
                                syncMutatedDamage(reconstructed, entryTag.getCompound("Item"));
                            }
                        } catch (Throwable ignored) {
                            reconstructed = ItemStack.EMPTY;
                        }
                    }
                    if (reconstructed.isEmpty() && entryTag.contains("Item", Tag.TAG_COMPOUND)) {
                        reconstructed = deserializeWeaponTag(entryTag.getCompound("Item"), provider);
                    }
                    if (!reconstructed.isEmpty()) {
                        weapons[idx] = reconstructed;
                    }
                }
            }
            return weapons;
        }

        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).included()) {
                weapons[i] = entries.get(i).resolveTemplate();
            }
        }
        return weapons;
    }

    /**
     * Writes slotted primary equipment into {@code DataComponents.CUSTOM_DATA} `"Equipment"` ListTag
     * in exact 1.7.10 FiskHeroes format so HeroPack JS ({@code infinity_gauntlet.js}, {@code sind}, etc.)
     * can inspect {@code Index}, {@code Item.id}, {@code Item.Count}, and {@code Item.tag.HeroType/WeaponType},
     * while preserving full 1.21.1 {@code DataComponents} in {@code FullItem}.
     */
    public static ItemStack setWeapons(ItemStack coreStack, ItemStack[] weapons) {
        return setWeapons(coreStack, weapons, null);
    }

    public static ItemStack setWeapons(ItemStack coreStack, ItemStack[] weapons, HolderLookup.Provider registries) {
        if (coreStack == null || coreStack.isEmpty()) return coreStack;
        HolderLookup.Provider provider = resolveProvider(registries);
        CompoundTag root = coreStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        ListTag list = new ListTag();
        if (weapons != null) {
            for (int i = 0; i < weapons.length; i++) {
                ItemStack w = weapons[i];
                if (w == null || w.isEmpty()) continue;
                CompoundTag entryTag = new CompoundTag();
                entryTag.putByte("Index", (byte) i);
                entryTag.put("Item", serializeWeaponTag(w));
                try {
                    Tag full = w.saveOptional(provider);
                    if (full instanceof CompoundTag fullCompound && !fullCompound.isEmpty()) {
                        entryTag.put("FullItem", fullCompound);
                    }
                } catch (Throwable ignored) {
                    // Fallback to legacy Item + mirrored subTag components below
                }
                list.add(entryTag);
            }
        }
        root.put(TAG_EQUIPMENT, list);
        HeroIteration iter = get(coreStack);
        if (iter != null && !root.contains("HeroType")) {
            root.putString("HeroType", iter.getName());
        }
        coreStack.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
        return coreStack;
    }

    private static CompoundTag serializeWeaponTag(ItemStack stack) {
        CompoundTag itemTag = new CompoundTag();
        String jsName;
        if (stack.getItem() instanceof ItemFiskTagWeapon) {
            jsName = "fisktag:weapon";
        } else {
            jsName = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        }
        itemTag.putShort("id", (short) PackLoader.INSTANCE.getNumericalItemId(jsName));
        itemTag.putString("ItemName", jsName);
        itemTag.putByte("Count", (byte) Math.max(1, stack.getCount()));
        if (stack.isDamageableItem() && stack.getDamageValue() > 0) {
            itemTag.putShort("Damage", (short) stack.getDamageValue());
        }

        CompoundTag subTag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (stack.getItem() instanceof ItemHeroArmor) {
            HeroIteration iter = get(stack);
            if (iter != null) {
                subTag.putString("HeroType", iter.getName());
            }
        }
        if (stack.getItem() instanceof ItemFiskTagWeapon) {
            String wt = ItemFiskTagWeapon.getWeaponType(stack);
            if (!wt.isEmpty()) {
                subTag.putString(ItemFiskTagWeapon.TAG_WEAPON_TYPE, wt);
            }
        }
        if (Boolean.TRUE.equals(stack.get(ModDataComponents.DUAL_WIELD.get()))) {
            subTag.putByte("Dual", (byte) 1);
        }
        if (Boolean.TRUE.equals(stack.get(ModDataComponents.ELECTROMAGNETIC.get()))) {
            subTag.putByte("Electromagnetic", (byte) 1);
        }
        String storedHero = stack.get(ModDataComponents.STORED_HERO.get());
        if (storedHero != null && !storedHero.isEmpty()) {
            subTag.putString("Suit", storedHero);
        }
        Integer arrowMode = stack.get(ModDataComponents.ARROW_MODE.get());
        if (arrowMode != null) {
            subTag.putInt("ArrowMode", arrowMode);
        }
        Integer energyCharge = stack.get(ModDataComponents.ENERGY_CHARGE.get());
        if (energyCharge != null) {
            subTag.putInt("EnergyCharge", energyCharge);
        }
        Integer variant = stack.get(ModDataComponents.VARIANT.get());
        if (variant != null) {
            subTag.putInt("Variant", variant);
        }
        if (stack.has(DataComponents.CUSTOM_NAME)) {
            CompoundTag disp = subTag.contains("display", Tag.TAG_COMPOUND) ? subTag.getCompound("display").copy() : new CompoundTag();
            disp.putString("Name", stack.getHoverName().getString());
            subTag.put("display", disp);
        }
        if (stack.has(DataComponents.LORE)) {
            ItemLore lore = stack.get(DataComponents.LORE);
            if (lore != null && !lore.lines().isEmpty()) {
                ListTag loreList = new ListTag();
                for (Component line : lore.lines()) {
                    loreList.add(net.minecraft.nbt.StringTag.valueOf(line.getString()));
                }
                CompoundTag disp = subTag.contains("display", Tag.TAG_COMPOUND) ? subTag.getCompound("display").copy() : new CompoundTag();
                disp.put("Lore", loreList);
                subTag.put("display", disp);
            }
        }
        if (stack.has(DataComponents.CONTAINER)) {
            ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
            if (contents != null) {
                try {
                    HolderLookup.Provider p = resolveProvider(null);
                    ListTag containerList = new ListTag();
                    for (int i = 0; i < contents.getSlots(); i++) {
                        ItemStack slotStack = contents.getStackInSlot(i);
                        if (!slotStack.isEmpty()) {
                            CompoundTag slotTag = new CompoundTag();
                            slotTag.putByte("Slot", (byte) i);
                            slotTag.put("Item", slotStack.saveOptional(p));
                            containerList.add(slotTag);
                        }
                    }
                    if (!containerList.isEmpty()) {
                        subTag.put("Container", containerList);
                    }
                } catch (Throwable ignored) {}
            }
        }
        if (!subTag.isEmpty()) {
            itemTag.put("tag", subTag);
        }
        return itemTag;
    }

    private static void syncMutatedDamage(ItemStack stack, CompoundTag itemTag) {
        if (stack == null || stack.isEmpty() || itemTag == null || !stack.isDamageableItem()) return;
        if (!itemTag.contains("Damage", Tag.TAG_ANY_NUMERIC)) return;
        int dmg = Math.max(0, Math.min(stack.getMaxDamage(), itemTag.getShort("Damage") & 0xFFFF));
        if (stack.getDamageValue() != dmg) {
            stack.setDamageValue(dmg);
        }
    }

    private static ItemStack deserializeWeaponTag(CompoundTag itemTag, HolderLookup.Provider provider) {
        if (itemTag.contains("FullItem", Tag.TAG_COMPOUND)) {
            try {
                ItemStack full = ItemStack.parseOptional(provider, itemTag.getCompound("FullItem"));
                if (!full.isEmpty()) {
                    syncMutatedDamage(full, itemTag);
                    return full;
                }
            } catch (Throwable ignored) {}
        }

        String itemName = itemTag.getString("ItemName");
        int count = Math.max(1, itemTag.getByte("Count") & 0xFF);
        int damage = itemTag.contains("Damage", Tag.TAG_ANY_NUMERIC) ? (itemTag.getShort("Damage") & 0xFFFF) : 0;
        CompoundTag subTag = itemTag.contains("tag", Tag.TAG_COMPOUND) ? itemTag.getCompound("tag").copy() : new CompoundTag();

        if ("fisktag:weapon".equalsIgnoreCase(itemName) || subTag.contains(ItemFiskTagWeapon.TAG_WEAPON_TYPE, Tag.TAG_STRING)) {
            String wt = subTag.getString(ItemFiskTagWeapon.TAG_WEAPON_TYPE);
            ItemStack st = ItemFiskTagWeapon.create(wt);
            if (!st.isEmpty()) {
                st.set(DataComponents.CUSTOM_DATA, CustomData.of(subTag));
                st.setCount(count);
                applyRestoredMeta(st, subTag, damage, provider);
            }
            return st;
        }

        if (subTag.contains("HeroType", Tag.TAG_STRING)) {
            HeroIteration iter = HeroIteration.lookup(subTag.getString("HeroType"));
            if (iter != null) {
                int slot = itemName.contains("helmet") ? 0 : itemName.contains("leggings") ? 2 : itemName.contains("boots") ? 3 : 1;
                ItemStack suitPiece = iter.createArmor(slot);
                if (!suitPiece.isEmpty()) {
                    suitPiece.set(DataComponents.CUSTOM_DATA, CustomData.of(subTag));
                    suitPiece.setCount(count);
                    applyRestoredMeta(suitPiece, subTag, damage, provider);
                    return suitPiece;
                }
            }
        }

        if (!itemName.isEmpty()) {
            ResourceLocation rl = ResourceLocation.tryParse(itemName);
            if (rl != null) {
                Item item = BuiltInRegistries.ITEM.getOptional(rl).orElse(Items.AIR);
                if (item != null && item != Items.AIR) {
                    ItemStack st = new ItemStack(item, count);
                    if (!subTag.isEmpty()) {
                        st.set(DataComponents.CUSTOM_DATA, CustomData.of(subTag));
                    }
                    applyRestoredMeta(st, subTag, damage, provider);
                    return st;
                }
            }
        } else {
            if (subTag.contains("Suit", Tag.TAG_STRING)) {
                ItemStack st = new ItemStack(ModItems.MINI_SUIT.get(), count);
                st.set(DataComponents.CUSTOM_DATA, CustomData.of(subTag));
                applyRestoredMeta(st, subTag, damage, provider);
                return st;
            }
            if (itemTag.contains("id", Tag.TAG_ANY_NUMERIC)) {
                short numId = itemTag.getShort("id");
                Item item = Items.AIR;
                String resolvedName = PackLoader.getItemIdFromNumerical(numId);
                if (resolvedName != null && !resolvedName.isEmpty()) {
                    ResourceLocation rl = ResourceLocation.tryParse(resolvedName);
                    if (rl != null) {
                        item = BuiltInRegistries.ITEM.getOptional(rl).orElse(Items.AIR);
                    }
                }
                if ((item == null || item == Items.AIR) && numId > 0) {
                    try {
                        item = Item.byId(numId & 0xFFFF);
                    } catch (Throwable ignored) {
                        item = Items.AIR;
                    }
                }
                if (item != null && item != Items.AIR) {
                    ItemStack st = new ItemStack(item, count);
                    if (!subTag.isEmpty()) {
                        st.set(DataComponents.CUSTOM_DATA, CustomData.of(subTag));
                    }
                    applyRestoredMeta(st, subTag, damage, provider);
                    return st;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    private static void applyRestoredMeta(ItemStack st, CompoundTag subTag, int damage, HolderLookup.Provider provider) {
        if (subTag.getByte("Dual") != 0) {
            st.set(ModDataComponents.DUAL_WIELD.get(), true);
        }
        if (subTag.getByte("Electromagnetic") != 0) {
            st.set(ModDataComponents.ELECTROMAGNETIC.get(), true);
        }
        if (subTag.contains("Suit", Tag.TAG_STRING)) {
            String suit = subTag.getString("Suit");
            if (!suit.isEmpty()) st.set(ModDataComponents.STORED_HERO.get(), suit);
        }
        if (subTag.contains("ArrowMode", Tag.TAG_ANY_NUMERIC)) {
            st.set(ModDataComponents.ARROW_MODE.get(), subTag.getInt("ArrowMode"));
        }
        if (subTag.contains("EnergyCharge", Tag.TAG_ANY_NUMERIC)) {
            st.set(ModDataComponents.ENERGY_CHARGE.get(), subTag.getInt("EnergyCharge"));
        }
        if (subTag.contains("Variant", Tag.TAG_ANY_NUMERIC)) {
            st.set(ModDataComponents.VARIANT.get(), subTag.getInt("Variant"));
        }
        if (damage > 0 && st.isDamageableItem()) {
            st.setDamageValue(damage);
        }
        if (subTag.contains("display", Tag.TAG_COMPOUND)) {
            CompoundTag disp = subTag.getCompound("display");
            if (disp.contains("Name", Tag.TAG_STRING)) {
                String nm = disp.getString("Name");
                if (!nm.isEmpty()) st.set(DataComponents.CUSTOM_NAME, Component.literal(nm));
            }
            if (disp.contains("Lore", Tag.TAG_LIST)) {
                ListTag loreList = disp.getList("Lore", Tag.TAG_STRING);
                List<Component> lines = new java.util.ArrayList<>(loreList.size());
                for (int i = 0; i < loreList.size(); i++) {
                    lines.add(Component.literal(loreList.getString(i)));
                }
                if (!lines.isEmpty()) {
                    st.set(DataComponents.LORE, new ItemLore(lines));
                }
            }
        }
        if (subTag.contains("Container", Tag.TAG_LIST)) {
            try {
                ListTag containerList = subTag.getList("Container", Tag.TAG_COMPOUND);
                int maxSlot = 0;
                for (int i = 0; i < containerList.size(); i++) {
                    maxSlot = Math.max(maxSlot, (containerList.getCompound(i).getByte("Slot") & 0xFF) + 1);
                }
                if (maxSlot > 0) {
                    net.minecraft.core.NonNullList<ItemStack> items = net.minecraft.core.NonNullList.withSize(maxSlot, ItemStack.EMPTY);
                    for (int i = 0; i < containerList.size(); i++) {
                        CompoundTag slotTag = containerList.getCompound(i);
                        int slot = slotTag.getByte("Slot") & 0xFF;
                        if (slot < maxSlot && slotTag.contains("Item", Tag.TAG_COMPOUND)) {
                            items.set(slot, ItemStack.parseOptional(provider, slotTag.getCompound("Item")));
                        }
                    }
                    st.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
                }
            } catch (Throwable ignored) {}
        }
    }

    public String getArmorPieceKey(ItemStack stack) {
        HeroIteration iter = get(stack);
        if (iter != null) {
            String override = iter.getArmorOverride(armorSlotIndex);
            if (override != null && !override.isEmpty()) return override;
            String def = iter.hero.getArmorType(armorSlotIndex);
            if (def != null && !def.isEmpty()) return def;
        }
        return switch (armorSlotIndex) {
            case 0 -> "item.superhero_armor.piece.helmet";
            case 1 -> "item.superhero_armor.piece.chestplate";
            case 2 -> "item.superhero_armor.piece.leggings";
            default -> "item.superhero_armor.piece.boots";
        };
    }

    @Override
    public Component getName(ItemStack stack) {
        HeroIteration iter = get(stack);
        if (iter == null) {
            return super.getName(stack);
        }
        Component heroNameComp = Component.translatable(iter.hero.getLocalizedName());
        String rawHeroName = heroNameComp.getString();
        int slash = rawHeroName.indexOf('/');
        if (slash != -1) {
            rawHeroName = rawHeroName.substring(0, slash);
        }
        Component pieceComp = Component.translatable(getArmorPieceKey(stack));
        String key = "item.superhero_armor.name";
        String version = iter.hero.getVersion();
        if (version != null && !version.isEmpty()) {
            key += ".version";
        }
        if (rawHeroName.toLowerCase(Locale.ROOT).endsWith("s")) {
            key += ".alt";
        }
        if (version != null && !version.isEmpty()) {
            return Component.translatable(key, rawHeroName, pieceComp, Component.translatable(version));
        }
        return Component.translatable(key, rawHeroName, pieceComp);
    }

    @Override
    public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, ArmorMaterial.Layer layer, boolean innerModel) {
        HeroIteration iter = get(stack);
        if (iter != null) {
            return HeroTextureResolver.resolveArmorTexture(iter, slot);
        }
        return FiskHeroes.id("textures/heroes/the_flash_layer1.png");
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        HeroIteration iter = get(stack);
        if (iter == null) return;

        String fullHeroName = Component.translatable(iter.hero.getLocalizedName()).getString();
        int slash = fullHeroName.indexOf('/');
        if (slash != -1) {
            tooltip.add(Component.literal(fullHeroName.substring(slash + 1)).withStyle(ChatFormatting.WHITE));
        }
        if (iter.hasName() && iter.getIterNameKey() != null) {
            tooltip.add(Component.translatable(iter.getIterNameKey()).withStyle(ChatFormatting.DARK_AQUA));
        }
        tooltip.add(Component.translatable("tooltip.suit.tier", iter.hero.getTier().tier).withStyle(ChatFormatting.GRAY));

        ModDataComponents.HeroSuitComponent suitComp = stack.get(ModDataComponents.HERO_SUIT.get());
        int[] augLevels = SuitAugmentorBlockEntity.getAugmentTrackLevels(stack);
        boolean hasAugments = suitComp != null && suitComp.upgrades() > 0;
        if (!hasAugments) {
            for (int lvl : augLevels) {
                if (lvl > 0) {
                    hasAugments = true;
                    break;
                }
            }
        }
        if (hasAugments) {
            int count = suitComp != null ? suitComp.upgrades() : 0;
            tooltip.add(Component.literal("Upgrades: " + count + "/" + SuitAugmentorBlockEntity.MAX_UPGRADES)
                    .withStyle(ChatFormatting.GOLD));
            for (int t = 0; t < augLevels.length && t < SuitAugmentorBlockEntity.TRACK_COUNT; t++) {
                if (augLevels[t] > 0) {
                    tooltip.add(Component.literal("  " + SuitAugmentorBlockEntity.TRACK_NAMES[t]
                            + " Lv." + augLevels[t]
                            + " (" + SuitAugmentorBlockEntity.formatTrackBonus(t, augLevels[t]) + ")")
                            .withStyle(ChatFormatting.YELLOW));
                }
            }
        }

        boolean isCore = iter.hero.getCorePieceOfSet() == this.armorSlotIndex;
        if (isCore) {
            ItemStack[] weapons = getWeapons(stack, context.registries());
            if (weapons != null) {
                boolean anyStored = false;
                for (ItemStack w : weapons) {
                    if (w != null && !w.isEmpty()) {
                        anyStored = true;
                        break;
                    }
                }
                if (anyStored) {
                    tooltip.add(Component.translatable("tooltip.suit.equipment").withStyle(ChatFormatting.GRAY));
                    for (ItemStack w : weapons) {
                        if (w != null && !w.isEmpty()) {
                            tooltip.add(Component.literal(ChatFormatting.stripFormatting(w.getHoverName().getString()))
                                    .withStyle(ChatFormatting.DARK_GREEN));
                        }
                    }
                }
            }

            if (hasShiftDownSafe()) {
                tooltip.add(Component.translatable("tooltip.suit.fullSet").withStyle(ChatFormatting.GRAY));
                List<Power> powers = iter.hero.getPowers();
                if (!powers.isEmpty()) {
                    tooltip.add(Component.empty());
                    powers.stream().sorted().forEach(p ->
                            tooltip.add(Component.translatable(p.getUnlocalizedName()).withStyle(ChatFormatting.GREEN)));
                }
                double prot = iter.hero.getTier().getProtection() * 100.0;
                tooltip.add(Component.empty());
                tooltip.add(Component.literal(String.format(Locale.ROOT, "+%.1f%% Damage Reduction", prot)).withStyle(ChatFormatting.BLUE));
                for (AttributeProfile.Entry e : iter.hero.getAttributeProfile(null).getEntries()) {
                    if (e.value() != 0.0) {
                        double disp = (e.operator() == 1 || e.operator() == 2) ? e.value() * 100.0 : e.value();
                        String sign = disp >= 0 ? "+" : "";
                        String unit = (e.operator() == 1 || e.operator() == 2) ? "%" : "";
                        tooltip.add(Component.literal(String.format(Locale.ROOT, "%s%.1f%s ", sign, disp, unit))
                                .append(Component.translatable("attribute.name." + e.attribute().unlocalizedName))
                                .withStyle(disp >= 0 ? ChatFormatting.BLUE : ChatFormatting.RED));
                    }
                }
            } else {
                tooltip.add(Component.translatable("tooltip.suit.statInfo").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            }
        }
        if (flag.isAdvanced()) {
            tooltip.add(Component.literal(iter.getName()).withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
