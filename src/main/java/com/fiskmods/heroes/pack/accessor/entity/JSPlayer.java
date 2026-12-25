package com.fiskmods.heroes.pack.accessor.entity;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

public class JSPlayer extends JSEntity {
    public static final JSPlayer NULL = new JSPlayer(null);
    private final Player player;

    public JSPlayer(Player player) {
        super(player);
        this.player = player;
    }

    public static JSPlayer wrapPlayer(Player player) {
        return player != null ? new JSPlayer(player) : NULL;
    }

    @Override
    public String type() { return "PLAYER"; }

    @Override
    public String getEntityName() { return "Player"; }

    public boolean isCreativeMode() { return player != null && player.getAbilities().instabuild; }
    public int getFoodLevel() { return player != null ? player.getFoodData().getFoodLevel() : 0; }
    public float getFoodSaturation() { return player != null ? player.getFoodData().getSaturationLevel() : 0.0F; }
    public int getExperience() { return player != null ? player.totalExperience : 0; }
    public int getExperienceLevel() { return player != null ? player.experienceLevel : 0; }
    public boolean isUsingItem() { return player != null && player.isUsingItem(); }
    public boolean isBlocking() { return player != null && player.isBlocking(); }
    public boolean isInControlPoint() { return false; }

    public void addChatMessage(Object obj) {
        if (player != null) {
            player.sendSystemMessage(Component.literal(String.valueOf(obj)));
        }
    }
}
