package com.fiskmods.heroes.client.screen;

import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.item.BulletRegistry;
import com.fiskmods.heroes.common.menu.BulletPressMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.Locale;

public class BulletPressScreen extends AbstractContainerScreen<BulletPressMenu> {
    private Button pressButton;

    public BulletPressScreen(BulletPressMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 220;
        this.imageHeight = 204;
    }

    @Override
    protected void init() {
        super.init();
        int bx = leftPos + 8;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> click(BulletPressMenu.BTN_PREV_TIP))
                .bounds(bx, topPos + 25, 14, 16).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> click(BulletPressMenu.BTN_NEXT_TIP))
                .bounds(bx + 98, topPos + 25, 14, 16).build());

        addRenderableWidget(Button.builder(Component.literal("<"), b -> click(BulletPressMenu.BTN_PREV_CASING))
                .bounds(bx, topPos + 45, 14, 16).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> click(BulletPressMenu.BTN_NEXT_CASING))
                .bounds(bx + 98, topPos + 45, 14, 16).build());

        addRenderableWidget(Button.builder(Component.literal("<"), b -> click(BulletPressMenu.BTN_PREV_PROPELLANT))
                .bounds(bx, topPos + 65, 14, 16).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> click(BulletPressMenu.BTN_NEXT_PROPELLANT))
                .bounds(bx + 98, topPos + 65, 14, 16).build());

        this.pressButton = addRenderableWidget(Button.builder(Component.literal("Press (x8)"), b -> click(BulletPressMenu.BTN_PRESS))
                .bounds(leftPos + 148, topPos + 86, 62, 18).build());
    }

    private void click(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (pressButton != null && minecraft != null && minecraft.player != null) {
            pressButton.active = menu.canPress(minecraft.player);
        }
    }

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;

        // Crisp beveled Minecraft container panel
        gui.fill(x, y, x + imageWidth, y + imageHeight, 0xFFC6C6C6);
        gui.fill(x, y, x + imageWidth - 1, y + 2, 0xFFFFFFFF);
        gui.fill(x, y, x + 2, y + imageHeight - 1, 0xFFFFFFFF);
        gui.fill(x + 1, y + imageHeight - 2, x + imageWidth, y + imageHeight, 0xFF555555);
        gui.fill(x + imageWidth - 2, y + 1, x + imageWidth, y + imageHeight, 0xFF555555);

        // Selector dark boxes
        for (int row = 0; row < 3; row++) {
            int ry = y + 25 + row * 20;
            gui.fill(x + 23, ry, x + 105, ry + 16, 0xFF222222);
        }

        // Input / output slot frames
        drawSlot(gui, x + 152, y + 25);
        drawSlot(gui, x + 152, y + 45);
        drawSlot(gui, x + 152, y + 65);
        drawSlot(gui, x + 190, y + 45);
        gui.drawString(font, "→", x + 174, y + 49, 0xFF404040, false);

        // Input slot labels (right-aligned immediately left of slots)
        drawRightAligned(gui, "Tip", x + 149, y + 29, 0xFF404040);
        drawRightAligned(gui, "Case", x + 149, y + 49, 0xFF404040);
        drawRightAligned(gui, "Prop", x + 149, y + 69, 0xFF404040);

        // Stats box
        gui.fill(x + 8, y + 84, x + 142, y + 108, 0xFF1C1C22);

        // Player inventory slots
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlot(gui, x + 30 + col * 18, y + 122 + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawSlot(gui, x + 30 + col * 18, y + 180);
        }

        BulletRegistry.Tip tip = menu.getDisplayTip();
        BulletRegistry.Casing casing = menu.getDisplayCasing();
        BulletRegistry.Propellant propellant = menu.getDisplayPropellant();
        boolean exceeded = propellant.power > casing.tolerance;

        drawCenteredLabel(gui, formatKey(tip.key), x + 64, y + 29, 0xFF000000 | tip.color, 78);
        drawCenteredLabel(gui, formatKey(casing.key), x + 64, y + 49, 0xFFEEEEEE, 78);
        drawCenteredLabel(gui, formatKey(propellant.key), x + 64, y + 69,
                exceeded ? 0xFFFF6666 : 0xFFAAFFAA, 78);

        if (exceeded) {
            String warn = "Casing tolerance exceeded!";
            gui.drawString(font, warn, x + (imageWidth - font.width(warn)) / 2, y + 15, 0xFFFF4444, false);
        }

        ModDataComponents.BulletData data = new ModDataComponents.BulletData(tip.id, casing.id, propellant.id);
        float dmg = BulletRegistry.calculateDamage(data);
        float spd = BulletRegistry.calculateSpeed(data);
        float rng = BulletRegistry.calculateRange(data);
        String stats1 = String.format(Locale.ROOT, "DMG %.1f  SPD %.0f%%", dmg, spd * 100.0F);
        String stats2 = String.format(Locale.ROOT, "RNG %.0f%%  TOL %d/%d", rng * 100.0F, propellant.power, casing.tolerance);
        gui.drawString(font, stats1, x + 12, y + 87, 0xFFFFFF55, false);
        gui.drawString(font, stats2, x + 12, y + 97, exceeded ? 0xFFFF5555 : 0xFFAAAAAA, false);
    }

    private void drawSlot(GuiGraphics gui, int innerX, int innerY) {
        gui.fill(innerX - 1, innerY - 1, innerX + 17, innerY + 17, 0xFF373737);
        gui.fill(innerX, innerY, innerX + 17, innerY + 17, 0xFFFFFFFF);
        gui.fill(innerX, innerY, innerX + 16, innerY + 16, 0xFF8B8B8B);
    }

    private void drawRightAligned(GuiGraphics gui, String text, int rightX, int y, int color) {
        gui.drawString(font, text, rightX - font.width(text), y, color, false);
    }

    private void drawCenteredLabel(GuiGraphics gui, String text, int cx, int y, int color, int maxWidth) {
        String clipped = font.width(text) > maxWidth ? font.plainSubstrByWidth(text, maxWidth - 6) + ".." : text;
        gui.drawString(font, clipped, cx - font.width(clipped) / 2, y, color, false);
    }

    private static String formatKey(String key) {
        String[] parts = key.split("_");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append(' ');
            if (!parts[i].isEmpty()) {
                sb.append(Character.toUpperCase(parts[i].charAt(0)));
                sb.append(parts[i].substring(1).toLowerCase(Locale.ROOT));
            }
        }
        return sb.toString();
    }

    @Override
    protected void renderLabels(GuiGraphics gui, int mouseX, int mouseY) {
        gui.drawString(font, title, (imageWidth - font.width(title)) / 2, 5, 0x404040, false);
        gui.drawString(font, playerInventoryTitle, 30, 111, 0x404040, false);
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        super.render(gui, mouseX, mouseY, partialTick);
        renderTooltip(gui, mouseX, mouseY);
    }
}
