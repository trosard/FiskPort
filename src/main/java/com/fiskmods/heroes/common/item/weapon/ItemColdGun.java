package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.common.config.Rule;
import com.fiskmods.heroes.common.entity.EntityColdBall;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import java.util.List;

public class ItemColdGun extends Item {
    public static final String TAG_FIRE_MODE = "FireMode";
    public static final byte MODE_CRYO_BEAM = 0;
    public static final byte MODE_FREEZE_GRENADE = 1;
    public static final byte MODE_ICE_BURST = 2;

    public ItemColdGun(Properties properties) {
        super(properties);
    }

    public static byte getFireMode(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return MODE_CRYO_BEAM;
        CustomData cd = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = cd.copyTag();
        return tag.contains(TAG_FIRE_MODE) ? tag.getByte(TAG_FIRE_MODE) : MODE_CRYO_BEAM;
    }

    public static void setFireMode(ItemStack stack, byte mode) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putByte(TAG_FIRE_MODE, mode));
    }

    public static String getFireModeName(ItemStack stack) {
        return switch (getFireMode(stack)) {
            case MODE_FREEZE_GRENADE -> "Freeze Grenade";
            case MODE_ICE_BURST -> "Ice Burst";
            default -> "Cryo Beam";
        };
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                byte next = (byte) ((getFireMode(stack) + 1) % 3);
                setFireMode(stack, next);
                player.displayClientMessage(Component.literal("Cold Gun Mode: " + getFireModeName(stack))
                        .withStyle(ChatFormatting.AQUA), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (!level.isClientSide) {
            float baseDmg = Rule.DMG_COLDGUN.get(player, HeroTracker.get(player));
            byte mode = getFireMode(stack);
            int cooldown;
            switch (mode) {
                case MODE_FREEZE_GRENADE -> {
                    EntityColdBall grenade = new EntityColdBall(level, player, baseDmg * 1.25F, true);
                    grenade.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                    grenade.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.4F, 0.8F);
                    level.addFreshEntity(grenade);
                    level.playSound(null, player.blockPosition(), ModSounds.ITEM_COLDGUN_GRENADE.get(), SoundSource.PLAYERS, 1.0F, 0.9F);
                    cooldown = 24;
                }
                case MODE_ICE_BURST -> {
                    for (int i = -1; i <= 1; i++) {
                        EntityColdBall bolt = new EntityColdBall(level, player, baseDmg * 0.75F);
                        bolt.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                        bolt.shootFromRotation(player, player.getXRot(), player.getYRot() + i * 6.0F, 0.0F, 2.3F, 1.2F);
                        level.addFreshEntity(bolt);
                    }
                    level.playSound(null, player.blockPosition(), ModSounds.ITEM_COLDGUN_BEAM_START.get(), SoundSource.PLAYERS, 0.9F, 1.3F);
                    cooldown = 16;
                }
                default -> {
                    EntityColdBall cold = new EntityColdBall(level, player, baseDmg);
                    cold.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                    cold.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 3.0F, 0.3F);
                    level.addFreshEntity(cold);
                    level.playSound(null, player.blockPosition(), ModSounds.ITEM_COLDGUN_BEAM_START.get(), SoundSource.PLAYERS, 0.9F, 1.1F);
                    cooldown = 8;
                }
            }
            if (!player.getAbilities().instabuild) {
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            }
            player.getCooldowns().addCooldown(this, cooldown);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Mode: " + getFireModeName(stack)).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("Shift + Right-Click to cycle fire mode").withStyle(ChatFormatting.GRAY));
    }
}
