package com.fiskmods.heroes.common.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

import java.util.List;

/**
 * Radiant Olivine Dust: right-click a solid surface to smear a luminescent glow onto it.
 */
public class ItemRadiantOlivineDust extends Item {
    private static final DustParticleOptions RADIANT_DUST = new DustParticleOptions(new Vector3f(0.75F, 1.0F, 0.35F), 1.1F);

    public ItemRadiantOlivineDust(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        Direction face = context.getClickedFace();
        if (face == Direction.DOWN) {
            return InteractionResult.PASS;
        }
        BlockPos clickedPos = context.getClickedPos();
        BlockPos placePos = clickedPos.relative(face);
        ItemStack stack = context.getItemInHand();

        if (player != null && !player.mayUseItemAt(placePos, face, stack)) {
            return InteractionResult.FAIL;
        }

        BlockState existing = level.getBlockState(placePos);
        boolean canPlace = existing.isAir() || existing.is(Blocks.LIGHT);
        if (!canPlace) {
            return InteractionResult.PASS;
        }

        int newLightLevel = 10;
        if (existing.is(Blocks.LIGHT)) {
            int cur = existing.getValue(LightBlock.LEVEL);
            if (cur >= 15) {
                return InteractionResult.PASS;
            }
            newLightLevel = Math.min(15, cur + 3);
        }

        if (!level.isClientSide) {
            level.setBlockAndUpdate(placePos, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, newLightLevel));
            level.playSound(null, placePos, SoundEvents.GLOW_INK_SAC_USE, SoundSource.BLOCKS, 0.85F, 1.15F);
            if (level instanceof ServerLevel sl) {
                double px = placePos.getX() + 0.5 - face.getStepX() * 0.42;
                double py = placePos.getY() + 0.5 - face.getStepY() * 0.42;
                double pz = placePos.getZ() + 0.5 - face.getStepZ() * 0.42;
                sl.sendParticles(RADIANT_DUST, px, py, pz, 12, 0.25, 0.25, 0.25, 0.01);
                sl.sendParticles(ParticleTypes.GLOW, px, py, pz, 6, 0.22, 0.22, 0.22, 0.02);
            }
            if (player == null || !player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Right-Click surface: Smear radiant glow").withStyle(ChatFormatting.YELLOW));
    }
}
