package com.fiskmods.heroes.client.screen.nodes;

import com.fiskmods.heroes.common.fabricator.FabricatorNode;
import com.fiskmods.heroes.common.fabricator.FabricatorPlayerData;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Vector2f;

import java.util.Collections;
import java.util.List;

/**
 * 1:1 port of 1.7.10 {@code NodeBranch}. Collapsed "..." hexagon representing clipped duplicate
 * prerequisite branches; hovering highlights every matching node in gold.
 */
public class DatabaseNodeBranch extends DatabaseNode {
    private final List<DatabaseNode> clipped;

    public DatabaseNodeBranch(List<DatabaseNode> clipped) {
        super(new FabricatorNode(
                "fiskheroes:__branch__",
                null,
                null,
                null,
                new FabricatorNode.NodeIconData(null, null, "..."),
                false,
                false,
                false,
                Collections.emptySet(),
                Collections.emptyMap(),
                Collections.emptyList()
        ) {
            @Override
            public String getLocalizedName() {
                return net.minecraft.network.chat.Component.translatable("gui.suit_database.branch", clipped.size()).getString();
            }
        });
        this.clipped = clipped;
    }

    @Override
    public boolean canInteractWith() {
        return false;
    }

    @Override
    public void refreshStatus(Player player, FabricatorPlayerData data, int[] playerPrices) {
        boolean unlocked = true;
        boolean unlockable = false;
        for (DatabaseNode node : this.clipped) {
            node.refreshStatus(player, data, playerPrices);
            if (!node.cachedUnlocked) {
                unlocked = false;
                if (!unlockable && node.cachedUnlockable) {
                    unlockable = true;
                }
            }
        }
        this.cachedUnlocked = unlocked;
        this.cachedUnlockable = unlockable;
    }

    @Override
    public void updateHoverAndHighlight(DatabaseNodeTree tree) {
        this.isHovering = (this == tree.hovered());
        if (this.isHovering || this.hover > 0.01F) {
            for (DatabaseNode node : this.clipped) {
                node.highlightedBy = this;
            }
        }
    }

    @Override
    public void appendHexGeometry(BufferBuilder hexBuf, Matrix4f treeMat,
                                  HeroTreeScreen parent, DatabaseNodeTree tree,
                                  float nav, float ticks, float partialTick,
                                  float treeX, float treeY, float treeScale,
                                  int screenW, int screenH) {
        this.isHovering = (this == tree.hovered());
        int[] colors = getNodeColors(this.cachedUnlockable ? 1 : (this.cachedUnlocked ? 2 : 0), ticks, partialTick);
        float s = 1.0F + 0.15F * getHoverTimer(partialTick);

        for (Vector2f p : this.positions) {
            if (!isVisible(p.x, p.y, nav, treeX, treeY, treeScale, screenW, screenH)) continue;
            float ox = p.x * nav;
            float oy = p.y * nav;
            float z = (s > 1.0F ? (this.isHovering ? 20.0F : 10.0F) : 0.0F) * nav;
            for (int i = 0; i < colors.length; i++) {
                int c1 = colors[i];
                int c2 = FabricatorColors.blend(c1, 0, 0.33F);
                appendHexagon(hexBuf, treeMat, ox, oy, z, SCALES[i] * s, c1, c2, 255, 255);
            }
        }
    }

    @Override
    public void drawIconPass(GuiGraphics gui, HeroTreeScreen parent, DatabaseNodeTree tree,
                             float nav, float partialTick, Font font,
                             float treeX, float treeY, float treeScale, int screenW, int screenH) {
        boolean shown = this.cachedUnlockable || this.cachedUnlocked;
        float s = 1.0F + 0.15F * getHoverTimer(partialTick);
        for (Vector2f p : this.positions) {
            if (!isVisible(p.x, p.y, nav, treeX, treeY, treeScale, screenW, screenH)) continue;
            float z = (s > 1.0F ? (this.isHovering ? 20.0F : 10.0F) : 0.0F) * nav + 30.0F * nav;
            gui.pose().pushPose();
            gui.pose().translate(p.x * nav, p.y * nav, z);
            if (s != 1.0F) {
                gui.pose().scale(s, s, 1.0F);
            }
            drawIconOnly(gui, shown, font);
            gui.pose().popPose();
        }
    }

    @Override
    public void drawPadlockPass(GuiGraphics gui, HeroTreeScreen parent, DatabaseNodeTree tree,
                                float nav, float partialTick,
                                float treeX, float treeY, float treeScale, int screenW, int screenH) {
        if (this.cachedUnlocked) return;
        float s = 1.0F + 0.15F * getHoverTimer(partialTick);
        for (Vector2f p : this.positions) {
            if (!isVisible(p.x, p.y, nav, treeX, treeY, treeScale, screenW, screenH)) continue;
            float z = (s > 1.0F ? (this.isHovering ? 20.0F : 10.0F) : 0.0F) * nav + 30.0F * nav;
            gui.pose().pushPose();
            gui.pose().translate(p.x * nav, p.y * nav, z);
            if (s != 1.0F) {
                gui.pose().scale(s, s, 1.0F);
            }
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            gui.pose().translate(0.0F, 0.0F, 200.0F);
            gui.blit(FabricatorColors.WIDGETS, 5, 4, 36, 42, 7, 7, 256, 256);
            gui.pose().popPose();
        }
    }

    @Override
    public int compareTo(DatabaseNode o) {
        if (o instanceof DatabaseNodeBranch) return 0;
        return -1;
    }
}
