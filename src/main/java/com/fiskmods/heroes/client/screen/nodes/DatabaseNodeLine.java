package com.fiskmods.heroes.client.screen.nodes;

import com.fiskmods.heroes.common.fabricator.FabricatorPlayerData;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Vector2f;

/**
 * 1:1 port of 1.7.10 {@code NodeLine}. Draws directional connecting ribbons and arrowheads
 * between prerequisite parents and child nodes.
 */
public class DatabaseNodeLine {
    public final DatabaseNode parent;
    public final DatabaseNode child;
    public final Vector2f p1;
    public final Vector2f p2;

    public DatabaseNodeLine(DatabaseNode parent, DatabaseNode child, Vector2f p1, Vector2f p2) {
        this.parent = parent;
        this.child = child;
        this.p1 = p1;
        this.p2 = p2;
    }

    private int resolveColor(float ticks, Player player, FabricatorPlayerData data) {
        if (data.isUnlocked(child.entry.id)) {
            return FabricatorColors.LINE_UNL;
        } else if (data.canUnlock(player, child.entry)) {
            float t = Mth.sin((ticks + 7.0F) / 20.0F * (float) Math.PI) * 0.5F + 0.5F;
            return FabricatorColors.blend(FabricatorColors.LINE_RDY_0, FabricatorColors.LINE_RDY_1, t);
        }
        return FabricatorColors.LINE_LKD;
    }

    public void appendLineQuad(BufferBuilder lineBuf, Matrix4f mat, float zLevel,
                               float nav, float ticks, Player player, FabricatorPlayerData data) {
        int color = resolveColor(ticks, player, data);
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;

        float dx = p2.x - p1.x;
        float dy = p2.y - p1.y;
        double a = Math.atan2(dx, dy);
        float sa = (float) Math.sin(a);
        float ca = (float) Math.cos(a);

        float halfW = 0.85F;
        float nx = ca * halfW;
        float ny = -sa * halfW;

        float x1 = p1.x * nav;
        float y1 = p1.y * nav;
        float x2 = p2.x * nav;
        float y2 = p2.y * nav;

        lineBuf.addVertex(mat, x1 + nx, y1 + ny, zLevel).setColor(r, g, b, 255);
        lineBuf.addVertex(mat, x2 + nx, y2 + ny, zLevel).setColor(r, g, b, 255);
        lineBuf.addVertex(mat, x2 - nx, y2 - ny, zLevel).setColor(r, g, b, 255);
        lineBuf.addVertex(mat, x1 - nx, y1 - ny, zLevel).setColor(r, g, b, 255);
    }

    public void appendArrowhead(BufferBuilder triBuf, Matrix4f mat, float zLevel,
                                float nav, float ticks, Player player, FabricatorPlayerData data) {
        int color = resolveColor(ticks, player, data);
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;

        float dx = p2.x - p1.x;
        float dy = p2.y - p1.y;
        double a = Math.atan2(dx, dy);
        float sa = (float) Math.sin(a);
        float ca = (float) Math.cos(a);
        float sa2 = (float) Math.sin(a + Math.PI * 0.5) * 0.5F;
        float ca2 = (float) Math.cos(a + Math.PI * 0.5) * 0.5F;

        // Exact 1.7.10 directional arrowhead triangle
        float arrowLen = 5.0F;
        float p30x = p1.x + sa * DatabaseNode.HEIGHT * 0.5F;
        float p30y = p1.y + ca * DatabaseNode.HEIGHT * 0.5F;
        float p31x = p30x + (sa + sa2) * arrowLen;
        float p31y = p30y + (ca + ca2) * arrowLen;
        float p32x = p30x + (sa - sa2) * arrowLen;
        float p32y = p30y + (ca - ca2) * arrowLen;

        triBuf.addVertex(mat, p32x * nav, p32y * nav, zLevel).setColor(r, g, b, 255);
        triBuf.addVertex(mat, p31x * nav, p31y * nav, zLevel).setColor(r, g, b, 255);
        triBuf.addVertex(mat, p30x * nav, p30y * nav, zLevel).setColor(r, g, b, 255);
    }
}
