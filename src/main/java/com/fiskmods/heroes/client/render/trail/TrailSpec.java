package com.fiskmods.heroes.client.render.trail;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Immutable runtime model matching FiskHeroes 1.7.10 {@code JsonTrail} and its aspects
 * ({@code lightning}, {@code flicker}, {@code blur}, {@code particles}).
 */
public final class TrailSpec {
    public final String id;
    public final int fade;
    public final LightningSpec lightning;
    public final FlickerSpec flicker;
    public final BlurSpec blur;
    public final ParticleSpec particles;

    public TrailSpec(String id, int fade, LightningSpec lightning, FlickerSpec flicker, BlurSpec blur, ParticleSpec particles) {
        this.id = id;
        this.fade = Math.max(1, fade);
        this.lightning = lightning;
        this.flicker = flicker;
        this.blur = blur;
        this.particles = particles;
    }

    public int getMaxFade() {
        int max = fade;
        if (particles != null) {
            max = Math.max(max, particles.fade);
        }
        return Math.max(1, max);
    }

    public static int resolveColor(int baseRgb, boolean isRgb, float ageInTicks) {
        if (isRgb) {
            float hue = (ageInTicks * 0.03F) % 1.0F;
            if (hue < 0.0F) hue += 1.0F;
            return Mth.hsvToRgb(hue, 1.0F, 1.0F) & 0xFFFFFF;
        }
        return baseRgb & 0xFFFFFF;
    }

    public static final class LightningSpec {
        public final int color;
        public final boolean isRgb;
        public final int density;
        public final float differ;
        public final float opacity;

        public LightningSpec(int color, boolean isRgb, int density, float differ, float opacity) {
            this.color = color & 0xFFFFFF;
            this.isRgb = isRgb;
            this.density = Math.max(1, density);
            this.differ = differ;
            this.opacity = opacity;
        }
    }

    public static final class FlickerSpec {
        public final int color;
        public final boolean isRgb;
        public final int density;
        public final float frequency;
        public final float length;
        public final float spread;
        public final float opacity;
        public final boolean confined;

        public FlickerSpec(int color, boolean isRgb, int density, float frequency, float length, float spread, float opacity, boolean confined) {
            this.color = color & 0xFFFFFF;
            this.isRgb = isRgb;
            this.density = Math.max(1, density);
            this.frequency = frequency;
            this.length = length;
            this.spread = spread;
            this.opacity = opacity;
            this.confined = confined;
        }
    }

    public static final class BlurSpec {
        public final int color;
        public final float opacity;

        public BlurSpec(int color, float opacity) {
            this.color = color & 0xFFFFFF;
            this.opacity = opacity;
        }
    }

    public static final class ParticleSpec {
        public final ResourceLocation texture;
        public final float motion;
        public final float speed;
        public final int fade;
        public final int density;
        public final float differ;
        public final float opacity;
        public final float scale;

        public ParticleSpec(ResourceLocation texture, float motion, float speed, int fade, int density, float differ, float opacity, float scale) {
            this.texture = texture;
            this.motion = motion;
            this.speed = speed;
            this.fade = Math.max(1, fade);
            this.density = Math.max(1, density);
            this.differ = differ;
            this.opacity = opacity;
            this.scale = scale;
        }
    }
}
