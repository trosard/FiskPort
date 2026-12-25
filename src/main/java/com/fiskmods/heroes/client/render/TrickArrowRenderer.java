package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.common.entity.EntityTrickArrow;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

public class TrickArrowRenderer extends ArrowRenderer<EntityTrickArrow> {
    private static final ResourceLocation NORMAL_TEX = ResourceLocation.withDefaultNamespace("textures/entity/projectiles/arrow.png");
    private static final ResourceLocation SPECIAL_TEX = ResourceLocation.withDefaultNamespace("textures/entity/projectiles/spectral_arrow.png");

    public TrickArrowRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityTrickArrow entity) {
        return entity.getMode() == EntityTrickArrow.Mode.NORMAL ? NORMAL_TEX : SPECIAL_TEX;
    }
}
