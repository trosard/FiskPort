package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.common.entity.EntityBullet;
import com.fiskmods.heroes.common.item.ModItems;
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
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.21.1 port of FiskHeroes 1.7.10 {@code fisktag:weapon}.
 * Stores its identity in {@code DataComponents.CUSTOM_DATA} under {@code "WeaponType"}
 * (e.g. {@code "sabri:mjolnir"}, {@code "jmctheroes:stormbreaker"}).
 */
public class ItemFiskTagWeapon extends Item {
    public static final String TAG_WEAPON_TYPE = "WeaponType";

    public ItemFiskTagWeapon(Properties properties) {
        super(properties);
    }

    public static String getWeaponType(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        CustomData cd = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        return cd.copyTag().getString(TAG_WEAPON_TYPE);
    }

    public static FiskTagWeaponRegistry.WeaponDef getWeaponDef(ItemStack stack) {
        String wt = getWeaponType(stack);
        return wt.isEmpty() ? null : FiskTagWeaponRegistry.INSTANCE.get(wt);
    }

    public static ItemStack create(String weaponType) {
        return create(weaponType, null, List.of());
    }

    public static ItemStack create(String weaponType, String customDisplayName, List<String> lore) {
        if (weaponType == null || weaponType.isEmpty()) return ItemStack.EMPTY;
        ItemStack stack;
        try {
            stack = new ItemStack(ModItems.FISKTAG_WEAPON.get());
        } catch (Throwable ignored) {
            return ItemStack.EMPTY;
        }
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG_WEAPON_TYPE, weaponType.trim());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        if (customDisplayName != null && !customDisplayName.isEmpty()) {
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(customDisplayName));
        }
        if (lore != null && !lore.isEmpty()) {
            List<Component> lines = new ArrayList<>();
            for (String line : lore) {
                lines.add(Component.literal(line));
            }
            stack.set(DataComponents.LORE, new ItemLore(lines));
        }
        return stack;
    }

    @Override
    public Component getName(ItemStack stack) {
        if (stack.has(DataComponents.CUSTOM_NAME)) {
            return super.getName(stack);
        }
        FiskTagWeaponRegistry.WeaponDef def = getWeaponDef(stack);
        if (def != null && def.displayName() != null && !def.displayName().isEmpty()) {
            return Component.literal(def.displayName());
        }
        String wt = getWeaponType(stack);
        if (!wt.isEmpty()) {
            return Component.literal(FiskTagWeaponRegistry.formatWeaponName(wt));
        }
        return super.getName(stack);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        FiskTagWeaponRegistry.WeaponDef def = getWeaponDef(stack);
        float bonus = def != null ? Math.max(0.0F, def.meleeAttackDamage() - 1.0F) : 6.0F;
        if (bonus > 0.0F && !attacker.level().isClientSide && attacker instanceof Player player) {
            target.hurt(player.damageSources().playerAttack(player), bonus);
        }
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        FiskTagWeaponRegistry.WeaponDef def = getWeaponDef(stack);
        if (def != null && (def.hasProjectiles() || "DOUBLE".equalsIgnoreCase(def.holdingPose()) || "DUAL".equalsIgnoreCase(def.holdingPose()))) {
            if (!level.isClientSide) {
                float dmg = Math.max(4.0F, def.damage());
                EntityBullet bullet = new EntityBullet(level, player, dmg);
                bullet.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                bullet.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 3.0F, 0.35F);
                level.addFreshEntity(bullet);
                level.playSound(null, player.blockPosition(), ModSounds.ITEM_GUN_DEAGLE_SHOOT.get(), SoundSource.PLAYERS, 0.75F, 1.0F);
            }
            player.getCooldowns().addCooldown(this, Math.max(3, def.cooldown()));
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        return super.use(level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        FiskTagWeaponRegistry.WeaponDef def = getWeaponDef(stack);
        if (def != null) {
            if (!def.hasProjectiles() || def.meleeAttackDamage() > 4.0F) {
                tooltip.add(Component.literal(String.format(java.util.Locale.ROOT, "+%.1f Attack Damage", def.meleeAttackDamage()))
                        .withStyle(ChatFormatting.BLUE));
            }
            if (def.hasProjectiles()) {
                tooltip.add(Component.literal("Right-Click to fire").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            }
        }
        if (flag.isAdvanced()) {
            String wt = getWeaponType(stack);
            if (!wt.isEmpty()) {
                tooltip.add(Component.literal("WeaponType: " + wt).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
    }
}
