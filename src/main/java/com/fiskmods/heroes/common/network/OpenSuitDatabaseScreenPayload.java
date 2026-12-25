package com.fiskmods.heroes.common.network;

import com.fiskmods.heroes.FiskHeroes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.function.BiConsumer;

public record OpenSuitDatabaseScreenPayload(BlockPos pos, boolean downloadMode, boolean mainHand) implements CustomPacketPayload {
    public static BiConsumer<OpenSuitDatabaseScreenPayload, IPayloadContext> CLIENT_HANDLER = (p, c) -> {};

    public static final CustomPacketPayload.Type<OpenSuitDatabaseScreenPayload> TYPE =
            new CustomPacketPayload.Type<>(FiskHeroes.id("open_suit_database_screen"));

    public static final StreamCodec<FriendlyByteBuf, OpenSuitDatabaseScreenPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeBlockPos(p.pos());
                        buf.writeBoolean(p.downloadMode());
                        buf.writeBoolean(p.mainHand());
                    },
                    buf -> new OpenSuitDatabaseScreenPayload(buf.readBlockPos(), buf.readBoolean(), buf.readBoolean())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(OpenSuitDatabaseScreenPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> CLIENT_HANDLER.accept(payload, ctx));
    }
}
