package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.common.entity.EntityBullet;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.sound.ModSounds;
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

public class ItemFirearm extends Item {
    private final float damage;
    private final int cooldownTicks;
    private final int shots;
    private final Supplier<SoundEvent> shootSound;

    public ItemFirearm(Properties properties, float damage, int cooldownTicks, int shots, Supplier<SoundEvent> shootSound) {
        super(properties);
        this.damage = damage;
        this.cooldownTicks = cooldownTicks;
        this.shots = Math.max(1, shots);
        this.shootSound = shootSound;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            if (!consumeAmmo(player)) {
                level.playSound(null, player.blockPosition(), ModSounds.ITEM_GUN_CLICK.get(), SoundSource.PLAYERS, 0.8F, 1.0F);
                player.displayClientMessage(Component.literal("Out of Bullets!").withStyle(ChatFormatting.RED), true);
                player.getCooldowns().addCooldown(this, 8);
                return InteractionResultHolder.fail(stack);
            }
            for (int i = 0; i < shots; i++) {
                EntityBullet bullet = new EntityBullet(level, player, damage);
                bullet.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                bullet.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 3.6F, i == 0 ? 0.5F : 2.0F);
                level.addFreshEntity(bullet);
            }
            level.playSound(null, player.blockPosition(), shootSound.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
            player.getCooldowns().addCooldown(this, cooldownTicks);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private boolean consumeAmmo(Player player) {
        if (player.getAbilities().instabuild) return true;
        // Ammo Bag supplies unlimited cached rounds when carried
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).is(ModItems.AMMO_BAG.get())) {
                return true;
            }
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack invStack = player.getInventory().getItem(i);
            if (invStack.is(ModItems.BULLET.get())) {
                invStack.shrink(1);
                return true;
            }
        }
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Uses Bullets (or Ammo Bag)").withStyle(ChatFormatting.GRAY));
    }
}
