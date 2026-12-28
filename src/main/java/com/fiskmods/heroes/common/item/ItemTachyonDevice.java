package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.SHConstants;
import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import java.util.List;

public class ItemTachyonDevice extends Item {
    public static final String TAG_ACTIVE = "Active";
    private final int maxCharge;

    public ItemTachyonDevice(Properties properties, int maxCharge) {
        super(properties.stacksTo(1));
        this.maxCharge = Math.max(1, maxCharge);
    }

    public static int getCharge(ItemStack stack) {
        Integer c = stack.get(ModDataComponents.ENERGY_CHARGE.get());
        int max = (stack.getItem() instanceof ItemTachyonDevice dev)
                ? dev.getMaxCharge()
                : Math.max(SHConstants.MAX_CHARGE_DEVICE, SHConstants.MAX_SUBATOMIC_CHARGE);
        return c != null ? Math.max(0, Math.min(max, c)) : 0;
    }

    public static void setCharge(ItemStack stack, int charge) {
        int max = (stack.getItem() instanceof ItemTachyonDevice dev)
                ? dev.getMaxCharge()
                : Math.max(SHConstants.MAX_CHARGE_DEVICE, SHConstants.MAX_SUBATOMIC_CHARGE);
        int clamped = Math.max(0, Math.min(max, charge));
        stack.set(ModDataComponents.ENERGY_CHARGE.get(), clamped);
        if (clamped <= 0 && isActive(stack)) {
            setActive(stack, false);
        }
    }

    public static boolean isActive(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        CustomData cd = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        return cd.copyTag().getBoolean(TAG_ACTIVE);
    }

    public static void setActive(ItemStack stack, boolean active) {
        if (stack == null || stack.isEmpty()) return;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean(TAG_ACTIVE, active));
    }

    /**
     * Passively consumes {@code amount} charge if this device is active and sufficiently charged.
     * Auto-deactivates when charge reaches 0.
     *
     * @return {@code true} if charge was consumed, {@code false} otherwise.
     */
    public static boolean consumeCharge(ItemStack stack, int amount) {
        if (stack == null || stack.isEmpty() || amount <= 0 || !isActive(stack)) {
            return false;
        }
        int current = getCharge(stack);
        if (current <= 0) {
            setActive(stack, false);
            return false;
        }
        int next = Math.max(0, current - amount);
        setCharge(stack, next);
        return true;
    }

    public int getMaxCharge() {
        return maxCharge;
    }

    /**
     * Returns bonus speedster speed bars provided by active charged Tachyon Devices
     * in the player's inventory or worn hero suit core (for HeroPowerEngine wiring).
     */
    public static int getBonusSpeedBars(Player player) {
        if (player == null) return 0;
        int bonus = 0;
        Hero hero = HeroTracker.get(player);
        if (hero != null) {
            ItemStack core = HeroTracker.getHeroCore(player, hero);
            if (!core.isEmpty()) {
                ModDataComponents.HeroSuitComponent comp = core.get(ModDataComponents.HERO_SUIT.get());
                if (comp != null && comp.tachyonCharge() > 0) {
                    bonus = Math.max(bonus, 1);
                }
            }
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.getItem() instanceof ItemTachyonDevice && isActive(stack) && getCharge(stack) > 0) {
                int bars = stack.is(ModItems.TACHYON_DEVICE.get()) ? 2 : 1;
                bonus = Math.max(bonus, bars);
                if (bonus >= 2) break;
            }
        }
        return bonus;
    }

    /**
     * Server-side passive drain for active Tachyon Devices carried by the player
     * (drains 1 charge every 20 ticks, auto-deactivating at 0).
     */
    public static void tickTachyonDrain(Player player) {
        if (player == null || player.level().isClientSide || player.getAbilities().instabuild) {
            return;
        }
        if (player.tickCount % 20 != 0) {
            return;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.getItem() instanceof ItemTachyonDevice && isActive(stack)) {
                consumeCharge(stack, 1);
            }
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            boolean currentlyActive = isActive(stack);
            if (!currentlyActive && getCharge(stack) <= 0) {
                player.displayClientMessage(Component.literal("Tachyon Device has no charge!")
                        .withStyle(ChatFormatting.RED), true);
                return InteractionResultHolder.fail(stack);
            }
            boolean next = !currentlyActive;
            setActive(stack, next);
            level.playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP,
                    SoundSource.PLAYERS, 0.5F, next ? 1.4F : 0.7F);
            player.displayClientMessage(Component.literal("Tachyon Device: " + (next ? "ON" : "OFF"))
                    .withStyle(next ? ChatFormatting.AQUA : ChatFormatting.GRAY), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return isActive(stack) && getCharge(stack) > 0;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return getCharge(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0F * getCharge(stack) / Math.max(1, maxCharge));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x33CCFF;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        boolean active = isActive(stack);
        tooltip.add(Component.literal("Tachyon Charge: " + getCharge(stack) + " / " + maxCharge).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("State: " + (active ? "ON" : "OFF"))
                .withStyle(active ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        tooltip.add(Component.literal("Right-Click to toggle").withStyle(ChatFormatting.DARK_GRAY));
    }
}
