package com.fiskmods.heroes.common.network;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.blockentity.SuitDatabaseBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SuitDatabaseStatePayload(BlockPos pos, boolean open) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SuitDatabaseStatePayload> TYPE =
            new CustomPacketPayload.Type<>(FiskHeroes.id("suit_database_state"));

    public static final StreamCodec<FriendlyByteBuf, SuitDatabaseStatePayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeBlockPos(p.pos());
                        buf.writeBoolean(p.open());
                    },
                    buf -> new SuitDatabaseStatePayload(buf.readBlockPos(), buf.readBoolean())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(SuitDatabaseStatePayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            if (!sp.level().isLoaded(payload.pos())) return;
            if (sp.level().getBlockEntity(payload.pos()) instanceof SuitDatabaseBlockEntity be) {
                if (payload.open()) {
                    double cx = payload.pos().getX() + 0.5;
                    double cy = payload.pos().getY() + 0.5;
                    double cz = payload.pos().getZ() + 0.5;
                    if (sp.distanceToSqr(cx, cy, cz) <= 100.0) {
                        be.addUser(sp.getUUID());
                    }
                } else {
                    be.removeUser(sp.getUUID());
                }
            }
        });
    }
}
