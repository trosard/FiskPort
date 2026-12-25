package com.fiskmods.heroes.client.screen;

import com.fiskmods.heroes.common.fabricator.FabricatorRecipe;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.hero.Power;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MetahumanLogScreen extends Screen {
    private static final int PANEL_W = 360;
    private static final int PANEL_H = 216;
    private static final int LIST_W = 128;
    private static final int ROW_H = 14;

    private EditBox searchBox;
    private List<Hero> filteredHeroes = new ArrayList<>();
    private Hero selectedHero;
    private int listScroll = 0;
    private int detailScroll = 0;
    private int left;
    private int top;

    public MetahumanLogScreen() {
        super(Component.literal("Metahuman Log"));
    }

    public static void open() {
        Minecraft.getInstance().setScreen(new MetahumanLogScreen());
    }

    @Override
    protected void init() {
        super.init();
        this.left = (this.width - PANEL_W) / 2;
        this.top = (this.height - PANEL_H) / 2;

        String prevQuery = searchBox != null ? searchBox.getValue() : "";
        this.searchBox = new EditBox(this.font, left + 10, top + 22, LIST_W, 16, Component.literal("Search"));
        this.searchBox.setHint(Component.literal("Search heroes..."));
        this.searchBox.setValue(prevQuery);
        this.searchBox.setResponder(q -> rebuildFilter());
        addRenderableWidget(this.searchBox);

        rebuildFilter();
    }

    private void rebuildFilter() {
        String query = searchBox != null ? searchBox.getValue().trim().toLowerCase(Locale.ROOT) : "";
        List<Hero> all = new ArrayList<>(HeroRegistry.INSTANCE.getAllHeroes());
        all.sort(Comparator.comparing(h -> resolveHeroDisplayName(h).toLowerCase(Locale.ROOT)));

        filteredHeroes = new ArrayList<>();
        for (Hero h : all) {
            if (h.isHidden()) continue;
            if (query.isEmpty()
                    || h.getName().toLowerCase(Locale.ROOT).contains(query)
                    || resolveHeroDisplayName(h).toLowerCase(Locale.ROOT).contains(query)) {
                filteredHeroes.add(h);
            }
        }
        listScroll = 0;
        if (selectedHero == null || !filteredHeroes.contains(selectedHero)) {
            selectedHero = filteredHeroes.isEmpty() ? null : filteredHeroes.get(0);
            detailScroll = 0;
        }
    }

    private static String resolveHeroDisplayName(Hero hero) {
        if (hero == null) return "";
        String key = hero.getNameKey();
        if (key != null && !key.isEmpty()) {
            String translated = Component.translatable(key).getString();
            if (!translated.equals(key)) return translated;
        }
        return hero.getPath();
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        renderBackground(gui, mouseX, mouseY, partialTick);

        // Outer slate dossier panel
        gui.fill(left, top, left + PANEL_W, top + PANEL_H, 0xF0181C24);
        gui.fill(left, top, left + PANEL_W, top + 2, 0xFF3FA9F5);
        gui.fill(left, top + PANEL_H - 1, left + PANEL_W, top + PANEL_H, 0xFF3FA9F5);
        gui.fill(left, top, left + 1, top + PANEL_H, 0xFF3FA9F5);
        gui.fill(left + PANEL_W - 1, top, left + PANEL_W, top + PANEL_H, 0xFF3FA9F5);

        gui.drawCenteredString(font, "Metahuman Log — " + filteredHeroes.size() + " Entries",
                left + PANEL_W / 2, top + 8, 0xFF7FD4FF);

        // Left hero list box
        int lx = left + 10;
        int ly = top + 42;
        int lh = PANEL_H - 52;
        gui.fill(lx, ly, lx + LIST_W, ly + lh, 0xFF101319);
        int visibleRows = lh / ROW_H;
        listScroll = Mth.clamp(listScroll, 0, Math.max(0, filteredHeroes.size() - visibleRows));

        gui.enableScissor(lx, ly, lx + LIST_W, ly + lh);
        for (int i = 0; i < visibleRows && i + listScroll < filteredHeroes.size(); i++) {
            Hero hero = filteredHeroes.get(i + listScroll);
            int ry = ly + i * ROW_H;
            boolean sel = hero.equals(selectedHero);
            boolean hov = mouseX >= lx && mouseX < lx + LIST_W && mouseY >= ry && mouseY < ry + ROW_H;
            if (sel) {
                gui.fill(lx, ry, lx + LIST_W, ry + ROW_H, 0xFF28557A);
            } else if (hov) {
                gui.fill(lx, ry, lx + LIST_W, ry + ROW_H, 0xFF1E2A38);
            }
            String label = resolveHeroDisplayName(hero);
            if (font.width(label) > LIST_W - 8) {
                label = font.plainSubstrByWidth(label, LIST_W - 12) + "..";
            }
            gui.drawString(font, label, lx + 4, ry + 3, sel ? 0xFFFFFF66 : 0xFFDDDDDD, false);
        }
        gui.disableScissor();

        // Right detail panel
        int dx = left + LIST_W + 18;
        int dy = top + 22;
        int dw = PANEL_W - LIST_W - 28;
        int dh = PANEL_H - 32;
        gui.fill(dx, dy, dx + dw, dy + dh, 0xFF101319);

        if (selectedHero == null) {
            gui.drawCenteredString(font, "No hero selected", dx + dw / 2, dy + dh / 2 - 4, 0xFF777777);
        } else {
            List<String> lines = buildDetailLines(selectedHero, dw - 12);
            int lineH = 11;
            int maxVis = (dh - 10) / lineH;
            detailScroll = Mth.clamp(detailScroll, 0, Math.max(0, lines.size() - maxVis));

            gui.enableScissor(dx, dy, dx + dw, dy + dh);
            int cy = dy + 6;
            for (int i = detailScroll; i < lines.size() && (i - detailScroll) < maxVis; i++) {
                String line = lines.get(i);
                int color = 0xFFDADADA;
                if (line.startsWith("#")) {
                    color = 0xFF55E0FF;
                    line = line.substring(1);
                } else if (line.startsWith("@")) {
                    color = 0xFFFFCC44;
                    line = line.substring(1);
                } else if (line.startsWith("!")) {
                    color = 0xFF88FF99;
                    line = line.substring(1);
                }
                gui.drawString(font, line, dx + 6, cy, color, false);
                cy += lineH;
            }
            gui.disableScissor();
        }

        super.render(gui, mouseX, mouseY, partialTick);
    }

    private List<String> buildDetailLines(Hero hero, int maxWidth) {
        List<String> out = new ArrayList<>();
        out.add("#" + resolveHeroDisplayName(hero));
        out.add("ID: " + hero.getName());
        out.add("@Tier: T" + hero.getTier().tier + (hero.isCosmic() ? "  [Cosmic]" : ""));
        out.add("");

        out.add("@Powers (" + hero.getPowers().size() + "):");
        if (hero.getPowers().isEmpty()) {
            out.add("  None");
        } else {
            for (Power p : hero.getPowers()) {
                String pName = Component.translatable(p.getUnlocalizedName()).getString();
                if (pName.equals(p.getUnlocalizedName())) pName = p.getName();
                addWrapped(out, "  • " + pName, maxWidth);
            }
        }
        out.add("");

        Map<String, Integer> keys = hero.getKeyBindings();
        out.add("@Keybinds (" + keys.size() + "):");
        if (keys.isEmpty()) {
            out.add("  None");
        } else {
            for (Map.Entry<String, Integer> e : keys.entrySet()) {
                String label = hero.getKeyName(e.getKey());
                if (label == null || label.isEmpty()) label = e.getKey();
                addWrapped(out, "  [" + e.getValue() + "] " + label, maxWidth);
            }
        }
        out.add("");

        FabricatorRecipe recipe = hero.getFabricatorRecipe();
        out.add("@Fabricator Materials:");
        if (recipe == null || recipe.getItems().isEmpty()) {
            out.add("  Not fabricatable");
        } else {
            for (Map.Entry<String, Integer> e : recipe.getItems().entrySet()) {
                Item item = FabricatorRecipe.resolveItem(e.getKey());
                String name = item != Items.AIR
                        ? new ItemStack(item).getHoverName().getString()
                        : e.getKey();
                addWrapped(out, "!  " + e.getValue() + "x " + name, maxWidth);
            }
        }
        return out;
    }

    private void addWrapped(List<String> out, String text, int maxWidth) {
        String prefix = "";
        if (!text.isEmpty() && (text.charAt(0) == '!' || text.charAt(0) == '@' || text.charAt(0) == '#')) {
            prefix = String.valueOf(text.charAt(0));
            text = text.substring(1);
        }
        if (font.width(text) <= maxWidth) {
            out.add(prefix + text);
            return;
        }
        out.add(prefix + font.plainSubstrByWidth(text, maxWidth - 8) + "..");
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int lx = left + 10;
            int ly = top + 42;
            int lh = PANEL_H - 52;
            if (mouseX >= lx && mouseX < lx + LIST_W && mouseY >= ly && mouseY < ly + lh) {
                int idx = (int) ((mouseY - ly) / ROW_H) + listScroll;
                if (idx >= 0 && idx < filteredHeroes.size()) {
                    selectedHero = filteredHeroes.get(idx);
                    detailScroll = 0;
                    Minecraft.getInstance().getSoundManager()
                            .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int dir = scrollY > 0 ? -1 : 1;
        int lx = left + 10;
        int ly = top + 42;
        int lh = PANEL_H - 52;
        if (mouseX >= lx && mouseX < lx + LIST_W && mouseY >= ly && mouseY < ly + lh) {
            int vis = lh / ROW_H;
            listScroll = Mth.clamp(listScroll + dir, 0, Math.max(0, filteredHeroes.size() - vis));
            return true;
        }
        int dx = left + LIST_W + 18;
        int dy = top + 22;
        int dw = PANEL_W - LIST_W - 28;
        int dh = PANEL_H - 32;
        if (mouseX >= dx && mouseX < dx + dw && mouseY >= dy && mouseY < dy + dh) {
            detailScroll = Math.max(0, detailScroll + dir * 2);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
