package com.fiskmods.heroes.client;

import com.fiskmods.heroes.client.animation.HeroAnimationState;
import com.fiskmods.heroes.client.gui.DisguiseScreen;
import com.fiskmods.heroes.client.screen.wheel.SpellSequenceHud;
import com.fiskmods.heroes.client.screen.wheel.SpellWheelScreen;
import com.fiskmods.heroes.client.screen.wheel.UtilityBeltWheelHud;
import com.fiskmods.heroes.client.screen.wheel.WeaponWheelScreen;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroSpellEquipment;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import com.fiskmods.heroes.common.hero.ModifierEntry;
import com.fiskmods.heroes.common.item.weapon.ItemFirearm;
import com.fiskmods.heroes.common.item.weapon.ItemFiskTagWeapon;
import com.fiskmods.heroes.common.item.weapon.FiskTagWeaponRegistry;
import com.fiskmods.heroes.common.network.AbilityActionPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Handles all FiskHeroes client inputs faithfully to original 1.7.10 controls:
 * - Ability keys 1-5 (press & release)
 * - Authentic blooming Spell Wheel (`SPELL_MENU`) + W/A/S/D Spell Sequence minigame
 * - Authentic 80-degree 3D-tilted Utility Belt / Web Shooter Wheel (`UTILITY_BELT` hold+scroll / tap toggle)
 * - Authentic Weapon Radial Wheel (`WEAPON` hold on heroes with 2+ weapons)
 * - Mask toggle, double-tap Space Controlled Flight, right-click powers & shield blocking
 */
public class ClientInputHandler {
    private final boolean[] prevAbilityState = new boolean[5];
    private boolean prevJumpDown = false;
    private int jumpTapTicks = 0;
    private boolean prevLeftDown = false;
    private boolean prevRightDown = false;
    private int leftTapTicks = 0;
    private int rightTapTicks = 0;
    private boolean prevRightClickBlocking = false;
    private boolean prevBeltDown = false;
    private boolean beltScrolledDuringHold = false;
    private boolean prevSpeedKeyDown = false;
    private boolean speedScrolledDuringHold = false;
    private boolean prevLeftClickAbilityDown = false;

    @SubscribeEvent
    public void onClientTick(ClientTickEvent.Post event) {
        HeroAnimationState.tickClient();
        SpellSequenceHud.tickClient();
        HeroHudOverlay.tickClient();

        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) {
            for (int i = 0; i < prevAbilityState.length; i++) {
                prevAbilityState[i] = false;
            }
            prevRightClickBlocking = false;
            prevBeltDown = false;
            beltScrolledDuringHold = false;
            prevSpeedKeyDown = false;
            speedScrolledDuringHold = false;
            prevLeftClickAbilityDown = false;
            resetBarrelRollState();
            UtilityBeltWheelHud.setHeld(false);
            return;
        }
        Hero hero = HeroTracker.get(player);
        UtilityBeltWheelHud.tickClient(mc, player, hero);

        if (mc.screen != null) {
            releaseAllHeldInputs();
            return;
        }
        if (hero == null) {
            releaseAllHeldInputs();
            return;
        }

        while (SHKeyBinds.MASK.consumeClick()) {
            PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_TOGGLE_MASK, 0, true));
        }

        while (SHKeyBinds.WEAPON.consumeClick()) {
            if (!HeroTracker.canEquipWeapon(player, hero)) continue;
            List<Hero.WeaponEntry> entries = hero.getWeaponEntries();
            ItemStack[] weapons = HeroTracker.getEquippedWeapons(player, hero);
            if (entries.size() == 1) {
                PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_EQUIP_WEAPON, 0, true));
                continue;
            }
            List<WeaponWheelScreen.WeaponSlot> slots = new ArrayList<>();
            for (int i = 0; i < entries.size(); i++) {
                ItemStack stored = (weapons != null && i < weapons.length && weapons[i] != null) ? weapons[i] : ItemStack.EMPTY;
                boolean available = !stored.isEmpty();
                ItemStack display = available ? stored : entries.get(i).resolveTemplate();
                if (display.isEmpty()) {
                    display = new ItemStack(net.minecraft.world.item.Items.BARRIER);
                }
                slots.add(new WeaponWheelScreen.WeaponSlot(i, display, available));
            }
            if (!slots.isEmpty()) {
                mc.setScreen(new WeaponWheelScreen(slots));
            }
        }

        // Utility Belt / Web Shooter 3D wheel hold vs quick tap toggle (only when UTILITY_BELT is the ACTIVE keybind!)
        boolean hasBelt = hero.hasEnabledModifier(player, Modifier.EQUIPMENT)
                && !HeroSpellEquipment.getEquipment(player, hero).isEmpty();
        boolean beltDown = hasBelt && hero.isKeyBindActive(player, "UTILITY_BELT") && isKeyForIdHeld(hero, "UTILITY_BELT");
        UtilityBeltWheelHud.setHeld(beltDown);
        if (beltDown && !prevBeltDown) {
            beltScrolledDuringHold = false;
        } else if (!beltDown && prevBeltDown) {
            if (!beltScrolledDuringHold) {
                HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
                int cur = data.getByte("fiskheroes:utility_belt_type");
                int prev = Math.max(0, data.getByte("fiskheroes:prev_utility_belt_type"));
                int maxIdx = Math.max(0, HeroSpellEquipment.getEquipment(player, hero).size() - 1);
                int next = cur < 0 ? Math.min(prev, maxIdx) : -1;
                PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_SELECT_BELT, next, true));
            }
            beltScrolledDuringHold = false;
        }
        prevBeltDown = beltDown;

        // Super Speed hold-vs-tap toggle (1.7.10 KeyReleaseToggleSpeed)
        updateSuperSpeedHoldState(player, hero);

        // Block ability keys while afflicted with synced Tutridium poison (1.7.10 ClientInputHandler:232)
        HeroEntityData dataCheck = player.getData(ModAttachments.HERO_DATA);
        boolean tutridiumLocked = dataCheck.hasStatusEffect("tutridium")
                || player.getPersistentData().getInt("fiskheroes_effect_tutridium") > 0;
        if (!tutridiumLocked) {
            pollAbilityKeys(mc, player, hero, hasBelt);
        }

        // Double-tap Space toggles FiskHeroes Controlled Flight or Tentacle Climbing Lift; single Space releases Web Rope or toggles Gliding
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        ModifierEntry tentMod = hero.getEnabledModifier(player, Modifier.TENTACLES);
        float tentClimbRange = 0.0F;
        float tentClimbSpeed = 0.1F;
        int tentMinAnchors = 2;
        if (tentMod != null && tentMod.getObject("climbing") != null) {
            var cObj = tentMod.getObject("climbing");
            tentClimbRange = cObj.has("range") && cObj.get("range").isJsonPrimitive() ? cObj.get("range").getAsFloat() : 0.0F;
            tentClimbSpeed = cObj.has("speed") && cObj.get("speed").isJsonPrimitive() ? cObj.get("speed").getAsFloat() : 0.1F;
            tentMinAnchors = cObj.has("minAnchorPoints") && cObj.get("minAnchorPoints").isJsonPrimitive() ? cObj.get("minAnchorPoints").getAsInt() : 2;
        }
        boolean hasDeployedTentacles = tentMod != null
                && data.getRaw("fiskheroes:tentacles") instanceof com.fiskmods.heroes.pack.accessor.JSDataManager.JSTagList tl
                && !tl.isEmpty();
        boolean hasCtrlOrStdFlight = hero.hasEnabledModifier(player, Modifier.CONTROLLED_FLIGHT)
                || hero.hasEnabledModifier(player, Modifier.FLIGHT);
        boolean hasPropFlight = hero.hasEnabledModifier(player, Modifier.PROPELLED_FLIGHT);
        boolean hasFlight = hasCtrlOrStdFlight || hasPropFlight;
        ModifierEntry glideMod = hero.getEnabledModifier(player, Modifier.GLIDING);
        boolean hasAnyGlide = glideMod != null;
        boolean canJumpGlide = glideMod != null && glideMod.getBoolean("canJumpActivate", true);
        boolean jumpDown = mc.options.keyJump.isDown();
        if (jumpTapTicks > 0) jumpTapTicks--;
        if (jumpDown && !prevJumpDown) {
            if (hasDeployedTentacles && tentClimbRange > 0.0F && jumpTapTicks > 0) {
                PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_TOGGLE_TENTACLE_LIFT, 0, true));
                jumpTapTicks = 0;
            } else if (data.getInt("fiskheroes:web_rope_id") >= 0 && !player.onGround()) {
                PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_WEB_RELEASE, 0, true));
            } else {
                boolean isFlying = data.getBool("fiskheroes:flying") || player.getAbilities().flying;
                if (hasCtrlOrStdFlight) {
                    if (jumpTapTicks > 0 && (!player.onGround() || !player.getAbilities().mayfly)) {
                        PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_TOGGLE_FLIGHT, 0, true));
                        jumpTapTicks = 0;
                    } else {
                        jumpTapTicks = 8;
                        if (canJumpGlide && !player.onGround() && !isFlying) {
                            PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_TOGGLE_GLIDE, 0, true));
                        }
                    }
                } else if (hasAnyGlide && !canJumpGlide && !player.onGround() && !isFlying && jumpTapTicks > 0) {
                    // Double-tap Space always toggles gliding even when canJumpActivate is false (Spider-Man Web Wings!)
                    PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_TOGGLE_GLIDE, 0, true));
                    jumpTapTicks = 0;
                } else {
                    jumpTapTicks = (hasDeployedTentacles && tentClimbRange > 0.0F) || (hasAnyGlide && !canJumpGlide) ? 8 : 0;
                    if (canJumpGlide && !player.onGround() && !isFlying) {
                        PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_TOGGLE_GLIDE, 0, true));
                    }
                }
            }
        }
        // Hold-Space Jetpack thrust for PROPELLED_FLIGHT (1.7.10 ModifierPropelledFlight)
        if (hasPropFlight && !player.getAbilities().flying && !player.onGround() && jumpDown) {
            net.minecraft.world.phys.Vec3 dm = player.getDeltaMovement();
            double thrust = player.isSprinting() ? 0.12 : 0.18;
            player.setDeltaMovement(dm.x, Math.min(0.65, dm.y + thrust), dm.z);
            player.resetFallDistance();
        }
        prevJumpDown = jumpDown;

        // 1:1 1.7.10 Tentacle climbing lift movement physics
        if (hasDeployedTentacles && tentClimbRange > 0.0F
                && data.getBool("fiskheroes:tentacle_lift")
                && data.getFloat("fiskheroes:tentacle_extend_timer") >= 1.0F
                && !player.getAbilities().flying) {
            var idList = (com.fiskmods.heroes.pack.accessor.JSDataManager.JSTagList) data.getRaw("fiskheroes:tentacles");
            int anchored = 0;
            for (int i = 0; i < idList.size(); i++) {
                if (idList.get(i) instanceof Number n
                        && player.level().getEntity(n.intValue()) instanceof com.fiskmods.heroes.common.entity.EntityTentacle tent
                        && tent.isAnchored()) {
                    anchored++;
                }
            }
            if (anchored >= tentMinAnchors) {
                float speed = player.isInWater() ? tentClimbSpeed * 0.7F : tentClimbSpeed;
                double antiGrav = player.isInWater() ? 0.02 : 0.078;
                net.minecraft.world.phys.Vec3 dm = player.getDeltaMovement();
                double vy = (dm.y + antiGrav) * 0.9;
                if (jumpDown) vy += speed;
                if (mc.options.keyShift.isDown()) vy -= speed;
                if (player.isSprinting()) speed *= 1.2F;
                float strafe = player.xxa;
                float fwd = player.zza;
                float yawRad = (float) Math.toRadians(player.getYRot());
                double vx = dm.x * 0.9;
                double vz = dm.z * 0.9;
                double len = Math.sqrt(strafe * strafe + fwd * fwd);
                if (len > 0.01) {
                    float f = speed / (float) Math.max(1.0, len);
                    vx += (strafe * Math.cos(yawRad) - fwd * Math.sin(yawRad)) * f;
                    vz += (fwd * Math.cos(yawRad) + strafe * Math.sin(yawRad)) * f;
                }
                player.setDeltaMovement(vx, vy, vz);
                player.resetFallDistance();
            }
        }

        // Double-tap Left / Right triggers Controlled Flight Barrel Roll while sprinting/boosting
        boolean controlledFlying = data.getBool("fiskheroes:flying")
                && hero.hasEnabledModifier(player, Modifier.CONTROLLED_FLIGHT)
                && (player.isSprinting() || data.getFloat("fiskheroes:flight_boost_timer") > 0.1F);
        boolean leftDown = mc.options.keyLeft.isDown();
        boolean rightDown = mc.options.keyRight.isDown();
        if (leftTapTicks > 0) leftTapTicks--;
        if (rightTapTicks > 0) rightTapTicks--;
        if (controlledFlying) {
            if (leftDown && !prevLeftDown) {
                if (leftTapTicks > 0) {
                    PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_BARREL_ROLL, -1, true));
                    leftTapTicks = 0;
                } else {
                    leftTapTicks = 7;
                    rightTapTicks = 0;
                }
            }
            if (rightDown && !prevRightDown) {
                if (rightTapTicks > 0) {
                    PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_BARREL_ROLL, 1, true));
                    rightTapTicks = 0;
                } else {
                    rightTapTicks = 7;
                    leftTapTicks = 0;
                }
            }
        } else {
            leftTapTicks = 0;
            rightTapTicks = 0;
        }
        prevLeftDown = leftDown;
        prevRightDown = rightDown;

        // Shield right-click blocking state sync
        boolean wantsBlock = hero.hasEnabledModifier(player, Modifier.SHIELD)
                && data.getBool("fiskheroes:shield")
                && mc.options.keyUse.isDown()
                && player.getMainHandItem().isEmpty();
        if (wantsBlock != prevRightClickBlocking) {
            prevRightClickBlocking = wantsBlock;
            PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_SHIELD_BLOCK, 0, wantsBlock));
        }
    }

    private void pollAbilityKeys(Minecraft mc, Player player, Hero hero, boolean hasBelt) {
        for (int i = 0; i < 5; i++) {
            boolean down = SHKeyBinds.ABILITIES[i].isDown();
            if (down != prevAbilityState[i]) {
                prevAbilityState[i] = down;
                int slot = i + 1;

                // Open blooming Spell Wheel directly on pressing SPELL_MENU key
                if (down && hero.getKeyBindsMatching(slot).contains("SPELL_MENU")
                        && hero.isKeyBindActive(player, "SPELL_MENU")) {
                    List<HeroSpellEquipment.SpellEntry> spells = HeroSpellEquipment.getSpells(player, hero);
                    if (!spells.isEmpty()) {
                        mc.setScreen(new SpellWheelScreen(spells));
                        continue;
                    }
                }

                // Open 1.7.10-style Disguise username picker directly on SHAPE_SHIFT press
                if (down && hero.getKeyBindsMatching(slot).contains("SHAPE_SHIFT")
                        && hero.isKeyBindActive(player, "SHAPE_SHIFT")) {
                    mc.setScreen(new DisguiseScreen());
                    continue;
                }

                // Intercept SUPER_SPEED press/release locally only when SUPER_SPEED is the active keybind on this slot
                if (hero.hasEnabledModifier(player, Modifier.SUPER_SPEED)
                        && hero.getKeyBindsMatching(slot).contains("SUPER_SPEED")
                        && hero.isKeyBindActive(player, "SUPER_SPEED")) {
                    continue;
                }

                // Intercept UTILITY_BELT press/release locally only when UTILITY_BELT is the active keybind on this slot
                if (hasBelt && hero.getKeyBindsMatching(slot).contains("UTILITY_BELT")
                        && hero.isKeyBindActive(player, "UTILITY_BELT")) {
                    continue;
                }

                PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_ABILITY_KEY, slot, down));
            }
        }

        // Poll Left-Click (keyAttack) when hero binds slot -1 (e.g. "AIM")
        if (!hero.getKeyBindsMatching(-1).isEmpty()) {
            boolean lmbDown = mc.options.keyAttack.isDown();
            if (lmbDown != prevLeftClickAbilityDown) {
                prevLeftClickAbilityDown = lmbDown;
                PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_ABILITY_KEY, -1, lmbDown));
            }
        } else if (prevLeftClickAbilityDown) {
            prevLeftClickAbilityDown = false;
            PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_ABILITY_KEY, -1, false));
        }
    }

    @SubscribeEvent
    public void onKeyInput(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_REPEAT) return;
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (mc.screen != null || player == null) return;
        if (event.getAction() == GLFW.GLFW_PRESS && SpellSequenceHud.isActive()) {
            SpellSequenceHud.onKeyInput(event.getKey());
        }
        Hero hero = HeroTracker.get(player);
        // Edge-triggered Gun Reload on R (unless an active hero ability key is rebound to R)
        if (event.getAction() == GLFW.GLFW_PRESS
                && event.getKey() == GLFW.GLFW_KEY_R
                && isHoldingRangedGun(player)
                && !hasActiveHeroAbilityOnKey(hero, GLFW.GLFW_KEY_R)) {
            int handParam = isRangedGunStack(player.getMainHandItem()) ? 0 : 1;
            PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_GUN_RELOAD, handParam, true));
            // Avoid double-triggering SHKeyBinds.MASK (also bound to R by default) while reloading a firearm
            if (SHKeyBinds.MASK.getKey().getType() == InputConstants.Type.KEYSYM
                    && SHKeyBinds.MASK.getKey().getValue() == GLFW.GLFW_KEY_R) {
                while (SHKeyBinds.MASK.consumeClick()) {
                    // consumed in favor of weapon reload
                }
            }
        }
        if (hero != null) {
            boolean hasBelt = hero.hasEnabledModifier(player, Modifier.EQUIPMENT)
                    && !HeroSpellEquipment.getEquipment(player, hero).isEmpty();
            updateSuperSpeedHoldState(player, hero);

            // Block ability keys while afflicted with synced Tutridium poison (1.7.10 ClientInputHandler:232)
            HeroEntityData dataCheck = player.getData(ModAttachments.HERO_DATA);
            boolean tutridiumLocked = dataCheck.hasStatusEffect("tutridium")
                    || player.getPersistentData().getInt("fiskheroes_effect_tutridium") > 0;
            if (!tutridiumLocked) {
                pollAbilityKeys(mc, player, hero, hasBelt);
            }
        }
    }

    private void updateSuperSpeedHoldState(Player player, Hero hero) {
        boolean hasSuperSpeed = hero.hasEnabledModifier(player, Modifier.SUPER_SPEED);
        boolean speedKeyDown = hasSuperSpeed && hero.isKeyBindActive(player, "SUPER_SPEED") && isKeyForIdHeld(hero, "SUPER_SPEED");
        if (speedKeyDown && !prevSpeedKeyDown) {
            speedScrolledDuringHold = false;
        } else if (!speedKeyDown && prevSpeedKeyDown) {
            if (!speedScrolledDuringHold) {
                int slot = hero.getKeyBinding("SUPER_SPEED");
                if (slot >= 1 && slot <= 5) {
                    PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_ABILITY_KEY, slot, true));
                    PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_ABILITY_KEY, slot, false));
                }
            }
            speedScrolledDuringHold = false;
        }
        prevSpeedKeyDown = speedKeyDown;
    }

    @SubscribeEvent
    public void onRightClickInteract(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.screen != null) return;
        Hero hero = HeroTracker.get(player);
        if (hero == null) return;
        if (event.isAttack()) {
            for (String keyId : hero.getKeyBindsMatching(-1)) {
                if (hero.isKeyBindActive(player, keyId)) {
                    event.setSwingHand(false);
                    event.setCanceled(true);
                    return;
                }
            }
            return;
        }
        if (!event.isUseItem()) return;
        if (!player.getMainHandItem().isEmpty()) return;

        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        boolean aiming = data.getBool("fiskheroes:aiming");
        boolean speedVortex = hero.hasEnabledModifier(player, Modifier.SUPER_SPEED)
                && data.getBool("fiskheroes:speeding")
                && player.isShiftKeyDown();
        boolean webSwinging = data.getBool("fiskheroes:web_swinging") && hero.hasEnabledModifier(player, Modifier.WEB_SWINGING);
        boolean hasBelt = hero.hasEnabledModifier(player, Modifier.EQUIPMENT) && data.getByte("fiskheroes:utility_belt_type") >= 0;
        boolean groundSmash = (hero.hasEnabledModifier(player, Modifier.GROUND_SMASH) && isKeyForIdHeld(hero, "GROUND_SMASH"))
                || (hero.hasEnabledModifier(player, Modifier.EARTHQUAKE) && isKeyForIdHeld(hero, "EARTHQUAKE"));
        boolean nonAimRanged = !player.isShiftKeyDown() && !aiming && (
                hero.hasEnabledModifier(player, Modifier.LIGHTNING_CAST)
                        || hero.hasEnabledModifier(player, Modifier.FIREBALL)
                        || hero.hasEnabledModifier(player, Modifier.CRYOBALL)
                        || hero.hasEnabledModifier(player, Modifier.SPIKE_BURST)
                        || (hero.hasEnabledModifier(player, Modifier.ICICLES) && !data.getBool("fiskheroes:cryo_charging"))
                        || (hero.hasEnabledModifier(player, Modifier.ENERGY_MANIPULATION)
                        && data.getFloat("fiskheroes:energy_charge") >= 1.0F
                        && hero.getFuncBoolean(player, "canDischargeEnergy", true))
        );

        if (aiming || speedVortex || webSwinging || hasBelt || groundSmash || nonAimRanged) {
            PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_RIGHT_CLICK, 0, true));
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.screen != null) return;
        Hero hero = HeroTracker.get(player);
        if (hero == null) return;

        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        boolean adjustSpeed = hero.hasEnabledModifier(player, Modifier.SUPER_SPEED)
                && data.getBool("fiskheroes:speeding")
                && isKeyForIdHeld(hero, "SUPER_SPEED");
        boolean adjustSize = hero.hasEnabledModifier(player, Modifier.SIZE_MANIPULATION)
                && isKeyForIdHeld(hero, "SIZE_MANIPULATION");
        boolean adjustGravity = hero.hasEnabledModifier(player, Modifier.GRAVITY_MANIPULATION)
                && isKeyForIdHeld(hero, "GRAVITY_MANIPULATION");
        boolean adjustTentacleGrab = hero.hasEnabledModifier(player, Modifier.TENTACLES)
                && data.getInt("fiskheroes:grab_id") >= 0;
        boolean adjustTelekinesis = hero.hasEnabledModifier(player, Modifier.TELEKINESIS)
                && data.getBool("fiskheroes:telekinesis");
        boolean adjustBelt = hero.hasEnabledModifier(player, Modifier.EQUIPMENT)
                && !HeroSpellEquipment.getEquipment(player, hero).isEmpty()
                && isKeyForIdHeld(hero, "UTILITY_BELT");
        boolean adjustRappel = player.isShiftKeyDown() && data.getInt("fiskheroes:web_rope_id") >= 0;

        int delta = event.getScrollDeltaY() > 0 ? 1 : (event.getScrollDeltaY() < 0 ? -1 : 0);
        if (delta == 0) return;

        if (adjustRappel) {
            PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_WEB_RELEASE, delta, true));
            event.setCanceled(true);
        } else if (adjustBelt) {
            List<HeroSpellEquipment.EquipmentEntry> eqList = HeroSpellEquipment.getEquipment(player, hero);
            int cur = data.getByte("fiskheroes:utility_belt_type");
            int next = cur < 0 ? (delta > 0 ? 0 : eqList.size() - 1) : Math.floorMod(cur + delta, eqList.size());
            beltScrolledDuringHold = true;
            UtilityBeltWheelHud.notifyScroll(delta);
            data.setByte("fiskheroes:utility_belt_type", (byte) next);
            PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_SELECT_BELT, next, true));
            event.setCanceled(true);
        } else if (adjustSpeed || adjustSize || adjustGravity || adjustTentacleGrab || adjustTelekinesis) {
            if (adjustSpeed) {
                speedScrolledDuringHold = true;
            }
            PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_SCROLL_ABILITY, delta, true));
            event.setCanceled(true);
        }
    }

    private void releaseAllHeldInputs() {
        for (int i = 0; i < prevAbilityState.length; i++) {
            if (prevAbilityState[i]) {
                prevAbilityState[i] = false;
                PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_ABILITY_KEY, i + 1, false));
            }
        }
        if (prevRightClickBlocking) {
            prevRightClickBlocking = false;
            PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_SHIELD_BLOCK, 0, false));
        }
        if (prevLeftClickAbilityDown) {
            prevLeftClickAbilityDown = false;
            PacketDistributor.sendToServer(new AbilityActionPayload(AbilityActionPayload.ACTION_ABILITY_KEY, -1, false));
        }
        prevBeltDown = false;
        beltScrolledDuringHold = false;
        prevSpeedKeyDown = false;
        speedScrolledDuringHold = false;
        resetBarrelRollState();
        UtilityBeltWheelHud.setHeld(false);
    }

    private void resetBarrelRollState() {
        prevLeftDown = false;
        prevRightDown = false;
        leftTapTicks = 0;
        rightTapTicks = 0;
    }

    private static boolean isHoldingRangedGun(Player player) {
        return isRangedGunStack(player.getMainHandItem()) || isRangedGunStack(player.getOffhandItem());
    }

    private static boolean isRangedGunStack(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.getItem() instanceof ItemFirearm) return true;
        if (stack.getItem() instanceof ItemFiskTagWeapon) {
            FiskTagWeaponRegistry.WeaponDef def = ItemFiskTagWeapon.getWeaponDef(stack);
            return def != null && (def.hasProjectiles()
                    || "DOUBLE".equalsIgnoreCase(def.holdingPose())
                    || "DUAL".equalsIgnoreCase(def.holdingPose()));
        }
        return false;
    }

    private static boolean hasActiveHeroAbilityOnKey(Hero hero, int glfwKey) {
        if (hero == null) return false;
        for (int i = 0; i < 5; i++) {
            var mapped = SHKeyBinds.ABILITIES[i].getKey();
            if (mapped.getType() == InputConstants.Type.KEYSYM
                    && mapped.getValue() == glfwKey
                    && !hero.getKeyBindsMatching(i + 1).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private boolean isKeyForIdHeld(Hero hero, String keyId) {
        int slot = hero.getKeyBinding(keyId);
        if (slot < 1 || slot > 5) return false;
        return SHKeyBinds.ABILITIES[slot - 1].isDown();
    }
}
