package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.common.entity.EntityEnergyBolt;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.function.Supplier;

public class ItemLaserGun extends Item {
    private final float damage;
    private final int color;
    private final int cooldownTicks;
    private final boolean explosive;
    private final Supplier<SoundEvent> shootSound;

    public ItemLaserGun(Properties properties, float damage, int color, int cooldownTicks, boolean explosive, Supplier<SoundEvent> shootSound) {
        super(properties);
        this.damage = damage;
        this.color = color;
        this.cooldownTicks = cooldownTicks;
        this.explosive = explosive;
        this.shootSound = shootSound;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            EntityEnergyBolt bolt = new EntityEnergyBolt(level, player, damage, color, explosive);
            bolt.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
            bolt.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 3.0F, 0.4F);
            level.addFreshEntity(bolt);
            level.playSound(null, player.blockPosition(), shootSound.get(), SoundSource.PLAYERS, 0.9F, 1.0F);
            player.getCooldowns().addCooldown(this, cooldownTicks);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Right-Click: Fires temporal energy bolts").withStyle(ChatFormatting.YELLOW));
    }
}
