package com.fiskmods.heroes.client.render.tile;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.model.item.FiskEquipmentModels;
import com.fiskmods.heroes.client.render.WornEquipmentLayer;
import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.item.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Renders all 15 authentic 1.7.10 3D equipment, weapon, and firearm models ported into
 * {@link FiskEquipmentModels}, with suit {@code fiskheroes:livery} resolution, emissive
 * {@code *_lights.png} overlays, and dual-wield rendering in GUI, 1st-person, and 3rd-person
 * when {@link ModDataComponents#DUAL_WIELD} is enabled.
 */
public class Equipment3DItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final Equipment3DItemRenderer INSTANCE = new Equipment3DItemRenderer();

    /** Optional holder override so 3rd-person callers can resolve exact suit livery. */
    public static final ThreadLocal<LivingEntity> CURRENT_HOLDER = new ThreadLocal<>();

    private record Entry(
            FiskEquipmentModels.Kind kind,
            String liveryKey,
            ResourceLocation tex,
            ResourceLocation lights,
            float guiScale,
            float handScale,
            float guiRotX,
            float guiRotY,
            float guiRotZ,
            float guiOffX,
            float guiOffY
    ) {}

    private static final ResourceLocation TEX_TACHYON_PROTO = FiskHeroes.id("textures/models/tachyon_device_rf.png");
    private static final ResourceLocation TEX_TACHYON_DEV = FiskHeroes.id("textures/models/tachyon_device_flash.png");
    private static final ResourceLocation TEX_TACHYON_GLOW = FiskHeroes.id("textures/models/tachyon_device_glow.png");
    private static final ResourceLocation TEX_COLD_GUN = FiskHeroes.id("textures/models/cold_gun.png");
    private static final ResourceLocation TEX_COLD_GUN_LIGHTS = FiskHeroes.id("textures/models/cold_gun_lights.png");
    private static final ResourceLocation TEX_HEAT_GUN = FiskHeroes.id("textures/models/heat_gun.png");
    private static final ResourceLocation TEX_HEAT_GUN_LIGHTS = FiskHeroes.id("textures/models/heat_gun_lights.png");
    private static final ResourceLocation TEX_RIPS_GUN = FiskHeroes.id("textures/models/rip_hunters_gun.png");
    private static final ResourceLocation TEX_RIPS_GUN_LIGHTS = FiskHeroes.id("textures/models/rip_hunters_gun_lights.png");
    private static final ResourceLocation TEX_CHRONOS = FiskHeroes.id("textures/models/chronos_rifle.png");
    private static final ResourceLocation TEX_CHRONOS_LIGHTS = FiskHeroes.id("textures/models/chronos_rifle_lights.png");
    private static final ResourceLocation TEX_GRAPPLE = FiskHeroes.id("textures/models/grappling_gun.png");
    private static final ResourceLocation TEX_DEAGLE = FiskHeroes.id("textures/models/desert_eagle.png");
    private static final ResourceLocation TEX_BERETTA = FiskHeroes.id("textures/models/beretta_93r.png");
    private static final ResourceLocation TEX_KATANA = FiskHeroes.id("textures/models/katana.png");
    private static final ResourceLocation TEX_CHOKUTO = FiskHeroes.id("textures/models/chokuto.png");
    private static final ResourceLocation TEX_SCIMITAR = FiskHeroes.id("textures/models/scimitar.png");
    private static final ResourceLocation TEX_TONFA = FiskHeroes.id("textures/models/tonfa.png");
    private static final ResourceLocation TEX_BO_STAFF = FiskHeroes.id("textures/models/bo_staff.png");
    private static final ResourceLocation TEX_SCYTHE = FiskHeroes.id("textures/models/ruptures_scythe.png");

    private Equipment3DItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    private static Entry resolve(Item item) {
        if (item == ModItems.TACHYON_PROTOTYPE.get()) {
            return new Entry(FiskEquipmentModels.Kind.TACHYON_PROTOTYPE, "TACHYON_PROTOTYPE", TEX_TACHYON_PROTO, null, 1.35F, 0.9F, -25, 45, 0, 0.0F, 0.05F);
        }
        if (item == ModItems.TACHYON_DEVICE.get()) {
            return new Entry(FiskEquipmentModels.Kind.TACHYON_DEVICE, "TACHYON_DEVICE", TEX_TACHYON_DEV, TEX_TACHYON_GLOW, 1.6F, 1.0F, -25, 45, 0, 0.0F, 0.02F);
        }
        if (item == ModItems.COLD_GUN.get()) {
            return new Entry(FiskEquipmentModels.Kind.COLD_GUN, "COLD_GUN", TEX_COLD_GUN, TEX_COLD_GUN_LIGHTS, 0.80F, 0.72F, 15, 55, 0, 0.02F, -0.04F);
        }
        if (item == ModItems.HEAT_GUN.get()) {
            return new Entry(FiskEquipmentModels.Kind.HEAT_GUN, "HEAT_GUN", TEX_HEAT_GUN, TEX_HEAT_GUN_LIGHTS, 0.85F, 0.72F, 15, 55, 0, 0.0F, -0.06F);
        }
        if (item == ModItems.RIP_HUNTERS_GUN.get()) {
            return new Entry(FiskEquipmentModels.Kind.RIP_HUNTERS_GUN, "RIP_HUNTERS_GUN", TEX_RIPS_GUN, TEX_RIPS_GUN_LIGHTS, 0.70F, 0.65F, 15, 55, 0, 0.05F, 0.05F);
        }
        if (item == ModItems.CHRONOS_RIFLE.get()) {
            return new Entry(FiskEquipmentModels.Kind.CHRONOS_RIFLE, "CHRONOS_RIFLE", TEX_CHRONOS, TEX_CHRONOS_LIGHTS, 0.56F, 0.55F, 12, -35, -30, 0.02F, -0.02F);
        }
        if (item == ModItems.GRAPPLING_GUN.get()) {
            return new Entry(FiskEquipmentModels.Kind.GRAPPLING_GUN, "GRAPPLING_GUN", TEX_GRAPPLE, null, 1.15F, 0.85F, 15, 55, 0, 0.0F, -0.05F);
        }
        if (item == ModItems.DESERT_EAGLE.get()) {
            return new Entry(FiskEquipmentModels.Kind.DESERT_EAGLE, "DESERT_EAGLE", TEX_DEAGLE, null, 1.35F, 0.95F, 12, 55, 0, 0.02F, -0.02F);
        }
        if (item == ModItems.BERETTA_93R.get()) {
            return new Entry(FiskEquipmentModels.Kind.BERETTA_93R, "BERETTA_93R", TEX_BERETTA, null, 1.28F, 0.92F, 12, 55, 0, 0.02F, -0.02F);
        }
        if (item == ModItems.KATANA.get()) {
            return new Entry(FiskEquipmentModels.Kind.KATANA, "KATANA", TEX_KATANA, null, 0.60F, 0.75F, 0, 0, 42, -0.02F, 0.04F);
        }
        if (item == ModItems.CHOKUTO.get()) {
            return new Entry(FiskEquipmentModels.Kind.CHOKUTO, "CHOKUTO", TEX_CHOKUTO, null, 0.64F, 0.78F, 0, 0, 42, -0.02F, 0.04F);
        }
        if (item == ModItems.SCIMITAR.get()) {
            return new Entry(FiskEquipmentModels.Kind.SCIMITAR, "SCIMITAR", TEX_SCIMITAR, null, 0.62F, 0.76F, 0, 0, 42, 0.02F, 0.04F);
        }
        if (item == ModItems.TACTICAL_TONFA.get()) {
            return new Entry(FiskEquipmentModels.Kind.TONFA, "TONFA", TEX_TONFA, null, 0.88F, 0.85F, 0, 90, 42, 0.02F, 0.0F);
        }
        if (item == ModItems.BO_STAFF.get()) {
            return new Entry(FiskEquipmentModels.Kind.BO_STAFF, "BO_STAFF", TEX_BO_STAFF, null, 0.56F, 0.78F, 0, 0, 42, 0.0F, 0.0F);
        }
        if (item == ModItems.RUPTURES_SCYTHE.get()) {
            return new Entry(FiskEquipmentModels.Kind.RUPTURE_SCYTHE, "RUPTURE_SCYTHE", TEX_SCYTHE, null, 0.42F, 0.68F, 0, 0, 38, 0.0F, -0.02F);
        }
        return null;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        Entry e = resolve(stack.getItem());
        if (e == null) return;
        FiskEquipmentModels.BuiltModel model = FiskEquipmentModels.get(e.kind);
        boolean dual = Boolean.TRUE.equals(stack.get(ModDataComponents.DUAL_WIELD.get()));
        int light = ctx == ItemDisplayContext.GUI ? LightTexture.FULL_BRIGHT : packedLight;

        LivingEntity holder = resolveHolder(stack, ctx);
        ResourceLocation tex = WornEquipmentLayer.resolveEquipmentLivery(holder, e.liveryKey, e.tex);
        boolean flipTonfa = e.kind == FiskEquipmentModels.Kind.TONFA
                && holder != null
                && (ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                    || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                    || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                    || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND)
                && holder.getData(ModAttachments.HERO_DATA).getBool("fiskheroes:tonfa_state");

        if (dual && ctx == ItemDisplayContext.GUI) {
            poseStack.pushPose();
            poseStack.translate(-0.14F, 0.05F, -0.05F);
            renderSingle(poseStack, buffer, model, e, tex, ctx, light, false);
            poseStack.popPose();
            poseStack.pushPose();
            poseStack.translate(0.14F, -0.05F, 0.05F);
            renderSingle(poseStack, buffer, model, e, tex, ctx, light, false);
            poseStack.popPose();
            return;
        }

        if (dual && (ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND)) {
            // Render primary weapon in hand and mirrored twin slightly offset so dual-wield reads crisply in 1st person
            renderSingle(poseStack, buffer, model, e, tex, ctx, light, flipTonfa);
            poseStack.pushPose();
            float m = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND ? 1.0F : -1.0F;
            poseStack.translate(m * 0.92F, -0.04F, 0.02F);
            poseStack.mulPose(Axis.YP.rotationDegrees(m * -16.0F));
            renderSingle(poseStack, buffer, model, e, tex, ctx, light, flipTonfa);
            poseStack.popPose();
            return;
        }

        if (dual && (ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND)) {
            renderSingle(poseStack, buffer, model, e, tex, ctx, light, flipTonfa);
            poseStack.pushPose();
            float m = ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND ? 1.0F : -1.0F;
            // Offset across torso to render paired twin weapon in the opposite hand
            poseStack.translate(m * 0.72F, 0.0F, 0.0F);
            poseStack.mulPose(Axis.YP.rotationDegrees(m * 6.0F));
            renderSingle(poseStack, buffer, model, e, tex, ctx, light, flipTonfa);
            poseStack.popPose();
            return;
        }

        renderSingle(poseStack, buffer, model, e, tex, ctx, light, flipTonfa);
    }

    private static LivingEntity resolveHolder(ItemStack stack, ItemDisplayContext ctx) {
        LivingEntity explicit = CURRENT_HOLDER.get();
        if (explicit != null) return explicit;
        Player player = Minecraft.getInstance().player;
        if (player == null) return null;
        if (ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND) {
            return player;
        }
        if ((ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND)
                && (player.getMainHandItem() == stack || player.getOffhandItem() == stack)) {
            return player;
        }
        return null;
    }

    private static boolean isGunLike(FiskEquipmentModels.Kind kind) {
        return switch (kind) {
            case COLD_GUN, HEAT_GUN, RIP_HUNTERS_GUN, CHRONOS_RIFLE,
                 GRAPPLING_GUN, DESERT_EAGLE, BERETTA_93R, TONFA -> true;
            default -> false;
        };
    }

    private static void renderSingle(PoseStack poseStack, MultiBufferSource buffer, FiskEquipmentModels.BuiltModel model,
                                     Entry e, ResourceLocation tex, ItemDisplayContext ctx, int light, boolean flipTonfa) {
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        boolean gunLike = isGunLike(e.kind);
        switch (ctx) {
            case GUI -> {
                poseStack.translate(e.guiOffX, e.guiOffY, 0.0F);
                poseStack.mulPose(Axis.ZP.rotationDegrees(e.guiRotZ));
                poseStack.mulPose(Axis.XP.rotationDegrees(e.guiRotX));
                poseStack.mulPose(Axis.YP.rotationDegrees(e.guiRotY));
                poseStack.scale(e.guiScale, -e.guiScale, -e.guiScale);
            }
            case FIRST_PERSON_RIGHT_HAND, FIRST_PERSON_LEFT_HAND -> {
                float m = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND ? -1.0F : 1.0F;
                if (gunLike) {
                    // Gun barrels extend along -Z and top is -Y in ModelRenderer space.
                    // Scaling (-s, -s, +s) flips Y upright while preserving -Z pointing FORWARD away from the camera.
                    poseStack.translate(m * 0.08F, 0.08F, -0.16F);
                    poseStack.mulPose(Axis.YP.rotationDegrees(m * -8.0F + (flipTonfa ? 180.0F : 0.0F)));
                    poseStack.scale(-e.handScale, -e.handScale, e.handScale);
                } else {
                    poseStack.translate(m * 0.08F, 0.08F, -0.10F);
                    poseStack.mulPose(Axis.YP.rotationDegrees(m * 10.0F));
                    poseStack.scale(e.handScale, -e.handScale, -e.handScale);
                }
            }
            case THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND -> {
                if (gunLike) {
                    // In 1.21.1 ItemInHandLayer item space: +Y is forward (-Z_arm) and +Z is up (-Y_arm).
                    // XP(+84 deg) followed by scale(-s, -s, +s) aims model -Z (barrel) straight forward and -Y (top) up.
                    poseStack.translate(0.0F, 0.08F, -0.02F);
                    poseStack.mulPose(Axis.XP.rotationDegrees(84.0F));
                    if (flipTonfa) {
                        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
                    }
                    poseStack.scale(-e.handScale, -e.handScale, e.handScale);
                } else {
                    poseStack.translate(0.0F, 0.10F, -0.05F);
                    poseStack.mulPose(Axis.XP.rotationDegrees(10.0F));
                    poseStack.scale(e.handScale, -e.handScale, -e.handScale);
                }
            }
            default -> poseStack.scale(e.guiScale * 0.8F, -e.guiScale * 0.8F, -e.guiScale * 0.8F);
        }

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(tex));
        model.render(poseStack, vc, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        if (e.lights != null) {
            VertexConsumer lvc = buffer.getBuffer(RenderType.eyes(e.lights));
            model.render(poseStack, lvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        }
        poseStack.popPose();
    }
}
