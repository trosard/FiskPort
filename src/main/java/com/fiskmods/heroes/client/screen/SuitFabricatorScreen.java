package com.fiskmods.heroes.client.screen;

import com.fiskmods.heroes.client.render.SuitPreviewRenderer;
import com.fiskmods.heroes.common.fabricator.FabricatorRecipe;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.item.ItemSuitDrive;
import com.fiskmods.heroes.common.item.ModItems;
import com.fiskmods.heroes.common.menu.SuitFabricatorMenu;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.*;

/**
 * Pixel-accurate 176x182 Suit Fabricator GUI matching original 1.7.10 GuiSuitFabricator.
 */
public class SuitFabricatorScreen extends AbstractContainerScreen<SuitFabricatorMenu> {
    private static final ResourceLocation TEXTURES = ResourceLocation.fromNamespaceAndPath("fiskheroes", "textures/gui/container/suit_fabricator.png");
    private ItemStack hoveredMissingStack = ItemStack.EMPTY;

    public SuitFabricatorScreen(SuitFabricatorMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 176;
        this.imageHeight = 182;
    }

    private void clickBtn(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    @Override
    protected void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        gui.blit(TEXTURES, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);

        // Authentic progress bar at (53, 60), max width 110, height 6
        if (menu.isPrinting() || menu.hasOutput()) {
            int max = menu.isPrinting()
                    ? Math.min(110, 110 * menu.getPrintTime() / menu.getMaxPrintTime())
                    : 110;
            if (max > 0) {
                gui.blit(TEXTURES, leftPos + 53, topPos + 60, 0, menu.isCosmic() ? 188 : 182, max, 6, 256, 256);
            }
        }

        // Textured Print / Take Suit button at (92, 73), 72x15
        int bx = leftPos + 92;
        int by = topPos + 73;
        boolean btnHover = mouseX >= bx && mouseX < bx + 72 && mouseY >= by && mouseY < by + 15;
        boolean takeMode = menu.hasOutput() && !menu.isPrinting();
        boolean btnActive = takeMode || (!menu.isPrinting() && menu.canPrint());
        int state = !btnActive ? 0 : (btnHover ? 2 : 1);
        gui.blit(TEXTURES, bx, by, 176, state * 15, 72, 15, 256, 256);
        Component btnLabel = takeMode
                ? Component.literal("Take Suit")
                : Component.translatable("gui.suit_fabricator.print");
        int btnColor = !btnActive ? 0x919191 : (btnHover ? 0xFFFFA0 : 0x686868);
        gui.drawString(font, btnLabel, bx + (72 - font.width(btnLabel)) / 2, by + 4, btnColor, false);

        // Black preview window (12, 17, 36x48)
        Hero hero = menu.getSelectedHero();
        if (hero != null) {
            if (!menu.isCosmic() && hero.isCosmic()) {
                // Cosmic warning icon UV (176, 45, 26x26)
                gui.blit(TEXTURES, leftPos + 17, topPos + 28, 176, 45, 26, 26, 256, 256);
            } else {
                float rot = ((minecraft != null && minecraft.player != null ? minecraft.player.tickCount : 0) + partialTick) * 2.0F;
                SuitPreviewRenderer.renderHeroInGui(gui, hero.getDefault(), leftPos + 30.0F, topPos + 61.0F, 20.0F, rot);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics gui, int mouseX, int mouseY) {
        hoveredMissingStack = ItemStack.EMPTY;
        gui.drawString(font, title, (imageWidth - font.width(title)) / 2, 6, 0x404040, false);
        gui.drawString(font, playerInventoryTitle, 8, imageHeight - 94, 0x404040, false);

        Hero hero = menu.getSelectedHero();
        if (hero != null) {
            // Clickable suit switcher icon at (31, 66)
            boolean overSwitch = isInRect(mouseX, mouseY, leftPos + 30, topPos + 65, 18, 18);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, (menu.isPrinting() || !overSwitch) ? 0.55F : 1.0F);
            gui.renderItem(hero.getDefault().createArmor(hero.getCorePieceOfSet()), 31, 66);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            // Ghost missing ingredients in empty 2x5 slots + core slot
            FabricatorRecipe recipe = hero.getFabricatorRecipe();
            if (recipe != null) {
                Map<String, Integer> remaining = new LinkedHashMap<>(recipe.getItems());
                for (int i = 0; i < 10 && !remaining.isEmpty(); i++) {
                    ItemStack in = menu.slots.get(i).getItem();
                    if (in.isEmpty()) continue;
                    int avail = in.getCount();
                    Iterator<Map.Entry<String, Integer>> it = remaining.entrySet().iterator();
                    while (it.hasNext() && avail > 0) {
                        Map.Entry<String, Integer> e = it.next();
                        if (FabricatorRecipe.matchesKey(in, e.getKey())) {
                            int take = Math.min(avail, e.getValue());
                            avail -= take;
                            int rem = e.getValue() - take;
                            if (rem <= 0) it.remove();
                            else e.setValue(rem);
                        }
                    }
                }

                List<ItemStack> missingStacks = new ArrayList<>();
                for (Map.Entry<String, Integer> e : remaining.entrySet()) {
                    Item item = FabricatorRecipe.resolveItem(e.getKey());
                    int count = e.getValue();
                    while (count > 0) {
                        int c = Math.min(64, count);
                        missingStacks.add(new ItemStack(item, c));
                        count -= c;
                    }
                }
                missingStacks.sort(Comparator.comparingInt(s -> -s.getCount()));

                int idx = 0;
                for (int i = 0; i < 10 && idx < missingStacks.size(); i++) {
                    Slot slot = menu.slots.get(i);
                    if (!slot.hasItem()) {
                        drawMissingItem(gui, missingStacks.get(idx++), slot.x, slot.y, mouseX, mouseY);
                    }
                }

                Slot coreSlot = menu.slots.get(11);
                if (!coreSlot.hasItem()) {
                    drawMissingItem(gui, new ItemStack(ModItems.SUIT_CORE.get()), coreSlot.x, coreSlot.y, mouseX, mouseY);
                }
            }
        }
    }

    private void drawMissingItem(GuiGraphics gui, ItemStack stack, int x, int y, int mouseX, int mouseY) {
        gui.fill(x, y, x + 16, y + 16, 0x55FF2222);
        gui.renderItem(stack, x, y);
        String s = String.valueOf(stack.getCount());
        gui.drawString(font, s, x + 17 - font.width(s), y + 9, 0xFFFFFFFF, true);
        if (isInRect(mouseX, mouseY, leftPos + x - 1, topPos + y - 1, 18, 18)) {
            hoveredMissingStack = stack;
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            // Print / Take Suit button
            if (isInRect(mouseX, mouseY, leftPos + 92, topPos + 73, 72, 15)) {
                if (menu.hasOutput() && !menu.isPrinting()) {
                    clickBtn(SuitFabricatorMenu.BTN_TAKE_SUIT);
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    return true;
                } else if (!menu.isPrinting() && menu.canPrint()) {
                    clickBtn(SuitFabricatorMenu.BTN_PRINT);
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    return true;
                }
            }
            // Suit switcher icon
            if (!menu.isPrinting() && menu.getSelectedHero() != null
                    && isInRect(mouseX, mouseY, leftPos + 30, topPos + 65, 18, 18)) {
                clickBtn(SuitFabricatorMenu.BTN_CYCLE_HERO);
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.15F));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        super.render(gui, mouseX, mouseY, partialTick);

        if (!hoveredMissingStack.isEmpty()) {
            gui.renderComponentTooltip(font, List.of(
                    hoveredMissingStack.getHoverName(),
                    Component.translatable("gui.suit_fabricator.missing").withStyle(ChatFormatting.RED)
            ), mouseX, mouseY);
            return;
        }

        ItemStack drive = menu.getDriveStack();
        Hero hero = menu.getSelectedHero();
        boolean noDrive = drive.isEmpty();
        boolean notCosmic = !noDrive && !menu.isCosmic() && hero != null && hero.isCosmic();

        if ((noDrive || notCosmic) && isInRect(mouseX, mouseY, leftPos + 12, topPos + 17, 36, 48)) {
            if (noDrive) {
                gui.renderTooltip(font, Component.translatable("gui.suit_fabricator.no_drive").withStyle(ChatFormatting.RED), mouseX, mouseY);
            } else {
                gui.renderTooltip(font, Component.translatable("gui.suit_fabricator.not_cosmic").withStyle(ChatFormatting.RED), mouseX, mouseY);
            }
            return;
        }

        if ((menu.isPrinting() || menu.hasOutput()) && isInRect(mouseX, mouseY, leftPos + 52, topPos + 59, 112, 8)) {
            int pct = menu.isPrinting() ? Math.min(100, menu.getPrintTime() * 100 / menu.getMaxPrintTime()) : 100;
            gui.renderComponentTooltip(font, List.of(
                    Component.translatable(menu.isPrinting() ? "gui.suit_fabricator.printing" : "gui.suit_fabricator.printed"),
                    Component.literal(pct + "%").withStyle(ChatFormatting.GRAY)
            ), mouseX, mouseY);
            return;
        }

        if (!menu.isPrinting() && hero != null) {
            if (isInRect(mouseX, mouseY, leftPos + 92, topPos + 73, 72, 15) && hero.getFabricatorRecipe() != null) {
                List<Component> lines = new ArrayList<>();
                for (Map.Entry<String, Integer> e : hero.getFabricatorRecipe().getItems().entrySet()) {
                    Item it = FabricatorRecipe.resolveItem(e.getKey());
                    lines.add(Component.literal(e.getValue() + "x ").withStyle(ChatFormatting.YELLOW)
                            .append(it.getDescription().copy().withStyle(ChatFormatting.WHITE)));
                }
                gui.renderComponentTooltip(font, lines, mouseX, mouseY);
                return;
            }
            if (isInRect(mouseX, mouseY, leftPos + 30, topPos + 65, 18, 18)) {
                int idx = Math.floorMod(ItemSuitDrive.getSelectedIndex(drive), Math.max(1, ItemSuitDrive.getSuitIds(drive).size())) + 1;
                int total = ItemSuitDrive.getSuitIds(drive).size();
                gui.renderComponentTooltip(font, List.of(
                        Component.literal(HeroIteration.formatHero(hero.getDefault())),
                        Component.translatable("gui.suit_fabricator.slot", idx, total).withStyle(ChatFormatting.GRAY)
                ), mouseX, mouseY);
                return;
            }
        }

        renderTooltip(gui, mouseX, mouseY);
    }

    private static boolean isInRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
