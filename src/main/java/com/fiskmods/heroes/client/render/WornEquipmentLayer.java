package com.fiskmods.heroes.client.render;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.model.item.FiskEquipmentModels;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.render.hero.JSRendererProxies;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.item.ItemAmmoBag;
import com.fiskmods.heroes.common.item.ItemQuiver;
import com.fiskmods.heroes.common.item.ItemTachyonDevice;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Renders body-worn 3D equipment on players/humanoids:
 * <ul>
 *     <li><b>Quiver</b> on the back when carrying {@link ItemQuiver} (with hero {@code QUIVER} livery support)</li>
 *     <li><b>Ammo Bag</b> on the hip when carrying {@link ItemAmmoBag} (with hero {@code AMMO_BAG} livery support)</li>
 *     <li><b>Tachyon Device / Prototype</b> on the chest when carrying them (full-bright glow when active)</li>
 * </ul>
 * Note: {@code CONQUEST_BADGE} and {@code REWARD_GEM} item constants do not currently exist in {@code ModItems}.
 */
public class WornEquipmentLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final ResourceLocation TEX_QUIVER = FiskHeroes.id("textures/heroes/quiver/quiver.png");
    private static final ResourceLocation TEX_AMMO_BAG = FiskHeroes.id("textures/models/ammo_bag.png");
    private static final ResourceLocation TEX_TACHYON_DEV = FiskHeroes.id("textures/models/tachyon_device_flash.png");
    private static final ResourceLocation TEX_TACHYON_PROTO = FiskHeroes.id("textures/models/tachyon_device_rf.png");
    private static final ResourceLocation TEX_TACHYON_GLOW = FiskHeroes.id("textures/models/tachyon_device_glow.png");
    private static final ResourceLocation TEX_ARROW_PEEK = ResourceLocation.withDefaultNamespace("textures/entity/projectiles/arrow.png");

    private static ModelPart quiverPart;
    private static ModelPart ammoBagPart;
    private static ModelPart arrowPeekPart;

    public WornEquipmentLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    private static synchronized void ensureModels() {
        if (quiverPart != null) return;

        // Exact 1:1 port of 1.7.10 ModelQuiver body strap + tilted quiver box
        MeshDefinition qMesh = new MeshDefinition();
        PartDefinition qRoot = qMesh.getRoot();
        PartDefinition qBody = qRoot.addOrReplaceChild("body",
                CubeListBuilder.create().texOffs(16, 16).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, new net.minecraft.client.model.geom.builders.CubeDeformation(0.06F)),
                PartPose.ZERO);
        qBody.addOrReplaceChild("quiver",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.0F, 0.5F, -1.5F, 4.0F, 11.0F, 3.0F),
                PartPose.offsetAndRotation(-3.75F, 0.0F, 3.51F, 0.0F, 0.0F, -0.523599F));
        quiverPart = LayerDefinition.create(qMesh, 64, 64).bakeRoot().getChild("body");

        // Exact 1:1 port of 1.7.10 ModelAmmoBag
        MeshDefinition bMesh = new MeshDefinition();
        PartDefinition bRoot = bMesh.getRoot();
        PartDefinition bag = bRoot.addOrReplaceChild("bag", CubeListBuilder.create(), PartPose.offset(0.0F, 24.0F, 0.0F));
        PartDefinition bone = bag.addOrReplaceChild("bone",
                CubeListBuilder.create().texOffs(0, 14).addBox(-2.0F, -3.0F, -7.5F, 5.0F, 3.0F, 2.0F),
                PartPose.offsetAndRotation(0.957F, -18.168F, 4.0F, 0.0F, 0.0F, -1.0472F));
        bone.addOrReplaceChild("c1", CubeListBuilder.create().texOffs(0, 9).addBox(2.1142F, -1.1123F, -1.7578F, 1.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(-4.7375F, -4.4579F, -0.5446F, 0.0F, 0.0F, 0.2662F));
        bone.addOrReplaceChild("c2", CubeListBuilder.create().texOffs(0, 4).addBox(2.1142F, -1.1123F, -1.7578F, 8.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(-4.1983F, -4.3141F, -0.5446F, 0.0F, 0.0F, 0.2662F));
        bone.addOrReplaceChild("c3", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(0.1142F, -1.2412F, -1.7578F, 10.0F, 1.0F, 1.0F)
                        .texOffs(0, 2).addBox(0.1142F, -1.1123F, -1.7578F, 10.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(-3.8013F, -3.0469F, -0.5446F, 0.0F, 0.0F, 0.2662F));
        bone.addOrReplaceChild("c4", CubeListBuilder.create().texOffs(0, 6).addBox(-1.0F, -2.0F, -3.0F, 1.0F, 2.0F, 1.0F),
                PartPose.offsetAndRotation(6.8523F, -0.9948F, 0.7054F, 0.0F, 0.0F, -0.5236F));
        bone.addOrReplaceChild("c5", CubeListBuilder.create().texOffs(0, 12).addBox(-0.8398F, -1.0F, 3.0F, 2.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(-2.9288F, -3.5355F, -5.2946F, 0.0F, 0.0F, -0.5105F));
        bone.addOrReplaceChild("c6", CubeListBuilder.create().texOffs(0, 6).addBox(-0.8398F, -1.0F, -1.0F, 2.0F, 1.0F, 5.0F),
                PartPose.offsetAndRotation(-2.9353F, -3.5469F, -5.5446F, 0.0F, 0.0F, -0.5105F));
        bone.addOrReplaceChild("c7", CubeListBuilder.create().texOffs(14, 14).addBox(-3.9725F, -2.1578F, 0.0023F, 4.0F, 2.0F, 1.0F),
                PartPose.offsetAndRotation(-1.25F, 0.0F, -7.0F, -0.0055F, 0.1141F, 0.8868F));
        bone.addOrReplaceChild("c8", CubeListBuilder.create().texOffs(9, 7).addBox(-1.0F, -2.0F, -7.0F, 1.0F, 2.0F, 5.0F),
                PartPose.offsetAndRotation(6.8452F, -1.0F, 0.3526F, 0.0F, 0.0F, -0.5236F));
        bone.addOrReplaceChild("c9", CubeListBuilder.create().texOffs(16, 6).addBox(0.0F, 0.0F, 0.0F, 3.0F, 2.0F, 1.0F),
                PartPose.offsetAndRotation(3.0F, -2.5F, -7.0F, 0.0F, -0.1178F, 0.0F));
        ammoBagPart = LayerDefinition.create(bMesh, 32, 32).bakeRoot().getChild("bag");

        // Simple peeking arrow fletching sticks inside quiver
        MeshDefinition aMesh = new MeshDefinition();
        PartDefinition aRoot = aMesh.getRoot();
        aRoot.addOrReplaceChild("arrows",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-1.3F, -2.8F, -0.4F, 0.6F, 3.5F, 0.6F)
                        .texOffs(0, 0).addBox(-0.2F, -3.4F, -0.2F, 0.6F, 4.0F, 0.6F)
                        .texOffs(0, 0).addBox(0.7F, -2.6F, -0.5F, 0.6F, 3.2F, 0.6F),
                PartPose.offsetAndRotation(-3.75F, 0.0F, 3.51F, 0.0F, 0.0F, -0.523599F));
        arrowPeekPart = LayerDefinition.create(aMesh, 32, 32).bakeRoot().getChild("arrows");
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        if (!(entity instanceof Player player) || entity.isInvisible()) {
            return;
        }
        ensureModels();

        ItemStack quiver = ItemStack.EMPTY;
        ItemStack ammoBag = ItemStack.EMPTY;
        ItemStack tachyonDevice = ItemStack.EMPTY;
        ItemStack tachyonProto = ItemStack.EMPTY;

        int invSize = player.getInventory().getContainerSize();
        for (int i = 0; i < invSize; i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (s.isEmpty()) continue;
            if (quiver.isEmpty() && s.getItem() instanceof ItemQuiver) {
                quiver = s;
            } else if (ammoBag.isEmpty() && s.getItem() == ModItems.AMMO_BAG.get()) {
                ammoBag = s;
            } else if (tachyonDevice.isEmpty() && s.getItem() == ModItems.TACHYON_DEVICE.get()) {
                tachyonDevice = s;
            } else if (tachyonProto.isEmpty() && s.getItem() == ModItems.TACHYON_PROTOTYPE.get()) {
                tachyonProto = s;
            }
        }

        boolean hasQuiver = !quiver.isEmpty();
        boolean quiverHasArrow = false;
        if (hasQuiver) {
            NonNullList<ItemStack> contents = ItemQuiver.loadContents(quiver);
            for (ItemStack slot : contents) {
                if (ItemQuiver.isArrow(slot)) {
                    quiverHasArrow = true;
                    break;
                }
            }
        }
        boolean hasAmmoBag = !ammoBag.isEmpty();
        boolean hasTachyonDev = !tachyonDevice.isEmpty();
        boolean hasTachyonProto = !tachyonProto.isEmpty();
        boolean tachyonActive = hasTachyonDev
                ? (ItemTachyonDevice.isActive(tachyonDevice) && ItemTachyonDevice.getCharge(tachyonDevice) > 0)
                : (hasTachyonProto && ItemTachyonDevice.isActive(tachyonProto) && ItemTachyonDevice.getCharge(tachyonProto) > 0);

        if (!hasQuiver && !hasAmmoBag && !hasTachyonDev && !hasTachyonProto
                && player != Minecraft.getInstance().player) {
            HeroEntityData syncData = player.getData(ModAttachments.HERO_DATA);
            int flags = syncData.getInt("fiskheroes:worn_equipment_flags");
            hasQuiver = (flags & 1) != 0;
            quiverHasArrow = (flags & 2) != 0;
            hasAmmoBag = (flags & 4) != 0;
            hasTachyonDev = (flags & 8) != 0;
            hasTachyonProto = (flags & 16) != 0;
            tachyonActive = (flags & 32) != 0;
        }

        if (!hasQuiver && !hasAmmoBag && !hasTachyonDev && !hasTachyonProto) {
            return;
        }

        poseStack.pushPose();
        getParentModel().body.translateAndRotate(poseStack);

        if (hasQuiver) {
            ResourceLocation qTex = resolveEquipmentLivery(entity, "QUIVER", TEX_QUIVER);
            VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(qTex));
            quiverPart.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            if (quiverHasArrow) {
                VertexConsumer avc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEX_ARROW_PEEK));
                arrowPeekPart.render(poseStack, avc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            }
        }

        if (hasAmmoBag) {
            ResourceLocation bTex = resolveEquipmentLivery(entity, "AMMO_BAG", TEX_AMMO_BAG);
            VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(bTex));
            poseStack.pushPose();
            poseStack.translate(0.0F, -0.02F, 0.0F);
            ammoBagPart.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            poseStack.popPose();
        }

        if (hasTachyonDev) {
            FiskEquipmentModels.BuiltModel model = FiskEquipmentModels.get(FiskEquipmentModels.Kind.TACHYON_DEVICE);
            poseStack.pushPose();
            poseStack.translate(0.0F, 0.28F, -0.17F);
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            poseStack.scale(0.62F, 0.62F, 0.62F);
            VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEX_TACHYON_DEV));
            model.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            if (tachyonActive) {
                VertexConsumer gvc = buffer.getBuffer(RenderType.eyes(TEX_TACHYON_GLOW));
                model.render(poseStack, gvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            }
            poseStack.popPose();
        } else if (hasTachyonProto) {
            FiskEquipmentModels.BuiltModel model = FiskEquipmentModels.get(FiskEquipmentModels.Kind.TACHYON_PROTOTYPE);
            poseStack.pushPose();
            poseStack.translate(0.0F, 0.30F, -0.16F);
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            poseStack.scale(0.55F, 0.55F, 0.55F);
            VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEX_TACHYON_PROTO));
            model.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            if (tachyonActive) {
                VertexConsumer gvc = buffer.getBuffer(RenderType.eyes(TEX_TACHYON_GLOW));
                model.render(poseStack, gvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFF44CCFF);
            }
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    public static ResourceLocation resolveEquipmentLivery(LivingEntity entity, String weaponType, ResourceLocation fallback) {
        if (entity == null) return fallback;
        HeroIteration iter = HeroTracker.iter(entity);
        if (iter == null) return fallback;
        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
        if (spec == null) return fallback;
        List<JSRendererProxies.JSProperty> props = spec.getPropertiesByType("fiskheroes:livery");
        if (props.isEmpty()) return fallback;
        JSEntity jsEnt = JSEntity.wrap(entity);
        for (int i = props.size() - 1; i >= 0; i--) {
            JSRendererProxies.JSProperty prop = props.get(i);
            if (prop.weaponType != null && !weaponType.equalsIgnoreCase(prop.weaponType)) continue;
            if (prop.conditionFunc != null) {
                try {
                    Object res = prop.conditionFunc.call(null, jsEnt);
                    if (!Boolean.TRUE.equals(res)) continue;
                } catch (Throwable ignored) {
                    continue;
                }
            }
            String texKey = prop.texture.baseKey != null ? prop.texture.baseKey : prop.liveryKey;
            if (texKey != null && !texKey.isEmpty()) {
                ResourceLocation rl = spec.resolveTextureKey(texKey, entity);
                if (rl != null) return rl;
            }
        }
        return fallback;
    }
}
