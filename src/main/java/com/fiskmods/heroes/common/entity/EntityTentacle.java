package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.damage.DamageProfile;
import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.hero.Modifier;
import com.fiskmods.heroes.common.hero.ModifierEntry;
import com.fiskmods.heroes.common.network.ModNetworking;
import com.fiskmods.heroes.pack.accessor.JSDataManager;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 1:1 port of Fisk's Superheroes 1.7.10 {@code EntityTentacle}.
 * Each tentacle is a real world entity tracking jab/grab/strike states,
 * surface climbing anchors, hooked entities, and animation timers.
 */
public class EntityTentacle extends Entity {
    public static final int STATE_MASK = 3;
    public static final int STATE_CHARGE = 1;
    public static final int STATE_LUNGE = 2;
    public static final int TYPE_MASK = 12;
    public static final int TYPE_GRAB = 4;
    public static final int TYPE_STRIKE = 8;

    private static final EntityDataAccessor<Integer> DATA_CASTER_ID =
            SynchedEntityData.defineId(EntityTentacle.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> DATA_INDEX =
            SynchedEntityData.defineId(EntityTentacle.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_JABBING =
            SynchedEntityData.defineId(EntityTentacle.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_HOOKED_ID =
            SynchedEntityData.defineId(EntityTentacle.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_ANCHOR_SET =
            SynchedEntityData.defineId(EntityTentacle.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> DATA_ANCHOR_X =
            SynchedEntityData.defineId(EntityTentacle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_ANCHOR_Y =
            SynchedEntityData.defineId(EntityTentacle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_ANCHOR_Z =
            SynchedEntityData.defineId(EntityTentacle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Byte> DATA_ANCHOR_SIDE =
            SynchedEntityData.defineId(EntityTentacle.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_STRIKE_CHARGE =
            SynchedEntityData.defineId(EntityTentacle.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_MAX_STRIKE_CHARGE =
            SynchedEntityData.defineId(EntityTentacle.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_IDLE_X =
            SynchedEntityData.defineId(EntityTentacle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_IDLE_Y =
            SynchedEntityData.defineId(EntityTentacle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_IDLE_Z =
            SynchedEntityData.defineId(EntityTentacle.class, EntityDataSerializers.FLOAT);

    private LivingEntity cachedCaster;
    private ModifierEntry modifierEntry;
    private int[] zones = new int[]{0, 0, 0};
    private float reachRange = 8.0F;
    private float climbRange = 5.0F;
    private float climbTolerance = 7.0F;
    private boolean breakGlass = true;
    private DamageProfile damageProfileJab = new DamageProfile(8.0F);
    private DamageProfile damageProfileStrike = new DamageProfile(17.0F);

    private BlockPos anchorBlockPos = BlockPos.ZERO;
    private int anchorCooldown = 0;
    private boolean prevAnchorSetClient = false;
    private boolean strikeFinished = false;
    private boolean strikeChargedSoundPlayed = false;

    private double casterPrevX;
    private double casterPrevY;
    private double casterPrevZ;
    private boolean casterPrevInit = false;

    public Vec3 anchorDir = Vec3.ZERO;
    public float grabTimer = 0.0F;
    public float prevGrabTimer = 0.0F;
    public float strikeTimer = 0.0F;
    public float prevStrikeTimer = 0.0F;
    public float anchorTimer = 0.0F;
    public float prevAnchorTimer = 0.0F;

    public EntityTentacle(EntityType<? extends EntityTentacle> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    public EntityTentacle(
            Level level,
            LivingEntity caster,
            ModifierEntry entry,
            Vec3 idleOffset,
            int index,
            int[] zones,
            float climbRange,
            float climbTolerance,
            DamageProfile jabProfile,
            DamageProfile strikeProfile,
            int maxStrikeCharge,
            float reachRange,
            boolean breakGlass
    ) {
        this(ModEntities.TENTACLE.get(), level);
        this.cachedCaster = caster;
        this.modifierEntry = entry;
        this.zones = zones != null && zones.length >= 3 ? new int[]{zones[0], zones[1], zones[2]} : new int[]{0, 0, 0};
        this.climbRange = Math.max(0.0F, climbRange);
        this.climbTolerance = Math.max(0.5F, climbTolerance);
        this.damageProfileJab = jabProfile != null ? jabProfile : new DamageProfile(8.0F);
        this.damageProfileStrike = strikeProfile != null ? strikeProfile : new DamageProfile(17.0F);
        this.reachRange = Math.max(1.0F, reachRange);
        this.breakGlass = breakGlass;

        this.entityData.set(DATA_CASTER_ID, caster.getId());
        this.entityData.set(DATA_INDEX, (byte) index);
        this.entityData.set(DATA_MAX_STRIKE_CHARGE, Math.max(1, maxStrikeCharge));
        this.entityData.set(DATA_IDLE_X, (float) idleOffset.x);
        this.entityData.set(DATA_IDLE_Y, (float) idleOffset.y);
        this.entityData.set(DATA_IDLE_Z, (float) idleOffset.z);

        Vec3 start = getYawOffset(caster, idleOffset.x, idleOffset.y, idleOffset.z);
        setPos(start.x, start.y, start.z);
        this.xo = start.x;
        this.yo = start.y;
        this.zo = start.z;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_CASTER_ID, -1);
        builder.define(DATA_INDEX, (byte) 0);
        builder.define(DATA_JABBING, (byte) 0);
        builder.define(DATA_HOOKED_ID, -1);
        builder.define(DATA_ANCHOR_SET, false);
        builder.define(DATA_ANCHOR_X, 0.0F);
        builder.define(DATA_ANCHOR_Y, 0.0F);
        builder.define(DATA_ANCHOR_Z, 0.0F);
        builder.define(DATA_ANCHOR_SIDE, (byte) -1);
        builder.define(DATA_STRIKE_CHARGE, 0);
        builder.define(DATA_MAX_STRIKE_CHARGE, 20);
        builder.define(DATA_IDLE_X, 0.0F);
        builder.define(DATA_IDLE_Y, 0.0F);
        builder.define(DATA_IDLE_Z, 0.0F);
    }

    public LivingEntity getCaster() {
        int id = entityData.get(DATA_CASTER_ID);
        if (cachedCaster != null && cachedCaster.getId() == id && cachedCaster.isAlive() && cachedCaster.level() == level()) {
            return cachedCaster;
        }
        if (id >= 0) {
            Entity e = level().getEntity(id);
            if (e instanceof LivingEntity le) {
                cachedCaster = le;
                return le;
            }
        }
        return null;
    }

    private ModifierEntry getModifierEntry() {
        if (modifierEntry != null) return modifierEntry;
        LivingEntity caster = getCaster();
        if (caster != null) {
            Hero hero = HeroTracker.get(caster);
            if (hero != null) {
                modifierEntry = hero.getEnabledModifier(caster, Modifier.TENTACLES);
            }
        }
        return modifierEntry;
    }

    public int getIndex() {
        return entityData.get(DATA_INDEX) & 0xFF;
    }

    public int getJabbing() {
        return entityData.get(DATA_JABBING) & 0xFF;
    }

    public boolean isGrabbing() {
        return (getJabbing() & TYPE_MASK) == TYPE_GRAB;
    }

    public boolean isStriking() {
        return (getJabbing() & TYPE_MASK) == TYPE_STRIKE;
    }

    public boolean isAvailable() {
        return anchorCooldown == 0 && getJabbing() == 0;
    }

    public boolean isAnchored() {
        return entityData.get(DATA_ANCHOR_SET) && anchorCooldown == 0;
    }

    public Vec3 getAnchorPoint() {
        if (!entityData.get(DATA_ANCHOR_SET)) return null;
        return new Vec3(entityData.get(DATA_ANCHOR_X), entityData.get(DATA_ANCHOR_Y), entityData.get(DATA_ANCHOR_Z));
    }

    public int getAnchorSide() {
        return entityData.get(DATA_ANCHOR_SIDE);
    }

    public Entity getHookedEntity() {
        int id = entityData.get(DATA_HOOKED_ID);
        return id >= 0 ? level().getEntity(id) : null;
    }

    public Vec3 getIdleOffset() {
        return new Vec3(entityData.get(DATA_IDLE_X), entityData.get(DATA_IDLE_Y), entityData.get(DATA_IDLE_Z));
    }

    public int getStrikeCharge() {
        return entityData.get(DATA_STRIKE_CHARGE);
    }

    public int getMaxStrikeCharge() {
        return Math.max(1, entityData.get(DATA_MAX_STRIKE_CHARGE));
    }

    @Override
    public boolean isPickable() {
        return getJabbing() > 0;
    }

    @Override
    public boolean isOnFire() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 16384.0;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        LivingEntity caster = getCaster();
        if (!level().isClientSide && source.getEntity() != null && caster != null && source.getEntity() != caster && isPickable()) {
            if (getHookedEntity() != null) {
                hook(null);
            }
            setJabbing(0);
            return caster.hurt(source, amount * 0.5F);
        }
        return false;
    }

    public void hook(Entity target) {
        LivingEntity caster = getCaster();
        Entity prevHooked = getHookedEntity();
        if (target != null && caster != null) {
            HeroEntityData casterData = caster.getData(ModAttachments.HERO_DATA);
            // Clear hook on sibling tentacles targeting different entities
            for (EntityTentacle sibling : getSiblingTentacles(caster)) {
                if (sibling != this && sibling.getHookedEntity() != target && sibling.getHookedEntity() != null) {
                    sibling.entityData.set(DATA_HOOKED_ID, -1);
                }
            }
            float scale = getEntityScale(caster);
            float range = Math.max(1.0F, reachRange * scale);
            float normDist = Mth.clamp((caster.distanceTo(target) - 2.0F) / range, 0.0F, 1.0F);
            casterData.setFloat("fiskheroes:grab_distance", normDist);
            casterData.setInt("fiskheroes:grab_id", target.getId());
            if (target instanceof LivingEntity) {
                HeroEntityData targetData = target.getData(ModAttachments.HERO_DATA);
                targetData.setInt("fiskheroes:grabbed_by", caster.getId());
            }
            entityData.set(DATA_HOOKED_ID, target.getId());
            setJabbing(TYPE_GRAB);
            if (!level().isClientSide) {
                dispatchSound(caster, "GRAB");
                if (caster instanceof ServerPlayer sp) ModNetworking.syncToTracking(sp);
            }
        } else {
            entityData.set(DATA_HOOKED_ID, -1);
            if (caster != null) {
                HeroEntityData casterData = caster.getData(ModAttachments.HERO_DATA);
                boolean otherHooked = false;
                for (EntityTentacle sibling : getSiblingTentacles(caster)) {
                    if (sibling != this && sibling.getHookedEntity() != null) {
                        otherHooked = true;
                        break;
                    }
                }
                if (!otherHooked && casterData.getInt("fiskheroes:grab_id") >= 0) {
                    if (prevHooked instanceof LivingEntity) {
                        HeroEntityData prevData = prevHooked.getData(ModAttachments.HERO_DATA);
                        if (prevData.getInt("fiskheroes:grabbed_by") == caster.getId()) {
                            prevData.setInt("fiskheroes:grabbed_by", -1);
                        }
                    }
                    casterData.setInt("fiskheroes:grab_id", -1);
                }
                if (!level().isClientSide) {
                    dispatchSound(caster, "RELEASE");
                    if (caster instanceof ServerPlayer sp) ModNetworking.syncToTracking(sp);
                }
            }
            setJabbing(0);
        }
    }

    public void startJab(int type) {
        if (level().isClientSide || getJabbing() != 0) return;
        LivingEntity caster = getCaster();
        if (caster == null) return;
        if (type == TYPE_STRIKE) {
            for (EntityTentacle sibling : getSiblingTentacles(caster)) {
                if (sibling.isStriking()) return;
            }
            strikeChargedSoundPlayed = false;
            entityData.set(DATA_STRIKE_CHARGE, 0);
        }
        setJabbing(STATE_CHARGE | type);
    }

    public void finishStrike() {
        if (!level().isClientSide) {
            this.strikeFinished = true;
        }
    }

    public int setJabbing(int val) {
        val &= (STATE_MASK | TYPE_MASK);
        if ((val & STATE_MASK) == STATE_LUNGE) {
            LivingEntity caster = getCaster();
            if (caster != null) {
                int type = val & TYPE_MASK;
                if (!level().isClientSide) {
                    dispatchSound(caster, type == TYPE_STRIKE ? "STRIKE_START" : (type == TYPE_GRAB ? "GRAB_START" : "JAB_START"));
                }
                float speed = 2.0F;
                if (type == TYPE_STRIKE) {
                    float f = Math.min((float) getStrikeCharge() / getMaxStrikeCharge(), 1.0F);
                    f *= f;
                    if (f <= 0.3F) {
                        entityData.set(DATA_STRIKE_CHARGE, 0);
                        entityData.set(DATA_JABBING, (byte) 0);
                        return 0;
                    }
                    speed = 1.5F + f * 2.0F;
                }
                double range = reachRange * getEntityScale(caster);
                Vec3 eye = caster.getEyePosition();
                Vec3 look = caster.getLookAngle();
                Vec3 aimEnd = eye.add(look.scale(range));
                BlockHitResult blockHit = level().clip(new ClipContext(eye, aimEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
                Vec3 target = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : aimEnd;
                Vec3 dir = target.subtract(position());
                if (dir.lengthSqr() < 1e-6) dir = look;
                dir = dir.normalize().scale(speed);
                setDeltaMovement(dir);
            }
        }
        entityData.set(DATA_JABBING, (byte) val);
        return val;
    }

    @Override
    public void tick() {
        this.xo = this.getX();
        this.yo = this.getY();
        this.zo = this.getZ();
        this.prevGrabTimer = this.grabTimer;
        this.prevStrikeTimer = this.strikeTimer;
        this.prevAnchorTimer = this.anchorTimer;

        super.tick();

        LivingEntity caster = getCaster();
        if (caster == null || !caster.isAlive() || caster.level() != level() || distanceToSqr(caster) > 4096.0) {
            if (!level().isClientSide) {
                discard();
            }
            return;
        }

        if (!casterPrevInit) {
            casterPrevX = caster.getX();
            casterPrevY = caster.getY();
            casterPrevZ = caster.getZ();
            casterPrevInit = true;
        }

        HeroEntityData casterData = caster.getData(ModAttachments.HERO_DATA);
        boolean retracting = casterData.getBool("fiskheroes:tentacles_retracting");
        float extendTimer = casterData.getFloat("fiskheroes:tentacle_extend_timer");
        if (!level().isClientSide && retracting && extendTimer <= 0.0F) {
            discard();
            return;
        }

        // Lunge hit detection
        int jab = getJabbing();
        if ((jab & STATE_MASK) == STATE_LUNGE) {
            Vec3 src = position();
            Vec3 vel = getDeltaMovement();
            Vec3 dst = src.add(vel);
            BlockHitResult blockHit = level().clip(new ClipContext(src, dst, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            HitResult bestHit = blockHit.getType() != HitResult.Type.MISS ? blockHit : null;
            if (bestHit != null) {
                dst = bestHit.getLocation();
            }
            if (!level().isClientSide) {
                Entity hitEntity = null;
                double bestDist = Double.MAX_VALUE;
                float inflate = isGrabbing() ? 0.6F : 0.35F;
                AABB search = getBoundingBox().expandTowards(vel).inflate(1.0);
                for (Entity cand : level().getEntities(this, search, e -> e != caster && canImpact(e))) {
                    Optional<Vec3> clip = cand.getBoundingBox().inflate(inflate).clip(src, dst);
                    if (clip.isPresent()) {
                        double d = src.distanceToSqr(clip.get());
                        if (d < bestDist) {
                            bestDist = d;
                            hitEntity = cand;
                        }
                    }
                }
                if (hitEntity != null) {
                    onImpactEntity(hitEntity);
                } else if (blockHit.getType() == HitResult.Type.BLOCK) {
                    onImpactBlock(blockHit);
                }
            }
        }

        // Integrate motion (1.7.10 EntityTentacle physics)
        Vec3 curVel = getDeltaMovement();
        setPos(getX() + curVel.x, getY() + curVel.y, getZ() + curVel.z);
        double drag = isInWater() ? 0.8 : 0.99;
        setDeltaMovement(curVel.scale(drag));

        // Update timers
        boolean extended = !retracting;
        boolean lift = climbRange > 0.0F && casterData.getBool("fiskheroes:tentacle_lift");
        Entity hooked = getHookedEntity();

        if (!level().isClientSide && hooked != null) {
            double maxPullDist = reachRange + 32.0;
            if (!hooked.isAlive() || !canImpact(hooked) || distanceToSqr(hooked) > maxPullDist * maxPullDist) {
                hook(null);
                hooked = null;
            }
        }

        if (anchorCooldown > 0) {
            anchorCooldown--;
        }

        boolean anchorSet = entityData.get(DATA_ANCHOR_SET);
        if (level().isClientSide) {
            if (anchorSet != prevAnchorSetClient) {
                prevAnchorSetClient = anchorSet;
            }
        }

        jab = getJabbing();
        if (extended && ((lift && isAvailable()) || hooked != null || (jab & TYPE_MASK) > 0)) {
            grabTimer = Math.min(1.0F, grabTimer + 0.33333334F);
        } else {
            grabTimer = Math.max(0.0F, grabTimer - 0.33333334F);
        }

        int strikeCharge = getStrikeCharge();
        int maxCharge = getMaxStrikeCharge();
        if (extended && strikeCharge >= maxCharge) {
            strikeTimer = Math.min(1.0F, strikeTimer + 0.33333334F);
        } else {
            strikeTimer = Math.max(0.0F, strikeTimer - 0.33333334F);
        }

        if (extended && lift && anchorSet && isAvailable()) {
            anchorTimer = Math.min(1.0F, anchorTimer + 0.2F);
        } else {
            anchorTimer = Math.max(0.0F, anchorTimer - 0.2F);
        }

        if (!isStriking()) {
            if (!level().isClientSide && strikeCharge != 0) {
                entityData.set(DATA_STRIKE_CHARGE, 0);
            }
            strikeChargedSoundPlayed = false;
        } else if ((jab & STATE_MASK) == STATE_CHARGE && !level().isClientSide) {
            if (strikeCharge < maxCharge) {
                strikeCharge++;
                entityData.set(DATA_STRIKE_CHARGE, strikeCharge);
                if (strikeCharge >= maxCharge && !strikeChargedSoundPlayed) {
                    strikeChargedSoundPlayed = true;
                    dispatchSound(caster, "STRIKE_CHARGED");
                }
            }
        }

        Vec3 idle = getIdleOffset();
        Vec3 targetPos = getYawOffset(caster, idle.x, idle.y, idle.z);

        // Climbing anchor selection & tracking
        if (jab == 0 && lift && climbRange > 0.0F) {
            if (!level().isClientSide) {
                Vec3 anchorPt = getAnchorPoint();
                if (anchorPt != null && level().isEmptyBlock(anchorBlockPos)) {
                    clearAnchor(caster);
                    anchorPt = null;
                }
                Vec3 src = getCenterOf(caster);
                double leadX = (caster.getX() - casterPrevX) * 6.0;
                double leadY = (caster.getY() - casterPrevY) * 3.0;
                double leadZ = (caster.getZ() - casterPrevZ) * 6.0;
                Vec3 predicted = src.add(leadX, leadY, leadZ);
                double tolSq = climbTolerance * climbTolerance;
                if (anchorPt == null || (isAnchored() && anchorPt.distanceToSqr(predicted) > tolSq && anchorPt.distanceToSqr(src) > tolSq)) {
                    BlockHitResult found = findAnchorPoint(caster, predicted, climbRange);
                    if (found != null) {
                        setAnchorPoint(caster, found.getBlockPos(), found.getLocation(), found.getDirection().get3DDataValue());
                    } else {
                        clearAnchor(caster);
                    }
                }
            }
            if (isAnchored()) {
                Vec3 anchorPt = getAnchorPoint();
                if (anchorPt != null) {
                    targetPos = anchorPt;
                }
            }
        } else if (jab == 0 && !lift && !level().isClientSide && anchorSet) {
            clearAnchor(caster);
        } else if (jab > 0) {
            anchorCooldown = 15;
            if (hooked != null) {
                float backDist = (Math.min(hooked.getBbWidth(), hooked.getBbHeight()) + getBbWidth()) * 0.5F;
                Vec3 offset = new Vec3(0, 0, -backDist)
                        .xRot((float) Math.toRadians(-caster.getXRot()))
                        .yRot((float) Math.toRadians(-caster.getYRot()));
                targetPos = hooked.position().add(0, hooked.getBbHeight() * 0.5, 0).add(offset);
            } else {
                if (isStriking()) {
                    double side = idle.x > 0.0 ? 0.5 : -0.5;
                    targetPos = getOffsetCoords(caster, side, 0.0, 0.5);
                }
                if (!level().isClientSide) {
                    if (anchorSet) clearAnchor(caster);
                    if ((jab & STATE_MASK) == STATE_LUNGE) {
                        double maxRange = reachRange * getEntityScale(caster);
                        if (getCenterOf(caster).distanceToSqr(position()) > maxRange * maxRange) {
                            jab = setJabbing(0);
                        }
                    } else if (!isStriking() && targetPos.distanceToSqr(position()) < 1.0) {
                        jab = setJabbing(STATE_LUNGE | (jab & TYPE_MASK));
                    }
                }
            }
        }

        if ((jab & STATE_MASK) != STATE_LUNGE) {
            Vec3 v = getDeltaMovement().scale(0.4).add(targetPos.subtract(position()).scale(0.2));
            setDeltaMovement(v);
        }

        // Smooth anchor direction vector
        int sideIdx = getAnchorSide();
        if (sideIdx >= 0 && sideIdx < 6) {
            Direction dir = Direction.from3DDataValue(sideIdx);
            Vec3 want = new Vec3(-dir.getStepX(), -dir.getStepY(), -dir.getStepZ());
            anchorDir = anchorDir.add(want.subtract(anchorDir).scale(0.2));
        }

        if (strikeFinished && !level().isClientSide) {
            strikeFinished = false;
            setJabbing(STATE_LUNGE | TYPE_STRIKE);
        }

        casterPrevX = caster.getX();
        casterPrevY = caster.getY();
        casterPrevZ = caster.getZ();
    }

    private boolean canImpact(Entity entity) {
        if (entity == null || !entity.isAlive() || entity instanceof EntityTentacle) {
            return false;
        }
        if (isGrabbing()) {
            return getEntityScale(entity) >= 0.25F && (entity instanceof LivingEntity || entity instanceof ItemEntity);
        }
        return entity.isPickable();
    }

    private void onImpactEntity(Entity target) {
        LivingEntity caster = getCaster();
        int type = getJabbing() & TYPE_MASK;
        if (caster != null) {
            dispatchSound(caster, type == TYPE_STRIKE ? "STRIKE_IMPACT" : (type == TYPE_GRAB ? "GRAB_IMPACT" : "JAB_IMPACT"));
        }
        if (type == TYPE_GRAB) {
            hook(target);
            return;
        }
        if (caster != null && target instanceof LivingEntity living) {
            DamageProfile profile = damageProfileJab;
            float mult = 1.0F;
            if (type == TYPE_STRIKE) {
                float f = Math.min((float) getStrikeCharge() / getMaxStrikeCharge(), 1.0F);
                mult = f * f;
                profile = damageProfileStrike;
            }
            DamageSource src = caster instanceof Player p
                    ? caster.damageSources().playerAttack(p)
                    : caster.damageSources().mobAttack(caster);
            profile.apply(living, caster, src, mult);
            Vec3 look = caster.getLookAngle();
            living.push(look.x * (type == TYPE_STRIKE ? 1.1 : 0.75), type == TYPE_STRIKE ? 0.5 : 0.25, look.z * (type == TYPE_STRIKE ? 1.1 : 0.75));
            living.hurtMarked = true;
        }
        setJabbing(0);
    }

    private void onImpactBlock(BlockHitResult hit) {
        LivingEntity caster = getCaster();
        int type = getJabbing() & TYPE_MASK;
        BlockPos pos = hit.getBlockPos();
        BlockState state = level().getBlockState(pos);
        if (type != TYPE_GRAB) {
            if (breakGlass && (state.is(Blocks.GLASS) || state.is(Blocks.GLASS_PANE) || state.is(BlockTags.IMPERMEABLE)
                    || state.getBlock().getDescriptionId().toLowerCase(Locale.ROOT).contains("glass"))) {
                level().destroyBlock(pos, true, caster);
            }
            if (caster != null) {
                dispatchSound(caster, type == TYPE_STRIKE ? "STRIKE_IMPACT" : "JAB_IMPACT");
            }
            setJabbing(0);
        } else {
            if (caster instanceof ServerPlayer sp) {
                state.useWithoutItem(level(), sp, hit);
                sp.swing(InteractionHand.MAIN_HAND, true);
            }
            if (caster != null) {
                dispatchSound(caster, "GRAB_IMPACT");
            }
            setJabbing(0);
        }
    }

    private void setAnchorPoint(LivingEntity caster, BlockPos blockPos, Vec3 loc, int side) {
        Vec3 cur = getAnchorPoint();
        if (cur != null && getAnchorSide() == side && cur.distanceToSqr(loc) < 0.01) {
            return;
        }
        if (cur != null) {
            anchorCooldown = 3;
        }
        this.anchorBlockPos = blockPos;
        entityData.set(DATA_ANCHOR_X, (float) loc.x);
        entityData.set(DATA_ANCHOR_Y, (float) loc.y);
        entityData.set(DATA_ANCHOR_Z, (float) loc.z);
        entityData.set(DATA_ANCHOR_SIDE, (byte) side);
        entityData.set(DATA_ANCHOR_SET, true);
        if (!level().isClientSide && anchorCooldown == 0) {
            dispatchSound(caster, "ANCHOR");
        }
    }

    private void clearAnchor(LivingEntity caster) {
        if (!entityData.get(DATA_ANCHOR_SET)) return;
        anchorCooldown = 3;
        anchorBlockPos = BlockPos.ZERO;
        entityData.set(DATA_ANCHOR_SET, false);
        entityData.set(DATA_ANCHOR_SIDE, (byte) -1);
        if (!level().isClientSide) {
            dispatchSound(caster, "UNANCHOR");
        }
    }

    private BlockHitResult findAnchorPoint(LivingEntity caster, Vec3 src, float radius) {
        List<BlockHitResult> hits = new ArrayList<>();
        int bx = Mth.floor(src.x);
        int by = Mth.floor(src.y);
        int bz = Mth.floor(src.z);
        int r = Mth.floor(radius);
        for (int i = -r; i <= r; i++) {
            for (int j = -r; j <= r; j++) {
                for (int k = -r; k <= r; k++) {
                    BlockPos pos = new BlockPos(bx + i, by + j, bz + k);
                    BlockState state = level().getBlockState(pos);
                    if (!state.isAir() && !state.getCollisionShape(level(), pos).isEmpty()) {
                        Vec3 center = Vec3.atCenterOf(pos);
                        BlockHitResult hit = level().clip(new ClipContext(src, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
                        if (hit.getType() == HitResult.Type.BLOCK) {
                            hits.add(hit);
                        }
                    }
                }
            }
        }
        if (hits.isEmpty()) return null;
        float yawRad = (float) Math.toRadians(-caster.getYRot());
        Vec3 pref = new Vec3(zones[0] * radius, zones[1] * radius, zones[2] * radius).yRot(yawRad).add(src);
        hits.sort(Comparator.comparingDouble(h -> h.getLocation().distanceToSqr(pref)));
        int pick = Mth.floor(random.nextInt(hits.size()) * random.nextFloat() * random.nextFloat() * random.nextFloat());
        return hits.get(Mth.clamp(pick, 0, hits.size() - 1));
    }

    private void dispatchSound(LivingEntity caster, String trigger) {
        ModifierEntry entry = getModifierEntry();
        if (entry != null) {
            ModNetworking.dispatchModifierSound(caster, entry, trigger, false);
        } else if ("ENABLE".equals(trigger) || "DISABLE".equals(trigger)) {
            level().playSound(null, blockPosition(), SoundEvents.IRON_DOOR_OPEN, SoundSource.PLAYERS, 0.7F, "ENABLE".equals(trigger) ? 1.1F : 0.8F);
        }
    }

    private List<EntityTentacle> getSiblingTentacles(LivingEntity caster) {
        List<EntityTentacle> out = new ArrayList<>();
        HeroEntityData data = caster.getData(ModAttachments.HERO_DATA);
        Object raw = data.getRaw("fiskheroes:tentacles");
        if (raw instanceof JSDataManager.JSTagList list) {
            for (int i = 0; i < list.size(); i++) {
                Object el = list.get(i);
                if (el instanceof Number n) {
                    Entity e = level().getEntity(n.intValue());
                    if (e instanceof EntityTentacle t) {
                        out.add(t);
                    }
                }
            }
        }
        return out;
    }

    private static float getEntityScale(Entity e) {
        if (e instanceof LivingEntity le) {
            float s = le.getData(ModAttachments.HERO_DATA).getFloat("fiskheroes:scale");
            return s > 0.01F ? s : 1.0F;
        }
        return 1.0F;
    }

    private static Vec3 getCenterOf(Entity e) {
        return new Vec3(e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ());
    }

    public static Vec3 getYawOffset(LivingEntity caster, double ox, double oy, double oz) {
        float scale = getEntityScale(caster);
        float yawRad = (float) Math.toRadians(-caster.yBodyRot);
        Vec3 off = new Vec3(ox * scale, oy * scale, oz * scale).yRot(yawRad);
        return getCenterOf(caster).add(off);
    }

    public static Vec3 getOffsetCoords(LivingEntity caster, double ox, double oy, double oz) {
        float scale = getEntityScale(caster);
        Vec3 off = new Vec3(ox * scale, oy * scale, oz * scale)
                .xRot((float) Math.toRadians(-caster.getXRot()))
                .yRot((float) Math.toRadians(-caster.getYRot()));
        return caster.getEyePosition().add(off);
    }

    public static int[] parseZone(JsonElement el) {
        int[] z = new int[]{0, 0, 0};
        if (el != null && el.isJsonArray()) {
            JsonArray arr = el.getAsJsonArray();
            for (JsonElement sEl : arr) {
                if (!sEl.isJsonPrimitive()) continue;
                switch (sEl.getAsString().toUpperCase(Locale.ROOT)) {
                    case "RIGHT" -> z[0] = -1;
                    case "LEFT" -> z[0] = 1;
                    case "TOP", "UP" -> z[1] = 1;
                    case "BOTTOM", "DOWN" -> z[1] = -1;
                    case "FRONT" -> z[2] = 1;
                    case "BACK" -> z[2] = -1;
                }
            }
        }
        return z;
    }

    public static List<EntityTentacle> spawnForCaster(ServerLevel level, ServerPlayer player, ModifierEntry entry) {
        List<EntityTentacle> spawned = new ArrayList<>();
        List<Vec3> offsets = new ArrayList<>();
        JsonObject obj = entry.getRawProperties();
        if (obj != null && obj.has("tentacles") && obj.get("tentacles").isJsonArray()) {
            for (JsonElement el : obj.getAsJsonArray("tentacles")) {
                if (el.isJsonArray() && el.getAsJsonArray().size() >= 3) {
                    JsonArray a = el.getAsJsonArray();
                    offsets.add(new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()));
                }
            }
        }
        if (offsets.isEmpty()) {
            offsets.add(new Vec3(0.7, 0.0, 0.4));
            offsets.add(new Vec3(-0.7, 0.0, 0.4));
            offsets.add(new Vec3(0.65, -0.9, 0.3));
            offsets.add(new Vec3(-0.65, -0.9, 0.3));
        }

        float climbRange = 0.0F;
        float climbTolerance = 7.0F;
        List<int[]> zoneList = new ArrayList<>();
        if (obj != null && obj.has("climbing") && obj.get("climbing").isJsonObject()) {
            JsonObject c = obj.getAsJsonObject("climbing");
            climbRange = c.has("range") && c.get("range").isJsonPrimitive() ? c.get("range").getAsFloat() : 5.0F;
            climbTolerance = c.has("tolerance") && c.get("tolerance").isJsonPrimitive() ? c.get("tolerance").getAsFloat() : 7.0F;
            if (c.has("anchorPointZones") && c.get("anchorPointZones").isJsonArray()) {
                for (JsonElement zEl : c.getAsJsonArray("anchorPointZones")) {
                    zoneList.add(parseZone(zEl));
                }
            }
        }

        float reachRange = entry.getFloat("range", 8.0F);
        boolean breakGlass = entry.getBoolean("canBreakGlass", true);
        DamageProfile jabProfile = entry.getDamageProfile(8.0F);
        int chargeTime = 20;
        DamageProfile strikeProfile = new DamageProfile(17.0F);
        if (obj != null && obj.has("tentacleStrike") && obj.get("tentacleStrike").isJsonObject()) {
            JsonObject st = obj.getAsJsonObject("tentacleStrike");
            if (st.has("chargeTime") && st.get("chargeTime").isJsonPrimitive()) {
                chargeTime = Math.max(1, st.get("chargeTime").getAsInt());
            }
            if (st.has("damageProfile") && st.get("damageProfile").isJsonObject()) {
                strikeProfile = DamageProfile.fromJson(st.getAsJsonObject("damageProfile"));
            }
        }

        for (int i = 0; i < offsets.size(); i++) {
            int[] zone = i < zoneList.size() ? zoneList.get(i) : new int[]{0, 0, 0};
            EntityTentacle t = new EntityTentacle(
                    level, player, entry, offsets.get(i), i, zone,
                    climbRange, climbTolerance, jabProfile, strikeProfile, chargeTime, reachRange, breakGlass
            );
            level.addFreshEntity(t);
            spawned.add(t);
        }
        return spawned;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag nbt) {
        entityData.set(DATA_INDEX, nbt.getByte("Index"));
        entityData.set(DATA_JABBING, nbt.getByte("Jabbing"));
        entityData.set(DATA_IDLE_X, nbt.getFloat("IdleX"));
        entityData.set(DATA_IDLE_Y, nbt.getFloat("IdleY"));
        entityData.set(DATA_IDLE_Z, nbt.getFloat("IdleZ"));
        if (nbt.contains("AnchorPoint")) {
            CompoundTag ap = nbt.getCompound("AnchorPoint");
            entityData.set(DATA_ANCHOR_X, (float) ap.getDouble("x"));
            entityData.set(DATA_ANCHOR_Y, (float) ap.getDouble("y"));
            entityData.set(DATA_ANCHOR_Z, (float) ap.getDouble("z"));
            entityData.set(DATA_ANCHOR_SIDE, ap.getByte("side"));
            entityData.set(DATA_ANCHOR_SET, true);
            anchorBlockPos = new BlockPos(ap.getInt("blockX"), ap.getInt("blockY"), ap.getInt("blockZ"));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
        nbt.putByte("Index", entityData.get(DATA_INDEX));
        nbt.putByte("Jabbing", entityData.get(DATA_JABBING));
        nbt.putFloat("IdleX", entityData.get(DATA_IDLE_X));
        nbt.putFloat("IdleY", entityData.get(DATA_IDLE_Y));
        nbt.putFloat("IdleZ", entityData.get(DATA_IDLE_Z));
        if (entityData.get(DATA_ANCHOR_SET)) {
            CompoundTag ap = new CompoundTag();
            ap.putDouble("x", entityData.get(DATA_ANCHOR_X));
            ap.putDouble("y", entityData.get(DATA_ANCHOR_Y));
            ap.putDouble("z", entityData.get(DATA_ANCHOR_Z));
            ap.putByte("side", entityData.get(DATA_ANCHOR_SIDE));
            ap.putInt("blockX", anchorBlockPos.getX());
            ap.putInt("blockY", anchorBlockPos.getY());
            ap.putInt("blockZ", anchorBlockPos.getZ());
            nbt.put("AnchorPoint", ap);
        }
    }
}
