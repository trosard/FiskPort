package com.fiskmods.heroes.client;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.hud.PowerHudRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.render.trail.TrailRegistry;
import com.fiskmods.heroes.client.render.trail.TrailSpec;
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
import com.fiskmods.heroes.common.hero.Tier;
import com.fiskmods.heroes.common.item.ItemAmmoBag;
import com.fiskmods.heroes.common.item.ItemQuiver;
import com.fiskmods.heroes.common.item.ItemTachyonDevice;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.item.weapon.FiskTagWeaponRegistry;
import com.fiskmods.heroes.common.item.weapon.ItemColdGun;
import com.fiskmods.heroes.common.item.weapon.ItemCompoundBow;
import com.fiskmods.heroes.common.item.weapon.ItemFirearm;
import com.fiskmods.heroes.common.item.weapon.ItemFiskTagWeapon;
import com.fiskmods.heroes.common.item.weapon.ItemLaserGun;
import com.fiskmods.heroes.pack.HeroPackResourceIndex;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class HeroHudOverlay implements LayeredDraw.Layer {
    private static final ResourceLocation HUD_ICONS = FiskHeroes.id("textures/gui/icons.png");
    private static final Map<ResourceLocation, Boolean> BAR_TEX_EXISTS_CACHE = new ConcurrentHashMap<>();

    // 20-TPS animated HUD state matching 1.7.10 HudElementShieldIndicator & DataManager.getVelocity
    private static float shieldFade = 0.0F;
    private static float prevShieldFade = 0.0F;
    private static double lastSpeedPosX = 0.0;
    private static double lastSpeedPosY = 0.0;
    private static double lastSpeedPosZ = 0.0;
    private static int lastSpeedPlayerId = Integer.MIN_VALUE;
    private static boolean hasLastSpeedPos = false;
    private static double smoothedKmph = 0.0;
    private static double prevSmoothedKmph = 0.0;
    private static int zeroSpeedTicks = 0;
    private float gunCrosshairSpread = -3.0F;

    /** Exact 1.7.10 {@code DataManager.getVelocity} conversion: blocks/tick * 20 ticks/s * 3.6 = blocks/tick * 72.0 km/h. */
    public static double blocksPerTickToKmph(double blocksMoved) {
        if (!Double.isFinite(blocksMoved) || blocksMoved <= 0.0) return 0.0;
        return blocksMoved / 50.0 * 60.0 * 60.0;
    }

    public static void clearPowerHudCache() {
        PowerHudRegistry.clearCache();
        BAR_TEX_EXISTS_CACHE.clear();
    }

    public static void tickClient() {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null) {
            shieldFade = 0.0F;
            prevShieldFade = 0.0F;
            hasLastSpeedPos = false;
            lastSpeedPlayerId = Integer.MIN_VALUE;
            smoothedKmph = 0.0;
            prevSmoothedKmph = 0.0;
            zeroSpeedTicks = 0;
            PowerHudRegistry.resetAllStates();
            return;
        }
        if (mc.isPaused()) return;

        // Tick exact client-side speedometer (1.7.10 DataManager.getVelocity using client position delta, immune to server-thread overwrite)
        prevSmoothedKmph = smoothedKmph;
        double px = player.getX();
        double py = player.getY();
        double pz = player.getZ();
        if (!hasLastSpeedPos || lastSpeedPlayerId != player.getId()) {
            lastSpeedPosX = px;
            lastSpeedPosY = py;
            lastSpeedPosZ = pz;
            lastSpeedPlayerId = player.getId();
            hasLastSpeedPos = true;
            smoothedKmph = 0.0;
            prevSmoothedKmph = 0.0;
            zeroSpeedTicks = 0;
        } else {
            double dx = px - lastSpeedPosX;
            double dy = py - lastSpeedPosY;
            double dz = pz - lastSpeedPosZ;
            lastSpeedPosX = px;
            lastSpeedPosY = py;
            lastSpeedPosZ = pz;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            // Ignore teleports (> 24 blocks in a single tick)
            if (dist <= 24.0) {
                if (dist < 1e-3) {
                    zeroSpeedTicks++;
                    if (zeroSpeedTicks >= 2) {
                        smoothedKmph = 0.0;
                    } else {
                        smoothedKmph *= 0.4;
                    }
                } else {
                    zeroSpeedTicks = 0;
                    double instantKmph = blocksPerTickToKmph(dist);
                    smoothedKmph = smoothedKmph < 0.5 ? instantKmph : (smoothedKmph * 0.65 + instantKmph * 0.35);
                }
            }
        }

        // Tick PowerHud states (1.7.10 HudElementHotbar.updateTick -> PowerHud.onUpdate)
        HeroIteration iter = HeroTracker.iter(player);
        if (iter != null) {
            PowerHudRegistry.tickHero(iter.hero, player);
        }

        // Tick Shield Indicator fade (1.7.10 HudElementShieldIndicator.updateTick)
        prevShieldFade = shieldFade;
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        int cooldown = Math.max(0, data.getInt("fiskheroes:shield_cooldown"));
        boolean hasShieldPower = iter != null && iter.hero.hasEnabledModifier(player, Modifier.SHIELD);
        boolean shieldOut = hasShieldPower && (data.getBool("fiskheroes:shield") || data.getBool("fiskheroes:shield_blocking"));
        if (cooldown > 0 && shieldOut) {
            shieldFade = 0.25F + Mth.sin(cooldown * (float) Math.PI / 8.0F) * 0.25F;
        } else if (cooldown == 0 && shieldOut) {
            shieldFade = Math.min(1.0F, shieldFade + (1.0F / 3.0F));
        } else if (shieldFade > 0.0F) {
            shieldFade = Math.max(0.0F, shieldFade - (1.0F / 3.0F));
        }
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

        // Mapped Suit Keybinds (uniform crisp white for all ability & weapon lines)
        if (!iter.disableMask && hero.hasProperty(player, Hero.Property.MASK_TOGGLE)) {
            String keyTxt = "[" + SHKeyBinds.MASK.getTranslatedKeyMessage().getString() + "] "
                    + Component.translatable("key.openMask").getString();
            gui.drawString(font, keyTxt, x, y, 0xFFFFFFFF, true);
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
            gui.drawString(font, row, x, y, 0xFFFFFFFF, true);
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
            gui.drawString(font, row, x, y, 0xFFFFFFFF, true);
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
            gui.drawString(font, "[" + keyName + "] " + actionLabel, x, y, 0xFFFFFFFF, true);
            y += 10;
            shownKeyCount++;
        }

        // Subtle movement hints for heroes like Kite Man who have passive gliding/flight without a keybind
        boolean hasGlidingKey = hero.getKeyBindings().containsKey("GLIDING") && hero.isKeyBindActive(player, "GLIDING");
        if (hero.hasEnabledModifier(player, Modifier.GLIDING) && !hasGlidingKey) {
            gui.drawString(font, "[Space] Glide", x, y, 0xFFFFFFFF, true);
            y += 10;
        } else if (shownKeyCount == 0 && (hero.hasEnabledModifier(player, Modifier.CONTROLLED_FLIGHT)
                || hero.hasEnabledModifier(player, Modifier.FLIGHT)
                || hero.hasEnabledModifier(player, Modifier.PROPELLED_FLIGHT))) {
            gui.drawString(font, "[Space x2] Fly", x, y, 0xFFFFFFFF, true);
            y += 10;
        }

        if (hero.hasEnabledModifier(player, Modifier.SUPER_SPEED) && data.getBool("fiskheroes:speeding")) {
            gui.drawString(font, "[Scroll] Adjust Speed", x, y, 0xFFFFFFFF, true);
            y += 10;
        }

        // Status Effects HUD (Velocity-9 / Eternium Weakness) stacked neatly below keybinds
        renderStatusEffects(gui, font, player, hero, data, x, y + 4);

        // Authentic 1:1 1.7.10 FiskHeroes HUD elements (driven strictly by Power JSON "hud" + native elements)
        JSEntity.setRenderPartialTick(partialTick);
        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
        List<PowerHudRegistry.PowerHudEntry> heroHuds = PowerHudRegistry.getForHero(hero);

        if (!scopingChronos) {
            renderPowerCircles(gui, player, spec, heroHuds, partialTick, screenW, screenH);
            renderPowerDials(gui, player, spec, heroHuds, partialTick, screenW, screenH);
            renderEnergyChargeBar(gui, data, spec, partialTick, screenW, screenH);
            renderShieldIndicator(gui, player, hero, data, partialTick, screenW, screenH);
        }
        renderHotbarHudBars(gui, mc, player, hero, data, spec, heroHuds, partialTick, screenW, screenH);
        renderSpeedBars(gui, font, player, hero, data, spec, partialTick, screenW);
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

    /**
     * Exact 1:1 Blaze3D port of 1.7.10 {@code HudElementPowerCircle}.
     * Renders ONLY for powers that explicitly declare {@code "type": "CIRCLE"} in their {@code "hud"} array.
     */
    private void renderPowerCircles(GuiGraphics gui, Player player, HeroRendererSpec spec,
                                    List<PowerHudRegistry.PowerHudEntry> huds, float partialTick,
                                    int screenW, int screenH) {
        float cx = screenW * 0.5F;
        float cy = screenH * 0.5F;
        float innerR = 15.0F;
        float outerR = 30.0F;

        for (PowerHudRegistry.PowerHudEntry hud : huds) {
            if (hud.type != PowerHudRegistry.Type.CIRCLE) continue;
            if (!hud.shouldRender(player)) continue;
            float val = hud.evaluateData(player, partialTick);
            if (val <= 0.0F) continue;
            float alpha = PowerHudRegistry.animateFade(val, 1.0F, 0.0F, 0.2F, 0.1F);
            if (alpha <= 0.005F) continue;

            float frac = Mth.clamp(val, 0.0F, 1.0F);
            float angle = 360.0F * frac;
            float startDeg = 90.0F;

            int rgb = hud.resolveColor(spec);
            int r = (rgb >> 16) & 0xFF;
            int g = (rgb >> 8) & 0xFF;
            int b = rgb & 0xFF;

            gui.flush();
            Matrix4f mat = gui.pose().last().pose();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);

            // Colored active arc (alpha * 0.7F) + black remaining arc (alpha * 0.1F), exact 1.7.10 order
            drawAngleRangeArc(mat, cx, cy, innerR, outerR, startDeg, startDeg + angle,
                    r, g, b, Math.round(alpha * 0.7F * 255.0F));
            if (angle < 359.5F) {
                drawAngleRangeArc(mat, cx, cy, innerR, outerR, startDeg + angle, startDeg + 360.0F,
                        0, 0, 0, Math.round(alpha * 0.1F * 255.0F));
            }

            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    /**
     * Exact 1:1 Blaze3D port of 1.7.10 {@code HudElementPowerDial}.
     */
    private void renderPowerDials(GuiGraphics gui, Player player, HeroRendererSpec spec,
                                  List<PowerHudRegistry.PowerHudEntry> huds, float partialTick,
                                  int screenW, int screenH) {
        float cx = screenW * 0.5F;
        float cy = screenH * 0.5F;
        float innerR = 15.0F;
        float outerR = 30.0F;
        float maxDeg = 120.0F;

        for (PowerHudRegistry.PowerHudEntry hud : huds) {
            if (hud.type != PowerHudRegistry.Type.DIAL) continue;
            float alpha = Mth.lerp(partialTick, hud.prevFade, hud.fade);
            if (alpha <= 0.005F) continue;
            float val = Mth.clamp(Mth.lerp(partialTick, hud.prevVariable, hud.variable), -1.0F, 1.0F);
            hud.target = Mth.clamp(hud.evaluateData(player, partialTick), -1.0F, 1.0F);

            int rgb = hud.resolveColor(spec);
            int r = (rgb >> 16) & 0xFF;
            int g = (rgb >> 8) & 0xFF;
            int b = rgb & 0xFF;

            float endDeg = -90.0F + maxDeg * val;
            float activeStart = Math.min(-90.0F, endDeg);
            float activeEnd = Math.max(-90.0F, endDeg);
            float trackMin = -90.0F - maxDeg;
            float trackMax = -90.0F + maxDeg;

            gui.flush();
            Matrix4f mat = gui.pose().last().pose();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);

            // Black track only outside active colored sector (no double-blending)
            int trackAlpha = Math.round(alpha * 0.1F * 255.0F);
            if (activeStart > trackMin + 0.5F) {
                drawAngleRangeArc(mat, cx, cy, innerR, outerR, trackMin, activeStart, 0, 0, 0, trackAlpha);
            }
            if (trackMax > activeEnd + 0.5F) {
                drawAngleRangeArc(mat, cx, cy, innerR, outerR, activeEnd, trackMax, 0, 0, 0, trackAlpha);
            }
            // Active colored sector (alpha * 0.7F)
            if (activeEnd - activeStart > 0.5F) {
                drawAngleRangeArc(mat, cx, cy, innerR, outerR, activeStart, activeEnd,
                        r, g, b, Math.round(alpha * 0.7F * 255.0F));
            }
            // Crisp black needle tick (r0 .. r1 + 1.0F, ±2 deg, alpha * 0.5F)
            drawAngleRangeArc(mat, cx, cy, innerR, outerR + 1.0F, endDeg - 2.0F, endDeg + 2.0F,
                    0, 0, 0, Math.round(alpha * 0.5F * 255.0F));

            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    /**
     * Exact 1:1 Blaze3D port of 1.7.10 {@code HudElementEnergyCharge}.
     */
    private void renderEnergyChargeBar(GuiGraphics gui, HeroEntityData data, HeroRendererSpec spec,
                                       float partialTick, int screenW, int screenH) {
        float f = data.getInterpolatedFloat("fiskheroes:energy_charge", partialTick);
        if (f <= 0.005F) return;
        float f1 = Math.min(f / 0.5F, 1.0F);
        if (f1 <= 0.005F) return;

        int w = 40;
        int h = 10;
        int x = (screenW - w) / 2;
        int y = screenH / 2;
        int rgb = spec != null ? spec.getBeamColor("fiskheroes:energy_manipulation", 0xFF0000) : 0xFF0000;

        int bgA = Math.round(f1 * 0.1F * 255.0F);
        int fgA = Math.round(f1 * 0.7F * 255.0F);
        gui.fill(x, y, x + w, y + h, bgA << 24);
        int fillW = Mth.clamp(Mth.ceil(f * (w - 2)), 0, w - 2);
        if (fillW > 0) {
            gui.fill(x + 1, y + 1, x + 1 + fillW, y + h - 1, (fgA << 24) | (rgb & 0xFFFFFF));
        }
    }

    /**
     * Exact 1:1 Blaze3D port of 1.7.10 {@code HudElementHotbar}:
     * - Survival left side: FiskHeroes Armor Protection bar ({@code icons.png 0,0,81,9} + Metal Skin heat)
     * - Survival right side (above hunger/air) / Creative centered above hotbar:
     *   Shrink/QR cooldown bar + all hero {@code PowerHud} {@code CHARGE} (81x9) & {@code PROGRESS} (81x5)
     *   textured bars sorted by type with zero overlap and zero duplicate hardcoded bars.
     */
    private void renderHotbarHudBars(GuiGraphics gui, Minecraft mc, Player player, Hero hero, HeroEntityData data,
                                     HeroRendererSpec spec, List<PowerHudRegistry.PowerHudEntry> huds,
                                     float partialTick, int screenW, int screenH) {
        boolean survival = mc.gameMode != null && mc.gameMode.canHurtPlayer();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        // 1. Survival left-side Armor Protection bar (exact 1.7.10 icons.png sprites)
        if (survival) {
            Tier tier = hero.getEffectiveTier(player);
            double prot = tier != null ? Mth.clamp(tier.getProtection(player, hero), 0.0, 1.0) : 0.0;
            int barWidth = (int) Math.round(prot * 79.0);
            if (barWidth > 0) {
                int left = screenW / 2 - 91;
                int minLeftH = player.getArmorValue() > 0 ? 49 : 39;
                int top = screenH - Math.max(mc.gui.leftHeight, minLeftH);
                gui.blit(HUD_ICONS, left, top, 0, 0, 81, 9, 256, 256);
                int barWidth1 = 0;
                if (hero.hasEnabledModifier(player, Modifier.METAL_SKIN)) {
                    float heat = Mth.clamp(data.getInterpolatedFloat("fiskheroes:metal_heat", partialTick), 0.0F, 1.0F);
                    barWidth1 = barWidth - Math.round(heat * barWidth);
                    if (barWidth1 > 0) {
                        barWidth -= barWidth1;
                    }
                }
                if (barWidth > 0) {
                    gui.blit(HUD_ICONS, left + 1 + barWidth1, top + 1, 81 + barWidth1, 0, barWidth, 7, 256, 256);
                }
                if (barWidth1 > 0) {
                    gui.blit(HUD_ICONS, left + 1, top + 1, 160, 0, barWidth1, 7, 256, 256);
                }
            }
        }

        // Stack cursor for Shrink/QR cooldown + PowerHud CHARGE & PROGRESS bars:
        // - Survival: above hunger/air bar on right (width/2 + 10)
        // - Creative/Spectator: centered directly above hotbar (width/2 - 41)
        int barLeft = survival ? (screenW / 2 + 10) : (screenW / 2 - 41);
        int stackBottom = survival
                ? (screenH - Math.max(mc.gui.rightHeight, 39) - 2)
                : (screenH - 26);

        // 2. Shrink / Quantum Realm cooldown bar (1.7.10 renderShrinkCooldown)
        float qrTimer = Mth.clamp(data.getInterpolatedFloat("fiskheroes:qr_timer", partialTick), 0.0F, 1.0F);
        if (qrTimer > 0.005F) {
            int top = stackBottom - 5;
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            gui.blit(HUD_ICONS, barLeft, top, 91, 19, 81, 5, 256, 256);
            float cr = qrTimer < 0.5F ? qrTimer * 2.0F : 1.0F;
            float cg = qrTimer >= 0.5F ? 1.0F - (qrTimer - 0.5F) * 2.0F : 1.0F;
            RenderSystem.setShaderColor(cr, cg, 0.0F, 1.0F);
            int filled = Mth.clamp((int) (81.0F * (1.0F - qrTimer)), 0, 81);
            if (filled > 0) {
                gui.blit(HUD_ICONS, barLeft, top, 91, 24, filled, 5, 256, 256);
            }
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            stackBottom -= 6;
        }

        // 3. Power JSON "hud" CHARGE (81x9) & PROGRESS (81x5) bars sorted by Type (CHARGE then PROGRESS)
        List<PowerHudRegistry.PowerHudEntry> hotbarHuds = new ArrayList<>();
        for (PowerHudRegistry.PowerHudEntry hud : huds) {
            if (hud.type == PowerHudRegistry.Type.CHARGE || hud.type == PowerHudRegistry.Type.PROGRESS) {
                hotbarHuds.add(hud);
            }
        }
        hotbarHuds.sort(Comparator.comparing(h -> h.type));

        for (PowerHudRegistry.PowerHudEntry hud : hotbarHuds) {
            if (!hud.shouldRender(player)) continue;
            float t = hud.evaluateData(player, partialTick);
            if (t <= 0.005F) continue;
            float clamped = Mth.clamp(t, 0.0F, 1.0F);
            boolean hasTex = barTextureExists(hud.texture);

            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            if (hud.type == PowerHudRegistry.Type.CHARGE) {
                int top = stackBottom - 9;
                if (hasTex) {
                    gui.blit(hud.texture, barLeft, top, 0, 0, 81, 9, 128, 16);
                    int fillW = Mth.clamp((int) (79.0F * clamped), 0, 79);
                    if (fillW > 0) {
                        gui.blit(hud.texture, barLeft + 1, top + 1, 0, 9, fillW, 7, 128, 16);
                    }
                } else {
                    int rgb = hud.resolveColor(spec);
                    gui.fill(barLeft, top, barLeft + 81, top + 9, 0xCC000000);
                    gui.fill(barLeft + 1, top + 1, barLeft + 80, top + 8, 0x88222222);
                    int fillW = Mth.clamp((int) (79.0F * clamped), 0, 79);
                    if (fillW > 0) {
                        gui.fill(barLeft + 1, top + 1, barLeft + 1 + fillW, top + 8, 0xFF000000 | rgb);
                    }
                }
                stackBottom -= 10;
            } else {
                // PROGRESS (cooldown bar: fills 1.0 - t, exact 1.7.10 HudElementHotbar.renderCooldown)
                int top = stackBottom - 5;
                int fillW = Mth.clamp((int) (81.0F * (1.0F - clamped)), 0, 81);
                if (hasTex) {
                    gui.blit(hud.texture, barLeft, top, 0, 0, 81, 5, 128, 16);
                    if (fillW > 0) {
                        gui.blit(hud.texture, barLeft, top, 0, 5, fillW, 5, 128, 16);
                    }
                } else {
                    int rgb = hud.resolveColor(spec);
                    gui.fill(barLeft, top, barLeft + 81, top + 5, 0xCC000000);
                    if (fillW > 0) {
                        gui.fill(barLeft, top, barLeft + fillW, top + 5, 0xFF000000 | rgb);
                    }
                }
                stackBottom -= 6;
            }
        }

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
    }

    private static boolean barTextureExists(ResourceLocation rl) {
        if (rl == null) return false;
        return BAR_TEX_EXISTS_CACHE.computeIfAbsent(rl, loc -> {
            try {
                if (HeroPackResourceIndex.INSTANCE.exists(loc.getNamespace(), loc.getPath())) {
                    return true;
                }
                return Minecraft.getInstance().getResourceManager().getResource(loc).isPresent();
            } catch (Throwable ignored) {
                return false;
            }
        });
    }

    private static void drawAngleRangeArc(Matrix4f mat, float cx, float cy, float innerR, float outerR,
                                          float startDeg, float endDeg, int r, int g, int b, int a) {
        if (endDeg <= startDeg || a <= 0) return;
        int segs = Math.max(2, Math.round((endDeg - startDeg) / 3.0F));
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

    /**
     * Exact 1:1 Blaze3D port of 1.7.10 {@code HudElementSpeedBars}:
     * top-right speed-setting pips (suit / natural / tachyon / velocity-9), level number,
     * live {@code km/h} speedometer, and trail-colored speed gauge bar.
     */
    private void renderSpeedBars(GuiGraphics gui, Font font, Player player, Hero hero,
                                 HeroEntityData data, HeroRendererSpec spec, float partialTick, int screenW) {
        if (!hero.hasEnabledModifier(player, Modifier.SUPER_SPEED) || !data.getBool("fiskheroes:speeding")) {
            return;
        }

        int curSpeed = data.getByte("fiskheroes:speed");
        if (curSpeed <= 0) return;

        int trailRgb = resolveTrailRgb(player, data, spec, player.tickCount + partialTick);

        int suitBars = Math.max(1, hero.getEnabledModifier(player, Modifier.SUPER_SPEED).getInt("baseSpeed", 6));
        int naturalBars = Math.max(0, data.getByte("fiskheroes:speed_experience_level") / 5);
        int tachyonBars = countTachyonSpeedBars(player);
        int vel9Bars = data.getVelocity9Ticks() > 0 ? 4 : 0;
        int totalCap = Math.max(1, HeroPowerEngine.getMaxSpeedLevel(player, hero, data));
        if (suitBars + naturalBars + tachyonBars + vel9Bars < totalCap) {
            suitBars = totalCap - naturalBars - tachyonBars - vel9Bars;
        }

        int[] barCounts = {suitBars, naturalBars, tachyonBars, vel9Bars};
        int[] barColors = {trailRgb, 0x80B200, 0xB23333, 0x333380};

        int cap = 10;
        int xAnchor = screenW - 2;
        int yPos = 6;
        int yStart = yPos;
        int rows = 0;
        int maxWidth = 0;
        for (int bars : barCounts) {
            if (bars > 0) {
                maxWidth = Math.max(maxWidth, 3 + Math.min(bars, cap - 1) * 4);
                rows += Math.max((bars + cap - 1) / cap, 1);
            }
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        int index = 0;
        for (int bIdx = 0; bIdx < barCounts.length; bIdx++) {
            int bars = barCounts[bIdx];
            if (bars <= 0) continue;
            int colRgb = barColors[bIdx];
            int column = 0;
            for (int i = 1; i <= bars; i++) {
                if (column == 0) {
                    int rowW = 3 + Math.min(bars - i, cap - 1) * 4;
                    RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                    drawSpeedBarBox(gui, xAnchor - rowW - 2, yPos, rowW);
                }
                drawSpeedPip(gui, xAnchor - (column + 1) * 4, yPos + 1, colRgb, index < curSpeed);
                index++;
                if (++column >= cap && i < bars) {
                    yPos += 4;
                    column = 0;
                }
            }
            yPos += 4;
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        String spdStr = String.valueOf(curSpeed);
        int spdX = screenW - maxWidth - 8 - font.width(spdStr);
        int spdY = Math.max(yStart - font.lineHeight / 2 + (rows + 1) * 2, yStart) - 1;
        gui.drawString(font, spdStr, spdX, spdY, 0xFFFFFFFF, true);

        if (rows == 1) yPos += 4;
        yPos += 6;

        // Live km/h readout + trail-colored speed gauge bar (exact 1.7.10 DataManager.getVelocity & SpeedsterHelper.getPlayerTopSpeed)
        double interpKmph = Mth.lerp(partialTick, prevSmoothedKmph, smoothedKmph);
        int kmph = (int) Math.round(Math.max(0.0, interpKmph));
        float topKmph = Math.max(curSpeed * 50.0F, 20.0F);
        int gaugeW = Mth.clamp((int) (100.0F * (kmph / topKmph)), 0, 100);
        String velStr = kmph + " km/h";
        gui.drawString(font, velStr, screenW - 4 - font.width(velStr), yPos, 0xFFFFFFFF, true);
        yPos += font.lineHeight + 3;

        if (gaugeW > 0) {
            int r = (trailRgb >> 16) & 0xFF;
            int g = (trailRgb >> 8) & 0xFF;
            int b = trailRgb & 0xFF;
            int shadowCol = 0xFF000000 | ((r / 4) << 16) | ((g / 4) << 8) | (b / 4);
            int mainCol = 0xFF000000 | trailRgb;
            gui.fill(screenW - 4 - gaugeW + 1, yPos + 1, screenW - 4 + 1, yPos + 3, shadowCol);
            gui.fill(screenW - 4 - gaugeW, yPos, screenW - 4, yPos + 2, mainCol);
        }
        RenderSystem.disableBlend();
    }

    private static void drawSpeedBarBox(GuiGraphics gui, int x, int y, int width) {
        gui.blit(HUD_ICONS, x, y, 88, 252, 1, 4, 256, 256);
        gui.blit(HUD_ICONS, x + width + 1, y, 90, 252, 1, 4, 256, 256);
        gui.blit(HUD_ICONS, x + 1, y, width, 4, 89.0F, 252.0F, 1, 4, 256, 256);
    }

    private static void drawSpeedPip(GuiGraphics gui, int x, int y, int rgb, boolean filled) {
        float cr = ((rgb >> 16) & 0xFF) / 255.0F;
        float cg = ((rgb >> 8) & 0xFF) / 255.0F;
        float cb = (rgb & 0xFF) / 255.0F;
        float contrast = filled ? 0.3F : 0.4F;
        float lightness = filled ? 1.0F : 0.25F;

        RenderSystem.setShaderColor(
                Mth.clamp((cr + contrast) * lightness, 0.0F, 1.0F),
                Mth.clamp((cg + contrast) * lightness, 0.0F, 1.0F),
                Mth.clamp((cb + contrast) * lightness, 0.0F, 1.0F),
                1.0F);
        gui.blit(HUD_ICONS, x, y, 91, 254, 3, 2, 256, 256);

        RenderSystem.setShaderColor(
                Mth.clamp(cr * lightness, 0.0F, 1.0F),
                Mth.clamp(cg * lightness, 0.0F, 1.0F),
                Mth.clamp(cb * lightness, 0.0F, 1.0F),
                1.0F);
        gui.blit(HUD_ICONS, x, y, 94, 254, 3, 2, 256, 256);

        RenderSystem.setShaderColor(
                Mth.clamp((cr - contrast) * lightness, 0.0F, 1.0F),
                Mth.clamp((cg - contrast) * lightness, 0.0F, 1.0F),
                Mth.clamp((cb - contrast) * lightness, 0.0F, 1.0F),
                1.0F);
        gui.blit(HUD_ICONS, x, y, 97, 254, 3, 2, 256, 256);
    }

    private static int resolveTrailRgb(Player player, HeroEntityData data, HeroRendererSpec spec, float age) {
        String key = spec != null ? spec.resolveActiveTrailKey(player) : null;
        if (key == null && data.getVelocity9Ticks() > 0) key = "fiskheroes:velocity_nine";
        if (key == null && spec != null) key = spec.getDefaultTrailKey();
        TrailSpec trail = key != null ? TrailRegistry.INSTANCE.get(key) : null;
        if (trail != null) {
            if (trail.lightning != null) {
                return TrailSpec.resolveColor(trail.lightning.color, trail.lightning.isRgb, age);
            }
            if (trail.flicker != null) {
                return TrailSpec.resolveColor(trail.flicker.color, trail.flicker.isRgb, age);
            }
        }
        return 0xFFCC22;
    }

    private static int countTachyonSpeedBars(Player player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if ((s.is(ModItems.TACHYON_DEVICE.get()) || s.is(ModItems.TACHYON_PROTOTYPE.get()))
                    && ItemTachyonDevice.isActive(s)
                    && ItemTachyonDevice.getCharge(s) > 0) {
                return s.is(ModItems.TACHYON_DEVICE.get()) ? 4 : 2;
            }
        }
        return 0;
    }

    /**
     * Exact 1:1 Blaze3D port of 1.7.10 {@code HudElementShieldIndicator}:
     * crisp shield icon at {@code (width/2 + 12, height/2 - 9)} with vertical 2x18 durability gauge.
     */
    private void renderShieldIndicator(GuiGraphics gui, Player player, Hero hero, HeroEntityData data,
                                       float partialTick, int screenW, int screenH) {
        if (!hero.hasEnabledModifier(player, Modifier.SHIELD)) return;
        float alpha = Mth.clamp(Mth.lerp(partialTick, prevShieldFade, shieldFade), 0.0F, 1.0F);
        if (alpha <= 0.01F) return;

        int x = screenW / 2 + 12;
        int y = screenH / 2 - 9;
        int aByte = Math.round(alpha * 255.0F);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        gui.blit(HUD_ICONS, x, y, 36, 119, 18, 18, 256, 256);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        int gx = x + 20;
        gui.fill(gx, y, gx + 2, y + 18, aByte << 24);
        float damage = Mth.clamp(data.getFloat("fiskheroes:shield_damage"), 0.0F, 1.0F);
        int fillH = Mth.clamp(Mth.ceil((1.0F - damage) * 17.0F), 0, 17);
        if (fillH > 0) {
            gui.fill(gx, y + 17 - fillH, gx + 1, y + 17, (aByte << 24) | 0xFFFFFF);
        }
        RenderSystem.disableBlend();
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

    /**
     * Exact 1:1 Blaze3D port of 1.7.10 {@code HudElementTreadmill} top-center speed XP bar.
     */
    private void renderTreadmillHud(GuiGraphics gui, Font font, Player player, HeroEntityData data,
                                    int screenW, int screenH) {
        BlockPos pos = player.blockPosition();
        boolean onTreadmill = player.level().getBlockState(pos).is(ModBlocks.TREADMILL.get())
                || player.level().getBlockState(pos.below()).is(ModBlocks.TREADMILL.get());
        if (!onTreadmill) return;

        int x = screenW / 2;
        int y = 10;
        int left = x - 91;
        int lvl = Math.max(0, Math.min(30, data.getByte("fiskheroes:speed_experience_level")));
        float progress = Mth.clamp(data.getFloat("fiskheroes:speed_experience_bar"), 0.0F, 1.0F);
        int filled = Mth.clamp((int) ((lvl >= 30 ? 1.0F : progress) * 183.0F), 0, 182);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        gui.blit(HUD_ICONS, left, y, 0, 9, 182, 5, 256, 256);
        if (filled > 0) {
            gui.blit(HUD_ICONS, left, y, 0, 14, filled, 5, 256, 256);
        }
        if (lvl > 0) {
            String s = String.valueOf(lvl);
            int x1 = x - font.width(s) / 2;
            int y1 = y - 1;
            gui.drawString(font, s, x1 + 1, y1, 0xFF000000, false);
            gui.drawString(font, s, x1 - 1, y1, 0xFF000000, false);
            gui.drawString(font, s, x1, y1 + 1, 0xFF000000, false);
            gui.drawString(font, s, x1, y1 - 1, 0xFF000000, false);
            gui.drawString(font, s, x1, y1, 0xFFFCD605, false);
        }
        RenderSystem.disableBlend();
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
