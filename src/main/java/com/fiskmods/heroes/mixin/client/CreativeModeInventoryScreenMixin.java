package com.fiskmods.heroes.mixin.client;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.item.ModCreativeTabs;
import com.fiskmods.heroes.pack.HeroPackEngine;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Rebuilds the Suits creative tab with the authentic 1.7.10 grid layout
 * (4 armor slots | center spacer | 4 armor slots), dynamic pack-filter title,
 * and the 14x14 "Filter by pack" button from {@code widgets.png}.
 */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin extends EffectRenderingInventoryScreen<CreativeModeInventoryScreen.ItemPickerMenu> {
    @Unique
    private static final ResourceLocation FISKHEROES_WIDGETS = FiskHeroes.id("textures/gui/widgets.png");
    @Unique
    private static int fiskheroes$packFilterIndex = -1; // -1 = All

    @Shadow
    private static CreativeModeTab selectedTab;
    @Shadow
    private float scrollOffs;

    protected CreativeModeInventoryScreenMixin(CreativeModeInventoryScreen.ItemPickerMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
    }

    @Unique
    private void fiskheroes$rebuildSuitsGrid() {
        List<HeroPackEngine.PackFilterEntry> packs = HeroPackEngine.INSTANCE.getVisiblePacks();
        if (fiskheroes$packFilterIndex >= packs.size()) {
            fiskheroes$packFilterIndex = -1;
        }
        String activeDomain = fiskheroes$packFilterIndex >= 0
                ? packs.get(fiskheroes$packFilterIndex).domain().toLowerCase(Locale.ROOT)
                : null;

        List<Hero> sorted = HeroRegistry.INSTANCE.getAllHeroes().stream()
                .filter(h -> !h.isHidden())
                .filter(h -> activeDomain == null || h.getDomain().toLowerCase(Locale.ROOT).equals(activeDomain))
                .sorted(Comparator.comparing(Hero::getTier).thenComparing(Hero::getLocalizedName))
                .toList();

        this.menu.items.clear();
        int i = 0;
        for (Hero hero : sorted) {
            HeroIteration iter = hero.getDefault();
            for (int slot = 0; slot < 4; slot++) {
                ItemStack piece = iter.createArmor(slot);
                this.menu.items.add(piece.isEmpty() ? ItemStack.EMPTY : piece);
            }
            if (++i % 2 == 1) {
                this.menu.items.add(ItemStack.EMPTY);
            }
        }
        this.scrollOffs = 0.0F;
        this.menu.scrollTo(0.0F);
    }

    @Inject(method = "selectTab", at = @At("TAIL"))
    private void fiskheroes$formatSuitsTabLayout(CreativeModeTab tab, CallbackInfo ci) {
        if (tab == ModCreativeTabs.TAB_SUITS.get()) {
            fiskheroes$rebuildSuitsGrid();
        }
    }

    @Inject(method = "renderLabels", at = @At("HEAD"), cancellable = true)
    private void fiskheroes$renderFilteredSuitsTitle(GuiGraphics guiGraphics, int mouseX, int mouseY, CallbackInfo ci) {
        if (selectedTab != ModCreativeTabs.TAB_SUITS.get()) return;
        List<HeroPackEngine.PackFilterEntry> packs = HeroPackEngine.INSTANCE.getVisiblePacks();
        if (packs.size() <= 1) return;

        Component label;
        if (fiskheroes$packFilterIndex >= 0 && fiskheroes$packFilterIndex < packs.size()) {
            HeroPackEngine.PackFilterEntry entry = packs.get(fiskheroes$packFilterIndex);
            label = Component.literal(entry.name() + " ")
                    .append(Component.literal("(" + (fiskheroes$packFilterIndex + 1) + "/" + packs.size() + ")").withStyle(ChatFormatting.DARK_BLUE));
        } else {
            label = Component.translatable("itemGroup.fiskheroes.all");
        }
        RenderSystem.disableBlend();
        guiGraphics.drawString(this.font, label, 8, 6, selectedTab.getLabelColor(), false);
        ci.cancel();
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void fiskheroes$renderFilterButton(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (selectedTab != ModCreativeTabs.TAB_SUITS.get()) return;
        List<HeroPackEngine.PackFilterEntry> packs = HeroPackEngine.INSTANCE.getVisiblePacks();
        if (packs.size() <= 1) return;

        int bx = this.leftPos + this.imageWidth - 21;
        int by = this.topPos + 3;
        boolean hovered = mouseX >= bx && mouseY >= by && mouseX < bx + 14 && mouseY < by + 14;
        int v = hovered ? 38 : 24;

        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        guiGraphics.blit(FISKHEROES_WIDGETS, bx, by, 22, v, 14, 14, 256, 256);
        RenderSystem.disableBlend();

        if (hovered) {
            guiGraphics.renderTooltip(this.font, Component.literal("Filter by pack"), mouseX, mouseY);
        }
    }

    @Unique
    private void fiskheroes$cyclePackFilter(List<HeroPackEngine.PackFilterEntry> packs, int delta) {
        int totalStates = packs.size() + 1; // -1..packs.size()-1
        int cur = fiskheroes$packFilterIndex + 1; // 0..packs.size()
        int next = Math.floorMod(cur + delta, totalStates);
        fiskheroes$packFilterIndex = next - 1;
        fiskheroes$rebuildSuitsGrid();
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Unique
    private boolean fiskheroes$isOverFilterButton(double mouseX, double mouseY) {
        int bx = this.leftPos + this.imageWidth - 21;
        int by = this.topPos + 3;
        return mouseX >= bx && mouseY >= by && mouseX < bx + 14 && mouseY < by + 14;
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void fiskheroes$handleFilterClick(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        if (button != 0 || selectedTab != ModCreativeTabs.TAB_SUITS.get()) return;
        List<HeroPackEngine.PackFilterEntry> packs = HeroPackEngine.INSTANCE.getVisiblePacks();
        if (packs.size() <= 1) return;

        if (fiskheroes$isOverFilterButton(mouseX, mouseY)) {
            int delta = Screen.hasShiftDown() ? -1 : 1;
            fiskheroes$cyclePackFilter(packs, delta);
            cir.setReturnValue(true);
        }
    }

    /**
     * Exact 1:1 port of 1.7.10 {@code ASMHooksClient.handleCreativeTabScroll}: hovering over the
     * 14x14 "Filter by pack" button and scrolling the mouse wheel cycles forward/backward through
     * packs and consumes the scroll event so the creative scrollbar does not move.
     */
    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void fiskheroes$handleFilterScroll(double mouseX, double mouseY, double scrollX, double scrollY, CallbackInfoReturnable<Boolean> cir) {
        if (scrollY == 0.0 || selectedTab != ModCreativeTabs.TAB_SUITS.get()) return;
        List<HeroPackEngine.PackFilterEntry> packs = HeroPackEngine.INSTANCE.getVisiblePacks();
        if (packs.size() <= 1) return;

        if (fiskheroes$isOverFilterButton(mouseX, mouseY)) {
            int delta = scrollY > 0.0 ? 1 : -1;
            fiskheroes$cyclePackFilter(packs, delta);
            cir.setReturnValue(true);
        }
    }
}
