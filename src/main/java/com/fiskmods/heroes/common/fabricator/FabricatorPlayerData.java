package com.fiskmods.heroes.common.fabricator;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.util.INBTSerializable;

import java.util.*;
import java.util.stream.Stream;

public class FabricatorPlayerData implements INBTSerializable<CompoundTag> {
    private final Map<String, NodeEntry> entries = new HashMap<>();
    private final Set<String> unlockedSuits = new HashSet<>();
    private int maxTier;

    public NodeEntry get(String nodeId) {
        String key = FiskHeroes.namespace(nodeId);
        return entries.computeIfAbsent(key, NodeEntry::new);
    }

    public void ensureAutoUnlocks() {
        for (FabricatorNode node : FabricatorRegistry.INSTANCE.getAllNodes()) {
            if (node.autoUnlock) {
                NodeEntry e = get(node.id);
                if (!e.unlocked) {
                    e.unlocked = true;
                    Hero suit = node.getSuit();
                    if (suit != null) unlockedSuits.add(suit.getName());
                }
            }
        }
        recalculateMaxTier();
    }

    public boolean isUnlocked(String nodeId) {
        FabricatorNode node = FabricatorRegistry.INSTANCE.getNode(nodeId);
        if (node != null && node.autoUnlock) return true;
        NodeEntry e = entries.get(FiskHeroes.namespace(nodeId));
        return e != null && e.unlocked;
    }

    public boolean isSuitUnlocked(Hero hero) {
        if (hero == null) return false;
        return unlockedSuits.contains(hero.getName());
    }

    public Set<String> getUnlockedSuitIds() {
        return Collections.unmodifiableSet(unlockedSuits);
    }

    public Stream<Hero> getUnlockedSuits() {
        return unlockedSuits.stream().map(HeroRegistry.INSTANCE::getHero).filter(Objects::nonNull);
    }

    public int getMaxTier() {
        return maxTier;
    }

    public void recalculateMaxTier() {
        maxTier = getUnlockedSuits()
                .mapToInt(h -> h.getTier() != null ? h.getTier().tier : 0)
                .max()
                .orElse(0);
    }

    public boolean isOpen(FabricatorNode node) {
        if (node == null) return false;
        for (String req : node.requirements) {
            if (!isUnlocked(req)) return false;
        }
        return true;
    }

    public boolean isCriterionMet(Player player, FabricatorNode node, FabricatorNode.CriterionInfo crit) {
        if (player != null && player.isCreative()) return true;
        NodeEntry e = get(node.id);
        if (e.getSuccessCount(crit.key()) >= crit.minSuccessCount()) return true;
        // Evaluate suit_tier criteria live from maxTier
        if ("fiskheroes:suit_tier".equals(crit.trigger())) {
            int requiredTier = switch (node.id) {
                case "fiskheroes:tier2_3" -> 1;
                case "fiskheroes:tier4_5" -> 3;
                case "fiskheroes:tier6_7" -> 5;
                case "fiskheroes:tier8_9" -> 7;
                case "fiskheroes:tier10" -> 9;
                default -> 1;
            };
            return maxTier >= requiredTier;
        }
        return false;
    }

    public boolean areAllCriteriaMet(Player player, FabricatorNode node) {
        if (player != null && player.isCreative()) return true;
        for (FabricatorNode.CriterionInfo c : node.criteria) {
            if (!isCriterionMet(player, node, c)) return false;
        }
        return true;
    }

    public static int[] snapshotPlayerPrices(Player player) {
        FabricatorPriceType[] values = FabricatorPriceType.values();
        int[] out = new int[values.length];
        if (player == null || player.isCreative()) {
            Arrays.fill(out, Integer.MAX_VALUE);
            return out;
        }
        for (int i = 0; i < values.length; i++) {
            out[i] = values[i].get(player);
        }
        return out;
    }

    public boolean canUnlock(Player player, FabricatorNode node) {
        if (node == null || isUnlocked(node.id) || !isOpen(node)) return false;
        if (player != null && !player.isCreative()) {
            for (FabricatorPriceType type : FabricatorPriceType.values()) {
                int cost = node.getPriceRequirement(type);
                if (cost > 0 && type.get(player) < cost) {
                    return false;
                }
            }
            if (!areAllCriteriaMet(player, node)) return false;
        }
        return true;
    }

    public boolean canUnlock(Player player, FabricatorNode node, int[] playerPrices) {
        if (node == null || isUnlocked(node.id) || !isOpen(node)) return false;
        boolean checkPrices = (player != null && !player.isCreative()) || (player == null && playerPrices != null);
        if (checkPrices) {
            FabricatorPriceType[] values = FabricatorPriceType.values();
            for (int i = 0; i < values.length; i++) {
                int cost = node.getPriceRequirement(values[i]);
                if (cost > 0 && (playerPrices == null || i >= playerPrices.length || playerPrices[i] < cost)) {
                    return false;
                }
            }
        }
        if (player != null && !player.isCreative() && !areAllCriteriaMet(player, node)) {
            return false;
        }
        return true;
    }

    public boolean unlock(Player player, FabricatorNode node) {
        if (!canUnlock(player, node)) return false;
        if (player != null && !player.isCreative()) {
            for (FabricatorPriceType type : FabricatorPriceType.values()) {
                int cost = node.getPriceRequirement(type);
                if (cost > 0) {
                    type.consume(player, cost);
                }
            }
        }
        NodeEntry e = get(node.id);
        e.unlocked = true;
        Hero suit = node.getSuit();
        if (suit != null) {
            unlockedSuits.add(suit.getName());
        }
        recalculateMaxTier();
        return true;
    }

    public void setNodeUnlocked(String nodeId, boolean unlocked) {
        NodeEntry e = get(nodeId);
        e.unlocked = unlocked;
        FabricatorNode node = FabricatorRegistry.INSTANCE.getNode(nodeId);
        if (node != null && node.getSuit() != null) {
            if (unlocked) unlockedSuits.add(node.getSuit().getName());
            else unlockedSuits.remove(node.getSuit().getName());
        }
        recalculateMaxTier();
    }

    public CompoundTag toTag() {
        CompoundTag root = new CompoundTag();
        CompoundTag nodesTag = new CompoundTag();
        for (NodeEntry e : entries.values()) {
            CompoundTag n = new CompoundTag();
            n.putBoolean("Unlocked", e.unlocked);
            CompoundTag crit = new CompoundTag();
            e.criteria.forEach(crit::putInt);
            n.put("Criteria", crit);
            nodesTag.put(e.nodeId, n);
        }
        root.put("Nodes", nodesTag);
        return root;
    }

    public void fromTag(CompoundTag root) {
        entries.clear();
        unlockedSuits.clear();
        CompoundTag nodesTag = root.getCompound("Nodes");
        for (String key : nodesTag.getAllKeys()) {
            CompoundTag n = nodesTag.getCompound(key);
            NodeEntry e = new NodeEntry(key, n.getBoolean("Unlocked"));
            if (n.contains("Criteria", 10)) {
                CompoundTag crit = n.getCompound("Criteria");
                for (String ck : crit.getAllKeys()) {
                    e.criteria.put(ck, crit.getInt(ck));
                }
            }
            entries.put(key, e);
            if (e.unlocked) {
                FabricatorNode node = FabricatorRegistry.INSTANCE.getNode(key);
                if (node != null && node.getSuit() != null) {
                    unlockedSuits.add(node.getSuit().getName());
                }
            }
        }
        recalculateMaxTier();
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        return toTag();
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
        fromTag(nbt);
    }

    public static class NodeEntry {
        public final String nodeId;
        public final Map<String, Integer> criteria = new HashMap<>();
        public boolean unlocked;

        public NodeEntry(String nodeId) {
            this(nodeId, false);
        }

        public NodeEntry(String nodeId, boolean unlocked) {
            this.nodeId = nodeId;
            this.unlocked = unlocked;
        }

        public int getSuccessCount(String key) {
            return criteria.getOrDefault(key, 0);
        }
    }
}
