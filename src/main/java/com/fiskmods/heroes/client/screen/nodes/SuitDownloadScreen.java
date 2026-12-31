package com.fiskmods.heroes.client.screen.nodes;

import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.fabricator.FabricatorPlayerData;
import com.fiskmods.heroes.common.fabricator.NodeSelector;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.item.ItemSuitDrive;
import com.fiskmods.heroes.common.network.SaveSuitDrivePayload;
import com.fiskmods.heroes.common.network.SuitDatabaseStatePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;

/**
 * Dual-column Suit Download screen ported from 1.7.10 GuiSuitDownload.
 * Moves up to 8 unlocked suits onto the held Suit Data Drive.
 */
public class SuitDownloadScreen extends Screen {
    private static final int MAX_SUITS = SaveSuitDrivePayload.MAX_SUITS;
    private static final int PANEL_W = 160;
    private static final int PANEL_H = 152;

    private final BlockPos databasePos;
    private final boolean mainHand;
    private final List<Hero> unlockedList = new ArrayList<>();
    private final List<Hero> storedList = new ArrayList<>();
    private EditBox searchBox;
    private int unlockedScroll;
    private int storedScroll;
    private boolean stateSent = false;
    private boolean loadedFromDrive = false;

    public SuitDownloadScreen(BlockPos databasePos, boolean mainHand) {
        super(Component.literal("Suit Data Drive"));
        this.databasePos = databasePos;
        this.mainHand = mainHand;
    }

    @Override
    protected void init() {
        super.init();
        if (databasePos != null && !stateSent) {
            PacketDistributor.sendToServer(new SuitDatabaseStatePayload(databasePos, true));
            stateSent = true;
        }

        Player player = Minecraft.getInstance().player;
        if (!loadedFromDrive) {
            loadedFromDrive = true;
            storedList.clear();
            if (player != null) {
                ItemStack drive = player.getItemInHand(mainHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
                for (String id : ItemSuitDrive.getSuitIds(drive)) {
                    Hero h = HeroRegistry.INSTANCE.getHero(id);
                    if (h != null && storedList.size() < MAX_SUITS) {
                        storedList.add(h);
                    }
                }
            }
        }

        int cx = width / 2;
        int cy = height / 2;
        searchBox = new EditBox(font, cx - PANEL_W - 10, cy - PANEL_H / 2 - 22, PANEL_W, 14, Component.literal("Search"));
        searchBox.setHint(Component.literal("Search...").withStyle(ChatFormatting.DARK_GRAY));
        searchBox.setResponder(q -> rebuildUnlockedList());
        addRenderableWidget(searchBox);

        addRenderableWidget(Button.builder(Component.literal("Save & Close"), b -> {
            saveAndClose();
        }).bounds(cx - 50, cy + PANEL_H / 2 + 8, 100, 20).build());

        rebuildUnlockedList();
    }

    private void rebuildUnlockedList() {
        unlockedList.clear();
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        String q = searchBox != null ? searchBox.getValue().trim().toLowerCase(Locale.ROOT) : "";
        FabricatorPlayerData data = player.getData(ModAttachments.FABRICATOR_DATA);
        data.ensureAutoUnlocks();

        Collection<Hero> source = player.isCreative() ? HeroRegistry.INSTANCE.getAllHeroes() : data.getUnlockedSuits().toList();
        for (Hero h : source) {
            if (h.isHidden() || storedList.contains(h)) continue;
            if (!q.isEmpty() && !NodeSelector.matches(h, q)) continue;
            unlockedList.add(h);
        }
        unlockedList.sort(Comparator.comparing(h -> HeroIteration.formatHero(h.getDefault())));
        unlockedScroll = Mth.clamp(unlockedScroll, 0, Math.max(0, unlockedList.size() - 7));
    }

    private void saveAndClose() {
        List<String> ids = storedList.stream().map(Hero::getName).toList();
        PacketDistributor.sendToServer(new SaveSuitDrivePayload(ids, mainHand));
        onClose();
    }

    @Override
    public void removed() {
        super.removed();
        if (databasePos != null && stateSent) {
            PacketDistributor.sendToServer(new SuitDatabaseStatePayload(databasePos, false));
            stateSent = false;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        // Disable MC 1.21.1 menu blur so the download screen stays crisp
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        gui.fillGradient(0, 0, width, height,
                FabricatorColors.withAlpha(FabricatorColors.BG1, 0.85F),
                FabricatorColors.withAlpha(FabricatorColors.BG2, 0.92F));

        int cx = width / 2;
        int cy = height / 2;
        int leftX = cx - PANEL_W - 10;
        int rightX = cx + 10;
        int topY = cy - PANEL_H / 2;

        // Left Panel: Unlocked Suits
        gui.drawString(font, Component.translatable("gui.suit_download.unlocked"), leftX, topY - 34, FabricatorColors.TEXT, true);
        gui.fill(leftX, topY, leftX + PANEL_W, topY + PANEL_H, FabricatorColors.SIDEBAR_BG);
        gui.renderOutline(leftX, topY, PANEL_W, PANEL_H, FabricatorColors.SIDEBAR_BORDER);
        renderHeroList(gui, unlockedList, leftX, topY, unlockedScroll, mouseX, mouseY);

        // Right Panel: Stored Suits on Drive
        gui.drawString(font, Component.translatable("gui.suit_download.stored").append(" (" + storedList.size() + "/" + MAX_SUITS + ")"),
                rightX, topY - 14, 0xFFFFDD66, true);
        gui.fill(rightX, topY, rightX + PANEL_W, topY + PANEL_H, FabricatorColors.SIDEBAR_BG);
        gui.renderOutline(rightX, topY, PANEL_W, PANEL_H, 0xFFFFDD66);
        renderHeroList(gui, storedList, rightX, topY, storedScroll, mouseX, mouseY);

        super.render(gui, mouseX, mouseY, partialTick);
    }

    private void renderHeroList(GuiGraphics gui, List<Hero> list, int x, int y, int scroll, int mouseX, int mouseY) {
        int rowH = 20;
        int maxRows = 7;
        gui.enableScissor(x + 2, y + 2, x + PANEL_W - 2, y + PANEL_H - 2);
        for (int i = 0; i < maxRows && i + scroll < list.size(); i++) {
            Hero h = list.get(i + scroll);
            int ry = y + 4 + i * rowH;
            boolean hov = mouseX >= x + 4 && mouseX <= x + PANEL_W - 4 && mouseY >= ry && mouseY < ry + rowH - 1;
            gui.fill(x + 4, ry, x + PANEL_W - 4, ry + rowH - 2, hov ? 0xFF285C6E : 0xFF1A262B);
            gui.renderItem(h.getDefault().createArmor(h.getCorePieceOfSet()), x + 6, ry + 1);
            String name = HeroIteration.formatHero(h.getDefault());
            gui.drawString(font, name, x + 26, ry + 5, 0xFFEEEEEE, false);
        }
        gui.disableScissor();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        int cx = width / 2;
        int cy = height / 2;
        int leftX = cx - PANEL_W - 10;
        int rightX = cx + 10;
        int topY = cy - PANEL_H / 2;
        int rowH = 20;

        if (mouseX >= leftX + 4 && mouseX <= leftX + PANEL_W - 4 && mouseY >= topY + 4 && mouseY <= topY + PANEL_H - 4) {
            int idx = (int) ((mouseY - (topY + 4)) / rowH) + unlockedScroll;
            if (idx >= 0 && idx < unlockedList.size() && storedList.size() < MAX_SUITS) {
                storedList.add(unlockedList.get(idx));
                rebuildUnlockedList();
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2F));
                return true;
            }
        }
        if (mouseX >= rightX + 4 && mouseX <= rightX + PANEL_W - 4 && mouseY >= topY + 4 && mouseY <= topY + PANEL_H - 4) {
            int idx = (int) ((mouseY - (topY + 4)) / rowH) + storedScroll;
            if (idx >= 0 && idx < storedList.size()) {
                storedList.remove(idx);
                rebuildUnlockedList();
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 0.9F));
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int dir = scrollY > 0 ? -1 : 1;
        if (mouseX < width / 2.0) {
            unlockedScroll = Mth.clamp(unlockedScroll + dir, 0, Math.max(0, unlockedList.size() - 7));
        } else {
            storedScroll = Mth.clamp(storedScroll + dir, 0, Math.max(0, storedList.size() - 7));
        }
        return true;
    }
}
