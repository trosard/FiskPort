package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import com.fiskmods.heroes.common.hero.ModifierEntry;
import com.fiskmods.heroes.common.network.ModNetworking;
import com.fiskmods.heroes.common.sound.ModSounds;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Authentic pendulum web rope ported from Fisk's Superheroes 1.7.10 EntityWebRope.
 * Runs pendulum physics on both client (local player) and server for zero-lag swinging.
 */
public class EntityWebRope extends ThrowableProjectile {
    private static final EntityDataAccessor<Integer> OWNER_ID = SynchedEntityData.defineId(EntityWebRope.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> ATTACHED = SynchedEntityData.defineId(EntityWebRope.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> ROPE_LENGTH = SynchedEntityData.defineId(EntityWebRope.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> IS_PULL_WEB = SynchedEntityData.defineId(EntityWebRope.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> RAPPEL_DIR = SynchedEntityData.defineId(EntityWebRope.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HOOKED_ENTITY_ID = SynchedEntityData.defineId(EntityWebRope.class, EntityDataSerializers.INT);

    private int pullTicks = 0;
    private boolean released = false;
    private int maxLifetimeTicks = 600;

    public EntityWebRope(EntityType<? extends EntityWebRope> type, Level level) {
        super(type, level);
        this.noCulling = true;
    }

    public EntityWebRope(Level level, Player owner, boolean isPullWeb) {
        this(ModEntities.WEB_ROPE.get(), level);
        this.setOwner(owner);
        this.entityData.set(OWNER_ID, owner.getId());
        this.entityData.set(IS_PULL_WEB, isPullWeb);
        this.setPos(owner.getX(), owner.getEyeY() - 0.15, owner.getZ());

        // Disconnect any older active web rope owned by this player
        List<EntityWebRope> existing = level.getEntitiesOfClass(EntityWebRope.class,
                owner.getBoundingBox().inflate(128.0),
                r -> r != this && r.isAlive() && r.getOwnerId() == owner.getId() && !r.released);
        for (EntityWebRope old : existing) {
            old.disconnect(false);
        }

        HeroEntityData data = owner.getData(ModAttachments.HERO_DATA);
        data.setInt("fiskheroes:web_rope_id", this.getId());

        if (!level.isClientSide) {
            if (isPullWeb) {
                ModNetworking.playHeroAnimation(owner, "WEBSWING_ZIP", 14, "", 0);
            } else {
                String swingAnim = switch (level.random.nextInt(3)) {
                    case 1 -> "WEBSWING_RIGHT";
                    case 2 -> "WEBSWING_LEFT";
                    default -> "WEBSWING_DEFAULT";
                };
                String shootAnim = "WEBSWING_LEFT".equals(swingAnim) ? "WEBSWING_SHOOT_LEFT" : "WEBSWING_SHOOT_RIGHT";
                ModNetworking.playHeroAnimation(owner, shootAnim, 15, "", 0);
                ModNetworking.playHeroAnimation(owner, swingAnim, -1, "", 0);
            }
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER_ID, -1);
        builder.define(ATTACHED, false);
        builder.define(ROPE_LENGTH, -1.0F);
        builder.define(IS_PULL_WEB, false);
        builder.define(RAPPEL_DIR, 0);
        builder.define(HOOKED_ENTITY_ID, -1);
    }

    public int getHookedEntityId() {
        return this.entityData.get(HOOKED_ENTITY_ID);
    }

    private void setHookedEntityId(int id) {
        this.entityData.set(HOOKED_ENTITY_ID, id);
    }

    private double getMaxWebRange(Player owner) {
        Hero hero = HeroTracker.get(owner);
        if (hero != null) {
            Modifier mod = isPullWeb() ? Modifier.WEB_ZIP : Modifier.WEB_SWINGING;
            ModifierEntry entry = hero.getEnabledModifier(owner, mod);
            if (entry != null) {
                return Math.max(12.0, entry.getFloat("range", isPullWeb() ? 32.0F : 56.0F));
            }
        }
        return isPullWeb() ? 32.0 : 56.0;
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0;
    }

    public int getOwnerId() {
        return this.entityData.get(OWNER_ID);
    }

    public boolean isAttached() {
        return this.entityData.get(ATTACHED);
    }

    public float getRopeLength() {
        return this.entityData.get(ROPE_LENGTH);
    }

    public boolean isPullWeb() {
        return this.entityData.get(IS_PULL_WEB);
    }

    public void setRappelDir(int dir) {
        this.entityData.set(RAPPEL_DIR, dir);
    }

    public int getRappelDir() {
        return this.entityData.get(RAPPEL_DIR);
    }

    public Player resolveOwnerPlayer() {
        Entity e = getOwner();
        if (e instanceof Player p) return p;
        int id = getOwnerId();
        if (id >= 0) {
            Entity byId = level().getEntity(id);
            if (byId instanceof Player p) return p;
        }
        return null;
    }

    public void disconnect(boolean withBoost) {
        if (this.released) return;
        this.released = true;
        Player owner = resolveOwnerPlayer();
        if (owner != null) {
            HeroEntityData data = owner.getData(ModAttachments.HERO_DATA);
            if (data.getInt("fiskheroes:web_rope_id") == this.getId()) {
                data.setInt("fiskheroes:web_rope_id", -1);
            }
            if (withBoost && isAttached()) {
                releaseWithBoost(owner);
            }
        }
        if (!level().isClientSide) {
            this.discard();
        }
    }

    public void releaseWithBoost(Player player) {
        double boostY = Mth.clamp((this.getY() - player.getY()) * 0.1, -0.25, 0.85);
        Vec3 vel = player.getDeltaMovement();
        double fwdX = vel.x * 1.15;
        double fwdZ = vel.z * 1.15;
        Vec3 look = player.getLookAngle();
        if (vel.horizontalDistanceSqr() < 0.08) {
            fwdX += look.x * 0.55;
            fwdZ += look.z * 0.55;
        }
        player.setDeltaMovement(fwdX, Math.max(vel.y + 0.35, 0.32 + boostY * 0.45), fwdZ);
        player.hurtMarked = true;
        player.resetFallDistance();
        if (!level().isClientSide) {
            Hero hero = HeroTracker.get(player);
            ModifierEntry ws = hero != null ? hero.getEnabledModifier(player, Modifier.WEB_SWINGING) : null;
            if (ws == null || !ModNetworking.dispatchModifierSound(player, ws, "RELEASE", false)) {
                level().playSound(null, player.blockPosition(), ModSounds.ABILITY_WEB_RELEASE.get(), SoundSource.PLAYERS, 0.8F, 1.35F);
            }
            if (!player.onGround()) {
                String trick = switch (level().random.nextInt(3)) {
                    case 1 -> "WEBSWING_TRICK_RIGHT";
                    case 2 -> "WEBSWING_TRICK_LEFT";
                    default -> "WEBSWING_TRICK_DEFAULT";
                };
                ModNetworking.playHeroAnimation(player, trick, 22, "WEBSWING_DIVE", -1);
            }
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (this.isAttached() || this.released) return;
        this.setPos(result.getLocation());
        this.setDeltaMovement(Vec3.ZERO);
        this.entityData.set(ATTACHED, true);
        Player owner = resolveOwnerPlayer();
        if (owner != null) {
            double attachY = owner.getY() + owner.getBbHeight();
            float len = (float) Math.max(2.0, Math.sqrt(
                    Math.pow(this.getX() - owner.getX(), 2) +
                    Math.pow(this.getY() - attachY, 2) +
                    Math.pow(this.getZ() - owner.getZ(), 2)
            ));
            this.entityData.set(ROPE_LENGTH, len);
            if (!level().isClientSide) {
                Hero hero = HeroTracker.get(owner);
                ModifierEntry ws = hero != null ? hero.getEnabledModifier(owner, Modifier.WEB_SWINGING) : null;
                if (ws != null) {
                    ModNetworking.dispatchModifierSound(owner, ws, "IMPACT", false);
                    ModNetworking.dispatchModifierSound(owner, ws, "SWING", false);
                }
            }
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (this.isAttached() || this.released) return;
        Entity hit = result.getEntity();
        Player owner = resolveOwnerPlayer();
        if (hit == owner) return;

        setHookedEntityId(hit.getId());
        this.entityData.set(ATTACHED, true);
        this.setDeltaMovement(Vec3.ZERO);
        this.setPos(hit.getX(), hit.getY() + hit.getBbHeight() * 0.5, hit.getZ());
        if (!this.isPullWeb() && owner != null) {
            float len = (float) Math.max(2.0, owner.distanceTo(this));
            this.entityData.set(ROPE_LENGTH, len);
        }
    }

    @Override
    public void tick() {
        if (this.released) {
            if (!level().isClientSide) discard();
            return;
        }
        Player owner = resolveOwnerPlayer();
        if (owner == null || !owner.isAlive() || this.tickCount > maxLifetimeTicks) {
            disconnect(false);
            return;
        }

        double maxRange = getMaxWebRange(owner);
        if (!this.isAttached()) {
            super.tick();
            if (this.distanceToSqr(owner) > maxRange * maxRange) {
                disconnect(false);
            }
            return;
        }

        // Attached state: keep baseTick/xo/yo/zo alive so lifetime, interpolation, and %10 sync work properly!
        this.xo = this.getX();
        this.yo = this.getY();
        this.zo = this.getZ();
        this.baseTick();
        int hookedId = getHookedEntityId();
        Entity hooked = hookedId >= 0 ? level().getEntity(hookedId) : null;
        if (hooked != null && hooked.isAlive()) {
            this.setPos(hooked.getX(), hooked.getY() + hooked.getBbHeight() * 0.5, hooked.getZ());
        } else if (hookedId >= 0) {
            disconnect(false);
            return;
        }
        this.setDeltaMovement(Vec3.ZERO);

        if (this.isPullWeb()) {
            this.pullTicks++;
            if (this.pullTicks > 8) {
                disconnect(false);
                return;
            }
            Vec3 ownerCenter = owner.position().add(0, owner.getBbHeight() * 0.5, 0);
            if (hooked != null && hooked.isAlive()) {
                Vec3 dir = ownerCenter.subtract(hooked.position().add(0, hooked.getBbHeight() * 0.5, 0));
                if (dir.lengthSqr() > 1e-4) {
                    hooked.setDeltaMovement(hooked.getDeltaMovement().add(dir.normalize().scale(0.6)));
                    hooked.hurtMarked = true;
                }
            } else if (applyToPlayerNow(owner)) {
                Vec3 dir = this.position().subtract(ownerCenter);
                if (dir.lengthSqr() > 1e-4) {
                    Vec3 norm = dir.normalize().scale(0.55);
                    owner.setDeltaMovement(owner.getDeltaMovement().add(norm.x, norm.y + 0.14, norm.z));
                    owner.hurtMarked = true;
                    owner.resetFallDistance();
                }
            }
            return;
        }

        // Pendulum web swing physics!
        if (!level().isClientSide) {
            int rappel = this.getRappelDir();
            if (rappel != 0) {
                float len = this.getRopeLength();
                float maxRopeLen = (float) Math.max(8.0, maxRange);
                float nextLen = Mth.clamp(len - rappel * 0.65F, 2.0F, maxRopeLen);
                this.entityData.set(ROPE_LENGTH, nextLen);
                this.entityData.set(RAPPEL_DIR, 0);
            }
        }

        // Check if owner stopped web swinging on server
        if (!level().isClientSide && !owner.getData(ModAttachments.HERO_DATA).getBool("fiskheroes:web_swinging")) {
            disconnect(false);
            return;
        }

        // Distance cutoff
        double cutoff = Math.max(maxRange + 8.0, 24.0);
        if (this.distanceToSqr(owner) > cutoff * cutoff) {
            disconnect(false);
            return;
        }

        if (applyToPlayerNow(owner)) {
            applyPendulumPhysics(owner);
        }
    }

    private boolean applyToPlayerNow(Player owner) {
        if (level().isClientSide) {
            return owner.isLocalPlayer();
        }
        return true;
    }

    private void applyPendulumPhysics(Player player) {
        double px = player.getX();
        double py = player.getY() + player.getBbHeight();
        double pz = player.getZ();
        double stiffness = 0.22;

        float len = this.getRopeLength();
        if (len < 0.0F) {
            len = (float) Math.max(2.0, Math.sqrt(
                    Math.pow(this.getX() - px, 2) +
                    Math.pow(this.getY() - py, 2) +
                    Math.pow(this.getZ() - pz, 2)
            ));
            if (!level().isClientSide) this.entityData.set(ROPE_LENGTH, len);
        }

        // Allow subtle automatic reel-in if player is touching ground below anchor
        Vec3 v = restrictMotion(this.getX(), this.getY(), this.getZ(), px, py, pz, len, stiffness);
        if (v != null) {
            Vec3 vel = player.getDeltaMovement();
            float speed = (float) vel.length();
            // WASD momentum pumping in mid-air
            if (!player.onGround() && (Math.abs(player.xxa) > 0.01F || Math.abs(player.zza) > 0.01F)) {
                player.moveRelative(Math.min(Math.max(speed, 0.35F), 2.0F) / 12.0F, new Vec3(player.xxa, 0.0, player.zza));
            }
            player.move(MoverType.SELF, v);
            Vec3 nextVel = player.getDeltaMovement().add(v);

            // Second-order centripetal correction to keep arc silky smooth
            Vec3 v1 = restrictMotion(this.getX(), this.getY(), this.getZ(), px + nextVel.x, py + nextVel.y, pz + nextVel.z, len, stiffness);
            if (v1 != null) {
                nextVel = nextVel.add(v1.subtract(v));
            }

            player.setDeltaMovement(nextVel);
            // Avoid spamming ClientboundSetEntityMotionPacket every tick (causes rubber-banding while client also simulates pendulum)
            if (level().isClientSide || (this.tickCount % 10 == 0 && nextVel.distanceToSqr(vel) > 0.04)) {
                player.hurtMarked = true;
            }
            if (nextVel.y >= -0.05 || v.y >= 0.0) {
                player.resetFallDistance();
            }
        }
    }

    private static Vec3 restrictMotion(double anchorX, double anchorY, double anchorZ,
                                       double x, double y, double z, double ropeLen, double stiffness) {
        double dx = anchorX - x;
        double dy = anchorY - y;
        double dz = anchorZ - z;
        double distSq = dx * dx + dy * dy + dz * dz;
        double minDist = Math.max(ropeLen, 1.0);
        if (distSq > minDist * minDist) {
            double dist = Math.sqrt(distSq);
            double pull = (dist - minDist) * stiffness;
            return new Vec3((dx / dist) * pull, (dy / dist) * pull, (dz / dist) * pull);
        }
        return null;
    }

    public static EntityWebRope findActiveForPlayer(Player player) {
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        int id = data.getInt("fiskheroes:web_rope_id");
        if (id >= 0) {
            Entity e = player.level().getEntity(id);
            if (e instanceof EntityWebRope rope && rope.isAlive() && !rope.released) {
                return rope;
            }
        }
        List<EntityWebRope> list = player.level().getEntitiesOfClass(EntityWebRope.class,
                player.getBoundingBox().inflate(64.0),
                r -> r.isAlive() && !r.released && r.getOwnerId() == player.getId());
        return list.isEmpty() ? null : list.get(0);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 128.0 * 128.0;
    }
}
