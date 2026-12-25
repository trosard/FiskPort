package com.fiskmods.heroes.client.screen;

import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.menu.SuitDatabaseMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import java.util.List;

public class SuitDatabaseScreen extends AbstractContainerScreen<SuitDatabaseMenu> {
    private static final int PAGE_SIZE = 5;
    private int page = 0;
    private final Button[] heroButtons = new Button[PAGE_SIZE];
    private Button prevBtn;
    private Button nextBtn;

    public SuitDatabaseScreen(SuitDatabaseMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 176;
        this.imageHeight = 216;
    }

    @Override
    protected void init() {
        super.init();
        for (int i = 0; i < PAGE_SIZE; i++) {
            final int row = i;
            heroButtons[i] = addRenderableWidget(Button.builder(Component.empty(), b -> {
                int heroIdx = page * PAGE_SIZE + row;
                if (minecraft != null && minecraft.gameMode != null) {
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, heroIdx);
                }
            }).bounds(leftPos + 8, topPos + 18 + i * 19, 134, 17).build());
        }
        prevBtn = addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            if (page > 0) {
                page--;
                refreshButtons();
            }
        }).bounds(leftPos + 8, topPos + 114, 24, 16).build());
        nextBtn = addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            int maxPage = Math.max(0, (menu.getCatalog().size() - 1) / PAGE_SIZE);
            if (page < maxPage) {
                page++;
                refreshButtons();
            }
        }).bounds(leftPos + 118, topPos + 114, 24, 16).build());
        refreshButtons();
    }

    private void refreshButtons() {
        List<Hero> catalog = menu.getCatalog();
        boolean hasDrive = !menu.getDriveStack().isEmpty();
        for (int i = 0; i < PAGE_SIZE; i++) {
            int idx = page * PAGE_SIZE + i;
            if (idx < catalog.size()) {
                Hero h = catalog.get(idx);
                String name = Component.translatable(h.getLocalizedName()).getString();
                int slash = name.indexOf('/');
                if (slash != -1) name = name.substring(0, slash);
                String label = "T" + h.getTier().tier + " " + name + (h.isCosmic() ? " *" : "");
                heroButtons[i].setMessage(Component.literal(label));
                heroButtons[i].visible = true;
                heroButtons[i].active = hasDrive;
            } else {
                heroButtons[i].visible = false;
            }
        }
        int maxPage = Math.max(0, (catalog.size() - 1) / PAGE_SIZE);
        if (prevBtn != null) prevBtn.active = page > 0;
        if (nextBtn != null) nextBtn.active = page < maxPage;
    }

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        gui.fill(x, y, x + imageWidth, y + imageHeight, 0xFF1D222B);
        gui.renderOutline(x, y, imageWidth, imageHeight, 0xFF33BB99);

        for (Slot s : menu.slots) {
            gui.fill(x + s.x - 1, y + s.y - 1, x + s.x + 17, y + s.y + 17, 0xFF13171D);
            gui.renderOutline(x + s.x - 1, y + s.y - 1, 18, 18, 0xFF3A5050);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics gui, int mouseX, int mouseY) {
        gui.drawString(font, title, 8, 6, 0xFF55FFCC, false);
        gui.drawString(font, "Drive", 144, 42, 0xFFAAAAAA, false);
        int maxPage = Math.max(1, (menu.getCatalog().size() + PAGE_SIZE - 1) / PAGE_SIZE);
        gui.drawString(font, "Page " + (page + 1) + "/" + maxPage, 46, 118, 0xFFDDDDDD, false);
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        refreshButtons();
        super.render(gui, mouseX, mouseY, partialTick);
        renderTooltip(gui, mouseX, mouseY);
    }
}
