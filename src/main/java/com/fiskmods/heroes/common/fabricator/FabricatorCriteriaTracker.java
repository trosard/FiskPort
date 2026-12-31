package com.fiskmods.heroes.common.fabricator;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.block.ModBlocks;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.network.ModNetworking;
import com.fiskmods.heroes.common.world.ModDimensions;
import com.fiskmods.heroes.pack.js.JSExecutor;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import javax.script.Bindings;
import javax.script.CompiledScript;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks all survival unlock criteria for Fabricator nodes across the built-in pack and
 * external HeroPacks. Supports both structured JSON checks and compiled Nashorn JS expressions
 * with full 1.7.10 -> 1.21.1 compatibility proxies.
 */
public class FabricatorCriteriaTracker {
    private static final String TRIGGER_ITEM_CRAFTED = "fiskheroes:item_crafted";
    private static final String TRIGGER_ITEM_SMELTED = "fiskheroes:item_smelted";
    private static final String TRIGGER_ITEM_CONSUMED = "fiskheroes:item_consumed_by_player";
    private static final String TRIGGER_BLOCK_BROKEN = "fiskheroes:block_broken_by_player";
    private static final String TRIGGER_ENTITY_HURT = "fiskheroes:entity_hurt_by_player";
    private static final String TRIGGER_ENTITY_KILLED = "fiskheroes:entity_killed_by_player";
    private static final String TRIGGER_PLAYER_KILLED = "fiskheroes:player_killed";
    private static final String TRIGGER_LOCATION = "fiskheroes:location";
    private static final String TRIGGER_TICK = "fiskheroes:tick";
    private static final String TRIGGER_ACHIEVEMENT = "fiskheroes:achievement";

    private static final Map<String, String> LEGACY_ENTITY_NAMES = Map.ofEntries(
            Map.entry("minecraft:creeper", "Creeper"),
            Map.entry("minecraft:skeleton", "Skeleton"),
            Map.entry("minecraft:spider", "Spider"),
            Map.entry("minecraft:zombie", "Zombie"),
            Map.entry("minecraft:ghast", "Ghast"),
            Map.entry("minecraft:zombified_piglin", "PigZombie"),
            Map.entry("minecraft:enderman", "Enderman"),
            Map.entry("minecraft:cave_spider", "CaveSpider"),
            Map.entry("minecraft:blaze", "Blaze"),
            Map.entry("minecraft:pig", "Pig"),
            Map.entry("minecraft:villager", "Villager"),
            Map.entry("minecraft:wither", "WitherBoss"),
            Map.entry("minecraft:ender_dragon", "EnderDragon"),
            Map.entry("fiskheroes:creetle", "fiskheroes.Creetle")
    );

    private static volatile boolean cacheBuilt = false;
    private static volatile int cachedNodeCount = -1;
    private static volatile Map<String, List<CompiledCriterion>> byTrigger = Collections.emptyMap();

    private static final Map<String, CompiledEntry> SCRIPT_CACHE = new ConcurrentHashMap<>();

    private record CompiledEntry(CompiledScript script, boolean broken) {}

    private record CompiledCriterion(
            FabricatorNode node,
            FabricatorNode.CriterionInfo info,
            Map<String, String> variableBindings,
            String checkExpr,
            String cacheKey
    ) {}

    public static void clearCache() {
        cacheBuilt = false;
        cachedNodeCount = -1;
        byTrigger = Collections.emptyMap();
        SCRIPT_CACHE.clear();
    }

    private static List<CompiledCriterion> getCriteriaForTrigger(String trigger) {
        int currentCount = FabricatorRegistry.INSTANCE.nodeCount();
        if (!cacheBuilt || currentCount != cachedNodeCount) {
            synchronized (FabricatorCriteriaTracker.class) {
                currentCount = FabricatorRegistry.INSTANCE.nodeCount();
                if (!cacheBuilt || currentCount != cachedNodeCount) {
                    Collection<FabricatorNode> nodes = FabricatorRegistry.INSTANCE.getAllNodes();
                    Map<String, List<CompiledCriterion>> rebuilt = new HashMap<>();
                    for (FabricatorNode node : nodes) {
                        if (node.autoUnlock) continue;
                        for (FabricatorNode.CriterionInfo info : node.criteria) {
                            String trig = info.trigger();
                            if (trig == null || trig.isEmpty()) continue;
                            String normTrig = FiskHeroes.namespace(trig.toLowerCase(Locale.ROOT));
                            Map<String, String> vars = new LinkedHashMap<>();
                            String check = null;
                            JsonObject cond = info.conditionJson();
                            if (cond != null) {
                                if (cond.has("variables") && cond.get("variables").isJsonObject()) {
                                    for (Map.Entry<String, JsonElement> e : cond.getAsJsonObject("variables").entrySet()) {
                                        if (e.getValue().isJsonPrimitive()) {
                                            vars.put(e.getKey(), e.getValue().getAsString().toUpperCase(Locale.ROOT));
                                        }
                                    }
                                }
                                if (cond.has("check") && cond.get("check").isJsonPrimitive()) {
                                    check = cond.get("check").getAsString();
                                }
                            }
                            String key = node.id + "|" + info.key();
                            rebuilt.computeIfAbsent(normTrig, k -> new ArrayList<>())
                                    .add(new CompiledCriterion(node, info, vars, check, key));
                        }
                    }
                    byTrigger = rebuilt;
                    cachedNodeCount = currentCount;
                    cacheBuilt = true;
                }
            }
        }
        return byTrigger.getOrDefault(trigger, Collections.emptyList());
    }

    @SubscribeEvent
    public void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.isCreative()) return;
        ItemStack stack = event.getCrafting();
        if (stack.isEmpty()) return;
        List<CompiledCriterion> list = getCriteriaForTrigger(TRIGGER_ITEM_CRAFTED);
        if (list.isEmpty()) return;
        evaluateBatch(sp, list, Map.of(
                "ITEM_BEING_CRAFTED", new CriterionItem(stack),
                "PLAYER_CRAFTING", new CriterionEntity(sp)
        ), Math.max(1, stack.getCount()));
    }

    @SubscribeEvent
    public void onItemSmelted(PlayerEvent.ItemSmeltedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.isCreative()) return;
        ItemStack stack = event.getSmelting();
        if (stack.isEmpty()) return;
        List<CompiledCriterion> list = getCriteriaForTrigger(TRIGGER_ITEM_SMELTED);
        if (list.isEmpty()) return;
        evaluateBatch(sp, list, Map.of(
                "ITEM_BEING_SMELTED", new CriterionItem(stack),
                "PLAYER_SMELTING", new CriterionEntity(sp)
        ), Math.max(1, stack.getCount()));
    }

    @SubscribeEvent
    public void onItemConsumed(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.isCreative()) return;
        ItemStack stack = event.getItem();
        if (stack.isEmpty()) return;
        List<CompiledCriterion> list = getCriteriaForTrigger(TRIGGER_ITEM_CONSUMED);
        if (list.isEmpty()) return;
        evaluateBatch(sp, list, Map.of(
                "ITEM_BEING_CONSUMED", new CriterionItem(stack),
                "PLAYER_CONSUMING", new CriterionEntity(sp)
        ));
    }

    @SubscribeEvent
    public void onBlockBroken(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer sp) || sp.isCreative()) return;
        List<CompiledCriterion> list = getCriteriaForTrigger(TRIGGER_BLOCK_BROKEN);
        if (list.isEmpty()) return;
        Level level = sp.level();
        BlockPos pos = event.getPos();
        BlockState state = event.getState();
        evaluateBatch(sp, list, Map.of(
                "BLOCK_BEING_BROKEN", new CriterionBlock(level, pos, state),
                "PLAYER_BREAKING", new CriterionEntity(sp)
        ));
    }

    @SubscribeEvent
    public void onLivingDamagePost(LivingDamageEvent.Post event) {
        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof ServerPlayer sp) || sp.isCreative()) return;
        List<CompiledCriterion> list = getCriteriaForTrigger(TRIGGER_ENTITY_HURT);
        if (list.isEmpty()) return;
        LivingEntity victim = event.getEntity();
        evaluateBatch(sp, list, Map.of(
                "PLAYER_ATTACKING", new CriterionEntity(sp),
                "ENTITY_HURT", new CriterionEntity(victim),
                "DAMAGE_SOURCE", new CriterionDamageSource(source)
        ));
    }

    @SubscribeEvent
    public void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        DamageSource source = event.getSource();

        // Player killed a mob/entity
        if (source.getEntity() instanceof ServerPlayer killer && !killer.isCreative()) {
            List<CompiledCriterion> list = getCriteriaForTrigger(TRIGGER_ENTITY_KILLED);
            if (!list.isEmpty()) {
                evaluateBatch(killer, list, Map.of(
                        "ENTITY_KILLED", new CriterionEntity(victim),
                        "PLAYER_KILLING", new CriterionEntity(killer),
                        "DAMAGE_SOURCE", new CriterionDamageSource(source)
                ));
            }
        }

        // Player was killed (e.g. explosion death)
        if (victim instanceof ServerPlayer killed && !killed.isCreative()) {
            List<CompiledCriterion> list = getCriteriaForTrigger(TRIGGER_PLAYER_KILLED);
            if (!list.isEmpty()) {
                evaluateBatch(killed, list, Map.of(
                        "PLAYER_KILLED", new CriterionEntity(killed),
                        "DAMAGE_SOURCE", new CriterionDamageSource(source)
                ));
            }
        }
    }

    @SubscribeEvent
    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.isCreative()) return;

        CriterionEntity playerProxy = null;
        boolean isTwentyTick = (sp.tickCount % 20 == 0);
        if (isTwentyTick) {
            List<CompiledCriterion> locList = getCriteriaForTrigger(TRIGGER_LOCATION);
            if (!locList.isEmpty()) {
                playerProxy = new CriterionEntity(sp);
                evaluateBatch(sp, locList, Map.of(
                        "LOCATION_PLAYER_IS_IN", new CriterionLocation(sp.serverLevel(), sp.blockPosition()),
                        "PLAYER_IN_LOCATION", playerProxy
                ), 1, true);
            }
        }

        List<CompiledCriterion> tickList = getCriteriaForTrigger(TRIGGER_TICK);
        if (!tickList.isEmpty()) {
            if (playerProxy == null) {
                playerProxy = new CriterionEntity(sp);
            }
            evaluateBatch(sp, tickList, Map.of(
                    "PLAYER_TICKING", playerProxy
            ), 1, isTwentyTick);
        }
    }

    @SubscribeEvent
    public void onAdvancementEarned(AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.isCreative()) return;
        List<CompiledCriterion> list = getCriteriaForTrigger(TRIGGER_ACHIEVEMENT);
        if (list.isEmpty()) return;
        ResourceLocation id = event.getAdvancement().id();
        String legacyId = "achievement." + id.getNamespace() + "." + id.getPath();
        evaluateBatch(sp, list, Map.of(
                "ACHIEVEMENT_GAINED", legacyId,
                "ADVANCEMENT_ID", id.toString(),
                "PLAYER_GAINING", new CriterionEntity(sp)
        ));
    }

    private void evaluateBatch(ServerPlayer sp, List<CompiledCriterion> criteria, Map<String, Object> availableVars) {
        evaluateBatch(sp, criteria, availableVars, 1, true);
    }

    private void evaluateBatch(ServerPlayer sp, List<CompiledCriterion> criteria, Map<String, Object> availableVars, int increment) {
        evaluateBatch(sp, criteria, availableVars, increment, true);
    }

    private void evaluateBatch(ServerPlayer sp, List<CompiledCriterion> criteria, Map<String, Object> availableVars, int increment, boolean allowSync) {
        FabricatorPlayerData data = sp.getData(ModAttachments.FABRICATOR_DATA);
        boolean dirty = false;
        boolean completed = false;
        int step = Math.max(1, increment);

        for (CompiledCriterion cc : criteria) {
            try {
                // Early-return when node already unlocked or criterion already met
                if (data.isUnlocked(cc.node.id)) continue;
                if (!cc.info.ignoreRequirements() && !data.isOpen(cc.node)) continue;
                FabricatorPlayerData.NodeEntry entry = data.get(cc.node.id);
                int cur = entry.getSuccessCount(cc.info.key());
                int minSuccess = cc.info.minSuccessCount();
                if (cur >= minSuccess) continue;

                if (cc.checkExpr == null || cc.checkExpr.isEmpty()) continue;

                if (evaluateCondition(sp, data, cc, availableVars)) {
                    int next = Math.min(minSuccess, cur + step);
                    entry.criteria.put(cc.info.key(), next);
                    dirty = true;
                    if (next >= minSuccess) {
                        completed = true;
                        Component desc = cc.info.getDescription();
                        sp.displayClientMessage(
                                Component.literal("Criterion complete: ")
                                        .withStyle(ChatFormatting.GOLD)
                                        .append(desc.copy().withStyle(ChatFormatting.GREEN)),
                                true
                        );
                    }
                }
            } catch (Throwable ignored) {
                // Zero-exception guarantee for external HeroPack criteria
            }
        }

        if (dirty && (allowSync || completed)) {
            ModNetworking.syncFabricatorData(sp);
        }
    }

    private boolean evaluateCondition(ServerPlayer sp, FabricatorPlayerData data, CompiledCriterion cc, Map<String, Object> availableVars) {
        // Fast check for simple achievement criteria matching either 1.7.10 or 1.21.1 IDs
        if (TRIGGER_ACHIEVEMENT.equals(FiskHeroes.namespace(cc.info.trigger().toLowerCase(Locale.ROOT)))) {
            Object advId = availableVars.get("ADVANCEMENT_ID");
            Object legacyId = availableVars.get("ACHIEVEMENT_GAINED");
            if (advId != null && cc.checkExpr.contains(String.valueOf(advId))) {
                return true;
            }
            if (legacyId != null && cc.checkExpr.contains(String.valueOf(legacyId))) {
                return true;
            }
        }

        CompiledEntry compiled = SCRIPT_CACHE.computeIfAbsent(cc.cacheKey, k -> {
            try {
                // Keep JS arrow/condition compatibility; return boolean safely
                String expr = cc.checkExpr;
                // Rewrite legacy minecraft:log checks nicely handled by CriterionBlock too
                CompiledScript cs = JSExecutor.compile("Boolean(" + expr + ");");
                return new CompiledEntry(cs, false);
            } catch (Throwable t) {
                FiskHeroes.LOGGER.debug("Skipping invalid fabricator criterion script {}: {}", k, t.getMessage());
                return new CompiledEntry(null, true);
            }
        });
        if (compiled.broken || compiled.script == null) return false;

        try {
            Bindings b = JSExecutor.createBindings();
            for (Map.Entry<String, String> v : cc.variableBindings.entrySet()) {
                String jsVar = v.getKey();
                String token = v.getValue();
                if ("MAX_TIER_UNLOCKED".equals(token)) {
                    b.put(jsVar, data.getMaxTier());
                } else {
                    Object val = availableVars.get(token);
                    if (val != null) {
                        b.put(jsVar, val);
                    }
                }
            }
            Object result = compiled.script.eval(b);
            return Boolean.TRUE.equals(result);
        } catch (Throwable ignored) {
            return false;
        }
    }

    // --- Safe lightweight JS proxies covering 1.7.10 + 1.21.1 criterion expressions ---

    public static final class CriterionItem {
        private final ItemStack stack;

        CriterionItem(ItemStack stack) {
            this.stack = stack != null ? stack : ItemStack.EMPTY;
        }

        public boolean isEmpty() {
            return stack.isEmpty();
        }

        public String name() {
            if (stack.isEmpty()) return "minecraft:air";
            return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        }

        public int damage() {
            if (stack.isEmpty()) return 0;
            // Support 1.7.10 potion metadata checks (thick=32, long_regeneration=8257, strong_strength=8233)
            PotionContents pc = stack.get(DataComponents.POTION_CONTENTS);
            if (pc != null && pc.potion().isPresent()) {
                String path = pc.potion().get().unwrapKey().map(k -> k.location().getPath()).orElse("");
                return switch (path) {
                    case "thick" -> 32;
                    case "long_regeneration" -> 8257;
                    case "strong_strength" -> 8233;
                    case "mundane" -> 64;
                    case "awkward" -> 16;
                    default -> stack.getDamageValue();
                };
            }
            return stack.getDamageValue();
        }

        public int maxDamage() {
            return stack.getMaxDamage();
        }

        public int stackSize() {
            return stack.getCount();
        }

        public int maxStackSize() {
            return stack.getMaxStackSize();
        }

        public String displayName() {
            return stack.isEmpty() ? "" : stack.getHoverName().getString();
        }

        public String suitType() {
            if (stack.isEmpty()) return "null";
            HeroIteration iter = HeroTracker.getHeroIterFromArmor(stack);
            return iter != null ? iter.getName() : "null";
        }

        public boolean isEnchanted() {
            return !stack.isEmpty() && stack.isEnchanted();
        }
    }

    private static final Map<Block, Integer> LEGACY_BLOCK_METADATA = Map.ofEntries(
            Map.entry(Blocks.WHITE_WOOL, 0),
            Map.entry(Blocks.ORANGE_WOOL, 1),
            Map.entry(Blocks.MAGENTA_WOOL, 2),
            Map.entry(Blocks.LIGHT_BLUE_WOOL, 3),
            Map.entry(Blocks.YELLOW_WOOL, 4),
            Map.entry(Blocks.LIME_WOOL, 5),
            Map.entry(Blocks.PINK_WOOL, 6),
            Map.entry(Blocks.GRAY_WOOL, 7),
            Map.entry(Blocks.LIGHT_GRAY_WOOL, 8),
            Map.entry(Blocks.CYAN_WOOL, 9),
            Map.entry(Blocks.PURPLE_WOOL, 10),
            Map.entry(Blocks.BLUE_WOOL, 11),
            Map.entry(Blocks.BROWN_WOOL, 12),
            Map.entry(Blocks.GREEN_WOOL, 13),
            Map.entry(Blocks.RED_WOOL, 14),
            Map.entry(Blocks.BLACK_WOOL, 15),
            Map.entry(Blocks.CHISELED_SANDSTONE, 1),
            Map.entry(Blocks.CUT_SANDSTONE, 2),
            Map.entry(Blocks.SMOOTH_SANDSTONE, 2)
    );

    private static String getLegacyBlockName(BlockState state) {
        if (state == null || state.isAir()) return "minecraft:air";
        if (state.is(BlockTags.LOGS)) return "minecraft:log";
        if (state.is(BlockTags.WOOL)) return "minecraft:wool";
        if (state.is(Blocks.CHISELED_SANDSTONE) || state.is(Blocks.CUT_SANDSTONE) || state.is(Blocks.SMOOTH_SANDSTONE)) {
            return "minecraft:sandstone";
        }
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    private static int getLegacyBlockMetadata(BlockState state) {
        if (state == null) return 0;
        Integer legacy = LEGACY_BLOCK_METADATA.get(state.getBlock());
        if (legacy != null) return legacy;
        for (Property<?> prop : state.getProperties()) {
            if (prop instanceof IntegerProperty ip && "age".equals(ip.getName())) {
                return state.getValue(ip);
            }
        }
        return 0;
    }

    public static final class CriterionBlock {
        private final Level level;
        private final BlockPos pos;
        private final BlockState state;

        CriterionBlock(Level level, BlockPos pos, BlockState state) {
            this.level = level;
            this.pos = pos;
            this.state = state;
        }

        public String name() {
            return getLegacyBlockName(state);
        }

        public int metadata() {
            return getLegacyBlockMetadata(state);
        }

        public float hardness() {
            return (state == null || level == null || pos == null) ? 0.0F : state.getDestroySpeed(level, pos);
        }

        public boolean isEmpty() {
            return state == null || state.isAir();
        }
    }

    public static final class CriterionPos {
        private final Vec3 vec;

        CriterionPos(Vec3 vec) {
            this.vec = vec != null ? vec : Vec3.ZERO;
        }

        public double x() { return vec.x; }
        public double y() { return vec.y; }
        public double z() { return vec.z; }

        public double distanceTo(CriterionPos other) {
            return other == null ? 0.0 : vec.distanceTo(other.vec);
        }

        public CriterionPos add(double dx, double dy, double dz) {
            return new CriterionPos(vec.add(dx, dy, dz));
        }
    }

    public static final class CriterionWorld {
        private final Level level;

        CriterionWorld(Level level) {
            this.level = level;
        }

        public int getDimension() {
            if (level == null) return 0;
            if (level.dimension() == Level.OVERWORLD) return 0;
            if (level.dimension() == Level.NETHER) return -1;
            if (level.dimension() == Level.END) return 1;
            if (level.dimension() == ModDimensions.MOON) return 2595;
            if (level.dimension() == ModDimensions.QUANTUM_REALM) return 2594;
            return level.dimension().location().hashCode();
        }

        public String name() {
            return level != null ? level.dimension().location().toString() : "null";
        }

        public boolean isDaytime() {
            return level != null && level.isDay();
        }

        public boolean isRaining() {
            return level != null && level.isRaining();
        }

        public boolean isThundering() {
            return level != null && level.isThundering();
        }

        public CriterionLocation getLocation(CriterionPos pos) {
            if (pos == null || !(level instanceof ServerLevel sl)) {
                return new CriterionLocation(null, BlockPos.ZERO);
            }
            return new CriterionLocation(sl, BlockPos.containing(pos.vec));
        }

        public CriterionLocation getLocation(int x, int y, int z) {
            if (!(level instanceof ServerLevel sl)) {
                return new CriterionLocation(null, BlockPos.ZERO);
            }
            return new CriterionLocation(sl, new BlockPos(x, y, z));
        }

        public String getBlock(CriterionPos pos) {
            if (level == null || pos == null) return "minecraft:air";
            BlockPos bp = BlockPos.containing(pos.vec);
            return getBlock(bp.getX(), bp.getY(), bp.getZ());
        }

        public String getBlock(int x, int y, int z) {
            if (level == null) return "minecraft:air";
            BlockPos bp = new BlockPos(x, y, z);
            if (!level.hasChunkAt(bp)) return "minecraft:air";
            return getLegacyBlockName(level.getBlockState(bp));
        }

        public int getBlockMetadata(CriterionPos pos) {
            if (level == null || pos == null) return 0;
            BlockPos bp = BlockPos.containing(pos.vec);
            return getBlockMetadata(bp.getX(), bp.getY(), bp.getZ());
        }

        public int getBlockMetadata(int x, int y, int z) {
            if (level == null) return 0;
            BlockPos bp = new BlockPos(x, y, z);
            if (!level.hasChunkAt(bp)) return 0;
            return getLegacyBlockMetadata(level.getBlockState(bp));
        }
    }

    public static final class CriterionLocation {
        private final ServerLevel level;
        private final BlockPos pos;

        CriterionLocation(ServerLevel level, BlockPos pos) {
            this.level = level;
            this.pos = pos != null ? pos : BlockPos.ZERO;
        }

        public String biome() {
            if (level == null) return "unknown";
            try {
                Holder<Biome> holder = level.getBiome(pos);
                String path = holder.unwrapKey().map(k -> k.location().getPath()).orElse("unknown");
                // Title-case for legacy startsWith('Desert') checks
                if (path.isEmpty()) return "unknown";
                return Character.toUpperCase(path.charAt(0)) + path.substring(1);
            } catch (Throwable ignored) {
                return "unknown";
            }
        }

        public String getBiome() {
            return biome();
        }

        public float getTemperature() {
            if (level == null) return 0.5F;
            try {
                return level.getBiome(pos).value().getBaseTemperature();
            } catch (Throwable ignored) {
                return 0.5F;
            }
        }

        public int dimension() {
            return new CriterionWorld(level).getDimension();
        }

        private static final Map<String, NexusScanCache> NEXUS_SCAN_CACHE = new ConcurrentHashMap<>();
        private record NexusScanCache(long gameTime, boolean found) {}

        public String getStructure() {
            if (level == null) return "";
            try {
                var reg = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
                var sm = level.structureManager();
                for (var entry : reg.entrySet()) {
                    Structure s = entry.getValue();
                    if (sm.getStructureWithPieceAt(pos, s).isValid()) {
                        return entry.getKey().location().getPath();
                    }
                }
            } catch (Throwable ignored) {}
            try {
                String cacheKey = level.dimension().location() + "|" + (pos.getX() >> 4) + "," + (pos.getZ() >> 4);
                long now = level.getGameTime();
                NexusScanCache cached = NEXUS_SCAN_CACHE.get(cacheKey);
                if (cached != null && now >= cached.gameTime && now - cached.gameTime < 100L) {
                    return cached.found ? "eternity_nexus" : "";
                }
                boolean found = false;
                Block nexusSoil = ModBlocks.NEXUS_SOIL.get();
                Block nexusBricks = ModBlocks.NEXUS_BRICKS.get();
                BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
                int bx = pos.getX();
                int by = pos.getY();
                int bz = pos.getZ();
                outer:
                for (int dy = -8; dy <= 8; dy++) {
                    int y = by + dy;
                    if (level.isOutsideBuildHeight(y)) continue;
                    for (int dx = -8; dx <= 8; dx++) {
                        for (int dz = -8; dz <= 8; dz++) {
                            mpos.set(bx + dx, y, bz + dz);
                            if (!level.hasChunkAt(mpos)) continue;
                            BlockState bs = level.getBlockState(mpos);
                            if (bs.is(nexusSoil) || bs.is(nexusBricks)) {
                                found = true;
                                break outer;
                            }
                        }
                    }
                }
                if (NEXUS_SCAN_CACHE.size() > 512) {
                    NEXUS_SCAN_CACHE.clear();
                }
                NEXUS_SCAN_CACHE.put(cacheKey, new NexusScanCache(now, found));
                if (found) return "eternity_nexus";
            } catch (Throwable ignored) {}
            return "";
        }
    }

    public static final class CriterionDamageSource {
        private final DamageSource source;

        CriterionDamageSource(DamageSource source) {
            this.source = source;
        }

        public String name() {
            if (source == null) return "";
            if (source.getDirectEntity() instanceof AbstractArrow) return "arrow";
            return source.getMsgId();
        }

        public boolean isProjectile() {
            return source != null && source.is(DamageTypeTags.IS_PROJECTILE);
        }

        public boolean isExplosion() {
            return source != null && source.is(DamageTypeTags.IS_EXPLOSION);
        }

        public boolean isFire() {
            return source != null && source.is(DamageTypeTags.IS_FIRE);
        }

        public boolean isMelee() {
            return source != null && source.getDirectEntity() instanceof LivingEntity
                    && !isProjectile() && !isExplosion();
        }

        public CriterionEntity getEntity() {
            return source != null && source.getEntity() != null ? new CriterionEntity(source.getEntity()) : null;
        }
    }

    public static final class CriterionEntity {
        private final Entity entity;

        CriterionEntity(Entity entity) {
            this.entity = entity;
        }

        public boolean exists() {
            return entity != null;
        }

        public String getEntityName() {
            if (entity == null) return "null";
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString().toLowerCase(Locale.ROOT);
            return LEGACY_ENTITY_NAMES.getOrDefault(id, id);
        }

        public String getName() {
            return entity != null ? entity.getName().getString() : "";
        }

        public Object getData(String key) {
            if (entity == null || key == null) return null;
            return entity.getData(ModAttachments.HERO_DATA).getRaw(key);
        }

        public String getUUID() {
            return entity != null ? entity.getUUID().toString() : "";
        }

        public CriterionPos pos() {
            return new CriterionPos(entity != null ? entity.position() : Vec3.ZERO);
        }

        public CriterionWorld world() {
            return new CriterionWorld(entity != null ? entity.level() : null);
        }

        public int ticksExisted() {
            return entity != null ? entity.tickCount : 0;
        }

        public boolean isPlayer() {
            return entity instanceof Player;
        }

        public boolean isAlive() {
            return entity != null && entity.isAlive();
        }

        public boolean isSneaking() {
            return entity != null && entity.isShiftKeyDown();
        }

        public boolean isSprinting() {
            return entity != null && entity.isSprinting();
        }

        public boolean isPunching() {
            return entity instanceof LivingEntity l && l.swinging;
        }

        public boolean isOnGround() {
            return entity != null && entity.onGround();
        }

        public boolean isWearingFullSuit() {
            return entity instanceof LivingEntity l && HeroTracker.has(l);
        }

        public CriterionItem getEquipmentInSlot(int slot) {
            if (!(entity instanceof LivingEntity l)) return new CriterionItem(ItemStack.EMPTY);
            return switch (slot) {
                case 0 -> new CriterionItem(l.getMainHandItem());
                case 1 -> new CriterionItem(l.getItemBySlot(EquipmentSlot.FEET));
                case 2 -> new CriterionItem(l.getItemBySlot(EquipmentSlot.LEGS));
                case 3 -> new CriterionItem(l.getItemBySlot(EquipmentSlot.CHEST));
                case 4 -> new CriterionItem(l.getItemBySlot(EquipmentSlot.HEAD));
                default -> new CriterionItem(ItemStack.EMPTY);
            };
        }

        public CriterionItem getHeldItem() { return getEquipmentInSlot(0); }
        public CriterionItem getWornBoots() { return getEquipmentInSlot(1); }
        public CriterionItem getWornLeggings() { return getEquipmentInSlot(2); }
        public CriterionItem getWornChestplate() { return getEquipmentInSlot(3); }
        public CriterionItem getWornHelmet() { return getEquipmentInSlot(4); }

        public boolean hasPotionEffect(int id) {
            if (!(entity instanceof LivingEntity l)) return false;
            Holder<MobEffect> eff = switch (id) {
                case 1 -> MobEffects.MOVEMENT_SPEED;
                case 2 -> MobEffects.MOVEMENT_SLOWDOWN;
                case 3 -> MobEffects.DIG_SPEED;
                case 4 -> MobEffects.DIG_SLOWDOWN;
                case 5 -> MobEffects.DAMAGE_BOOST;
                case 6 -> MobEffects.HEAL;
                case 7 -> MobEffects.HARM;
                case 8 -> MobEffects.JUMP;
                case 9 -> MobEffects.CONFUSION;
                case 10 -> MobEffects.REGENERATION;
                case 11 -> MobEffects.DAMAGE_RESISTANCE;
                case 12 -> MobEffects.FIRE_RESISTANCE;
                case 13 -> MobEffects.WATER_BREATHING;
                case 14 -> MobEffects.INVISIBILITY;
                case 15 -> MobEffects.BLINDNESS;
                case 16 -> MobEffects.NIGHT_VISION;
                case 17 -> MobEffects.HUNGER;
                case 18 -> MobEffects.WEAKNESS;
                case 19 -> MobEffects.POISON;
                case 20 -> MobEffects.WITHER;
                case 21 -> MobEffects.HEALTH_BOOST;
                case 22 -> MobEffects.ABSORPTION;
                case 23 -> MobEffects.SATURATION;
                default -> null;
            };
            return eff != null && l.hasEffect(eff);
        }
    }
}
