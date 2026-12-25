package com.fiskmods.heroes.common.network;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.item.ItemSuitDrive;
import com.fiskmods.heroes.common.item.ModItems;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

public record SaveSuitDrivePayload(List<String> suitIds, boolean mainHand) implements CustomPacketPayload {
    public static final int MAX_SUITS = 8;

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
                        int count = Math.min(MAX_SUITS, buf.readVarInt());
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

    public static void handleServer(SaveSuitDrivePayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            InteractionHand hand = payload.mainHand() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            ItemStack stack = sp.getItemInHand(hand);
            if (!stack.is(ModItems.SUIT_DATA_DRIVE.get())) {
                stack = sp.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
                if (!stack.is(ModItems.SUIT_DATA_DRIVE.get())) return;
            }
            List<String> clamped = payload.suitIds().size() > MAX_SUITS
                    ? payload.suitIds().subList(0, MAX_SUITS)
                    : payload.suitIds();
            ItemSuitDrive.setSuits(stack, clamped, 0);
            sp.inventoryMenu.broadcastChanges();
            sp.level().playSound(null, sp.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.6F, 1.4F);
        });
    }
}
