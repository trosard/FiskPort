package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.entity.EntityTrickArrow;
import com.fiskmods.heroes.common.hero.ArmorAttribute;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.item.ItemQuiver;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.item.TrickArrowType;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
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
        double drawback = hero != null
                ? hero.getAttributeProfile(player).compute(ArmorAttribute.BOW_DRAWBACK, 0.0, hero.getEffectiveTier(player))
                : 0.0;
        int effectiveUseDuration = Math.round(rawUseDuration * (float) (1.0 + Math.max(0.0, drawback)));
        float power = getPowerForTime(effectiveUseDuration);
        if (power < 0.1F) return;

        if (!level.isClientSide) {
            boolean freeShot = player.getAbilities().instabuild;
            ItemStack ammoStack;
            if (freeShot) {
                ItemStack preview = ItemQuiver.getSelectedArrowPreview(player);
                if (!preview.isEmpty()) {
                    ammoStack = preview.copyWithCount(1);
                } else {
                    ItemStack raw = findArrowStack(player);
                    ammoStack = !raw.isEmpty() ? raw.copyWithCount(1) : new ItemStack(ModItems.TRICK_ARROW.get());
                }
            } else {
                ammoStack = ItemQuiver.findAndConsumeArrow(player);
                if (ammoStack.isEmpty()) {
                    ItemStack raw = findArrowStack(player);
                    if (raw.isEmpty()) return;
                    ammoStack = raw.copyWithCount(1);
                    raw.shrink(1);
                }
            }

            EntityTrickArrow.Mode mode = getSelectedMode(stack);
            boolean usingSpecificTrickArrow = ammoStack.is(ModItems.TRICK_ARROW.get()) && ammoStack.has(ModDataComponents.VARIANT.get());
            TrickArrowType chosenType = usingSpecificTrickArrow ? TrickArrowType.fromStack(ammoStack) : mode.arrowType;
            int shots = (chosenType == TrickArrowType.TRIPLE || chosenType == TrickArrowType.TRIPLE_EXPLOSIVE) ? 3 : 1;
            for (int i = 0; i < shots; i++) {
                float yawOff = shots == 3 ? (i - 1) * 5.0F : 0.0F;
                EntityTrickArrow arrow = usingSpecificTrickArrow
                        ? new EntityTrickArrow(level, player, ammoStack.copyWithCount(1), chosenType)
                        : new EntityTrickArrow(level, player, chosenType.createStack(), mode);
                arrow.shootFromRotation(player, player.getXRot(), player.getYRot() + yawOff, 0.0F, power * 3.4F * Math.max(0.5F, chosenType.velocityMultiplier), 0.8F);
                arrow.setBaseDamage((4.0 + power * 3.0) * chosenType.damageMultiplier);
                if (power >= 1.0F) {
                    arrow.setCritArrow(true);
                }
                if (freeShot || i > 0) {
                    arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
                }
                level.addFreshEntity(arrow);
            }
            level.playSound(null, player.blockPosition(), ModSounds.ITEM_BOW_SHOOT.get(), SoundSource.PLAYERS, 1.0F, 1.0F / (level.getRandom().nextFloat() * 0.3F + 1.1F));
            if (!player.getAbilities().instabuild) {
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
            }
        }
    }

    private boolean hasArrowOrQuiver(Player player) {
        return !ItemQuiver.getSelectedArrowPreview(player).isEmpty() || !findArrowStack(player).isEmpty();
    }

    private ItemStack findArrowStack(Player player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (s.is(ModItems.TRICK_ARROW.get()) || s.is(Items.ARROW)) {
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
