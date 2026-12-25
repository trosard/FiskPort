package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.common.entity.EntityThrownShield;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TooltipFlag;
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
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                ItemStack thrownCopy = stack.copy();
                thrownCopy.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
                EntityThrownShield shield = new EntityThrownShield(level, player, thrownCopy);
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

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.literal("Shift + Right-Click to throw (boomerang)").withStyle(ChatFormatting.AQUA));
    }
}
