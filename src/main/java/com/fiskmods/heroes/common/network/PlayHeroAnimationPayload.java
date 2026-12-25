package com.fiskmods.heroes.common.network;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.animation.HeroAnimationState;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record PlayHeroAnimationPayload(int entityId, String animKey, int maxTicks, String nextAnimKey, int nextMaxTicks) implements CustomPacketPayload {
    public static final Type<PlayHeroAnimationPayload> TYPE = new Type<>(FiskHeroes.id("play_hero_animation"));

    public static final StreamCodec<ByteBuf, PlayHeroAnimationPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, PlayHeroAnimationPayload::entityId,
            ByteBufCodecs.STRING_UTF8, PlayHeroAnimationPayload::animKey,
            ByteBufCodecs.VAR_INT, PlayHeroAnimationPayload::maxTicks,
            ByteBufCodecs.STRING_UTF8, PlayHeroAnimationPayload::nextAnimKey,
            ByteBufCodecs.VAR_INT, PlayHeroAnimationPayload::nextMaxTicks,
            PlayHeroAnimationPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(PlayHeroAnimationPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> HeroAnimationState.playFromPacket(
                payload.entityId(), payload.animKey(), payload.maxTicks(),
                payload.nextAnimKey(), payload.nextMaxTicks()
        ));
    }
}
