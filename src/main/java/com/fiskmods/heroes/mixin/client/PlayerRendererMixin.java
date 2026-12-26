package com.fiskmods.heroes.mixin.client;

import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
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

import java.util.Locale;

/**
 * Hides vanilla player outer-layer skin overlays (hat, jacket, sleeves, pants) on body parts
 * covered by a FiskHeroes suit so the player's skin never pokes through hero helmets or armor.
 */
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {
    private static final EquipmentSlot[] EQUIP_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final boolean[][] DEFAULT_SHOW = {
            {true, true, false, false, false, false, false},  // HELMET
            {false, false, true, true, true, false, false},   // CHESTPLATE
            {false, false, true, false, false, true, true},   // LEGGINGS
            {false, false, false, false, false, true, true}   // BOOTS
    };

    @Inject(method = "setModelProperties", at = @At("TAIL"))
    private void fiskheroes$hideCoveredSkinOverlays(AbstractClientPlayer player, CallbackInfo ci) {
        if (player.isSpectator()) return;

        @SuppressWarnings("unchecked")
        PlayerRenderer self = (PlayerRenderer) (Object) this;
        PlayerModel<AbstractClientPlayer> model = self.getModel();

        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        boolean maskOpen = data.getBool("fiskheroes:mask_open") && data.getFloat("fiskheroes:mask_open_timer2") > 0.5F;

        boolean coverHead = false;
        boolean coverBody = false;
        boolean coverRightArm = false;
        boolean coverLeftArm = false;
        boolean coverRightLeg = false;
        boolean coverLeftLeg = false;
        boolean hideInnerLimbs = data.getBool("fiskheroes:invisible")
                || data.getFloat("fiskheroes:shadowform_timer") >= 1.0F;

        for (int slotIdx = 0; slotIdx < EQUIP_SLOTS.length; slotIdx++) {
            ItemStack stack = player.getItemBySlot(EQUIP_SLOTS[slotIdx]);
            if (stack.isEmpty() || !(stack.getItem() instanceof ItemHeroArmor)) continue;
            HeroIteration iter = ItemHeroArmor.get(stack);
            if (iter == null) continue;

            HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
            if (spec != null) {
                float op = spec.resolveOpacity(player, HeroRendererSpec.SLOT_NAMES[slotIdx], 1.0F);
                if (op < 1.0F) {
                    hideInnerLimbs = true;
                }
                ResourceLocation baseTex = spec.resolveBaseTexture(player, slotIdx);
                if (baseTex == null || op < 0.05F
                        || baseTex.getPath().toLowerCase(Locale.ROOT).contains("reactor")) {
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

        if (coverHead && !maskOpen) {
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
