package com.fiskmods.heroes.client.animation;

import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks active event-driven FiskHeroes animations per entity on the client
 * (1:1 port of 1.7.10 Animation / AnimationState for web swings, tricks, dives, wall/ceiling crawls).
 */
public final class HeroAnimationState {
    private static final Map<String, String> DEFAULT_SCRIPTS = Map.ofEntries(
            Map.entry("WEBSWING_DEFAULT", "fiskheroes:swing_default"),
            Map.entry("WEBSWING_RIGHT", "fiskheroes:swing_right"),
            Map.entry("WEBSWING_LEFT", "fiskheroes:swing_left"),
            Map.entry("WEBSWING_ZIP", "fiskheroes:swing_zip"),
            Map.entry("WEBSWING_LEAP", "fiskheroes:swing_springboard"),
            Map.entry("WEBSWING_DIVE", "fiskheroes:swing_dive"),
            Map.entry("WEBSWING_TRICK_DEFAULT", "fiskheroes:swing_roll"),
            Map.entry("WEBSWING_TRICK_RIGHT", "fiskheroes:swing_roll2"),
            Map.entry("WEBSWING_TRICK_LEFT", "fiskheroes:swing_roll3"),
            Map.entry("WEBSWING_SHOOT_RIGHT", "fiskheroes:web_swing_shoot_right"),
            Map.entry("WEBSWING_SHOOT_LEFT", "fiskheroes:web_swing_shoot_left"),
            Map.entry("WEBSHOOTER_SHOOT_RIGHT", "fiskheroes:web_shoot_right"),
            Map.entry("WEBSHOOTER_SHOOT_LEFT", "fiskheroes:web_shoot_left"),
            Map.entry("WALL_CRAWL", "fiskheroes:crawl_wall"),
            Map.entry("CEILING_CRAWL", "fiskheroes:crawl_ceiling"),
            Map.entry("FLIGHT_DIVE", "fiskheroes:iron_man_dive"),
            Map.entry("FLIGHT_DIVE_ROLL", "fiskheroes:falcon_dive_roll")
    );

    public static final class ActiveAnim {
        public final String key;
        public int ticks;
        public int prevTicks;
        public final int maxTicks; // < 0 means persistent until condition expires
        public final String nextKey;
        public final int nextMaxTicks;

        ActiveAnim(String key, int maxTicks, String nextKey, int nextMaxTicks) {
            this.key = key.toUpperCase(Locale.ROOT);
            this.maxTicks = maxTicks;
            this.nextKey = nextKey != null ? nextKey : "";
            this.nextMaxTicks = nextMaxTicks;
        }

        public float progress(float partialTick) {
            if (maxTicks < 0) {
                return Mth.clamp((ticks + partialTick) / 6.0F, 0.0F, 1.0F);
            }
            float t = Mth.lerp(partialTick, prevTicks, ticks);
            return Mth.clamp(t / Math.max(1.0F, maxTicks), 0.0F, 1.0F);
        }

        boolean shouldExpire(LivingEntity entity, HeroEntityData data) {
            if (maxTicks >= 0 && ticks >= maxTicks) {
                return true;
            }
            if (entity.onGround() && (key.startsWith("WEBSWING_") || key.equals("FLIGHT_DIVE"))) {
                return true;
            }
            if (key.equals("WEBSWING_DEFAULT") || key.equals("WEBSWING_RIGHT") || key.equals("WEBSWING_LEFT")) {
                return data.getInt("fiskheroes:web_rope_id") < 0;
            }
            if (key.equals("WEBSWING_DIVE")) {
                return data.getBool("fiskheroes:gliding") || data.getFloat("fiskheroes:web_swinging_timer") > 0.1F;
            }
            if (key.equals("FLIGHT_DIVE")) {
                return !data.getBool("fiskheroes:flying") || !data.getBool("fiskheroes:flight_diving");
            }
            if (key.equals("WALL_CRAWL")) {
                return !data.getBool("fiskheroes:wall_crawling");
            }
            return false;
        }
    }

    private static final Map<Integer, List<ActiveAnim>> STATES = new ConcurrentHashMap<>();

    private HeroAnimationState() {}

    public static void playFromPacket(int entityId, String animKey, int maxTicks, String nextAnimKey, int nextMaxTicks) {
        if (animKey == null || animKey.isEmpty()) return;
        String upper = animKey.toUpperCase(Locale.ROOT);
        List<ActiveAnim> list = STATES.computeIfAbsent(entityId, k -> new ArrayList<>());
        synchronized (list) {
            // Replace previous swing animation when a new swing starts
            if (upper.equals("WEBSWING_DEFAULT") || upper.equals("WEBSWING_RIGHT") || upper.equals("WEBSWING_LEFT")) {
                list.removeIf(a -> a.key.equals("WEBSWING_DEFAULT") || a.key.equals("WEBSWING_RIGHT") || a.key.equals("WEBSWING_LEFT") || a.key.equals("WEBSWING_DIVE"));
            } else {
                list.removeIf(a -> a.key.equals(upper));
            }
            list.add(new ActiveAnim(upper, maxTicks, nextAnimKey, nextMaxTicks));
        }
    }

    public static List<ActiveAnim> getActive(int entityId) {
        List<ActiveAnim> list = STATES.get(entityId);
        if (list == null || list.isEmpty()) return List.of();
        synchronized (list) {
            return new ArrayList<>(list);
        }
    }

    public static String resolveScript(String animKey, HeroRendererSpec spec) {
        if (spec != null) {
            String override = spec.animationEvents.get(animKey.toUpperCase(Locale.ROOT));
            if (override != null && !override.isEmpty()) {
                return override;
            }
        }
        return DEFAULT_SCRIPTS.get(animKey.toUpperCase(Locale.ROOT));
    }

    public static void tickClient() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            STATES.clear();
            return;
        }
        Iterator<Map.Entry<Integer, List<ActiveAnim>>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, List<ActiveAnim>> entry = it.next();
            Entity e = mc.level.getEntity(entry.getKey());
            if (!(e instanceof LivingEntity living) || living.isRemoved()) {
                it.remove();
                continue;
            }
            HeroEntityData data = living.getData(ModAttachments.HERO_DATA);
            List<ActiveAnim> list = entry.getValue();
            List<ActiveAnim> toAdd = null;
            synchronized (list) {
                Iterator<ActiveAnim> ait = list.iterator();
                while (ait.hasNext()) {
                    ActiveAnim a = ait.next();
                    a.prevTicks = a.ticks;
                    a.ticks++;
                    if (a.shouldExpire(living, data)) {
                        ait.remove();
                        if (!a.nextKey.isEmpty()) {
                            if (toAdd == null) toAdd = new ArrayList<>();
                            toAdd.add(new ActiveAnim(a.nextKey, a.nextMaxTicks, "", 0));
                        }
                    }
                }
                if (toAdd != null) {
                    list.addAll(toAdd);
                }
                if (list.isEmpty()) {
                    it.remove();
                }
            }
        }
    }

    public static void clearAll() {
        STATES.clear();
    }
}
