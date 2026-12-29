package com.fiskmods.heroes.client.screen.nodes;

import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.fabricator.FabricatorPlayerData;
import com.fiskmods.heroes.common.network.SuitDatabaseStatePayload;
import com.fiskmods.heroes.common.network.UnlockFabricatorNodePayload;
import com.fiskmods.heroes.common.sound.ModSounds;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 1:1 port of 1.7.10 {@code com.fiskmods.heroes.client.gui.nodes.GuiHeroTree}.
 * Exact animated hexagonal Suit Database tree, nodes/suits overviews, branch pruning toggle,
 * back navigation history, smooth pan/zoom, @domain search box, animated unlock particles &
 * padlock break sequence, and sliding 3D preview sidebar.
 */
public class HeroTreeScreen extends Screen {
    private static String lastOpenedNode;
    private static String lastSearch;
    private static DatabaseNodeTree.OverviewType lastOverview;
    public static boolean branchPruning = true;

    public final DatabaseNodeTree tree = new DatabaseNodeTree(this);
    public final DatabaseSidebar sidebar = new DatabaseSidebar(this);
    public DatabaseTextBox searchBox;

    private final List<NavIconButton> navButtons = new ArrayList<>();
    private NavIconButton branchButton;
    private NavIconButton backButton;

    public boolean unlocking;
    public int unlockAmount;
    private float unlockTimer;
    private float prevUnlockTimer;

    private final BlockPos databasePos;
    private boolean stateSent = false;
    private boolean initializedTree = false;
    private final Random random = new Random();

    public HeroTreeScreen(BlockPos databasePos) {
        super(Component.translatable("block.fiskheroes.suit_database"));
        this.databasePos = databasePos;
    }

    @Override
    protected void init() {
        super.init();
        if (this.databasePos != null && !this.stateSent) {
            PacketDistributor.sendToServer(new SuitDatabaseStatePayload(this.databasePos, true));
            this.stateSent = true;
        }

        this.navButtons.clear();
        int x = 15;
        int y = 15;
        this.navButtons.add(new NavIconButton(0, x, y)); // Tree
        x += 18;
        this.navButtons.add(new NavIconButton(1, x, y)); // Nodes
        x += 18;
        this.navButtons.add(new NavIconButton(2, x, y)); // Suits
        x += 30;
        this.branchButton = new NavIconButton(branchPruning ? 5 : 4, x, y); // Branch pruning
        this.navButtons.add(this.branchButton);
        x += 30;
        this.backButton = new NavIconButton(3, x, y); // Back
        this.navButtons.add(this.backButton);

        if (this.searchBox == null) {
            x += 30;
            this.searchBox = new DatabaseTextBox(this.font, x, y, 160, 14);
            this.searchBox.setMaxStringLength(64);
            this.searchBox.setChangeListener(this::updateSearch);
        }

        if (!this.initializedTree) {
            this.initializedTree = true;
            getData().ensureAutoUnlocks();
            if (lastSearch != null) {
                this.searchBox.setText(lastSearch);
                lastSearch = null;
            }
            this.tree.initNodes();
            if (lastOverview != null) {
                this.tree.resetNavigation(lastOverview);
            } else if (lastOpenedNode != null) {
                DatabaseNode node = this.tree.getNode(lastOpenedNode);
                if (node != null) {
                    this.tree.navigateTo(node);
                }
                lastOpenedNode = null;
            }
            lastOverview = null;
        } else {
            this.tree.onResized();
        }
    }

    public void updateSearch(String s) {
        this.tree.initNodes();
    }

    public FabricatorPlayerData getData() {
        Player p = Minecraft.getInstance().player;
        if (p == null) return new FabricatorPlayerData();
        return p.getData(ModAttachments.FABRICATOR_DATA);
    }

    @Override
    public void tick() {
        super.tick();
        this.prevUnlockTimer = this.unlockTimer;
        if (this.unlocking) {
            if (this.unlockAmount > -6) {
                if (--this.unlockAmount >= 0) {
                    this.sidebar.addParticle(this.unlockAmount, 8);
                }
            } else {
                this.unlockTimer += 0.071428575F;
                if (this.prevUnlockTimer <= 0.0F) {
                    Minecraft.getInstance().getSoundManager().play(
                            SimpleSoundInstance.forUI(ModSounds.BLOCK_SUITDATABASE_UNLOCK.get(),
                                    0.9F + this.random.nextFloat() * 0.2F));
                }
                if (this.unlockTimer > 1.0F) {
                    DatabaseNode sel = this.sidebar.selected();
                    Player player = Minecraft.getInstance().player;
                    if (sel != null && player != null) {
                        FabricatorPlayerData data = getData();
                        if (data.canUnlock(player, sel.entry)) {
                            data.unlock(player, sel.entry);
                            data.ensureAutoUnlocks();
                            PacketDistributor.sendToServer(new UnlockFabricatorNodePayload(sel.entry.id));
                        }
                    }
                    this.unlockTimer = 0.0F;
                    this.unlocking = false;
                }
            }
        }

        this.tree.update();
        Player tickPlayer = Minecraft.getInstance().player;
        if (tickPlayer != null) {
            this.tree.refreshNodeStatuses(tickPlayer, getData());
        }
        this.sidebar.update();
        if (this.searchBox != null) {
            this.searchBox.setEnabled(this.tree.getOverview() != null);
            this.searchBox.update();
        }
        for (NavIconButton b : this.navButtons) {
            b.update();
        }
        if (this.backButton != null) {
            this.backButton.enabled = this.tree.canGoBack();
        }
    }

    public void triggerUnlock(int amount) {
        this.unlocking = true;
        this.unlockAmount = amount;
    }

    public float getUnlockTimer(float partialTick) {
        return Mth.lerp(partialTick, this.prevUnlockTimer, this.unlockTimer);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        // Disable MC 1.21.1 menu blur; render crisp 1.7.10 dark overlay gradient in render()
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        // 1.7.10 drawDefaultBackground() crisp dark gradient without blur
        gui.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);

        Player player = Minecraft.getInstance().player;
        FabricatorPlayerData data = getData();

        int treeMouseX = mouseX;
        int treeMouseY = mouseY;
        boolean overTopControls = this.searchBox != null
                && mouseX >= 15 && mouseX < this.searchBox.xPosition + this.searchBox.width
                && mouseY >= 15 && mouseY < 29;
        if (overTopControls) {
            treeMouseX = Integer.MIN_VALUE;
            treeMouseY = Integer.MIN_VALUE;
        }

        // 1. Hexagonal node tree + connecting lines + flying label pill
        this.tree.drawTree(gui, treeMouseX, treeMouseY, partialTick, player, data, this.font);

        // 2. Top-left crisp icon toolbar & search box + sliding right sidebar
        gui.flush();
        gui.pose().pushPose();
        gui.pose().translate(0.0F, 0.0F, 500.0F);
        if (this.searchBox != null) {
            this.searchBox.drawTextBox(gui, mouseX, mouseY, partialTick);
        }
        this.sidebar.drawSidebar(gui, treeMouseX, treeMouseY, partialTick, player, data, this.font);
        for (NavIconButton b : this.navButtons) {
            b.render(gui, mouseX, mouseY, partialTick);
        }
        List<Component> hoverText = this.sidebar.getHoverText(player, data);
        if (!hoverText.isEmpty()) {
            gui.renderComponentTooltip(this.font, hoverText, mouseX, mouseY);
        }
        gui.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.unlocking) return true;

        for (NavIconButton b : this.navButtons) {
            if (b.enabled && b.isInside(mouseX, mouseY) && button == 0) {
                handleNavAction(b.id);
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                return true;
            }
        }

        if (this.searchBox != null) {
            this.searchBox.mouseClicked(mouseX, mouseY, button);
            if (mouseX >= 15 && mouseX < this.searchBox.xPosition + this.searchBox.width && mouseY >= 15 && mouseY < 29) {
                return true;
            }
        }

        Player player = Minecraft.getInstance().player;
        FabricatorPlayerData data = getData();
        if (this.sidebar.isOverSidebar(mouseX, 1.0F) && button == 0) {
            this.sidebar.mouseClicked(mouseX, mouseY, button, player, data);
            return true;
        }

        this.tree.mouseClicked(mouseX, mouseY, button);
        this.sidebar.mouseClicked(mouseX, mouseY, button, player, data);
        return true;
    }

    private void handleNavAction(int id) {
        if (id == 3) {
            this.tree.navigateBack();
        } else if (id == 4 || id == 5) {
            branchPruning = (id == 4);
            this.branchButton.id = 9 - id;
            this.tree.initNodes();
        } else {
            this.tree.resetNavigation(id);
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.unlocking) return true;
        this.tree.mouseDragged(mouseX, mouseY, button);
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        this.tree.mouseReleased(button);
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.unlocking) return true;
        if (this.sidebar.mouseScrolled(mouseX, scrollY, 1.0F)) {
            return true;
        }
        this.tree.mouseScrolled(scrollY);
        return true;
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (this.searchBox != null && this.searchBox.charTyped(codePoint)) {
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.searchBox != null && this.searchBox.keyPressed(keyCode, modifiers)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE
                || (this.searchBox != null && !this.searchBox.isFocused()
                && Minecraft.getInstance().options.keyInventory.matches(keyCode, scanCode))) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void removed() {
        super.removed();
        lastOpenedNode = this.tree.focused() != null ? this.tree.focused().entry.id : null;
        lastSearch = this.searchBox != null ? this.searchBox.getText() : null;
        lastOverview = this.tree.getOverview();
        if (this.databasePos != null && this.stateSent) {
            PacketDistributor.sendToServer(new SuitDatabaseStatePayload(this.databasePos, false));
            this.stateSent = false;
        }
    }

    /**
     * Exact 1.7.10 {@code GuiHeroTree.Button} 14x14 floating icon button rendered from {@code widgets.png} row y=102.
     */
    private static class NavIconButton {
        public int id;
        public final int x;
        public final int y;
        public final int width = 14;
        public final int height = 14;
        public boolean enabled = true;
        public boolean hovered;
        public float hover;
        public float prevHover;

        NavIconButton(int id, int x, int y) {
            this.id = id;
            this.x = x;
            this.y = y;
        }

        boolean isInside(double mx, double my) {
            return mx >= x && my >= y && mx < x + width && my < y + height;
        }

        void update() {
            this.prevHover = this.hover;
            float target = this.enabled ? (this.hovered ? 1.0F : 0.0F) : -1.0F;
            this.hover += (target - this.hover) / 4.0F;
        }

        void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
            this.hovered = isInside(mouseX, mouseY);
            float f = Mth.lerp(partialTick, this.prevHover, this.hover);
            int color = f < 0.0F
                    ? FabricatorColors.blend(FabricatorColors.BUTTON_NAV, FabricatorColors.BUTTON_NAV_LKD, -f)
                    : FabricatorColors.blend(FabricatorColors.BUTTON_NAV, FabricatorColors.BUTTON_NAVH, f);

            float r = ((color >> 16) & 0xFF) / 255.0F;
            float g = ((color >> 8) & 0xFF) / 255.0F;
            float b = (color & 0xFF) / 255.0F;
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(r, g, b, 1.0F);
            gui.blit(FabricatorColors.WIDGETS, this.x, this.y, this.id * this.width, 102, this.width, this.height, 256, 256);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }
}
