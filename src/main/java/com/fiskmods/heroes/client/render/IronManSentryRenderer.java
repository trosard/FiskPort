package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.common.entity.EntityIronManSentry;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

public class IronManSentryRenderer extends HumanoidMobRenderer<EntityIronManSentry, HumanoidModel<EntityIronManSentry>> {
    private static final ResourceLocation BASE_TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");

    public IronManSentryRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        addLayer(new HeroSuitLayer<>(this));
    }

    @Override
    public ResourceLocation getTextureLocation(EntityIronManSentry entity) {
        return BASE_TEXTURE;
    }
}
