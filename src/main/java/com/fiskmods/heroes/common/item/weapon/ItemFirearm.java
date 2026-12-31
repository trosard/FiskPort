package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.config.Rule;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.entity.EntityBullet;
import com.fiskmods.heroes.common.hero.Hero;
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
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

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

    public static int getAmmo(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        Integer ammo = stack.get(ModDataComponents.GUN_AMMO.get());
        return ammo != null ? Math.max(0, ammo) : 0;
    }

    public static void setAmmo(ItemStack stack, int ammo) {
        if (stack == null || stack.isEmpty()) return;
        int clamped = Math.max(0, ammo);
        stack.set(ModDataComponents.GUN_AMMO.get(), clamped);
        if (clamped == 0) {
            stack.remove(ModDataComponents.BULLET_DATA.get());
        }
    }

    public int getMaxAmmo(ItemStack stack) {
        int base;
        if (stack.is(ModItems.BERETTA_93R.get())) {
            base = Math.max(1, Rule.AMMO_BERETTA93R.get());
        } else if (stack.is(ModItems.DESERT_EAGLE.get())) {
            base = Math.max(1, Rule.AMMO_DESERTEAGLE.get());
        } else {
            base = 12;
        }
        return base * (isDual(stack) ? 2 : 1);
    }

    public int getReloadTicks(Player player, ItemStack stack) {
        Hero hero = HeroTracker.get(player);
        if (stack.is(ModItems.BERETTA_93R.get())) {
            return Math.max(4, Rule.TICKS_RELOAD_BERETTA93R.get(player, hero));
        }
        if (stack.is(ModItems.DESERT_EAGLE.get())) {
            return Math.max(4, Rule.TICKS_RELOAD_DESERT_EAGLE.get(player, hero));
        }
        return 16;
    }

    public static boolean isScopingWeapon(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.getItem() instanceof ItemFirearm) return true;
        if (stack.is(ModItems.CHRONOS_RIFLE.get()) || stack.is(ModItems.RIP_HUNTERS_GUN.get())) return true;
        if (stack.getItem() instanceof ItemFiskTagWeapon) {
            FiskTagWeaponRegistry.WeaponDef def = ItemFiskTagWeapon.getWeaponDef(stack);
            return def != null && def.canScope();
        }
        return false;
    }

    public static boolean hasGunPermission(Player player) {
        Hero hero = HeroTracker.get(player);
        return hero != null && hero.hasPermission(player, "USE_GUN");
    }

    /**
     * Reloads the gun magazine from the player's Ammo Bag or loose Bullet stacks up to {@code maxAmmo}.
     *
     * @return {@code true} if at least one round was loaded.
     */
    public static boolean reload(Player player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty() || !(stack.getItem() instanceof ItemFirearm gun)) {
            return false;
        }
        int max = gun.getMaxAmmo(stack);
        int cur = getAmmo(stack);
        int needed = max - cur;
        if (needed <= 0) {
            return false;
        }

        ModDataComponents.BulletData loadedType = cur > 0 ? stack.get(ModDataComponents.BULLET_DATA.get()) : null;
        int loaded = 0;

        if (player.getAbilities().instabuild) {
            loaded = needed;
            if (loadedType == null) {
                loadedType = new ModDataComponents.BulletData(0, 0, 0);
            }
        } else {
            while (loaded < needed) {
                ItemStack fromBag = ItemAmmoBag.findAndConsumeBullet(player);
                if (fromBag.isEmpty()) break;
                ModDataComponents.BulletData foundBd = BulletRegistry.getData(fromBag);
                if (loadedType == null) {
                    loadedType = foundBd;
                } else if (!loadedType.equals(foundBd)) {
                    if (!player.getInventory().add(fromBag)) {
                        player.drop(fromBag, false);
                    }
                    break;
                }
                loaded++;
            }
            if (loaded < needed) {
                for (int i = 0; i < player.getInventory().getContainerSize() && loaded < needed; i++) {
                    ItemStack invStack = player.getInventory().getItem(i);
                    if (!invStack.is(ModItems.BULLET.get())) continue;
                    ModDataComponents.BulletData invBd = BulletRegistry.getData(invStack);
                    if (loadedType == null) {
                        loadedType = invBd;
                    } else if (!loadedType.equals(invBd)) {
                        continue;
                    }
                    int take = Math.min(invStack.getCount(), needed - loaded);
                    invStack.shrink(take);
                    loaded += take;
                }
            }
        }

        if (loaded <= 0) {
            if (!player.level().isClientSide) {
                player.level().playSound(null, player.blockPosition(), ModSounds.ITEM_GUN_CLICK.get(),
                        SoundSource.PLAYERS, 0.8F, 1.0F);
                player.displayClientMessage(Component.literal("No bullets to reload!").withStyle(ChatFormatting.RED), true);
            }
            return false;
        }

        setAmmo(stack, Math.min(max, cur + loaded));
        if (loadedType != null) {
            stack.set(ModDataComponents.BULLET_DATA.get(), loadedType);
        }
        stack.remove(ModDataComponents.BURST_REMAINING.get());
        stack.remove(ModDataComponents.BURST_DELAY.get());
        if (!player.level().isClientSide) {
            player.level().playSound(null, player.blockPosition(), ModSounds.ITEM_GUN_RELOAD.get(),
                    SoundSource.PLAYERS, 0.9F, 1.0F);
            player.getCooldowns().addCooldown(gun, gun.getReloadTicks(player, stack));
            player.displayClientMessage(Component.literal("Reloaded (" + getAmmo(stack) + "/" + max + ")")
                    .withStyle(ChatFormatting.YELLOW), true);
        }
        return true;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        int max = getMaxAmmo(stack);
        int cur = Math.min(max, getAmmo(stack));
        return Math.round(13.0F * cur / Math.max(1, max));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        int max = getMaxAmmo(stack);
        float frac = Mth.clamp(getAmmo(stack) / (float) Math.max(1, max), 0.0F, 1.0F);
        if (frac > 0.5F) return 0x55FF55;
        if (frac > 0.25F) return 0xFFCC33;
        return 0xFF4444;
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        return isDual(stack) ? super.getDescriptionId(stack) + ".dual" : super.getDescriptionId(stack);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        super.inventoryTick(stack, level, entity, slotId, isSelected);
        if (level.isClientSide || !(entity instanceof Player player)) {
            return;
        }
        int remaining = stack.getOrDefault(ModDataComponents.BURST_REMAINING.get(), 0);
        if (remaining <= 0) {
            return;
        }
        boolean held = isSelected || player.getOffhandItem() == stack;
        if (!held || !hasGunPermission(player) || getAmmo(stack) <= 0) {
            stack.remove(ModDataComponents.BURST_REMAINING.get());
            stack.remove(ModDataComponents.BURST_DELAY.get());
            return;
        }
        int delay = stack.getOrDefault(ModDataComponents.BURST_DELAY.get(), 3) - 1;
        if (delay <= 0) {
            fireSingleShot(level, player, stack, isDual(stack), remaining % 2 == 1);
            remaining--;
            if (remaining > 0 && getAmmo(stack) > 0) {
                stack.set(ModDataComponents.BURST_REMAINING.get(), remaining);
                stack.set(ModDataComponents.BURST_DELAY.get(), 3);
            } else {
                stack.remove(ModDataComponents.BURST_REMAINING.get());
                stack.remove(ModDataComponents.BURST_DELAY.get());
            }
        } else {
            stack.set(ModDataComponents.BURST_DELAY.get(), delay);
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown() && stack.is(ModItems.BERETTA_93R.get())) {
            if (!level.isClientSide) {
                byte next = getFireMode(stack) == MODE_BURST ? MODE_SINGLE : MODE_BURST;
                setFireMode(stack, next);
                stack.remove(ModDataComponents.BURST_REMAINING.get());
                stack.remove(ModDataComponents.BURST_DELAY.get());
                player.displayClientMessage(Component.literal("Fire Mode: " + getFireModeName(stack))
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        if (!hasGunPermission(player)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.literal("You cannot use this firearm!")
                        .withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }

        if (!level.isClientSide) {
            int ammo = getAmmo(stack);
            if (ammo <= 0) {
                level.playSound(null, player.blockPosition(), ModSounds.ITEM_GUN_CLICK.get(),
                        SoundSource.PLAYERS, 0.8F, 1.0F);
                player.displayClientMessage(Component.literal("Magazine Empty! Reload to fire.")
                        .withStyle(ChatFormatting.RED), true);
                player.getCooldowns().addCooldown(this, 8);
                return InteractionResultHolder.fail(stack);
            }

            boolean dual = isDual(stack);
            boolean berettaBurst = stack.is(ModItems.BERETTA_93R.get()) && getFireMode(stack) == MODE_BURST;
            Hero hero = HeroTracker.get(player);

            if (berettaBurst) {
                fireSingleShot(level, player, stack, dual, false);
                int totalBurst = shots * (dual ? 2 : 1);
                int extraShots = Math.max(0, totalBurst - 1);
                if (extraShots > 0 && getAmmo(stack) > 0) {
                    stack.set(ModDataComponents.BURST_REMAINING.get(), extraShots);
                    stack.set(ModDataComponents.BURST_DELAY.get(), 3);
                }
                int baseCd = Rule.COOLDOWN_BERETTA93R.get(player, hero);
                player.getCooldowns().addCooldown(this, dual ? Math.round(baseCd * 1.2F) : baseCd);
            } else {
                fireSingleShot(level, player, stack, dual, false);
                if (dual && getAmmo(stack) > 0) {
                    fireSingleShot(level, player, stack, true, true);
                }
                int cd = stack.is(ModItems.DESERT_EAGLE.get())
                        ? Rule.COOLDOWN_DESERTEAGLE.get(player, hero)
                        : (stack.is(ModItems.BERETTA_93R.get()) ? Math.max(4, cooldownTicks - 3) : cooldownTicks);
                player.getCooldowns().addCooldown(this, dual ? Math.round(cd * 1.2F) : cd);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private void fireSingleShot(Level level, Player player, ItemStack stack, boolean dual, boolean staggered) {
        int ammo = getAmmo(stack);
        if (ammo <= 0) return;

        setAmmo(stack, ammo - 1);
        Hero hero = HeroTracker.get(player);
        float bulletRuleMult = Rule.DMGMULT_BULLET.get(player, hero);
        float gunRuleMult = stack.is(ModItems.BERETTA_93R.get())
                ? Rule.DMGMULT_BERETTA93R.get(player, hero)
                : (stack.is(ModItems.DESERT_EAGLE.get()) ? Rule.DMGMULT_DESERTEAGLE.get(player, hero) : 1.0F);
        float ruleSpread = stack.is(ModItems.BERETTA_93R.get())
                ? Rule.SPREAD_BERETTA93R.get(player, hero)
                : (stack.is(ModItems.DESERT_EAGLE.get()) ? Rule.SPREAD_DESERTEAGLE.get(player, hero) : 1.0F);

        ModDataComponents.BulletData bd = stack.getOrDefault(ModDataComponents.BULLET_DATA.get(),
                new ModDataComponents.BulletData(0, 0, 0));
        BulletRegistry.Tip tip = BulletRegistry.Tip.byId(bd.tip());
        BulletRegistry.Casing casing = BulletRegistry.Casing.byId(bd.casing());
        BulletRegistry.Propellant propellant = BulletRegistry.Propellant.byId(bd.propellant());

        float speedMul = BulletRegistry.calculateSpeed(bd);
        float accuracyMul = BulletRegistry.calculateAccuracy(bd);
        float effectiveDamage = BulletRegistry.calculateDamage(bd) * (damage / 6.0F) * bulletRuleMult * gunRuleMult;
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
        float spreadMul = ((dual ? 1.3F : 1.0F) * ruleSpread) / Math.max(0.25F, accuracyMul);

        EntityBullet bullet = new EntityBullet(level, player, effectiveDamage);
        bullet.configureBullet(bd);
        bullet.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
        bullet.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F,
                3.6F * speedMul, (staggered ? 1.6F : 0.6F) * spreadMul);
        level.addFreshEntity(bullet);

        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        data.set("fiskheroes:ticks_since_gunshot", (short) 0);
        data.setInterpolated("fiskheroes:gun_shooting_timer", 1.0F);
        data.setInterpolated("fiskheroes:recoil", 1.0F);
        data.markDirty();
        ModNetworking.syncToTracking(player);

        if (propellant.recoil > 1.05F) {
            Vec3 back = player.getLookAngle().scale(-0.08 * (propellant.recoil - 1.0F));
            player.push(back.x, 0.0, back.z);
            player.hurtMarked = true;
        }
        level.playSound(null, player.blockPosition(), shootSound.get(), SoundSource.PLAYERS, 1.0F,
                0.95F + level.random.nextFloat() * 0.1F);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int ammo = getAmmo(stack);
        int max = getMaxAmmo(stack);
        tooltip.add(Component.literal("Ammo: " + ammo + " / " + max)
                .withStyle(ammo > 0 ? ChatFormatting.YELLOW : ChatFormatting.RED));
        tooltip.add(Component.literal("Uses Bullets (or Ammo Bag)").withStyle(ChatFormatting.GRAY));
        if (stack.is(ModItems.BERETTA_93R.get())) {
            tooltip.add(Component.literal("Mode: " + getFireModeName(stack)).withStyle(ChatFormatting.YELLOW));
            tooltip.add(Component.literal("Shift + Right-Click to toggle fire mode").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
