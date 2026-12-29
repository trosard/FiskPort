package com.fiskmods.heroes.mixin.client;

import com.fiskmods.heroes.client.gui.DisguiseScreen;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Handles FiskHeroes player rendering adjustments:
 * <ul>
 *     <li>Swaps rendered skin texture when disguised ({@code SHAPE_SHIFTING}).</li>
 *     <li>Applies {@code fixHatLayer} scaling ({@code 0.905F}) instead of deleting hat/hair overlays.</li>
 *     <li>Hides covered vanilla outer-layer skin overlays and inner limbs during phasing/shadowform/invisibility.</li>
 * </ul>
 */
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {
    private static final float FIX_HAT_SCALE = 0.905F;
    private static final EquipmentSlot[] EQUIP_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final boolean[][] DEFAULT_SHOW = {
            {true, true, false, false, false, false, false},  // HELMET
            {false, false, true, true, true, false, false},   // CHESTPLATE
            {false, false, true, false, false, true, true},   // LEGGINGS
            {false, false, false, false, false, true, true}   // BOOTS
    };

    @Inject(method = "getTextureLocation(Lnet/minecraft/client/player/AbstractClientPlayer;)Lnet/minecraft/resources/ResourceLocation;",
            at = @At("HEAD"), cancellable = true)
    private void fiskheroes$overrideDisguiseSkin(AbstractClientPlayer player, CallbackInfoReturnable<ResourceLocation> cir) {
        if (player == null) return;
        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        String disguise = DisguiseScreen.getActiveDisguise(player, partialTick);
        if (disguise != null) {
            ResourceLocation skin = DisguiseScreen.resolveDisguiseSkin(disguise);
            if (skin != null) {
                cir.setReturnValue(skin);
            }
        }
    }

    @Inject(method = "setModelProperties", at = @At("TAIL"))
    private void fiskheroes$hideCoveredSkinOverlays(AbstractClientPlayer player, CallbackInfo ci) {
        @SuppressWarnings("unchecked")
        PlayerRenderer self = (PlayerRenderer) (Object) this;
        PlayerModel<AbstractClientPlayer> model = self.getModel();
        // Always reset hat scale first so switching suits never leaves it shrunk.
        model.hat.xScale = 1.0F;
        model.hat.yScale = 1.0F;
        model.hat.zScale = 1.0F;

        if (player.isSpectator()) return;

        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        boolean maskOpen = data.getBool("fiskheroes:mask_open") && data.getFloat("fiskheroes:mask_open_timer2") > 0.5F;
        float intangTimer = data.getInterpolatedFloat("fiskheroes:intangibility_timer", partialTick);
        float shadowTimer = data.getInterpolatedFloat("fiskheroes:shadowform_timer", partialTick);
        float invisTimer = data.getInterpolatedFloat("fiskheroes:invisibility_timer", partialTick);
        boolean disguised = DisguiseScreen.getSuitVisibilityForDisguise(player, partialTick) < 0.05F;

        boolean coverHead = false;
        boolean coverBody = false;
        boolean coverRightArm = false;
        boolean coverLeftArm = false;
        boolean coverRightLeg = false;
        boolean coverLeftLeg = false;
        boolean applyFixHat = false;
        boolean hideInnerLimbs = data.getBool("fiskheroes:invisible")
                || intangTimer > 0.01F
                || shadowTimer > 0.01F
                || invisTimer > 0.01F;

        if (!disguised) {
            for (int slotIdx = 0; slotIdx < EQUIP_SLOTS.length; slotIdx++) {
                ItemStack stack = player.getItemBySlot(EQUIP_SLOTS[slotIdx]);
                if (stack.isEmpty() || !(stack.getItem() instanceof ItemHeroArmor)) continue;
                HeroIteration iter = ItemHeroArmor.get(stack);
                if (iter == null) continue;

                HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
                if (spec != null) {
                    if (spec.fixHatLayer[slotIdx]) {
                        applyFixHat = true;
                    }
                    float op = spec.resolveOpacity(player, HeroRendererSpec.SLOT_NAMES[slotIdx], 1.0F);
                    if (op < 1.0F) {
                        hideInnerLimbs = true;
                    }
                    ResourceLocation baseTex = spec.resolveBaseTexture(player, slotIdx);
                    if (baseTex == null || op < 0.05F) {
                        continue;
                    }
                }
                boolean[] vis = spec != null ? spec.showModel[slotIdx] : DEFAULT_SHOW[slotIdx];
                if (vis[HeroRendererSpec.PART_HEAD] || vis[HeroRendererSpec.PART_HEADWEAR]) {
                    coverHead = true;
                }
                if (vis[HeroRendererSpec.PART_BODY]) {
                    coverBody = true;
                }
                if (vis[HeroRendererSpec.PART_RIGHT_ARM]) {
                    coverRightArm = true;
                }
                if (vis[HeroRendererSpec.PART_LEFT_ARM]) {
                    coverLeftArm = true;
                }
                if (vis[HeroRendererSpec.PART_RIGHT_LEG]) {
                    coverRightLeg = true;
                }
                if (vis[HeroRendererSpec.PART_LEFT_LEG]) {
                    coverLeftLeg = true;
                }
            }
        }

        if (hideInnerLimbs) {
            model.head.visible = false;
            model.body.visible = false;
            model.rightArm.visible = false;
            model.leftArm.visible = false;
            model.rightLeg.visible = false;
            model.leftLeg.visible = false;
            model.hat.visible = false;
            model.jacket.visible = false;
            model.rightSleeve.visible = false;
            model.leftSleeve.visible = false;
            model.rightPants.visible = false;
            model.leftPants.visible = false;
            return;
        }

        if (disguised) {
            return;
        }

        if (applyFixHat) {
            // Keep visible here; FskModelRunner.applyFixHatPostAnim scales & centers it AFTER setupAnim/copyFrom!
            model.hat.visible = true;
        } else if (coverHead && !maskOpen) {
            model.hat.visible = false;
        }
        if (coverBody) {
            model.jacket.visible = false;
        }
        if (coverRightArm) {
            model.rightSleeve.visible = false;
        }
        if (coverLeftArm) {
            model.leftSleeve.visible = false;
        }
        if (coverRightLeg) {
            model.rightPants.visible = false;
        }
        if (coverLeftLeg) {
            model.leftPants.visible = false;
        }
    }
}
