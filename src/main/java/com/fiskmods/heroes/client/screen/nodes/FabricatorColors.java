package com.fiskmods.heroes.client.screen.nodes;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Exact 1.7.10 {@code FabricatorColors} palette plus animation curve/blending helpers.
 */
public final class FabricatorColors {
    public static final ResourceLocation WIDGETS = ResourceLocation.fromNamespaceAndPath("fiskheroes", "textures/gui/widgets.png");

    // Exact 1.7.10 FabricatorColors constants
    public static final int BG1 = 0x466B73;         // 4615027
    public static final int BG2 = 0x20282A;         // 2107434
    public static final int TEXT = 0xADF3FF;        // 11400191
    public static final int TEXTBG = 0x466B73;      // 4615027
    public static final int CRIT_COMPLETE = 0x31E84A; // 3270730
    public static final int CRIT_INCOMPLETE = 0x88999E;

    public static final int BUTTONHL = 0xADF3FF;    // 11400191
    public static final int BUTTON = 0xADF3FF;      // 11400191
    public static final int BUTTONH = 0x466B73;     // 4615027
    public static final int BUTTON_LKD_0 = 0x466B73;// 4615027
    public static final int BUTTON_LKD_1 = 0x20282A;// 2107434
    public static final int BUTTON_NAV = 0x466B73;  // 4615027
    public static final int BUTTON_NAV_LKD = 0x2E484C; // 3033164
    public static final int BUTTON_NAVH = 0xADF3FF; // 11400191

    public static final int NODE_UNL1 = 0xADF3FF;   // 11400191
    public static final int NODE_UNL2 = 0x466B73;   // 4615027
    public static final int NODE_UNL2H = 0x6BA4AD;  // 7054253
    public static final int NODE_HL1 = 0xF6DF47;    // 16179847
    public static final int NODE_HL2 = 0x635B3E;    // 6511678
    public static final int NODE_RDY1_0 = 0xA1D69A; // 10606234
    public static final int NODE_RDY1_1 = 0x477731; // 4683585
    public static final int NODE_RDY2 = 0x333F31;   // 3358513
    public static final int NODE_RDY2H = 0x71896C;  // 7440748
    public static final int NODE_LKD1 = 0x364447;   // 3556423
    public static final int NODE_LKD2 = 0x20282A;   // 2107434
    public static final int NODE_LKD2H = 0x516468;  // 5334120

    public static final int LINE_LKD = 0x364447;    // 3556423
    public static final int LINE_UNL = 0x73B1BC;    // 7581884
    public static final int LINE_RDY_0 = 0xA1D69A;  // 10606234
    public static final int LINE_RDY_1 = 0x477731;  // 4683585

    // Legacy compatibility constants (used by SuitDownloadScreen)
    public static final int SIDEBAR_BG = 0xE6141B1E;
    public static final int SIDEBAR_BORDER = 0xFF4CA8C2;

    private FabricatorColors() {}

    /**
     * Exact 1.7.10 {@code FskMath.curve(f)} easing function: smooth S-curve on [0, 1].
     */
    public static float curve(float f) {
        float c = Mth.clamp(f, 0.0F, 1.0F);
        return (Mth.sin((c * 2.0F - 1.0F) * (float) (Math.PI * 0.5)) + 1.0F) * 0.5F;
    }

    public static int blend(int c1, int c2, float t) {
        return lerp(c1, c2, t);
    }

    public static int lerp(int c1, int c2, float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        int r1 = (c1 >> 16) & 0xFF;
        int g1 = (c1 >> 8) & 0xFF;
        int b1 = c1 & 0xFF;
        int r = (int) (r1 + (((c2 >> 16) & 0xFF) - r1) * t);
        int g = (int) (g1 + (((c2 >> 8) & 0xFF) - g1) * t);
        int b = (int) (b1 + ((c2 & 0xFF) - b1) * t);
        return (r << 16) | (g << 8) | b;
    }

    public static int withAlpha(int rgb, int alpha) {
        return ((alpha & 0xFF) << 24) | (rgb & 0xFFFFFF);
    }

    public static int withAlpha(int rgb, float alpha) {
        return withAlpha(rgb, Math.round(Mth.clamp(alpha, 0.0F, 1.0F) * 255.0F));
    }
}
