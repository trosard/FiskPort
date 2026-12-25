package com.fiskmods.heroes.common.block;

import com.fiskmods.heroes.common.sound.ModSounds;
import com.fiskmods.heroes.common.world.ModDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class BlockNexusSoil extends Block {
    public BlockNexusSoil(Properties properties) {
        super(properties);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        boolean flint = stack.is(Items.FLINT_AND_STEEL);
        boolean charge = stack.is(Items.FIRE_CHARGE);
        if (!flint && !charge) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            level.playSound(null, pos, ModSounds.BLOCK_NEXUSSOIL_IGNITE.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
            if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.PORTAL,
                        pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                        32, 0.4, 0.6, 0.4, 0.25);
            }
            if (!player.getAbilities().instabuild) {
                if (flint) {
                    stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
                } else {
                    stack.shrink(1);
                }
            }
            ResourceKey<Level> target = level.dimension().equals(ModDimensions.QUANTUM_REALM)
                    ? Level.OVERWORLD
                    : ModDimensions.QUANTUM_REALM;
            ModDimensions.teleportToDimension(sp, target);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
