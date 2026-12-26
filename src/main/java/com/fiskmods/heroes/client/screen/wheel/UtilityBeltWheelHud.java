package com.fiskmods.heroes.client.screen.wheel;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroSpellEquipment;
import com.fiskmods.heroes.common.hero.Modifier;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;

import java.util.List;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code HudElementUtilityBelt}:
 * renders the iconic 80-degree X-tilted 3D carousel ring while holding the Utility Belt /
 * Web Shooters key, with smooth wrap-around scrolling, floating {@code icons.png} icons,
 * cooldown bars, and uses counters, plus the collapsed mini-HUD when a gadget is equipped.
 */
public final class UtilityBeltWheelHud {
    public static final ResourceLocation ICONS = FiskHeroes.id("textures/gui/icons.png");

    private static boolean beltHeld = false;
    private static int scrollDirection = 0;
    private static float beltTimer = 0.0F;
    private static float prevBeltTimer = 0.0F;
    private static float scroll = 0.0F;
    private static float prevScroll = 0.0F;
    private static float[] highlight;
    private static float[] prevHighlight;

    private UtilityBeltWheelHud() {}

    public static void setHeld(boolean held) {
        beltHeld = held;
    }

    public static boolean isHeld() {
        return beltHeld;
    }

    public static void notifyScroll(int dir) {
        scrollDirection = dir;
    }

    public static void tickClient(Minecraft mc, Player player, Hero hero) {
        prevBeltTimer = beltTimer;
        prevScroll = scroll;
        if (highlight != null) {
            System.arraycopy(highlight, 0, prevHighlight, 0, highlight.length);
        }

        if (player == null || hero == null || !hero.hasEnabledModifier(player, Modifier.EQUIPMENT)) {
            beltHeld = false;
            beltTimer = Math.max(0.0F, beltTimer - 0.25F);
            return;
        }

        List<HeroSpellEquipment.EquipmentEntry> eqList = HeroSpellEquipment.getEquipment(player, hero);
        if (eqList.isEmpty()) {
            beltTimer = Math.max(0.0F, beltTimer - 0.25F);
            return;
        }

        float targetTimer = beltHeld ? 1.0F : 0.0F;
        beltTimer += (targetTimer - beltTimer) * 0.42F;
        if (Math.abs(targetTimer - beltTimer) < 0.01F) beltTimer = targetTimer;

        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        int slot = Math.max(0, Math.min(eqList.size() - 1, data.getByte("fiskheroes:utility_belt_type")));
        int size = eqList.size();
        float angleIncr = 360.0F / size;
        float target = slot * angleIncr;

        if (size > 1) {
            if (slot == 0 && scrollDirection > 0 && Math.abs(scroll - (size - 1) * angleIncr) < angleIncr) {
                scroll -= 360.0F;
                prevScroll = scroll;
                scrollDirection = 0;
            } else if (slot == size - 1 && scroll < angleIncr && scrollDirection < 0) {
                scroll += 360.0F;
                prevScroll = scroll;
                scrollDirection = 0;
            }
        }
        scroll -= (scroll - target) * 0.25F;

        if (highlight == null || highlight.length != size) {
            highlight = new float[size];
            prevHighlight = new float[size];
        }
        for (int i = 0; i < size; i++) {
            float want = (i == slot) ? 1.0F : 0.0F;
            highlight[i] -= (highlight[i] - want) * 0.25F;
        }
    }

    private static float getHighlight(int size, int i, float partialTick) {
        if (highlight == null || highlight.length != size) return 0.0F;
        return Mth.lerp(partialTick, prevHighlight[i], highlight[i]);
    }

    public static void render(GuiGraphics gui, Minecraft mc, Player player, HeroIteration iter,
                              HeroEntityData data, float partialTick, int width, int height) {
        Hero hero = iter.hero;
        if (!hero.hasEnabledModifier(player, Modifier.EQUIPMENT)) return;

        int slot = data.getByte("fiskheroes:utility_belt_type");
        float timer = Mth.lerp(partialTick, prevBeltTimer, beltTimer);
        if (slot < 0 && timer <= 0.01F) return;

        List<HeroSpellEquipment.EquipmentEntry> eqList = HeroSpellEquipment.getEquipment(player, hero);
        if (eqList.isEmpty()) return;

        Font font = mc.font;
        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
        int wheelColor = spec != null ? spec.getEquipmentWheelColor(0xFFAA00) : 0xFFAA00;
        int cr = (wheelColor >> 16) & 0xFF;
        int cg = (wheelColor >> 8) & 0xFF;
        int bb = wheelColor & 0xFF;

        int size = eqList.size();
        float curScroll = Mth.lerp(partialTick, prevScroll, scroll);

        // 1. Expanded 3D 80-degree tilted carousel ring while holding UTILITY_BELT
        if (timer > 0.01F) {
            float angleIncr = 360.0F / size;
            float offset = 90.0F - angleIncr * 0.5F - curScroll;
            float outerR = 80.0F * timer;
            float innerR = outerR * 0.5F;

            gui.flush();
            gui.pose().pushPose();
            gui.pose().translate(width * 0.5F, height * 0.5F + 30.0F, 0.0F);
            gui.pose().mulPose(Axis.XP.rotationDegrees(80.0F));
            Matrix4f ringMat = gui.pose().last().pose();

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);

            for (int i = 0; i < size; i++) {
                float hl = getHighlight(size, i, partialTick);
                int r = Math.round(cr * hl);
                int g = Math.round(cg * hl);
                int b = Math.round(bb * hl);
                int a = Math.max(4, Math.min(255, Math.round((0.15F + hl * 0.40F) * 255.0F)));
                int segs = Math.max(4, Math.round(angleIncr));

                BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
                for (int s = 0; s < segs; s++) {
                    float a0 = offset + i * angleIncr + (angleIncr - 1.0F) * s / segs;
                    float a1 = offset + i * angleIncr + (angleIncr - 1.0F) * (s + 1) / segs;
                    float rad0 = (float) Math.toRadians(a0);
                    float rad1 = (float) Math.toRadians(a1);
                    float ix0 = Mth.cos(rad0) * innerR, iy0 = Mth.sin(rad0) * innerR;
                    float ox0 = Mth.cos(rad0) * outerR, oy0 = Mth.sin(rad0) * outerR;
                    float ox1 = Mth.cos(rad1) * outerR, oy1 = Mth.sin(rad1) * outerR;
                    float ix1 = Mth.cos(rad1) * innerR, iy1 = Mth.sin(rad1) * innerR;
                    buf.addVertex(ringMat, ix0, iy0, 0).setColor(r, g, b, a);
                    buf.addVertex(ringMat, ox0, oy0, 0).setColor(r, g, b, a);
                    buf.addVertex(ringMat, ox1, oy1, 0).setColor(r, g, b, a);
                    buf.addVertex(ringMat, ix0, iy0, 0).setColor(r, g, b, a);
                    buf.addVertex(ringMat, ox1, oy1, 0).setColor(r, g, b, a);
                    buf.addVertex(ringMat, ix1, iy1, 0).setColor(r, g, b, a);
                }
                MeshData mesh = buf.build();
                if (mesh != null) BufferUploader.drawWithShader(mesh);
            }

            RenderSystem.enableCull();

            // Icons & labels standing upright via counter-rotation (-80° X)
            for (int i = 0; i < size; i++) {
                HeroSpellEquipment.EquipmentEntry eq = eqList.get(i);
                float hl = getHighlight(size, i, partialTick);
                float scale = (0.75F + hl * 0.25F) * timer;
                int op = Math.round(255.0F * hl * timer);
                float midAngle = (float) Math.toRadians(offset + i * angleIncr + angleIncr * 0.5F);
                float ix = Mth.cos(midAngle) * outerR * 0.75F;
                float iy = Mth.sin(midAngle) * outerR * 0.75F;

                gui.pose().pushPose();
                gui.pose().translate(ix, iy, 0.0F);
                gui.pose().mulPose(Axis.XP.rotationDegrees(-80.0F));
                gui.pose().translate(0.0F, -hl * 4.0F, 300.0F);

                if (op > 3) {
                    String name = localizedGadgetName(eq.type());
                    gui.drawCenteredString(font, name, 0, 10, (op << 24) | 0xFFFFFF);
                }

                gui.pose().scale(scale, scale, scale);
                gui.pose().pushPose();
                gui.pose().scale(2.0F, 2.0F, 2.0F);
                gui.pose().translate(0.0F, -hl * 5.0F, 0.0F);
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 0.30F + hl * 0.70F);
                gui.blit(ICONS, -9, -11, eq.type().ordinalIdx * 18, 65, 18, 18, 256, 256);
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                gui.pose().popPose();

                // Cooldown bar (36x2)
                gui.pose().translate(0.0F, 4.0F - hl * 8.0F, 0.0F);
                int barAlpha = Math.max(0, Math.min(255, Math.round(hl * timer * 255.0F)));
                if (barAlpha > 4) {
                    gui.fill(-18, 8, 18, 10, (barAlpha << 24));
                    float ready = getCooldownReadyFraction(data, eq, i == slot);
                    if (ready > 0.0F) {
                        gui.fill(-18, 8, -18 + Math.round(ready * 36.0F), 10, (barAlpha << 24) | 0xFFFFFF);
                    }
                }
                if (op > 3) {
                    int remaining = getRemainingUses(data, eq, i);
                    String uses = (remaining <= 0 ? ChatFormatting.RED.toString() : "") + remaining;
                    gui.drawString(font, uses, 18 - font.width(uses), -2, (op << 24) | 0xFFFFFF, true);
                }

                gui.pose().popPose();
            }

            RenderSystem.disableBlend();
            gui.pose().popPose();
        }

        // 2. Collapsed mini-HUD icon below crosshair when a gadget slot is active
        if (slot >= 0 && slot < size) {
            float alpha = 1.0F - timer;
            if (alpha > 0.01F) {
                HeroSpellEquipment.EquipmentEntry eq = eqList.get(slot);
                int op = Math.round(255.0F * alpha);
                RenderSystem.enableBlend();
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
                gui.pose().pushPose();
                gui.pose().translate(width * 0.5F, height * 0.5F + 25.0F, 0.0F);
                gui.blit(ICONS, -9, -9, eq.type().ordinalIdx * 18, 65, 18, 18, 256, 256);
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                if (op > 3) {
                    int remaining = getRemainingUses(data, eq, slot);
                    String uses = (remaining <= 0 ? ChatFormatting.RED.toString() : "") + remaining;
                    gui.drawString(font, uses, 10 - font.width(uses), 1, (op << 24) | 0xFFFFFF, true);
                }
                gui.pose().popPose();

                int bx = width / 2 - 9;
                int by = height / 2 + 14;
                gui.fill(bx, by, bx + 18, by + 2, (op << 24));
                gui.fill(bx, by, bx + 17, by + 1, (op << 24) | 0x3F3F3F);
                float ready = getCooldownReadyFraction(data, eq, true);
                if (ready > 0.0F) {
                    gui.fill(bx, by, bx + Math.round(ready * 17.0F), by + 1, (op << 24) | 0xFFFFFF);
                }
                RenderSystem.disableBlend();
            }
        }
    }

    private static float getCooldownReadyFraction(HeroEntityData data, HeroSpellEquipment.EquipmentEntry eq, boolean isSelected) {
        int maxCd = Math.max(1, eq.maxCooldown());
        String shortId = eq.type().id.contains(":") ? eq.type().id.substring(eq.type().id.indexOf(':') + 1) : eq.type().id;
        int cd = data.getCooldown("gadget_" + shortId);
        if (cd <= 0 && isSelected) {
            cd = data.getCooldown("gadget");
        }
        if (cd <= 0) return 1.0F;
        return Mth.clamp(1.0F - (float) cd / maxCd, 0.0F, 1.0F);
    }

    private static int getRemainingUses(HeroEntityData data, HeroSpellEquipment.EquipmentEntry eq, int slotIdx) {
        String shortId = eq.type().id.contains(":") ? eq.type().id.substring(eq.type().id.indexOf(':') + 1) : eq.type().id;
        Object rawById = data.getRaw("fiskheroes:equipment_uses_" + shortId);
        if (rawById instanceof Number n) {
            return Math.max(0, n.intValue());
        }
        Object rawBySlot = data.getRaw("fiskheroes:equipment_uses_" + slotIdx);
        if (rawBySlot instanceof Number n) {
            return Math.max(0, n.intValue());
        }
        return eq.maxUses();
    }

    private static String localizedGadgetName(HeroSpellEquipment.EquipmentType type) {
        String s = Component.translatable(type.getTranslationKey()).getString();
        return s.equals(type.getTranslationKey()) ? type.defaultName : s;
    }
}
