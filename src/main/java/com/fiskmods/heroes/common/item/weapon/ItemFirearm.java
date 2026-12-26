package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.config.Rule;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.entity.EntityBullet;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.item.BulletRegistry;
import com.fiskmods.heroes.common.item.ItemAmmoBag;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.network.ModNetworking;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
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
import java.util.function.Supplier;

public class ItemFirearm extends Item {
    public static final String TAG_FIRE_MODE = "FireMode";
    public static final byte MODE_BURST = 0;
    public static final byte MODE_SINGLE = 1;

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

    public static boolean isDual(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return Boolean.TRUE.equals(stack.get(ModDataComponents.DUAL_WIELD.get()));
    }

    public static ItemStack createDual(Item item) {
        ItemStack stack = new ItemStack(item);
        stack.set(ModDataComponents.DUAL_WIELD.get(), true);
        return stack;
    }

    public static byte getFireMode(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return MODE_BURST;
        CustomData cd = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = cd.copyTag();
        return tag.contains(TAG_FIRE_MODE) ? tag.getByte(TAG_FIRE_MODE) : MODE_BURST;
    }

    public static void setFireMode(ItemStack stack, byte mode) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putByte(TAG_FIRE_MODE, mode));
    }

    public static String getFireModeName(ItemStack stack) {
        byte mode = getFireMode(stack);
        return mode == MODE_SINGLE ? "Single" : "Burst";
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        return isDual(stack) ? super.getDescriptionId(stack) + ".dual" : super.getDescriptionId(stack);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown() && stack.is(ModItems.BERETTA_93R.get())) {
            if (!level.isClientSide) {
                byte next = getFireMode(stack) == MODE_BURST ? MODE_SINGLE : MODE_BURST;
                setFireMode(stack, next);
                player.displayClientMessage(Component.literal("Fire Mode: " + getFireModeName(stack))
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (!level.isClientSide) {
            boolean dual = isDual(stack);
            boolean singleBeretta = stack.is(ModItems.BERETTA_93R.get()) && getFireMode(stack) == MODE_SINGLE;
            int baseShots = singleBeretta ? 1 : shots;
            int totalShots = baseShots * (dual ? 2 : 1);
            float bulletRuleMult = Rule.DMGMULT_BULLET.get(player, HeroTracker.get(player));
            int fired = 0;
            float maxRecoil = 1.0F;

            for (int i = 0; i < totalShots; i++) {
                ItemStack consumedBullet = consumeAmmo(player);
                if (consumedBullet == null) {
                    if (fired == 0) {
                        level.playSound(null, player.blockPosition(), ModSounds.ITEM_GUN_CLICK.get(), SoundSource.PLAYERS, 0.8F, 1.0F);
                        player.displayClientMessage(Component.literal("Out of Bullets!").withStyle(ChatFormatting.RED), true);
                        player.getCooldowns().addCooldown(this, 8);
                        return InteractionResultHolder.fail(stack);
                    }
                    break;
                }

                ModDataComponents.BulletData bd = !consumedBullet.isEmpty()
                        ? BulletRegistry.getData(consumedBullet)
                        : new ModDataComponents.BulletData(0, 0, 0);
                BulletRegistry.Tip tip = BulletRegistry.Tip.byId(bd.tip());
                BulletRegistry.Casing casing = BulletRegistry.Casing.byId(bd.casing());
                BulletRegistry.Propellant propellant = BulletRegistry.Propellant.byId(bd.propellant());

                float speedMul = BulletRegistry.calculateSpeed(bd);
                float accuracyMul = BulletRegistry.calculateAccuracy(bd);
                float effectiveDamage = BulletRegistry.calculateDamage(bd) * (damage / 6.0F) * bulletRuleMult;
                for (String mod : tip.modifiers) {
                    switch (mod) {
                        case "dense" -> effectiveDamage *= (1.0F + (speedMul - 1.0F));
                        case "counter_intuitive" -> effectiveDamage *= (1.0F - (speedMul - 1.0F));
                        case "crude" -> {
                            effectiveDamage *= (1.0F + 0.8F * (casing.accuracy - 1.0F));
                            accuracyMul = 1.0F;
                        }
                        case "stabilizing" -> accuracyMul *= (1.0F + (speedMul - 1.0F));
                        default -> {}
                    }
                }
                effectiveDamage = Math.max(1.0F, effectiveDamage);
                float spreadMul = (dual ? 1.3F : 1.0F) / Math.max(0.25F, accuracyMul);
                maxRecoil = Math.max(maxRecoil, propellant.recoil);

                EntityBullet bullet = new EntityBullet(level, player, effectiveDamage);
                bullet.configureBullet(bd);
                bullet.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                bullet.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F,
                        3.6F * speedMul, (i == 0 ? 0.5F : 2.0F) * spreadMul);
                level.addFreshEntity(bullet);
                fired++;
            }

            if (fired > 0) {
                HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
                data.set("fiskheroes:ticks_since_gunshot", (short) 0);
                data.setInterpolated("fiskheroes:gun_shooting_timer", 1.0F);
                data.setInterpolated("fiskheroes:recoil", 1.0F);
                data.markDirty();
                ModNetworking.syncToTracking(player);
            }
            if (maxRecoil > 1.05F) {
                net.minecraft.world.phys.Vec3 back = player.getLookAngle().scale(-0.08 * (maxRecoil - 1.0F));
                player.push(back.x, 0.0, back.z);
                player.hurtMarked = true;
            }
            level.playSound(null, player.blockPosition(), shootSound.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
            int cd = singleBeretta ? Math.max(4, cooldownTicks - 3) : cooldownTicks;
            player.getCooldowns().addCooldown(this, dual ? Math.round(cd * 1.2F) : cd);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** Returns {@code null} if out of ammo, empty stack if creative, or a copy of the consumed bullet stack. */
    private ItemStack consumeAmmo(Player player) {
        if (player.getAbilities().instabuild) return ItemStack.EMPTY;
        ItemStack fromBag = ItemAmmoBag.findAndConsumeBullet(player);
        if (!fromBag.isEmpty()) {
            return fromBag;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack invStack = player.getInventory().getItem(i);
            if (invStack.is(ModItems.BULLET.get())) {
                ItemStack copy = invStack.copyWithCount(1);
                invStack.shrink(1);
                return copy;
            }
        }
        return null;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Uses Bullets (or Ammo Bag)").withStyle(ChatFormatting.GRAY));
        if (stack.is(ModItems.BERETTA_93R.get())) {
            tooltip.add(Component.literal("Mode: " + getFireModeName(stack)).withStyle(ChatFormatting.YELLOW));
            tooltip.add(Component.literal("Shift + Right-Click to toggle fire mode").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
