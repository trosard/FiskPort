package com.fiskmods.heroes.client.screen;

import com.fiskmods.heroes.client.render.SuitPreviewRenderer;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.menu.SuitIteratorMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;

/**
 * Pixel-accurate 176x188 Suit Iterator GUI matching original 1.7.10 GuiSuitIterator:
 * armor slots at (15, 18+i*18), rotating 3D suit preview in center black box,
 * scrollable iteration list inside right box (109, 18, 52x70).
 */
public class SuitIteratorScreen extends AbstractContainerScreen<SuitIteratorMenu> {
    private static final ResourceLocation TEXTURES = ResourceLocation.fromNamespaceAndPath("fiskheroes", "textures/gui/container/suit_iterator.png");
    private static final int LIST_X = 109;
    private static final int LIST_Y = 18;
    private static final int LIST_W = 52;
    private static final int LIST_H = 70;
    private static final int ROW_H = 14;

    private int scroll;

    public SuitIteratorScreen(SuitIteratorMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 176;
        this.imageHeight = 188;
    }

    private List<HeroIteration> getIterations() {
        HeroIteration current = menu.getCurrentIteration();
        if (current == null) return List.of();
        return new ArrayList<>(current.hero.getIterations());
    }

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        gui.blit(TEXTURES, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);

        HeroIteration current = menu.getCurrentIteration();
        if (current != null) {
            float rot = ((minecraft != null && minecraft.player != null ? minecraft.player.tickCount : 0) + partialTick) * 2.0F;
            SuitPreviewRenderer.renderHeroInGui(gui, current, leftPos + 74.0F, topPos + 82.0F, 28.0F, rot);
        }

        // Scrollable iteration list inside right box
        List<HeroIteration> alts = getIterations();
        int maxRows = LIST_H / ROW_H;
        scroll = Mth.clamp(scroll, 0, Math.max(0, alts.size() - maxRows));
        int lx = leftPos + LIST_X;
        int ly = topPos + LIST_Y;
        gui.enableScissor(lx, ly, lx + LIST_W, ly + LIST_H);
        for (int i = 0; i < maxRows && i + scroll < alts.size(); i++) {
            HeroIteration iter = alts.get(i + scroll);
            int ry = ly + i * ROW_H;
            boolean selected = iter.equals(current);
            boolean hovered = mouseX >= lx && mouseX < lx + LIST_W && mouseY >= ry && mouseY < ry + ROW_H;
            if (selected) {
                gui.fill(lx, ry, lx + LIST_W, ry + ROW_H, 0xFF336688);
            } else if (hovered) {
                gui.fill(lx, ry, lx + LIST_W, ry + ROW_H, 0xFF223344);
            }
            String label = iter.isDefault() ? "Default" : (iter.getIterNameKey() != null
                    ? Component.translatable(iter.getIterNameKey()).getString()
                    : iter.key);
            if (font.width(label) > LIST_W - 4) {
                label = font.plainSubstrByWidth(label, LIST_W - 8) + "..";
            }
            gui.drawString(font, label, lx + 2, ry + 3, selected ? 0xFFFFFF55 : 0xFFEEEEEE, false);
        }
        gui.disableScissor();
    }

    @Override
    protected void renderLabels(GuiGraphics gui, int mouseX, int mouseY) {
        gui.drawString(font, title, (imageWidth - font.width(title)) / 2, 6, 0x404040, false);
        gui.drawString(font, playerInventoryTitle, 8, imageHeight - 94, 0x404040, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int lx = leftPos + LIST_X;
            int ly = topPos + LIST_Y;
            if (mouseX >= lx && mouseX < lx + LIST_W && mouseY >= ly && mouseY < ly + LIST_H) {
                List<HeroIteration> alts = getIterations();
                int idx = (int) ((mouseY - ly) / ROW_H) + scroll;
                if (idx >= 0 && idx < alts.size() && minecraft != null && minecraft.gameMode != null) {
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 100 + idx);
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.1F));
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        List<HeroIteration> alts = getIterations();
        int maxRows = LIST_H / ROW_H;
        if (alts.size() > maxRows) {
            scroll = Mth.clamp(scroll + (scrollY > 0 ? -1 : 1), 0, alts.size() - maxRows);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        super.render(gui, mouseX, mouseY, partialTick);
        renderTooltip(gui, mouseX, mouseY);
    }
}
