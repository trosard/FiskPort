package com.fiskmods.heroes.common.network;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.event.HeroPowerEngine;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record AbilityActionPayload(byte actionType, int param, boolean pressed) implements CustomPacketPayload {
    public static final byte ACTION_ABILITY_KEY = 0;   // param = 1..5, pressed = true/false
    public static final byte ACTION_TOGGLE_MASK = 1;
    public static final byte ACTION_TOGGLE_FLIGHT = 2;
    public static final byte ACTION_SCROLL_ABILITY = 3; // param = +1 / -1
    public static final byte ACTION_EQUIP_WEAPON = 4;
    public static final byte ACTION_RIGHT_CLICK = 5;   // right-click hero ability trigger (repulsor/web/gadget/smash)
    public static final byte ACTION_SHIELD_BLOCK = 6;  // pressed = true while right-click blocking with hero shield
    public static final byte ACTION_WEB_RELEASE = 7;   // Space releases active web rope with slingshot (param != 0 => rappel scroll dir)
    public static final byte ACTION_CAST_SPELL = 8;    // param = SpellType.ordinalIdx
    public static final byte ACTION_SELECT_BELT = 9;   // param = gadget index or -1 to holster
    public static final byte ACTION_TOGGLE_GLIDE = 10; // midair Space toggles gliding (e.g. Kite Man)
    public static final byte ACTION_BARREL_ROLL = 11;  // param = -1 (left) or +1 (right)
    public static final byte ACTION_GUN_RELOAD = 12;   // reloads held Firearm or FiskTag weapon
    public static final byte ACTION_TOGGLE_TENTACLE_LIFT = 13; // double-tap Space toggles tentacle climbing lift

    public static final Type<AbilityActionPayload> TYPE = new Type<>(FiskHeroes.id("ability_action"));

    public static final StreamCodec<ByteBuf, AbilityActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, AbilityActionPayload::actionType,
            ByteBufCodecs.VAR_INT, AbilityActionPayload::param,
            ByteBufCodecs.BOOL, AbilityActionPayload::pressed,
            AbilityActionPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(AbilityActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                HeroPowerEngine.handleAbilityAction(player, payload.actionType(), payload.param(), payload.pressed());
            }
        });
    }
}
