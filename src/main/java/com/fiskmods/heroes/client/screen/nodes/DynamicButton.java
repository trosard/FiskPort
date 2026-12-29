package com.fiskmods.heroes.client.screen.nodes;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * 1:1 port of 1.7.10 {@code DynamicButton} for the Suit Database sidebar drawer and glow bars.
 */
public class DynamicButton {
    public float x;
    public float y;
    public float width;
    public float height;
    public boolean isHovering;
    public float hover;
    public float prevHover;

    public void update() {
        this.prevHover = this.hover;
        this.hover += ((this.isHovering ? 1.0F : 0.0F) - this.hover) / 4.0F;
    }

    public float getHoverTimer(float partialTick) {
        return Mth.lerp(partialTick, this.prevHover, this.hover);
    }

    public void checkHoverState(double mouseX, double mouseY) {
        this.isHovering = mouseX >= this.x && mouseX < this.x + this.width
                && mouseY >= this.y && mouseY < this.y + this.height;
    }

    public static void renderButton(Matrix4f mat, float x, float y, float w, float h, float z,
                                    int side, int color1, int color2, int alpha1, int alpha2, float timer) {
        float maxX = x + w;
        float maxY = y + h;
        float midX = (x + maxX) * 0.5F;
        int r1 = (color1 >> 16) & 0xFF, g1 = (color1 >> 8) & 0xFF, b1 = color1 & 0xFF;
        int r2 = (color2 >> 16) & 0xFF, g2 = (color2 >> 8) & 0xFF, b2 = color2 & 0xFF;
        int a1 = Math.round(Mth.clamp(alpha1 * timer, 0.0F, 255.0F));
        int a2 = Math.round(Mth.clamp(alpha2 * timer, 0.0F, 255.0F));

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        if (side == 0) {
            // Bottom glow fan matching 1.7.10 TRIANGLE_FAN(mid,maxY -> maxX,maxY -> mid,y -> x,maxY)
            buf.addVertex(mat, midX, maxY, z).setColor(r1, g1, b1, a1);
            buf.addVertex(mat, maxX, maxY, z).setColor(r2, g2, b2, a2);
            buf.addVertex(mat, midX, y, z).setColor(r2, g2, b2, 0);

            buf.addVertex(mat, midX, maxY, z).setColor(r1, g1, b1, a1);
            buf.addVertex(mat, midX, y, z).setColor(r2, g2, b2, 0);
            buf.addVertex(mat, x, maxY, z).setColor(r2, g2, b2, a2);
        } else {
            // Top glow fan matching 1.7.10 TRIANGLE_FAN(mid,maxY -> maxX,y -> mid,y -> x,y)
            buf.addVertex(mat, midX, maxY, z).setColor(r1, g1, b1, 0);
            buf.addVertex(mat, maxX, y, z).setColor(r2, g2, b2, a2);
            buf.addVertex(mat, midX, y, z).setColor(r1, g1, b1, a1);

            buf.addVertex(mat, midX, maxY, z).setColor(r1, g1, b1, 0);
            buf.addVertex(mat, midX, y, z).setColor(r1, g1, b1, a1);
            buf.addVertex(mat, x, y, z).setColor(r2, g2, b2, a2);
        }
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    public static void renderButton(Matrix4f mat, float x, float y, float w, float h, float z,
                                    int side, int color, float timer) {
        renderButton(mat, x, y, w, h, z, side, color, color, 128, 0, timer);
    }

    public static void renderArrow(Matrix4f mat, float size, float z,
                                   int color1, int color2, int alpha1, int alpha2) {
        int r1 = (color1 >> 16) & 0xFF, g1 = (color1 >> 8) & 0xFF, b1 = color1 & 0xFF;
        int r2 = (color2 >> 16) & 0xFF, g2 = (color2 >> 8) & 0xFF, b2 = color2 & 0xFF;
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        buf.addVertex(mat, 0.0F, -size, z).setColor(r1, g1, b1, alpha1);
        buf.addVertex(mat, -size, size * 0.5F, z).setColor(r2, g2, b2, alpha2);
        buf.addVertex(mat, size, size * 0.5F, z).setColor(r2, g2, b2, alpha2);
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    public static void renderArrow(Matrix4f mat, int color, float z) {
        renderArrow(mat, 5.0F, z, color, color, 0, 128);
    }

    public static void setupRender() {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
    }

    public static void finishRender() {
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }
}
