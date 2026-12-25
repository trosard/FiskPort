package com.fiskmods.heroes.common.network;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SyncHeroDataPayload(int entityId, CompoundTag dataTag) implements CustomPacketPayload {
    public static final Type<SyncHeroDataPayload> TYPE = new Type<>(FiskHeroes.id("sync_hero_data"));

    public static final StreamCodec<ByteBuf, SyncHeroDataPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SyncHeroDataPayload::entityId,
            ByteBufCodecs.COMPOUND_TAG, SyncHeroDataPayload::dataTag,
            SyncHeroDataPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(SyncHeroDataPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                Entity e = mc.level.getEntity(payload.entityId());
                if (e != null) {
                    HeroEntityData data = e.getData(ModAttachments.HERO_DATA);
                    data.fromTag(payload.dataTag());
                    data.clearDirty();
                }
            }
        });
    }
}
