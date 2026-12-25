package com.fiskmods.heroes.client.sound;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

public final class HeroSoundClientHandler {
    private HeroSoundClientHandler() {}

    public static void play(int entityId, String soundEventId, boolean isBeam) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity entity = mc.level.getEntity(entityId);
        if (entity == null) return;
        HeroSoundRegistry.SoundSpec spec = HeroSoundRegistry.INSTANCE.get(soundEventId);
        if (spec != null) {
            if (!spec.loop && spec.overrideFunc == null && !spec.condition.test(entity)) {
                return;
            }
            HeroMovingSound.playOrRefresh(entity, spec, isBeam);
        }
    }
}
