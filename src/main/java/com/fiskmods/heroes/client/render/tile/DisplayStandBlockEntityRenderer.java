package com.fiskmods.heroes.client.render.tile;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.render.HeroSuitModel;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.block.BlockDisplayStand;
import com.fiskmods.heroes.common.blockentity.DisplayStandBlockEntity;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTextureResolver;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.fiskmods.heroes.common.item.ItemDisplayStand;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Renders Display Stands in-world:
 * - Mannequin matching the stand's block type (stone, glass, clay, wood, holographic)
 * - Full 64x64 {@link HeroSuitModel} armor for slots 0..3 (both base and emissive lights)
 * - Held item / weapon in slot 4 via {@link ItemRenderer#renderStatic}
 */
public class DisplayStandBlockEntityRenderer implements BlockEntityRenderer<DisplayStandBlockEntity> {
    private static final int[] RENDER_SLOT_ORDER = {2, 3, 1, 0};
    private static final EquipmentSlot[] EQUIP_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final boolean[][] DEFAULT_SHOW = {
            {true, true, false, false, false, false, false},  // HELMET
            {false, false, true, true, true, false, false},   // CHESTPLATE
            {false, false, true, false, false, true, true},   // LEGGINGS
            {false, false, false, false, false, true, true}   // BOOTS
    };

    private static final ResourceLocation DEFAULT_TEX = FiskHeroes.id("textures/models/tiles/display_stand/display_mannequin.png");
    private static final ResourceLocation GLASS_TEX = FiskHeroes.id("textures/models/tiles/display_stand/glass_display_mannequin.png");
    private static final ResourceLocation CLAY_TEX = FiskHeroes.id("textures/models/tiles/display_stand/clay_display_mannequin.png");
    private static final ResourceLocation WOOD_TEX = FiskHeroes.id("textures/models/tiles/display_stand/display_mannequin_oak.png");
    private static final ResourceLocation HOLOGRAPHIC_TEX = FiskHeroes.id("textures/block/holographic_display_stand.png");

    private static final Map<ResourceLocation, Boolean> TEX_EXISTS_CACHE = new ConcurrentHashMap<>();

    private final ItemRenderer itemRenderer;
    private final ModelPart mannequinModel;
    private final HeroSuitModel innerSuitModel;
    private final HeroSuitModel outerSuitModel;

    public DisplayStandBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
        this.mannequinModel = createMannequinModel();
        this.innerSuitModel = new HeroSuitModel(0.14F, 0.50F);
        this.outerSuitModel = new HeroSuitModel(0.22F, 0.60F);
    }

    private static ModelPart createMannequinModel() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8, 8, 8), PartPose.ZERO);
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(16, 16).addBox(-4.0F, 0.0F, -2.0F, 8, 12, 4), PartPose.ZERO);
        root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(40, 16).addBox(-3.0F, -2.0F, -2.0F, 4, 12, 4), PartPose.offset(-5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(40, 16).mirror().addBox(-1.0F, -2.0F, -2.0F, 4, 12, 4), PartPose.offset(5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(0, 16).addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4), PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(0, 16).mirror().addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4), PartPose.offset(1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("base", CubeListBuilder.create().texOffs(0, 32).addBox(-6.0F, 24.0F, -6.0F, 12, 2, 12), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }

    private static ResourceLocation resolveStandTexture(String blockPath, int variant, boolean[] translucentOut) {
        ResourceLocation candidate;
        ResourceLocation fallback = DEFAULT_TEX;
        if (blockPath.contains("holographic")) {
            candidate = HOLOGRAPHIC_TEX;
            translucentOut[0] = true;
        } else if (blockPath.contains("glass")) {
            candidate = GLASS_TEX;
            translucentOut[0] = true;
        } else if (blockPath.contains("wood")) {
            int idx = Math.max(0, Math.min(ItemDisplayStand.WOOD_NAMES.length - 1, variant));
            String wood = ItemDisplayStand.WOOD_NAMES[idx];
            candidate = FiskHeroes.id("textures/models/tiles/display_stand/display_mannequin_" + wood + ".png");
            fallback = WOOD_TEX;
            translucentOut[0] = false;
        } else if (blockPath.contains("clay")) {
            String suffix = (variant == ItemDisplayStand.UNDYED)
                    ? ""
                    : "_" + ItemDisplayStand.DYE_TEXTURE_NAMES[Math.max(0, Math.min(15, 15 - variant))];
            candidate = FiskHeroes.id("textures/models/tiles/display_stand/clay_display_mannequin" + suffix + ".png");
            fallback = CLAY_TEX;
            translucentOut[0] = false;
        } else {
            String suffix = (variant == ItemDisplayStand.UNDYED)
                    ? ""
                    : "_" + ItemDisplayStand.DYE_TEXTURE_NAMES[Math.max(0, Math.min(15, 15 - variant))];
            candidate = FiskHeroes.id("textures/models/tiles/display_stand/display_mannequin" + suffix + ".png");
            fallback = DEFAULT_TEX;
            translucentOut[0] = false;
        }
        boolean exists = TEX_EXISTS_CACHE.computeIfAbsent(candidate, rl -> {
            try {
                return Minecraft.getInstance().getResourceManager().getResource(rl).isPresent();
            } catch (Throwable ignored) {
                return false;
            }
        });
        return exists ? candidate : fallback;
    }

    private static void resetStandingPose(HeroSuitModel model) {
        model.head.setPos(0.0F, 0.0F, 0.0F);
        model.hat.setPos(0.0F, 0.0F, 0.0F);
        model.body.setPos(0.0F, 0.0F, 0.0F);
        model.jacket.setPos(0.0F, 0.0F, 0.0F);
        model.rightArm.setPos(-5.0F, 2.0F, 0.0F);
        model.rightSleeve.setPos(-5.0F, 2.0F, 0.0F);
        model.leftArm.setPos(5.0F, 2.0F, 0.0F);
        model.leftSleeve.setPos(5.0F, 2.0F, 0.0F);
        model.rightLeg.setPos(-1.9F, 12.0F, 0.0F);
        model.rightPants.setPos(-1.9F, 12.0F, 0.0F);
        model.leftLeg.setPos(1.9F, 12.0F, 0.0F);
        model.leftPants.setPos(1.9F, 12.0F, 0.0F);

        model.head.setRotation(0, 0, 0);
        model.hat.setRotation(0, 0, 0);
        model.body.setRotation(0, 0, 0);
        model.jacket.setRotation(0, 0, 0);
        model.rightArm.setRotation(0, 0, 0);
        model.rightSleeve.setRotation(0, 0, 0);
        model.leftArm.setRotation(0, 0, 0);
        model.leftSleeve.setRotation(0, 0, 0);
        model.rightLeg.setRotation(0, 0, 0);
        model.rightPants.setRotation(0, 0, 0);
        model.leftLeg.setRotation(0, 0, 0);
        model.leftPants.setRotation(0, 0, 0);
    }

    @Override
    public void render(DisplayStandBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (be == null || be.getLevel() == null) return;

        String blockPath = BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).getPath().toLowerCase(Locale.ROOT);
        boolean isHolographic = blockPath.contains("holographic");
        boolean[] translucent = {false};
        ResourceLocation mannequinTex = resolveStandTexture(blockPath, be.getVariant(), translucent);

        Direction facing = be.getBlockState().hasProperty(BlockDisplayStand.FACING)
                ? be.getBlockState().getValue(BlockDisplayStand.FACING)
                : Direction.NORTH;
        // Model face looks toward -Z; after scale(s, -s, -s) it points +Z (SOUTH), so rotate to match FACING.
        float yRot = switch (facing) {
            case SOUTH -> 0.0F;
            case WEST -> 90.0F;
            case NORTH -> 180.0F;
            case EAST -> 270.0F;
            default -> 180.0F;
        };

        poseStack.pushPose();
        // Stand upright above the block plinth using standard player model scale (15/16)
        poseStack.translate(0.5F, 2.40625F, 0.5F);
        poseStack.scale(0.9375F, -0.9375F, -0.9375F);
        poseStack.mulPose(Axis.YP.rotationDegrees(yRot));

        // 1. Render mannequin base
        int mannequinColor = isHolographic ? 0xAA5CEBFF : 0xFFFFFFFF;
        int mannequinLight = isHolographic ? LightTexture.FULL_BRIGHT : packedLight;
        RenderType mannequinRt = translucent[0]
                ? RenderType.entityTranslucent(mannequinTex)
                : RenderType.entityCutoutNoCull(mannequinTex);
        VertexConsumer mvc = buffer.getBuffer(mannequinRt);
        mannequinModel.render(poseStack, mvc, mannequinLight, OverlayTexture.NO_OVERLAY, mannequinColor);

        // 2. Render full 64x64 HeroSuitModel armor for slots 0..3 (base + emissive lights)
        for (int slotIdx : RENDER_SLOT_ORDER) {
            ItemStack stack = be.getInventory().getItem(slotIdx);
            if (stack.isEmpty() || !(stack.getItem() instanceof ItemHeroArmor)) continue;
            HeroIteration iter = ItemHeroArmor.get(stack);
            if (iter == null) continue;

            HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
            ResourceLocation baseTex = null;
            ResourceLocation lightsTex = null;
            if (spec != null) {
                try {
                    baseTex = spec.resolveBaseTexture(null, slotIdx);
                } catch (Throwable ignored) {}
                if (baseTex == null) {
                    try {
                        baseTex = spec.resolveTextureKey(slotIdx == 2 ? "layer2" : "layer1", null);
                    } catch (Throwable ignored) {}
                }
                try {
                    lightsTex = spec.resolveLightsTexture(null, slotIdx);
                } catch (Throwable ignored) {}
            }
            if (baseTex == null) {
                baseTex = HeroTextureResolver.resolveArmorTexture(iter, EQUIP_SLOTS[slotIdx]);
            }
            if (lightsTex == null && spec == null) {
                lightsTex = HeroTextureResolver.resolveEmissiveArmorTexture(iter, EQUIP_SLOTS[slotIdx]);
            }

            boolean[] visibility = spec != null ? spec.showModel[slotIdx] : DEFAULT_SHOW[slotIdx];
            HeroSuitModel model = (slotIdx == 2) ? innerSuitModel : outerSuitModel;
            resetStandingPose(model);
            model.applyVisibility(visibility);

            if (baseTex != null) {
                int armorColor = isHolographic ? 0xCCFFFFFF : 0xFFFFFFFF;
                VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(baseTex));
                model.renderToBuffer(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, armorColor);
            }
            if (lightsTex != null) {
                VertexConsumer lvc = buffer.getBuffer(RenderType.eyes(lightsTex));
                model.renderToBuffer(poseStack, lvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            }
        }

        // 3. Render held item in slot 4 via ItemRenderer.renderStatic
        ItemStack held = be.getInventory().getItem(4);
        if (!held.isEmpty()) {
            poseStack.pushPose();
            // Position at the right hand of the standing mannequin (in model-flipped coordinates)
            poseStack.translate(-0.375F, 0.625F, -0.125F);
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            poseStack.scale(0.85F, 0.85F, 0.85F);
            itemRenderer.renderStatic(
                    held,
                    ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                    packedLight,
                    packedOverlay,
                    poseStack,
                    buffer,
                    be.getLevel(),
                    (int) be.getBlockPos().asLong()
            );
            poseStack.popPose();
        }

        poseStack.popPose();
    }
}
