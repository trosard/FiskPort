package com.fiskmods.heroes.common.network;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record DisguisePayload(String username) implements CustomPacketPayload {
    public static final Type<DisguisePayload> TYPE = new Type<>(FiskHeroes.id("disguise"));

    public static final StreamCodec<ByteBuf, DisguisePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(32), DisguisePayload::username,
            DisguisePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(DisguisePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            Hero hero = HeroTracker.get(player);
            if (hero == null || !hero.hasEnabledModifier(player, Modifier.SHAPE_SHIFTING)) return;

            String name = payload.username() == null ? "" : payload.username().trim();
            if (name.length() > 16) name = name.substring(0, 16);

            HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
            String current = data.getRaw("fiskheroes:disguise") instanceof String s ? s : "";
            String target = name.isEmpty() ? null : name;

            if ((target == null && current.isEmpty()) || (target != null && target.equals(current))) {
                return;
            }
            data.set("fiskheroes:shape_shifting_from", current.isEmpty() ? null : current);
            data.set("fiskheroes:shape_shifting_to", target);
            data.set("fiskheroes:disguise", target);
            data.setBool("fiskheroes:shape_shifting", true);
            data.setFloat("fiskheroes:shape_shift_timer", 0.0F);
            ModNetworking.syncToTracking(player);

            if (target == null) {
                player.displayClientMessage(Component.literal("Disguise cleared"), true);
            } else {
                player.displayClientMessage(Component.literal("Shape-shifting into: " + target), true);
            }
        });
    }
}
