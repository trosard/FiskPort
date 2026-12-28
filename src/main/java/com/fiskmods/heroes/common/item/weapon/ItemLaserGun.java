package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.common.config.Rule;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.entity.EntityEnergyBolt;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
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

    public static float getScopeZoom(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0.0F;
        if (stack.is(ModItems.CHRONOS_RIFLE.get())) return 1.0F;
        if (stack.is(ModItems.RIP_HUNTERS_GUN.get())) return 0.45F;
        return 0.0F;
    }

    public static boolean isScopingChronos(Player player) {
        if (player == null) return false;
        boolean holdingChronos = player.getMainHandItem().is(ModItems.CHRONOS_RIFLE.get())
                || player.getOffhandItem().is(ModItems.CHRONOS_RIFLE.get());
        if (!holdingChronos) return false;
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        return data.getBool(KEY_SCOPING);
    }

    public static boolean isScoping(Player player) {
        if (player == null || !isHoldingAnyScopingWeapon(player)) return false;
        return player.getData(ModAttachments.HERO_DATA).getBool(KEY_SCOPING);
    }

    private static boolean isHoldingAnyScopingWeapon(Player player) {
        return isScopingCapable(player.getMainHandItem()) || isScopingCapable(player.getOffhandItem());
    }

    private static boolean isScopingCapable(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.is(ModItems.CHRONOS_RIFLE.get()) || stack.is(ModItems.RIP_HUNTERS_GUN.get())) return true;
        if (stack.getItem() instanceof ItemFiskTagWeapon) {
            FiskTagWeaponRegistry.WeaponDef def = ItemFiskTagWeapon.getWeaponDef(stack);
            return def != null && def.canScope();
        }
        return false;
    }

    public static boolean hasLaserGunPermission(Player player, ItemStack stack) {
        Hero hero = HeroTracker.get(player);
        if (hero == null) return false;
        if (stack.is(ModItems.CHRONOS_RIFLE.get())) {
            return hero.hasPermission(player, "USE_CHRONOS_RIFLE");
        }
        if (stack.is(ModItems.RIP_HUNTERS_GUN.get())) {
            return hero.hasPermission(player, "USE_RIPS_GUN");
        }
        return true;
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
        if (player.isShiftKeyDown() && (stack.is(ModItems.CHRONOS_RIFLE.get()) || stack.is(ModItems.RIP_HUNTERS_GUN.get()))) {
            if (!level.isClientSide) {
                HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
                boolean next = !data.getBool(KEY_SCOPING);
                data.setBool(KEY_SCOPING, next);
                ModNetworking.syncToTracking(player);
                String name = stack.is(ModItems.CHRONOS_RIFLE.get()) ? "Chronos Scope: " : "Sight: ";
                player.displayClientMessage(Component.literal(name + (next ? "ON" : "OFF"))
                        .withStyle(next ? ChatFormatting.AQUA : ChatFormatting.GRAY), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        if (!hasLaserGunPermission(player, stack)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.literal("You cannot use this weapon!")
                        .withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }

        if (!level.isClientSide) {
            Hero hero = HeroTracker.get(player);
            boolean scoped = isScoping(player);
            float effectiveDmg = damage * Rule.DMGMULT_LASERBOLT.get(player, hero);
            EntityEnergyBolt bolt = new EntityEnergyBolt(level, player, effectiveDmg, color, explosive);
            bolt.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
            bolt.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, scoped ? 4.8F : 3.0F, scoped ? 0.05F : 0.4F);
            level.addFreshEntity(bolt);
            level.playSound(null, player.blockPosition(), shootSound.get(), SoundSource.PLAYERS, 0.9F, scoped ? 1.15F : 1.0F);
            int cd = stack.is(ModItems.CHRONOS_RIFLE.get())
                    ? Rule.COOLDOWN_CHRONOSRIFLE.get(player, hero)
                    : (stack.is(ModItems.RIP_HUNTERS_GUN.get()) ? Rule.COOLDOWN_RIPSGUN.get(player, hero) : cooldownTicks);
            player.getCooldowns().addCooldown(this, Math.max(1, cd));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Right-Click: Fires temporal energy bolts").withStyle(ChatFormatting.YELLOW));
        if (stack.is(ModItems.CHRONOS_RIFLE.get()) || stack.is(ModItems.RIP_HUNTERS_GUN.get())) {
            tooltip.add(Component.literal("Shift + Right-Click: Toggle precision scope").withStyle(ChatFormatting.GRAY));
        }
    }
}
