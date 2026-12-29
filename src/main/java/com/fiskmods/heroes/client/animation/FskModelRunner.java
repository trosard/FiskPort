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
        model.hat.xScale = 1.0F;
        model.hat.yScale = 1.0F;
        model.hat.zScale = 1.0F;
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
        boolean headwearModified = false;
        if (spec != null && !spec.getSortedAnimations().isEmpty()) {
            JSEntity jsEnt = JSEntity.wrap(entity);
            JSRendererProxies.AnimationData animData = ANIM_DATA_TL.get();
            for (JSRendererProxies.JSResource anim : spec.getSortedAnimations()) {
                if (anim.key == null || anim.key.isEmpty()) continue;
                if (!evalCondition(anim, jsEnt)) continue;
                animData.reset();
                if (!evalData(anim, jsEnt, animData)) continue;
                headwearModified |= runOnModel(anim.key, model, entity, partialTick, animData, limbSwing, limbSwingAmount, netHeadYaw, headPitch);
                ranAnyCustom = true;
            }
        }

        // Wall crawling is a built-in universal animation not always listed in hero_basic.js
        float wallCrawl = data.getInterpolatedFloat("fiskheroes:wall_crawling_timer", partialTick);
        if (wallCrawl > 0.01F) {
            JSRendererProxies.AnimationData d = ANIM_DATA_TL.get();
            d.reset();
            d.load(wallCrawl);
            headwearModified |= runOnModel("fiskheroes:crawl_wall", model, entity, partialTick, d, limbSwing, limbSwingAmount, netHeadYaw, headPitch);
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
                    headwearModified |= runOnModel(scriptId, model, entity, partialTick, d, limbSwing, limbSwingAmount, netHeadYaw, headPitch);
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
                headwearModified |= runOnModel("fiskheroes:flight/default.anim.json", model, entity, partialTick, d, limbSwing, limbSwingAmount, netHeadYaw, headPitch);
            }
            float aiming = data.getInterpolatedFloat("fiskheroes:aiming_timer", partialTick);
            if (aiming > 0.01F) {
                JSRendererProxies.AnimationData d = ANIM_DATA_TL.get();
                d.reset();
                d.load(aiming);
                headwearModified |= runOnModel("fiskheroes:aiming", model, entity, partialTick, d, limbSwing, limbSwingAmount, netHeadYaw, headPitch);
            }
        }

        if (!headwearModified) {
            model.hat.copyFrom(model.head);
        }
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
        if (anim.dataFunc == null) return true;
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
            float limbSwing = entity.walkAnimation.position(partialTick);
            float limbSwingAmount = entity.walkAnimation.speed(partialTick);
            bindCommonVars(entry.script, entity, yBodyRot, partialTick, animData, limbSwing, limbSwingAmount, 0.0F, entity.getXRot());
            entry.script.run();
            outCollector.addAll(wantFirstPerson ? entry.capturedFp : entry.captured);
        }
    }

    /**
     * Evaluates a 1.7.10 {@code WingAnimation} {@code .fsk} script against {@code entity} and writes
     * the resulting wing angles (radians) into {@code out12} in order:
     * {@code [0]=right_flexY, [1]=right_flexZ, [2]=right_rotX, [3]=right_rotY, [4]=right_rotZ,
     * [5]=left_flexY, [6]=left_flexZ, [7]=left_rotX, [8]=left_rotY, [9]=left_rotZ}.
     */
    public static void runWingAnimation(String scriptId, LivingEntity entity, float partialTick,
                                        JSRendererProxies.AnimationData animData, float[] out12) {
        if (scriptId == null || scriptId.isEmpty() || entity == null || out12 == null || out12.length < 10) return;
        ScriptWithListener entry = getPooledScript(scriptId);
        if (entry == null) return;
        synchronized (entry) {
            entry.resetCapture();
            float bodyYaw = Mth.lerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
            float limbSwing = entity.walkAnimation.position(partialTick);
            float limbSwingAmount = entity.walkAnimation.speed(partialTick);
            bindCommonVars(entry.script, entity, bodyYaw, partialTick,
                    animData != null ? animData : ANIM_DATA_TL.get(),
                    limbSwing, limbSwingAmount, 0.0F, entity.getXRot());

            Var rightFlexY = entry.script.assign("right_flexY", out12[0]);
            Var rightFlexZ = entry.script.assign("right_flexZ", out12[1]);
            Var rightRotX = entry.script.assign("right_rotX", out12[2]);
            Var rightRotY = entry.script.assign("right_rotY", out12[3]);
            Var rightRotZ = entry.script.assign("right_rotZ", out12[4]);
            Var leftFlexY = entry.script.assign("left_flexY", out12[5]);
            Var leftFlexZ = entry.script.assign("left_flexZ", out12[6]);
            Var leftRotX = entry.script.assign("left_rotX", out12[7]);
            Var leftRotY = entry.script.assign("left_rotY", out12[8]);
            Var leftRotZ = entry.script.assign("left_rotZ", out12[9]);

            entry.script.run();

            if (rightFlexY != null) out12[0] = (float) rightFlexY.getAsDouble();
            if (rightFlexZ != null) out12[1] = (float) rightFlexZ.getAsDouble();
            if (rightRotX != null) out12[2] = (float) rightRotX.getAsDouble();
            if (rightRotY != null) out12[3] = (float) rightRotY.getAsDouble();
            if (rightRotZ != null) out12[4] = (float) rightRotZ.getAsDouble();
            if (leftFlexY != null) out12[5] = (float) leftFlexY.getAsDouble();
            if (leftFlexZ != null) out12[6] = (float) leftFlexZ.getAsDouble();
            if (leftRotX != null) out12[7] = (float) leftRotX.getAsDouble();
            if (leftRotY != null) out12[8] = (float) leftRotY.getAsDouble();
            if (leftRotZ != null) out12[9] = (float) leftRotZ.getAsDouble();
        }
    }

    private static boolean runOnModel(String scriptId, HumanoidModel<?> model, LivingEntity entity, float partialTick,
                                      JSRendererProxies.AnimationData animData, float limbSwing, float limbSwingAmount,
                                      float netHeadYaw, float headPitch) {
        ScriptWithListener entry = getPooledScript(scriptId);
        if (entry == null) return false;
        synchronized (entry) {
            entry.resetCapture();
            float bodyYaw = Mth.lerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
            bindCommonVars(entry.script, entity, bodyYaw, partialTick, animData, limbSwing, limbSwingAmount, netHeadYaw, headPitch);

            float prevHatXRot = model.hat.xRot, prevHatYRot = model.hat.yRot, prevHatZRot = model.hat.zRot;
            float prevHatX = model.hat.x, prevHatY = model.hat.y, prevHatZ = model.hat.z;

            PartBinding head = bindPart(entry.script, "head", model.head);
            PartBinding headwear = bindPart(entry.script, "headwear", model.hat);
            PartBinding body = bindPart(entry.script, "body", model.body);
            PartBinding rightArm = bindPart(entry.script, "rightArm", model.rightArm);
            PartBinding leftArm = bindPart(entry.script, "leftArm", model.leftArm);
            PartBinding rightLeg = bindPart(entry.script, "rightLeg", model.rightLeg);
            PartBinding leftLeg = bindPart(entry.script, "leftLeg", model.leftLeg);

            entry.script.run();

            head.applyTo(model.head);
            headwear.applyTo(model.hat);
            body.applyTo(model.body);
            rightArm.applyTo(model.rightArm);
            leftArm.applyTo(model.leftArm);
            rightLeg.applyTo(model.rightLeg);
            leftLeg.applyTo(model.leftLeg);

            if (!headwear.hasAnyBinding()) return false;
            boolean changedFromBefore = Math.abs(model.hat.xRot - prevHatXRot) > 1e-5F
                    || Math.abs(model.hat.yRot - prevHatYRot) > 1e-5F
                    || Math.abs(model.hat.zRot - prevHatZRot) > 1e-5F
                    || Math.abs(model.hat.x - prevHatX) > 1e-5F
                    || Math.abs(model.hat.y - prevHatY) > 1e-5F
                    || Math.abs(model.hat.z - prevHatZ) > 1e-5F;
            boolean differsFromHead = Math.abs(model.hat.xRot - model.head.xRot) > 1e-5F
                    || Math.abs(model.hat.yRot - model.head.yRot) > 1e-5F
                    || Math.abs(model.hat.zRot - model.head.zRot) > 1e-5F
                    || Math.abs(model.hat.x - model.head.x) > 1e-5F
                    || Math.abs(model.hat.y - model.head.y) > 1e-5F
                    || Math.abs(model.hat.z - model.head.z) > 1e-5F;
            return changedFromBefore || differsFromHead;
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

        script.assign("data", animData.singleValue);
        for (int i = 0; i < animData.slots.length; i++) {
            script.assign("data_" + i, animData.slots[i]);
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
        boolean hasAnyBinding() {
            return rotX != null || rotY != null || rotZ != null || posX != null || posY != null || posZ != null;
        }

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
