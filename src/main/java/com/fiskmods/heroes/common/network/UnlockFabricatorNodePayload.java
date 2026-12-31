package com.fiskmods.heroes.common.network;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.fabricator.FabricatorNode;
import com.fiskmods.heroes.common.fabricator.FabricatorPlayerData;
import com.fiskmods.heroes.common.fabricator.FabricatorRegistry;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record UnlockFabricatorNodePayload(String nodeId) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<UnlockFabricatorNodePayload> TYPE =
            new CustomPacketPayload.Type<>(FiskHeroes.id("unlock_fabricator_node"));

    public static final StreamCodec<FriendlyByteBuf, UnlockFabricatorNodePayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> buf.writeUtf(p.nodeId(), 128),
                    buf -> new UnlockFabricatorNodePayload(buf.readUtf(128))
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(UnlockFabricatorNodePayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            if (!sp.isCreative() && !SaveSuitDrivePayload.isNearSuitDatabase(sp, 64.0)) return;
            FabricatorNode node = FabricatorRegistry.INSTANCE.getNode(payload.nodeId());
            if (node == null) return;
            FabricatorPlayerData data = sp.getData(ModAttachments.FABRICATOR_DATA);
            data.ensureAutoUnlocks();
            if (data.unlock(sp, node)) {
                sp.level().playSound(null, sp.blockPosition(), ModSounds.BLOCK_SUITDATABASE_UNLOCK.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
                ModNetworking.syncFabricatorData(sp);
            }
        });
    }
}
