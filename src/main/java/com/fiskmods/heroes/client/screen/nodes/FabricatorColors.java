package com.fiskmods.heroes.client.screen.nodes;

import net.minecraft.resources.ResourceLocation;

public final class FabricatorColors {
    public static final ResourceLocation WIDGETS = ResourceLocation.fromNamespaceAndPath("fiskheroes", "textures/gui/widgets.png");

    // Background / Text / UI
    public static final int BG1 = 0x466B73;
    public static final int BG2 = 0x20282A;
    public static final int TEXT = 0xADF3FF;
    public static final int CRIT_COMPLETE = 0x31E84A;
    public static final int CRIT_INCOMPLETE = 0x88999E;

    // Node states (outer rim, mid ring, inner fill)
    public static final int NODE_LOCKED_0 = 0x2C3538;
    public static final int NODE_LOCKED_1 = 0x1A2022;
    public static final int NODE_LOCKED_2 = 0x121618;

    public static final int NODE_OPEN_0 = 0x628088;
    public static final int NODE_OPEN_1 = 0x33474D;
    public static final int NODE_OPEN_2 = 0x222F33;

    public static final int NODE_RDY1_0 = 0xA1D69A;
    public static final int NODE_RDY1_1 = 0x477731;
    public static final int NODE_RDY1_2 = 0x27471C;

    public static final int NODE_RDY2_0 = 0xD2FFCB;
    public static final int NODE_RDY2_1 = 0x6FBD4D;
    public static final int NODE_RDY2_2 = 0x3E7529;

    public static final int NODE_UNLOCKED_0 = 0x7CE6FF;
    public static final int NODE_UNLOCKED_1 = 0x388AA3;
    public static final int NODE_UNLOCKED_2 = 0x1E4E5E;

    public static final int NODE_COSMIC_0 = 0xC98BFF;
    public static final int NODE_COSMIC_1 = 0x6D369E;
    public static final int NODE_COSMIC_2 = 0x3C1C59;

    public static final int SIDEBAR_BG = 0xE6141B1E;
    public static final int SIDEBAR_BORDER = 0xFF4CA8C2;

    private FabricatorColors() {}

    public static int lerp(int c1, int c2, float t) {
        t = Math.max(0.0F, Math.min(1.0F, t));
        int r = (int) (((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
        int g = (int) (((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
        int b = (int) ((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
        return (r << 16) | (g << 8) | b;
    }

    public static int withAlpha(int rgb, int alpha) {
        return ((alpha & 0xFF) << 24) | (rgb & 0xFFFFFF);
    }

    public static int withAlpha(int rgb, float alpha) {
        return withAlpha(rgb, (int) (Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F));
    }
}
