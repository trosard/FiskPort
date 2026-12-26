package com.fiskmods.heroes.mixin.client;

import com.fiskmods.heroes.client.render.HeroSuitModel;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.entity.EntityIronManSentry;
import com.fiskmods.heroes.common.entity.EntitySpellDuplicate;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTextureResolver;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces vanilla 64x32 armor rendering for FiskHeroes suits:
 * <ul>
 *   <li>For entities rendered by {@code HeroSuitLayer} ({@link Player}, {@link ArmorStand},
 *       {@link EntityIronManSentry}, {@link EntitySpellDuplicate}), cancels vanilla armor cleanly.</li>
 *   <li>For other humanoid mobs (Zombies, Skeletons, Piglins, etc.), renders the 64x64 dual-layer
 *       {@link HeroSuitModel} inline so hero armor on mobs is never invisible or UV-scrambled.</li>
 * </ul>
 */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin<T extends LivingEntity, M extends HumanoidModel<T>, A extends HumanoidModel<T>> {
    @Unique
    private static final boolean[][] FISKHEROES$DEFAULT_SHOW = {
            {true, true, false, false, false, false, false},  // HELMET
            {false, false, true, true, true, false, false},   // CHESTPLATE
            {false, false, true, false, false, true, true},   // LEGGINGS
            {false, false, false, false, false, true, true}   // BOOTS
    };
    @Unique
    private static HeroSuitModel fiskheroes$mobInnerModel;
    @Unique
    private static HeroSuitModel fiskheroes$mobOuterModel;

    @Inject(method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;)V",
            at = @At("HEAD"), cancellable = true)
    private void fiskheroes$skipVanillaArmor6(PoseStack poseStack, MultiBufferSource buffer, T entity,
                                              EquipmentSlot slot, int packedLight, A model,
                                              CallbackInfo ci) {
        if (fiskheroes$handleHeroArmor(poseStack, buffer, entity, slot, packedLight, model)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void fiskheroes$skipVanillaArmor12(PoseStack poseStack, MultiBufferSource buffer, T entity,
                                               EquipmentSlot slot, int packedLight, A model,
                                               float limbSwing, float limbSwingAmount, float partialTick,
                                               float ageInTicks, float netHeadYaw, float headPitch,
                                               CallbackInfo ci) {
        if (fiskheroes$handleHeroArmor(poseStack, buffer, entity, slot, packedLight, model)) {
            ci.cancel();
        }
    }

    @Unique
    private static boolean fiskheroes$handleHeroArmor(PoseStack poseStack, MultiBufferSource buffer,
                                                      LivingEntity entity, EquipmentSlot slot,
                                                      int packedLight, HumanoidModel<?> model) {
        ItemStack stack = entity.getItemBySlot(slot);
        if (!(stack.getItem() instanceof ItemHeroArmor)) {
            return false;
        }
        // Entities with dedicated HeroSuitLayer render full effects in that layer
        if (entity instanceof Player
                || entity instanceof ArmorStand
                || entity instanceof EntityIronManSentry
                || entity instanceof EntitySpellDuplicate) {
            return true;
        }
        HeroIteration iter = ItemHeroArmor.get(stack);
        if (iter == null || model == null) {
            return false;
        }
        int slotIdx = switch (slot) {
            case HEAD -> 0;
            case CHEST -> 1;
            case LEGS -> 2;
            case FEET -> 3;
            default -> -1;
        };
        if (slotIdx < 0) return false;

        if (fiskheroes$mobInnerModel == null) {
            fiskheroes$mobInnerModel = new HeroSuitModel(0.14F, 0.50F);
            fiskheroes$mobOuterModel = new HeroSuitModel(0.22F, 0.60F);
        }

        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
        ResourceLocation baseTex = spec != null
                ? spec.resolveBaseTexture(entity, slotIdx)
                : HeroTextureResolver.resolveArmorTexture(iter, slot);
        if (baseTex == null && (spec == null || !spec.hasTextureFunc())) {
            baseTex = HeroTextureResolver.resolveArmorTexture(iter, slot);
        }
        ResourceLocation lightsTex = spec != null
                ? spec.resolveLightsTexture(entity, slotIdx)
                : HeroTextureResolver.resolveEmissiveArmorTexture(iter, slot);

        boolean[] visibility = spec != null ? spec.showModel[slotIdx] : FISKHEROES$DEFAULT_SHOW[slotIdx];
        HeroSuitModel suitModel = (slotIdx == 2) ? fiskheroes$mobInnerModel : fiskheroes$mobOuterModel;
        suitModel.copyFrom(model);
        suitModel.applyVisibility(visibility);

        if (baseTex != null) {
            VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(baseTex));
            suitModel.renderToBuffer(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        }
        if (lightsTex != null) {
            VertexConsumer lvc = buffer.getBuffer(RenderType.eyes(lightsTex));
            suitModel.renderToBuffer(poseStack, lvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        }
        return true;
    }
}
