package com.fiskmods.heroes.client.render.tile;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.render.HeroSuitLayer;
import com.fiskmods.heroes.client.render.HeroSuitModel;
import com.fiskmods.heroes.client.render.SuitPreviewRenderer;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.block.BlockDisplayStand;
import com.fiskmods.heroes.common.blockentity.DisplayStandBlockEntity;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTextureResolver;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.fiskmods.heroes.common.item.ItemDisplayStand;
import com.fiskmods.heroes.common.item.ItemQuiver;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.item.weapon.ItemCapsShield;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.phys.AABB;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
    private final HumanoidModel<LivingEntity> vanillaInnerArmorModel;
    private final HumanoidModel<LivingEntity> vanillaOuterArmorModel;

    public DisplayStandBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
        this.mannequinModel = createMannequinModel();
        this.innerSuitModel = new HeroSuitModel(0.14F, 0.50F);
        this.outerSuitModel = new HeroSuitModel(0.22F, 0.60F);
        this.vanillaInnerArmorModel = new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR));
        this.vanillaOuterArmorModel = new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR));
    }

    @Override
    public AABB getRenderBoundingBox(DisplayStandBlockEntity be) {
        BlockPos p = be.getBlockPos();
        return new AABB(p.getX() - 0.5, p.getY(), p.getZ() - 0.5, p.getX() + 1.5, p.getY() + 3.0, p.getZ() + 1.5);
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

    private static void resetVanillaArmorPose(HumanoidModel<LivingEntity> model, int slotIdx) {
        model.head.setPos(0.0F, 0.0F, 0.0F);
        model.hat.setPos(0.0F, 0.0F, 0.0F);
        model.body.setPos(0.0F, 0.0F, 0.0F);
        model.rightArm.setPos(-5.0F, 2.0F, 0.0F);
        model.leftArm.setPos(5.0F, 2.0F, 0.0F);
        model.rightLeg.setPos(-1.9F, 12.0F, 0.0F);
        model.leftLeg.setPos(1.9F, 12.0F, 0.0F);

        model.head.setRotation(0, 0, 0);
        model.hat.setRotation(0, 0, 0);
        model.body.setRotation(0, 0, 0);
        model.rightArm.setRotation(0, 0, 0);
        model.leftArm.setRotation(0, 0, 0);
        model.rightLeg.setRotation(0, 0, 0);
        model.leftLeg.setRotation(0, 0, 0);

        model.setAllVisible(false);
        switch (slotIdx) {
            case 0 -> {
                model.head.visible = true;
                model.hat.visible = true;
            }
            case 1 -> {
                model.body.visible = true;
                model.rightArm.visible = true;
                model.leftArm.visible = true;
            }
            case 2 -> {
                model.body.visible = true;
                model.rightLeg.visible = true;
                model.leftLeg.visible = true;
            }
            case 3 -> {
                model.rightLeg.visible = true;
                model.leftLeg.visible = true;
            }
            default -> {}
        }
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
        // Stand upright above the plinth using standard player model scale (15/16).
        // Feet sit at model y=24 (1.40625 scaled blocks below origin):
        // - Standard 16px block plinth top (1.0): 1.0 + 1.40625 = 2.40625F
        // - Holographic 2px pad top (2/16 = 0.125): 0.125 + 1.40625 = 1.53125F
        float standY = isHolographic ? 1.53125F : 2.40625F;
        poseStack.translate(0.5F, standY, 0.5F);
        poseStack.scale(0.9375F, -0.9375F, -0.9375F);
        poseStack.mulPose(Axis.YP.rotationDegrees(yRot));

        // 1. Render mannequin base (hide extra base slab on holographic pads so it doesn't clip below y=0)
        mannequinModel.getChild("base").visible = !isHolographic;
        int mannequinColor = isHolographic ? 0xAA5CEBFF : 0xFFFFFFFF;
        int mannequinLight = isHolographic ? LightTexture.FULL_BRIGHT : packedLight;
        RenderType mannequinRt = translucent[0]
                ? RenderType.entityTranslucent(mannequinTex)
                : RenderType.entityCutoutNoCull(mannequinTex);
        VertexConsumer mvc = buffer.getBuffer(mannequinRt);
        mannequinModel.render(poseStack, mvc, mannequinLight, OverlayTexture.NO_OVERLAY, mannequinColor);

        // 2. Render armor in slots 0..3 (HeroSuitModel for ItemHeroArmor, vanilla HumanoidModel for ArmorItem)
        LivingEntity previewEntity = SuitPreviewRenderer.getNeutralPreviewEntity();
        Set<String> renderedFrameEffects = new HashSet<>();
        JSEntity.setDisplayType("DISPLAY_STAND");
        try {
            for (int slotIdx : RENDER_SLOT_ORDER) {
                ItemStack stack = be.getInventory().getItem(slotIdx);
                if (stack.isEmpty()) continue;

                if (stack.getItem() instanceof ItemHeroArmor) {
                    HeroIteration iter = ItemHeroArmor.get(stack);
                    if (iter == null) continue;

                    HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
                    ResourceLocation baseTex = null;
                    ResourceLocation lightsTex = null;
                    if (spec != null) {
                        try {
                            baseTex = spec.resolveBaseTexture(previewEntity, slotIdx);
                        } catch (Throwable ignored) {}
                        if (baseTex == null && !spec.hasTextureFunc()) {
                            try {
                                baseTex = spec.resolveTextureKey(slotIdx == 2 ? "layer2" : "layer1", previewEntity);
                            } catch (Throwable ignored) {}
                        }
                        try {
                            lightsTex = spec.resolveLightsTexture(previewEntity, slotIdx);
                        } catch (Throwable ignored) {}
                    }
                    // Honor explicit null returned by JS setTexture (do NOT fall back to the_flash_layer1.png!)
                    if (baseTex == null && (spec == null || !spec.hasTextureFunc())) {
                        baseTex = HeroTextureResolver.resolveArmorTexture(iter, EQUIP_SLOTS[slotIdx]);
                    }
                    if (lightsTex == null && spec == null) {
                        lightsTex = HeroTextureResolver.resolveEmissiveArmorTexture(iter, EQUIP_SLOTS[slotIdx]);
                    }

                    boolean[] visibility = spec != null ? spec.showModel[slotIdx] : DEFAULT_SHOW[slotIdx];
                    HeroSuitModel model = (slotIdx == 2) ? innerSuitModel : outerSuitModel;
                    resetStandingPose(model);
                    model.applyVisibility(visibility);

                    float effectiveAlpha = isHolographic ? 0.80F : 1.0F;
                    if (baseTex != null) {
                        int armorColor = isHolographic ? 0xCCFFFFFF : 0xFFFFFFFF;
                        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(baseTex));
                        model.renderToBuffer(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, armorColor);
                    }
                    if (lightsTex != null) {
                        VertexConsumer lvc = buffer.getBuffer(RenderType.eyes(lightsTex));
                        model.renderToBuffer(poseStack, lvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
                    }
                    if (spec != null && spec.hasRenderFunc() && previewEntity != null) {
                        spec.invokeRender(previewEntity, HeroRendererSpec.SLOT_NAMES[slotIdx], false);
                        HeroSuitLayer.renderPreviewDynamicEffects(poseStack, buffer, packedLight, previewEntity, spec,
                                model, baseTex, lightsTex, visibility, effectiveAlpha, 0.0F, renderedFrameEffects);
                    }
                } else if (stack.getItem() instanceof ArmorItem armorItem) {
                    boolean isLeggings = slotIdx == 2;
                    HumanoidModel<LivingEntity> vModel = isLeggings ? vanillaInnerArmorModel : vanillaOuterArmorModel;
                    resetVanillaArmorPose(vModel, slotIdx);
                    Holder<ArmorMaterial> matHolder = armorItem.getMaterial();
                    int dyeColor = stack.is(ItemTags.DYEABLE)
                            ? DyedItemColor.getOrDefault(stack, 0xFFA06540)
                            : 0xFFFFFFFF;
                    for (ArmorMaterial.Layer layer : matHolder.value().layers()) {
                        ResourceLocation tex = layer.texture(isLeggings);
                        int color = layer.dyeable() ? FastColor.ARGB32.opaque(dyeColor) : 0xFFFFFFFF;
                        if (isHolographic) {
                            color = FastColor.ARGB32.color(0xCC,
                                    FastColor.ARGB32.red(color),
                                    FastColor.ARGB32.green(color),
                                    FastColor.ARGB32.blue(color));
                        }
                        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(tex));
                        vModel.renderToBuffer(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, color);
                    }
                    if (stack.hasFoil()) {
                        VertexConsumer gvc = buffer.getBuffer(RenderType.armorEntityGlint());
                        vModel.renderToBuffer(poseStack, gvc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
                    }
                }
            }
        } finally {
            JSEntity.clearDisplayType();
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
            CapsShieldItemRenderer.CURRENT_HOLDER.set(previewEntity);
            Equipment3DItemRenderer.CURRENT_HOLDER.set(previewEntity);
            FiskTagWeaponItemRenderer.CURRENT_HOLDER.set(previewEntity);
            CompoundBowItemRenderer.CURRENT_HOLDER.set(previewEntity);
            try {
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
            } finally {
                CapsShieldItemRenderer.CURRENT_HOLDER.remove();
                Equipment3DItemRenderer.CURRENT_HOLDER.remove();
                FiskTagWeaponItemRenderer.CURRENT_HOLDER.remove();
                CompoundBowItemRenderer.CURRENT_HOLDER.remove();
            }
            poseStack.popPose();
        }

        // 4. Render back/case equipment in slot 5 (e.g. display case enclosure, shield, quiver, weapon)
        ItemStack back = be.getInventory().getItem(5);
        if (!back.isEmpty()) {
            if (back.is(ModItems.DISPLAY_CASE.get())) {
                renderGlassDisplayCase(poseStack, buffer, packedLight);
            } else {
                poseStack.pushPose();
                poseStack.translate(0.0F, 0.35F, 0.19F);
                if (back.getItem() instanceof ItemCapsShield) {
                    poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
                    poseStack.scale(0.9F, 0.9F, 0.9F);
                } else if (back.getItem() instanceof ItemQuiver) {
                    poseStack.mulPose(Axis.ZP.rotationDegrees(-25.0F));
                    poseStack.scale(0.75F, 0.75F, 0.75F);
                } else {
                    poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
                    poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
                    poseStack.scale(0.75F, 0.75F, 0.75F);
                }
                CapsShieldItemRenderer.CURRENT_HOLDER.set(previewEntity);
                Equipment3DItemRenderer.CURRENT_HOLDER.set(previewEntity);
                FiskTagWeaponItemRenderer.CURRENT_HOLDER.set(previewEntity);
                CompoundBowItemRenderer.CURRENT_HOLDER.set(previewEntity);
                try {
                    itemRenderer.renderStatic(
                            back,
                            ItemDisplayContext.FIXED,
                            packedLight,
                            packedOverlay,
                            poseStack,
                            buffer,
                            be.getLevel(),
                            (int) be.getBlockPos().asLong() + 5
                    );
                } finally {
                    CapsShieldItemRenderer.CURRENT_HOLDER.remove();
                    Equipment3DItemRenderer.CURRENT_HOLDER.remove();
                    FiskTagWeaponItemRenderer.CURRENT_HOLDER.remove();
                    CompoundBowItemRenderer.CURRENT_HOLDER.remove();
                }
                poseStack.popPose();
            }
        }

        poseStack.popPose();
    }

    private static final ResourceLocation CASE_GLASS_TEX =
            ResourceLocation.withDefaultNamespace("textures/block/glass.png");

    private static void renderGlassDisplayCase(PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        // In stand-flipped model coords, feet are at y=1.5F and head top is around y=-0.5F
        float x0 = -0.52F, x1 = 0.52F;
        float y0 = -0.62F, y1 = 1.50F;
        float z0 = -0.52F, z1 = 0.52F;
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(CASE_GLASS_TEX));
        PoseStack.Pose p = poseStack.last();
        int a = 155;
        // Front (+Z)
        vc.addVertex(p, x0, y0, z1).setColor(220, 240, 255, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, 0, 0, 1);
        vc.addVertex(p, x1, y0, z1).setColor(220, 240, 255, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, 0, 0, 1);
        vc.addVertex(p, x1, y1, z1).setColor(220, 240, 255, a).setUv(1, 2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, 0, 0, 1);
        vc.addVertex(p, x0, y1, z1).setColor(220, 240, 255, a).setUv(0, 2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, 0, 0, 1);
        // Back (-Z)
        vc.addVertex(p, x1, y0, z0).setColor(220, 240, 255, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, 0, 0, -1);
        vc.addVertex(p, x0, y0, z0).setColor(220, 240, 255, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, 0, 0, -1);
        vc.addVertex(p, x0, y1, z0).setColor(220, 240, 255, a).setUv(1, 2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, 0, 0, -1);
        vc.addVertex(p, x1, y1, z0).setColor(220, 240, 255, a).setUv(0, 2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, 0, 0, -1);
        // Left (-X)
        vc.addVertex(p, x0, y0, z0).setColor(220, 240, 255, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, -1, 0, 0);
        vc.addVertex(p, x0, y0, z1).setColor(220, 240, 255, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, -1, 0, 0);
        vc.addVertex(p, x0, y1, z1).setColor(220, 240, 255, a).setUv(1, 2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, -1, 0, 0);
        vc.addVertex(p, x0, y1, z0).setColor(220, 240, 255, a).setUv(0, 2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, -1, 0, 0);
        // Right (+X)
        vc.addVertex(p, x1, y0, z1).setColor(220, 240, 255, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, 1, 0, 0);
        vc.addVertex(p, x1, y0, z0).setColor(220, 240, 255, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, 1, 0, 0);
        vc.addVertex(p, x1, y1, z0).setColor(220, 240, 255, a).setUv(1, 2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, 1, 0, 0);
        vc.addVertex(p, x1, y1, z1).setColor(220, 240, 255, a).setUv(0, 2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, 1, 0, 0);
        // Top (y0 in flipped coords)
        vc.addVertex(p, x0, y0, z0).setColor(220, 240, 255, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, 0, -1, 0);
        vc.addVertex(p, x1, y0, z0).setColor(220, 240, 255, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, 0, -1, 0);
        vc.addVertex(p, x1, y0, z1).setColor(220, 240, 255, a).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, 0, -1, 0);
        vc.addVertex(p, x0, y0, z1).setColor(220, 240, 255, a).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(p, 0, -1, 0);
    }
}
