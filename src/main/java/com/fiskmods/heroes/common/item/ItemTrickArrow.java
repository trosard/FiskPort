package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.common.entity.EntityTrickArrow;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 1.21.1 port of FiskHeroes 1.7.10 {@code ItemTrickArrow} supporting all 28 arrow types
 * and potion-filled Vial Arrows.
 */
public class ItemTrickArrow extends ArrowItem {
    public ItemTrickArrow(Properties properties) {
        super(properties);
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        return TrickArrowType.fromStack(stack).translationKey();
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        if (TrickArrowType.fromStack(stack) == TrickArrowType.VIAL) {
            PotionContents pc = stack.get(DataComponents.POTION_CONTENTS);
            if (pc != null && pc.hasEffects()) {
                return true;
            }
        }
        return super.isFoil(stack);
    }

    @Override
    public AbstractArrow createArrow(Level level, ItemStack ammo, LivingEntity shooter, ItemStack weapon) {
        TrickArrowType type = TrickArrowType.fromStack(ammo);
        return new EntityTrickArrow(level, shooter, ammo.copyWithCount(1), type);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (TrickArrowType.fromStack(stack) == TrickArrowType.VIAL) {
            PotionContents pc = stack.get(DataComponents.POTION_CONTENTS);
            if (pc != null) {
                pc.addPotionTooltip(tooltip::add, 1.0F, context.tickRate());
            }
        }
    }
}
