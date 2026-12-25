package com.fiskmods.heroes.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

public class SHKeyBinds {
    public static final String CATEGORY = "key.categories.fiskheroes";

    public static final KeyMapping MASK = new KeyMapping("key.openMask", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY);
    public static final KeyMapping WEAPON = new KeyMapping("key.equipItem", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, CATEGORY);
    public static final KeyMapping ABILITY_1 = new KeyMapping("key.suitAbility1", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, CATEGORY);
    public static final KeyMapping ABILITY_2 = new KeyMapping("key.suitAbility2", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);
    public static final KeyMapping ABILITY_3 = new KeyMapping("key.suitAbility3", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, CATEGORY);
    public static final KeyMapping ABILITY_4 = new KeyMapping("key.suitAbility4", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F, CATEGORY);
    public static final KeyMapping ABILITY_5 = new KeyMapping("key.suitAbility5", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);

    public static final KeyMapping[] ABILITIES = {ABILITY_1, ABILITY_2, ABILITY_3, ABILITY_4, ABILITY_5};

    public static KeyMapping getAbility(int slot1To5) {
        return slot1To5 >= 1 && slot1To5 <= 5 ? ABILITIES[slot1To5 - 1] : null;
    }
}
