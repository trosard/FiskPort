package com.fiskmods.heroes.client.screen.wheel;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.client.SHKeyBinds;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroSpellEquipment;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.StringUtil;
import org.joml.Matrix4f;

import java.util.List;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code GuiSpellMenu}:
 * blooming orange/hero-colored pie wheel with {@code icons.png} spell glyphs,
 * outer white cooldown arcs, and countdown timers. Left-click launches {@link SpellSequenceHud}.
 */
public class SpellWheelScreen extends RadialMenuScreen<HeroSpellEquipment.SpellEntry> {
    public static final ResourceLocation ICONS = FiskHeroes.id("textures/gui/icons.png");
    private int ticks = 0;

    public SpellWheelScreen(List<HeroSpellEquipment.SpellEntry> spells) {
        super(Component.literal("Spell Wheel"), spells);
        this.innerRadius = 0.0F;
        this.cellBorder = 0.0F;
    }

    @Override
    public KeyMapping getKeyBinding() {
        if (minecraft == null || minecraft.player == null) return null;
        Hero hero = HeroTracker.get(minecraft.player);
        if (hero == null) return null;
        int slot = hero.getKeyBinding("SPELL_MENU");
        return slot >= 1 && slot <= 5 ? SHKeyBinds.getAbility(slot) : null;
    }

    @Override
    public void tick() {
        super.tick();
        ticks++;
    }

    @Override
    protected void renderSlice(GuiGraphics gui, int index, HeroSpellEquipment.SpellEntry value,
                               float xPos, float yPos, float angle, boolean selected,
                               int mouseX, int mouseY, float partialTick) {
        float cdFrac = SpellSequenceHud.getCooldownFraction(value);
        if (cdFrac <= 0.0F) return;

        int cx = this.width / 2;
        int cy = this.height / 2;
        float slice = 360.0F / slots.size();
        float offset = -90.0F + slice * (index + (1.0F - cdFrac) * 0.5F);
        float outerR = getRadius(index, value, selected, partialTick);
        float innerR = outerR * 0.95F;
        int segs = Math.max(4, Math.round(slice * cdFrac));

        gui.flush();
        Matrix4f mat = gui.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < segs; i++) {
            float rad0 = (float) Math.toRadians(offset + slice * cdFrac * i / segs);
            float rad1 = (float) Math.toRadians(offset + slice * cdFrac * (i + 1) / segs);
            float ix0 = cx + Mth.cos(rad0) * innerR, iy0 = cy + Mth.sin(rad0) * innerR;
            float ox0 = cx + Mth.cos(rad0) * outerR, oy0 = cy + Mth.sin(rad0) * outerR;
            float ox1 = cx + Mth.cos(rad1) * outerR, oy1 = cy + Mth.sin(rad1) * outerR;
            float ix1 = cx + Mth.cos(rad1) * innerR, iy1 = cy + Mth.sin(rad1) * innerR;
            buf.addVertex(mat, ix0, iy0, 0).setColor(255, 255, 255, 204);
            buf.addVertex(mat, ox0, oy0, 0).setColor(255, 255, 255, 204);
            buf.addVertex(mat, ox1, oy1, 0).setColor(255, 255, 255, 204);
            buf.addVertex(mat, ix0, iy0, 0).setColor(255, 255, 255, 204);
            buf.addVertex(mat, ox1, oy1, 0).setColor(255, 255, 255, 204);
            buf.addVertex(mat, ix1, iy1, 0).setColor(255, 255, 255, 204);
        }
        MeshData mesh = buf.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    @Override
    protected void postRenderSlice(GuiGraphics gui, int index, HeroSpellEquipment.SpellEntry value,
                                   float xPos, float yPos, float angle, boolean selected,
                                   int mouseX, int mouseY, float partialTick) {
        int cd = SpellSequenceHud.getCooldownTicks(value.type());
        boolean onCooldown = cd > 0;
        int cx = this.width / 2;
        int cy = this.height / 2;

        if (selected) {
            Component comp = Component.translatable(value.type().getTranslationKey());
            String name = comp.getString();
            if (name.equals(value.type().getTranslationKey())) {
                name = value.type().defaultName;
            }
            if (onCooldown) {
                name = ChatFormatting.GRAY.toString() + ChatFormatting.STRIKETHROUGH + name;
            }
            int tx = (int) xPos - 4;
            int ty = (int) yPos;
            if (tx < cx) tx -= font.width(name) - 8;
            if (ty < cy) ty -= 9;
            gui.drawString(font, name, tx, ty, 0xFFFFFFFF, true);
        }

        int ix = (int) ((xPos - cx) * 0.6F + cx);
        int iy = (int) ((yPos - cy) * 0.6F + cy);
        if (onCooldown) {
            String timer = ChatFormatting.GRAY + StringUtil.formatTickDuration(cd, 20.0F);
            gui.drawCenteredString(font, timer, ix, iy - font.lineHeight / 2, 0xFFFFFFFF);
        } else {
            RenderSystem.enableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            gui.blit(ICONS, ix - 9, iy - 9, value.type().ordinalIdx * 18, 83, 18, 18, 256, 256);
            RenderSystem.disableBlend();
        }
    }

    @Override
    protected void onSelected(int index, HeroSpellEquipment.SpellEntry value, boolean mouseClicked) {
        if (!mouseClicked) return;
        if (SpellSequenceHud.getCooldownTicks(value.type()) > 0) return;
        int color = getSpellColor();
        onClose();
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        SpellSequenceHud.startSequence(value, color);
    }

    @Override
    protected float getRadius(int index, HeroSpellEquipment.SpellEntry value, boolean selected, float partialTick) {
        return Math.max(0.0F, Math.min(((ticks + partialTick) - index * 4.0F / Math.max(1, slots.size())) * 40.0F, 80.0F));
    }

    @Override
    protected int getColor(int index, HeroSpellEquipment.SpellEntry value, boolean selected) {
        if (SpellSequenceHud.getCooldownTicks(value.type()) > 0) {
            return 0x515151;
        }
        return selected ? getSpellColor() : super.getColor(index, value, selected);
    }

    private int getSpellColor() {
        if (minecraft == null || minecraft.player == null) return 0xFF8000;
        HeroIteration iter = HeroTracker.iter(minecraft.player);
        HeroRendererSpec spec = iter != null ? HeroRendererRegistry.INSTANCE.get(iter) : null;
        return spec != null ? spec.getSpellColor(0xFF8000) : 0xFF8000;
    }
}
