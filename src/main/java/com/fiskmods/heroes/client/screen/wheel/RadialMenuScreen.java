package com.fiskmods.heroes.client.screen.wheel;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Blaze3D 1.21.1 port of FiskHeroes 1.7.10 {@code GuiRadialMenu}.
 * Supports full-pie ({@code innerRadius == 0}) and bordered donut ({@code innerRadius > 0})
 * radial selectors opened while holding a keybind, with click and release selection.
 */
public abstract class RadialMenuScreen<T> extends Screen {
    public static final class RadialEntry<T> {
        public final int index;
        public final T value;

        public RadialEntry(int index, T value) {
            this.index = index;
            this.value = value;
        }
    }

    public final List<RadialEntry<T>> slots = new ArrayList<>();
    protected RadialEntry<T> slotSelected;
    protected float innerRadius = 0.0F;
    protected float cellBorder = 0.0F;
    protected float progress = 1.0F;
    protected float alpha = 0.4F;
    protected int openTicks = 0;

    protected RadialMenuScreen(Component title, List<T> items) {
        super(title);
        for (int i = 0; i < items.size(); i++) {
            T item = items.get(i);
            if (item != null) {
                slots.add(new RadialEntry<>(slots.size(), item));
            }
        }
    }

    public abstract KeyMapping getKeyBinding();

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        // Override 1.21.1 default menu blur for crisp radial overlay
    }

    protected boolean shouldCloseOnKeyRelease() {
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        openTicks++;
        if (minecraft == null || minecraft.player == null) {
            onClose();
            return;
        }
        KeyMapping key = getKeyBinding();
        if (key == null) {
            onClose();
            return;
        }
        if (shouldCloseOnKeyRelease() && !isKeyMappingHeld(key)) {
            RadialEntry<T> sel = slotSelected;
            onClose();
            if (sel != null) {
                onSelected(sel.index, sel.value, false);
            }
        }
    }

    protected boolean isKeyMappingHeld(KeyMapping key) {
        if (minecraft == null) return false;
        long win = minecraft.getWindow().getWindow();
        int code = key.getKey().getValue();
        if (code < 0) return false;
        return GLFW.glfwGetKey(win, code) == GLFW.GLFW_PRESS;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && slotSelected != null) {
            onSelected(slotSelected.index, slotSelected.value, true);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        super.render(gui, mouseX, mouseY, partialTick);
        if (slots.isEmpty()) return;

        int cx = this.width / 2;
        int cy = this.height / 2;
        float offset = -90.0F;
        float totalAngle = 0.0F;
        float angleIncr = (360.0F / slots.size()) * progress;
        float angle = (mouseAngle(cx, cy, mouseX, mouseY) + 360.0F - offset) % 360.0F;
        float dx = mouseX - cx;
        float dy = mouseY - cy;
        float distSq = dx * dx + dy * dy;
        float borderScale = (360.0F - slots.size() * cellBorder * 2.0F) / 360.0F;
        float borderHalf = (1.0F - borderScale) * angleIncr * 0.5F;

        List<Runnable> midDraws = new ArrayList<>();
        List<Runnable> postDraws = new ArrayList<>();
        this.slotSelected = null;

        gui.flush();
        Matrix4f mat = gui.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        for (int i = 0; i < slots.size(); i++) {
            RadialEntry<T> entry = slots.get(i);
            boolean selected = distSq >= 300.0F && angle >= totalAngle && angle < totalAngle + angleIncr;
            if (selected) this.slotSelected = entry;

            float outerR = getRadius(i, entry.value, selected, partialTick);
            float innerR = outerR * innerRadius;
            int rgb = getColor(i, entry.value, selected);
            int r = (rgb >> 16) & 0xFF;
            int g = (rgb >> 8) & 0xFF;
            int b = rgb & 0xFF;
            int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));

            if (outerR > 0.5F && a > 0) {
                float start = innerRadius > 0.0F ? cellBorder : 0.0F;
                float end = innerRadius > 0.0F ? Math.max(start + 0.5F, angleIncr - cellBorder) : angleIncr;
                int segs = Math.max(4, Math.round(end - start));

                BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
                for (int s = 0; s < segs; s++) {
                    float a0 = start + (end - start) * s / segs;
                    float a1 = start + (end - start) * (s + 1) / segs;
                    float rad0 = (float) Math.toRadians(offset + totalAngle + a0);
                    float rad1 = (float) Math.toRadians(offset + totalAngle + a1);
                    float ox0 = cx + Mth.cos(rad0) * outerR;
                    float oy0 = cy + Mth.sin(rad0) * outerR;
                    float ox1 = cx + Mth.cos(rad1) * outerR;
                    float oy1 = cy + Mth.sin(rad1) * outerR;

                    if (innerRadius > 0.0F) {
                        float rad0i = (float) Math.toRadians(offset + totalAngle + a0 * borderScale + borderHalf);
                        float rad1i = (float) Math.toRadians(offset + totalAngle + a1 * borderScale + borderHalf);
                        float ix0 = cx + Mth.cos(rad0i) * innerR;
                        float iy0 = cy + Mth.sin(rad0i) * innerR;
                        float ix1 = cx + Mth.cos(rad1i) * innerR;
                        float iy1 = cy + Mth.sin(rad1i) * innerR;
                        buf.addVertex(mat, ix0, iy0, 0).setColor(r, g, b, a);
                        buf.addVertex(mat, ox0, oy0, 0).setColor(r, g, b, a);
                        buf.addVertex(mat, ox1, oy1, 0).setColor(r, g, b, a);
                        buf.addVertex(mat, ix0, iy0, 0).setColor(r, g, b, a);
                        buf.addVertex(mat, ox1, oy1, 0).setColor(r, g, b, a);
                        buf.addVertex(mat, ix1, iy1, 0).setColor(r, g, b, a);
                    } else {
                        buf.addVertex(mat, cx, cy, 0).setColor(r, g, b, a);
                        buf.addVertex(mat, ox0, oy0, 0).setColor(r, g, b, a);
                        buf.addVertex(mat, ox1, oy1, 0).setColor(r, g, b, a);
                    }
                }
                MeshData mesh = buf.build();
                if (mesh != null) {
                    BufferUploader.drawWithShader(mesh);
                }
            }

            float midDeg = offset + totalAngle + angleIncr * 0.5F;
            float midRad = (float) Math.toRadians(midDeg);
            float midX = cx + Mth.cos(midRad) * outerR;
            float midY = cy + Mth.sin(midRad) * outerR;
            final int idx = i;
            final RadialEntry<T> fe = entry;
            final boolean fsel = selected;
            midDraws.add(() -> renderSlice(gui, idx, fe.value, midX, midY, midRad, fsel, mouseX, mouseY, partialTick));
            postDraws.add(() -> postRenderSlice(gui, idx, fe.value, midX, midY, midRad, fsel, mouseX, mouseY, partialTick));

            totalAngle += angleIncr;
        }

        RenderSystem.enableCull();
        RenderSystem.disableBlend();

        for (Runnable r : midDraws) r.run();
        for (Runnable r : postDraws) r.run();
    }

    protected static float mouseAngle(int cx, int cy, int mouseX, int mouseY) {
        double dx = mouseX - cx;
        double dy = mouseY - cy;
        double len = Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-5) return 0.0F;
        double deg = Math.toDegrees(Math.acos(Mth.clamp(dx / len, -1.0, 1.0)));
        return (float) (mouseY < cy ? 360.0 - deg : deg);
    }

    protected void renderSlice(GuiGraphics gui, int index, T value, float xPos, float yPos, float angle,
                               boolean selected, int mouseX, int mouseY, float partialTick) {}

    protected void postRenderSlice(GuiGraphics gui, int index, T value, float xPos, float yPos, float angle,
                                   boolean selected, int mouseX, int mouseY, float partialTick) {}

    protected abstract void onSelected(int index, T value, boolean mouseClicked);

    protected float getRadius(int index, T value, boolean selected, float partialTick) {
        return 60.0F;
    }

    protected int getColor(int index, T value, boolean selected) {
        return 0x202020;
    }
}
