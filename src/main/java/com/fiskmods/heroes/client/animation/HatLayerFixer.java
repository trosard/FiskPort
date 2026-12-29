package com.fiskmods.heroes.client.animation;

import com.fiskmods.heroes.client.gui.DisguiseScreen;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

/**
 * Client-only post-animation {@code fixHatLayer} adjuster (kept separate from {@link FskModelRunner}
 * so dedicated servers never touch {@link AbstractClientPlayer} during {@code FskAnimationRegistry.loadAll()}).
 */
public final class HatLayerFixer {
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
    };
    private static final float FIX_HAT_SCALE = 0.898F;

    private HatLayerFixer() {}

    /**
     * Applies 1.7.10 {@code fixHatLayer} flattening AFTER {@code HumanoidModel#setupAnim} and FSK animations
     * (because both call {@code model.hat.copyFrom(model.head)}, resetting scales back to 1.0F).
     */
    public static void applyFixHatPostAnim(HumanoidModel<?> model, LivingEntity entity) {
        model.hat.xScale = 1.0F;
        model.hat.yScale = 1.0F;
        model.hat.zScale = 1.0F;
        if (!(entity instanceof AbstractClientPlayer player) || player.isSpectator()) {
            return;
        }
        float partialTick = JSEntity.getRenderPartialTick();
        if (DisguiseScreen.getSuitVisibilityForDisguise(player, partialTick) < 0.05F) {
            return;
        }
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        boolean maskOpen = data.getBool("fiskheroes:mask_open") && data.getFloat("fiskheroes:mask_open_timer2") > 0.5F;
        boolean apply = false;
        for (int slotIdx = 0; slotIdx < ARMOR_SLOTS.length; slotIdx++) {
            ItemStack stack = player.getItemBySlot(ARMOR_SLOTS[slotIdx]);
            if (stack.isEmpty() || !(stack.getItem() instanceof ItemHeroArmor)) continue;
            HeroIteration iter = ItemHeroArmor.get(stack);
            if (iter == null) continue;
            HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
            if (spec != null && spec.fixHatLayer[slotIdx]) {
                if (slotIdx > 0 || !maskOpen) {
                    apply = true;
                    break;
                }
            }
        }
        if (apply) {
            float s = FIX_HAT_SCALE;
            model.hat.xScale = s;
            model.hat.yScale = s;
            model.hat.zScale = s;
            Vector3f off = new Vector3f(0.0F, -4.0F * (1.0F - s), 0.0F)
                    .rotateX(model.hat.xRot)
                    .rotateY(model.hat.yRot)
                    .rotateZ(model.hat.zRot);
            model.hat.x += off.x;
            model.hat.y += off.y;
            model.hat.z += off.z;
        }
    }
}
