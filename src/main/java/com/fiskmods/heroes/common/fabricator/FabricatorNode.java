package com.fiskmods.heroes.common.fabricator;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.*;

public class FabricatorNode implements Comparable<FabricatorNode> {
    public final String id;
    public final String suitName;
    public final String nameKey;
    public final String descriptionKey;
    public final NodeIconData icon;
    public final boolean hideUntilAvailable;
    public final boolean autoUnlock;
    public final boolean isLevelable;
    public final Set<String> requirements;
    public final Map<FabricatorPriceType, Integer> prices;
    public final List<CriterionInfo> criteria;

    private Hero resolvedSuit;
    private boolean suitResolved;
    private boolean defaultPriceApplied;

    public FabricatorNode(
            String id,
            String suitName,
            String nameKey,
            String descriptionKey,
            NodeIconData icon,
            boolean hideUntilAvailable,
            boolean autoUnlock,
            boolean isLevelable,
            Set<String> requirements,
            Map<FabricatorPriceType, Integer> prices,
            List<CriterionInfo> criteria
    ) {
        this.id = FiskHeroes.namespace(id);
        this.suitName = suitName != null ? FiskHeroes.namespace(suitName) : null;
        this.nameKey = nameKey;
        this.descriptionKey = descriptionKey;
        this.icon = icon;
        this.hideUntilAvailable = hideUntilAvailable;
        this.autoUnlock = autoUnlock;
        this.isLevelable = isLevelable;
        this.requirements = Collections.unmodifiableSet(new TreeSet<>(requirements));
        this.prices = new EnumMap<>(FabricatorPriceType.class);
        if (prices != null) {
            this.prices.putAll(prices);
        }
        this.criteria = Collections.unmodifiableList(new ArrayList<>(criteria));
    }

    public Hero getSuit() {
        if (!suitResolved) {
            suitResolved = true;
            if (suitName != null && !suitName.isEmpty()) {
                resolvedSuit = HeroRegistry.INSTANCE.getHero(suitName);
            }
            applyDefaultSuitPrices();
        }
        return resolvedSuit;
    }

    private void applyDefaultSuitPrices() {
        if (defaultPriceApplied || resolvedSuit == null) return;
        defaultPriceApplied = true;
        boolean hasAny = false;
        for (FabricatorPriceType t : FabricatorPriceType.values()) {
            if (prices.getOrDefault(t, 0) > 0) {
                hasAny = true;
                break;
            }
        }
        if (!hasAny) {
            int tier = resolvedSuit.getTier() != null ? resolvedSuit.getTier().tier : 1;
            int group = Math.max(0, Math.min(5, tier / 2));
            int[][] defaults = {{1, 10}, {1, 10}, {2, 15}, {3, 15}, {4, 20}, {5, 30}};
            prices.put(FabricatorPriceType.IRID_GOLD, defaults[group][0]);
            prices.put(FabricatorPriceType.XP_LEVELS, defaults[group][1]);
        }
    }

    public int getPriceRequirement(FabricatorPriceType type) {
        getSuit(); // ensure default suit prices are applied
        return prices.getOrDefault(type, 0);
    }

    public boolean hasAnyPrice() {
        for (FabricatorPriceType t : FabricatorPriceType.values()) {
            if (getPriceRequirement(t) > 0) return true;
        }
        return false;
    }

    public Component getDisplayName() {
        Hero suit = getSuit();
        if (suit != null) {
            return Component.translatable(suit.getLocalizedName());
        }
        if (nameKey != null && !nameKey.isEmpty()) {
            return nameKey.contains(".") ? Component.translatable(nameKey) : Component.literal(nameKey);
        }
        return Component.literal(id);
    }

    public String getName() {
        return id;
    }

    public String getLocalizedName() {
        Hero suit = getSuit();
        if (suit != null) {
            return HeroIteration.formatHero(suit.getDefault());
        }
        return getDisplayName().getString();
    }

    public Component getDescription() {
        if (descriptionKey != null && !descriptionKey.isEmpty()) {
            return descriptionKey.contains(".") ? Component.translatable(descriptionKey) : Component.literal(descriptionKey);
        }
        return null;
    }

    public ItemStack getDisplayIconStack() {
        Hero suit = getSuit();
        if (suit != null) {
            return suit.getDefault().createArmor(suit.getCorePieceOfSet());
        }
        if (icon != null && icon.itemId != null && !icon.itemId.isEmpty()) {
            Item item = FabricatorRecipe.resolveItem(icon.itemId);
            if (item != Items.AIR) {
                return new ItemStack(item);
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public int compareTo(FabricatorNode o) {
        return this.id.compareTo(o.id);
    }

    public static FabricatorNode parse(String nodeId, String rawJson) {
        JsonObject root = JsonParser.parseString(rawJson).getAsJsonObject();
        String suit = getString(root, "suit", null);
        String nameKey = getString(root, "name", null);
        String descKey = null;
        NodeIconData icon = null;
        boolean hide = false;
        boolean unlock = root.has("autoUnlock") && root.get("autoUnlock").isJsonPrimitive() && root.get("autoUnlock").getAsBoolean();
        boolean levelable = false;

        if (root.has("display") && root.get("display").isJsonObject()) {
            JsonObject disp = root.getAsJsonObject("display");
            if (disp.has("name")) nameKey = readTextKey(disp.get("name"));
            if (disp.has("description")) descKey = readTextKey(disp.get("description"));
            if (disp.has("icon") && disp.get("icon").isJsonObject()) {
                JsonObject ic = disp.getAsJsonObject("icon");
                String itemId = getString(ic, "item", null);
                String texStr = getString(ic, "texture", null);
                String text = getString(ic, "text", null);
                ResourceLocation tex = texStr != null ? ResourceLocation.tryParse(FiskHeroes.namespace(texStr)) : null;
                icon = new NodeIconData(itemId, tex, text);
            }
            if (disp.has("hideUntilAvailable") && disp.get("hideUntilAvailable").isJsonPrimitive()) {
                hide = disp.get("hideUntilAvailable").getAsBoolean();
            }
            if (disp.has("isLevelable") && disp.get("isLevelable").isJsonPrimitive()) {
                levelable = disp.get("isLevelable").getAsBoolean();
            }
        }

        Set<String> reqs = new TreeSet<>();
        if (root.has("requirements") && root.get("requirements").isJsonArray()) {
            for (JsonElement e : root.getAsJsonArray("requirements")) {
                if (e.isJsonPrimitive()) {
                    reqs.add(FiskHeroes.namespace(e.getAsString()));
                }
            }
        }

        Map<FabricatorPriceType, Integer> prices = new EnumMap<>(FabricatorPriceType.class);
        if (root.has("price") && root.get("price").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("price").entrySet()) {
                if (!e.getValue().isJsonPrimitive() || !e.getValue().getAsJsonPrimitive().isNumber()) continue;
                try {
                    FabricatorPriceType type = FabricatorPriceType.valueOf(e.getKey().toUpperCase(Locale.ROOT));
                    prices.put(type, Math.max(0, e.getValue().getAsInt()));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }

        List<CriterionInfo> criteria = new ArrayList<>();
        if (root.has("criteria") && root.get("criteria").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("criteria").entrySet()) {
                if (!e.getValue().isJsonObject()) continue;
                JsonObject c = e.getValue().getAsJsonObject();
                String trigger = getString(c, "trigger", "");
                String cDesc = c.has("description") ? readTextKey(c.get("description")) : "";
                boolean ignoreReqs = c.has("ignoreRequirements") && c.get("ignoreRequirements").isJsonPrimitive() && c.get("ignoreRequirements").getAsBoolean();
                int minCount = c.has("minSuccessCount") && c.get("minSuccessCount").isJsonPrimitive() ? Math.max(1, c.get("minSuccessCount").getAsInt()) : 1;
                JsonObject cond = c.has("condition") && c.get("condition").isJsonObject()
                        ? c.getAsJsonObject("condition").deepCopy()
                        : null;
                criteria.add(new CriterionInfo(e.getKey(), trigger, cDesc, ignoreReqs, minCount, cond));
            }
        }

        return new FabricatorNode(nodeId, suit, nameKey, descKey, icon, hide, unlock, levelable, reqs, prices, criteria);
    }

    private static String getString(JsonObject obj, String key, String def) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsString() : def;
    }

    private static String readTextKey(JsonElement el) {
        if (el.isJsonPrimitive()) return el.getAsString();
        if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            if (o.has("translate") && o.get("translate").isJsonPrimitive()) return o.get("translate").getAsString();
            if (o.has("text") && o.get("text").isJsonPrimitive()) return o.get("text").getAsString();
        }
        return null;
    }

    public record NodeIconData(String itemId, ResourceLocation texture, String text) {
    }

    public record CriterionInfo(
            String key,
            String trigger,
            String descriptionKey,
            boolean ignoreRequirements,
            int minSuccessCount,
            JsonObject conditionJson
    ) {
        public CriterionInfo(String key, String trigger, String descriptionKey, boolean ignoreRequirements, int minSuccessCount) {
            this(key, trigger, descriptionKey, ignoreRequirements, minSuccessCount, null);
        }

        public Component getDescription() {
            if (descriptionKey != null && !descriptionKey.isEmpty()) {
                return descriptionKey.contains(".") ? Component.translatable(descriptionKey) : Component.literal(descriptionKey);
            }
            return Component.literal(key);
        }
    }
}
