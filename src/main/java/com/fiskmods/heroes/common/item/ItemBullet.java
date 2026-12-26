package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.common.component.ModDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.fml.loading.FMLEnvironment;

import java.lang.reflect.Method;
import java.text.DecimalFormat;
import java.util.List;

/**
 * 1.21.1 port of FiskHeroes 1.7.10 {@code ItemBullet} with full casing/propellant/tip tooltip parity.
 */
public class ItemBullet extends Item {
    private static final DecimalFormat FMT = new DecimalFormat("#.##");
    private static volatile boolean shiftMethodResolved = false;
    private static volatile Method shiftDownMethod = null;

    private static boolean hasShiftDownSafe() {
        if (!FMLEnvironment.dist.isClient()) {
            return false;
        }
        if (!shiftMethodResolved) {
            try {
                Class<?> screenClass = Class.forName("net.minecraft.client.gui.screens.Screen");
                shiftDownMethod = screenClass.getMethod("hasShiftDown");
            } catch (Throwable ignored) {
                shiftDownMethod = null;
            }
            shiftMethodResolved = true;
        }
        Method m = shiftDownMethod;
        if (m == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(m.invoke(null));
        } catch (Throwable ignored) {
            return false;
        }
    }

    public ItemBullet(Properties properties) {
        super(properties);
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        BulletRegistry.Tip tip = BulletRegistry.Tip.byId(BulletRegistry.getData(stack).tip());
        return "item.bullet." + tip.key + ".name";
    }

    @Override
    public Component getName(ItemStack stack) {
        BulletRegistry.Tip tip = BulletRegistry.Tip.byId(BulletRegistry.getData(stack).tip());
        return Component.translatable("item.fiskheroes.bullet." + tip.key);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ModDataComponents.BulletData data = BulletRegistry.getData(stack);
        BulletRegistry.Casing casing = BulletRegistry.Casing.byId(data.casing());
        BulletRegistry.Tip tip = BulletRegistry.Tip.byId(data.tip());
        BulletRegistry.Propellant propellant = BulletRegistry.Propellant.byId(data.propellant());
        boolean shift = hasShiftDownSafe();

        tooltip.add(strengthBar(casing.tolerance).append(" ").append(Component.translatable("tooltip.bullet.casing." + casing.key).withStyle(ChatFormatting.GRAY)));
        tooltip.add(strengthBar(propellant.power).append(" ").append(Component.translatable("tooltip.bullet.propellant." + propellant.key).withStyle(ChatFormatting.GRAY)));
        tooltip.add(Component.empty());

        if (tip.modifiers.length > 0) {
            for (String mod : tip.modifiers) {
                tooltip.add(Component.translatable("tooltip.bullet.modifier." + mod).withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC));
                if (shift) {
                    tooltip.add(Component.literal("- ").append(Component.translatable("tooltip.bullet.modifier." + mod + ".desc"))
                            .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                }
            }
            if (!shift) {
                tooltip.add(Component.translatable("tooltip.bullet.info").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            }
            tooltip.add(Component.empty());
        }

        float dmg = BulletRegistry.calculateDamage(data);
        tooltip.add(Component.translatable("tooltip.bullet.damage", "+" + FMT.format(dmg)).withStyle(ChatFormatting.DARK_GREEN));
        addPercent(tooltip, "tooltip.bullet.accuracy", BulletRegistry.calculateAccuracy(data) - 1.0F, false);
        addPercent(tooltip, "tooltip.bullet.range", BulletRegistry.calculateRange(data) - 1.0F, false);
        addPercent(tooltip, "tooltip.bullet.speed", BulletRegistry.calculateSpeed(data) - 1.0F, false);
        if (propellant.recoil != 1.0F) {
            addPercent(tooltip, "tooltip.bullet.recoil", propellant.recoil - 1.0F, true);
        }
    }

    private static net.minecraft.network.chat.MutableComponent strengthBar(int strength) {
        int clamped = Math.max(1, Math.min(5, strength));
        ChatFormatting col = BulletRegistry.BAR_COLORS[clamped - 1];
        String filled = "▮".repeat(clamped);
        String empty = "▮".repeat(5 - clamped);
        return Component.literal(" " + filled).withStyle(col).append(Component.literal(empty).withStyle(ChatFormatting.DARK_GRAY));
    }

    private static void addPercent(List<Component> tooltip, String key, float delta, boolean invertGood) {
        if (Math.abs(delta) < 0.001F) return;
        boolean bad = invertGood ? delta > 0 : delta < 0;
        String sign = delta > 0 ? "+" : "";
        String val = (bad ? ChatFormatting.RED : ChatFormatting.BLUE) + sign + FMT.format(delta * 100.0F) + "%" + ChatFormatting.DARK_GREEN;
        tooltip.add(Component.translatable(key, val).withStyle(ChatFormatting.DARK_GREEN));
    }
}
