package com.fiskmods.heroes.client.screen.nodes;

import com.fiskmods.heroes.client.render.SuitPreviewRenderer;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.fabricator.FabricatorNode;
import com.fiskmods.heroes.common.fabricator.FabricatorPlayerData;
import com.fiskmods.heroes.common.fabricator.FabricatorPriceType;
import com.fiskmods.heroes.common.fabricator.FabricatorRegistry;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.network.SuitDatabaseStatePayload;
import com.fiskmods.heroes.common.network.UnlockFabricatorNodePayload;
import com.fiskmods.heroes.common.sound.ModSounds;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

import java.util.*;

/**
 * 1:1 animated hexagonal Suit Database tree screen ported from 1.7.10 GuiHeroTree / NodeTree / Node / Sidebar.
 * Overrides renderBackground() as a no-op so Minecraft 1.21.1 never applies menu blur over the canvas.
 */
public class HeroTreeScreen extends Screen {
    private static final float HEX_RADIUS = 16.0F;
    private static final float[] HEX_SCALES = {1.0F, 0.9F, 0.8F};
    private static final float[] HEX_X = {0.0F, 13.856406F, 13.856406F, 0.0F, -13.856406F, -13.856406F};
    private static final float[] HEX_Y = {-16.0F, -8.0F, 8.0F, 16.0F, 8.0F, -8.0F};

    private static final int MODE_TREE = 0;
    private static final int MODE_NODES = 1;
    private static final int MODE_SUITS = 2;

    private final BlockPos databasePos;
    private final List<HexEntry> entries = new ArrayList<>();
    private final Map<String, HexEntry> entryMap = new HashMap<>();
    private final List<UnlockParticle> particles = new ArrayList<>();

    private EditBox searchBox;
    private int viewMode = MODE_TREE;
    private boolean hideLocked;

    private float panX;
    private float panY = 18.0F;
    private float targetPanX;
    private float targetPanY = 18.0F;
    private float zoom = 1.05F;
    private float targetZoom = 1.05F;

    private boolean dragging;
    private double lastMouseX;
    private double lastMouseY;

    private HexEntry hoveredEntry;
    private HexEntry selectedEntry;
    private float sidebarSlide;
    private float unlockFlash;
    private String lastUnlockedId;
    private boolean stateSent = false;

    public HeroTreeScreen(BlockPos databasePos) {
        super(Component.translatable("block.fiskheroes.suit_database"));
        this.databasePos = databasePos;
    }

    @Override
    protected void init() {
        super.init();
        if (databasePos != null && !stateSent) {
            PacketDistributor.sendToServer(new SuitDatabaseStatePayload(databasePos, true));
            stateSent = true;
        }

        searchBox = new EditBox(font, width - 118, 6, 110, 14, Component.literal("Search"));
        searchBox.setMaxLength(40);
        searchBox.setHint(Component.literal("Search...").withStyle(ChatFormatting.DARK_GRAY));
        searchBox.setResponder(q -> rebuildLayout());
        addRenderableWidget(searchBox);

        rebuildLayout();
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

    /**
     * CRITICAL for MC 1.21.1: disable vanilla blur pass so the hexagon tree stays razor-sharp.
     */
    @Override
    public void renderBackground(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        // intentionally empty — we render our own crisp sci-fi gradient in render()
    }

    private FabricatorPlayerData getData() {
        Player p = Minecraft.getInstance().player;
        if (p == null) return new FabricatorPlayerData();
        FabricatorPlayerData d = p.getData(ModAttachments.FABRICATOR_DATA);
        d.ensureAutoUnlocks();
        return d;
    }

    private void rebuildLayout() {
        entries.clear();
        entryMap.clear();
        FabricatorPlayerData data = getData();
        String query = searchBox != null ? searchBox.getValue().trim().toLowerCase(Locale.ROOT) : "";

        List<FabricatorNode> all = new ArrayList<>(FabricatorRegistry.INSTANCE.getAllNodes());
        all.sort(Comparator.comparing(n -> {
            if (n.isLevelable) return "0_" + n.id;
            if (n.getSuit() == null) return "1_" + n.id;
            return "2_" + n.getLocalizedName();
        }));

        List<FabricatorNode> filtered = new ArrayList<>();
        for (FabricatorNode node : all) {
            if (node.hideUntilAvailable && !data.isOpen(node) && !data.isUnlocked(node.id)) continue;
            if (hideLocked && !data.isUnlocked(node.id) && !data.isOpen(node)) continue;
            if (viewMode == MODE_SUITS && node.getSuit() == null) continue;
            if (viewMode == MODE_NODES && node.getSuit() != null) continue;
            if (!query.isEmpty() && !node.getLocalizedName().toLowerCase(Locale.ROOT).contains(query)
                    && !node.id.toLowerCase(Locale.ROOT).contains(query)) continue;
            filtered.add(node);
        }

        if (viewMode == MODE_TREE && query.isEmpty()) {
            layoutTreeMode(filtered);
        } else {
            layoutHexGrid(filtered);
        }
    }

    private void layoutTreeMode(List<FabricatorNode> nodes) {
        List<FabricatorNode> tierRoots = new ArrayList<>();
        List<FabricatorNode> abilityNodes = new ArrayList<>();
        List<FabricatorNode> suitNodes = new ArrayList<>();

        for (FabricatorNode n : nodes) {
            if (n.isLevelable) tierRoots.add(n);
            else if (n.getSuit() == null) abilityNodes.add(n);
            else suitNodes.add(n);
        }

        // Row 0: Levelable Tier nodes horizontally centered
        float tierStepX = 46.0F;
        float startTierX = -((tierRoots.size() - 1) * tierStepX) / 2.0F;
        for (int i = 0; i < tierRoots.size(); i++) {
            addEntry(tierRoots.get(i), startTierX + i * tierStepX, -145.0F);
        }

        // Middle staggered hex grid: Non-suit capability nodes
        int abCols = Math.max(5, Math.min(9, abilityNodes.size()));
        float hexStepX = 44.0F;
        float hexStepY = 38.0F;
        for (int i = 0; i < abilityNodes.size(); i++) {
            int col = i % abCols;
            int row = i / abCols;
            float x = (col - (abCols - 1) / 2.0F) * hexStepX + (row % 2 == 1 ? hexStepX * 0.5F : 0.0F);
            float y = -80.0F + row * hexStepY;
            addEntry(abilityNodes.get(i), x, y);
        }

        int abRows = abilityNodes.isEmpty() ? 0 : (abilityNodes.size() + abCols - 1) / abCols;
        float suitStartY = -70.0F + abRows * hexStepY + 28.0F;

        // Lower staggered hex grid: All Suit nodes sorted by tier then name
        suitNodes.sort(Comparator.comparingInt((FabricatorNode n) -> n.getSuit().getTier() != null ? n.getSuit().getTier().tier : 0)
                .thenComparing(FabricatorNode::getLocalizedName));
        int suitCols = 11;
        for (int i = 0; i < suitNodes.size(); i++) {
            int col = i % suitCols;
            int row = i / suitCols;
            float x = (col - (suitCols - 1) / 2.0F) * hexStepX + (row % 2 == 1 ? hexStepX * 0.5F : 0.0F);
            float y = suitStartY + row * hexStepY;
            addEntry(suitNodes.get(i), x, y);
        }
    }

    private void layoutHexGrid(List<FabricatorNode> nodes) {
        int cols = 9;
        float stepX = 44.0F;
        float stepY = 38.0F;
        for (int i = 0; i < nodes.size(); i++) {
            int col = i % cols;
            int row = i / cols;
            float x = (col - (cols - 1) / 2.0F) * stepX + (row % 2 == 1 ? stepX * 0.5F : 0.0F);
            float y = (row - 2) * stepY;
            addEntry(nodes.get(i), x, y);
        }
    }

    private void addEntry(FabricatorNode node, float x, float y) {
        HexEntry e = new HexEntry(node, x, y);
        entries.add(e);
        entryMap.put(node.id, e);
    }

    @Override
    public void tick() {
        super.tick();
        float targetSlide = selectedEntry != null ? 1.0F : 0.0F;
        sidebarSlide += (targetSlide - sidebarSlide) * 0.28F;
        panX += (targetPanX - panX) * 0.28F;
        panY += (targetPanY - panY) * 0.28F;
        zoom += (targetZoom - zoom) * 0.28F;
        if (unlockFlash > 0.0F) {
            unlockFlash = Math.max(0.0F, unlockFlash - 0.06F);
        }

        Iterator<UnlockParticle> it = particles.iterator();
        while (it.hasNext()) {
            UnlockParticle p = it.next();
            p.x += p.vx;
            p.y += p.vy;
            p.vy += 0.12F;
            p.life--;
            if (p.life <= 0) it.remove();
        }
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        // Crisp dark sci-fi backdrop gradient (NO blur!)
        gui.fillGradient(0, 0, width, height,
                FabricatorColors.withAlpha(FabricatorColors.BG1, 0.90F),
                FabricatorColors.withAlpha(FabricatorColors.BG2, 0.96F));

        // Subtle sci-fi background hex dot grid
        float cx = width / 2.0F - sidebarSlide * 80.0F + panX * zoom;
        float cy = height / 2.0F + panY * zoom;

        hoveredEntry = null;
        float bestDist = HEX_RADIUS * zoom;
        if (!isOverSidebar(mouseX, mouseY) && mouseY > 28) {
            for (HexEntry e : entries) {
                float sx = cx + e.x * zoom;
                float sy = cy + e.y * zoom;
                float dist = (float) Math.hypot(mouseX - sx, mouseY - sy);
                if (dist < bestDist) {
                    bestDist = dist;
                    hoveredEntry = e;
                }
            }
        }

        Player player = Minecraft.getInstance().player;
        FabricatorPlayerData data = getData();
        float time = (player != null ? player.tickCount : 0) + partialTick;
        float pulse = 0.5F + 0.5F * Mth.sin(time * 0.14F);

        gui.enableScissor(0, 26, width, height);

        // 1. Thick quad connecting ribbons & directional arrows
        gui.flush();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        renderConnections(gui, cx, cy, data, pulse);

        // 2. 3-layered hexagons
        renderHexagons(gui, cx, cy, player, data, pulse);

        // 3. Flush before rendering item/text icons
        gui.flush();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        renderNodeIcons(gui, cx, cy, data);

        // 4. Unlock burst particles
        for (UnlockParticle p : particles) {
            float alpha = Math.max(0.0F, Math.min(1.0F, p.life / 25.0F));
            gui.fill((int) p.x - 2, (int) p.y - 2, (int) p.x + 2, (int) p.y + 2,
                    FabricatorColors.withAlpha(p.color, alpha));
        }

        gui.disableScissor();

        // 5. Top navigation bar (drawn crisp above canvas)
        renderTopBar(gui, mouseX, mouseY);

        // 6. Hovered Node Label Pill
        if (hoveredEntry != null && selectedEntry != hoveredEntry) {
            String label = hoveredEntry.node.getLocalizedName();
            int tw = font.width(label);
            int lx = mouseX + 12;
            int ly = mouseY - 6;
            if (lx + tw + 12 > width) lx = mouseX - tw - 16;
            gui.fill(lx - 4, ly - 3, lx + tw + 4, ly + 11, 0xF010171A);
            gui.renderOutline(lx - 4, ly - 3, tw + 8, 14, FabricatorColors.withAlpha(FabricatorColors.TEXT, 0.85F));
            gui.drawString(font, label, lx, ly, FabricatorColors.TEXT, false);
        }

        // 7. Sliding 160px Right Sidebar with rotating 3D suit preview
        if (sidebarSlide > 0.02F && selectedEntry != null) {
            renderSidebar(gui, mouseX, mouseY, player, data, time);
        }

        // Render widgets (searchBox) on top cleanly with no blur!
        super.render(gui, mouseX, mouseY, partialTick);
    }

    private void renderConnections(GuiGraphics gui, float cx, float cy, FabricatorPlayerData data, float pulse) {
        PoseStack pose = gui.pose();
        pose.pushPose();
        Matrix4f mat = pose.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean any = false;
        float halfW = Math.max(1.0F, 1.5F * zoom);

        for (HexEntry e : entries) {
            boolean unlocked = data.isUnlocked(e.node.id);
            boolean open = data.isOpen(e.node);
            boolean focus = (hoveredEntry == e || selectedEntry == e);

            for (String reqId : e.node.requirements) {
                HexEntry req = entryMap.get(reqId);
                if (req == null) continue;
                boolean reqUnlocked = data.isUnlocked(reqId);
                if (!focus && viewMode == MODE_TREE && e.node.getSuit() != null && !reqUnlocked && !open) {
                    continue;
                }
                int rgb;
                int alpha;
                if (unlocked) {
                    rgb = FabricatorColors.NODE_UNLOCKED_0;
                    alpha = focus ? 255 : 150;
                } else if (open) {
                    rgb = FabricatorColors.lerp(FabricatorColors.NODE_RDY1_0, FabricatorColors.NODE_RDY2_0, pulse);
                    alpha = focus ? 255 : 165;
                } else {
                    rgb = FabricatorColors.NODE_OPEN_0;
                    alpha = focus ? 220 : 75;
                }

                float r = ((rgb >> 16) & 0xFF) / 255.0F;
                float g = ((rgb >> 8) & 0xFF) / 255.0F;
                float b = (rgb & 0xFF) / 255.0F;
                float a = alpha / 255.0F;

                float x1 = cx + req.x * zoom;
                float y1 = cy + req.y * zoom;
                float x2 = cx + e.x * zoom;
                float y2 = cy + e.y * zoom;
                float dx = x2 - x1;
                float dy = y2 - y1;
                float len = (float) Math.hypot(dx, dy);
                if (len < 1.0F) continue;

                float nx = -dy / len * halfW;
                float ny = dx / len * halfW;
                buf.addVertex(mat, x1 + nx, y1 + ny, 0).setColor(r, g, b, a);
                buf.addVertex(mat, x2 + nx, y2 + ny, 0).setColor(r, g, b, a);
                buf.addVertex(mat, x2 - nx, y2 - ny, 0).setColor(r, g, b, a);
                buf.addVertex(mat, x1 - nx, y1 - ny, 0).setColor(r, g, b, a);
                any = true;
            }
        }

        if (any) {
            BufferUploader.drawWithShader(buf.buildOrThrow());
        }
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        pose.popPose();
    }

    private void renderHexagons(GuiGraphics gui, float cx, float cy, Player player, FabricatorPlayerData data, float pulse) {
        PoseStack pose = gui.pose();
        pose.pushPose();
        Matrix4f mat = pose.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        for (HexEntry e : entries) {
            float sx = cx + e.x * zoom;
            float sy = cy + e.y * zoom;
            if (sx < -40 || sx > width + 40 || sy < -20 || sy > height + 40) continue;

            boolean unlocked = data.isUnlocked(e.node.id);
            boolean canUnlock = data.canUnlock(player, e.node);
            boolean open = data.isOpen(e.node);
            boolean isCosmic = e.node.getSuit() != null && e.node.getSuit().isCosmic();
            boolean isHovered = (hoveredEntry == e || selectedEntry == e);

            int[] colors;
            if (unlocked) {
                colors = isCosmic
                        ? new int[]{FabricatorColors.NODE_COSMIC_0, FabricatorColors.NODE_COSMIC_1, FabricatorColors.NODE_COSMIC_2}
                        : new int[]{FabricatorColors.NODE_UNLOCKED_0, FabricatorColors.NODE_UNLOCKED_1, FabricatorColors.NODE_UNLOCKED_2};
            } else if (canUnlock) {
                colors = new int[]{
                        FabricatorColors.lerp(FabricatorColors.NODE_RDY1_0, FabricatorColors.NODE_RDY2_0, pulse),
                        FabricatorColors.lerp(FabricatorColors.NODE_RDY1_1, FabricatorColors.NODE_RDY2_1, pulse),
                        FabricatorColors.lerp(FabricatorColors.NODE_RDY1_2, FabricatorColors.NODE_RDY2_2, pulse)
                };
            } else if (open) {
                colors = new int[]{FabricatorColors.NODE_OPEN_0, FabricatorColors.NODE_OPEN_1, FabricatorColors.NODE_OPEN_2};
            } else {
                colors = new int[]{FabricatorColors.NODE_LOCKED_0, FabricatorColors.NODE_LOCKED_1, FabricatorColors.NODE_LOCKED_2};
            }

            float hoverBoost = isHovered ? 1.10F : 1.0F;
            if (e.node.id.equals(lastUnlockedId) && unlockFlash > 0.0F) {
                hoverBoost += unlockFlash * 0.25F;
            }

            for (int layer = 0; layer < 3; layer++) {
                float sc = HEX_SCALES[layer] * zoom * hoverBoost;
                int rgb = colors[layer];
                if (isHovered && layer == 0) {
                    rgb = FabricatorColors.lerp(rgb, 0xFFFFFF, 0.50F);
                }
                int centerRgb = FabricatorColors.lerp(rgb, 0x000000, 0.33F);
                float cr = ((centerRgb >> 16) & 0xFF) / 255.0F;
                float cg = ((centerRgb >> 8) & 0xFF) / 255.0F;
                float cb = (centerRgb & 0xFF) / 255.0F;
                float r = ((rgb >> 16) & 0xFF) / 255.0F;
                float g = ((rgb >> 8) & 0xFF) / 255.0F;
                float b = (rgb & 0xFF) / 255.0F;

                BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
                buf.addVertex(mat, sx, sy, 0).setColor(cr, cg, cb, 0.98F);
                for (int i = 0; i <= 6; i++) {
                    int idx = i % 6;
                    buf.addVertex(mat, sx + HEX_X[idx] * sc, sy + HEX_Y[idx] * sc, 0).setColor(r, g, b, 0.98F);
                }
                BufferUploader.drawWithShader(buf.buildOrThrow());
            }
        }

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        pose.popPose();
    }

    private void renderNodeIcons(GuiGraphics gui, float cx, float cy, FabricatorPlayerData data) {
        for (HexEntry e : entries) {
            float sx = cx + e.x * zoom;
            float sy = cy + e.y * zoom;
            if (sx < -40 || sx > width + 40 || sy < -20 || sy > height + 40) continue;

            boolean unlocked = data.isUnlocked(e.node.id);
            boolean open = data.isOpen(e.node);
            ItemStack iconStack = e.node.getDisplayIconStack();

            if (!iconStack.isEmpty()) {
                gui.pose().pushPose();
                gui.pose().translate(sx, sy, 10);
                gui.pose().scale(zoom, zoom, 1.0F);
                gui.renderItem(iconStack, -8, -8);
                gui.pose().popPose();
            } else if (e.node.icon != null && e.node.icon.texture() != null) {
                int s = Math.max(8, (int) (16 * zoom));
                RenderSystem.setShaderColor(unlocked ? 1.0F : 0.78F, unlocked ? 1.0F : 0.78F, unlocked ? 1.0F : 0.78F, 1.0F);
                gui.blit(e.node.icon.texture(), (int) (sx - s / 2.0F), (int) (sy - s / 2.0F), 0, 0, s, s, s, s);
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            } else if (e.node.icon != null && e.node.icon.text() != null) {
                String txt = e.node.icon.text();
                int tw = font.width(txt);
                gui.drawString(font, txt, (int) (sx - tw / 2.0F), (int) (sy - 4), unlocked ? 0xFFFFFFFF : 0xFFBBCCDD, true);
            }

            // Padlock icon from widgets.png UV (36, 42) 7x7
            if (!unlocked && !open) {
                gui.blit(FabricatorColors.WIDGETS, (int) (sx + 5 * zoom), (int) (sy + 4 * zoom), 36, 42, 7, 7, 256, 256);
            }
        }
    }

    private void renderTopBar(GuiGraphics gui, int mouseX, int mouseY) {
        gui.fill(0, 0, width, 26, 0xEE0E1519);
        gui.fill(0, 26, width, 27, FabricatorColors.withAlpha(FabricatorColors.SIDEBAR_BORDER, 0.9F));

        String[] labels = {"Tree", "Nodes", "Suits", hideLocked ? "Show All" : "Hide Locked"};
        int bx = 8;
        for (int i = 0; i < labels.length; i++) {
            int bw = font.width(labels[i]) + 14;
            boolean active = (i < 3 && viewMode == i) || (i == 3 && hideLocked);
            boolean hov = mouseX >= bx && mouseX <= bx + bw && mouseY >= 5 && mouseY <= 21;
            int bg = active ? 0xFF285C6E : (hov ? 0xFF203842 : 0xFF162228);
            int border = active ? 0xFF7CE6FF : 0xFF3E616E;
            gui.fill(bx, 5, bx + bw, 21, bg);
            gui.renderOutline(bx, 5, bw, 16, border);
            gui.drawString(font, labels[i], bx + 7, 9, active ? 0xFFFFFFFF : FabricatorColors.TEXT, false);
            bx += bw + 5;
        }
    }

    private void renderSidebar(GuiGraphics gui, int mouseX, int mouseY, Player player, FabricatorPlayerData data, float time) {
        int sw = 160;
        int sx = (int) (width - sw * sidebarSlide);
        gui.fill(sx, 27, sx + sw, height, 0xF212191C);
        gui.fill(sx, 27, sx + 1, height, FabricatorColors.SIDEBAR_BORDER);

        FabricatorNode node = selectedEntry.node;
        Hero suit = node.getSuit();
        boolean unlocked = data.isUnlocked(node.id);
        boolean open = data.isOpen(node);
        boolean canUnlock = data.canUnlock(player, node);

        gui.enableScissor(sx + 1, 27, sx + sw, height - 38);

        int y = 36;
        // Close button
        gui.drawString(font, "x", sx + sw - 12, y - 4, 0xFFBBBBBB, false);

        // Title
        gui.drawString(font, node.getLocalizedName(), sx + 10, y, FabricatorColors.TEXT, true);
        y += 12;

        if (suit != null) {
            int tier = suit.getTier() != null ? suit.getTier().tier : 1;
            gui.drawString(font, "Tier " + tier + (suit.isCosmic() ? "  [Cosmic]" : ""), sx + 10, y,
                    suit.isCosmic() ? 0xFFCC88FF : 0xFFFFDD66, false);
            y += 12;
            // Live rotating 3D suit preview box!
            int boxX = sx + 22;
            int boxW = sw - 44;
            int boxH = 74;
            gui.fill(boxX, y, boxX + boxW, y + boxH, 0xAA0A0F12);
            gui.renderOutline(boxX, y, boxW, boxH, FabricatorColors.withAlpha(suit.isCosmic() ? 0xC98BFF : 0x4CA8C2, 0.7F));
            SuitPreviewRenderer.renderHeroInGui(gui, suit.getDefault(), boxX + boxW / 2.0F, y + boxH - 6.0F, 30.0F, time * 2.2F);
            y += boxH + 8;
        } else {
            Component desc = node.getDescription();
            if (desc != null) {
                for (var line : font.split(desc, sw - 20)) {
                    gui.drawString(font, line, sx + 10, y, 0xFFB8CFD6, false);
                    y += 10;
                }
                y += 4;
            }
        }

        // Prerequisites
        if (!node.requirements.isEmpty()) {
            gui.drawString(font, Component.translatable("gui.suit_database.missing.nodes"), sx + 10, y, 0xFF88AABB, false);
            y += 11;
            for (String reqId : node.requirements) {
                FabricatorNode req = FabricatorRegistry.INSTANCE.getNode(reqId);
                boolean reqDone = data.isUnlocked(reqId);
                String name = req != null ? req.getLocalizedName() : reqId;
                gui.drawString(font, (reqDone ? "[v] " : "[ ] ") + name, sx + 12, y,
                        reqDone ? FabricatorColors.CRIT_COMPLETE : 0xFFFF7766, false);
                y += 10;
            }
            y += 4;
        }

        // Criteria
        if (!node.criteria.isEmpty()) {
            gui.drawString(font, "Objectives:", sx + 10, y, 0xFF88AABB, false);
            y += 11;
            for (FabricatorNode.CriterionInfo c : node.criteria) {
                boolean met = data.isCriterionMet(player, node, c);
                for (var line : font.split(Component.literal(met ? "[v] " : "[ ] ").append(c.getDescription()), sw - 22)) {
                    gui.drawString(font, line, sx + 12, y, met ? FabricatorColors.CRIT_COMPLETE : 0xFFCCCCCC, false);
                    y += 10;
                }
            }
            y += 4;
        }

        // Price list
        if (node.hasAnyPrice()) {
            gui.drawString(font, "Cost:", sx + 10, y, 0xFF88AABB, false);
            y += 11;
            for (FabricatorPriceType type : FabricatorPriceType.values()) {
                int cost = node.getPriceRequirement(type);
                if (cost <= 0) continue;
                int have = type.get(player);
                boolean enough = (player != null && player.isCreative()) || have >= cost;
                gui.blit(FabricatorColors.WIDGETS, sx + 12, y, type.ordinal() * 9, 116, 9, 9, 256, 256);
                String label = switch (type) {
                    case IRID_GOLD -> cost + "x Iridescent Gold";
                    case TUTRIDIUM -> cost + "x Tutridium Gem";
                    case XP_LEVELS -> cost + " XP Levels";
                };
                gui.drawString(font, label, sx + 24, y + 1, enough ? 0xFFEEEEEE : 0xFFFF6666, false);
                y += 12;
            }
        }

        gui.disableScissor();

        // Unlock button pinned at bottom of sidebar
        int btnX = sx + 14;
        int btnY = height - 32;
        int btnW = sw - 28;
        int btnH = 22;
        boolean btnHover = mouseX >= btnX && mouseX <= btnX + btnW && mouseY >= btnY && mouseY <= btnY + btnH;

        int bg;
        int border;
        String btnText;
        if (unlocked) {
            bg = 0xFF1E4E5E;
            border = 0xFF7CE6FF;
            btnText = Component.translatable("gui.suit_database.unlocked").getString();
        } else if (canUnlock) {
            bg = btnHover ? 0xFF3E8C3A : 0xFF2E6B2B;
            border = 0xFFA1D69A;
            btnText = Component.translatable("gui.suit_database.unlock").getString();
        } else {
            bg = 0xFF222A2E;
            border = 0xFF4A595F;
            btnText = open ? "Locked (Missing Cost)" : "Locked";
        }
        gui.fill(btnX, btnY, btnX + btnW, btnY + btnH, bg);
        gui.renderOutline(btnX, btnY, btnW, btnH, border);
        gui.drawString(font, btnText, btnX + (btnW - font.width(btnText)) / 2, btnY + 7,
                unlocked ? 0xFF7CE6FF : (canUnlock ? 0xFFFFFFFF : 0xFF88999E), false);
    }

    private boolean isOverSidebar(double mouseX, double mouseY) {
        if (selectedEntry == null || sidebarSlide < 0.05F) return false;
        int sx = (int) (width - 160 * sidebarSlide);
        return mouseX >= sx && mouseY >= 27;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;

        // Top bar tabs
        if (mouseY >= 5 && mouseY <= 21) {
            String[] labels = {"Tree", "Nodes", "Suits", hideLocked ? "Show All" : "Hide Locked"};
            int bx = 8;
            for (int i = 0; i < labels.length; i++) {
                int bw = font.width(labels[i]) + 14;
                if (mouseX >= bx && mouseX <= bx + bw) {
                    if (i < 3) viewMode = i;
                    else hideLocked = !hideLocked;
                    rebuildLayout();
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    return true;
                }
                bx += bw + 5;
            }
        }

        // Sidebar clicks
        if (isOverSidebar(mouseX, mouseY) && selectedEntry != null) {
            int sx = (int) (width - 160 * sidebarSlide);
            if (mouseX >= sx + 142 && mouseY <= 44) {
                selectedEntry = null;
                return true;
            }
            int btnX = sx + 14;
            int btnY = height - 32;
            int btnW = 132;
            int btnH = 22;
            if (mouseX >= btnX && mouseX <= btnX + btnW && mouseY >= btnY && mouseY <= btnY + btnH) {
                Player player = Minecraft.getInstance().player;
                FabricatorPlayerData data = getData();
                if (data.canUnlock(player, selectedEntry.node)) {
                    PacketDistributor.sendToServer(new UnlockFabricatorNodePayload(selectedEntry.node.id));
                    data.unlock(player, selectedEntry.node);
                    lastUnlockedId = selectedEntry.node.id;
                    unlockFlash = 1.0F;
                    spawnUnlockBurst(selectedEntry);
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.BLOCK_SUITDATABASE_UNLOCK.get(), 1.0F));
                }
                return true;
            }
            return true;
        }

        // Hex click / drag
        if (mouseY > 27) {
            if (hoveredEntry != null) {
                selectedEntry = hoveredEntry;
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.15F));
                return true;
            }
            if (button == 0) {
                dragging = true;
                lastMouseX = mouseX;
                lastMouseY = mouseY;
                return true;
            }
        }
        return false;
    }

    private void spawnUnlockBurst(HexEntry e) {
        float cx = width / 2.0F - sidebarSlide * 80.0F + panX * zoom;
        float cy = height / 2.0F + panY * zoom;
        float sx = cx + e.x * zoom;
        float sy = cy + e.y * zoom;
        Random r = new Random();
        for (int i = 0; i < 28; i++) {
            float angle = (float) (r.nextDouble() * Math.PI * 2.0);
            float spd = 1.3F + r.nextFloat() * 3.2F;
            particles.add(new UnlockParticle(sx, sy, Mth.cos(angle) * spd, Mth.sin(angle) * spd - 0.8F,
                    i % 2 == 0 ? 0x7CE6FF : 0xA1D69A, 22 + r.nextInt(14)));
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging) {
            targetPanX += (float) ((mouseX - lastMouseX) / zoom);
            targetPanY += (float) ((mouseY - lastMouseY) / zoom);
            panX = targetPanX;
            panY = targetPanY;
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!isOverSidebar(mouseX, mouseY)) {
            targetZoom = Mth.clamp(targetZoom + (float) scrollY * 0.12F, 0.45F, 2.2F);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private static class HexEntry {
        final FabricatorNode node;
        final float x;
        final float y;

        HexEntry(FabricatorNode node, float x, float y) {
            this.node = node;
            this.x = x;
            this.y = y;
        }
    }

    private static class UnlockParticle {
        float x, y, vx, vy;
        final int color;
        int life;

        UnlockParticle(float x, float y, float vx, float vy, int color, int life) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.color = color;
            this.life = life;
        }
    }
}
