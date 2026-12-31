package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.SHConstants;
import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.entity.EntityTrickArrow;
import com.fiskmods.heroes.common.hero.ArmorAttribute;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.item.ItemQuiver;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.item.TrickArrowType;
import com.fiskmods.heroes.common.network.ModNetworking;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * FiskHeroes Compound Bow: Shift+Right-Click cycles among 8 Trick Arrow modes
 * (Normal, Explosive, Fireball, Ender Pearl, Freeze, Smoke Bomb, Torch, Lightning),
 * and drawing/releasing fires a real EntityTrickArrow.
 */
public class ItemCompoundBow extends BowItem {
    public ItemCompoundBow(Properties properties) {
        super(properties);
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        return ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, SHConstants.DMG_COMPOUND_BOW, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .build();
    }

    public static EntityTrickArrow.Mode getSelectedMode(ItemStack stack) {
        Integer ord = stack.get(ModDataComponents.ARROW_MODE.get());
        return EntityTrickArrow.Mode.byOrdinal(ord != null ? ord : 0);
    }

    public static EntityTrickArrow.Mode cycleMode(ItemStack stack) {
        EntityTrickArrow.Mode current = getSelectedMode(stack);
        EntityTrickArrow.Mode next = EntityTrickArrow.Mode.byOrdinal(current.ordinal() + 1);
        stack.set(ModDataComponents.ARROW_MODE.get(), next.ordinal());
        return next;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                if (!player.getAbilities().instabuild && cycleQuiverSlot(player)) {
                    return InteractionResultHolder.sidedSuccess(stack, false);
                }
                EntityTrickArrow.Mode next = cycleMode(stack);
                player.displayClientMessage(Component.literal("Trick Arrow Mode: " + next.displayName)
                        .withStyle(ChatFormatting.GREEN), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        boolean hasAmmo = player.getAbilities().instabuild || hasArrowOrQuiver(player);
        if (!hasAmmo) {
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entityLiving, int timeLeft) {
        if (!(entityLiving instanceof Player player)) return;

        int rawUseDuration = this.getUseDuration(stack, entityLiving) - timeLeft;
        Hero hero = HeroTracker.get(player);
        double drawbackMult = hero != null
                ? hero.getAttributeProfile(player).compute(ArmorAttribute.BOW_DRAWBACK, 1.0, hero.getEffectiveTier(player))
                : 1.0;
        int effectiveUseDuration = Math.round(rawUseDuration * (float) Math.max(0.1, drawbackMult));
        float power = getPowerForTime(effectiveUseDuration);
        if (power < 0.1F) return;

        if (!level.isClientSide) {
            int powerLevel = getEnchantLevel(level, stack, Enchantments.POWER);
            int flameLevel = getEnchantLevel(level, stack, Enchantments.FLAME);
            int infinityLevel = getEnchantLevel(level, stack, Enchantments.INFINITY);
            boolean quiverInfinity = ItemQuiver.hasInfinityQuiver(level, player);
            boolean creative = player.getAbilities().instabuild;

            ItemStack preview = ItemQuiver.getSelectedArrowPreview(player);
            ItemStack rawInventory = findArrowStack(player);
            ItemStack candidateAmmo = !preview.isEmpty() ? preview : rawInventory;
            boolean isPlainVanillaArrow = !candidateAmmo.isEmpty() && candidateAmmo.is(Items.ARROW);
            boolean freeShot = creative || ((infinityLevel > 0 || quiverInfinity) && isPlainVanillaArrow);

            ItemStack ammoStack;
            if (freeShot) {
                if (!candidateAmmo.isEmpty()) {
                    ammoStack = candidateAmmo.copyWithCount(1);
                } else {
                    ammoStack = creative ? new ItemStack(ModItems.TRICK_ARROW.get()) : ItemStack.EMPTY;
                }
                if (ammoStack.isEmpty()) return;
            } else {
                ammoStack = ItemQuiver.findAndConsumeArrow(player);
                if (ammoStack.isEmpty()) {
                    if (rawInventory.isEmpty()) return;
                    ammoStack = rawInventory.copyWithCount(1);
                    rawInventory.shrink(1);
                }
            }

            EntityTrickArrow.Mode mode = getSelectedMode(stack);
            boolean usingSpecificTrickArrow = ammoStack.is(ModItems.TRICK_ARROW.get()) && ammoStack.has(ModDataComponents.VARIANT.get());
            boolean allowModeTrick = creative;
            TrickArrowType chosenType = usingSpecificTrickArrow
                    ? TrickArrowType.fromStack(ammoStack)
                    : (allowModeTrick ? mode.arrowType : TrickArrowType.NORMAL);
            EntityTrickArrow.Mode chosenMode = usingSpecificTrickArrow
                    ? EntityTrickArrow.mapTypeToMode(chosenType)
                    : (allowModeTrick ? mode : EntityTrickArrow.Mode.NORMAL);

            int shots = (chosenType == TrickArrowType.TRIPLE || chosenType == TrickArrowType.TRIPLE_EXPLOSIVE) ? 3 : 1;
            double baseDmg = (4.0 + power * 3.0) * chosenType.damageMultiplier;
            if (powerLevel > 0) {
                baseDmg += powerLevel * 0.5 + 0.5;
            }

            for (int i = 0; i < shots; i++) {
                float yawOff = shots == 3 ? (i - 1) * 5.0F : 0.0F;
                ItemStack pickup = usingSpecificTrickArrow
                        ? ammoStack.copyWithCount(1)
                        : (allowModeTrick ? chosenType.createStack() : ammoStack.copyWithCount(1));
                EntityTrickArrow arrow = usingSpecificTrickArrow
                        ? new EntityTrickArrow(level, player, pickup, stack, chosenType)
                        : new EntityTrickArrow(level, player, pickup, stack, chosenMode);
                // Preserve tipped arrow potion contents on vanilla tipped arrows
                if (ammoStack.is(Items.TIPPED_ARROW) && ammoStack.has(DataComponents.POTION_CONTENTS)) {
                    arrow.setArrowType(TrickArrowType.VIAL);
                }
                arrow.shootFromRotation(player, player.getXRot(), player.getYRot() + yawOff, 0.0F,
                        power * 3.4F * Math.max(0.5F, chosenType.velocityMultiplier), 0.8F);
                arrow.setBaseDamage(baseDmg);
                if (power >= 1.0F) {
                    arrow.setCritArrow(true);
                }
                if (flameLevel > 0) {
                    arrow.igniteForSeconds(100);
                }
                if (freeShot || i > 0) {
                    arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
                }
                level.addFreshEntity(arrow);
            }
            level.playSound(null, player.blockPosition(), ModSounds.ITEM_BOW_SHOOT.get(), SoundSource.PLAYERS, 1.0F,
                    1.0F / (level.getRandom().nextFloat() * 0.3F + 1.1F));
            if (!creative) {
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
            }
        }
    }

    private static int getEnchantLevel(Level level, ItemStack stack, ResourceKey<Enchantment> key) {
        if (level == null || stack.isEmpty()) return 0;
        var lookup = level.registryAccess().lookup(Registries.ENCHANTMENT);
        if (lookup.isEmpty()) return 0;
        HolderLookup.RegistryLookup<Enchantment> enchants = lookup.get();
        var holderOpt = enchants.get(key);
        if (holderOpt.isEmpty()) return 0;
        Holder<Enchantment> holder = holderOpt.get();
        return EnchantmentHelper.getItemEnchantmentLevel(holder, stack);
    }

    private static boolean cycleQuiverSlot(Player player) {
        ItemStack quiver = ItemStack.EMPTY;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (s.getItem() instanceof ItemQuiver) {
                quiver = s;
                NonNullList<ItemStack> contents = ItemQuiver.loadContents(s);
                boolean hasAny = false;
                for (ItemStack slot : contents) {
                    if (ItemQuiver.isArrow(slot)) {
                        hasAny = true;
                        break;
                    }
                }
                if (hasAny) break;
            }
        }
        if (quiver.isEmpty()) return false;
        NonNullList<ItemStack> contents = ItemQuiver.loadContents(quiver);
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        int cur = Math.max(0, Math.min(ItemQuiver.SLOT_COUNT - 1, data.getByte("fiskheroes:selected_arrow")));
        int next = -1;
        for (int offset = 1; offset <= ItemQuiver.SLOT_COUNT; offset++) {
            int candidate = (cur + offset) % ItemQuiver.SLOT_COUNT;
            if (ItemQuiver.isArrow(contents.get(candidate))) {
                next = candidate;
                break;
            }
        }
        if (next < 0) return false;
        data.setByte("fiskheroes:selected_arrow", (byte) next);
        ModNetworking.syncToTracking(player);
        ItemStack chosen = contents.get(next);
        player.displayClientMessage(Component.literal("Quiver Arrow: ")
                .append(chosen.getHoverName())
                .withStyle(ChatFormatting.GREEN), true);
        return true;
    }

    private boolean hasArrowOrQuiver(Player player) {
        return !ItemQuiver.getSelectedArrowPreview(player).isEmpty() || !findArrowStack(player).isEmpty();
    }

    private ItemStack findArrowStack(Player player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (ItemQuiver.isArrow(s)) {
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        EntityTrickArrow.Mode mode = getSelectedMode(stack);
        tooltip.add(Component.literal("Arrow Mode: " + mode.displayName).withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.literal("Shift + Right-Click to cycle Trick Arrow").withStyle(ChatFormatting.GRAY));
    }
}
