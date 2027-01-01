package com.fiskmods.heroes.common.command;

import com.fiskmods.heroes.common.animation.FskAnimationRegistry;
import com.fiskmods.heroes.common.config.Rule;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.event.SlowMotionHandler;
import com.fiskmods.heroes.common.fabricator.FabricatorNode;
import com.fiskmods.heroes.common.fabricator.FabricatorPlayerData;
import com.fiskmods.heroes.common.fabricator.FabricatorRegistry;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.network.ModNetworking;
import com.fiskmods.heroes.common.world.ModDimensions;
import com.fiskmods.heroes.pack.HeroPackEngine;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class ModCommands {
    private static String quoteIfNeeded(String s) {
        if (s.indexOf(':') >= 0 || s.indexOf('#') >= 0 || s.indexOf('*') >= 0 || s.indexOf(' ') >= 0) {
            return "\"" + s + "\"";
        }
        return s;
    }

    private static final SuggestionProvider<CommandSourceStack> SUIT_SUGGESTIONS_QUOTED = (ctx, builder) ->
            SharedSuggestionProvider.suggest(HeroIteration.getKeys().stream().map(ModCommands::quoteIfNeeded), builder);

    private static final SuggestionProvider<CommandSourceStack> RULE_SUGGESTIONS = (ctx, builder) -> {
        List<String> names = new ArrayList<>();
        names.add("*");
        for (String k : Rule.getAll().keySet()) {
            names.add(quoteIfNeeded(k));
        }
        return SharedSuggestionProvider.suggest(names, builder);
    };

    private static final SuggestionProvider<CommandSourceStack> FABRICATOR_NODE_SUGGESTIONS = (ctx, builder) -> {
        List<String> names = new ArrayList<>();
        names.add("*");
        for (FabricatorNode node : FabricatorRegistry.INSTANCE.getAllNodes()) {
            names.add(quoteIfNeeded(node.id));
        }
        return SharedSuggestionProvider.suggest(names, builder);
    };

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        // /suit <hero_or_iteration> [player] (supports unquoted domain:name#iteration via quotes-safe suggestions)
        dispatcher.register(Commands.literal("suit")
                .requires(src -> src.hasPermission(2))
                .then(Commands.argument("suit", StringArgumentType.string())
                        .suggests(SUIT_SUGGESTIONS_QUOTED)
                        .executes(ctx -> giveSuit(ctx.getSource(), StringArgumentType.getString(ctx, "suit"), ctx.getSource().getPlayerOrException(), true))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> giveSuit(ctx.getSource(), StringArgumentType.getString(ctx, "suit"), EntityArgument.getPlayer(ctx, "target"), true)))
                ));

        // /fiskheroes <reload|info|list|dim|rules|fabricator>
        dispatcher.register(Commands.literal("fiskheroes")
                .then(Commands.literal("reload")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> {
                            Path dir = FMLPaths.GAMEDIR.get().resolve("fiskheroes");
                            HeroPackEngine.LoadReport report = HeroPackEngine.INSTANCE.reloadAll(dir);
                            int anims = FskAnimationRegistry.INSTANCE.loadAll();
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    "Reloaded " + report.packCount() + " HeroPack(s): "
                                            + report.heroCount() + " heroes (" + report.iterationCount() + " iterations), "
                                            + report.powerCount() + " powers, " + anims + " FSK animations, "
                                            + report.errors().size() + " warning(s)."
                            ).withStyle(ChatFormatting.GREEN), true);
                            return 1;
                        }))
                .then(Commands.literal("info")
                        .executes(ctx -> {
                            HeroPackEngine.LoadReport r = HeroPackEngine.INSTANCE.getLastReport();
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    "Fisk's Superheroes 1.21.1 | Packs: " + r.packCount()
                                            + " | Heroes: " + r.heroCount()
                                            + " | Iterations: " + r.iterationCount()
                                            + " | Powers: " + r.powerCount()
                            ).withStyle(ChatFormatting.GOLD), false);
                            if (ctx.getSource().getEntity() instanceof ServerPlayer sp) {
                                HeroIteration worn = HeroTracker.iter(sp);
                                if (worn != null) {
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            "Worn Suit: " + worn.getName() + " (Tier " + worn.hero.getTier().tier
                                                    + ", Powers: " + worn.hero.getPowers().size() + ")"
                                    ).withStyle(ChatFormatting.AQUA), false);
                                }
                            }
                            return 1;
                        }))
                .then(Commands.literal("list")
                        .executes(ctx -> {
                            List<Hero> sorted = HeroRegistry.INSTANCE.getAllHeroes().stream()
                                    .filter(h -> !h.isHidden())
                                    .sorted(Comparator.comparing(Hero::getTier).thenComparing(Hero::getName))
                                    .toList();
                            StringBuilder sb = new StringBuilder("Loaded Heroes (" + sorted.size() + "): ");
                            for (int i = 0; i < sorted.size(); i++) {
                                if (i > 0) sb.append(", ");
                                sb.append(sorted.get(i).getPath());
                            }
                            ctx.getSource().sendSuccess(() -> Component.literal(sb.toString()).withStyle(ChatFormatting.YELLOW), false);
                            return sorted.size();
                        }))
                .then(Commands.literal("dim")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("overworld").executes(ctx -> tpDim(ctx.getSource(), Level.OVERWORLD)))
                        .then(Commands.literal("moon").executes(ctx -> tpDim(ctx.getSource(), ModDimensions.MOON)))
                        .then(Commands.literal("quantum_realm").executes(ctx -> tpDim(ctx.getSource(), ModDimensions.QUANTUM_REALM))))
                .then(Commands.literal("rules")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("get")
                                .then(Commands.literal("*")
                                        .executes(ctx -> getRule(ctx.getSource(), "*")))
                                .then(Commands.argument("rule", StringArgumentType.string())
                                        .suggests(RULE_SUGGESTIONS)
                                        .executes(ctx -> getRule(ctx.getSource(), StringArgumentType.getString(ctx, "rule")))))
                        .then(Commands.literal("set")
                                .then(Commands.argument("rule", StringArgumentType.string())
                                        .suggests(RULE_SUGGESTIONS)
                                        .then(Commands.argument("value", StringArgumentType.string())
                                                .executes(ctx -> setRule(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "rule"),
                                                        StringArgumentType.getString(ctx, "value"))))))
                        .then(Commands.literal("reset")
                                .then(Commands.literal("*")
                                        .executes(ctx -> resetRule(ctx.getSource(), "*")))
                                .then(Commands.argument("rule", StringArgumentType.string())
                                        .suggests(RULE_SUGGESTIONS)
                                        .executes(ctx -> resetRule(ctx.getSource(), StringArgumentType.getString(ctx, "rule"))))))
                .then(Commands.literal("fabricator")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("give")
                                .then(Commands.literal("*")
                                        .executes(ctx -> modifyFabricator(ctx.getSource(), "*", ctx.getSource().getPlayerOrException(), true))
                                        .then(Commands.argument("target", EntityArgument.player())
                                                .executes(ctx -> modifyFabricator(ctx.getSource(), "*", EntityArgument.getPlayer(ctx, "target"), true))))
                                .then(Commands.argument("node", StringArgumentType.string())
                                        .suggests(FABRICATOR_NODE_SUGGESTIONS)
                                        .executes(ctx -> modifyFabricator(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "node"),
                                                ctx.getSource().getPlayerOrException(), true))
                                        .then(Commands.argument("target", EntityArgument.player())
                                                .executes(ctx -> modifyFabricator(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "node"),
                                                        EntityArgument.getPlayer(ctx, "target"), true)))))
                        .then(Commands.literal("take")
                                .then(Commands.literal("*")
                                        .executes(ctx -> modifyFabricator(ctx.getSource(), "*", ctx.getSource().getPlayerOrException(), false))
                                        .then(Commands.argument("target", EntityArgument.player())
                                                .executes(ctx -> modifyFabricator(ctx.getSource(), "*", EntityArgument.getPlayer(ctx, "target"), false))))
                                .then(Commands.argument("node", StringArgumentType.string())
                                        .suggests(FABRICATOR_NODE_SUGGESTIONS)
                                        .executes(ctx -> modifyFabricator(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "node"),
                                                ctx.getSource().getPlayerOrException(), false))
                                        .then(Commands.argument("target", EntityArgument.player())
                                                .executes(ctx -> modifyFabricator(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "node"),
                                                        EntityArgument.getPlayer(ctx, "target"), false))))))
        );

        // /speedxp <level> [player]
        dispatcher.register(Commands.literal("speedxp")
                .requires(src -> src.hasPermission(2))
                .then(Commands.argument("level", IntegerArgumentType.integer(0, 30))
                        .executes(ctx -> setSpeedXp(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "level"), ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> setSpeedXp(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "level"), EntityArgument.getPlayer(ctx, "target"))))
                ));

        // /forceslow <factor> [player]
        dispatcher.register(Commands.literal("forceslow")
                .requires(src -> src.hasPermission(2))
                .then(Commands.argument("factor", FloatArgumentType.floatArg(-2.0F, 2.0F))
                        .executes(ctx -> forceSlow(ctx.getSource(), FloatArgumentType.getFloat(ctx, "factor"), null))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> forceSlow(ctx.getSource(),
                                        FloatArgumentType.getFloat(ctx, "factor"),
                                        EntityArgument.getPlayer(ctx, "target"))))
                ));
    }

    private static int giveSuit(CommandSourceStack source, String suitKey, ServerPlayer target, boolean equipIfEmpty) {
        HeroIteration iter = HeroIteration.lookup(suitKey);
        if (iter == null) {
            source.sendFailure(Component.literal("Suit not found: " + suitKey));
            return 0;
        }
        EquipmentSlot[] slots = HeroTracker.ARMOR_SLOTS;
        for (int i = 0; i < 4; i++) {
            ItemStack piece = iter.createArmor(i);
            if (!piece.isEmpty()) {
                if (equipIfEmpty && target.getItemBySlot(slots[i]).isEmpty()) {
                    target.setItemSlot(slots[i], piece);
                } else {
                    if (!target.getInventory().add(piece)) {
                        target.drop(piece, false);
                    }
                }
            }
        }
        source.sendSuccess(() -> Component.literal("Gave suit " + iter.getName() + " to " + target.getName().getString())
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setSpeedXp(CommandSourceStack source, int level, ServerPlayer target) {
        int clamped = Math.max(0, Math.min(30, level));
        HeroEntityData data = target.getData(ModAttachments.HERO_DATA);
        data.setByte("fiskheroes:speed_experience_level", (byte) clamped);
        data.setInt("fiskheroes:speed_experience_total", clamped * 10);
        data.setFloat("fiskheroes:speed_experience_bar", 0.0F);
        data.markDirty();
        ModNetworking.syncToTracking(target);
        source.sendSuccess(() -> Component.literal("Set speed level of " + target.getName().getString()
                + " to " + clamped + " (total XP: " + (clamped * 10) + ")")
                .withStyle(ChatFormatting.YELLOW), true);
        return 1;
    }

    private static int getRule(CommandSourceStack source, String ruleKey) {
        if ("*".equals(ruleKey) || "all".equalsIgnoreCase(ruleKey)) {
            List<Rule<?>> rules = new ArrayList<>(Rule.getAll().values());
            rules.sort(Comparator.comparing(r -> r.name));
            source.sendSuccess(() -> Component.literal("FiskHeroes Rules (" + rules.size() + "):")
                    .withStyle(ChatFormatting.DARK_GREEN), false);
            for (Rule<?> rule : rules) {
                source.sendSuccess(() -> Component.literal(rule.name + " = " + rule.get()
                        + " (default: " + rule.defaultValue + ")")
                        .withStyle(ChatFormatting.GREEN), false);
            }
            return rules.size();
        }
        Rule<?> rule = Rule.getFromName(ruleKey);
        if (rule == null) {
            source.sendFailure(Component.literal("Unknown rule: " + ruleKey));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(rule.name + " = " + rule.get()
                + " (default: " + rule.defaultValue + ")")
                .withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    private static int setRule(CommandSourceStack source, String ruleKey, String rawValue) {
        Rule<?> rule = Rule.getFromName(ruleKey);
        if (rule == null) {
            source.sendFailure(Component.literal("Unknown rule: " + ruleKey));
            return 0;
        }
        Object parsed;
        try {
            if (rule.ofType(Boolean.class)) {
                String lower = rawValue.trim().toLowerCase(Locale.ROOT);
                if ("true".equals(lower)) parsed = Boolean.TRUE;
                else if ("false".equals(lower)) parsed = Boolean.FALSE;
                else throw new IllegalArgumentException("Expected true or false");
            } else if (rule.ofType(Integer.class)) {
                parsed = Integer.parseInt(rawValue.trim());
            } else if (rule.ofType(Float.class)) {
                parsed = Float.parseFloat(rawValue.trim());
            } else if (rule.ofType(Double.class)) {
                parsed = Double.parseDouble(rawValue.trim());
            } else {
                parsed = rawValue;
            }
        } catch (Exception e) {
            source.sendFailure(Component.literal("Invalid value '" + rawValue + "' for rule " + rule.name + ": " + e.getMessage()));
            return 0;
        }
        assignRuleValue(rule, parsed);
        source.sendSuccess(() -> Component.literal("Set rule " + rule.name + " to " + rule.get())
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    @SuppressWarnings("unchecked")
    private static <T> void assignRuleValue(Rule<T> rule, Object value) {
        rule.set((T) value);
    }

    private static int resetRule(CommandSourceStack source, String ruleKey) {
        if ("*".equals(ruleKey) || "all".equalsIgnoreCase(ruleKey)) {
            Rule.resetAll();
            source.sendSuccess(() -> Component.literal("Reset all FiskHeroes rules to defaults.")
                    .withStyle(ChatFormatting.GREEN), true);
            return 1;
        }
        Rule<?> rule = Rule.getFromName(ruleKey);
        if (rule == null) {
            source.sendFailure(Component.literal("Unknown rule: " + ruleKey));
            return 0;
        }
        rule.reset();
        source.sendSuccess(() -> Component.literal("Reset rule " + rule.name + " to default (" + rule.get() + ").")
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int modifyFabricator(CommandSourceStack source, String nodeArg, ServerPlayer target, boolean give) {
        FabricatorPlayerData data = target.getData(ModAttachments.FABRICATOR_DATA);
        if ("*".equals(nodeArg)) {
            for (FabricatorNode n : FabricatorRegistry.INSTANCE.getAllNodes()) {
                FabricatorPlayerData.NodeEntry entry = data.get(n.id);
                if (give) {
                    for (FabricatorNode.CriterionInfo c : n.criteria) {
                        entry.criteria.put(c.key(), c.minSuccessCount());
                    }
                    data.setNodeUnlocked(n.id, true);
                } else {
                    entry.criteria.clear();
                    data.setNodeUnlocked(n.id, false);
                }
            }
            ModNetworking.syncFabricatorData(target);
            source.sendSuccess(() -> Component.literal((give ? "Granted" : "Revoked")
                    + " all fabricator nodes for " + target.getName().getString())
                    .withStyle(ChatFormatting.GREEN), true);
            return 1;
        }

        FabricatorNode node = FabricatorRegistry.INSTANCE.getNode(nodeArg);
        if (node == null) {
            source.sendFailure(Component.literal("Unknown fabricator node: " + nodeArg));
            return 0;
        }

        if (give) {
            unlockNodeRecursive(data, node, new HashSet<>());
        } else {
            Map<String, List<FabricatorNode>> children = new HashMap<>();
            for (FabricatorNode n : FabricatorRegistry.INSTANCE.getAllNodes()) {
                for (String req : n.requirements) {
                    children.computeIfAbsent(req, k -> new ArrayList<>()).add(n);
                }
            }
            revokeNodeRecursive(data, node, children, new HashSet<>());
        }
        ModNetworking.syncFabricatorData(target);
        source.sendSuccess(() -> Component.literal((give ? "Granted" : "Revoked")
                + " fabricator node " + node.id + " for " + target.getName().getString())
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static void unlockNodeRecursive(FabricatorPlayerData data, FabricatorNode node, Set<String> visited) {
        if (node == null || !visited.add(node.id)) return;
        for (String req : node.requirements) {
            FabricatorNode parent = FabricatorRegistry.INSTANCE.getNode(req);
            if (parent != null) {
                unlockNodeRecursive(data, parent, visited);
            }
        }
        FabricatorPlayerData.NodeEntry entry = data.get(node.id);
        for (FabricatorNode.CriterionInfo c : node.criteria) {
            entry.criteria.put(c.key(), c.minSuccessCount());
        }
        data.setNodeUnlocked(node.id, true);
    }

    private static void revokeNodeRecursive(FabricatorPlayerData data, FabricatorNode node,
                                            Map<String, List<FabricatorNode>> children, Set<String> visited) {
        if (node == null || !visited.add(node.id)) return;
        FabricatorPlayerData.NodeEntry entry = data.get(node.id);
        entry.criteria.clear();
        data.setNodeUnlocked(node.id, false);
        List<FabricatorNode> deps = children.get(node.id);
        if (deps != null) {
            for (FabricatorNode child : deps) {
                revokeNodeRecursive(data, child, children, visited);
            }
        }
    }

    private static int forceSlow(CommandSourceStack source, float factor, ServerPlayer target) {
        float targetRate;
        boolean reset;
        if (factor <= 0.0F || Math.abs(factor - 1.0F) < 0.001F) {
            targetRate = SlowMotionHandler.NORMAL_TICKRATE;
            reset = true;
        } else {
            targetRate = Mth.clamp(SlowMotionHandler.NORMAL_TICKRATE * factor, 1.0F, 40.0F);
            reset = false;
        }
        source.getServer().tickRateManager().setTickRate(targetRate);
        String msg = reset
                ? "Reset world tick rate to normal (20.0 TPS)."
                : String.format(Locale.ROOT, "Set world tick rate to %.1f TPS (factor %.2fx).", targetRate, targetRate / SlowMotionHandler.NORMAL_TICKRATE);
        if (target != null) {
            target.displayClientMessage(Component.literal(msg).withStyle(ChatFormatting.GOLD), true);
            source.sendSuccess(() -> Component.literal(msg + " (target: " + target.getName().getString() + ")")
                    .withStyle(ChatFormatting.GOLD), true);
        } else {
            source.sendSuccess(() -> Component.literal(msg).withStyle(ChatFormatting.GOLD), true);
        }
        return 1;
    }

    private static int tpDim(CommandSourceStack source, net.minecraft.resources.ResourceKey<Level> dim) {
        try {
            ServerPlayer sp = source.getPlayerOrException();
            if (ModDimensions.teleportToDimension(sp, dim)) {
                source.sendSuccess(() -> Component.literal("Teleported to " + dim.location()).withStyle(ChatFormatting.AQUA), true);
                return 1;
            }
            source.sendFailure(Component.literal("Dimension not loaded: " + dim.location()));
            return 0;
        } catch (Exception e) {
            source.sendFailure(Component.literal("Player required for dimension teleport."));
            return 0;
        }
    }
}
