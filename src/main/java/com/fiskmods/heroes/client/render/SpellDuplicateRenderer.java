package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.common.entity.EntitySpellDuplicate;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Renders mystical mirror-image Spell Duplicates using {@link PlayerModel} so {@link HeroSuitLayer}
 * displays the caster's full superhero suit.
 */
public class SpellDuplicateRenderer extends HumanoidMobRenderer<EntitySpellDuplicate, PlayerModel<EntitySpellDuplicate>> {
    private static final ResourceLocation BASE_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");

    public SpellDuplicateRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        addLayer(new HeroSuitLayer<>(this));
    }

    @Override
    public ResourceLocation getTextureLocation(EntitySpellDuplicate entity) {
        return BASE_TEXTURE;
    }
}
