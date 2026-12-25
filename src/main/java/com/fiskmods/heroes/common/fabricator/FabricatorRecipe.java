package com.fiskmods.heroes.common.fabricator;

import com.fiskmods.heroes.FiskHeroes;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public class FabricatorRecipe {
    public final String heroId;
    public final boolean isCosmic;
    private final Map<String, Integer> items;

    public FabricatorRecipe(String heroId, boolean isCosmic, Map<String, Integer> items) {
        this.heroId = FiskHeroes.namespace(heroId);
        this.isCosmic = isCosmic;
        this.items = Collections.unmodifiableMap(new LinkedHashMap<>(items));
    }

    public Map<String, Integer> getItems() {
        return items;
    }

    /**
     * Resolves a FiskHeroes 1.7.10/1.21.1 ingredient key (handling `@metadata` legacy suffix) to a 1.21.1 Item.
     */
    public static Item resolveItem(String rawKey) {
        if (rawKey == null || rawKey.isEmpty()) return Items.AIR;
        String clean = rawKey;
        int at = clean.indexOf('@');
        if (at >= 0) {
            clean = clean.substring(0, at);
        }
        // Handle 1.7.10 vanilla item name changes to 1.21.1
        clean = switch (clean) {
            case "minecraft:dye" -> "minecraft:black_dye";
            case "minecraft:wool" -> "minecraft:white_wool";
            case "minecraft:stained_hardened_clay" -> "minecraft:terracotta";
            case "minecraft:hardened_clay" -> "minecraft:terracotta";
            case "minecraft:quartz_ore" -> "minecraft:nether_quartz_ore";
            case "minecraft:speckled_melon" -> "minecraft:glistering_melon_slice";
            case "minecraft:reeds" -> "minecraft:sugar_cane";
            case "minecraft:netherbrick" -> "minecraft:nether_brick";
            case "minecraft:redstone_lamp" -> "minecraft:redstone_lamp";
            case "minecraft:golden_rail" -> "minecraft:powered_rail";
            case "minecraft:snow_layer" -> "minecraft:snow";
            case "minecraft:melon" -> "minecraft:melon_slice";
            case "minecraft:web" -> "minecraft:cobweb";
            case "minecraft:skull" -> "minecraft:wither_skeleton_skull";
            case "minecraft:fish" -> "minecraft:cod";
            case "minecraft:stone_slab" -> "minecraft:smooth_stone_slab";
            case "minecraft:planks" -> "minecraft:oak_planks";
            case "minecraft:log" -> "minecraft:oak_log";
            case "minecraft:sapling" -> "minecraft:oak_sapling";
            case "minecraft:leaves" -> "minecraft:oak_leaves";
            case "minecraft:stained_glass" -> "minecraft:white_stained_glass";
            case "minecraft:stained_glass_pane" -> "minecraft:white_stained_glass_pane";
            case "minecraft:record_13" -> "minecraft:music_disc_13";
            default -> clean;
        };
        ResourceLocation rl = ResourceLocation.tryParse(clean.contains(":") ? clean : "minecraft:" + clean);
        if (rl == null) return Items.AIR;
        Item item = BuiltInRegistries.ITEM.get(rl);
        return item;
    }

    public static boolean matchesKey(ItemStack stack, String rawKey) {
        if (stack == null || stack.isEmpty()) return false;
        Item target = resolveItem(rawKey);
        return target != Items.AIR && stack.is(target);
    }

    public static FabricatorRecipe parse(String heroId, String rawJson) {
        JsonObject root = JsonParser.parseString(rawJson).getAsJsonObject();
        boolean cosmic = root.has("isCosmic") && root.get("isCosmic").isJsonPrimitive() && root.get("isCosmic").getAsBoolean();
        Map<String, Integer> items = new LinkedHashMap<>();
        if (root.has("items") && root.get("items").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("items").entrySet()) {
                if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) {
                    items.put(e.getKey(), Math.max(1, e.getValue().getAsInt()));
                }
            }
        }
        return new FabricatorRecipe(heroId, cosmic, items);
    }
}
