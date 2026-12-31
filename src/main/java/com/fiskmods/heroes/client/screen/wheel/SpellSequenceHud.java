package com.fiskmods.heroes.client.screen.wheel;

import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.HeroSpellEquipment;
import com.fiskmods.heroes.common.network.AbilityActionPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code HudElementSpellSequence}:
 * displays the W/A/S/D spell casting sequence bar above the crosshair after choosing
 * a spell from {@link SpellWheelScreen}, handles live key matching & timeout, and
 * tracks client-side spell cooldowns.
 */
public final class SpellSequenceHud {
    private static final Map<HeroSpellEquipment.SpellType, Integer> CLIENT_COOLDOWNS =
            new EnumMap<>(HeroSpellEquipment.SpellType.class);

    private static HeroSpellEquipment.SpellEntry activeSpell;
    private static char[] sequenceChars;
    private static int seqIndex;
    private static int seqColor = 0xFF8000;
    private static int timeoutTicks;
    private static float visualFraction;
    private static float prevVisualFraction;

    private SpellSequenceHud() {}

    public static boolean isActive() {
        return activeSpell != null && sequenceChars != null;
    }

    public static float getVisualFraction() {
        return visualFraction;
    }

    public static float getVisualFraction(float partialTick) {
        return Mth.lerp(partialTick, prevVisualFraction, visualFraction);
    }

    public static int getCooldownTicks(HeroSpellEquipment.SpellType type) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            int synced = mc.player.getData(ModAttachments.HERO_DATA).getCooldown("spell_" + type.ordinalIdx);
            return Math.max(synced, CLIENT_COOLDOWNS.getOrDefault(type, 0));
        }
        return CLIENT_COOLDOWNS.getOrDefault(type, 0);
    }

    public static float getCooldownFraction(HeroSpellEquipment.SpellEntry entry) {
        if (entry == null || entry.maxCooldown() <= 0) return 0.0F;
        int cur = getCooldownTicks(entry.type());
        return cur > 0 ? Math.min(1.0F, (float) cur / entry.maxCooldown()) : 0.0F;
    }

    public static void setCooldown(HeroSpellEquipment.SpellType type, int ticks) {
        if (ticks <= 0) CLIENT_COOLDOWNS.remove(type);
        else CLIENT_COOLDOWNS.put(type, ticks);
    }

    public static void startSequence(HeroSpellEquipment.SpellEntry entry, int color) {
        if (entry == null) return;
        String seq = entry.sequence() != null ? entry.sequence().trim().toLowerCase(Locale.ROOT) : "";
        if (seq.isEmpty()) {
            finish(entry, true);
            return;
        }
        activeSpell = entry;
        sequenceChars = seq.toCharArray();
        seqIndex = 0;
        seqColor = color & 0xFFFFFF;
        timeoutTicks = 0;
        visualFraction = 0.0F;
        prevVisualFraction = 0.0F;
    }

    public static void cancel() {
        activeSpell = null;
        sequenceChars = null;
        seqIndex = 0;
        timeoutTicks = 0;
        visualFraction = 0.0F;
        prevVisualFraction = 0.0F;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.getData(ModAttachments.HERO_DATA).setFloat("fiskheroes:spell_fraction", 0.0F);
        }
    }

    public static void reset() {
        CLIENT_COOLDOWNS.clear();
        cancel();
    }

    public static void tickClient() {
        prevVisualFraction = visualFraction;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            if (!CLIENT_COOLDOWNS.isEmpty() || activeSpell != null) {
                CLIENT_COOLDOWNS.clear();
                activeSpell = null;
                sequenceChars = null;
                seqIndex = 0;
                timeoutTicks = 0;
                visualFraction = 0.0F;
                prevVisualFraction = 0.0F;
            }
            return;
        }
        if (!CLIENT_COOLDOWNS.isEmpty()) {
            CLIENT_COOLDOWNS.entrySet().removeIf(e -> {
                int next = e.getValue() - 1;
                if (next <= 0) return true;
                e.setValue(next);
                return false;
            });
        }
        if (activeSpell == null) {
            visualFraction = 0.0F;
            return;
        }
        if (mc.isPaused()) return;
        float target = (sequenceChars != null && sequenceChars.length > 0)
                ? (float) seqIndex / sequenceChars.length
                : 0.0F;
        visualFraction += (target - visualFraction) * 0.35F;
        if (Math.abs(target - visualFraction) < 0.005F) {
            visualFraction = target;
        }
        Player p = mc.player;
        if (!p.isAlive() || p.getData(ModAttachments.HERO_DATA).getBool("fiskheroes:shield_blocking") || ++timeoutTicks > 100) {
            cancel();
        } else {
            p.getData(ModAttachments.HERO_DATA).setFloat("fiskheroes:spell_fraction", visualFraction);
        }
    }

    /**
     * Handles a raw GLFW key press while a spell sequence is active.
     * Returns {@code true} if the key was one of the player's movement keys (W/A/S/D) and consumed.
     */
    public static boolean onKeyInput(int keyCode) {
        if (!isActive()) return false;
        Minecraft mc = Minecraft.getInstance();
        int up = mc.options.keyUp.getKey().getValue();
        int left = mc.options.keyLeft.getKey().getValue();
        int down = mc.options.keyDown.getKey().getValue();
        int right = mc.options.keyRight.getKey().getValue();

        char pressed = 0;
        if (keyCode == up) pressed = 'w';
        else if (keyCode == left) pressed = 'a';
        else if (keyCode == down) pressed = 's';
        else if (keyCode == right) pressed = 'd';

        if (pressed == 0) return false;

        timeoutTicks = 0;
        char expected = sequenceChars[seqIndex];
        if (pressed == expected) {
            seqIndex++;
            if (seqIndex >= sequenceChars.length) {
                finish(activeSpell, true);
            } else {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT.value(), 1.2F + 0.1F * seqIndex));
            }
        } else {
            finish(activeSpell, false);
        }
        return true;
    }

    private static void finish(HeroSpellEquipment.SpellEntry entry, boolean success) {
        Minecraft mc = Minecraft.getInstance();
        if (success && entry != null) {
            setCooldown(entry.type(), entry.maxCooldown());
            PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_CAST_SPELL, entry.type().ordinalIdx, true));
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ENCHANTMENT_TABLE_USE, 1.15F));
        } else {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F));
        }
        activeSpell = null;
        sequenceChars = null;
        seqIndex = 0;
        timeoutTicks = 0;
        visualFraction = 0.0F;
        prevVisualFraction = 0.0F;
        if (mc.player != null) {
            mc.player.getData(ModAttachments.HERO_DATA).setFloat("fiskheroes:spell_fraction", 0.0F);
        }
    }

    public static void render(GuiGraphics gui, int width, int height) {
        if (!isActive()) return;
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;

        StringJoiner sj = new StringJoiner(" > ");
        for (int j = 0; j < sequenceChars.length; j++) {
            String letter = keyLabel(mc, sequenceChars[j]);
            if (j == seqIndex) {
                sj.add(ChatFormatting.RESET + letter);
            } else if (j < seqIndex) {
                sj.add(ChatFormatting.DARK_GRAY + letter);
            } else {
                sj.add(ChatFormatting.WHITE + letter);
            }
        }

        String text = sj.toString();
        String plain = ChatFormatting.stripFormatting(text);
        if (plain == null) plain = text;

        int textW = font.width(text);
        int x = width / 2 - textW / 2;
        int y = height / 2 - 20;

        gui.fill(x - 3, y - 2, x + textW + 3, y + font.lineHeight + 2, 0x44000000);
        // 4-way crisp black outline matching original HudElementSpellSequence.drawOutlinedText
        gui.drawString(font, plain, x + 1, y, 0xFF000000, false);
        gui.drawString(font, plain, x - 1, y, 0xFF000000, false);
        gui.drawString(font, plain, x, y + 1, 0xFF000000, false);
        gui.drawString(font, plain, x, y - 1, 0xFF000000, false);
        gui.drawString(font, text, x, y, 0xFF000000 | seqColor, false);
        int barW = textW + 6;
        int fillW = Math.round(barW * Mth.clamp(visualFraction, 0.0F, 1.0F));
        if (fillW > 0) {
            gui.fill(x - 3, y + font.lineHeight + 2, x - 3 + fillW, y + font.lineHeight + 3, 0xFF000000 | seqColor);
        }
    }

    private static String keyLabel(Minecraft mc, char c) {
        return switch (c) {
            case 'w' -> mc.options.keyUp.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
            case 'a' -> mc.options.keyLeft.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
            case 's' -> mc.options.keyDown.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
            case 'd' -> mc.options.keyRight.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
            default -> String.valueOf(Character.toUpperCase(c));
        };
    }
}
