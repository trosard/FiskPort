package com.fiskmods.heroes.client;

import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.screen.wheel.SpellSequenceHud;
import com.fiskmods.heroes.client.screen.wheel.UtilityBeltWheelHud;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import com.fiskmods.heroes.common.hero.ModifierEntry;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;

import java.util.Map;

public class HeroHudOverlay implements LayeredDraw.Layer {
    @Override
    public void render(GuiGraphics gui, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui) return;

        HeroIteration iter = HeroTracker.iter(player);
        if (iter == null) return;

        Hero hero = iter.hero;
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        Font font = mc.font;

        int x = 8;
        int y = 8;

        // Mapped Suit Keybinds
        if (!iter.disableMask && hero.hasProperty(player, Hero.Property.MASK_TOGGLE)) {
            String keyTxt = "[" + SHKeyBinds.MASK.getTranslatedKeyMessage().getString() + "] "
                    + Component.translatable("key.openMask").getString();
            gui.drawString(font, keyTxt, x, y, 0xFFCCCCCC, true);
            y += 10;
        }

        int shownKeyCount = 0;
        for (Map.Entry<String, Integer> entry : hero.getKeyBindings().entrySet()) {
            int slot = entry.getValue();
            if (slot < 1 || slot > 5) continue;
            String keyId = entry.getKey();
            if (!hero.isKeyBindActive(player, keyId)) continue;
            KeyMapping km = SHKeyBinds.getAbility(slot);
            if (km == null) continue;
            String label = Component.translatable(hero.getKeyName(keyId)).getString();
            String row = "[" + km.getTranslatedKeyMessage().getString() + "] " + label;
            gui.drawString(font, row, x, y, 0xFFEEEEEE, true);
            y += 10;
            shownKeyCount++;
        }

        // Authentic 1.7.10 HudElementKeybinds line 44: show [X] Equip Weapon / [X] Store <Item>
        if (HeroTracker.canEquipWeapon(player, hero)) {
            String keyName = SHKeyBinds.WEAPON.getTranslatedKeyMessage().getString();
            net.minecraft.world.item.ItemStack held = player.getMainHandItem();
            String actionLabel;
            if (!held.isEmpty()) {
                actionLabel = "Store " + net.minecraft.ChatFormatting.stripFormatting(held.getHoverName().getString());
            } else {
                actionLabel = Component.translatable(SHKeyBinds.WEAPON.getName()).getString();
                if (actionLabel.equals(SHKeyBinds.WEAPON.getName())) {
                    actionLabel = "Equip Weapon";
                }
            }
            gui.drawString(font, "[" + keyName + "] " + actionLabel, x, y, 0xFFFFE599, true);
            y += 10;
            shownKeyCount++;
        }

        // Subtle movement hints for heroes like Kite Man who have passive gliding/flight without a keybind
        boolean hasGlidingKey = hero.getKeyBindings().containsKey("GLIDING") && hero.isKeyBindActive(player, "GLIDING");
        if (hero.hasEnabledModifier(player, Modifier.GLIDING) && !hasGlidingKey) {
            gui.drawString(font, "[Space] Glide", x, y, 0xFFCCCCCC, true);
            y += 10;
        } else if (shownKeyCount == 0 && (hero.hasEnabledModifier(player, Modifier.CONTROLLED_FLIGHT)
                || hero.hasEnabledModifier(player, Modifier.FLIGHT)
                || hero.hasEnabledModifier(player, Modifier.PROPELLED_FLIGHT))) {
            gui.drawString(font, "[Space x2] Fly", x, y, 0xFFCCCCCC, true);
            y += 10;
        }

        if (hero.hasEnabledModifier(player, Modifier.SUPER_SPEED) && data.getBool("fiskheroes:speeding")) {
            gui.drawString(font, "[Scroll] Adjust Speed", x, y, 0xFFAAAAAA, true);
        }

        // Authentic FiskHeroes circular radial charge ring around center crosshair
        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        renderCrosshairChargeRing(gui, data, spec, partialTick, screenW, screenH);
        renderAbilityProgressBar(gui, mc, player, hero, data, partialTick, screenW, screenH);
        UtilityBeltWheelHud.render(gui, mc, player, iter, data, partialTick, screenW, screenH);
        SpellSequenceHud.render(gui, screenW, screenH);
    }

    private void renderAbilityProgressBar(GuiGraphics gui, Minecraft mc, Player player, Hero hero,
                                          HeroEntityData data, float partialTick, int screenW, int screenH) {
        float barVal = 0.0F;
        for (ModifierEntry entry : hero.getEnabledModifiers(player)) {
            if (entry.modifier == Modifier.COOLDOWN) {
                JsonObject c = entry.getObject("cooldown");
                if (c != null && c.has("cooldownData")) {
                    String cdKey = c.get("cooldownData").getAsString();
                    float cur = data.getFloat(cdKey);
                    if (cur > 0.005F) {
                        barVal = Mth.clamp(1.0F - cur, 0.0F, 1.0F);
                        break;
                    }
                }
            }
        }
        if (barVal <= 0.005F) {
            for (ModifierEntry entry : hero.getEnabledModifiers(player)) {
                if (entry.modifier == Modifier.TRANSFORMATION) {
                    JsonObject t = entry.getObject("transformation");
                    if (t != null && t.has("timerData")) {
                        String timerKey = t.get("timerData").getAsString();
                        float timer = data.getInterpolatedFloat(timerKey, partialTick);
                        if (timer > 0.01F && timer < 0.99F) {
                            barVal = Mth.clamp(timer, 0.0F, 1.0F);
                            break;
                        }
                    }
                }
            }
        }

        if (barVal <= 0.005F) return;

        boolean survivalHud = mc.gameMode != null && mc.gameMode.canHurtPlayer();
        int barW;
        int bx;
        int by;
        if (survivalHud) {
            // Flush above the 10-drumstick hunger bar (and above air bubbles / mount hearts if visible)
            barW = 81;
            bx = screenW / 2 + 10;
            int rightH = Math.max(mc.gui.rightHeight, 49);
            by = screenH - rightH + 2;
        } else {
            // Creative / Spectator: centered neatly directly above the 182px hotbar
            barW = 90;
            bx = screenW / 2 - barW / 2;
            by = screenH - 30;
        }

        gui.fill(bx - 1, by - 1, bx + barW + 1, by + 5, 0xAA000000);
        gui.fill(bx, by, bx + barW, by + 4, 0x88222222);
        int fillW = Math.round(barW * Mth.clamp(barVal, 0.0F, 1.0F));
        if (fillW > 0) {
            gui.fill(bx, by, bx + fillW, by + 4, 0xFFFFC462);
            gui.fill(bx, by, bx + fillW, by + 1, 0xFFFFE599);
        }
    }

    private void renderCrosshairChargeRing(GuiGraphics gui, HeroEntityData data, HeroRendererSpec spec,
                                           float partialTick, int screenW, int screenH) {
        float beamShooting = data.getInterpolatedFloat("fiskheroes:beam_shooting", partialTick);
        float beamCharge = data.getInterpolatedFloat("fiskheroes:beam_charge", partialTick);
        float energyCharge = data.getInterpolatedFloat("fiskheroes:energy_charge", partialTick);
        float cryoCharge = data.getInterpolatedFloat("fiskheroes:cryo_charge", partialTick);
        float aimed = Math.max(
                data.getInterpolatedFloat("fiskheroes:aimed_timer", partialTick),
                data.getInterpolatedFloat("fiskheroes:aiming_timer", partialTick)
        );

        float progress = 0.0F;
        int color = 0xFFC462;
        if (beamShooting > 0.005F) {
            // Draining arc while actively firing the charged beam!
            progress = Mth.clamp(1.0F - beamShooting, 0.0F, 1.0F);
            color = spec != null ? spec.getBeamColor("fiskheroes:charged_beam", 0xFFC462) : 0xFFC462;
        } else if (beamCharge > 0.005F) {
            progress = Mth.clamp(beamCharge, 0.0F, 1.0F);
            color = spec != null ? spec.getBeamColor("fiskheroes:charged_beam", 0xFFC462) : 0xFFC462;
        } else if (energyCharge > 0.005F) {
            progress = Mth.clamp(energyCharge, 0.0F, 1.0F);
            color = spec != null ? spec.getBeamColor("fiskheroes:energy_projection", 0x33D2FF) : 0x33D2FF;
        } else if (cryoCharge > 0.005F) {
            progress = Mth.clamp(cryoCharge, 0.0F, 1.0F);
            color = 0x66EEFF;
        } else if (aimed > 0.05F) {
            progress = Mth.clamp(aimed, 0.0F, 1.0F);
            color = spec != null ? spec.getBeamColor("fiskheroes:charged_beam", 0xFFFFFF) : 0xFFFFFF;
        }

        float cx = screenW * 0.5F;
        float cy = screenH * 0.5F;

        if (progress > 0.005F) {
            gui.flush();
            float innerR = 11.0F;
            float outerR = 14.5F;
            Matrix4f mat = gui.pose().last().pose();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);

            // Dark background track ring
            drawRadialRingArc(mat, cx, cy, innerR, outerR, 1.0F, 64, 0, 0, 0, 120);
            // Colored active arc clockwise from top (-PI/2)
            int r = (color >> 16) & 0xFF;
            int g = (color >> 8) & 0xFF;
            int b = color & 0xFF;
            drawRadialRingArc(mat, cx, cy, innerR + 0.5F, outerR - 0.5F, progress, 64, r, g, b, 235);

            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    private static void drawRadialRingArc(Matrix4f mat, float cx, float cy, float innerR, float outerR,
                                          float fraction, int maxSegments, int r, int g, int b, int a) {
        int segs = Math.max(1, Math.round(maxSegments * Mth.clamp(fraction, 0.0F, 1.0F)));
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        float startAngle = (float) (-Math.PI * 0.5);
        float sweep = (float) (Math.PI * 2.0 * Mth.clamp(fraction, 0.0F, 1.0F));
        for (int i = 0; i <= segs; i++) {
            float angle = startAngle + (sweep * i / segs);
            float cos = Mth.cos(angle);
            float sin = Mth.sin(angle);
            buf.addVertex(mat, cx + cos * outerR, cy + sin * outerR, 0.0F).setColor(r, g, b, a);
            buf.addVertex(mat, cx + cos * innerR, cy + sin * innerR, 0.0F).setColor(r, g, b, a);
        }
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }
}
