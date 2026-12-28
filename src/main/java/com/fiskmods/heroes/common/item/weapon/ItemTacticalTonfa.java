package com.fiskmods.heroes.common.item.weapon;

import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.item.ItemDualSword;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.network.ModNetworking;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;

/**
 * Tactical Tonfa: supports dual-wielding, flips {@code fiskheroes:tonfa_state} on swing,
 * and is repaired with Handles.
 */
public class ItemTacticalTonfa extends ItemDualSword {
    private static final String KEY_TONFA_STATE = "fiskheroes:tonfa_state";

    public ItemTacticalTonfa(Tier tier, Properties properties) {
        super(tier, properties);
    }

    @Override
    public boolean onEntitySwing(ItemStack stack, LivingEntity entity, InteractionHand hand) {
        HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
        byte state = data.getByte(KEY_TONFA_STATE);
        int bit = (hand == InteractionHand.OFF_HAND) ? 2 : 1;
        data.setByte(KEY_TONFA_STATE, (byte) (state ^ bit));
        data.markDirty();
        if (!entity.level().isClientSide) {
            ModNetworking.syncToTracking(entity);
        }
        return false;
    }

    @Override
    public boolean isValidRepairItem(ItemStack toRepair, ItemStack repair) {
        return repair.is(ModItems.HANDLE.get());
    }
}
