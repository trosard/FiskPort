package com.fiskmods.heroes.client.animation;

import com.fiskmods.fsk.Script;
import com.fiskmods.fsk.Var;
import com.fiskmods.heroes.client.render.hero.HeroRendererRegistry;
import com.fiskmods.heroes.client.render.hero.HeroRendererSpec;
import com.fiskmods.heroes.client.render.hero.JSRendererProxies;
import com.fiskmods.heroes.common.animation.FskAnimationRegistry;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.HeroIteration;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.pack.accessor.entity.JSEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Full FiskHeroes FSK animation engine for Minecraft 1.21.1:
 * <ul>
 *   <li>Resets {@link ModelPart} initial poses before {@code setupAnim} to prevent any leg/arm drift.</li>
 *   <li>Runs per-hero animations declared by each hero's {@code renderers/heroes/<hero>.js} (including
 *       compound {@code .anim.json} flight/hover/boost scripts).</li>
 *   <li>Captures and applies whole-body {@code out "pivot"}, {@code out "rotate"}, and
 *       {@code out "translate"} transforms to the entity {@link PoseStack} (ignoring first-person-only outputs).</li>
 * </ul>
 */
public final class FskModelRunner {
    private static final Map<String, ScriptWithListener> SCRIPT_POOL = new ConcurrentHashMap<>();
    private static final ThreadLocal<JSRendererProxies.AnimationData> ANIM_DATA_TL =
            ThreadLocal.withInitial(JSRendererProxies.AnimationData::new);

    private FskModelRunner() {}

    public static void clearCache() {
        SCRIPT_POOL.clear();
    }

    /**
     * Restores vanilla default part positions/scales every frame before {@code HumanoidModel#setupAnim}
     * so scripts that shift {@code rightLeg_posX}, {@code leftLeg_posX}, {@code rightArm_posZ}, etc.
     * NEVER permanently corrupt player limbs!
     */
    public static void resetModelParts(HumanoidModel<?> model) {
        model.head.resetPose();
        model.hat.resetPose();
        model.body.resetPose();
        model.rightArm.resetPose();
        model.leftArm.resetPose();
        model.rightLeg.resetPose();
        model.leftLeg.resetPose();
    }

    /**
     * Evaluates active FSK animations' third-person {@code out} commands and applies them to {@code poseStack}.
     */
    public static void applyBodyTransforms(LivingEntity entity, PoseStack poseStack, float yBodyRot, float partialTick) {
        HeroIteration iter = HeroTracker.iter(entity);
        if (iter == null) return;
        JSEntity.setRenderPartialTick(partialTick);

        HeroEntityData hData = entity.getData(ModAttachments.HERO_DATA);
        float entityScale = Math.max(0.0625F, hData.getInterpolatedFloat("fiskheroes:scale", partialTick));

        List<OutCmd> animOps = new ArrayList<>();
        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
        if (spec != null && !spec.getSortedAnimations().isEmpty()) {
            JSEntity jsEnt = JSEntity.wrap(entity);
            JSRendererProxies.AnimationData animData = ANIM_DATA_TL.get();
            for (JSRendererProxies.JSResource anim : spec.getSortedAnimations()) {
                if (anim.key == null || anim.key.isEmpty()) continue;
                if (!evalCondition(anim, jsEnt)) continue;
                animData.reset();
                if (!evalData(anim, jsEnt, animData)) continue;
                animOps.clear();
                runForOutputsOnly(anim.key, entity, yBodyRot, partialTick, animData, animOps);
                applyOps(poseStack, animOps, entityScale);
            }
        } else {
            // Fallback for packs without JS renderers
            float flight = hData.getInterpolatedFloat("fiskheroes:flight_timer", partialTick);
            if (flight > 0.01F) {
                JSRendererProxies.AnimationData d = ANIM_DATA_TL.get();
                d.reset();
                d.load(0, flight);
                d.load(1, hData.getInterpolatedFloat("fiskheroes:flight_boost_timer", partialTick));
                animOps.clear();
                runForOutputsOnly("fiskheroes:flight/default.anim.json", entity, yBodyRot, partialTick, d, animOps);
                applyOps(poseStack, animOps, entityScale);
            }
        }

        // Run event-driven animations (web swings, tricks, dives, wall/ceiling crawls)
        List<HeroAnimationState.ActiveAnim> eventAnims = HeroAnimationState.getActive(entity.getId());
        if (!eventAnims.isEmpty()) {
            JSRendererProxies.AnimationData d = ANIM_DATA_TL.get();
            for (HeroAnimationState.ActiveAnim ea : eventAnims) {
                String scriptId = HeroAnimationState.resolveScript(ea.key, spec);
                if (scriptId != null && !scriptId.isEmpty()) {
                    d.reset();
                    d.load(ea.progress(partialTick));
                    animOps.clear();
                    runForOutputsOnly(scriptId, entity, yBodyRot, partialTick, d, animOps);
                    applyOps(poseStack, animOps, entityScale);
                }
            }
        }
    }

    /**
     * Evaluates active FSK animations' first-person {@code out "firstPerson" 1} commands for hand rendering.
     * Falls back to core built-in first-person hand poses (aiming, blocking, energy beams, web aiming)
     * if a hero's renderer spec does not declare them explicitly.
     */
    public static boolean applyFirstPersonTransforms(Player player, PoseStack poseStack, float partialTick) {
        HeroIteration iter = HeroTracker.iter(player);
        if (iter == null) return false;
        JSEntity.setRenderPartialTick(partialTick);

        List<OutCmd> animOps = new ArrayList<>();
        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);
        boolean appliedAny = false;
        if (spec != null && !spec.getSortedAnimations().isEmpty()) {
            JSEntity jsEnt = JSEntity.wrap(player);
            JSRendererProxies.AnimationData animData = ANIM_DATA_TL.get();
            for (JSRendererProxies.JSResource anim : spec.getSortedAnimations()) {
                if (anim.key == null || anim.key.isEmpty()) continue;
                if (!evalCondition(anim, jsEnt)) continue;
                animData.reset();
                if (!evalData(anim, jsEnt, animData)) continue;
                animOps.clear();
                runForOutputsOnly(anim.key, player, player.yBodyRot, partialTick, animData, animOps, true);
                if (!animOps.isEmpty()) {
                    applyOps(poseStack, animOps, 1.0F);
                    appliedAny = true;
                }
            }
        }

        if (!appliedAny) {
            HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
            JSRendererProxies.AnimationData d = ANIM_DATA_TL.get();

            float aiming = data.getInterpolatedFloat("fiskheroes:aiming_timer", partialTick);
            if (aiming > 0.01F) {
                d.reset();
                d.load(aiming);
                animOps.clear();
                runForOutputsOnly("fiskheroes:aiming", player, player.yBodyRot, partialTick, d, animOps, true);
                if (!animOps.isEmpty()) {
                    applyOps(poseStack, animOps, 1.0F);
                    appliedAny = true;
                }
            }

            float blocking = data.getInterpolatedFloat("fiskheroes:shield_blocking_timer", partialTick);
            if (blocking > 0.01F) {
                d.reset();
                d.load(blocking);
                animOps.clear();
                runForOutputsOnly("fiskheroes:blocking", player, player.yBodyRot, partialTick, d, animOps, true);
                if (!animOps.isEmpty()) {
                    applyOps(poseStack, animOps, 1.0F);
                    appliedAny = true;
                }
            }

            float beam = Math.max(
                    data.getInterpolatedFloat("fiskheroes:energy_projection_timer", partialTick),
                    data.getInterpolatedFloat("fiskheroes:beam_shooting_timer", partialTick)
            );
            if (beam > 0.01F) {
                d.reset();
                d.load(beam);
                animOps.clear();
                runForOutputsOnly("fiskheroes:dual_hand_beam", player, player.yBodyRot, partialTick, d, animOps, true);
                if (!animOps.isEmpty()) {
                    applyOps(poseStack, animOps, 1.0F);
                    appliedAny = true;
                }
            }

            float webAim = data.getInterpolatedFloat("fiskheroes:web_aim_right_timer", partialTick);
            if (webAim > 0.01F) {
                d.reset();
                d.load(webAim);
                animOps.clear();
                runForOutputsOnly("fiskheroes:web_aim_right", player, player.yBodyRot, partialTick, d, animOps, true);
                if (!animOps.isEmpty()) {
                    applyOps(poseStack, animOps, 1.0F);
                    appliedAny = true;
                }
            }
        }
        return appliedAny;
    }

    /**
     * Exact 1:1 port of 1.7.10 BodyAnimation.java pivot/rotate/translate math with per-animation pivot scope
     * scaled by entity {@code fiskheroes:scale} so Ant-Man / Giant-Man / Anti-Monitor stay anchored to their hitbox.
     */
    private static void applyOps(PoseStack poseStack, List<OutCmd> ops, float scale) {
        if (ops.isEmpty()) return;
        float pivotX = 0.0F, pivotY = 0.0F, pivotZ = 0.0F;
        boolean hasPivot = false;
        for (OutCmd op : ops) {
            switch (op.channel) {
                case "pivot" -> {
                    if (op.args.length >= 3) {
                        pivotX = (float) op.args[0] * 0.6F * scale;
                        pivotY = (float) op.args[1] * 1.8F * scale;
                        pivotZ = (float) op.args[2] * 0.6F * scale;
                        hasPivot = true;
                    }
                }
                case "rotate" -> {
                    if (op.args.length >= 4) {
                        float deg = (float) op.args[0];
                        float ax = (float) op.args[1];
                        float ay = (float) op.args[2];
                        float az = (float) op.args[3];
                        float len = Mth.sqrt(ax * ax + ay * ay + az * az);
                        if (Math.abs(deg) > 0.01F && len > 1e-4F) {
                            if (hasPivot) poseStack.translate(pivotX, pivotY, pivotZ);
                            poseStack.mulPose(new Quaternionf().fromAxisAngleDeg(new Vector3f(ax / len, ay / len, az / len), deg));
                            if (hasPivot) poseStack.translate(-pivotX, -pivotY, -pivotZ);
                        }
                    }
                }
                case "translate" -> {
                    if (op.args.length >= 3) {
                        poseStack.translate((float) op.args[0] * scale, (float) op.args[1] * scale, (float) op.args[2] * scale);
                    }
                }
                default -> {}
            }
        }
    }

    /**
     * Evaluates all active FSK animations for the hero and writes resulting limb rotations/offsets to {@code model}.
     */
    public static void applyHeroAnimations(HumanoidModel<?> model, LivingEntity entity,
                                           float limbSwing, float limbSwingAmount, float ageInTicks,
                                           float netHeadYaw, float headPitch) {
        HeroIteration iter = HeroTracker.iter(entity);
        if (iter == null) return;

        float partialTick = JSEntity.getRenderPartialTick();
        HeroEntityData data = entity.getData(ModAttachments.HERO_DATA);
        HeroRendererSpec spec = HeroRendererRegistry.INSTANCE.get(iter);

        boolean ranAnyCustom = false;
        if (spec != null && !spec.getSortedAnimations().isEmpty()) {
            JSEntity jsEnt = JSEntity.wrap(entity);
            JSRendererProxies.AnimationData animData = ANIM_DATA_TL.get();
            for (JSRendererProxies.JSResource anim : spec.getSortedAnimations()) {
                if (anim.key == null || anim.key.isEmpty()) continue;
                if (!evalCondition(anim, jsEnt)) continue;
                animData.reset();
                if (!evalData(anim, jsEnt, animData)) continue;
                runOnModel(anim.key, model, entity, partialTick, animData, limbSwing, limbSwingAmount, netHeadYaw, headPitch);
                ranAnyCustom = true;
            }
        }

        // Wall crawling is a built-in universal animation not always listed in hero_basic.js
        float wallCrawl = data.getInterpolatedFloat("fiskheroes:wall_crawling_timer", partialTick);
        if (wallCrawl > 0.01F) {
            JSRendererProxies.AnimationData d = ANIM_DATA_TL.get();
            d.reset();
            d.load(wallCrawl);
            runOnModel("fiskheroes:crawl_wall", model, entity, partialTick, d, limbSwing, limbSwingAmount, netHeadYaw, headPitch);
        }

        // Event-driven animations (web swings, tricks, dives, wall/ceiling crawls)
        List<HeroAnimationState.ActiveAnim> eventAnims = HeroAnimationState.getActive(entity.getId());
        if (!eventAnims.isEmpty()) {
            JSRendererProxies.AnimationData d = ANIM_DATA_TL.get();
            for (HeroAnimationState.ActiveAnim ea : eventAnims) {
                String scriptId = HeroAnimationState.resolveScript(ea.key, spec);
                if (scriptId != null && !scriptId.isEmpty()) {
                    d.reset();
                    d.load(ea.progress(partialTick));
                    runOnModel(scriptId, model, entity, partialTick, d, limbSwing, limbSwingAmount, netHeadYaw, headPitch);
                    ranAnyCustom = true;
                }
            }
        }

        // Fallback if a custom pack has no JS renderer
        if (!ranAnyCustom) {
            float flight = data.getInterpolatedFloat("fiskheroes:flight_timer", partialTick);
            if (flight > 0.01F) {
                JSRendererProxies.AnimationData d = ANIM_DATA_TL.get();
                d.reset();
                d.load(0, flight);
                d.load(1, data.getInterpolatedFloat("fiskheroes:flight_boost_timer", partialTick));
                runOnModel("fiskheroes:flight/default.anim.json", model, entity, partialTick, d, limbSwing, limbSwingAmount, netHeadYaw, headPitch);
            }
            float aiming = data.getInterpolatedFloat("fiskheroes:aiming_timer", partialTick);
            if (aiming > 0.01F) {
                JSRendererProxies.AnimationData d = ANIM_DATA_TL.get();
                d.reset();
                d.load(aiming);
                runOnModel("fiskheroes:aiming", model, entity, partialTick, d, limbSwing, limbSwingAmount, netHeadYaw, headPitch);
            }
        }

        model.hat.copyFrom(model.head);
        if (model instanceof PlayerModel<?> pm) {
            pm.jacket.copyFrom(pm.body);
            pm.rightSleeve.copyFrom(pm.rightArm);
            pm.leftSleeve.copyFrom(pm.leftArm);
            pm.rightPants.copyFrom(pm.rightLeg);
            pm.leftPants.copyFrom(pm.leftLeg);
        }
    }

    private static boolean evalCondition(JSRendererProxies.JSResource anim, JSEntity jsEnt) {
        if (anim.conditionFunc == null) return true;
        try {
            Object res = anim.conditionFunc.call(null, jsEnt);
            if (res == null) return false;
            if (res instanceof Boolean b) return b;
            if (res instanceof Number n) {
                double d = n.doubleValue();
                return d != 0.0 && !Double.isNaN(d);
            }
            if (res instanceof String s) return !s.isEmpty();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean evalData(JSRendererProxies.JSResource anim, JSEntity jsEnt, JSRendererProxies.AnimationData out) {
        if (anim.dataFunc == null) return false;
        try {
            anim.dataFunc.call(null, jsEnt, out);
            // Check if any animation weight slot is meaningfully active
            if (Math.abs(out.singleValue) > 0.002) return true;
            for (double v : out.slots) {
                if (Math.abs(v) > 0.002) return true;
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static ScriptWithListener getPooledScript(String scriptId) {
        String key = FskAnimationRegistry.normalizeKey(scriptId);
        return SCRIPT_POOL.computeIfAbsent(key, k -> {
            Script s = FskAnimationRegistry.INSTANCE.createFresh(k);
            return s != null ? new ScriptWithListener(s) : null;
        });
    }

    private static void runForOutputsOnly(String scriptId, LivingEntity entity, float yBodyRot, float partialTick,
                                          JSRendererProxies.AnimationData animData, List<OutCmd> outCollector) {
        runForOutputsOnly(scriptId, entity, yBodyRot, partialTick, animData, outCollector, false);
    }

    private static void runForOutputsOnly(String scriptId, LivingEntity entity, float yBodyRot, float partialTick,
                                          JSRendererProxies.AnimationData animData, List<OutCmd> outCollector,
                                          boolean wantFirstPerson) {
        ScriptWithListener entry = getPooledScript(scriptId);
        if (entry == null) return;
        synchronized (entry) {
            entry.resetCapture();
            bindCommonVars(entry.script, entity, yBodyRot, partialTick, animData, 0.0F, 0.0F, 0.0F, entity.getXRot());
            entry.script.run();
            outCollector.addAll(wantFirstPerson ? entry.capturedFp : entry.captured);
        }
    }

    private static void runOnModel(String scriptId, HumanoidModel<?> model, LivingEntity entity, float partialTick,
                                   JSRendererProxies.AnimationData animData, float limbSwing, float limbSwingAmount,
                                   float netHeadYaw, float headPitch) {
        ScriptWithListener entry = getPooledScript(scriptId);
        if (entry == null) return;
        synchronized (entry) {
            entry.resetCapture();
            float bodyYaw = Mth.lerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
            bindCommonVars(entry.script, entity, bodyYaw, partialTick, animData, limbSwing, limbSwingAmount, netHeadYaw, headPitch);

            PartBinding head = bindPart(entry.script, "head", model.head);
            PartBinding body = bindPart(entry.script, "body", model.body);
            PartBinding rightArm = bindPart(entry.script, "rightArm", model.rightArm);
            PartBinding leftArm = bindPart(entry.script, "leftArm", model.leftArm);
            PartBinding rightLeg = bindPart(entry.script, "rightLeg", model.rightLeg);
            PartBinding leftLeg = bindPart(entry.script, "leftLeg", model.leftLeg);

            entry.script.run();

            head.applyTo(model.head);
            body.applyTo(model.body);
            rightArm.applyTo(model.rightArm);
            leftArm.applyTo(model.leftArm);
            rightLeg.applyTo(model.rightLeg);
            leftLeg.applyTo(model.leftLeg);
        }
    }

    private static void bindCommonVars(Script script, LivingEntity entity, float bodyYaw, float partialTick,
                                       JSRendererProxies.AnimationData animData, float limbSwing, float limbSwingAmount,
                                       float netHeadYaw, float headPitch) {
        // Compute real per-tick velocity (works reliably on both local and remote players)
        double mx = entity.getX() - entity.xo;
        double my = entity.getY() - entity.yo;
        double mz = entity.getZ() - entity.zo;
        Vec3 dm = entity.getDeltaMovement();
        if (mx * mx + my * my + mz * mz < 1e-6 && dm.lengthSqr() > 1e-6) {
            mx = dm.x;
            my = dm.y;
            mz = dm.z;
        }
        Vec3 look = entity.getViewVector(partialTick);
        HeroEntityData hData = entity.getData(ModAttachments.HERO_DATA);
        float scale = Math.max(0.0625F, hData.getInterpolatedFloat("fiskheroes:scale", partialTick));

        script.assign("data", animData.singleValue);
        for (int i = 0; i < animData.slots.length; i++) {
            script.assign("data_" + i, animData.slots[i]);
        }
        if (!animData.isSlotLoaded(2)) {
            script.assign("data_2", scale);
        }
        script.assign("limbSwing", limbSwing);
        script.assign("limbSwingAmount", limbSwingAmount);
        script.assign("ticks", entity.tickCount + partialTick);
        script.assign("pitch", Mth.lerp(partialTick, entity.xRotO, entity.getXRot()));
        script.assign("yaw", Mth.lerp(partialTick, entity.yRotO, entity.getYRot()));
        script.assign("bodyYaw", bodyYaw);
        script.assign("motX", mx);
        script.assign("motY", my);
        script.assign("motZ", mz);
        script.assign("vel", Math.sqrt(mx * mx + my * my + mz * mz));
        script.assign("lookX", look.x);
        script.assign("lookY", look.y);
        script.assign("lookZ", look.z);
    }

    private static PartBinding bindPart(Script script, String prefix, ModelPart part) {
        return new PartBinding(
                script.assign(prefix + "_rotX", part.xRot),
                script.assign(prefix + "_rotY", part.yRot),
                script.assign(prefix + "_rotZ", part.zRot),
                script.assign(prefix + "_posX", part.x),
                script.assign(prefix + "_posY", part.y),
                script.assign(prefix + "_posZ", part.z)
        );
    }

    private record PartBinding(Var rotX, Var rotY, Var rotZ, Var posX, Var posY, Var posZ) {
        void applyTo(ModelPart part) {
            if (rotX != null) part.xRot = (float) rotX.getAsDouble();
            if (rotY != null) part.yRot = (float) rotY.getAsDouble();
            if (rotZ != null) part.zRot = (float) rotZ.getAsDouble();
            if (posX != null) part.x = (float) posX.getAsDouble();
            if (posY != null) part.y = (float) posY.getAsDouble();
            if (posZ != null) part.z = (float) posZ.getAsDouble();
        }
    }

    private record OutCmd(String channel, double[] args) {}

    private static final class ScriptWithListener {
        final Script script;
        final List<OutCmd> captured = new ArrayList<>();
        final List<OutCmd> capturedFp = new ArrayList<>();
        boolean firstPerson = false;

        ScriptWithListener(Script script) {
            this.script = script;
            this.script.addListener((channel, args) -> {
                if ("firstPerson".equals(channel)) {
                    this.firstPerson = args.length > 0 && args[0] != 0.0;
                } else if ("pivot".equals(channel) || "rotate".equals(channel) || "translate".equals(channel)) {
                    (this.firstPerson ? this.capturedFp : this.captured).add(new OutCmd(channel, args.clone()));
                }
            });
        }

        void resetCapture() {
            captured.clear();
            capturedFp.clear();
            firstPerson = false;
        }
    }
}
