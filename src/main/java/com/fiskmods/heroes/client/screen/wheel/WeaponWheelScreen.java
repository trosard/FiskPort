package com.fiskmods.heroes.client.screen.wheel;

import com.fiskmods.heroes.client.SHKeyBinds;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.network.AbilityActionPayload;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * 1:1 Blaze3D port of FiskHeroes 1.7.10 {@code GuiEquipmentMenu}:
 * bordered donut weapon selector opened while holding the Equip Weapon key
 * on heroes carrying 2+ weapons/items (e.g. Infinity Gauntlet stones, Batman, Arrow).
 */
public class WeaponWheelScreen extends RadialMenuScreen<WeaponWheelScreen.WeaponSlot> {
    public record WeaponSlot(int index, ItemStack stack, boolean available) {}

    private float open = 0.0F;
    private float prevOpen = 0.0F;
    private boolean tapOpenMode = false;
    private boolean sawKeyReleased = false;

    public WeaponWheelScreen(List<WeaponSlot> weapons) {
        super(Component.literal("Weapon Wheel"), weapons);
        this.innerRadius = 0.5F;
        this.cellBorder = 1.0F;
    }

    @Override
    protected boolean shouldCloseOnKeyRelease() {
        return !tapOpenMode && openTicks >= 6;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (tapOpenMode && sawKeyReleased && SHKeyBinds.WEAPON.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public KeyMapping getKeyBinding() {
        return SHKeyBinds.WEAPON;
    }

    @Override
    public void tick() {
        boolean held = isKeyMappingHeld(SHKeyBinds.WEAPON);
        if (!held) {
            if (!tapOpenMode && openTicks < 6 && slotSelected == null) {
                tapOpenMode = true;
            }
            sawKeyReleased = true;
        }
        super.tick();
        prevOpen = open;
        open -= (open - 1.0F) * 0.5F;
        if (open > 0.999F) open = 1.0F;

        if (minecraft != null && minecraft.player != null) {
            Hero hero = HeroTracker.get(minecraft.player);
            if (hero != null && !hero.getWeaponEntries().isEmpty()) {
                ItemStack[] weapons = HeroTracker.getEquippedWeapons(minecraft.player, hero);
                List<Hero.WeaponEntry> entries = hero.getWeaponEntries();
                for (int i = 0; i < slots.size(); i++) {
                    RadialEntry<WeaponSlot> entry = slots.get(i);
                    int wIdx = entry.value.index();
                    if (wIdx >= 0 && wIdx < entries.size()) {
                        ItemStack stored = (weapons != null && wIdx < weapons.length && weapons[wIdx] != null) ? weapons[wIdx] : ItemStack.EMPTY;
                        boolean avail = !stored.isEmpty();
                        ItemStack disp = avail ? stored : entries.get(wIdx).resolveTemplate();
                        if (disp.isEmpty()) disp = entry.value.stack();
                        slots.set(i, new RadialEntry<>(entry.index, new WeaponSlot(wIdx, disp, avail)));
                    }
                }
            }
        }
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        float p = Mth.lerp(partialTick, prevOpen, open);
        if (p <= 0.005F) p = 0.15F;
        this.progress = p;
        this.alpha = p * 0.4F;

        int aTop = (Math.round(8.0F * p) & 0xFF) << 24;
        int aBot = (Math.round(64.0F * p) & 0xFF) << 24;
        gui.fillGradient(0, 0, this.width, this.height, aTop, aBot);

        super.render(gui, mouseX, mouseY, partialTick);
    }

    @Override
    protected void postRenderSlice(GuiGraphics gui, int index, WeaponSlot value,
                                   float xPos, float yPos, float angle, boolean selected,
                                   int mouseX, int mouseY, float partialTick) {
        ItemStack stack = value.stack();
        if (stack == null || stack.isEmpty()) return;

        int cx = this.width / 2;
        int cy = this.height / 2;

        if (selected) {
            String label = stack.getHoverName().getString();
            boolean canSocket = !value.available() && canPlayerSocket(value.index());
            if (!value.available()) {
                if (canSocket) {
                    label = ChatFormatting.GOLD + label + " (Socket)";
                } else {
                    label = ChatFormatting.GRAY.toString() + ChatFormatting.ITALIC + label;
                }
            }
            float f = Mth.clamp(((float) Math.toDegrees(angle) - 70.0F) / 40.0F, 0.0F, 1.0F);
            float tx = xPos - (f * font.width(label) - Mth.cos(angle) * 5.0F);
            float ty = yPos - (font.lineHeight * 0.5F - Mth.sin(angle) * 5.0F);
            int op = Math.max(4, Math.round(255.0F * progress));
            gui.drawString(font, label, Math.round(tx), Math.round(ty), (op << 24) | 0xFFFFFF, true);
        }

        float ix = (xPos - cx) * 0.75F + cx;
        float iy = (yPos - cy) * 0.75F + cy;
        float brightness = value.available() ? 1.0F : (canPlayerSocket(value.index()) ? 0.78F : 0.5F);

        gui.pose().pushPose();
        gui.pose().translate(ix, iy, 100.0F);
        gui.pose().scale(1.5F, 1.5F, 1.5F);
        RenderSystem.setShaderColor(brightness, brightness, brightness, progress * brightness);
        gui.renderItem(stack, -8, -8);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        gui.pose().popPose();
    }

    private boolean canPlayerSocket(int weaponIndex) {
        if (minecraft == null || minecraft.player == null) return false;
        Player player = minecraft.player;
        Hero hero = HeroTracker.get(player);
        if (hero == null || weaponIndex < 0 || weaponIndex >= hero.getWeaponEntries().size()) return false;
        Hero.WeaponEntry entry = hero.getWeaponEntries().get(weaponIndex);
        if (!player.getMainHandItem().isEmpty() && entry.matches(player.getMainHandItem())) return true;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack inv = player.getInventory().getItem(i);
            if (!inv.isEmpty() && entry.matches(inv)) return true;
        }
        return false;
    }

    @Override
    protected void onSelected(int index, WeaponSlot value, boolean mouseClicked) {
        if (!mouseClicked && !value.available() && !canPlayerSocket(value.index())) {
            return;
        }
        onClose();
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_EQUIP_WEAPON, value.index(), true));
    }

    @Override
    protected float getRadius(int index, WeaponSlot value, boolean selected, float partialTick) {
        return 60.0F;
    }

    @Override
    protected int getColor(int index, WeaponSlot value, boolean selected) {
        if (selected) {
            if (value.available()) return 0xFFFFFF;
            return canPlayerSocket(value.index()) ? 0xD4AF37 : 0x747474;
        }
        if (!value.available() && canPlayerSocket(value.index())) {
            return 0x4A4220;
        }
        return super.getColor(index, value, selected);
    }
}
