package com.fiskmods.heroes.client.screen;

import com.fiskmods.heroes.common.item.ItemAmmoBag;
import com.fiskmods.heroes.common.menu.AmmoBagMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public class AmmoBagScreen extends AbstractContainerScreen<AmmoBagMenu> {
    private static final ResourceLocation TEXTURES =
            ResourceLocation.fromNamespaceAndPath("fiskheroes", "textures/gui/container/ammo_bag.png");

    public AmmoBagScreen(AmmoBagMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 176;
        this.imageHeight = 133;
    }

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        gui.blit(TEXTURES, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);

        // Draw crisp 9-slot row over the texture's 5-slot strip so all 9 bullet slots align visually
        gui.fill(leftPos + 6, topPos + 18, leftPos + 170, topPos + 38, 0xFFC6C6C6);
        for (int i = 0; i < ItemAmmoBag.SLOT_COUNT; i++) {
            int sx = leftPos + 8 + i * 18;
            int sy = topPos + 20;
            gui.fill(sx - 1, sy - 1, sx + 17, sy + 17, 0xFF373737);
            gui.fill(sx, sy, sx + 17, sy + 17, 0xFFFFFFFF);
            gui.fill(sx, sy, sx + 16, sy + 16, 0xFF8B8B8B);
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
