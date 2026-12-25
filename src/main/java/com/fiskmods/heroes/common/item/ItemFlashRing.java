package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Flash Ring: right-click to store your currently worn superhero suit inside the ring,
 * or deploy the stored suit directly onto your armor slots!
 */
public class ItemFlashRing extends Item {
    public ItemFlashRing(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack ring = player.getItemInHand(hand);
        if (!level.isClientSide) {
            String stored = ring.get(ModDataComponents.STORED_HERO.get());
            HeroIteration worn = HeroTracker.iter(player);

            if (stored == null || stored.isEmpty()) {
                if (worn != null) {
                    ring.set(ModDataComponents.STORED_HERO.get(), worn.getName());
                    for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                        ItemStack armor = player.getItemBySlot(slot);
                        if (armor.getItem() instanceof com.fiskmods.heroes.common.hero.ItemHeroArmor) {
                            player.setItemSlot(slot, ItemStack.EMPTY);
                        }
                    }
                    level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.7F, 1.4F);
                    player.displayClientMessage(Component.literal("Stored suit: " + worn.getDisplayName()).withStyle(ChatFormatting.YELLOW), true);
                    return InteractionResultHolder.sidedSuccess(ring, false);
                }
            } else {
                HeroIteration storedIter = HeroIteration.lookup(stored);
                if (storedIter != null) {
                    boolean canDeploy = true;
                    EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
                    for (int i = 0; i < 4; i++) {
                        if (storedIter.hero.hasPieceOfSet(i) && !player.getItemBySlot(slots[i]).isEmpty()) {
                            canDeploy = false;
                            break;
                        }
                    }
                    if (canDeploy) {
                        for (int i = 0; i < 4; i++) {
                            ItemStack piece = storedIter.createArmor(i);
                            if (!piece.isEmpty()) {
                                player.setItemSlot(slots[i], piece);
                            }
                        }
                        ring.remove(ModDataComponents.STORED_HERO.get());
                        level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_GENERIC.value(), SoundSource.PLAYERS, 1.0F, 1.2F);
                        player.displayClientMessage(Component.literal("Equipped suit: " + storedIter.getDisplayName()).withStyle(ChatFormatting.GREEN), true);
                        return InteractionResultHolder.sidedSuccess(ring, false);
                    } else {
                        player.displayClientMessage(Component.literal("Armor slots must be empty to deploy suit!").withStyle(ChatFormatting.RED), true);
                    }
                }
            }
        }
        return InteractionResultHolder.pass(ring);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String stored = stack.get(ModDataComponents.STORED_HERO.get());
        if (stored != null && !stored.isEmpty()) {
            HeroIteration iter = HeroIteration.lookup(stored);
            tooltip.add(Component.literal("Stored: " + (iter != null ? iter.getDisplayName() : stored)).withStyle(ChatFormatting.GOLD));
        } else {
            tooltip.add(Component.literal("Right-click while wearing a full suit to store it").withStyle(ChatFormatting.GRAY));
        }
    }
}
