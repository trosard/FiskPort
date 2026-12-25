package com.fiskmods.heroes.client.screen.wheel;

import com.fiskmods.heroes.client.SHKeyBinds;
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

    public WeaponWheelScreen(List<WeaponSlot> weapons) {
        super(Component.literal("Weapon Wheel"), weapons);
        this.innerRadius = 0.5F;
        this.cellBorder = 1.0F;
    }

    @Override
    public KeyMapping getKeyBinding() {
        return SHKeyBinds.WEAPON;
    }

    @Override
    public void tick() {
        super.tick();
        prevOpen = open;
        open -= (open - 1.0F) * 0.5F;
        if (open > 0.999F) open = 1.0F;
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
            if (!value.available()) {
                label = ChatFormatting.GRAY.toString() + ChatFormatting.ITALIC + label;
            }
            float f = Mth.clamp(((float) Math.toDegrees(angle) - 70.0F) / 40.0F, 0.0F, 1.0F);
            float tx = xPos - (f * font.width(label) - Mth.cos(angle) * 5.0F);
            float ty = yPos - (font.lineHeight * 0.5F - Mth.sin(angle) * 5.0F);
            int op = Math.max(4, Math.round(255.0F * progress));
            gui.drawString(font, label, Math.round(tx), Math.round(ty), (op << 24) | 0xFFFFFF, true);
        }

        float ix = (xPos - cx) * 0.75F + cx;
        float iy = (yPos - cy) * 0.75F + cy;
        float brightness = value.available() ? 1.0F : 0.5F;

        gui.pose().pushPose();
        gui.pose().translate(ix, iy, 100.0F);
        gui.pose().scale(1.5F, 1.5F, 1.5F);
        RenderSystem.setShaderColor(brightness, brightness, brightness, progress * brightness);
        gui.renderItem(stack, -8, -8);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        gui.pose().popPose();
    }

    @Override
    protected void onSelected(int index, WeaponSlot value, boolean mouseClicked) {
        if (!value.available()) return;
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
            return value.available() ? 0xFFFFFF : 0x747474;
        }
        return super.getColor(index, value, selected);
    }
}
