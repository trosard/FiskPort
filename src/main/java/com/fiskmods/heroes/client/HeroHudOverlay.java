package com.fiskmods.heroes.client;

import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.screen.wheel.SpellSequenceHud;
import com.fiskmods.heroes.client.screen.wheel.UtilityBeltWheelHud;
import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.event.HeroPowerEngine;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import com.fiskmods.heroes.common.hero.ModifierEntry;
import com.fiskmods.heroes.common.hero.Power;
import com.fiskmods.heroes.common.item.ItemAmmoBag;
import com.fiskmods.heroes.common.item.ItemQuiver;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.item.weapon.FiskTagWeaponRegistry;
import com.fiskmods.heroes.common.item.weapon.ItemColdGun;
import com.fiskmods.heroes.common.item.weapon.ItemCompoundBow;
import com.fiskmods.heroes.common.item.weapon.ItemFirearm;
import com.fiskmods.heroes.common.item.weapon.ItemFiskTagWeapon;
import com.fiskmods.heroes.common.item.weapon.ItemLaserGun;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class HeroHudOverlay implements LayeredDraw.Layer {
    private record PowerHudDef(String type, String dataKey, String conditionKey, String colorSpec) {}

    private static final Map<String, List<PowerHudDef>> POWER_HUD_CACHE = new ConcurrentHashMap<>();
    private final Map<String, Float> dialValueState = new HashMap<>();
    private final Map<String, Float> dialFadeState = new HashMap<>();
    private float gunCrosshairSpread = -3.0F;

    public static void clearPowerHudCache() {
        POWER_HUD_CACHE.clear();
    }

    @Override
    public void render(GuiGraphics gui, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui) return;

        Font font = mc.font;
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);

        // Fullscreen Flashbang whiteout overlay (1.7.10 HudElementFlashbang)
        renderFlashbangOverlay(gui, data, partialTick, screenW, screenH);

        // Full-screen scope & non-suit weapon/archery/treadmill HUDs render regardless of worn suit
        boolean scopingChronos = ItemLaserGun.isScopingChronos(player) || isScopingFiskTagWeapon(player, data);
        if (scopingChronos) {
            renderChronosScope(gui, screenW, screenH);
        } else {
            renderGunCrosshair(gui, mc, player, data, partialTick, screenW, screenH);
        }
        renderWeaponHud(gui, font, player, data, screenW, screenH);
        renderQuiverHud(gui, font, player, screenW, screenH);
        renderTreadmillHud(gui, font, player, data, screenW, screenH);

        HeroIteration iter = HeroTracker.iter(player);
        if (iter == null) {
            renderStatusEffects(gui, font, player, null, data, 8, 8);
            return;
        }

        Hero hero = iter.hero;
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
        // Deduplicate ability slots -1 (LMB) and 1..5 matching 1.7.10 KeyBindTranslator (last active mapping wins per slot)
        String leftClickKeyId = null;
        String[] activeKeyForSlot = new String[6];
        for (Map.Entry<String, Integer> entry : hero.getKeyBindings().entrySet()) {
            int slot = entry.getValue();
            if (slot != -1 && (slot < 1 || slot > 5)) continue;
            String keyId = entry.getKey();
            if (!hero.isKeyBindActive(player, keyId)) continue;
            if (slot == -1) {
                leftClickKeyId = keyId;
            } else {
                activeKeyForSlot[slot] = keyId;
            }
        }
        if (leftClickKeyId != null) {
            String lmb = Component.translatable("key.desc.lmb").getString();
            if (lmb.equals("key.desc.lmb")) {
                lmb = "LMB";
            }
            String label = Component.translatable(hero.getKeyName(leftClickKeyId)).getString();
            String row = "[" + lmb + "] " + label;
            gui.drawString(font, row, x, y, 0xFFEEEEEE, true);
            y += 10;
            shownKeyCount++;
        }
        for (int slot = 1; slot <= 5; slot++) {
            String keyId = activeKeyForSlot[slot];
            if (keyId == null) continue;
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
            ItemStack held = player.getMainHandItem();
            String actionLabel;
            if (!held.isEmpty()) {
                actionLabel = "Store " + ChatFormatting.stripFormatting(held.getHoverName().getString());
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
            y += 10;
        }

        // Status Effects HUD (Velocity-9 / Eternium Weakness) stacked neatly below keybinds
        renderStatusEffects(gui, font, player, hero, data, x, y + 4);

        // Authentic FiskHeroes circular radial charge ring around center crosshair
        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
        if (!scopingChronos) {
            boolean drewHardcodedRing = renderCrosshairChargeRing(gui, data, spec, partialTick, screenW, screenH);
            renderGenericPowerHuds(gui, hero, data, spec, partialTick, screenW, screenH, drewHardcodedRing);
        }
        renderPowerIcons(gui, font, player, hero, data, screenW, screenH);
        renderSpeedBars(gui, mc, font, player, hero, data, screenW, screenH);
        renderShieldIndicator(gui, font, player, hero, data, screenW, screenH);
        renderAbilityProgressBar(gui, mc, player, hero, data, partialTick, screenW, screenH);
        UtilityBeltWheelHud.render(gui, mc, player, iter, data, partialTick, screenW, screenH);
        SpellSequenceHud.render(gui, screenW, screenH);
    }

    private void renderFlashbangOverlay(GuiGraphics gui, HeroEntityData data, float partialTick, int screenW, int screenH) {
        int ticks = data.getStatusEffectTicks("flashbang");
        if (ticks <= 0) return;
        float f = Math.max(0.0F, ticks - partialTick);
        float alpha = Mth.clamp(Math.min(f / 20.0F, 0.9F + Mth.sin(f / 8.0F) * 0.1F), 0.0F, 1.0F);
        int a = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);
        if (a <= 0) return;
        gui.fill(0, 0, screenW, screenH, (a << 24) | 0xFFFFFF);
    }

    private void renderGunCrosshair(GuiGraphics gui, Minecraft mc, Player player, HeroEntityData data,
                                    float partialTick, int screenW, int screenH) {
        if (!mc.options.getCameraType().isFirstPerson()) {
            gunCrosshairSpread = -3.0F;
            return;
        }
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty() || !(stack.getItem() instanceof ItemFirearm)) {
            gunCrosshairSpread = Mth.lerp(0.25F, gunCrosshairSpread, -3.0F);
            if (Math.abs(gunCrosshairSpread + 3.0F) < 0.02F) {
                gunCrosshairSpread = -3.0F;
            }
            return;
        }

        float baseSpread = stack.is(ModItems.DESERT_EAGLE.get()) ? 1.5F : 1.0F;
        if (ItemFirearm.isDual(stack)) baseSpread *= 1.3F;
        if (player.isShiftKeyDown()) baseSpread *= 0.72F;
        if (player.getDeltaMovement().horizontalDistanceSqr() > 0.008) baseSpread += 0.45F;
        float recoil = Math.max(0.0F, data.getInterpolatedFloat("fiskheroes:recoil", partialTick));
        float target = baseSpread * 3.5F + recoil * 4.5F;
        gunCrosshairSpread = Mth.lerp(0.28F, gunCrosshairSpread, target);

        float spread = Math.max(2.0F, gunCrosshairSpread);
        boolean targetingLiving = mc.crosshairPickEntity instanceof LivingEntity;
        int col = targetingLiving ? 0xE6FF3333 : 0xDCFFFFFF;
        int shadow = 0x99000000;

        int cx = screenW / 2;
        int cy = screenH / 2;
        int gap = Math.round(spread);
        int len = 5;

        // Top tick
        gui.fill(cx - 1, cy - gap - len, cx + 1, cy - gap, shadow);
        gui.fill(cx, cy - gap - len, cx + 1, cy - gap, col);
        // Bottom tick
        gui.fill(cx - 1, cy + gap + 1, cx + 1, cy + gap + len + 1, shadow);
        gui.fill(cx, cy + gap + 1, cx + 1, cy + gap + len + 1, col);
        // Left tick
        gui.fill(cx - gap - len, cy - 1, cx - gap, cy + 1, shadow);
        gui.fill(cx - gap - len, cy, cx - gap, cy + 1, col);
        // Right tick
        gui.fill(cx + gap + 1, cy - 1, cx + gap + len + 1, cy + 1, shadow);
        gui.fill(cx + gap + 1, cy, cx + gap + len + 1, cy + 1, col);
        // Center dot
        gui.fill(cx - 1, cy - 1, cx + 2, cy + 2, shadow);
        gui.fill(cx, cy, cx + 1, cy + 1, targetingLiving ? 0xFFFF4444 : 0xFFFFFFFF);
    }

    private record PowerIconEntry(String code, boolean active, boolean disabled, float cooldownFrac) {}

    private void renderPowerIcons(GuiGraphics gui, Font font, Player player, Hero hero,
                                  HeroEntityData data, int screenW, int screenH) {
        List<PowerIconEntry> entries = new ArrayList<>();
        addPowerIconIfPresent(entries, player, hero, data, Modifier.SUPER_SPEED, "SPD", data.getBool("fiskheroes:speeding"), null);
        addPowerIconIfPresent(entries, player, hero, data, Modifier.CONTROLLED_FLIGHT, "FLY", data.getBool("fiskheroes:flying"), null);
        if (!hero.hasEnabledModifier(player, Modifier.CONTROLLED_FLIGHT)) {
            addPowerIconIfPresent(entries, player, hero, data, Modifier.FLIGHT, "FLY", data.getBool("fiskheroes:flying"), null);
        }
        addPowerIconIfPresent(entries, player, hero, data, Modifier.INTANGIBILITY, "PHZ", data.getBool("fiskheroes:intangible"), "fiskheroes:dyn/intangibility_cooldown");
        addPowerIconIfPresent(entries, player, hero, data, Modifier.INVISIBILITY, "INV", data.getBool("fiskheroes:invisible"), null);
        addPowerIconIfPresent(entries, player, hero, data, Modifier.SHADOWFORM, "SHD", data.getBool("fiskheroes:shadowform"), "fiskheroes:dyn/shadowform_cooldown");
        addPowerIconIfPresent(entries, player, hero, data, Modifier.SIZE_MANIPULATION, "SIZ", Math.abs(data.getFloat("fiskheroes:scale") - 1.0F) > 0.05F, "fiskheroes:dyn/giant_mode_cooldown");
        addPowerIconIfPresent(entries, player, hero, data, Modifier.TELEKINESIS, "TK", data.getBool("fiskheroes:telekinesis"), null);
        addPowerIconIfPresent(entries, player, hero, data, Modifier.TELEPORTATION, "TP", data.getByte("fiskheroes:teleport_delay") > 0, null);
        addPowerIconIfPresent(entries, player, hero, data, Modifier.SLOW_MOTION, "SLW", data.getBool("fiskheroes:slow_motion"), null);
        addPowerIconIfPresent(entries, player, hero, data, Modifier.GRAVITY_MANIPULATION, "GRV", data.getBool("fiskheroes:gravity_manip"), null);
        addPowerIconIfPresent(entries, player, hero, data, Modifier.SHIELD, "SHL", data.getBool("fiskheroes:shield"), null);
        addPowerIconIfPresent(entries, player, hero, data, Modifier.TENTACLES, "TNT", data.getBool("fiskheroes:tentacles_deployed"), null);
        addPowerIconIfPresent(entries, player, hero, data, Modifier.WALL_CRAWLING, "WLC", data.getBool("fiskheroes:wall_crawling"), null);
        addPowerIconIfPresent(entries, player, hero, data, Modifier.HEAT_VISION, "HV", data.getBool("fiskheroes:heat_vision"), null);
        addPowerIconIfPresent(entries, player, hero, data, Modifier.CHARGED_BEAM, "BM", data.getFloat("fiskheroes:beam_shooting") > 0.01F || data.getFloat("fiskheroes:beam_charge") > 0.01F, null);
        addPowerIconIfPresent(entries, player, hero, data, Modifier.ENERGY_PROJECTION, "EP", data.getBool("fiskheroes:energy_projection"), null);
        addPowerIconIfPresent(entries, player, hero, data, Modifier.SONIC_WAVES, "SNC", data.getBool("fiskheroes:sonic_waves"), null);
        addPowerIconIfPresent(entries, player, hero, data, Modifier.LIGHTNING_CAST, "LC", data.getCooldown("lightning_cast") > 0, null);
        addPowerIconIfPresent(entries, player, hero, data, Modifier.SHADOWDOME, "DOM", data.getFloat("fiskheroes:lightsout_timer") > 0.01F, null);
        addPowerIconIfPresent(entries, player, hero, data, Modifier.METAL_SKIN, "MTL", data.getBool("fiskheroes:metal_skin"), "fiskheroes:dyn/steel_cooldown");

        if (entries.isEmpty()) return;

        int slotW = 20;
        int slotH = 16;
        int gap = 2;
        int maxShown = Math.min(entries.size(), 8);
        int totalW = maxShown * slotW + (maxShown - 1) * gap;
        int startX = screenW - totalW - 8;
        int y = 8;

        for (int i = 0; i < maxShown; i++) {
            PowerIconEntry entry = entries.get(i);
            int bx = startX + i * (slotW + gap);

            // Outer frame & backing
            gui.fill(bx, y, bx + slotW, y + slotH, 0xB8000000);
            int borderCol;
            int textCol;
            if (entry.disabled) {
                borderCol = 0xCCDD3333;
                textCol = 0xFFFF6666;
            } else if (entry.active) {
                borderCol = 0xEE55FFAA;
                textCol = 0xFFCCFFDD;
            } else {
                borderCol = 0x88667788;
                textCol = 0xFFCCCCCC;
            }
            gui.fill(bx, y, bx + slotW, y + 1, borderCol);
            gui.fill(bx, y + slotH - 1, bx + slotW, y + slotH, borderCol);
            gui.fill(bx, y, bx + 1, y + slotH, borderCol);
            gui.fill(bx + slotW - 1, y, bx + slotW, y + slotH, borderCol);

            if (entry.cooldownFrac > 0.01F) {
                int ch = Math.round((slotH - 2) * Mth.clamp(entry.cooldownFrac, 0.0F, 1.0F));
                gui.fill(bx + 1, y + slotH - 1 - ch, bx + slotW - 1, y + slotH - 1, 0x88FF8833);
            } else if (entry.disabled) {
                gui.fill(bx + 1, y + 1, bx + slotW - 1, y + slotH - 1, 0x55881111);
            } else if (entry.active) {
                gui.fill(bx + 1, y + 1, bx + slotW - 1, y + slotH - 1, 0x4433AA66);
            }

            gui.pose().pushPose();
            float scale = 0.65F;
            int tw = font.width(entry.code);
            gui.pose().translate(bx + (slotW - tw * scale) * 0.5F, y + (slotH - 7 * scale) * 0.5F + 0.5F, 0.0F);
            gui.pose().scale(scale, scale, 1.0F);
            gui.drawString(font, entry.code, 0, 0, textCol, true);
            gui.pose().popPose();
        }
    }

    private static void addPowerIconIfPresent(List<PowerIconEntry> out, Player player, Hero hero, HeroEntityData data,
                                              Modifier mod, String code, boolean active, String cdKey) {
        boolean hasAny = hero.getModifierEntries().anyMatch(e -> e.modifier == mod);
        if (!hasAny) return;
        boolean enabled = hero.hasEnabledModifier(player, mod);
        boolean disabled = !enabled;
        if (mod == Modifier.SUPER_SPEED && (data.hasStatusEffect("speed_dampener") || data.hasStatusEffect("speed_sickness"))) {
            disabled = true;
        }
        if (mod == Modifier.INTANGIBILITY && data.hasStatusEffect("phase_suppressant")) {
            disabled = true;
        }
        if (data.hasStatusEffect("tutridium") || data.hasStatusEffect("eternium")) {
            disabled = true;
        }
        float cdFrac = 0.0F;
        if (cdKey != null) {
            cdFrac = Mth.clamp(data.getFloat(cdKey), 0.0F, 1.0F);
        } else if (mod == Modifier.SHIELD) {
            int sc = data.getInt("fiskheroes:shield_cooldown");
            if (sc > 0) cdFrac = Mth.clamp(sc / 100.0F, 0.0F, 1.0F);
        } else if (mod == Modifier.LIGHTNING_CAST) {
            int lc = data.getCooldown("lightning_cast");
            if (lc > 0) cdFrac = Mth.clamp(lc / 40.0F, 0.0F, 1.0F);
        }
        out.add(new PowerIconEntry(code, active && !disabled, disabled, cdFrac));
    }

    private void renderGenericPowerHuds(GuiGraphics gui, Hero hero, HeroEntityData data, HeroRendererSpec spec,
                                        float partialTick, int screenW, int screenH, boolean drewHardcodedRing) {
        float cx = screenW * 0.5F;
        float cy = screenH * 0.5F;
        int idx = 0;

        for (Power power : hero.getPowers()) {
            List<PowerHudDef> huds = loadPowerHudDefs(power.getName());
            for (PowerHudDef hud : huds) {
                idx++;
                if (!"CIRCLE".equals(hud.type) && !"DIAL".equals(hud.type)) continue;

                boolean condOk = true;
                if (hud.conditionKey != null && !hud.conditionKey.isEmpty()) {
                    condOk = data.getBool(hud.conditionKey) || data.getFloat(hud.conditionKey) > 0.01F;
                }

                float rawVal = hud.dataKey != null && !hud.dataKey.isEmpty()
                        ? data.getInterpolatedFloat(hud.dataKey, partialTick)
                        : 0.0F;

                String stateKey = power.getName() + "#" + idx;
                int rgb = resolveHudColor(hud.colorSpec, spec);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;

                if ("CIRCLE".equals(hud.type)) {
                    if (!condOk || rawVal <= 0.005F) continue;
                    // Avoid double-drawing when the inner hardcoded charge ring already represents this exact DataVar
                    if (drewHardcodedRing && isHardcodedRingKey(hud.dataKey)) continue;
                    float frac = Mth.clamp(rawVal, 0.0F, 1.0F);
                    float edgeAlpha = frac >= 0.999F ? 1.0F : Mth.clamp(Math.min(frac / 0.2F, (1.0F - frac) / 0.1F), 0.15F, 1.0F);
                    int a = Math.round(edgeAlpha * 0.72F * 255.0F);

                    gui.flush();
                    Matrix4f mat = gui.pose().last().pose();
                    RenderSystem.enableBlend();
                    RenderSystem.defaultBlendFunc();
                    RenderSystem.disableCull();
                    RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                    RenderSystem.setShader(GameRenderer::getPositionColorShader);

                    drawRadialRingArc(mat, cx, cy, 15.5F, 20.5F, 1.0F, 64, 0, 0, 0, Math.round(edgeAlpha * 42.0F));
                    drawRadialRingArc(mat, cx, cy, 16.0F, 20.0F, frac, 64, r, g, b, a);

                    RenderSystem.enableCull();
                    RenderSystem.disableBlend();
                } else if ("DIAL".equals(hud.type)) {
                    float prevFade = dialFadeState.getOrDefault(stateKey, 0.0F);
                    float nextFade = condOk ? Math.min(1.0F, prevFade + 0.14F) : Math.max(0.0F, prevFade - 0.14F);
                    dialFadeState.put(stateKey, nextFade);

                    float prevVar = dialValueState.getOrDefault(stateKey, 0.0F);
                    float target = Mth.clamp(rawVal, -1.0F, 1.0F);
                    float nextVar = prevVar + (target - prevVar) / 3.0F;
                    if (Math.abs(nextVar) < 0.001F) nextVar = 0.0F;
                    dialValueState.put(stateKey, nextVar);

                    if (nextFade <= 0.01F) continue;

                    gui.flush();
                    Matrix4f mat = gui.pose().last().pose();
                    RenderSystem.enableBlend();
                    RenderSystem.defaultBlendFunc();
                    RenderSystem.disableCull();
                    RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                    RenderSystem.setShader(GameRenderer::getPositionColorShader);

                    float maxDeg = 120.0F;
                    float innerR = 16.0F;
                    float outerR = 26.0F;
                    // Track arc centered at top (-90 deg) from -120..+120 deg
                    drawAngleRangeArc(mat, cx, cy, innerR, outerR, -90.0F - maxDeg, -90.0F + maxDeg,
                            0, 0, 0, Math.round(nextFade * 0.18F * 255.0F));
                    // Active arc from top (-90 deg) to (-90 + maxDeg * nextVar)
                    float endDeg = -90.0F + maxDeg * nextVar;
                    float a0 = Math.min(-90.0F, endDeg);
                    float a1 = Math.max(-90.0F, endDeg);
                    if (a1 - a0 > 0.5F) {
                        drawAngleRangeArc(mat, cx, cy, innerR, outerR, a0, a1,
                                r, g, b, Math.round(nextFade * 0.72F * 255.0F));
                    }
                    // Needle indicator tick
                    drawAngleRangeArc(mat, cx, cy, innerR - 0.5F, outerR + 1.5F, endDeg - 2.0F, endDeg + 2.0F,
                            0, 0, 0, Math.round(nextFade * 0.65F * 255.0F));

                    RenderSystem.enableCull();
                    RenderSystem.disableBlend();
                }
            }
        }
    }

    private static boolean isHardcodedRingKey(String key) {
        if (key == null) return false;
        String k = key.toLowerCase(Locale.ROOT);
        return k.endsWith("beam_charge") || k.endsWith("energy_charge") || k.endsWith("cryo_charge") || k.endsWith("aimed_timer");
    }

    private static int resolveHudColor(String colorSpec, HeroRendererSpec spec) {
        if (colorSpec == null || colorSpec.isEmpty()) return 0xFF4444;
        String trimmed = colorSpec.trim();
        if (trimmed.startsWith("0x") || trimmed.startsWith("0X") || trimmed.startsWith("#")) {
            String hex = trimmed.startsWith("#") ? trimmed.substring(1) : trimmed.substring(2);
            try {
                return Integer.parseInt(hex, 16) & 0xFFFFFF;
            } catch (NumberFormatException ignored) {}
        }
        if (spec != null) {
            return spec.getBeamColor(trimmed, 0xFF4444);
        }
        return 0xFF4444;
    }

    private static List<PowerHudDef> loadPowerHudDefs(String powerId) {
        if (powerId == null || powerId.isEmpty()) return Collections.emptyList();
        return POWER_HUD_CACHE.computeIfAbsent(powerId.toLowerCase(Locale.ROOT), key -> {
            try {
                int colon = key.indexOf(':');
                String domain = colon > 0 ? key.substring(0, colon) : "fiskheroes";
                String path = colon > 0 ? key.substring(colon + 1) : key;
                if (path.endsWith(".json")) path = path.substring(0, path.length() - 5);
                String json = HeroPackResourceIndex.INSTANCE.readString(domain, "data/powers/" + path + ".json");
                if (json == null) return Collections.emptyList();
                JsonObject root = JsonParser.parseString(HeroPackResourceIndex.stripBom(json)).getAsJsonObject();
                if (!root.has("hud") || !root.get("hud").isJsonArray()) return Collections.emptyList();
                JsonArray arr = root.getAsJsonArray("hud");
                List<PowerHudDef> out = new ArrayList<>();
                for (JsonElement el : arr) {
                    if (!el.isJsonObject()) continue;
                    JsonObject obj = el.getAsJsonObject();
                    String type = obj.has("type") && obj.get("type").isJsonPrimitive()
                            ? obj.get("type").getAsString().toUpperCase(Locale.ROOT) : "";
                    String dataKey = obj.has("data") && obj.get("data").isJsonPrimitive()
                            ? obj.get("data").getAsString() : null;
                    String condKey = obj.has("condition") && obj.get("condition").isJsonPrimitive()
                            ? obj.get("condition").getAsString() : null;
                    String color = obj.has("color") && obj.get("color").isJsonPrimitive()
                            ? obj.get("color").getAsString() : null;
                    out.add(new PowerHudDef(type, dataKey, condKey, color));
                }
                return out;
            } catch (Throwable ignored) {
                return Collections.emptyList();
            }
        });
    }

    private static void drawAngleRangeArc(Matrix4f mat, float cx, float cy, float innerR, float outerR,
                                          float startDeg, float endDeg, int r, int g, int b, int a) {
        if (endDeg <= startDeg || a <= 0) return;
        int segs = Math.max(2, Math.round((endDeg - startDeg) / 4.0F));
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= segs; i++) {
            float deg = startDeg + ((endDeg - startDeg) * i / segs);
            float rad = (float) Math.toRadians(deg);
            float cos = Mth.cos(rad);
            float sin = Mth.sin(rad);
            buf.addVertex(mat, cx + cos * outerR, cy + sin * outerR, 0.0F).setColor(r, g, b, a);
            buf.addVertex(mat, cx + cos * innerR, cy + sin * innerR, 0.0F).setColor(r, g, b, a);
        }
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    private void renderSpeedBars(GuiGraphics gui, Minecraft mc, Font font, Player player, Hero hero,
                                 HeroEntityData data, int screenW, int screenH) {
        if (!hero.hasEnabledModifier(player, Modifier.SUPER_SPEED) || !data.getBool("fiskheroes:speeding")) {
            return;
        }

        int maxLvl = Math.max(1, HeroPowerEngine.getMaxSpeedLevel(player, hero, data));
        int curLvl = Mth.clamp(data.getByte("fiskheroes:speed"), 1, maxLvl);
        float xpProgress = Mth.clamp(data.getFloat("fiskheroes:speed_experience_bar"), 0.0F, 1.0F);
        int xpLvl = Math.max(0, data.getByte("fiskheroes:speed_experience_level"));

        boolean survivalHud = mc.gameMode != null && mc.gameMode.canHurtPlayer();
        int barW = 81;
        int bx;
        int by;
        if (survivalHud) {
            // Left side stacked neatly above hearts / armor so it never overlaps the right-side ability bar
            bx = screenW / 2 - 91;
            int leftH = Math.max(mc.gui.leftHeight, 49);
            by = screenH - leftH - 2;
        } else {
            // Creative / Spectator: centered neatly above ability bar (screenH - 30) and hotbar
            bx = screenW / 2 - barW / 2;
            by = screenH - 42;
        }

        // Segmented speed level pips
        int pips = Math.min(maxLvl, 12);
        int filledPips = maxLvl <= 12
                ? curLvl
                : Math.max(1, Math.round((curLvl / (float) maxLvl) * pips));
        int gap = 1;
        int pipW = Math.max(2, (barW - gap * (pips - 1)) / pips);
        int totalPipW = pipW * pips + gap * (pips - 1);
        int pipStartX = bx + (barW - totalPipW) / 2;

        gui.fill(pipStartX - 1, by - 1, pipStartX + totalPipW + 1, by + 5, 0xAA000000);
        for (int i = 0; i < pips; i++) {
            int px = pipStartX + i * (pipW + gap);
            boolean active = i < filledPips;
            int fillCol = active ? 0xFFFFD84A : 0x66333333;
            gui.fill(px, by, px + pipW, by + 4, fillCol);
            if (active) {
                gui.fill(px, by, px + pipW, by + 1, 0xFFFFF2A6);
            }
        }

        // Thin yellow Speed XP bar directly underneath the pips
        int xpY = by + 6;
        gui.fill(bx - 1, xpY - 1, bx + barW + 1, xpY + 3, 0xAA000000);
        gui.fill(bx, xpY, bx + barW, xpY + 2, 0x88222222);
        int fillW = Math.round(barW * xpProgress);
        if (fillW > 0) {
            gui.fill(bx, xpY, bx + fillW, xpY + 2, 0xFFFFEE55);
        }

        // Compact speed readout label above pips
        String label = xpLvl > 0 ? ("SPD " + curLvl + "/" + maxLvl + "  XP " + xpLvl) : ("SPD " + curLvl + "/" + maxLvl);
        gui.pose().pushPose();
        float scale = 0.72F;
        gui.pose().translate(bx, by - 7, 0.0F);
        gui.pose().scale(scale, scale, 1.0F);
        gui.drawString(font, label, 0, 0, 0xFFFFE57F, true);
        gui.pose().popPose();
    }

    private void renderShieldIndicator(GuiGraphics gui, Font font, Player player, Hero hero,
                                       HeroEntityData data, int screenW, int screenH) {
        if (!hero.hasEnabledModifier(player, Modifier.SHIELD)) return;

        boolean shieldActive = data.getBool("fiskheroes:shield");
        boolean blocking = data.getBool("fiskheroes:shield_blocking");
        float damage = Mth.clamp(data.getFloat("fiskheroes:shield_damage"), 0.0F, 1.0F);
        int cooldown = Math.max(0, data.getInt("fiskheroes:shield_cooldown"));
        if (!shieldActive && !blocking && damage <= 0.005F && cooldown <= 0) return;

        float integrity = Mth.clamp(1.0F - damage, 0.0F, 1.0F);
        boolean onCooldown = cooldown > 0;
        float flash = onCooldown ? (0.55F + 0.45F * Mth.sin(cooldown * (float) Math.PI / 8.0F)) : 1.0F;
        int alphaByte = Math.round(Mth.clamp(flash, 0.25F, 1.0F) * 255.0F);
        int alphaMask = alphaByte << 24;

        boolean hasEquipment = hero.hasEnabledModifier(player, Modifier.EQUIPMENT);
        int barW = 58;
        int bx = screenW / 2 - barW / 2;
        int by = screenH / 2 + (hasEquipment ? 42 : 22);

        gui.fill(bx - 1, by - 1, bx + barW + 1, by + 5, 0xBB000000);
        gui.fill(bx, by, bx + barW, by + 4, onCooldown ? 0xAA3A1111 : 0xAA162238);
        int fillW = onCooldown ? barW : Math.round(barW * integrity);
        if (fillW > 0) {
            int barCol;
            int hiCol;
            if (onCooldown) {
                barCol = alphaMask | 0xE04038;
                hiCol = alphaMask | 0xFF8C7A;
            } else if (blocking) {
                barCol = 0xFFFFD15C;
                hiCol = 0xFFFFF0A8;
            } else {
                barCol = 0xFF4CA8FF;
                hiCol = 0xFF9AD4FF;
            }
            gui.fill(bx, by, bx + fillW, by + 4, barCol);
            gui.fill(bx, by, bx + fillW, by + 1, hiCol);
        }

        // Gold/red border trim
        int trimCol = onCooldown ? (alphaMask | 0xFF6644) : 0xFFD9A93E;
        gui.fill(bx - 1, by - 1, bx + barW + 1, by, trimCol);
        gui.fill(bx - 1, by + 4, bx + barW + 1, by + 5, trimCol);

        String label;
        int textCol;
        if (onCooldown) {
            int secs = Math.max(1, (cooldown + 19) / 20);
            label = "SHIELD (" + secs + "s)";
            textCol = alphaMask | 0xFF9988;
        } else if (blocking) {
            label = "SHIELD BLOCK";
            textCol = 0xFFFFE082;
        } else {
            label = "SHIELD";
            textCol = 0xFFAAD8FF;
        }
        gui.pose().pushPose();
        float scale = 0.65F;
        int lw = font.width(label);
        gui.pose().translate(screenW * 0.5F - lw * scale * 0.5F, by + 6.5F, 0.0F);
        gui.pose().scale(scale, scale, 1.0F);
        gui.drawString(font, label, 0, 0, textCol, true);
        gui.pose().popPose();
    }

    private void renderChronosScope(GuiGraphics gui, int screenW, int screenH) {
        gui.flush();
        float cx = screenW * 0.5F;
        float cy = screenH * 0.5F;
        float apertureR = Math.min(screenW, screenH) * 0.40F;
        float haloR = apertureR * 0.86F;
        float outerR = (float) Math.hypot(screenW, screenH) * 0.65F;
        int segments = 64;

        Matrix4f mat = gui.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < segments; i++) {
            float a0 = (float) (Math.PI * 2.0 * i / segments);
            float a1 = (float) (Math.PI * 2.0 * (i + 1) / segments);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            // Outer opaque dark mask outside the scope lens
            buf.addVertex(mat, cx + c0 * apertureR, cy + s0 * apertureR, 0.0F).setColor(0, 0, 0, 240);
            buf.addVertex(mat, cx + c0 * outerR, cy + s0 * outerR, 0.0F).setColor(0, 0, 0, 250);
            buf.addVertex(mat, cx + c1 * outerR, cy + s1 * outerR, 0.0F).setColor(0, 0, 0, 250);
            buf.addVertex(mat, cx + c1 * apertureR, cy + s1 * apertureR, 0.0F).setColor(0, 0, 0, 240);

            // Soft inner lens vignette halo
            buf.addVertex(mat, cx + c0 * haloR, cy + s0 * haloR, 0.0F).setColor(0, 0, 0, 0);
            buf.addVertex(mat, cx + c0 * apertureR, cy + s0 * apertureR, 0.0F).setColor(0, 0, 0, 175);
            buf.addVertex(mat, cx + c1 * apertureR, cy + s1 * apertureR, 0.0F).setColor(0, 0, 0, 175);
            buf.addVertex(mat, cx + c1 * haloR, cy + s1 * haloR, 0.0F).setColor(0, 0, 0, 0);
        }
        MeshData maskMesh = buf.build();
        if (maskMesh != null) {
            BufferUploader.drawWithShader(maskMesh);
        }

        // Crisp subtle amber/gold scope ring
        drawRadialRingArc(mat, cx, cy, apertureR - 1.2F, apertureR + 0.8F, 1.0F, 64, 255, 190, 80, 180);

        RenderSystem.enableCull();
        RenderSystem.disableBlend();

        // Crosshair hairlines & range ticks
        int icx = screenW / 2;
        int icy = screenH / 2;
        int span = Math.round(apertureR);
        gui.fill(icx - span, icy, icx - 4, icy + 1, 0xCC111111);
        gui.fill(icx + 5, icy, icx + span, icy + 1, 0xCC111111);
        gui.fill(icx, icy - span, icx + 1, icy - 4, 0xCC111111);
        gui.fill(icx, icy + 5, icx + 1, icy + span, 0xCC111111);
        // Center amber reticle dot
        gui.fill(icx - 1, icy - 1, icx + 2, icy + 2, 0xFFFFB833);
        // Mildot ticks
        for (int step = 16; step < span - 8; step += 16) {
            gui.fill(icx + step, icy - 2, icx + step + 1, icy + 3, 0xAAFFCC66);
            gui.fill(icx - step, icy - 2, icx - step + 1, icy + 3, 0xAAFFCC66);
            gui.fill(icx - 2, icy + step, icx + 3, icy + step + 1, 0xAAFFCC66);
            gui.fill(icx - 2, icy - step, icx + 3, icy - step + 1, 0xAAFFCC66);
        }
    }

    private static boolean isScopingFiskTagWeapon(Player player, HeroEntityData data) {
        if (!data.getBool("fiskheroes:scoping")) return false;
        ItemStack stack = findHeldMatching(player, ItemFiskTagWeapon.class);
        if (stack.isEmpty()) return false;
        FiskTagWeaponRegistry.WeaponDef def = ItemFiskTagWeapon.getWeaponDef(stack);
        return def != null && def.canScope();
    }

    private void renderWeaponHud(GuiGraphics gui, Font font, Player player, HeroEntityData data, int screenW, int screenH) {
        ItemStack held = findHeldMatching(player, ItemFirearm.class);
        if (!held.isEmpty()) {
            int bagBullets = ItemAmmoBag.countTotalBullets(player);
            int invBullets = countLooseBullets(player);
            int totalBullets = bagBullets + invBullets;
            String line1 = "AMMO: " + totalBullets;
            boolean hasFireMode = held.is(ModItems.BERETTA_93R.get());

            if (hasFireMode) {
                String line2 = "MODE: " + ItemFirearm.getFireModeName(held);
                int boxW = Math.max(font.width(line1), font.width(line2)) + 12;
                int bx = screenW - boxW - 10;
                int by = screenH - 36;
                gui.fill(bx, by, bx + boxW, by + 26, 0xAA000000);
                gui.fill(bx, by, bx + 2, by + 26, totalBullets > 0 ? 0xFFFFC44D : 0xFFFF4D4D);
                gui.drawString(font, line1, bx + 6, by + 4, totalBullets > 0 ? 0xFFFFFFFF : 0xFFFF7777, true);
                gui.drawString(font, line2, bx + 6, by + 14, 0xFFFFD877, true);
            } else {
                int boxW = font.width(line1) + 12;
                int bx = screenW - boxW - 10;
                int by = screenH - 28;
                gui.fill(bx, by, bx + boxW, by + 18, 0xAA000000);
                gui.fill(bx, by, bx + 2, by + 18, totalBullets > 0 ? 0xFFFFC44D : 0xFFFF4D4D);
                gui.drawString(font, line1, bx + 6, by + 5, totalBullets > 0 ? 0xFFFFFFFF : 0xFFFF7777, true);
            }
            return;
        }

        ItemStack fiskTag = findHeldMatching(player, ItemFiskTagWeapon.class);
        if (!fiskTag.isEmpty()) {
            FiskTagWeaponRegistry.WeaponDef def = ItemFiskTagWeapon.getWeaponDef(fiskTag);
            if (def != null && (def.hasProjectiles()
                    || "DOUBLE".equalsIgnoreCase(def.holdingPose())
                    || "DUAL".equalsIgnoreCase(def.holdingPose()))) {
                int ammo = ItemFiskTagWeapon.getAmmo(fiskTag, def);
                int maxAmmo = Math.max(1, def.maxAmmo());
                boolean reloading = data.getFloat("fiskheroes:reload_timer") > 0.01F
                        && player.getCooldowns().isOnCooldown(fiskTag.getItem());
                String line1;
                int line1Color;
                int accentColor;
                if (reloading) {
                    line1 = "RELOADING...";
                    line1Color = 0xFFFFE57F;
                    accentColor = 0xFFFFD54F;
                } else if (ammo <= 0 && !player.getAbilities().instabuild) {
                    line1 = "AMMO: 0 / " + maxAmmo + " [R]";
                    line1Color = 0xFFFF7777;
                    accentColor = 0xFFFF4D4D;
                } else {
                    line1 = "AMMO: " + ammo + " / " + maxAmmo;
                    line1Color = 0xFFFFFFFF;
                    accentColor = 0xFFFFC44D;
                }
                boolean showScope = def.canScope() && data.getBool("fiskheroes:scoping");
                if (showScope) {
                    String line2 = "SCOPE: ON";
                    int boxW = Math.max(font.width(line1), font.width(line2)) + 12;
                    int bx = screenW - boxW - 10;
                    int by = screenH - 36;
                    gui.fill(bx, by, bx + boxW, by + 26, 0xAA000000);
                    gui.fill(bx, by, bx + 2, by + 26, 0xFF55EEFF);
                    gui.drawString(font, line1, bx + 6, by + 4, line1Color, true);
                    gui.drawString(font, line2, bx + 6, by + 14, 0xFFAAFFFF, true);
                } else {
                    int boxW = font.width(line1) + 12;
                    int bx = screenW - boxW - 10;
                    int by = screenH - 28;
                    gui.fill(bx, by, bx + boxW, by + 18, 0xAA000000);
                    gui.fill(bx, by, bx + 2, by + 18, accentColor);
                    gui.drawString(font, line1, bx + 6, by + 5, line1Color, true);
                }
                return;
            }
        }

        ItemStack coldGun = findHeldMatching(player, ItemColdGun.class);
        if (!coldGun.isEmpty()) {
            String mode = ItemColdGun.getFireModeName(coldGun);
            String label = "MODE: " + mode;
            int boxW = font.width(label) + 12;
            int bx = screenW - boxW - 10;
            int by = screenH - 28;
            gui.fill(bx, by, bx + boxW, by + 18, 0xAA000000);
            gui.fill(bx, by, bx + 2, by + 18, 0xFF66EEFF);
            gui.drawString(font, label, bx + 6, by + 5, 0xFFA8F4FF, true);
        }
    }

    private void renderQuiverHud(GuiGraphics gui, Font font, Player player, int screenW, int screenH) {
        ItemStack bow = findHeldMatching(player, ItemCompoundBow.class);
        if (bow.isEmpty()) return;

        ItemStack preview = ItemQuiver.getSelectedArrowPreview(player);
        String label = !preview.isEmpty()
                ? ChatFormatting.stripFormatting(preview.getHoverName().getString())
                : ItemCompoundBow.getSelectedMode(bow).displayName;
        if (label == null || label.isEmpty()) {
            label = "Normal";
        }

        int textW = font.width(label);
        int boxW = 24 + textW + 6;
        int bx = screenW / 2 + 98;
        int by = screenH - 22;
        if (bx + boxW > screenW - 4) {
            bx = screenW - boxW - 4;
            by = screenH - 42;
        }

        gui.fill(bx, by, bx + boxW, by + 20, 0xAA000000);
        gui.fill(bx, by, bx + 2, by + 20, 0xFF66CC55);
        if (!preview.isEmpty()) {
            gui.renderItem(preview, bx + 4, by + 2);
        }
        gui.drawString(font, label, bx + 22, by + 6, 0xFFCCFFBB, true);
    }

    private void renderStatusEffects(GuiGraphics gui, Font font, Player player, Hero hero,
                                     HeroEntityData data, int x, int y) {
        int vel9 = data.getVelocity9Ticks();
        if (vel9 > 0) {
            int secs = Math.max(1, (vel9 + 19) / 20);
            String label = "Velocity-9 (" + secs + "s)";
            int boxW = Math.max(76, font.width(label) + 10);
            gui.fill(x, y, x + boxW, y + 16, 0xAA000000);
            gui.fill(x, y, x + 2, y + 16, 0xFF55EEFF);
            gui.drawString(font, label, x + 6, y + 3, 0xFFAAFFFF, true);
            float frac = Mth.clamp(vel9 / 1200.0F, 0.0F, 1.0F);
            int barW = boxW - 8;
            gui.fill(x + 5, y + 12, x + 5 + barW, y + 14, 0x88222222);
            gui.fill(x + 5, y + 12, x + 5 + Math.round(barW * frac), y + 14, 0xFF55EEFF);
            y += 20;
        }

        if (hero != null && player.hasEffect(MobEffects.WEAKNESS) && hero.hasEnabledModifier(player, Modifier.ETERNIUM_WEAKNESS)) {
            String label = "Eternium Weakness";
            int boxW = font.width(label) + 10;
            gui.fill(x, y, x + boxW, y + 14, 0xBB1A0505);
            gui.fill(x, y, x + 2, y + 14, 0xFF55FF55);
            gui.drawString(font, label, x + 6, y + 3, 0xFFAAFFAA, true);
        }
    }

    private void renderTreadmillHud(GuiGraphics gui, Font font, Player player, HeroEntityData data,
                                    int screenW, int screenH) {
        BlockPos pos = player.blockPosition();
        boolean onTreadmill = player.level().getBlockState(pos).is(ModBlocks.TREADMILL.get())
                || player.level().getBlockState(pos.below()).is(ModBlocks.TREADMILL.get());
        if (!onTreadmill) return;

        int lvl = Math.max(0, Math.min(30, data.getByte("fiskheroes:speed_experience_level")));
        float progress = Mth.clamp(data.getFloat("fiskheroes:speed_experience_bar"), 0.0F, 1.0F);
        String label = "Speed XP Level: " + lvl + " / 30";

        int barW = 120;
        int bx = screenW / 2 - barW / 2;
        int by = screenH - 64;

        gui.fill(bx - 4, by - 12, bx + barW + 4, by + 7, 0xAA000000);
        gui.drawCenteredString(font, label, screenW / 2, by - 10, 0xFFFFEE66);
        gui.fill(bx, by, bx + barW, by + 4, 0xAA222222);
        int fillW = Math.round(barW * (lvl >= 30 ? 1.0F : progress));
        if (fillW > 0) {
            gui.fill(bx, by, bx + fillW, by + 4, 0xFFFFDD33);
            gui.fill(bx, by, bx + fillW, by + 1, 0xFFFFFFAA);
        }
    }

    private static ItemStack findHeldMatching(Player player, Class<?> itemClass) {
        ItemStack main = player.getMainHandItem();
        if (!main.isEmpty() && itemClass.isInstance(main.getItem())) return main;
        ItemStack off = player.getOffhandItem();
        if (!off.isEmpty() && itemClass.isInstance(off.getItem())) return off;
        return ItemStack.EMPTY;
    }

    private static int countLooseBullets(Player player) {
        int total = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (s.is(ModItems.BULLET.get())) {
                total += s.getCount();
            }
        }
        return total;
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

    private boolean renderCrosshairChargeRing(GuiGraphics gui, HeroEntityData data, HeroRendererSpec spec,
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
            return true;
        }
        return false;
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
