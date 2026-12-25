package com.fiskmods.heroes.common.command;

import com.fiskmods.heroes.common.animation.FskAnimationRegistry;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.fabricator.FabricatorRegistry;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroRegistry;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.network.ModNetworking;
import com.fiskmods.heroes.common.world.ModDimensions;
import com.fiskmods.heroes.pack.HeroPackEngine;
import net.minecraft.world.level.Level;
import com.mojang.brigadier.CommandDispatcher;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

public class ModCommands {
    private static final SuggestionProvider<CommandSourceStack> SUIT_SUGGESTIONS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(HeroIteration.getKeys(), builder);

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        // /suit <hero_or_iteration> [player]
        dispatcher.register(Commands.literal("suit")
                .requires(src -> src.hasPermission(2))
                .then(Commands.argument("suit", StringArgumentType.string())
                        .suggests(SUIT_SUGGESTIONS)
                        .executes(ctx -> giveSuit(ctx.getSource(), StringArgumentType.getString(ctx, "suit"), ctx.getSource().getPlayerOrException(), true))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> giveSuit(ctx.getSource(), StringArgumentType.getString(ctx, "suit"), EntityArgument.getPlayer(ctx, "target"), true)))
                ));

        // /fiskheroes <reload|info|list>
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
                                    "FiskPort 1.21.1 | Packs: " + r.packCount()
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
        );

        // /speedxp <level> [player]
        dispatcher.register(Commands.literal("speedxp")
                .requires(src -> src.hasPermission(2))
                .then(Commands.argument("level", IntegerArgumentType.integer(0, 30))
                        .executes(ctx -> setSpeedXp(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "level"), ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> setSpeedXp(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "level"), EntityArgument.getPlayer(ctx, "target"))))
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
        HeroEntityData data = target.getData(ModAttachments.HERO_DATA);
        data.setByte("fiskheroes:speed_experience_level", (byte) level);
        ModNetworking.syncToTracking(target);
        source.sendSuccess(() -> Component.literal("Set speed level of " + target.getName().getString() + " to " + level)
                .withStyle(ChatFormatting.YELLOW), true);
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
