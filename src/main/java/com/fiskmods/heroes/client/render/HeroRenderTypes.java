package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.FiskHeroes;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Function;

/**
 * Alpha-respecting emissive {@link RenderType} definitions for FiskHeroes 1.21.1.
 * <p>
 * Vanilla {@link RenderType#eyes(ResourceLocation)} uses {@code ADDITIVE_TRANSPARENCY}
 * ({@code GL_ONE, GL_ONE}) without premultiplying vertex alpha, which causes fading
 * emissive layers (Iron Man metal heat, fading masks, low-opacity visor lights) to
 * render at full brightness. These types use {@code TRANSLUCENT_TRANSPARENCY} with
 * matching {@link VertexFormat} / shader pairs so NeoForge 1.21.1 never throws a
 * shader/format mismatch.
 */
public final class HeroRenderTypes extends RenderType {
    private static volatile ResourceLocation whiteTextureId;
    private static volatile RenderType solidColorEqualDepth;
    private static volatile RenderType solidColorLequalDepth;

    private static final Function<ResourceLocation, RenderType> EMISSIVE_TRANSLUCENT = Util.memoize(tex ->
            RenderType.create(
                    "fiskheroes_emissive_translucent",
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    1536,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(tex, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(NO_LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            )
    );

    private static final Function<ResourceLocation, RenderType> EMISSIVE_ADDITIVE = Util.memoize(tex ->
            RenderType.create(
                    "fiskheroes_emissive_additive",
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    1536,
                    false,
                    false,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_EYES_SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(tex, false, false))
                            .setTransparencyState(ADDITIVE_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(NO_LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            )
    );

    private static final RenderType EMISSIVE_COLOR_QUADS = RenderType.create(
            "fiskheroes_emissive_color_quads",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            1536,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)
    );

    private static final RenderType EMISSIVE_ADDITIVE_COLOR_QUADS = RenderType.create(
            "fiskheroes_emissive_additive_color_quads",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            1536,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)
    );

    private HeroRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize,
                            boolean affectsCrumbling, boolean sortOnUpload, Runnable setup, Runnable clear) {
        super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setup, clear);
    }

    /**
     * Fullbright, unculled, alpha-blended emissive entity pass.
     * Vertex format: {@link DefaultVertexFormat#NEW_ENTITY} (matches {@code RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER}).
     */
    public static RenderType emissiveTranslucent(ResourceLocation texture) {
        return EMISSIVE_TRANSLUCENT.apply(texture);
    }

    /**
     * Fullbright, unculled, additive emissive entity pass.
     * Callers MUST premultiply RGB by alpha via {@link #premultiplyColor(int)}.
     * Vertex format: {@link DefaultVertexFormat#NEW_ENTITY} (matches {@code RENDERTYPE_EYES_SHADER}).
     */
    public static RenderType emissiveAdditive(ResourceLocation texture) {
        return EMISSIVE_ADDITIVE.apply(texture);
    }

    /**
     * Untextured solid-color emissive overlay using a lazily-created 1x1 white {@link DynamicTexture}
     * with {@code EQUAL_DEPTH_TEST} (1.7.10 {@code HeroEffectGlowerlay} parity).
     * Vertex format: {@link DefaultVertexFormat#NEW_ENTITY} (matches {@code RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER}).
     */
    public static RenderType emissiveSolidColor() {
        RenderType rt = solidColorEqualDepth;
        if (rt == null) {
            ResourceLocation tex = getOrCreateWhiteTexture();
            rt = RenderType.create(
                    "fiskheroes_emissive_solid_color",
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    1536,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(tex, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setDepthTestState(EQUAL_DEPTH_TEST)
                            .setCullState(NO_CULL)
                            .setLightmapState(NO_LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            );
            solidColorEqualDepth = rt;
        }
        return rt;
    }

    /**
     * Variant of {@link #emissiveSolidColor()} with {@code LEQUAL_DEPTH_TEST} for inflated/overlay geometry.
     * Vertex format: {@link DefaultVertexFormat#NEW_ENTITY} (matches {@code RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER}).
     */
    public static RenderType emissiveSolidColorLequal() {
        RenderType rt = solidColorLequalDepth;
        if (rt == null) {
            ResourceLocation tex = getOrCreateWhiteTexture();
            rt = RenderType.create(
                    "fiskheroes_emissive_solid_color_lequal",
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    1536,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(tex, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setCullState(NO_CULL)
                            .setLightmapState(NO_LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            );
            solidColorLequalDepth = rt;
        }
        return rt;
    }

    /**
     * Untextured fullbright translucent quads (for {@code fiskheroes:lines} and fallback cones).
     * Vertex format: {@link DefaultVertexFormat#POSITION_COLOR} (matches {@code RENDERTYPE_LIGHTNING_SHADER}).
     */
    public static RenderType emissiveColorQuads() {
        return EMISSIVE_COLOR_QUADS;
    }

    /**
     * Untextured fullbright additive quads ({@code GL_SRC_ALPHA, GL_ONE}) matching 1.7.10
     * {@code BeamRendererLightning} / {@code BeamRendererLine} blending without double-premultiplication.
     * Vertex format: {@link DefaultVertexFormat#POSITION_COLOR} (matches {@code RENDERTYPE_LIGHTNING_SHADER}).
     */
    public static RenderType emissiveAdditiveColorQuads() {
        return EMISSIVE_ADDITIVE_COLOR_QUADS;
    }

    /**
     * Premultiplies RGB channels by alpha for any additive pass using {@code GL_ONE, GL_ONE}.
     */
    public static int premultiplyColor(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = ((argb >>> 16) & 0xFF) * a / 255;
        int g = ((argb >>> 8) & 0xFF) * a / 255;
        int b = (argb & 0xFF) * a / 255;
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static ResourceLocation getOrCreateWhiteTexture() {
        ResourceLocation id = whiteTextureId;
        if (id != null) return id;
        synchronized (HeroRenderTypes.class) {
            if (whiteTextureId != null) return whiteTextureId;
            ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(FiskHeroes.MODID, "dynamic/white_1x1");
            NativeImage img = new NativeImage(1, 1, false);
            img.setPixelRGBA(0, 0, 0xFFFFFFFF);
            DynamicTexture dyn = new DynamicTexture(img);
            Minecraft.getInstance().getTextureManager().register(rl, dyn);
            whiteTextureId = rl;
            return rl;
        }
    }
}
