package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.SHConstants;
import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.entity.EntityThrownShield;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Captain America's Vibranium Shield: normal Right-Click blocks incoming attacks,
 * Shift+Right-Click hurls it as a boomerang EntityThrownShield that ricochets and returns.
 */
public class ItemCapsShield extends ShieldItem {
    public ItemCapsShield(Properties properties) {
        super(properties);
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        return ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, Math.max(0.0, SHConstants.DMG_CPT_AMERICA_SHIELD - 1.0), AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED,
                        new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -2.6, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .build();
    }

    @Override
    public boolean isValidRepairItem(ItemStack toRepair, ItemStack repair) {
        return repair.is(ModItems.VIBRANIUM_INGOT.get());
    }

    public static boolean hasShieldPermission(Player player) {
        Hero hero = HeroTracker.get(player);
        return hero != null && hero.hasPermission(player, "USE_SHIELD");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!hasShieldPermission(player)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.literal("You cannot wield this shield!")
                        .withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                ItemStack thrownCopy = stack.copy();
                HeroIteration iter = HeroTracker.iter(player);
                if (iter != null) {
                    thrownCopy.set(ModDataComponents.STORED_HERO.get(), iter.getName());
                }
                thrownCopy.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
                if (thrownCopy.isEmpty()) {
                    if (!player.getAbilities().instabuild) {
                        player.setItemInHand(hand, ItemStack.EMPTY);
                    }
                    return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
                }
                EntityThrownShield shield = new EntityThrownShield(level, player, thrownCopy);
                if (iter != null) {
                    shield.getPersistentData().putString("HeroType", iter.getName());
                }
                if (player.getAbilities().instabuild) {
                    shield.getPersistentData().putBoolean("CreativeThrown", true);
                }
                shield.setPos(player.getX(), player.getEyeY() - 0.15, player.getZ());
                shield.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.9F, 0.5F);
                level.addFreshEntity(shield);
                level.playSound(null, player.blockPosition(), ModSounds.ITEM_SHIELD_THROW.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
                if (!player.getAbilities().instabuild) {
                    player.setItemInHand(hand, ItemStack.EMPTY);
                } else {
                    player.getCooldowns().addCooldown(this, 20);
                }
            }
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }
        return super.use(level, player, hand);
    }

    public static boolean isElectromagnetic(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Boolean b = stack.get(ModDataComponents.ELECTROMAGNETIC.get());
        return Boolean.TRUE.equals(b);
    }

    public static ItemStack setElectromagnetic(ItemStack stack, boolean electromagnetic) {
        if (electromagnetic) {
            stack.set(ModDataComponents.ELECTROMAGNETIC.get(), true);
        } else {
            stack.remove(ModDataComponents.ELECTROMAGNETIC.get());
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        if (isElectromagnetic(stack)) {
            tooltip.add(Component.translatable("tooltip.shield.electromagnetic").withStyle(ChatFormatting.BLUE));
        }
        tooltip.add(Component.literal("Shift + Right-Click to throw (boomerang)").withStyle(ChatFormatting.AQUA));
    }
}
