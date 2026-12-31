package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.common.entity.EntityGrappleHook;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

public class ItemGrapplingGun extends Item {
    private static final String TAG_HOOK_UUID = "ActiveHookUUID";

    public ItemGrapplingGun(Properties properties) {
        super(properties);
    }

    public static boolean hasGrapplingPermission(Player player) {
        Hero hero = HeroTracker.get(player);
        return hero != null && hero.hasPermission(player, "USE_GRAPPLING_GUN");
    }

    private static UUID getActiveHookUUID(ItemStack stack) {
        CustomData cd = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = cd.copyTag();
        return tag.hasUUID(TAG_HOOK_UUID) ? tag.getUUID(TAG_HOOK_UUID) : null;
    }

    private static void setActiveHookUUID(ItemStack stack, UUID uuid) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            if (uuid != null) {
                tag.putUUID(TAG_HOOK_UUID, uuid);
            } else {
                tag.remove(TAG_HOOK_UUID);
            }
        });
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!hasGrapplingPermission(player)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.literal("You cannot use the Grappling Gun!")
                        .withStyle(ChatFormatting.RED), true);
            }
            return InteractionResultHolder.fail(stack);
        }

        if (!level.isClientSide && level instanceof ServerLevel sl) {
            UUID existingId = getActiveHookUUID(stack);
            Entity existing = existingId != null ? sl.getEntity(existingId) : null;
            if (existing instanceof EntityGrappleHook hook && hook.isAlive() && hook.getOwner() == player) {
                if (hook.getHookedEntity() != null) {
                    hook.createPairTo(player.getLookAngle(), 3.0F);
                    setActiveHookUUID(stack, null);
                    level.playSound(null, player.blockPosition(), SoundEvents.FISHING_BOBBER_THROW, SoundSource.PLAYERS, 1.0F, 1.0F);
                    return InteractionResultHolder.consume(stack);
                }
                player.startUsingItem(hand);
                return InteractionResultHolder.consume(stack);
            }

            EntityGrappleHook hook = new EntityGrappleHook(level, player);
            hook.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
            hook.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 3.0F, 0.2F);
            level.addFreshEntity(hook);
            setActiveHookUUID(stack, hook.getUUID());
            level.playSound(null, player.blockPosition(), SoundEvents.FISHING_BOBBER_THROW, SoundSource.PLAYERS, 1.0F, 1.2F);
            if (!player.getAbilities().instabuild) {
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            }
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity living, ItemStack stack, int remainingUseDuration) {
        if (!(living instanceof Player player) || level.isClientSide || !(level instanceof ServerLevel sl)) {
            return;
        }
        if (!hasGrapplingPermission(player)) {
            player.stopUsingItem();
            return;
        }
        UUID hookId = getActiveHookUUID(stack);
        if (hookId == null) {
            player.stopUsingItem();
            return;
        }
        Entity entity = sl.getEntity(hookId);
        if (!(entity instanceof EntityGrappleHook hook) || !hook.isAlive()) {
            setActiveHookUUID(stack, null);
            player.stopUsingItem();
            return;
        }

        // EntityGrappleHook.applyPull() handles reeling strictly when anchored/hooked (no mid-air infinite flight).
        int elapsed = getUseDuration(stack, living) - remainingUseDuration;
        if (hook.isAnchored() && elapsed % 8 == 0) {
            level.playSound(null, player.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE,
                    SoundSource.PLAYERS, 0.65F, 1.35F);
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity living, int timeCharged) {
        if (!level.isClientSide && level instanceof ServerLevel sl) {
            UUID hookId = getActiveHookUUID(stack);
            if (hookId != null) {
                Entity entity = sl.getEntity(hookId);
                if (entity instanceof EntityGrappleHook hook && hook.isAlive()) {
                    hook.discard();
                }
                setActiveHookUUID(stack, null);
            }
        }
        if (living instanceof Player player) {
            player.getCooldowns().addCooldown(this, 10);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Hold Right-Click: Launch and reel grappling hook").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Shift + Hold: Pull mobs toward you").withStyle(ChatFormatting.DARK_GRAY));
    }
}
