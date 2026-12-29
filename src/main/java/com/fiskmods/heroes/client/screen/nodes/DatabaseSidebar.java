package com.fiskmods.heroes.client.screen.nodes;

import com.fiskmods.heroes.client.render.SuitPreviewRenderer;
import com.fiskmods.heroes.common.fabricator.FabricatorNode;
import com.fiskmods.heroes.common.fabricator.FabricatorPlayerData;
import com.fiskmods.heroes.common.fabricator.FabricatorPriceType;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.sound.ModSounds;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 1:1 port of 1.7.10 {@code com.fiskmods.heroes.client.gui.nodes.Sidebar}.
 * Features sliding description panel, full untruncated suit name/subtitle/version,
 * criteria checklist, objective/price flying particles, gradient Unlock button,
 * and slide-up rotating 3D suit preview drawer.
 */
public class DatabaseSidebar {
    private record CostIcon(int u, int v, int current, int max) {}

    private DatabaseNode selected;
    private DatabaseNode nextSelected;
    private boolean hasNext;
    private float openTimer;
    private float prevOpenTimer;
    private boolean showPreview;
    private float previewTimer;
    private float prevPreviewTimer;
    private boolean unlockHovered;
    private final DynamicButton previewButton = new DynamicButton();
    private final DynamicButton unlockButton = new DynamicButton();
    private final List<GuiParticle> particles = new ArrayList<>();
    private final HeroTreeScreen parent;

    public DatabaseSidebar(HeroTreeScreen parent) {
        this.parent = parent;
    }

    public void addParticle(int index, int maxTimer) {
        this.particles.add(new GuiParticle(index, maxTimer));
    }

    public void update() {
        this.prevOpenTimer = this.openTimer;
        this.prevPreviewTimer = this.previewTimer;
        float step = 1.0F / 6.0F;

        if (this.hasNext) {
            if (this.openTimer <= 0.0F) {
                this.selected = this.nextSelected;
                this.nextSelected = null;
                this.hasNext = false;
                if (this.showPreview && (this.selected == null || this.selected.entry.getSuit() == null)) {
                    this.showPreview = false;
                }
            }
            if (this.openTimer > 0.0F) {
                this.openTimer = Math.max(0.0F, this.openTimer - step);
            }
        } else if (this.selected != null && this.openTimer < 1.0F) {
            this.openTimer = Math.min(1.0F, this.openTimer + step);
        }

        if (this.showPreview && this.previewTimer < 1.0F) {
            this.previewTimer = Math.min(1.0F, this.previewTimer + step);
        } else if (!this.showPreview && this.previewTimer > 0.0F) {
            this.previewTimer = Math.max(0.0F, this.previewTimer - step);
        }

        this.previewButton.update();
        this.unlockButton.update();
        this.particles.removeIf(p -> {
            if (p.update()) {
                if (this.selected != null) {
                    this.selected.particles.add(new GuiParticle(-1, 10));
                }
                Minecraft.getInstance().getSoundManager().play(
                        SimpleSoundInstance.forUI(ModSounds.BLOCK_SUITAUGMENTOR_INVEST.get(), 1.0F));
                return true;
            }
            return false;
        });
    }

    public boolean select(DatabaseNode node) {
        if (this.hasNext || node == this.selected || (node != null && !node.canInteractWith())) {
            return false;
        }
        this.nextSelected = node;
        this.hasNext = true;
        return true;
    }

    public DatabaseNode selected() {
        return this.hasNext ? this.nextSelected : this.selected;
    }

    public float getTimer(float partialTick) {
        return Mth.lerp(partialTick, this.prevOpenTimer, this.openTimer);
    }

    public boolean isOverSidebar(double mouseX, float partialTick) {
        if (this.selected == null || this.openTimer <= 0.0F) return false;
        int w = Math.min(160, Math.round(this.parent.width / 2.0F));
        float open = FabricatorColors.curve(getTimer(partialTick));
        return mouseX >= this.parent.width - w * open;
    }

    public boolean isUnlockHovered() {
        return (this.unlockButton.isHovering || this.unlockHovered) && this.openTimer > 0.0F;
    }

    public void mouseClicked(double mouseX, double mouseY, int button, Player player, FabricatorPlayerData data) {
        if (button == 0 && this.openTimer > 0.0F && this.selected != null) {
            if (this.previewButton.isHovering && this.selected.entry.getSuit() != null) {
                this.showPreview = !this.showPreview;
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            } else if (this.unlockButton.isHovering && !data.isUnlocked(this.selected.entry.id) && data.canUnlock(player, this.selected.entry)) {
                int sum = 0;
                for (FabricatorNode.CriterionInfo c : this.selected.entry.criteria) {
                    if (data.isCriterionMet(player, this.selected.entry, c)) {
                        sum++;
                    }
                }
                for (FabricatorPriceType type : FabricatorPriceType.values()) {
                    sum += this.selected.entry.getPriceRequirement(type);
                }
                this.parent.triggerUnlock(sum);
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            }
        } else if (button == 1) {
            DatabaseNode hovered = this.parent.tree.hovered();
            if (select(hovered) && hovered != null) {
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            }
        }
    }

    public boolean mouseScrolled(double mouseX, double scrollY, float partialTick) {
        if (this.selected != null && this.selected.entry.getSuit() != null && isOverSidebar(mouseX, partialTick)) {
            this.showPreview = scrollY > 0;
            return true;
        }
        return false;
    }

    public List<Component> getHoverText(Player player, FabricatorPlayerData data) {
        if (!this.unlockHovered || this.selected == null) {
            return Collections.emptyList();
        }
        if (data.isUnlocked(this.selected.entry.id)) {
            return Collections.emptyList();
        }
        List<Component> list = new ArrayList<>();
        int missingObj = 0;
        for (FabricatorNode.CriterionInfo c : this.selected.entry.criteria) {
            if (!data.isCriterionMet(player, this.selected.entry, c)) {
                missingObj++;
            }
        }
        if (missingObj > 0) {
            list.add(Component.translatable("gui.suit_database.missing.objective",
                    Component.literal(String.valueOf(missingObj)).withStyle(ChatFormatting.AQUA))
                    .withStyle(ChatFormatting.GRAY));
        }
        for (FabricatorPriceType type : FabricatorPriceType.values()) {
            int req = this.selected.entry.getPriceRequirement(type);
            int missing = req - type.get(player);
            if (missing > 0) {
                list.add(Component.translatable("gui.suit_database.missing." + type.name().toLowerCase(Locale.ROOT),
                        Component.literal(String.valueOf(missing)).withStyle(ChatFormatting.AQUA))
                        .withStyle(ChatFormatting.GRAY));
            }
        }
        if (!list.isEmpty()) {
            list.add(0, Component.translatable("gui.suit_database.missing"));
        }

        List<DatabaseNode> missingParents = new ArrayList<>();
        for (DatabaseNode p : this.selected.parents) {
            if (!data.isUnlocked(p.entry.id)) {
                missingParents.add(p);
            }
        }
        if (!missingParents.isEmpty()) {
            if (!list.isEmpty()) {
                list.add(Component.empty());
            } else {
                list.add(0, Component.translatable("gui.suit_database.missing"));
            }
            list.add(Component.translatable("gui.suit_database.missing.nodes").withStyle(ChatFormatting.GRAY));
            for (DatabaseNode p : missingParents) {
                list.add(Component.literal(p.entry.getLocalizedName()).withStyle(ChatFormatting.AQUA));
            }
        }
        return list;
    }

    public void drawSidebar(GuiGraphics gui, int mouseX, int mouseY, float partialTick,
                            Player player, FabricatorPlayerData data, Font font) {
        this.unlockHovered = false;
        if (this.selected == null) return;

        float open = FabricatorColors.curve(getTimer(partialTick));
        if (open <= 0.005F) return;

        float preview = FabricatorColors.curve(Mth.lerp(partialTick, this.prevPreviewTimer, this.previewTimer));
        int w = Math.min(160, Math.round(this.parent.width / 2.0F));
        float xOffset = this.parent.width - w * open;

        this.unlockButton.x = xOffset;
        this.unlockButton.y = 0.0F;
        this.unlockButton.width = w - 20;
        this.unlockButton.height = 16.0F;

        this.previewButton.height = 10.0F + 10.0F * FabricatorColors.curve(this.previewButton.getHoverTimer(partialTick));
        this.previewButton.width = w;
        this.previewButton.x = xOffset;
        this.previewButton.y = (this.parent.height - this.previewButton.height) * (1.0F - preview);
        this.previewButton.checkHoverState(mouseX, mouseY);

        int g1 = FabricatorColors.withAlpha(FabricatorColors.BG1, 0x80);
        int g2 = FabricatorColors.withAlpha(FabricatorColors.BG2, 0x00);
        int b1 = FabricatorColors.withAlpha(FabricatorColors.BG1, 0xAA);
        int b2 = FabricatorColors.withAlpha(FabricatorColors.BG2, 0x10);

        gui.pose().pushPose();
        gui.pose().translate(xOffset, 0.0F, 0.0F);

        if (preview < 1.0F) {
            gui.pose().pushPose();
            if (preview > 0.0F) {
                gui.pose().translate(0.0F, -this.parent.height * preview, 0.0F);
            }
            gui.fillGradient(0, 0, w, this.parent.height, g1, g2);
            gui.fillGradient(-2, 0, 0, this.parent.height, b1, b2);
            renderDescription(gui, 10, 15, w, xOffset, mouseX, mouseY, partialTick, player, data, font);
            gui.pose().popPose();
        }

        if (preview > 0.0F) {
            gui.pose().pushPose();
            if (preview < 1.0F) {
                gui.pose().translate(0.0F, this.parent.height * (1.0F - preview), 0.0F);
            }
            gui.fillGradient(0, 0, w, this.parent.height, g2, g1);
            gui.fillGradient(-2, 0, 0, this.parent.height, b2, b1);
            gui.flush();
            Hero suit = this.selected.entry.getSuit();
            if (suit != null) {
                float rot = ((player != null ? player.tickCount : 0) + partialTick) * 2.0F;
                float previewFeetY = this.parent.height * 0.5F + 58.0F + this.parent.height * (1.0F - preview);
                SuitPreviewRenderer.renderHeroInGui(gui, suit.getDefault(), xOffset + w * 0.5F, previewFeetY, 68.0F, rot);
            }
            gui.pose().popPose();
        }

        if (this.selected.entry.getSuit() != null) {
            gui.flush();
            Matrix4f mat = gui.pose().last().pose();
            DynamicButton.setupRender();
            if (preview < 1.0F) {
                DynamicButton.renderButton(mat, 0.0F, this.parent.height - this.previewButton.height,
                        this.previewButton.width, this.previewButton.height, 0.0F, 0, FabricatorColors.BUTTON, 1.0F - preview);
            }
            if (preview > 0.0F) {
                DynamicButton.renderButton(mat, 0.0F, 0.0F,
                        this.previewButton.width, this.previewButton.height, 0.0F, 1, FabricatorColors.BUTTON, preview);
            }
            gui.pose().pushPose();
            gui.pose().translate(w * 0.5F, this.previewButton.y + this.previewButton.height * 0.5F, 0.0F);
            gui.pose().mulPose(Axis.ZP.rotationDegrees(180.0F * preview));
            DynamicButton.renderArrow(gui.pose().last().pose(), FabricatorColors.BUTTON, 5.0F);
            gui.pose().popPose();
            DynamicButton.finishRender();
        }

        gui.pose().popPose();
    }

    private void renderDescription(GuiGraphics gui, int x, int y, int w, float xOffset,
                                   int mouseX, int mouseY, float partialTick,
                                   Player player, FabricatorPlayerData data, Font font) {
        Hero hero = this.selected.entry.getSuit();
        int maxWidth = w - 20;
        String mainTitle;
        String subtitle = null;

        if (hero != null) {
            String raw = Component.translatable(hero.getLocalizedName()).getString();
            int slash = raw.indexOf('/');
            if (slash != -1) {
                subtitle = raw.substring(slash + 1);
                mainTitle = raw.substring(0, slash);
            } else {
                mainTitle = raw;
            }
            if (hero.getVersion() != null && !hero.getVersion().isEmpty()) {
                mainTitle = mainTitle + " (" + Component.translatable(hero.getVersion()).getString() + ")";
            }
        } else {
            mainTitle = this.selected.entry.getLocalizedName();
        }

        // Bold main title (wrapped if wider than sidebar, never truncated!)
        Component boldTitle = Component.literal(mainTitle).withStyle(ChatFormatting.BOLD);
        for (FormattedCharSequence line : font.split(boldTitle, maxWidth)) {
            int lw = font.width(line);
            gui.drawString(font, line, (w - lw) / 2, y, FabricatorColors.TEXT, false);
            y += font.lineHeight;
        }
        if (subtitle != null && !subtitle.isEmpty()) {
            for (FormattedCharSequence line : font.split(Component.literal(subtitle), maxWidth)) {
                int lw = font.width(line);
                gui.drawString(font, line, (w - lw) / 2, y, FabricatorColors.TEXT, false);
                y += font.lineHeight;
            }
        }
        y += 6;

        int left = x;
        boolean empty = true;
        Component desc = this.selected.entry.getDescription();
        if (desc != null) {
            for (FormattedCharSequence line : font.split(desc, maxWidth)) {
                gui.drawString(font, line, x, y, FabricatorColors.TEXT, false);
                y += font.lineHeight;
            }
            empty = false;
        }

        if (hero != null) {
            if (!empty) y += 6;
            int tier = hero.getTier() != null ? hero.getTier().tier : 1;
            gui.drawString(font, Component.translatable("tooltip.suit.tier", tier), x, y, FabricatorColors.TEXT, false);
            y += font.lineHeight;
            if (hero.isCosmic()) {
                y += 4;
                Component cosmicTxt = Component.translatable("gui.suit_database.cosmic").withStyle(ChatFormatting.LIGHT_PURPLE);
                for (FormattedCharSequence line : font.split(cosmicTxt, maxWidth)) {
                    gui.drawString(font, line, x, y, 0xFFFFFFFF, false);
                    y += font.lineHeight;
                }
                y += 4;
            }
            empty = false;
        }

        List<FabricatorNode.CriterionInfo> list = this.selected.entry.criteria;
        int filled = 0;
        if (!list.isEmpty()) {
            x += 7;
            if (!empty) y += 10;
            FabricatorPlayerData.NodeEntry ne = data.get(this.selected.entry.id);
            for (FabricatorNode.CriterionInfo c : list) {
                int count = ne.getSuccessCount(c.key());
                boolean met = data.isCriterionMet(player, this.selected.entry, c);
                if (met) filled++;

                int cc = met ? FabricatorColors.CRIT_COMPLETE : FabricatorColors.TEXT;
                float r = ((cc >> 16) & 0xFF) / 255.0F;
                float g = ((cc >> 8) & 0xFF) / 255.0F;
                float b = (cc & 0xFF) / 255.0F;
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(r, g, b, 1.0F);
                gui.blit(FabricatorColors.WIDGETS, x - 13, y - 1, 36, met ? 24 : 33, 9, 9, 256, 256);
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

                String lineTxt = c.getDescription().getString();
                if (c.minSuccessCount() > 1) {
                    lineTxt += " (" + count + "/" + c.minSuccessCount() + ")";
                }
                for (FormattedCharSequence line : font.split(Component.literal(lineTxt), maxWidth - 7)) {
                    gui.drawString(font, line, x, y, cc, false);
                    y += font.lineHeight;
                }
                y += 4;
            }
        }

        y += 6;
        if (!data.isUnlocked(this.selected.entry.id)) {
            List<CostIcon> icons = new ArrayList<>();
            if (!list.isEmpty()) {
                icons.add(new CostIcon(36, 24, filled, list.size()));
            }
            for (FabricatorPriceType type : FabricatorPriceType.values()) {
                int max = this.selected.entry.getPriceRequirement(type);
                if (max > 0) {
                    icons.add(new CostIcon(type.ordinal() * 9, 116, Math.min(type.get(player), max), max));
                }
            }

            int index = 0;
            int ixPos = x;
            for (CostIcon ci : icons) {
                if (ci.v < 116) {
                    float r = ((FabricatorColors.TEXT >> 16) & 0xFF) / 255.0F;
                    float g = ((FabricatorColors.TEXT >> 8) & 0xFF) / 255.0F;
                    float b = (FabricatorColors.TEXT & 0xFF) / 255.0F;
                    RenderSystem.setShaderColor(r, g, b, 1.0F);
                } else {
                    RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                }
                drawObjectiveIcon(gui, ixPos, y - 1, ci.u, ci.v, index, ci.current, xOffset, partialTick);
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

                int shownCount = ci.current;
                index += shownCount;
                if (this.parent.unlocking) {
                    shownCount = Mth.clamp(shownCount - index + this.parent.unlockAmount, 0, ci.max);
                }
                String txt = shownCount + "/" + ci.max;
                gui.drawString(font, txt, ixPos + 12, y, FabricatorColors.TEXT, false);
                ixPos += font.width(txt) + 18;
            }

            if (icons.isEmpty()) {
                y -= 12;
            }
            y += font.lineHeight + 2;

            this.unlockButton.x += left;
            this.unlockButton.y += y;
            this.unlockButton.checkHoverState(mouseX, mouseY);

            float minX = left;
            float minY = y;
            float maxX = minX + this.unlockButton.width;
            float maxY = minY + this.unlockButton.height;
            int innerAlphaBoost = 0;
            int bc0 = FabricatorColors.BUTTON_LKD_0;
            int bc1 = FabricatorColors.BUTTON_LKD_1;
            int tc = FabricatorColors.BUTTON_LKD_0;

            if (!this.parent.unlocking && data.canUnlock(player, this.selected.entry)) {
                float hv = this.unlockButton.getHoverTimer(partialTick);
                bc0 = FabricatorColors.BUTTON;
                bc1 = FabricatorColors.BUTTON;
                tc = 0xFFFFFF;
                if (hv > 0.0F) {
                    innerAlphaBoost = Math.round(200.0F * hv);
                    bc0 = FabricatorColors.blend(FabricatorColors.BUTTON, FabricatorColors.BUTTONH, hv);
                }
            } else {
                this.unlockHovered = this.unlockButton.isHovering;
                this.unlockButton.isHovering = false;
            }

            gui.flush();
            Matrix4f mat = gui.pose().last().pose();
            DynamicButton.setupRender();
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            int r0 = (bc0 >> 16) & 0xFF, g0 = (bc0 >> 8) & 0xFF, b0 = bc0 & 0xFF;
            int r1 = (bc1 >> 16) & 0xFF, g1 = (bc1 >> 8) & 0xFF, b1 = bc1 & 0xFF;
            buf.addVertex(mat, maxX, minY, 0.0F).setColor(r0, g0, b0, 128);
            buf.addVertex(mat, minX, minY, 0.0F).setColor(r0, g0, b0, 128);
            buf.addVertex(mat, minX, maxY, 0.0F).setColor(r0, g0, b0, 16);
            buf.addVertex(mat, maxX, maxY, 0.0F).setColor(r0, g0, b0, 16);

            buf.addVertex(mat, maxX - 1.0F, minY + 1.0F, 0.0F).setColor(r1, g1, b1, Math.max(0, 200 - innerAlphaBoost));
            buf.addVertex(mat, minX + 1.0F, minY + 1.0F, 0.0F).setColor(r1, g1, b1, Math.max(0, 200 - innerAlphaBoost));
            buf.addVertex(mat, minX + 1.0F, maxY - 1.0F, 0.0F).setColor(r1, g1, b1, innerAlphaBoost);
            buf.addVertex(mat, maxX - 1.0F, maxY - 1.0F, 0.0F).setColor(r1, g1, b1, innerAlphaBoost);
            MeshData mesh = buf.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
            DynamicButton.finishRender();

            String btnTxt = Component.translatable("gui.suit_database.unlock").getString();
            gui.drawString(font, btnTxt, left + (int) (this.unlockButton.width - font.width(btnTxt)) / 2, y + 4, tc, false);
        } else {
            if (list.isEmpty() && desc != null) {
                y += font.lineHeight;
            }
            String unlockedTxt = Component.translatable("gui.suit_database.unlocked").getString();
            gui.drawString(font, unlockedTxt, x + (int) (this.unlockButton.width - font.width(unlockedTxt)) / 2, y,
                    FabricatorColors.NODE_UNL2H, false);
        }
    }

    private void drawObjectiveIcon(GuiGraphics gui, int x, int y, int u, int v, int index, int filled,
                                   float xOffset, float partialTick) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gui.blit(FabricatorColors.WIDGETS, x, y, u, v, 9, 9, 256, 256);
        if (this.selected == null || this.selected.positions.isEmpty()) return;

        float xOff = this.parent.tree.getX(partialTick);
        float yOff = this.parent.tree.getY(partialTick);
        float scale = this.parent.tree.getZoomScale(partialTick);

        for (GuiParticle gp : this.particles) {
            if (gp.index >= index && gp.index < index + filled) {
                float f = 1.0F - gp.getTimer(partialTick);
                float tx = Mth.cos(f * (float) Math.PI * 0.5F);
                float ty = 1.0F - Mth.sin(f * (float) Math.PI * 0.5F);
                for (Vector2f p : this.selected.positions) {
                    gui.pose().pushPose();
                    gui.pose().translate(
                            (xOff + p.x * scale - x - 4.5F - xOffset) * tx,
                            (yOff + p.y * scale - y - 4.5F) * ty,
                            200.0F);
                    gui.blit(FabricatorColors.WIDGETS, x, y, u, v, 9, 9, 256, 256);
                    gui.pose().popPose();
                }
            }
        }
    }
}
