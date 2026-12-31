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

    private static final String[] COLOR_BY_WOOL_META = {
            "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
            "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"
    };
    private static final String[] DYE_BY_META = {
            "black_dye", "red_dye", "green_dye", "cocoa_beans", "lapis_lazuli", "purple_dye",
            "cyan_dye", "light_gray_dye", "gray_dye", "pink_dye", "lime_dye", "yellow_dye",
            "light_blue_dye", "magenta_dye", "orange_dye", "bone_meal"
    };

    /**
     * Resolves a FiskHeroes 1.7.10/1.21.1 ingredient key (handling `@metadata` legacy suffix) to a 1.21.1 Item.
     */
    public static String mapLegacyItemId(String rawKey) {
        if (rawKey == null || rawKey.isEmpty()) return "";
        String base = rawKey;
        int meta = -1;
        int at = rawKey.indexOf('@');
        if (at >= 0) {
            base = rawKey.substring(0, at);
            try {
                meta = Integer.parseInt(rawKey.substring(at + 1).trim());
            } catch (NumberFormatException ignored) {
                meta = -1;
            }
        }
        if (!base.contains(":")) {
            base = "minecraft:" + base;
        }
        String color = (meta >= 0 && meta < 16) ? COLOR_BY_WOOL_META[meta] : "white";
        return switch (base) {
            case "minecraft:dye" -> (meta >= 0 && meta < 16) ? "minecraft:" + DYE_BY_META[meta] : "minecraft:black_dye";
            case "minecraft:wool" -> "minecraft:" + color + "_wool";
            case "minecraft:stained_hardened_clay" -> meta >= 0 ? "minecraft:" + color + "_terracotta" : "minecraft:terracotta";
            case "minecraft:hardened_clay" -> "minecraft:terracotta";
            case "minecraft:stained_glass" -> "minecraft:" + color + "_stained_glass";
            case "minecraft:stained_glass_pane" -> "minecraft:" + color + "_stained_glass_pane";
            case "minecraft:carpet" -> "minecraft:" + color + "_carpet";
            case "minecraft:coal" -> meta == 1 ? "minecraft:charcoal" : "minecraft:coal";
            case "minecraft:skull" -> switch (meta) {
                case 0 -> "minecraft:skeleton_skull";
                case 1 -> "minecraft:wither_skeleton_skull";
                case 2 -> "minecraft:zombie_head";
                case 3 -> "minecraft:player_head";
                case 4 -> "minecraft:creeper_head";
                case 5 -> "minecraft:dragon_head";
                default -> "minecraft:wither_skeleton_skull";
            };
            case "minecraft:fish" -> switch (meta) {
                case 1 -> "minecraft:salmon";
                case 2 -> "minecraft:tropical_fish";
                case 3 -> "minecraft:pufferfish";
                default -> "minecraft:cod";
            };
            case "minecraft:log" -> switch (meta) {
                case 1 -> "minecraft:spruce_log";
                case 2 -> "minecraft:birch_log";
                case 3 -> "minecraft:jungle_log";
                default -> "minecraft:oak_log";
            };
            case "minecraft:log2" -> meta == 1 ? "minecraft:dark_oak_log" : "minecraft:acacia_log";
            case "minecraft:planks" -> switch (meta) {
                case 1 -> "minecraft:spruce_planks";
                case 2 -> "minecraft:birch_planks";
                case 3 -> "minecraft:jungle_planks";
                case 4 -> "minecraft:acacia_planks";
                case 5 -> "minecraft:dark_oak_planks";
                default -> "minecraft:oak_planks";
            };
            case "minecraft:stone" -> switch (meta) {
                case 1 -> "minecraft:granite";
                case 2 -> "minecraft:polished_granite";
                case 3 -> "minecraft:diorite";
                case 4 -> "minecraft:polished_diorite";
                case 5 -> "minecraft:andesite";
                case 6 -> "minecraft:polished_andesite";
                default -> "minecraft:stone";
            };
            case "minecraft:sand" -> meta == 1 ? "minecraft:red_sand" : "minecraft:sand";
            case "minecraft:quartz_block" -> switch (meta) {
                case 1 -> "minecraft:chiseled_quartz_block";
                case 2 -> "minecraft:quartz_pillar";
                default -> "minecraft:quartz_block";
            };
            case "minecraft:sapling" -> switch (meta) {
                case 1 -> "minecraft:spruce_sapling";
                case 2 -> "minecraft:birch_sapling";
                case 3 -> "minecraft:jungle_sapling";
                case 4 -> "minecraft:acacia_sapling";
                case 5 -> "minecraft:dark_oak_sapling";
                default -> "minecraft:oak_sapling";
            };
            case "minecraft:leaves" -> switch (meta) {
                case 1 -> "minecraft:spruce_leaves";
                case 2 -> "minecraft:birch_leaves";
                case 3 -> "minecraft:jungle_leaves";
                default -> "minecraft:oak_leaves";
            };
            case "minecraft:quartz_ore" -> "minecraft:nether_quartz_ore";
            case "minecraft:speckled_melon" -> "minecraft:glistering_melon_slice";
            case "minecraft:reeds" -> "minecraft:sugar_cane";
            case "minecraft:netherbrick" -> "minecraft:nether_brick";
            case "minecraft:golden_rail" -> "minecraft:powered_rail";
            case "minecraft:snow_layer" -> "minecraft:snow";
            case "minecraft:melon" -> "minecraft:melon_slice";
            case "minecraft:web" -> "minecraft:cobweb";
            case "minecraft:stone_slab" -> "minecraft:smooth_stone_slab";
            case "minecraft:record_13" -> "minecraft:music_disc_13";
            default -> base;
        };
    }

    public static Item resolveItem(String rawKey) {
        if (rawKey == null || rawKey.isEmpty()) return Items.AIR;
        String clean = mapLegacyItemId(rawKey);
        ResourceLocation rl = ResourceLocation.tryParse(clean.contains(":") ? clean : "minecraft:" + clean);
        if (rl == null) return Items.AIR;
        return BuiltInRegistries.ITEM.get(rl);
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
