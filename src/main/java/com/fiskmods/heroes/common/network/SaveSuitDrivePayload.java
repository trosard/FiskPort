package com.fiskmods.heroes.common.network;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.fabricator.FabricatorPlayerData;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.item.ItemSuitDrive;
import com.fiskmods.heroes.common.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

public record SaveSuitDrivePayload(List<String> suitIds, boolean mainHand) implements CustomPacketPayload {
    public static final int MAX_SUITS = 8;
    private static final double MAX_DATABASE_DIST_SQ = 64.0;

    public static final CustomPacketPayload.Type<SaveSuitDrivePayload> TYPE =
            new CustomPacketPayload.Type<>(FiskHeroes.id("save_suit_drive"));

    public static final StreamCodec<FriendlyByteBuf, SaveSuitDrivePayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        int count = Math.min(MAX_SUITS, p.suitIds().size());
                        buf.writeVarInt(count);
                        for (int i = 0; i < count; i++) {
                            buf.writeUtf(p.suitIds().get(i), 128);
                        }
                        buf.writeBoolean(p.mainHand());
                    },
                    buf -> {
                        int count = Math.max(0, Math.min(MAX_SUITS, buf.readVarInt()));
                        List<String> list = new ArrayList<>(count);
                        for (int i = 0; i < count; i++) {
                            list.add(buf.readUtf(128));
                        }
                        return new SaveSuitDrivePayload(list, buf.readBoolean());
                    }
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static boolean isNearSuitDatabase(ServerPlayer player, double maxDistSq) {
        BlockPos center = player.blockPosition();
        int r = (int) Math.ceil(Math.sqrt(maxDistSq));
        Level level = player.level();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    int x = center.getX() + dx;
                    int y = center.getY() + dy;
                    int z = center.getZ() + dz;
                    if (player.distanceToSqr(x + 0.5, y + 0.5, z + 0.5) <= maxDistSq) {
                        cursor.set(x, y, z);
                        if (level.isLoaded(cursor) && level.getBlockState(cursor).is(ModBlocks.SUIT_DATABASE.get())) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    public static void handleServer(SaveSuitDrivePayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            InteractionHand hand = payload.mainHand() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            ItemStack stack = sp.getItemInHand(hand);
            if (!stack.is(ModItems.SUIT_DATA_DRIVE.get())) {
                stack = sp.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
                if (!stack.is(ModItems.SUIT_DATA_DRIVE.get())) return;
            }
            boolean creative = sp.isCreative();
            if (!creative && !isNearSuitDatabase(sp, MAX_DATABASE_DIST_SQ)) {
                return;
            }

            FabricatorPlayerData data = creative ? null : sp.getData(ModAttachments.FABRICATOR_DATA);
            if (data != null) {
                data.ensureAutoUnlocks();
            }

            List<String> validated = new ArrayList<>(Math.min(MAX_SUITS, payload.suitIds().size()));
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (String rawId : payload.suitIds()) {
                if (validated.size() >= MAX_SUITS) break;
                Hero hero = HeroRegistry.INSTANCE.getHero(rawId);
                if (hero == null) continue;
                if (!creative && !data.isSuitUnlocked(hero)) continue;
                if (seen.add(hero.getName())) {
                    validated.add(hero.getName());
                }
            }

            ItemSuitDrive.setSuits(stack, validated, 0);
            sp.inventoryMenu.broadcastChanges();
            sp.level().playSound(null, sp.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.6F, 1.4F);
        });
    }
}
