package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.common.data.HeroEntityData;
import com.fiskmods.heroes.common.data.ModAttachments;
import com.fiskmods.heroes.common.hero.Hero;
import com.fiskmods.heroes.common.hero.HeroTracker;
import com.fiskmods.heroes.common.item.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Persistent Grappling Hook entity with 1.7.10 parity:
 * stays anchored and reels the player smoothly while held (canceling on unequip/glide/swing),
 * pulls hooked mobs TOWARD the player (fixed inverted pull), and supports creating an
 * {@link EntityGrapplingPair} on a second shot.
 */
public class EntityGrappleHook extends ThrowableProjectile {
    public static final int DEFAULT_LIFESPAN = 120;

    private static final EntityDataAccessor<Integer> OWNER_ID =
            SynchedEntityData.defineId(EntityGrappleHook.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HOOKED_ENTITY_ID =
            SynchedEntityData.defineId(EntityGrappleHook.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> IN_GROUND =
            SynchedEntityData.defineId(EntityGrappleHook.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> GRAPPLE_TIMER =
            SynchedEntityData.defineId(EntityGrappleHook.class, EntityDataSerializers.FLOAT);

    public float prevGrappleTimer = 0.0F;
    private int lifespan = DEFAULT_LIFESPAN;

    public EntityGrappleHook(EntityType<? extends EntityGrappleHook> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.noCulling = true;
    }

    public EntityGrappleHook(Level level, LivingEntity shooter) {
        super(ModEntities.GRAPPLE_HOOK.get(), shooter, level);
        this.setNoGravity(true);
        this.noCulling = true;
        if (shooter != null) {
            entityData.set(OWNER_ID, shooter.getId());
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER_ID, -1);
        builder.define(HOOKED_ENTITY_ID, -1);
        builder.define(IN_GROUND, false);
        builder.define(GRAPPLE_TIMER, 0.0F);
    }

    @Override
    protected double getDefaultGravity() {
        return 0.0;
    }

    public int getOwnerId() {
        return entityData.get(OWNER_ID);
    }

    public int getHookedEntityId() {
        return entityData.get(HOOKED_ENTITY_ID);
    }

    public Entity getHookedEntity() {
        int id = getHookedEntityId();
        return id >= 0 ? level().getEntity(id) : null;
    }

    private void setHookedEntityId(int id) {
        entityData.set(HOOKED_ENTITY_ID, id);
    }

    public boolean isInGround() {
        return entityData.get(IN_GROUND);
    }

    public boolean isAnchored() {
        return isInGround() || getHookedEntityId() >= 0;
    }

    public float getGrappleTimer() {
        return entityData.get(GRAPPLE_TIMER);
    }

    private void setGrappleTimer(float timer) {
        entityData.set(GRAPPLE_TIMER, timer);
    }

    public int getLifespan() {
        return lifespan;
    }

    public void setLifespan(int lifespan) {
        this.lifespan = Math.max(20, lifespan);
    }

    /**
     * Spawns an {@link EntityGrapplingPair} linking this hook's captured entity toward a second
     * target point/wall fired by the owner. Returns the created pair, or {@code null} if no entity is hooked.
     */
    public EntityGrapplingPair createPairTo(Vec3 direction, float speed) {
        Entity hooked = getHookedEntity();
        Entity owner = getOwner();
        if (hooked == null || !(owner instanceof LivingEntity shooter) || level().isClientSide) {
            return null;
        }
        EntityGrapplingPair pair = new EntityGrapplingPair(level(), shooter, hooked);
        pair.setPos(shooter.getX(), shooter.getEyeY() - 0.1, shooter.getZ());
        Vec3 norm = direction.normalize();
        pair.setDeltaMovement(norm.scale(speed));
        level().addFreshEntity(pair);
        discard();
        return pair;
    }

    public static EntityGrappleHook findActiveForPlayer(Player player) {
        List<EntityGrappleHook> list = player.level().getEntitiesOfClass(
                EntityGrappleHook.class,
                player.getBoundingBox().inflate(64.0),
                h -> h.isAlive() && h.getOwnerId() == player.getId()
        );
        return list.isEmpty() ? null : list.get(0);
    }

    private boolean shouldCancel(Player player) {
        if (!player.isAlive()) return true;
        ItemStack held = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        boolean holdingGun = held.is(ModItems.GRAPPLING_GUN.get()) || off.is(ModItems.GRAPPLING_GUN.get());
        if (!holdingGun) return true;
        if (player.swinging) return true;
        HeroEntityData data = player.getData(ModAttachments.HERO_DATA);
        if (data.getBool("fiskheroes:gliding")) return true;
        Hero hero = HeroTracker.get(player);
        if (hero != null && hero.hasEnabledModifier(player, com.fiskmods.heroes.common.hero.Modifier.GLIDING)
                && data.getBool("fiskheroes:gliding")) {
            return true;
        }
        return false;
    }

    @Override
    public void tick() {
        this.prevGrappleTimer = getGrappleTimer();

        if (!level().isClientSide && tickCount > lifespan) {
            discard();
            return;
        }

        // Only keep the most recent hook per owner
        if (!level().isClientSide && tickCount % 5 == 0) {
            int oid = getOwnerId();
            if (oid >= 0) {
                for (EntityGrappleHook other : level().getEntitiesOfClass(EntityGrappleHook.class, getBoundingBox().inflate(64.0))) {
                    if (other != this && other.isAlive() && other.getOwnerId() == oid && other.tickCount <= this.tickCount) {
                        discard();
                        return;
                    }
                }
            }
        }

        Entity owner = getOwner();
        Entity hooked = getHookedEntity();

        if (isAnchored()) {
            float timer = getGrappleTimer();
            if (timer < 1.0F && !level().isClientSide) {
                setGrappleTimer(Math.min(1.0F, timer + 0.2F));
            }

            if (hooked != null) {
                if (!hooked.isAlive()) {
                    if (!level().isClientSide) discard();
                    return;
                }
                setPos(hooked.getX(), hooked.getY() + hooked.getBbHeight() * 0.5, hooked.getZ());
                setDeltaMovement(Vec3.ZERO);
            }

            if (owner instanceof Player player) {
                if (!level().isClientSide && shouldCancel(player)) {
                    discard();
                    return;
                }
                applyPull(player, hooked);
            }

            baseTick();
            return;
        }

        super.tick();
        if (tickCount > 45 && !level().isClientSide) {
            discard();
            return;
        }
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.CRIT, getX(), getY(), getZ(), 1, 0, 0, 0, 0);
        }
    }

    private void applyPull(Player player, Entity hooked) {
        double damping = 0.9;
        double baseStrength = 0.35;
        if (hooked != null) {
            // Pull the hooked mob TOWARD the player!
            Vec3 toPlayer = player.position().add(0, player.getBbHeight() * 0.5, 0)
                    .subtract(hooked.position().add(0, hooked.getBbHeight() * 0.5, 0));
            double dist = toPlayer.length();
            if (dist > 0.05) {
                Vec3 dir = toPlayer.scale(1.0 / dist);
                double scale = Math.min(dist / 4.0, 1.0) * (baseStrength * 0.7);
                Vec3 cur = hooked.getDeltaMovement();
                double nx = cur.x * damping + dir.x * scale;
                double ny = cur.y * damping + dir.y * scale + 0.04;
                double nz = cur.z * damping + dir.z * scale;
                hooked.setDeltaMovement(nx, ny, nz);
                hooked.hurtMarked = true;
                if (ny >= 0.0 || dir.y >= 0.0) {
                    hooked.resetFallDistance();
                }
            }
        } else {
            // Reel the player smoothly toward the anchored hook
            Vec3 toHook = position().subtract(player.position());
            double dist = toHook.length();
            if (dist > 0.05) {
                Vec3 dir = toHook.scale(1.0 / dist);
                double scale = Math.min(dist / 4.0, 1.0) * baseStrength;
                Vec3 cur = player.getDeltaMovement();
                double nx = cur.x * damping + dir.x * scale;
                double ny = cur.y * damping + dir.y * scale;
                double nz = cur.z * damping + dir.z * scale;
                player.setDeltaMovement(nx, ny, nz);
                player.hurtMarked = true;
                if (ny >= 0.0 || dir.y >= 0.0) {
                    player.resetFallDistance();
                }
            }
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        Entity owner = getOwner();
        if (target == owner || isAnchored()) return;
        if (!level().isClientSide) {
            target.hurt(damageSources().thrown(this, owner), 2.0F);
            setHookedEntityId(target.getId());
            setDeltaMovement(Vec3.ZERO);
            setPos(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ());
            if (owner != null) {
                level().playSound(null, owner.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.PLAYERS, 1.0F, 1.3F);
            }
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (isAnchored()) return;
        Vec3 hit = result.getLocation();
        setPos(hit.x, hit.y, hit.z);
        setDeltaMovement(Vec3.ZERO);
        entityData.set(IN_GROUND, true);
        if (!level().isClientSide) {
            Entity owner = getOwner();
            if (owner != null) {
                level().playSound(null, owner.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.PLAYERS, 1.0F, 1.3F);
            }
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("OwnerId", getOwnerId());
        tag.putInt("HookedEntityId", getHookedEntityId());
        tag.putBoolean("InGround", isInGround());
        tag.putInt("Lifespan", lifespan);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("OwnerId")) entityData.set(OWNER_ID, tag.getInt("OwnerId"));
        if (tag.contains("HookedEntityId")) setHookedEntityId(tag.getInt("HookedEntityId"));
        entityData.set(IN_GROUND, tag.getBoolean("InGround"));
        if (tag.contains("Lifespan")) lifespan = tag.getInt("Lifespan");
    }
}
