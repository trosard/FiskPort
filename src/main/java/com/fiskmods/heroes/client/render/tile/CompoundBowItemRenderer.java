package com.fiskmods.heroes.client.render.tile;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.entity.EntityTrickArrow;
import com.fiskmods.heroes.common.item.ItemQuiver;
import com.fiskmods.heroes.common.item.TrickArrowType;
import com.fiskmods.heroes.common.item.weapon.ItemCompoundBow;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * 3D Compound Bow renderer using FiskHeroes 1.7.10 {@code textures/models/compound_bow.png}:
 * renders rigid riser, sight, stabilizer, flexing upper/lower cam limbs, V-shaped drawing
 * bowstring, and the currently-nocked {@link TrickArrowType} arrow while drawing.
 */
public class CompoundBowItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final CompoundBowItemRenderer INSTANCE = new CompoundBowItemRenderer();
    public static final ResourceLocation TEXTURE = FiskHeroes.id("textures/models/compound_bow.png");
    private static final ResourceLocation ARROW_TEX = ResourceLocation.withDefaultNamespace("textures/entity/projectiles/arrow.png");
    private static final ResourceLocation SPECIAL_ARROW_TEX = ResourceLocation.withDefaultNamespace("textures/entity/projectiles/spectral_arrow.png");

    /** Optional holder override so 3rd-person callers can drive draw animation & nocked arrow. */
    public static final ThreadLocal<LivingEntity> CURRENT_HOLDER = new ThreadLocal<>();

    private static ModelPart riser;
    private static ModelPart topLimb;
    private static ModelPart bottomLimb;

    private CompoundBowItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    private static synchronized void ensureModel() {
        if (riser != null) return;
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Central ergonomic riser grip, arrow rest, stabilizer rod & sight bracket
        PartDefinition riserDef = root.addOrReplaceChild("riser",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-0.65F, -4.5F, -1.2F, 1.3F, 9.0F, 2.4F)
                        .texOffs(0, 12).addBox(-0.55F, -9.0F, -0.4F, 1.1F, 4.8F, 1.8F)
                        .texOffs(0, 12).addBox(-0.55F, 4.2F, -0.4F, 1.1F, 4.8F, 1.8F)
                        // Sight bracket
                        .texOffs(18, 33).addBox(0.6F, -2.5F, -3.8F, 0.8F, 1.0F, 3.0F)
                        .texOffs(24, 33).addBox(0.3F, -3.2F, -4.4F, 1.4F, 2.4F, 0.8F)
                        // Stabilizer bar
                        .texOffs(0, 0).addBox(-0.4F, 2.8F, -5.5F, 0.8F, 0.8F, 4.8F),
                PartPose.ZERO);
        riserDef.addOrReplaceChild("upper_curve",
                CubeListBuilder.create().texOffs(33, 39).addBox(-0.8F, -3.2F, -0.8F, 1.6F, 3.6F, 1.6F),
                PartPose.offsetAndRotation(0.0F, -8.5F, 0.4F, -0.35F, 0.0F, 0.0F));
        riserDef.addOrReplaceChild("lower_curve",
                CubeListBuilder.create().texOffs(33, 39).addBox(-0.8F, -0.4F, -0.8F, 1.6F, 3.6F, 1.6F),
                PartPose.offsetAndRotation(0.0F, 8.5F, 0.4F, 0.35F, 0.0F, 0.0F));

        // Upper flexing limb + eccentric pulley cam
        PartDefinition topDef = root.addOrReplaceChild("top_limb",
                CubeListBuilder.create()
                        .texOffs(0, 36).addBox(-0.9F, -5.2F, -0.6F, 1.8F, 5.4F, 1.2F)
                        .texOffs(0, 38).addBox(-0.65F, -9.2F, 0.0F, 1.3F, 4.4F, 1.2F),
                PartPose.offset(0.0F, -11.0F, 1.3F));
        topDef.addOrReplaceChild("top_cam",
                CubeListBuilder.create().texOffs(4, 46).addBox(-0.55F, -1.6F, -1.6F, 1.1F, 3.2F, 3.2F),
                PartPose.offset(0.0F, -9.2F, 1.1F));

        // Lower flexing limb + eccentric pulley cam
        PartDefinition botDef = root.addOrReplaceChild("bottom_limb",
                CubeListBuilder.create()
                        .texOffs(0, 36).addBox(-0.9F, -0.2F, -0.6F, 1.8F, 5.4F, 1.2F)
                        .texOffs(0, 38).addBox(-0.65F, 4.8F, 0.0F, 1.3F, 4.4F, 1.2F),
                PartPose.offset(0.0F, 11.0F, 1.3F));
        botDef.addOrReplaceChild("bot_cam",
                CubeListBuilder.create().texOffs(4, 46).addBox(-0.55F, -1.6F, -1.6F, 1.1F, 3.2F, 3.2F),
                PartPose.offset(0.0F, 9.2F, 1.1F));

        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        riser = baked.getChild("riser");
        topLimb = baked.getChild("top_limb");
        bottomLimb = baked.getChild("bottom_limb");
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        ensureModel();
        Minecraft mc = Minecraft.getInstance();
        LivingEntity holder = resolveHolder(stack, ctx);
        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(false);
        boolean drawing = holder != null && holder.isUsingItem() && holder.getUseItem() == stack;
        float draw = 0.0F;
        if (drawing) {
            int used = stack.getUseDuration(holder) - holder.getUseItemRemainingTicks();
            draw = Mth.clamp((used + partialTick) / 20.0F, 0.0F, 1.0F);
            draw = (draw * draw + draw * 2.0F) / 3.0F;
            draw = Mth.clamp(draw, 0.0F, 1.0F);
        }

        int light = ctx == ItemDisplayContext.GUI ? LightTexture.FULL_BRIGHT : packedLight;

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        switch (ctx) {
            case GUI -> {
                poseStack.translate(0.02F, 0.0F, 0.0F);
                poseStack.mulPose(Axis.ZP.rotationDegrees(-45.0F));
                poseStack.mulPose(Axis.YP.rotationDegrees(35.0F));
                poseStack.scale(0.52F, 0.52F, 0.52F);
            }
            case FIRST_PERSON_RIGHT_HAND, FIRST_PERSON_LEFT_HAND -> {
                float m = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND ? -1.0F : 1.0F;
                poseStack.translate(m * (-0.06F - 0.14F * draw), 0.04F + 0.06F * draw, -0.10F + 0.08F * draw);
                poseStack.mulPose(Axis.YP.rotationDegrees(m * (drawing ? 14.0F : -12.0F)));
                poseStack.mulPose(Axis.XP.rotationDegrees(-6.0F));
                poseStack.scale(0.76F, 0.76F, 0.76F);
            }
            case THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND -> {
                poseStack.translate(0.0F, 0.08F, -0.04F);
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
                poseStack.scale(0.82F, 0.82F, 0.82F);
            }
            default -> {
                poseStack.scale(0.65F, 0.65F, 0.65F);
            }
        }

        // Flex upper & lower limbs backward proportionally to draw tension
        float flexRad = draw * 0.24F;
        topLimb.xRot = -flexRad;
        bottomLimb.xRot = flexRad;

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        riser.render(poseStack, vc, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        topLimb.render(poseStack, vc, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        bottomLimb.render(poseStack, vc, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);

        // Compute upper & lower cam tip positions in model space (1/16 pixel scale)
        float limbLen = 9.2F;
        float topY = (-11.0F - Mth.cos(flexRad) * limbLen) * 0.0625F;
        float topZ = (2.4F + Mth.sin(flexRad) * limbLen) * 0.0625F;
        float botY = (11.0F + Mth.cos(flexRad) * limbLen) * 0.0625F;
        float botZ = (2.4F + Mth.sin(flexRad) * limbLen) * 0.0625F;
        float nockZ = topZ + draw * 0.52F;

        renderBowString(poseStack, topY, topZ, botY, botZ, nockZ);

        // Render currently-nocked Trick Arrow on the flexing string when drawing
        if (drawing) {
            TrickArrowType arrowType = resolveNockedArrowType(holder, stack);
            renderNockedArrow(poseStack, buffer, arrowType, nockZ, light);
        }

        if (stack.hasFoil()) {
            VertexConsumer glint = buffer.getBuffer(RenderType.armorEntityGlint());
            riser.render(poseStack, glint, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            topLimb.render(poseStack, glint, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            bottomLimb.render(poseStack, glint, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        }
        poseStack.popPose();
    }

    private static void renderBowString(PoseStack poseStack, float topY, float topZ, float botY, float botZ, float nockZ) {
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Matrix4f mat = poseStack.last().pose();
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float w = 0.008F;

        // Upper string segment
        emitStringQuad(buf, mat, 0.0F, topY, topZ, 0.0F, 0.0F, nockZ, w, 225, 228, 232, 255);
        // Lower string segment
        emitStringQuad(buf, mat, 0.0F, 0.0F, nockZ, 0.0F, botY, botZ, w, 225, 228, 232, 255);
        // Subtle twin compound tension cables
        emitStringQuad(buf, mat, 0.025F, topY * 0.85F, topZ * 0.9F, 0.025F, botY * 0.85F, botZ * 0.9F, w * 0.7F, 70, 74, 80, 255);
        emitStringQuad(buf, mat, -0.025F, topY * 0.85F, topZ * 0.9F, -0.025F, botY * 0.85F, botZ * 0.9F, w * 0.7F, 70, 74, 80, 255);

        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.enableCull();
    }

    private static void emitStringQuad(BufferBuilder buf, Matrix4f mat,
                                       float x0, float y0, float z0,
                                       float x1, float y1, float z1,
                                       float w, int r, int g, int b, int a) {
        buf.addVertex(mat, x0 - w, y0, z0).setColor(r, g, b, a);
        buf.addVertex(mat, x0 + w, y0, z0).setColor(r, g, b, a);
        buf.addVertex(mat, x1 + w, y1, z1).setColor(r, g, b, a);
        buf.addVertex(mat, x1 - w, y1, z1).setColor(r, g, b, a);
    }

    private static void renderNockedArrow(PoseStack poseStack, MultiBufferSource buffer,
                                          TrickArrowType type, float nockZ, int light) {
        boolean isNormal = (type == TrickArrowType.NORMAL);
        ResourceLocation tex = isNormal ? ARROW_TEX : SPECIAL_ARROW_TEX;
        int tint = switch (type) {
            case EXPLOSIVE, TRIPLE_EXPLOSIVE, DETONATOR -> 0xFFFF5544;
            case FIREBALL, FIRE_CHARGE, BLAZE -> 0xFFFF8822;
            case ENDER_PEARL -> 0xFF22BBA8;
            case SMOKE_BOMB -> 0xFF666E78;
            case TORCH -> 0xFFFFEE77;
            case PULSE -> 0xFF66EEFF;
            case BOXING_GLOVE -> 0xFFE03A3A;
            case CACTUS -> 0xFF4E9E3C;
            case SLIME -> 0xFF7CE05E;
            case VIBRANIUM -> 0xFFAA88FF;
            case TUTRIDIUM -> 0xFF55FFAA;
            case EXCESSIVE -> 0xFFFFDD44;
            case FIREWORK -> 0xFFFF66CC;
            case PUFFERFISH, EXPLOSIVE_PUFFERFISH -> 0xFFD4D966;
            case CARROT -> 0xFFFF9922;
            default -> 0xFFFFFFFF;
        };
        int r = (tint >> 16) & 0xFF;
        int g = (tint >> 8) & 0xFF;
        int b = tint & 0xFF;

        poseStack.pushPose();
        poseStack.translate(0.0F, 0.0F, nockZ - 0.55F);
        poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(45.0F));
        poseStack.scale(0.05625F, 0.05625F, 0.05625F);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutout(tex));
        for (int i = 0; i < 4; i++) {
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            PoseStack.Pose pose = poseStack.last();
            vc.addVertex(pose, -8, -2, 0).setColor(r, g, b, 255).setUv(0.0F, 0.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
            vc.addVertex(pose, 8, -2, 0).setColor(r, g, b, 255).setUv(0.5F, 0.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
            vc.addVertex(pose, 8, 2, 0).setColor(r, g, b, 255).setUv(0.5F, 0.15625F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
            vc.addVertex(pose, -8, 2, 0).setColor(r, g, b, 255).setUv(0.0F, 0.15625F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
        }
        poseStack.popPose();
    }

    private static TrickArrowType resolveNockedArrowType(LivingEntity holder, ItemStack bowStack) {
        if (holder instanceof Player player) {
            ItemStack preview = ItemQuiver.getSelectedArrowPreview(player);
            if (!preview.isEmpty()) {
                return TrickArrowType.fromStack(preview);
            }
        }
        EntityTrickArrow.Mode mode = ItemCompoundBow.getSelectedMode(bowStack);
        return mode != null ? mode.arrowType : TrickArrowType.NORMAL;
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
}
