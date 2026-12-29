package com.fiskmods.heroes.client.screen.nodes;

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
 * 1:1 port of 1.7.10 {@code com.fiskmods.heroes.client.gui.nodes.Node}.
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

    public DatabaseNode(FabricatorNode node) {
        this.entry = node;
    }

    public void reset() {
        this.positions.clear();
        this.highlightedBy = null;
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

    public void drawHexPass(GuiGraphics gui, HeroTreeScreen parent, DatabaseNodeTree tree,
                            float nav, float ticks, float partialTick, Player player, FabricatorPlayerData data) {
        boolean unlocked = data.isUnlocked(this.entry.id);
        boolean unlockable = data.canUnlock(player, this.entry);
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

            float z = (this == tree.focused() ? 10.0F : 0.0F) + (s > 1.0F ? (this.isHovering ? 20.0F : 10.0F) : 0.0F) * nav;
            gui.pose().pushPose();
            gui.pose().translate(p.x * nav, p.y * nav, z);
            if (s != 1.0F) {
                gui.pose().scale(s, s, 1.0F);
            }
            Matrix4f mat = gui.pose().last().pose();
            drawBackground(mat, colors, af, f1, f2, 0.0F);

            for (GuiParticle gp : this.particles) {
                float f = gp.getTimer(partialTick);
                int a1 = Math.round(127.0F * Mth.sin((float) Math.PI * f));
                if (a1 > 0) {
                    drawHexagon(mat, f * 1.5F, 0.0F, FabricatorColors.NODE_UNL1, FabricatorColors.NODE_UNL1, a1, 0);
                }
            }
            gui.pose().popPose();
        }
    }

    public void drawForegroundPass(GuiGraphics gui, HeroTreeScreen parent, DatabaseNodeTree tree,
                                   float nav, float partialTick, Player player, FabricatorPlayerData data, Font font) {
        boolean unlocked = data.isUnlocked(this.entry.id);
        boolean unlockable = data.canUnlock(player, this.entry);
        float hv = getHoverTimer(partialTick);
        if (this.highlightedBy != null) {
            hv = Math.max(hv, this.highlightedBy.getHoverTimer(partialTick));
        }
        float baseScale = 1.0F + 0.15F * hv;

        for (Vector2f p : this.positions) {
            float f1 = 0.0F;
            float s = baseScale;
            if (unlockable && this == parent.sidebar.selected()) {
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
            drawForeground(gui, this.entry, unlockable || unlocked, font);
            if (!unlocked) {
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
            }
            gui.pose().popPose();
        }
    }

    public static void drawForeground(GuiGraphics gui, FabricatorNode entry, boolean shown, Font font) {
        ItemStack stack = entry.getDisplayIconStack();
        if (!stack.isEmpty()) {
            gui.renderItem(stack, -8, -8);
            if (!shown) {
                // Subtle darkening overlay matching 1.7.10 locked 0.5F icon tint
                gui.pose().pushPose();
                gui.pose().translate(0.0F, 0.0F, 160.0F);
                gui.fill(-8, -8, 8, 8, 0x55000000);
                gui.pose().popPose();
            }
            return;
        }
        if (entry.icon != null) {
            if (entry.icon.texture() != null) {
                float f = shown ? 1.0F : 0.5F;
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(f, f, f, 1.0F);
                gui.blit(entry.icon.texture(), -8, -8, 0, 0, 16, 16, 16, 16);
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            } else if (entry.icon.text() != null) {
                int c = shown ? 0xFFFFFFFF : 0xFF808080;
                int tw = font.width(entry.icon.text());
                gui.drawString(font, entry.icon.text(), -tw / 2, -4, c, true);
            }
        }
    }

    public static void drawBackground(Matrix4f mat, int[] colors, float zLevel) {
        drawBackground(mat, colors, null, 0.0F, 0.0F, zLevel);
    }

    public static void drawBackground(Matrix4f mat, int[] colors, int[] af, float f1, float f2, float zLevel) {
        for (int i = 0; i < colors.length; i++) {
            float baseScale = SCALES[i];
            int passes = (i != 0 && af != null) ? 2 : 1;
            for (int j = 0; j < passes; j++) {
                int c1 = (j == 0 ? colors : af)[i];
                int a1 = 255;
                float scale = baseScale;
                if (j > 0) {
                    a1 = Math.round(255.0F * f2);
                    scale *= f1;
                }
                if (scale <= 0.001F || a1 <= 0) continue;
                int c2 = FabricatorColors.blend(c1, 0, 0.33F);
                drawHexagon(mat, scale, zLevel, c1, c2, a1, 255);
            }
        }
    }

    public static void drawHexagon(Matrix4f mat, float scale, float z, int c1, int c2, int a1, int a2) {
        int r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
        int r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < 6; i++) {
            int next = (i + 1) % 6;
            buf.addVertex(mat, HEX_X[i] * scale, HEX_Y[i] * scale, z).setColor(r1, g1, b1, a1);
            buf.addVertex(mat, 0.0F, 0.0F, z).setColor(r2, g2, b2, a2);
            buf.addVertex(mat, HEX_X[next] * scale, HEX_Y[next] * scale, z).setColor(r1, g1, b1, a1);
        }
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    @Override
    public int compareTo(DatabaseNode o) {
        return COMPARATOR.compare(this, o);
    }
}
