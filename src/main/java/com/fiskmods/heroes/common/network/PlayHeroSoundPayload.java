package com.fiskmods.heroes.common.network;

import com.fiskmods.heroes.FiskHeroes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.function.Consumer;

public record PlayHeroSoundPayload(int entityId, String soundEventId, boolean isBeam) implements CustomPacketPayload {
    public static Consumer<PlayHeroSoundPayload> CLIENT_HANDLER = p -> {};

    public static final Type<PlayHeroSoundPayload> TYPE = new Type<>(FiskHeroes.id("play_hero_sound"));

    public static final StreamCodec<ByteBuf, PlayHeroSoundPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, PlayHeroSoundPayload::entityId,
            ByteBufCodecs.STRING_UTF8, PlayHeroSoundPayload::soundEventId,
            ByteBufCodecs.BOOL, PlayHeroSoundPayload::isBeam,
            PlayHeroSoundPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(PlayHeroSoundPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> CLIENT_HANDLER.accept(payload));
    }
}
