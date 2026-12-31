package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.entity.EntityBullet;
import com.fiskmods.heroes.common.entity.EntityEnergyBolt;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 1.21.1 port of FiskHeroes 1.7.10 {@code fisktag:weapon}.
 * Stores its identity in {@code DataComponents.CUSTOM_DATA} under {@code "WeaponType"}
 * (e.g. {@code "sabri:mjolnir"}, {@code "jmctheroes:stormbreaker"}).
 */
public class ItemFiskTagWeapon extends Item {
    public static final String TAG_WEAPON_TYPE = "WeaponType";
    public static final String TAG_AMMO = "Ammo";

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

    public static int getAmmo(ItemStack stack, FiskTagWeaponRegistry.WeaponDef def) {
        int max = def != null ? def.maxAmmo() : 12;
        if (stack == null || stack.isEmpty()) return max;
        CustomData cd = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = cd.copyTag();
        return tag.contains(TAG_AMMO) ? Math.max(0, tag.getInt(TAG_AMMO)) : max;
    }

    public static void setAmmo(ItemStack stack, int ammo) {
        if (stack == null || stack.isEmpty()) return;
        int clamped = Math.max(0, ammo);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(TAG_AMMO, clamped));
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
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        FiskTagWeaponRegistry.WeaponDef def = getWeaponDef(stack);
        double dmg = def != null ? Math.max(0.0, def.meleeAttackDamage() - 1.0) : 6.0;
        return ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, dmg, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED,
                        new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -2.4, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .build();
    }

    private static boolean isHoldingAnyScopingWeapon(Player player) {
        return isScopingCapable(player.getMainHandItem()) || isScopingCapable(player.getOffhandItem());
    }

    private static boolean isScopingCapable(ItemStack stack) {
        return ItemFirearm.isScopingWeapon(stack);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        super.inventoryTick(stack, level, entity, slotId, isSelected);
        if (!level.isClientSide && entity instanceof Player player) {
            HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
            if (data.getBool("fiskheroes:scoping") && !isHoldingAnyScopingWeapon(player)) {
                data.setBool("fiskheroes:scoping", false);
                ModNetworking.syncToTracking(player);
            }
        }
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        FiskTagWeaponRegistry.WeaponDef def = getWeaponDef(stack);
        if (def != null && def.canScope() && player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
                boolean next = !data.getBool("fiskheroes:scoping");
                data.setBool("fiskheroes:scoping", next);
                ModNetworking.syncToTracking(player);
                player.displayClientMessage(Component.literal("Scope: " + (next ? "ON" : "OFF"))
                        .withStyle(next ? ChatFormatting.AQUA : ChatFormatting.GRAY), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (def != null && def.hasProjectiles()) {
            if (def.permission() != null && !def.permission().isEmpty() && !player.isCreative()) {
                com.fiskmods.heroes.common.hero.Hero hero = com.fiskmods.heroes.common.hero.HeroTracker.get(player);
                if (hero == null || !hero.hasPermission(player, def.permission())) {
                    return InteractionResultHolder.fail(stack);
                }
            }
            int ammo = getAmmo(stack, def);
            if (!player.getAbilities().instabuild && ammo <= 0) {
                if (!level.isClientSide) {
                    level.playSound(null, player.blockPosition(), ModSounds.ITEM_GUN_CLICK.get(), SoundSource.PLAYERS, 0.8F, 1.0F);
                    player.displayClientMessage(Component.literal("Press R to reload").withStyle(ChatFormatting.RED), true);
                }
                player.getCooldowns().addCooldown(this, 8);
                return InteractionResultHolder.fail(stack);
            }
            if (!level.isClientSide) {
                if (!player.getAbilities().instabuild) {
                    setAmmo(stack, ammo - 1);
                }
                String pType = def.projectileType() != null ? def.projectileType().toUpperCase(Locale.ROOT) : "BULLET";
                boolean isEnergy = "LASER".equals(pType) || "BEAM".equals(pType) || "PLASMA".equals(pType);
                int pellets = Math.max(1, def.pelletCount());
                float speed = Math.max(0.8F, def.projectileSpeed());
                float spread = Math.max(0.0F, def.spread());
                float dmg = Math.max(2.0F, def.damage());
                int energyColor = "PLASMA".equals(pType) ? 0x55FF88 : 0xFF3333;

                for (int i = 0; i < pellets; i++) {
                    if (isEnergy) {
                        EntityEnergyBolt bolt = new EntityEnergyBolt(level, player, dmg, energyColor, false);
                        bolt.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                        bolt.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, speed, spread);
                        level.addFreshEntity(bolt);
                    } else {
                        EntityBullet bullet = new EntityBullet(level, player, dmg);
                        bullet.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                        bullet.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, speed, spread);
                        level.addFreshEntity(bullet);
                    }
                }
                SoundEvent shootSnd = isEnergy ? ModSounds.ITEM_CHRONOSRIFLE_SHOOT.get() : ModSounds.ITEM_GUN_DEAGLE_SHOOT.get();
                level.playSound(null, player.blockPosition(), shootSnd, SoundSource.PLAYERS, 0.75F, 1.0F);
                HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
                data.set("fiskheroes:ticks_since_gunshot", (short) 0);
                data.setInterpolated("fiskheroes:gun_shooting_timer", 1.0F);
                data.setInterpolated("fiskheroes:recoil", 1.0F);
                data.markDirty();
                ModNetworking.syncToTracking(player);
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
            if (def.hasProjectiles()) {
                int ammo = getAmmo(stack, def);
                tooltip.add(Component.literal("Ammo: " + ammo + " / " + def.maxAmmo()).withStyle(ChatFormatting.YELLOW));
                tooltip.add(Component.literal("Right-Click to fire (R to reload)").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                if (def.canScope()) {
                    tooltip.add(Component.literal("Shift + Right-Click to toggle scope").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));
                }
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
