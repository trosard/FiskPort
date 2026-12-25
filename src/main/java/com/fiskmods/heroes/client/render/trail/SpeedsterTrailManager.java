package com.fiskmods.heroes.client.render.trail;

import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 1:1 client-side port of 1.7.10 {@code TrailHandler}, {@code EntitySpeedBlur}, and
 * {@code SHHelper.createLightning} fractal branching for all FiskHeroes Speedsters,
 * Shazam, Anti-Monitor, and Velocity-9 users.
 */
public class SpeedsterTrailManager {
    private static final Map<Integer, PlayerTrailState> STATES = new ConcurrentHashMap<>();
    private static Level lastLevel;

    public static void clearAll() {
        STATES.clear();
    }

    public static Map<Integer, PlayerTrailState> getStates() {
        return STATES;
    }

    @SubscribeEvent
    public void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        if (mc.level != lastLevel) {
            STATES.clear();
            lastLevel = mc.level;
        }

        Set<Integer> aliveIds = new HashSet<>();
        for (Player player : mc.level.players()) {
            if (!player.isAlive()) continue;
            aliveIds.add(player.getId());
            tickPlayer(player);
        }

        STATES.entrySet().removeIf(e -> !aliveIds.contains(e.getKey()) && e.getValue().isEmpty());
    }

    private static void tickPlayer(Player player) {
        HeroIteration iter = HeroTracker.iter(player);
        HeroRendererSpec spec = iter != null ? HeroRendererRegistry.INSTANCE.get(iter) : null;
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);

        // Determine active trail (and fallback trail for unconfined body flicker like Zoom!)
        String activeKey = spec != null ? spec.resolveActiveTrailKey(player) : null;
        boolean hasVel9 = data.getVelocity9Ticks() > 0;
        if (activeKey == null && hasVel9) {
            activeKey = "fiskheroes:velocity_nine";
        }
        TrailSpec activeTrail = activeKey != null ? TrailRegistry.INSTANCE.get(activeKey) : null;

        TrailSpec flickerTrail = activeTrail;
        if (flickerTrail == null && spec != null) {
            String defKey = spec.getDefaultTrailKey();
            TrailSpec defSpec = defKey != null ? TrailRegistry.INSTANCE.get(defKey) : null;
            if (defSpec != null && defSpec.flicker != null && !defSpec.flicker.confined) {
                flickerTrail = defSpec;
            }
        }

        PlayerTrailState state = STATES.get(player.getId());
        if (activeTrail == null && flickerTrail == null && state == null) {
            return;
        }
        if (state == null) {
            state = new PlayerTrailState();
            STATES.put(player.getId(), state);
        }

        // Age & prune existing trail nodes
        state.nodes.removeIf(n -> {
            n.tick();
            return n.progress > n.trail.getMaxFade();
        });

        // Age & prune existing body flicker arcs (fade over 4 ticks, matching LightningData)
        state.flickerArcs.removeIf(a -> ++a.progress >= 4);

        // Spawn new trail node when speeding/active and moved >= bbWidth * 1.1 (exact TrailHandler formula)
        if (activeTrail != null) {
            state.currentTrail = activeTrail;
            state.currentIter = iter;
            Vec3 pos = new Vec3(player.getX(), player.getY(), player.getZ());
            Vec3 prev = state.lastPos;
            if (prev != null && prev.distanceToSqr(pos) > 1e-6) {
                float dist = state.traveledDist + (float) pos.distanceTo(prev);
                float threshold = player.getBbWidth() + player.getBbWidth() / 10.0F;
                if (dist >= threshold) {
                    int maxFade = activeTrail.getMaxFade();
                    while (state.nodes.size() >= maxFade) {
                        state.nodes.removeFirst();
                    }
                    Vec3 spawnPos = new Vec3(player.xo, player.yo, player.zo);
                    state.nodes.addLast(new TrailNode(spawnPos, player.getBbWidth(), player.getBbHeight(),
                            player.yBodyRot, activeTrail, player.getRandom()));
                    dist = 0.0F;
                }
                state.traveledDist = dist;
            }
            state.lastPos = pos;
        } else {
            state.lastPos = null;
            state.traveledDist = 0.0F;
        }

        // Spawn fractal body flicker lightning arcs (exact SHRenderHooks.doLightningAura formula)
        if (flickerTrail != null && flickerTrail.flicker != null) {
            TrailSpec.FlickerSpec fl = flickerTrail.flicker;
            boolean shouldFlicker = activeTrail != null || (!fl.confined && iter != null);
            if (shouldFlicker && player.getRandom().nextFloat() < fl.frequency) {
                float scale = Math.max(0.0625F, player.getBbHeight() / 1.8F);
                int maxArcs = Math.max(16, fl.density * 3);
                for (int i = 0; i < fl.density && state.flickerArcs.size() < maxArcs; i++) {
                    double d0 = player.getRandom().nextFloat() * 2.0F - 1.0F;
                    double d1 = player.getRandom().nextFloat() * 2.0F - 1.0F;
                    double d2 = player.getRandom().nextFloat() * 2.0F - 1.0F;
                    if (d0 * d0 + d1 * d1 + d2 * d2 >= 1.0) {
                        double ox = d0 * player.getBbWidth() / 4.0 * fl.spread;
                        double oy = (d1 * fl.spread * scale + player.getBbHeight()) / 2.0;
                        double oz = d2 * player.getBbWidth() / 4.0 * fl.spread;
                        LightningBranch root = createFractalLightning(
                                fl.color, fl.isRgb, fl.length * scale, scale, player.getRandom());
                        state.flickerArcs.add(new FlickerArc(root, ox, oy, oz, fl.opacity));
                    }
                }
            }
        }
    }

    private static LightningBranch createFractalLightning(int color, boolean isRgb, float length, float scale,
                                                          net.minecraft.util.RandomSource rand) {
        LightningBranch root = new LightningBranch(
                rand.nextFloat() * length,
                scale,
                color,
                isRgb,
                rand.nextFloat() * 360.0F,
                rand.nextFloat() * 360.0F,
                rand.nextFloat() * 360.0F
        );
        branchLightning(root, rand, length, scale, 0);
        return root;
    }

    private static void branchLightning(LightningBranch parent, net.minecraft.util.RandomSource rand,
                                        float length, float scale, int depth) {
        float rx = rand.nextFloat() * rand.nextFloat() * 90.0F;
        float ry = rand.nextFloat() * rand.nextFloat() * 90.0F;
        float rz = rand.nextFloat() * rand.nextFloat() * 90.0F;
        LightningBranch child = new LightningBranch(
                rand.nextFloat() * length,
                scale,
                parent.color,
                parent.isRgb,
                rx, ry, rz
        );
        parent.children.add(child);
        if (depth < 10 && rand.nextDouble() < 1.0 - depth * 0.1) {
            branchLightning(child, rand, length, scale, depth + 1);
        }
        if (rand.nextDouble() < 0.1) {
            branchLightning(parent, rand, length, scale, 7);
        }
    }

    public static final class PlayerTrailState {
        public final Deque<TrailNode> nodes = new ArrayDeque<>();
        public final List<FlickerArc> flickerArcs = new ArrayList<>();
        public TrailSpec currentTrail;
        public HeroIteration currentIter;
        public Vec3 lastPos;
        public float traveledDist;

        public boolean isEmpty() {
            return nodes.isEmpty() && flickerArcs.isEmpty();
        }
    }

    public static final class TrailNode {
        public final Vec3 pos;
        public final float width;
        public final float height;
        public final float yBodyRot;
        public final TrailSpec trail;
        public final float[] lightningFactor;
        public final float[] particleFactor;
        public final float[][] particleMotion;
        public final float[][] particleOffset;
        public final float[][] prevParticleOffset;
        public int progress;

        public TrailNode(Vec3 pos, float width, float height, float yBodyRot, TrailSpec trail,
                         net.minecraft.util.RandomSource rand) {
            this.pos = pos;
            this.width = width;
            this.height = height;
            this.yBodyRot = yBodyRot;
            this.trail = trail;

            if (trail.lightning != null) {
                this.lightningFactor = new float[trail.lightning.density * 2 + 1];
                for (int i = 0; i < lightningFactor.length; i++) {
                    lightningFactor[i] = (float) ((rand.nextDouble() * 2.0 - 1.0) * 0.5 * width);
                }
            } else {
                this.lightningFactor = null;
            }

            if (trail.particles != null) {
                int d = trail.particles.density;
                this.particleFactor = new float[d * 2 + 1];
                this.particleMotion = new float[d][3];
                this.particleOffset = new float[d][3];
                this.prevParticleOffset = new float[d][3];
                for (int i = 0; i < particleFactor.length; i++) {
                    particleFactor[i] = (float) ((rand.nextDouble() * 2.0 - 1.0) * 0.5 * width);
                }
                for (int i = 0; i < d; i++) {
                    for (int j = 0; j < 3; j++) {
                        particleMotion[i][j] = (float) ((rand.nextDouble() * 2.0 - 1.0) * trail.particles.motion);
                    }
                }
            } else {
                this.particleFactor = null;
                this.particleMotion = null;
                this.particleOffset = null;
                this.prevParticleOffset = null;
            }
        }

        public void tick() {
            progress++;
            if (particleMotion != null && trail.particles != null) {
                for (int i = 0; i < particleMotion.length; i++) {
                    for (int j = 0; j < 3; j++) {
                        prevParticleOffset[i][j] = particleOffset[i][j];
                        particleOffset[i][j] += particleMotion[i][j];
                        particleMotion[i][j] *= trail.particles.speed;
                    }
                }
            }
        }

        public Vec3 getLightningPos(int index) {
            if (lightningFactor == null || trail.lightning == null) return pos;
            float f = (trail.lightning.differ / 0.435F) * (width / 0.6F);
            int d = trail.lightning.density;
            double ox = lightningFactor[index % lightningFactor.length] * f;
            double oz = lightningFactor[(index + d) % lightningFactor.length] * f;
            return new Vec3(pos.x + ox, pos.y, pos.z + oz);
        }

        public float getLightningOffsetY(int index) {
            if (lightningFactor == null) return 0.0F;
            return lightningFactor[Math.min(index, lightningFactor.length - 1)];
        }

        public Vec3 getParticlePos(int index, float partialTick) {
            if (particleFactor == null || trail.particles == null) return pos;
            float scale = width / 0.6F;
            float f = (trail.particles.differ / 0.435F) * scale;
            int d = trail.particles.density;
            double ox = particleFactor[index % particleFactor.length] * f
                    + Mth.lerp(partialTick, prevParticleOffset[index][0], particleOffset[index][0]) * scale;
            double oy = Mth.lerp(partialTick, prevParticleOffset[index][1], particleOffset[index][1]) * scale;
            double oz = particleFactor[(index + d) % particleFactor.length] * f
                    + Mth.lerp(partialTick, prevParticleOffset[index][2], particleOffset[index][2]) * scale;
            return new Vec3(pos.x + ox, pos.y + oy, pos.z + oz);
        }
    }

    public static final class FlickerArc {
        public final LightningBranch root;
        public final double offX, offY, offZ;
        public final float opacity;
        public int progress;

        public FlickerArc(LightningBranch root, double offX, double offY, double offZ, float opacity) {
            this.root = root;
            this.offX = offX;
            this.offY = offY;
            this.offZ = offZ;
            this.opacity = opacity;
        }
    }

    public static final class LightningBranch {
        public final float length;
        public final float scale;
        public final int color;
        public final boolean isRgb;
        public final float rotX, rotY, rotZ;
        public final List<LightningBranch> children = new ArrayList<>(2);

        public LightningBranch(float length, float scale, int color, boolean isRgb, float rotX, float rotY, float rotZ) {
            this.length = length;
            this.scale = scale;
            this.color = color;
            this.isRgb = isRgb;
            this.rotX = rotX;
            this.rotY = rotY;
            this.rotZ = rotZ;
        }
    }
}
