package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.entity.EntityEnergyBolt;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.network.ModNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.function.Supplier;

public class ItemLaserGun extends Item {
    private static final String KEY_SCOPING = "fiskheroes:scoping";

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

    public static boolean isScopingChronos(Player player) {
        if (player == null) return false;
        boolean holdingChronos = player.getMainHandItem().is(ModItems.CHRONOS_RIFLE.get())
                || player.getOffhandItem().is(ModItems.CHRONOS_RIFLE.get());
        if (!holdingChronos) return false;
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        return data.getBool(KEY_SCOPING);
    }

    private static boolean isHoldingAnyScopingWeapon(Player player) {
        return isScopingCapable(player.getMainHandItem()) || isScopingCapable(player.getOffhandItem());
    }

    private static boolean isScopingCapable(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.is(ModItems.CHRONOS_RIFLE.get())) return true;
        if (stack.getItem() instanceof ItemFiskTagWeapon) {
            FiskTagWeaponRegistry.WeaponDef def = ItemFiskTagWeapon.getWeaponDef(stack);
            return def != null && def.canScope();
        }
        return false;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        super.inventoryTick(stack, level, entity, slotId, isSelected);
        if (!level.isClientSide && entity instanceof Player player) {
            HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
            if (data.getBool(KEY_SCOPING) && !isHoldingAnyScopingWeapon(player)) {
                data.setBool(KEY_SCOPING, false);
                ModNetworking.syncToTracking(player);
            }
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown() && stack.is(ModItems.CHRONOS_RIFLE.get())) {
            if (!level.isClientSide) {
                HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
                boolean next = !data.getBool(KEY_SCOPING);
                data.setBool(KEY_SCOPING, next);
                ModNetworking.syncToTracking(player);
                player.displayClientMessage(Component.literal("Chronos Scope: " + (next ? "ON" : "OFF"))
                        .withStyle(next ? ChatFormatting.AQUA : ChatFormatting.GRAY), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (!level.isClientSide) {
            boolean scoped = stack.is(ModItems.CHRONOS_RIFLE.get()) && isScopingChronos(player);
            EntityEnergyBolt bolt = new EntityEnergyBolt(level, player, damage, color, explosive);
            bolt.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
            bolt.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, scoped ? 4.8F : 3.0F, scoped ? 0.05F : 0.4F);
            level.addFreshEntity(bolt);
            level.playSound(null, player.blockPosition(), shootSound.get(), SoundSource.PLAYERS, 0.9F, scoped ? 1.15F : 1.0F);
            player.getCooldowns().addCooldown(this, cooldownTicks);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Right-Click: Fires temporal energy bolts").withStyle(ChatFormatting.YELLOW));
        if (stack.is(ModItems.CHRONOS_RIFLE.get())) {
            tooltip.add(Component.literal("Shift + Right-Click: Toggle precision scope").withStyle(ChatFormatting.GRAY));
        }
    }
}
