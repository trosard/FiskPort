package com.fiskmods.heroes.client.screen.nodes;

import net.minecraft.util.Mth;

/**
 * Exact 1.7.10 {@code GuiParticle} used for unlock shockwaves and flying objective icons.
 */
public class GuiParticle {
    public final int index;
    private final int maxTimer;
    private int timer;

    public GuiParticle(int index, int maxTimer) {
        this.index = index;
        this.maxTimer = Math.max(1, maxTimer);
    }

    public boolean update() {
        return ++this.timer > this.maxTimer;
    }

    public float getTimer(float partialTicks) {
        return Mth.clamp((this.timer + partialTicks - 1.0F) / this.maxTimer, 0.0F, 1.0F);
    }
}
