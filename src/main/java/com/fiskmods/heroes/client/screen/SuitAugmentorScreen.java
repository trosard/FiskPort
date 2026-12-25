package com.fiskmods.heroes.client.screen;

import com.fiskmods.heroes.common.blockentity.SuitAugmentorBlockEntity;
import com.fiskmods.heroes.common.component.ModDataComponents;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.ItemHeroArmor;
import com.fiskmods.heroes.common.menu.SuitAugmentorMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class SuitAugmentorScreen extends AbstractContainerScreen<SuitAugmentorMenu> {
    private static final ResourceLocation TEXTURES =
            ResourceLocation.fromNamespaceAndPath("fiskheroes", "textures/gui/container/suit_augmentor.png");

    // Measured pixel positions of the 6 black squares on suit_augmentor.png (inner 14x14 at 13+i*21, 73)
    private static final int TRACK_START_X = 12;
    private static final int TRACK_Y = 72;
    private static final int TRACK_STEP_X = 21;
    private static final int TRACK_SIZE = 16;

    private Button augmentButton;

    public SuitAugmentorScreen(SuitAugmentorMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 176;
        this.imageHeight = 218;
    }

    @Override
    protected void init() {
        super.init();
        this.augmentButton = addRenderableWidget(Button.builder(
                Component.literal("Augment"),
                btn -> sendButton(SuitAugmentorMenu.BTN_AUGMENT))
                .bounds(leftPos + 14, topPos + 97, 74, 18)
                .build());
    }

    private void sendButton(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (augmentButton != null) {
            augmentButton.active = menu.canAugment();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int track = getHoveredTrack(mouseX, mouseY);
            if (track >= 0) {
                sendButton(SuitAugmentorMenu.BTN_SELECT_TRACK_BASE + track);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private int getHoveredTrack(double mouseX, double mouseY) {
        for (int i = 0; i < SuitAugmentorBlockEntity.TRACK_COUNT; i++) {
            int sx = leftPos + TRACK_START_X + i * TRACK_STEP_X;
            int sy = topPos + TRACK_Y;
            if (mouseX >= sx && mouseX < sx + TRACK_SIZE && mouseY >= sy && mouseY < sy + TRACK_SIZE) {
                return i;
            }
        }
        return -1;
    }

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        gui.blit(TEXTURES, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);

        ItemStack armor = menu.getArmorStack();
        boolean hasArmor = !armor.isEmpty() && armor.getItem() instanceof ItemHeroArmor;
        int upgrades = menu.getUpgrades();
        int maxUpgrades = menu.getMaxUpgrades();
        int selected = menu.getSelectedTrack();
        int[] levels = SuitAugmentorBlockEntity.getAugmentTrackLevels(armor);

        if (hasArmor) {
            ModDataComponents.HeroSuitComponent comp = armor.get(ModDataComponents.HERO_SUIT.get());
            if (comp != null) {
                upgrades = comp.upgrades();
            }
        }

        // Render top black display panel text (156x44 inner area)
        int panelX = leftPos + 12;
        int panelY = topPos + 19;
        if (!hasArmor) {
            gui.drawString(font, "Insert a hero suit piece", panelX + 2, panelY + 4, 0xFFAAAAAA, false);
            gui.drawString(font, "and a Suit Upgrade module.", panelX + 2, panelY + 15, 0xFF777777, false);
            String hint = "Track: " + SuitAugmentorBlockEntity.TRACK_NAMES[selected];
            gui.drawString(font, hint, panelX + 2, panelY + 29, SuitAugmentorBlockEntity.TRACK_COLORS[selected], false);
        } else {
            HeroIteration iter = ItemHeroArmor.get(armor);
            String suitName = iter != null ? iter.hero.getName() : armor.getHoverName().getString();
            String header = suitName + " (" + upgrades + "/" + maxUpgrades + ")";
            if (font.width(header) > 148) {
                header = font.plainSubstrByWidth(suitName, 114) + " (" + upgrades + "/" + maxUpgrades + ")";
            }
            gui.drawString(font, header, panelX + 2, panelY + 2, upgrades >= maxUpgrades ? 0xFFFFD700 : 0xFF55FFFF, false);

            String trackLine = SuitAugmentorBlockEntity.TRACK_NAMES[selected] + " [" + SuitAugmentorBlockEntity.TRACK_PER_LEVEL[selected] + "/lvl]";
            if (font.width(trackLine) > 148) {
                trackLine = font.plainSubstrByWidth(trackLine, 146);
            }
            gui.drawString(font, trackLine, panelX + 2, panelY + 13, SuitAugmentorBlockEntity.TRACK_COLORS[selected], false);

            int lvl = levels[selected];
            String bonusLine = "Lvl " + lvl + "  (" + SuitAugmentorBlockEntity.formatTrackBonus(selected, lvl) + ")";
            gui.drawString(font, bonusLine, panelX + 2, panelY + 24, 0xFFFFFFFF, false);

            String status = upgrades >= maxUpgrades ? "MAXED" : (menu.canAugment() ? "Ready to augment" : "Needs Suit Upgrade");
            gui.drawString(font, status, panelX + 2, panelY + 34,
                    upgrades >= maxUpgrades ? 0xFF55FF55 : (menu.canAugment() ? 0xFFFFFF55 : 0xFFFF6666), false);
        }

        // Draw 6 selectable Augment Track squares
        int hovered = getHoveredTrack(mouseX, mouseY);
        for (int i = 0; i < SuitAugmentorBlockEntity.TRACK_COUNT; i++) {
            int sx = leftPos + TRACK_START_X + i * TRACK_STEP_X;
            int sy = topPos + TRACK_Y;
            int lvl = hasArmor ? levels[i] : 0;
            int trackColor = SuitAugmentorBlockEntity.TRACK_COLORS[i];

            if (lvl > 0) {
                // Upgraded track: lit beveled fill matching track color + bright inner accent
                int r = (trackColor >> 16) & 0xFF;
                int g = (trackColor >> 8) & 0xFF;
                int b = trackColor & 0xFF;
                int rim = 0xFF000000 | ((r * 2 / 3) << 16) | ((g * 2 / 3) << 8) | (b * 2 / 3);
                gui.fill(sx + 1, sy + 1, sx + 15, sy + 15, rim);
                gui.fill(sx + 2, sy + 2, sx + 14, sy + 14, trackColor);
                gui.fill(sx + 2, sy + 2, sx + 14, sy + 4, 0x55FFFFFF);
                String num = String.valueOf(lvl);
                gui.drawString(font, num, sx + (TRACK_SIZE - font.width(num)) / 2, sy + 4, 0xFFFFFFFF, true);
            } else {
                // Un-upgraded track: subtle colored top indicator + compact code
                gui.fill(sx + 1, sy + 1, sx + 15, sy + 3, (trackColor & 0x00FFFFFF) | 0xAA000000);
                gui.pose().pushPose();
                gui.pose().translate(sx + 8.0F, sy + 6.5F, 0.0F);
                gui.pose().scale(0.55F, 0.55F, 1.0F);
                String shortName = SuitAugmentorBlockEntity.TRACK_SHORT[i];
                gui.drawString(font, shortName, -font.width(shortName) / 2, 0,
                        i == selected ? 0xFFFFFFFF : 0xFF888888, false);
                gui.pose().popPose();
            }

            // Highlight border for selected or hovered track
            if (i == selected) {
                drawBorder(gui, sx - 1, sy - 1, TRACK_SIZE + 2, TRACK_SIZE + 2, 0xFFFFFF55);
                drawBorder(gui, sx, sy, TRACK_SIZE, TRACK_SIZE, 0xFFFFFFFF);
            } else if (i == hovered) {
                drawBorder(gui, sx, sy, TRACK_SIZE, TRACK_SIZE, 0xFFCCCCCC);
            }
        }
    }

    private static void drawBorder(GuiGraphics gui, int x, int y, int w, int h, int color) {
        gui.fill(x, y, x + w, y + 1, color);
        gui.fill(x, y + h - 1, x + w, y + h, color);
        gui.fill(x, y + 1, x + 1, y + h - 1, color);
        gui.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    @Override
    protected void renderLabels(GuiGraphics gui, int mouseX, int mouseY) {
        gui.drawString(font, title, (imageWidth - font.width(title)) / 2, 6, 0x404040, false);
        gui.drawString(font, playerInventoryTitle, 8, imageHeight - 96, 0x404040, false);
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        super.render(gui, mouseX, mouseY, partialTick);

        int hovered = getHoveredTrack(mouseX, mouseY);
        if (hovered >= 0) {
            ItemStack armor = menu.getArmorStack();
            int lvl = (!armor.isEmpty() && armor.getItem() instanceof ItemHeroArmor)
                    ? SuitAugmentorBlockEntity.getAugmentTrackLevel(armor, hovered)
                    : 0;
            boolean isSelected = hovered == menu.getSelectedTrack();
            List<Component> tip = new ArrayList<>();
            tip.add(Component.literal(SuitAugmentorBlockEntity.TRACK_NAMES[hovered])
                    .withStyle(style -> style.withColor(SuitAugmentorBlockEntity.TRACK_COLORS[hovered] & 0xFFFFFF).withBold(true)));
            tip.add(Component.literal("Level: " + lvl + " (" + SuitAugmentorBlockEntity.TRACK_PER_LEVEL[hovered] + " per level)")
                    .withStyle(ChatFormatting.GRAY));
            if (lvl > 0) {
                tip.add(Component.literal("Current Bonus: " + SuitAugmentorBlockEntity.formatTrackBonus(hovered, lvl))
                        .withStyle(ChatFormatting.GREEN));
            }
            tip.add(Component.literal(isSelected ? "[Selected]" : "Click to select")
                    .withStyle(isSelected ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY));
            gui.renderComponentTooltip(font, tip, mouseX, mouseY);
        } else {
            renderTooltip(gui, mouseX, mouseY);
        }
    }
}
