package com.fiskmods.heroes.client.screen;

import com.fiskmods.heroes.common.menu.AlloySmelteryMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public class AlloySmelteryScreen extends AbstractContainerScreen<AlloySmelteryMenu> {
    private static final ResourceLocation TEXTURES = ResourceLocation.fromNamespaceAndPath("fiskheroes", "textures/gui/container/alloy_smeltery.png");

    public AlloySmelteryScreen(AlloySmelteryMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 176;
        this.imageHeight = 161;
    }

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        gui.blit(TEXTURES, x, y, 0, 0, imageWidth, imageHeight, 256, 256);

        if (menu.getBurnTime() > 0 && menu.getBurnTime() < menu.getMaxBurnTime()) {
            int i = menu.getBurnTime() * 13 / menu.getMaxBurnTime();
            gui.blit(TEXTURES, x + 85, y + 46 + 12 - i, 176, 12 - i, 14, i + 1, 256, 256);
        }

        if (menu.getFuelAmount() > 0) {
            int i = menu.getFuelAmount() * 17 / menu.getMaxFuelAmount();
            gui.blit(TEXTURES, x + 83, y + 63, 176, 14, i + 1, 6, 256, 256);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics gui, int mouseX, int mouseY) {
        gui.drawString(font, title, (imageWidth - font.width(title)) / 2, 6, 0x404040, false);
        gui.drawString(font, playerInventoryTitle, 8, imageHeight - 94, 0x404040, false);
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        super.render(gui, mouseX, mouseY, partialTick);
        renderTooltip(gui, mouseX, mouseY);
    }
}
