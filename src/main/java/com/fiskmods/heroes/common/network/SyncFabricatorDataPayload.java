package com.fiskmods.heroes.common.network;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.data.ModAttachments;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SyncFabricatorDataPayload(CompoundTag data) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SyncFabricatorDataPayload> TYPE =
            new CustomPacketPayload.Type<>(FiskHeroes.id("sync_fabricator_data"));

    public static final StreamCodec<FriendlyByteBuf, SyncFabricatorDataPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> buf.writeNbt(p.data()),
                    buf -> {
                        CompoundTag tag = buf.readNbt();
                        return new SyncFabricatorDataPayload(tag != null ? tag : new CompoundTag());
                    }
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(SyncFabricatorDataPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            Player player = ctx.player();
            if (player != null) {
                player.getData(ModAttachments.FABRICATOR_DATA).fromTag(payload.data());
            }
        });
    }
}
