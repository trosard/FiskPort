package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.common.component.ModDataComponents;
import net.minecraft.world.item.ItemStack;

/**
 * Exact 1.7.10 FiskHeroes {@code ArrowTypeManager} registry (28 trick arrow types, IDs 0..27).
 */
public enum TrickArrowType {
    NORMAL(0, "normal", 1.0F, 1.0F, 0.05F),
    EXPLOSIVE(1, "explosive", 1.0F, 1.0F, 0.05F),
    GRAPPLING_HOOK(2, "grappling_hook", 1.0F, 1.0F, 0.05F),
    TRIPLE(3, "triple", 1.0F, 1.0F, 0.05F),
    CARROT(4, "carrot", 0.2F, 1.0F, 0.05F),
    FIREWORK(5, "firework", 1.0F, 1.0F, 0.05F),
    FIRE_CHARGE(6, "fire_charge", 0.75F, 1.0F, 0.05F),
    CACTUS(7, "cactus", 1.0F, 0.75F, 0.05F),
    BOXING_GLOVE(8, "boxing_glove", 0.5F, 1.0F, 0.05F),
    VIAL(9, "vial", 1.0F, 1.0F, 0.075F),
    TORCH(10, "torch", 1.0F, 1.0F, 0.05F),
    VIBRANIUM(11, "vibranium", 1.0F, 1.0F, 0.075F),
    PHANTOM(12, "phantom", 0.5F, 1.0F, 0.05F),
    PUFFERFISH(13, "pufferfish", 0.6F, 0.75F, 0.05F),
    EXPLOSIVE_PUFFERFISH(14, "explosive_pufferfish", 0.6F, 0.75F, 0.05F),
    VINE(15, "vine", 1.0F, 1.0F, 0.05F),
    SMOKE_BOMB(16, "smoke_bomb", 1.0F, 1.0F, 0.05F),
    SLIME(17, "slime", 0.3F, 0.75F, 0.05F),
    TRIPLE_EXPLOSIVE(18, "triple_explosive", 1.0F, 1.0F, 0.05F),
    ENDER_PEARL(19, "ender_pearl", 0.5F, 0.25F, 0.02F),
    TUTRIDIUM(20, "tutridium", 0.8F, 1.0F, 0.075F),
    EXCESSIVE(21, "excessive", 1.2F, 0.4F, 0.05F),
    GROSS(22, "gross", 0.75F, 1.0F, 0.05F),
    GLITCH(23, "glitch", 1.0F, 1.0F, 0.05F),
    BLAZE(24, "blaze", 1.0F, 1.0F, 0.05F),
    PULSE(25, "pulse", 1.0F, 1.0F, 0.05F),
    DETONATOR(26, "detonator", 1.0F, 1.0F, 0.05F),
    FIREBALL(27, "fireball", 1.0F, 1.0F, 0.05F);

    public final int id;
    public final String key;
    public final float damageMultiplier;
    public final float velocityMultiplier;
    public final float gravity;

    TrickArrowType(int id, String key, float damageMultiplier, float velocityMultiplier, float gravity) {
        this.id = id;
        this.key = key;
        this.damageMultiplier = damageMultiplier;
        this.velocityMultiplier = velocityMultiplier;
        this.gravity = gravity;
    }

    public String translationKey() {
        return "item.fiskheroes.arrow_" + key;
    }

    public String texturePath() {
        return "item/arrows/" + key + "_arrow";
    }

    public ItemStack createStack() {
        return createStack(1);
    }

    public ItemStack createStack(int count) {
        ItemStack stack = new ItemStack(ModItems.TRICK_ARROW.get(), count);
        stack.set(ModDataComponents.VARIANT.get(), this.id);
        return stack;
    }

    public static TrickArrowType byId(int id) {
        TrickArrowType[] vals = values();
        return id >= 0 && id < vals.length ? vals[id] : NORMAL;
    }

    public static TrickArrowType fromStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return NORMAL;
        Integer var = stack.get(ModDataComponents.VARIANT.get());
        return byId(var != null ? var : 0);
    }
}
