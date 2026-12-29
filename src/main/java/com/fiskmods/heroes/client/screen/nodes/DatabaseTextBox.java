package com.fiskmods.heroes.client.screen.nodes;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;
import net.minecraft.util.StringUtil;
import org.lwjgl.glfw.GLFW;

import java.util.function.Consumer;

/**
 * 1:1 port of 1.7.10 {@code TextBox} for the Suit Database search bar with smooth scrolling,
 * cursor animation, magnifying glass icon, and right-click clear.
 */
public class DatabaseTextBox {
    private final Font font;
    public int xPosition;
    public int yPosition;
    public int width;
    public int height;
    private String text = "";
    private int maxStringLength = 64;
    private int lastTyped = 10;
    private boolean isHovered;
    private boolean isFocused;
    private boolean isEnabled = true;
    private boolean visible = true;
    private float lineScroll;
    private float prevLineScroll;
    private float cursorPos;
    private float prevCursorPos;
    private float hover;
    private float prevHover;
    private int enabledColor = 0xE0E0E0;
    private int disabledColor = 0x707070;
    private Consumer<String> changeListener;

    public DatabaseTextBox(Font font, int x, int y, int width, int height) {
        this.font = font;
        this.xPosition = x;
        this.yPosition = y;
        this.width = width;
        this.height = height;
    }

    public void setChangeListener(Consumer<String> listener) {
        this.changeListener = listener;
    }

    public void update() {
        this.prevLineScroll = this.lineScroll;
        this.prevCursorPos = this.cursorPos;
        this.prevHover = this.hover;
        int w = this.font.width(this.text);
        this.lineScroll += (Math.max(w - this.width + 26, 0) - this.lineScroll) / 2.0F;
        this.cursorPos += (w - this.cursorPos) / 1.5F;
        this.hover += ((this.isEnabled ? (this.isHovered ? 1.0F : 0.0F) : -1.0F) - this.hover) / 3.0F;
        this.lastTyped++;
    }

    public void setText(String s) {
        String safe = s == null ? "" : s;
        if (safe.length() > this.maxStringLength) {
            this.text = safe.substring(0, this.maxStringLength);
        } else {
            this.text = safe;
        }
        this.lastTyped = 0;
        if (this.changeListener != null) {
            this.changeListener.accept(this.text);
        }
    }

    public String getText() {
        return this.text;
    }

    public void addText(String s) {
        if (s == null || s.isEmpty()) return;
        this.setText(this.text + StringUtil.filterText(s));
    }

    public void deleteFromCursor(int length) {
        if (!this.text.isEmpty()) {
            this.setText(this.text.substring(0, Math.max(this.text.length() - length, 0)));
        }
    }

    public void deleteWords(int amount) {
        if (!this.text.isEmpty()) {
            int l = this.text.length();
            int start = 0;
            while (--l >= 0) {
                char c = this.text.charAt(l);
                if (c == ' ') {
                    if (start == 1) start = 2;
                } else if (start == 0) {
                    start = 1;
                } else if (start == 2) {
                    l++;
                    break;
                }
            }
            if (l < this.text.length()) {
                this.deleteFromCursor(this.text.length() - l);
            }
        }
    }

    public boolean charTyped(char codePoint) {
        if (!this.isFocused || !this.isEnabled) return false;
        if (StringUtil.isAllowedChatCharacter(codePoint)) {
            this.addText(Character.toString(codePoint));
            return true;
        }
        return false;
    }

    public boolean keyPressed(int keyCode, int modifiers) {
        if (!this.isFocused) return false;
        Minecraft mc = Minecraft.getInstance();
        if (Screen.isSelectAll(keyCode)) {
            return true;
        }
        if (Screen.isCopy(keyCode)) {
            mc.keyboardHandler.setClipboard(this.text);
            return true;
        }
        if (Screen.isPaste(keyCode)) {
            if (this.isEnabled) {
                this.addText(mc.keyboardHandler.getClipboard());
            }
            return true;
        }
        if (Screen.isCut(keyCode)) {
            mc.keyboardHandler.setClipboard(this.text);
            if (this.isEnabled) {
                this.setText("");
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            if (this.isEnabled) {
                if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
                    this.deleteWords(1);
                } else {
                    this.deleteFromCursor(1);
                }
            }
            return true;
        }
        return false;
    }

    public void mouseClicked(double mouseX, double mouseY, int button) {
        boolean inside = mouseX >= this.xPosition && mouseX < this.xPosition + this.width
                && mouseY >= this.yPosition && mouseY < this.yPosition + this.height;
        this.setFocused(inside);
        if (this.isEnabled && inside && button == 1 && !this.text.isEmpty()) {
            this.setText("");
        }
    }

    public void drawTextBox(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        if (!this.visible) return;
        int color = this.isEnabled ? this.enabledColor : this.disabledColor;
        int offset = 18;
        int xs = this.xPosition + offset - 1;
        int ys = this.yPosition;
        int x = xs + 4;
        int y = ys + 1 + (this.height - 10) / 2;
        float scroll = Mth.lerp(partialTick, this.prevLineScroll, this.lineScroll);
        float fHover = Mth.lerp(partialTick, this.prevHover, this.hover);
        int enabledAlpha = 255;

        if (fHover > 0.0F) {
            int a = Math.max(Math.round(fHover * 127.0F), 3);
            gui.fill(xs, ys, xs + this.width - offset, ys + this.height, (a << 24) | 0xD0D0D0);
        }
        if (fHover < 0.0F) {
            enabledAlpha = Math.max(Math.round(255.0F + fHover * 127.0F), 3);
        }

        gui.fill(xs + 1, ys + 1, xs + this.width - offset - 1, ys + this.height - 1, enabledAlpha << 24);
        gui.enableScissor(xs + 2, ys + 1, xs + this.width - offset - 2, ys + this.height - 1);
        gui.pose().pushPose();
        gui.pose().translate(-scroll, 0.0F, 0.0F);
        if (!this.text.isEmpty()) {
            gui.drawString(this.font, this.text, x, y, (enabledAlpha << 24) | (color & 0xFFFFFF), true);
        }
        if (this.isFocused) {
            int a = Mth.clamp(
                    127 + Math.round(255.0F * Mth.sin((this.lastTyped + partialTick) / 10.0F * (float) Math.PI)),
                    3, 255);
            float cx = Mth.lerp(partialTick, this.prevCursorPos, this.cursorPos);
            gui.pose().translate(cx, 0.0F, 0.0F);
            gui.fill(x, y - 1, x + 1, y + this.font.lineHeight, (a << 24) | 0xD0D0D0);
        }
        gui.pose().popPose();
        gui.disableScissor();

        this.isHovered = mouseX >= this.xPosition && mouseY >= this.yPosition
                && mouseX < this.xPosition + this.width && mouseY < this.yPosition + this.height;
        int iconColor = fHover < 0.0F
                ? FabricatorColors.blend(FabricatorColors.BUTTON_NAV, FabricatorColors.BUTTON_NAV_LKD, -fHover)
                : FabricatorColors.blend(FabricatorColors.BUTTON_NAV, FabricatorColors.BUTTON_NAVH, fHover);

        float r = ((iconColor >> 16) & 0xFF) / 255.0F;
        float g = ((iconColor >> 8) & 0xFF) / 255.0F;
        float b = (iconColor & 0xFF) / 255.0F;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(r, g, b, 1.0F);
        gui.blit(FabricatorColors.WIDGETS, this.xPosition, this.yPosition, 84, 102, 14, 14, 256, 256);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    public void setMaxStringLength(int length) {
        this.maxStringLength = length;
        if (this.text.length() > length) {
            this.text = this.text.substring(0, length);
        }
    }

    public void setFocused(boolean flag) {
        this.isFocused = flag && this.isEnabled;
    }

    public boolean isFocused() {
        return this.isFocused;
    }

    public void setEnabled(boolean flag) {
        this.isEnabled = flag;
        if (!flag) {
            this.isFocused = false;
        }
    }

    public boolean isVisible() {
        return this.visible;
    }

    public void setVisible(boolean flag) {
        this.visible = flag;
    }
}
