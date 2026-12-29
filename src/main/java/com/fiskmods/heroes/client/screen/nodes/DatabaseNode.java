package com.fiskmods.heroes.client.screen.nodes;

import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.fabricator.FabricatorNode;
import com.fiskmods.heroes.common.fabricator.FabricatorPlayerData;
import com.fiskmods.heroes.common.hero.Hero;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * 1:1 port of 1.7.10 {@code com.fiskmods.heroes.client.gui.nodes.Node}, optimized with:
 * - Single-batch hexagon vertex emission (1 draw call for the entire tree)
 * - Viewport frustum culling
 * - Tick-cached unlock/status flags and resolved suit icons/ItemStacks
 * - True sprite-only 50% dimming when locked (no dark square overlay)
 */
public class DatabaseNode implements Comparable<DatabaseNode> {
    public static final Comparator<DatabaseNode> COMPARING_SUIT =
            Comparator.comparing(t -> t.entry.getSuit(), Comparator.nullsFirst(Hero::compareTo));
    public static final Comparator<DatabaseNode> COMPARING_NAME =
            Comparator.comparing(t -> t.entry.getLocalizedName());
    private static final Comparator<DatabaseNode> COMPARATOR = COMPARING_SUIT.thenComparing(COMPARING_NAME);

    public static final float SIZE = 24.0F;
    public static final float HEIGHT = 27.712812F;
    protected static final float[] SCALES = {1.0F, 0.9F, 0.8F};

    private static final float[] HEX_X = {0.0F, 12.0F, 12.0F, 0.0F, -12.0F, -12.0F};
    private static final float[] HEX_Y = {-13.856406F, -6.928203F, 6.928203F, 13.856406F, 6.928203F, -6.928203F};

    public record WidthEntry(int width, List<DatabaseNode> clipped) {}

    public final List<DatabaseNode> parents = new ArrayList<>();
    public final List<DatabaseNode> children = new ArrayList<>();
    public final List<Vector2f> positions = new ArrayList<>();
    public final List<GuiParticle> particles = new ArrayList<>();
    public final FabricatorNode entry;

    protected boolean isHovering;
    protected float hover;
    protected float prevHover;
    protected int hoverIndex = -1;
    public DatabaseNode highlightedBy;

    protected boolean cachedUnlocked;
    protected boolean cachedUnlockable;
    private ResourceLocation cachedSuitIcon;
    private boolean suitIconResolved;
    private ItemStack cachedIconStack = ItemStack.EMPTY;
    private boolean iconStackResolved;

    public DatabaseNode(FabricatorNode node) {
        this.entry = node;
    }

    public void reset() {
        this.positions.clear();
        this.highlightedBy = null;
    }

    public void refreshStatus(Player player, FabricatorPlayerData data, int[] playerPrices) {
        this.cachedUnlocked = data.isUnlocked(this.entry.id);
        this.cachedUnlockable = !this.cachedUnlocked && data.canUnlock(player, this.entry, playerPrices);
    }

    private ResourceLocation getSuitIcon() {
        if (!this.suitIconResolved) {
            this.suitIconResolved = true;
            Hero suit = this.entry.getSuit();
            if (suit != null) {
                int slot = suit.getCorePieceOfSet();
                if (slot >= 0 && slot <= 3) {
                    HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(suit.getDefault());
                    this.cachedSuitIcon = HeroRendererSpec.resolveItemIcon(suit.getDefault(), spec, slot);
                }
            }
        }
        return this.cachedSuitIcon;
    }

    private ItemStack getIconStack() {
        if (!this.iconStackResolved) {
            this.iconStackResolved = true;
            this.cachedIconStack = this.entry.getDisplayIconStack();
            if (this.cachedIconStack == null) {
                this.cachedIconStack = ItemStack.EMPTY;
            }
        }
        return this.cachedIconStack;
    }

    public void addChild(DatabaseNode child) {
        if (!child.parents.contains(this)) {
            child.parents.add(this);
            child.parents.sort(null);
        }
        if (!this.children.contains(child)) {
            this.children.add(child);
            this.children.sort(null);
        }
    }

    public boolean canInteractWith() {
        return true;
    }

    public int getParentTreeWidth() {
        return getParentTreeWidthSafe(new HashSet<>());
    }

    private int getParentTreeWidthSafe(Set<DatabaseNode> visiting) {
        if (this.parents.isEmpty() || !visiting.add(this)) {
            return 1;
        }
        int sum = 0;
        for (DatabaseNode parent : this.parents) {
            sum += parent.getParentTreeWidthSafe(visiting);
        }
        visiting.remove(this);
        return Math.max(1, sum);
    }

    public int getParentTreeWidth(Map<DatabaseNode, WidthEntry> width, List<DatabaseNode> clipped) {
        return getParentTreeWidth(width, clipped, new HashSet<>());
    }

    private int getParentTreeWidth(Map<DatabaseNode, WidthEntry> width, List<DatabaseNode> clipped, Set<DatabaseNode> visiting) {
        if (width.containsKey(this) || visiting.contains(this)) {
            clipped.add(this);
            return 0;
        }
        if (this.parents.isEmpty()) {
            width.put(this, new WidthEntry(1, Collections.emptyList()));
            return 1;
        }
        visiting.add(this);
        List<DatabaseNode> list = new ArrayList<>();
        int sum = 0;
        for (DatabaseNode parent : this.parents) {
            sum += parent.getParentTreeWidth(width, list, visiting);
        }
        visiting.remove(this);
        int total = list.isEmpty() ? Math.max(1, sum) : Math.max(1, sum) + 1;
        width.put(this, new WidthEntry(total, list));
        return total;
    }

    public void forEachGrandparent(Consumer<DatabaseNode> consumer) {
        forEachGrandparent(consumer, new HashSet<>());
    }

    private void forEachGrandparent(Consumer<DatabaseNode> consumer, Set<DatabaseNode> visited) {
        for (DatabaseNode parent : this.parents) {
            if (visited.add(parent)) {
                consumer.accept(parent);
                parent.forEachGrandparent(consumer, visited);
            }
        }
    }

    public void update() {
        this.prevHover = this.hover;
        this.hover += ((this.isHovering ? 1.0F : 0.0F) - this.hover) / 2.5F;
        this.particles.removeIf(GuiParticle::update);
    }

    protected int getHoverColor(int normal, int hovered, float partialTick) {
        return FabricatorColors.blend(normal, hovered, Mth.lerp(partialTick, this.prevHover, this.hover));
    }

    public int hoverIndex() {
        return this.hoverIndex;
    }

    public boolean calculateHover(float mouseX, float mouseY) {
        this.hoverIndex = -1;
        for (int i = 0; i < this.positions.size(); i++) {
            Vector2f p = this.positions.get(i);
            if (mouseX >= p.x - 12.0F && mouseX < p.x + 12.0F
                    && mouseY >= p.y - 13.856406F && mouseY < p.y + 13.856406F) {
                this.hoverIndex = i;
                return true;
            }
        }
        return false;
    }

    public float getHoverTimer(float partialTick) {
        return Mth.lerp(partialTick, this.prevHover, this.hover);
    }

    public int[] getNodeColors(int status, float ticks, float partialTick) {
        int[] colors = new int[3];
        if (status == 2) {
            colors[1] = FabricatorColors.NODE_UNL1;
            colors[2] = getHoverColor(FabricatorColors.NODE_UNL2, FabricatorColors.NODE_UNL2H, partialTick);
        } else if (status == 1) {
            float t = Mth.sin(ticks / 20.0F * (float) Math.PI) * 0.5F + 0.5F;
            colors[1] = FabricatorColors.blend(FabricatorColors.NODE_RDY1_0, FabricatorColors.NODE_RDY1_1, t);
            colors[2] = getHoverColor(FabricatorColors.NODE_RDY2, FabricatorColors.NODE_RDY2H, partialTick);
        } else {
            colors[1] = FabricatorColors.NODE_LKD1;
            colors[2] = getHoverColor(FabricatorColors.NODE_LKD2, FabricatorColors.NODE_LKD2H, partialTick);
        }
        return colors;
    }

    public void updateHoverAndHighlight(DatabaseNodeTree tree) {
        this.isHovering = (this == tree.hovered());
    }

    protected static boolean isVisible(float px, float py, float nav, float treeX, float treeY,
                                       float treeScale, int screenW, int screenH) {
        float sx = treeX + px * nav * treeScale;
        float sy = treeY + py * nav * treeScale;
        float margin = 32.0F * treeScale;
        return sx >= -margin && sx <= screenW + margin && sy >= -margin && sy <= screenH + margin;
    }

    public void appendHexGeometry(BufferBuilder hexBuf, Matrix4f treeMat,
                                  HeroTreeScreen parent, DatabaseNodeTree tree,
                                  float nav, float ticks, float partialTick,
                                  float treeX, float treeY, float treeScale,
                                  int screenW, int screenH) {
        boolean unlockable = this.cachedUnlockable;
        boolean unlocked = this.cachedUnlocked;
        int status = unlockable ? 1 : (unlocked ? 2 : 0);
        int[] colors = getNodeColors(status, ticks, partialTick);
        this.isHovering = (this == tree.hovered());

        colors[0] = (this == parent.sidebar.selected())
                ? FabricatorColors.blend(0xFFFFFF, 0x919191, Mth.sin(ticks / 10.0F * (float) Math.PI) * 0.5F + 0.5F)
                : 0;

        float hv = getHoverTimer(partialTick);
        if (this.highlightedBy != null) {
            float f = this.highlightedBy.getHoverTimer(partialTick);
            colors[1] = FabricatorColors.blend(colors[1], FabricatorColors.NODE_HL1, f);
            colors[2] = FabricatorColors.blend(colors[2], FabricatorColors.NODE_HL2, f);
            hv = Math.max(hv, f);
        }

        float baseScale = 1.0F + 0.15F * hv;
        for (Vector2f p : this.positions) {
            if (!isVisible(p.x, p.y, nav, treeX, treeY, treeScale, screenW, screenH)) continue;

            float f1 = 0.0F;
            float f2 = 0.0F;
            int[] af = null;
            float s = baseScale;
            if (unlockable && this == parent.sidebar.selected()) {
                float ut = parent.getUnlockTimer(partialTick);
                if (ut > 0.0F) {
                    af = getNodeColors(2, ticks, partialTick);
                    s -= Mth.sin((float) Math.PI * ut) * 0.1F;
                    f2 = FabricatorColors.curve(Math.max(ut - 0.333F, 0.0F) * 1.5F);
                    f1 = FabricatorColors.curve(Math.min(ut * 2.0F, 1.0F));
                }
            }

            float ox = p.x * nav;
            float oy = p.y * nav;
            float z = (this == tree.focused() ? 10.0F : 0.0F) + (s > 1.0F ? (this.isHovering ? 20.0F : 10.0F) : 0.0F) * nav;

            for (int i = 0; i < colors.length; i++) {
                float layerScale = SCALES[i] * s;
                int passes = (i != 0 && af != null) ? 2 : 1;
                for (int j = 0; j < passes; j++) {
                    int c1 = (j == 0 ? colors : af)[i];
                    int a1 = 255;
                    float sc = layerScale;
                    if (j > 0) {
                        a1 = Math.round(255.0F * f2);
                        sc *= f1;
                    }
                    if (sc <= 0.001F || a1 <= 0) continue;
                    int c2 = FabricatorColors.blend(c1, 0, 0.33F);
                    appendHexagon(hexBuf, treeMat, ox, oy, z, sc, c1, c2, a1, 255);
                }
            }

            for (GuiParticle gp : this.particles) {
                float f = gp.getTimer(partialTick);
                int a1 = Math.round(127.0F * Mth.sin((float) Math.PI * f));
                if (a1 > 0) {
                    appendHexagon(hexBuf, treeMat, ox, oy, z, f * 1.5F * s,
                            FabricatorColors.NODE_UNL1, FabricatorColors.NODE_UNL1, a1, 0);
                }
            }
        }
    }

    public void drawIconPass(GuiGraphics gui, HeroTreeScreen parent, DatabaseNodeTree tree,
                             float nav, float partialTick, Font font,
                             float treeX, float treeY, float treeScale, int screenW, int screenH) {
        boolean shown = this.cachedUnlockable || this.cachedUnlocked;
        float hv = getHoverTimer(partialTick);
        if (this.highlightedBy != null) {
            hv = Math.max(hv, this.highlightedBy.getHoverTimer(partialTick));
        }
        float baseScale = 1.0F + 0.15F * hv;

        for (Vector2f p : this.positions) {
            if (!isVisible(p.x, p.y, nav, treeX, treeY, treeScale, screenW, screenH)) continue;

            float s = baseScale;
            if (this.cachedUnlockable && this == parent.sidebar.selected()) {
                float ut = parent.getUnlockTimer(partialTick);
                if (ut > 0.0F) {
                    s -= Mth.sin((float) Math.PI * ut) * 0.1F;
                }
            }

            float z = (this == tree.focused() ? 10.0F : 0.0F) + (s > 1.0F ? (this.isHovering ? 20.0F : 10.0F) : 0.0F) * nav + 30.0F * nav;
            gui.pose().pushPose();
            gui.pose().translate(p.x * nav, p.y * nav, z);
            if (s != 1.0F) {
                gui.pose().scale(s, s, 1.0F);
            }
            drawIconOnly(gui, shown, font);
            gui.pose().popPose();
        }
    }

    public void drawPadlockPass(GuiGraphics gui, HeroTreeScreen parent, DatabaseNodeTree tree,
                                float nav, float partialTick,
                                float treeX, float treeY, float treeScale, int screenW, int screenH) {
        if (this.cachedUnlocked) return;
        float hv = getHoverTimer(partialTick);
        if (this.highlightedBy != null) {
            hv = Math.max(hv, this.highlightedBy.getHoverTimer(partialTick));
        }
        float baseScale = 1.0F + 0.15F * hv;

        for (Vector2f p : this.positions) {
            if (!isVisible(p.x, p.y, nav, treeX, treeY, treeScale, screenW, screenH)) continue;

            float f1 = 0.0F;
            float s = baseScale;
            if (this.cachedUnlockable && this == parent.sidebar.selected()) {
                float ut = parent.getUnlockTimer(partialTick);
                if (ut > 0.0F) {
                    s -= Mth.sin((float) Math.PI * ut) * 0.1F;
                    f1 = FabricatorColors.curve(Math.min(ut * 2.0F, 1.0F));
                }
            }

            float z = (this == tree.focused() ? 10.0F : 0.0F) + (s > 1.0F ? (this.isHovering ? 20.0F : 10.0F) : 0.0F) * nav + 30.0F * nav;
            gui.pose().pushPose();
            gui.pose().translate(p.x * nav, p.y * nav, z);
            if (s != 1.0F) {
                gui.pose().scale(s, s, 1.0F);
            }
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            if (f1 > 0.0F) {
                float a = Math.max(0.0F, 1.0F - f1 * f1);
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, a);

                gui.pose().pushPose();
                gui.pose().translate(5.0F + f1 * 8.0F, 4.0F - f1 * 4.0F, 200.0F);
                gui.pose().mulPose(Axis.ZP.rotationDegrees(65.0F * f1));
                gui.blit(FabricatorColors.WIDGETS, 0, 0, 36, 42, 7, 3, 256, 256);
                gui.pose().popPose();

                gui.pose().pushPose();
                gui.pose().translate(5.0F + f1 * 2.0F, 7.0F + f1 * 4.0F, 200.0F);
                gui.pose().mulPose(Axis.ZP.rotationDegrees(-20.0F * f1));
                gui.blit(FabricatorColors.WIDGETS, 0, 0, 36, 45, 7, 4, 256, 256);
                gui.pose().popPose();

                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            } else {
                gui.pose().pushPose();
                gui.pose().translate(0.0F, 0.0F, 200.0F);
                gui.blit(FabricatorColors.WIDGETS, 5, 4, 36, 42, 7, 7, 256, 256);
                gui.pose().popPose();
            }
            gui.pose().popPose();
        }
    }

    protected void drawIconOnly(GuiGraphics gui, boolean shown, Font font) {
        ResourceLocation suitIcon = getSuitIcon();
        if (suitIcon != null) {
            float[] uv = HeroRendererSpec.resolveItemIconUv(suitIcon);
            drawTintedTextureQuad(gui, suitIcon, 0.0F, uv[0], 1.0F, uv[1], shown ? 255 : 128);
            return;
        }
        ItemStack stack = getIconStack();
        if (!stack.isEmpty()) {
            if (!shown) {
                gui.flush();
                RenderSystem.setShaderColor(0.5F, 0.5F, 0.5F, 1.0F);
                gui.renderItem(stack, -8, -8);
                gui.flush();
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            } else {
                gui.renderItem(stack, -8, -8);
            }
            return;
        }
        if (this.entry.icon != null) {
            if (this.entry.icon.texture() != null) {
                drawTintedTextureQuad(gui, this.entry.icon.texture(), 0.0F, 0.0F, 1.0F, 1.0F, shown ? 255 : 128);
            } else if (this.entry.icon.text() != null) {
                int c = shown ? 0xFFFFFFFF : 0xFF808080;
                int tw = font.width(this.entry.icon.text());
                gui.drawString(font, this.entry.icon.text(), -tw / 2, -4, c, true);
            }
        }
    }

    private static void drawTintedTextureQuad(GuiGraphics gui, ResourceLocation tex,
                                              float u0, float v0, float u1, float v1, int tint) {
        gui.flush();
        Matrix4f mat = gui.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        buf.addVertex(mat, -8.0F, 8.0F, 0.0F).setUv(u0, v1).setColor(tint, tint, tint, 255);
        buf.addVertex(mat, 8.0F, 8.0F, 0.0F).setUv(u1, v1).setColor(tint, tint, tint, 255);
        buf.addVertex(mat, 8.0F, -8.0F, 0.0F).setUv(u1, v0).setColor(tint, tint, tint, 255);
        buf.addVertex(mat, -8.0F, -8.0F, 0.0F).setUv(u0, v0).setColor(tint, tint, tint, 255);
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.disableBlend();
    }

    public static void appendHexagon(BufferBuilder buf, Matrix4f mat, float ox, float oy, float z,
                                     float scale, int c1, int c2, int a1, int a2) {
        int r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
        int r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
        for (int i = 0; i < 6; i++) {
            int next = (i + 1) % 6;
            buf.addVertex(mat, ox + HEX_X[i] * scale, oy + HEX_Y[i] * scale, z).setColor(r1, g1, b1, a1);
            buf.addVertex(mat, ox, oy, z).setColor(r2, g2, b2, a2);
            buf.addVertex(mat, ox + HEX_X[next] * scale, oy + HEX_Y[next] * scale, z).setColor(r1, g1, b1, a1);
        }
    }

    @Override
    public int compareTo(DatabaseNode o) {
        return COMPARATOR.compare(this, o);
    }
}
