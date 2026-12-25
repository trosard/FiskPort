package com.fiskmods.heroes.mixin.client;

import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.item.ModCreativeTabs;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Comparator;
import java.util.List;

/**
 * Rebuilds the FiskHeroes Suits creative tab with the authentic 1.7.10 grid layout:
 * 4 exact armor slots per hero | empty center spacer column | 4 exact armor slots per hero.
 */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin extends EffectRenderingInventoryScreen<CreativeModeInventoryScreen.ItemPickerMenu> {
    @Shadow
    private float scrollOffs;

    protected CreativeModeInventoryScreenMixin(CreativeModeInventoryScreen.ItemPickerMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
    }

    @Inject(method = "selectTab", at = @At("TAIL"))
    private void fiskheroes$formatSuitsTabLayout(CreativeModeTab tab, CallbackInfo ci) {
        if (tab != ModCreativeTabs.TAB_SUITS.get()) return;

        List<Hero> sorted = HeroRegistry.INSTANCE.getAllHeroes().stream()
                .filter(h -> !h.isHidden())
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
            // Pre-increment parity from 1.7.10 CreativeTabFiskHeroes:
            // hero 0 -> cols 0..3 + EMPTY spacer at col 4; hero 1 -> cols 5..8
            if (++i % 2 == 1) {
                this.menu.items.add(ItemStack.EMPTY);
            }
        }

        this.scrollOffs = 0.0F;
        this.menu.scrollTo(0.0F);
    }
}
