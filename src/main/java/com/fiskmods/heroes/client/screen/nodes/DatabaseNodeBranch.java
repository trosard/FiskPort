package com.fiskmods.heroes.client.screen.nodes;

import com.fiskmods.heroes.common.fabricator.FabricatorNode;
import com.fiskmods.heroes.common.fabricator.FabricatorPlayerData;
import com.mojang.blaze3d.systems.RenderSystem;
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
    public void updateHoverAndHighlight(DatabaseNodeTree tree) {
        this.isHovering = (this == tree.hovered());
        if (this.isHovering || this.hover > 0.01F) {
            for (DatabaseNode node : this.clipped) {
                node.highlightedBy = this;
            }
        }
    }

    @Override
    public void drawHexPass(GuiGraphics gui, HeroTreeScreen parent, DatabaseNodeTree tree,
                            float nav, float ticks, float partialTick, Player player, FabricatorPlayerData data) {
        boolean unlocked = true;
        boolean unlockable = false;
        this.isHovering = (this == tree.hovered());
        for (DatabaseNode node : this.clipped) {
            if (!data.isUnlocked(node.entry.id)) {
                unlocked = false;
                if (!unlockable && data.canUnlock(player, node.entry)) {
                    unlockable = true;
                }
            }
        }

        int[] colors = getNodeColors(unlockable ? 1 : (unlocked ? 2 : 0), ticks, partialTick);
        float s = 1.0F + 0.15F * getHoverTimer(partialTick);

        for (Vector2f p : this.positions) {
            float z = (s > 1.0F ? (this.isHovering ? 20.0F : 10.0F) : 0.0F) * nav;
            gui.pose().pushPose();
            gui.pose().translate(p.x * nav, p.y * nav, z);
            if (s != 1.0F) {
                gui.pose().scale(s, s, 1.0F);
            }
            Matrix4f mat = gui.pose().last().pose();
            drawBackground(mat, colors, 0.0F);
            gui.pose().popPose();
        }
    }

    @Override
    public void drawForegroundPass(GuiGraphics gui, HeroTreeScreen parent, DatabaseNodeTree tree,
                                   float nav, float partialTick, Player player, FabricatorPlayerData data, Font font) {
        boolean unlocked = true;
        boolean unlockable = false;
        for (DatabaseNode node : this.clipped) {
            if (!data.isUnlocked(node.entry.id)) {
                unlocked = false;
                if (!unlockable && data.canUnlock(player, node.entry)) {
                    unlockable = true;
                }
            }
        }

        float s = 1.0F + 0.15F * getHoverTimer(partialTick);
        for (Vector2f p : this.positions) {
            float z = (s > 1.0F ? (this.isHovering ? 20.0F : 10.0F) : 0.0F) * nav + 30.0F * nav;
            gui.pose().pushPose();
            gui.pose().translate(p.x * nav, p.y * nav, z);
            if (s != 1.0F) {
                gui.pose().scale(s, s, 1.0F);
            }
            drawForeground(gui, this.entry, unlockable || unlocked, font);
            if (!unlocked) {
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                gui.pose().pushPose();
                gui.pose().translate(0.0F, 0.0F, 200.0F);
                gui.blit(FabricatorColors.WIDGETS, 5, 4, 36, 42, 7, 7, 256, 256);
                gui.pose().popPose();
            }
            gui.pose().popPose();
        }
    }

    @Override
    public int compareTo(DatabaseNode o) {
        if (o instanceof DatabaseNodeBranch) return 0;
        return -1;
    }
}
