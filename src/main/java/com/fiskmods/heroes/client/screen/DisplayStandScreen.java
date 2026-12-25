package com.fiskmods.heroes.client.screen;

import com.fiskmods.heroes.common.menu.DisplayStandMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public class DisplayStandScreen extends AbstractContainerScreen<DisplayStandMenu> {
    private static final ResourceLocation TEXTURES = ResourceLocation.fromNamespaceAndPath("fiskheroes", "textures/gui/container/display_stand.png");

    public DisplayStandScreen(DisplayStandMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 176;
        this.imageHeight = 176;
    }

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        gui.blit(TEXTURES, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
        if (minecraft != null && minecraft.player != null) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(
                    gui, leftPos + 104, topPos + 20, leftPos + 144, topPos + 88,
                    30, 0.0625F, mouseX, mouseY, minecraft.player
            );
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
