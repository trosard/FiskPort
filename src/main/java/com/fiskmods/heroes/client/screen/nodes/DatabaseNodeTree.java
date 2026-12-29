package com.fiskmods.heroes.client.screen.nodes;

import com.fiskmods.heroes.common.fabricator.FabricatorNode;
import com.fiskmods.heroes.common.fabricator.FabricatorPlayerData;
import com.fiskmods.heroes.common.fabricator.FabricatorRegistry;
import com.fiskmods.heroes.common.fabricator.NodeSelector;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * 1:1 port of 1.7.10 {@code com.fiskmods.heroes.client.gui.nodes.NodeTree}.
 * Supports Tree (circle of levelable roots + parent/child tree view on click), Nodes overview,
 * Suits overview, Branch Pruning, smooth panning/zooming, navigation history, and animated label pills.
 */
public class DatabaseNodeTree {
    private record NavEntry(DatabaseNode node, OverviewType overview) {}

    public enum OverviewType {
        NODES(t -> t.entry.getSuit() == null),
        SUITS(t -> t.entry.getSuit() != null);

        private final Predicate<DatabaseNode> pred;

        OverviewType(Predicate<DatabaseNode> pred) {
            this.pred = pred;
        }
    }

    private final Set<DatabaseNode> nodes = new TreeSet<>();
    private final List<DatabaseNode> allNodes = new ArrayList<>();
    private final List<DatabaseNodeLine> lines = new ArrayList<>();
    private final LinkedList<NavEntry> navHistory = new LinkedList<>();

    private DatabaseNode focused;
    private DatabaseNode hovered;
    private float minBoundsX, minBoundsY, boundsW, boundsH;
    private boolean hasBounds;
    private OverviewType overview;

    private float panX;
    private float prevPanX;
    private float panY;
    private float prevPanY;
    private float panTargetX;
    private float panTargetY;
    private float zoom = 1.0F;
    private float prevZoom = 1.0F;
    private int zoomTarget;

    private boolean isNavigating;
    private float navTimer = 1.0F;
    private float prevNavTimer = 1.0F;

    private boolean dragging;
    private double prevMouseX;
    private double prevMouseY;

    private final HeroTreeScreen parent;

    public DatabaseNodeTree(HeroTreeScreen parent) {
        this.parent = parent;
    }

    public void onResized() {
        if (this.hasBounds) {
            this.panTargetY = Mth.clamp(this.panTargetY, -this.parent.height / 3.0F, this.parent.height / 3.0F);
            if (this.panTargetY < -this.parent.height / 2.0F + 54.0F) {
                this.panTargetY = -this.parent.height / 2.0F + 54.0F;
            }
        }
    }

    public void initNodes() {
        this.nodes.forEach(DatabaseNode::reset);
        this.nodes.clear();
        this.lines.clear();

        float minX = 0.0F;
        float minY = 13.856406F;
        float maxX = 0.0F;
        float maxY = 0.0F;
        this.hasBounds = false;

        if (this.focused != null && this.overview == null) {
            Vector2f p = new Vector2f(0.0F, 0.0F);
            this.nodes.add(this.focused);
            this.focused.positions.add(p);
            calculateParentPos(this.focused, p);
            calculateChildPos(this.focused);

            for (DatabaseNode node : this.nodes) {
                for (Vector2f p1 : node.positions) {
                    minX = Math.min(minX, p1.x - 12.0F);
                    minY = Math.min(minY, p1.y - 13.856406F);
                    maxX = Math.max(maxX, p1.x + 12.0F);
                    maxY = Math.max(maxY, p1.y + 13.856406F);
                }
            }
        } else {
            Player player = Minecraft.getInstance().player;
            FabricatorPlayerData data = parent.getData();
            Map<String, DatabaseNode> map = new HashMap<>();
            this.allNodes.clear();

            for (FabricatorNode fn : FabricatorRegistry.INSTANCE.getAllNodes()) {
                DatabaseNode node = new DatabaseNode(fn);
                if (!fn.hideUntilAvailable || data.isUnlocked(fn.id) || data.canUnlock(player, fn)) {
                    this.allNodes.add(node);
                    map.put(fn.id, node);
                }
            }
            this.allNodes.sort(null);

            String search = parent.searchBox != null ? parent.searchBox.getText() : "";
            for (DatabaseNode node : this.allNodes) {
                for (String key : node.entry.requirements) {
                    DatabaseNode req = map.get(key);
                    if (req != null) {
                        req.addChild(node);
                    }
                }
                boolean include = this.overview == null
                        ? node.entry.isLevelable
                        : (this.overview.pred.test(node) && NodeSelector.matches(node.entry, search));
                if (include) {
                    this.nodes.add(node);
                }
            }

            if (this.overview != null) {
                float size = this.nodes.size();
                int num = 1;
                while (num < 15 && Math.min(size / num * 3.0F, size) > num) {
                    num++;
                }
                float maxW = num * 24.0F / 2.0F + 6.0F;
                float y = 0.0F;
                boolean flag = false;
                int i = 0;
                minX = -maxW;
                minY = y - 13.856406F;
                maxX = maxW;

                for (DatabaseNode node : this.nodes) {
                    node.positions.add(new Vector2f((i + (flag ? 1.0F : 0.5F)) * 24.0F - maxW, y));
                    if (++i >= num) {
                        i = 0;
                        y += 20.784609F;
                        flag = !flag;
                    }
                }
                maxY = y + 13.856406F;
            } else {
                float s = 30.0F;
                float dist = Math.max((s * this.nodes.size() / 2.0F) / (float) Math.PI, s);
                int i = 0;
                for (DatabaseNode node : this.nodes) {
                    float a = (float) Math.toRadians(i * 360.0F / Math.max(1, this.nodes.size()) - 90.0F);
                    float x = Mth.cos(a) * dist;
                    float y = Mth.sin(a) * dist;
                    node.positions.add(new Vector2f(x, y));
                    minX = Math.min(minX, x - 12.0F);
                    minY = Math.min(minY, y - 13.856406F);
                    maxX = Math.max(maxX, x + 12.0F);
                    maxY = Math.max(maxY, y + 13.856406F);
                    i++;
                }
            }
        }

        this.minBoundsX = minX;
        this.minBoundsY = minY;
        this.boundsW = Math.max(0.0F, maxX - minX);
        this.boundsH = Math.max(0.0F, maxY - minY);
        this.hasBounds = true;

        this.panTargetX = 0.0F;
        this.panTargetY = Mth.clamp(-this.minBoundsY - this.boundsH / 2.0F,
                -this.parent.height / 3.0F, this.parent.height / 3.0F);
        onResized();
        refreshNodeStatuses(Minecraft.getInstance().player, parent.getData());
    }

    public void refreshNodeStatuses(Player player, FabricatorPlayerData data) {
        int[] prices = FabricatorPlayerData.snapshotPlayerPrices(player);
        for (DatabaseNode n : this.nodes) {
            n.refreshStatus(player, data, prices);
        }
    }

    private void calculateParentPos(DatabaseNode node, Vector2f lastPos,
                                    Map<DatabaseNode, DatabaseNode.WidthEntry> map,
                                    List<DatabaseNode> clipped, int depth) {
        if (node.parents.isEmpty() || depth > 24) return;
        float s = 30.0F;
        float y = 43.0F;
        float totalWidth = 0.0F;
        boolean prune = HeroTreeScreen.branchPruning;
        List<DatabaseNode> parentsToDraw;

        if (!prune) {
            parentsToDraw = node.parents;
            for (DatabaseNode p : node.parents) {
                totalWidth += p.getParentTreeWidth() * s;
            }
        } else {
            Map<DatabaseNode, DatabaseNode.WidthEntry> mapCopy = new HashMap<>(map);
            parentsToDraw = new ArrayList<>();
            for (DatabaseNode p : node.parents) {
                DatabaseNode.WidthEntry entry = mapCopy.remove(p);
                if (entry != null) {
                    parentsToDraw.add(p);
                    p.forEachGrandparent(mapCopy::remove);
                    totalWidth += entry.width() * s;
                }
            }
            if (clipped != null && !clipped.isEmpty()) {
                totalWidth += s;
            }
        }

        float x = -totalWidth / 2.0F;
        for (DatabaseNode p : parentsToDraw) {
            DatabaseNode.WidthEntry entry = prune ? map.remove(p) : null;
            int widthUnits = entry != null ? entry.width() : p.getParentTreeWidth();
            float w = widthUnits * s / 2.0F;
            x += w;
            Vector2f pos = new Vector2f(lastPos.x + x, lastPos.y + y);
            this.lines.add(new DatabaseNodeLine(p, node, lastPos, pos));
            this.nodes.add(p);
            p.positions.add(pos);
            calculateParentPos(p, pos, map, entry != null ? entry.clipped() : Collections.emptyList(), depth + 1);
            x += w;
        }

        if (clipped != null && !clipped.isEmpty()) {
            DatabaseNodeBranch branch = new DatabaseNodeBranch(clipped);
            Vector2f pos = new Vector2f(lastPos.x + x + s / 2.0F, lastPos.y + y);
            this.lines.add(new DatabaseNodeLine(branch, node, lastPos, pos));
            this.nodes.add(branch);
            branch.positions.add(pos);
        }
    }

    private void calculateParentPos(DatabaseNode node, Vector2f lastPos) {
        Map<DatabaseNode, DatabaseNode.WidthEntry> map = null;
        List<DatabaseNode> clipped = null;
        if (HeroTreeScreen.branchPruning) {
            map = new HashMap<>();
            clipped = new ArrayList<>();
            node.getParentTreeWidth(map, clipped);
        }
        calculateParentPos(node, lastPos, map, clipped, 0);
    }

    private void calculateChildPos(DatabaseNode node) {
        if (node.children.isEmpty()) return;
        if (node.children.size() > (node.parents.isEmpty() ? 16 : 8)) {
            float maxW = Mth.floor(Mth.sqrt(node.children.size())) * 24.0F / 2.0F;
            float left = -maxW - 6.0F;
            float x = left;
            float y = -43.0F;
            boolean flag = false;
            Vector2f origin = new Vector2f(0.0F, 0.0F);
            for (DatabaseNode child : node.children) {
                Vector2f p = new Vector2f(x + (flag ? 12.0F : 0.0F), y);
                child.positions.add(p);
                this.lines.add(new DatabaseNodeLine(node, child, p, origin));
                this.nodes.add(child);
                x += 24.0F;
                if (x > maxW) {
                    x = left;
                    y -= 20.784609F;
                    flag = !flag;
                }
            }
        } else {
            float s = 30.0F;
            float maxAngle = (node.parents.isEmpty() && node.children.size() > 4)
                    ? 360.0F
                    : 112.5F * Math.min(node.children.size(), 4) / 3.0F;
            float angleOffset = 90.0F + maxAngle / 2.0F;
            float dist = Math.max((s * node.children.size()) / (float) Math.PI * 180.0F / maxAngle, s);
            Vector2f origin = new Vector2f(0.0F, 0.0F);
            for (int i = 0; i < node.children.size(); i++) {
                DatabaseNode child = node.children.get(i);
                float a = (float) Math.toRadians((i + 0.5F) * maxAngle / node.children.size() - angleOffset);
                Vector2f p = new Vector2f(Mth.cos(a) * dist, Mth.sin(a) * dist);
                child.positions.add(p);
                this.lines.add(new DatabaseNodeLine(node, child, p, origin));
                this.nodes.add(child);
            }
        }
    }

    public void update() {
        this.prevNavTimer = this.navTimer;
        this.prevPanX = this.panX;
        this.prevPanY = this.panY;
        this.prevZoom = this.zoom;

        float step = 1.0F / 6.0F;
        if (this.isNavigating) {
            if (this.navTimer >= 1.0F) {
                this.isNavigating = false;
                initNodes();
            }
            if (this.navTimer < 1.0F) {
                this.navTimer = Math.min(1.0F, this.navTimer + step);
            }
        } else if (this.navTimer > 0.0F) {
            this.navTimer = Math.max(0.0F, this.navTimer - step);
        }

        this.zoom += (1.0F + this.zoomTarget * 0.25F - this.zoom) / 4.0F;
        this.panX += (this.panTargetX - this.panX) / 3.0F;
        this.panY += (this.panTargetY - this.panY) / 3.0F;
        this.nodes.forEach(DatabaseNode::update);
    }

    public void resetNavigation(OverviewType type) {
        if (!this.isNavigating && (this.overview != type || (type == null && this.focused != null))) {
            focus(null, true);
            this.overview = type;
            this.parent.sidebar.select(null);
        }
    }

    public void resetNavigation(int id) {
        resetNavigation(id <= 0 ? null : OverviewType.values()[id - 1]);
    }

    public boolean navigateTo(DatabaseNode node) {
        if (!this.isNavigating && node != this.focused) {
            focus(node, true);
            this.overview = null;
            return true;
        }
        return false;
    }

    public boolean canGoBack() {
        return !this.navHistory.isEmpty();
    }

    public void navigateBack() {
        if (!this.navHistory.isEmpty()) {
            NavEntry entry = this.navHistory.pollLast();
            if (entry != null) {
                focus(entry.node(), false);
                this.overview = entry.overview();
                if (this.overview != null) {
                    this.parent.sidebar.select(null);
                }
            }
        }
    }

    public void focus(DatabaseNode node, boolean save) {
        if (save) {
            this.navHistory.add(new NavEntry(this.focused, this.overview));
        }
        this.focused = node;
        this.isNavigating = true;
        this.zoomTarget = 0;
    }

    public DatabaseNode getNode(String name) {
        if (name == null) return null;
        for (DatabaseNode n : this.allNodes) {
            if (name.equals(n.entry.id)) {
                return n;
            }
        }
        return null;
    }

    public float getTimer(float partialTick) {
        return Mth.lerp(partialTick, this.prevNavTimer, this.navTimer);
    }

    public float getZoomScale(float partialTick) {
        return Mth.lerp(partialTick, this.prevZoom, this.zoom);
    }

    public float getX(float partialTick) {
        return this.parent.width / 2.0F + Mth.lerp(partialTick, this.prevPanX, this.panX);
    }

    public float getY(float partialTick) {
        return this.parent.height / 2.0F + Mth.lerp(partialTick, this.prevPanY, this.panY);
    }

    public DatabaseNode hovered() {
        return this.hovered;
    }

    public DatabaseNode focused() {
        return this.focused;
    }

    public OverviewType getOverview() {
        return this.overview;
    }

    public void mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 2) {
            this.zoomTarget = 0;
            limitEdgePanning(1.0F);
        } else if (button == 0) {
            if (this.hovered != null && this.hovered.canInteractWith()) {
                if (navigateTo(this.hovered)) {
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    return;
                }
                if (this.hovered == this.focused && this.parent.sidebar.select(this.hovered)) {
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    return;
                }
            }
            this.dragging = true;
            this.prevMouseX = mouseX;
            this.prevMouseY = mouseY;
        }
    }

    public void mouseDragged(double mouseX, double mouseY, int button) {
        if (this.dragging && button == 0) {
            float scale = 1.0F + this.zoomTarget * 0.25F;
            this.panTargetX += (float) (mouseX - this.prevMouseX);
            this.panTargetY += (float) (mouseY - this.prevMouseY);
            this.prevMouseX = mouseX;
            this.prevMouseY = mouseY;
            limitEdgePanning(scale);
        }
    }

    public void mouseReleased(int button) {
        if (button == 0) {
            this.dragging = false;
        }
    }

    public void mouseScrolled(double scrollY) {
        int dir = scrollY > 0 ? 1 : (scrollY < 0 ? -1 : 0);
        if (dir != 0) {
            this.zoomTarget = Mth.clamp(this.zoomTarget + dir, -2, 2);
            limitEdgePanning(1.0F + this.zoomTarget * 0.25F);
        }
    }

    private void limitEdgePanning(float scale) {
        if (this.hasBounds) {
            float halfW = this.parent.width / 2.0F;
            float halfH = this.parent.height / 2.0F;
            this.panTargetX = Mth.clamp(this.panTargetX,
                    -(this.minBoundsX + this.boundsW) * scale - halfW,
                    halfW - this.minBoundsX * scale);
            this.panTargetY = Mth.clamp(this.panTargetY,
                    -(this.minBoundsY + this.boundsH) * scale - halfH,
                    halfH - this.minBoundsY * scale);
        }
    }

    public void drawTree(GuiGraphics gui, int mouseX, int mouseY, float partialTick,
                         Player player, FabricatorPlayerData data, Font font) {
        float ticks = (player != null ? player.tickCount : 0) + partialTick;
        float nav = 1.0F - FabricatorColors.curve(getTimer(partialTick));
        float x = getX(partialTick);
        float y = getY(partialTick);
        float scale = getZoomScale(partialTick);

        // Compute hovered node (unless hovering sidebar / unlock tooltip)
        this.hovered = null;
        if (!this.parent.sidebar.isUnlockHovered() && mouseX != Integer.MIN_VALUE) {
            float tx = (mouseX - x) / scale;
            float ty = (mouseY - y) / scale;
            for (DatabaseNode n : this.nodes) {
                if (n.calculateHover(tx, ty)) {
                    this.hovered = n;
                    break;
                }
            }
        }

        // Reset branch highlights before running hover updates
        for (DatabaseNode n : this.nodes) {
            n.highlightedBy = null;
        }
        for (DatabaseNode n : this.nodes) {
            n.updateHoverAndHighlight(this);
        }

        gui.flush();
        gui.pose().pushPose();
        gui.pose().translate(x, y, 0.0F);
        gui.pose().scale(scale, scale, 1.0F);

        // Pass 1: connecting directional ribbons & arrowheads
        if (!this.lines.isEmpty() && nav > 0.005F) {
            Matrix4f mat = gui.pose().last().pose();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);

            BufferBuilder lineBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            BufferBuilder triBuf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            for (DatabaseNodeLine line : this.lines) {
                line.appendGeometry(lineBuf, triBuf, mat, 0.0F, nav, ticks, player, data);
            }
            MeshData lineMesh = lineBuf.build();
            if (lineMesh != null) BufferUploader.drawWithShader(lineMesh);
            MeshData triMesh = triBuf.build();
            if (triMesh != null) BufferUploader.drawWithShader(triMesh);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }

        // Pass 2: ALL visible 3-layered hexagons + expanding particle rings in 1 single draw call
        if (!this.nodes.isEmpty()) {
            Matrix4f treeMat = gui.pose().last().pose();
            int sw = this.parent.width;
            int sh = this.parent.height;
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);

            BufferBuilder hexBuf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            for (DatabaseNode n : this.nodes) {
                if (n == this.hovered || n == this.focused) continue;
                n.appendHexGeometry(hexBuf, treeMat, this.parent, this, nav, ticks, partialTick, x, y, scale, sw, sh);
            }
            if (this.focused != null && this.focused != this.hovered && this.nodes.contains(this.focused)) {
                this.focused.appendHexGeometry(hexBuf, treeMat, this.parent, this, nav, ticks, partialTick, x, y, scale, sw, sh);
            }
            if (this.hovered != null) {
                this.hovered.appendHexGeometry(hexBuf, treeMat, this.parent, this, nav, ticks, partialTick, x, y, scale, sw, sh);
            }
            MeshData hexMesh = hexBuf.build();
            if (hexMesh != null) {
                BufferUploader.drawWithShader(hexMesh);
            }
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }

        // Pass 3: frustum-culled icons (sprite-only tinting, zero dark square overlay!)
        gui.flush();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        int sw = this.parent.width;
        int sh = this.parent.height;
        for (DatabaseNode n : this.nodes) {
            if (n == this.hovered || n == this.focused) continue;
            n.drawIconPass(gui, this.parent, this, nav, partialTick, font, x, y, scale, sw, sh);
        }
        if (this.focused != null && this.focused != this.hovered && this.nodes.contains(this.focused)) {
            this.focused.drawIconPass(gui, this.parent, this, nav, partialTick, font, x, y, scale, sw, sh);
        }
        if (this.hovered != null) {
            this.hovered.drawIconPass(gui, this.parent, this, nav, partialTick, font, x, y, scale, sw, sh);
        }

        // Pass 4: frustum-culled padlocks (batched texture binding with widgets.png)
        for (DatabaseNode n : this.nodes) {
            if (n == this.hovered || n == this.focused) continue;
            n.drawPadlockPass(gui, this.parent, this, nav, partialTick, x, y, scale, sw, sh);
        }
        if (this.focused != null && this.focused != this.hovered && this.nodes.contains(this.focused)) {
            this.focused.drawPadlockPass(gui, this.parent, this, nav, partialTick, x, y, scale, sw, sh);
        }
        if (this.hovered != null) {
            this.hovered.drawPadlockPass(gui, this.parent, this, nav, partialTick, x, y, scale, sw, sh);
        }

        // Pass 5: hovered node label pill (exact 1.7.10 cyan gradient ribbon + typewriter reveal, NO truncation!)
        drawLabel(gui, x, y, nav, scale, partialTick, font);

        gui.pose().popPose();
    }

    private void drawLabel(GuiGraphics gui, float x, float y, float nav, float scale, float partialTick, Font font) {
        if (this.hovered == null || nav < 0.99F) return;
        int i = this.hovered.hoverIndex();
        if (i < 0 || i >= this.hovered.positions.size()) return;
        Vector2f p = this.hovered.positions.get(i);
        float hl = this.hovered.getHoverTimer(partialTick);
        if (hl <= 0.01F) return;

        String rawName = this.hovered.entry.getLocalizedName();
        String fullName = ChatFormatting.stripFormatting(rawName);
        if (fullName == null) fullName = rawName;
        int textWidth = font.width(fullName);
        int chars = Math.round(fullName.length() * hl);
        if (chars <= 0) return;
        String shown = fullName.substring(0, Math.min(fullName.length(), chars));

        float xOffset = 12.0F;
        boolean flipLeft = x + (xOffset * 1.15F + p.x * nav + textWidth + 1.0F) * scale >= this.parent.width;
        xOffset *= 1.0F + 0.15F * hl;
        float maxY = font.lineHeight + 4;
        float x0 = 4.0F + textWidth * hl;
        float minX = flipLeft ? -x0 : 0.0F;
        float maxX = flipLeft ? 0.0F : x0;
        float extraWidth = (maxX - minX) / 3.0F;
        int i0 = flipLeft ? 128 : 0;
        int i1 = flipLeft ? 0 : 128;
        if (flipLeft) {
            xOffset = -xOffset;
        }

        gui.flush();
        gui.pose().pushPose();
        gui.pose().translate(p.x * nav + xOffset, p.y * nav - font.lineHeight * 0.5F - 2.0F, 400.0F);
        Matrix4f mat = gui.pose().last().pose();

        int r = (FabricatorColors.TEXT >> 16) & 0xFF;
        int g = (FabricatorColors.TEXT >> 8) & 0xFF;
        int b = FabricatorColors.TEXT & 0xFF;

        DynamicButton.setupRender();
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        // Outer soft band
        buf.addVertex(mat, maxX, 0.0F, 0.0F).setColor(r, g, b, i0);
        buf.addVertex(mat, minX, 0.0F, 0.0F).setColor(r, g, b, i1 / 2);
        buf.addVertex(mat, minX, maxY, 0.0F).setColor(r, g, b, i1 / 2);
        buf.addVertex(mat, maxX, maxY, 0.0F).setColor(r, g, b, i0);
        // Inner bright ribbon extending by extraWidth
        float exMin = flipLeft ? minX - extraWidth : minX;
        float exMax = flipLeft ? maxX : maxX + extraWidth;
        buf.addVertex(mat, exMax, 1.0F, 0.0F).setColor(r, g, b, i0);
        buf.addVertex(mat, exMin, 1.0F, 0.0F).setColor(r, g, b, i1);
        buf.addVertex(mat, exMin, maxY - 1.0F, 0.0F).setColor(r, g, b, i1);
        buf.addVertex(mat, exMax, maxY - 1.0F, 0.0F).setColor(r, g, b, i0);
        MeshData mesh = buf.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        DynamicButton.finishRender();

        gui.pose().translate(flipLeft ? -2.0F - textWidth * hl : 2.0F, 0.0F, 1.0F);
        gui.drawString(font, shown, 1, 3, FabricatorColors.withAlpha(FabricatorColors.BG1, 255), false);
        gui.drawString(font, shown, 0, 2, 0xFFFFFFFF, false);
        gui.pose().popPose();
    }
}
