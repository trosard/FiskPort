package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, FiskHeroes.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<EntityIronManSentry>> IRON_MAN_SENTRY =
            ENTITIES.register("iron_man_sentry", () -> EntityType.Builder.<EntityIronManSentry>of(EntityIronManSentry::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F)
                    .clientTrackingRange(10)
                    .build("iron_man_sentry"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityEnergyBolt>> ENERGY_BOLT =
            ENTITIES.register("energy_bolt", () -> EntityType.Builder.<EntityEnergyBolt>of(EntityEnergyBolt::new, MobCategory.MISC)
                    .sized(0.35F, 0.35F)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("energy_bolt"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityFireBlast>> FIRE_BLAST =
            ENTITIES.register("fire_blast", () -> EntityType.Builder.<EntityFireBlast>of(EntityFireBlast::new, MobCategory.MISC)
                    .sized(0.45F, 0.45F)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("fire_blast"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityColdBall>> COLD_BALL =
            ENTITIES.register("cold_ball", () -> EntityType.Builder.<EntityColdBall>of(EntityColdBall::new, MobCategory.MISC)
                    .sized(0.4F, 0.4F)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("cold_ball"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityThrownShield>> THROWN_SHIELD =
            ENTITIES.register("thrown_shield", () -> EntityType.Builder.<EntityThrownShield>of(EntityThrownShield::new, MobCategory.MISC)
                    .sized(0.7F, 0.25F)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("thrown_shield"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityBullet>> BULLET =
            ENTITIES.register("bullet", () -> EntityType.Builder.<EntityBullet>of(EntityBullet::new, MobCategory.MISC)
                    .sized(0.2F, 0.2F)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("bullet"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityTrickArrow>> TRICK_ARROW =
            ENTITIES.register("trick_arrow", () -> EntityType.Builder.<EntityTrickArrow>of(EntityTrickArrow::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(8)
                    .updateInterval(4)
                    .build("trick_arrow"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityGrappleHook>> GRAPPLE_HOOK =
            ENTITIES.register("grapple_hook", () -> EntityType.Builder.<EntityGrappleHook>of(EntityGrappleHook::new, MobCategory.MISC)
                    .sized(0.3F, 0.3F)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("grapple_hook"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityWebRope>> WEB_ROPE =
            ENTITIES.register("web_rope", () -> EntityType.Builder.<EntityWebRope>of(EntityWebRope::new, MobCategory.MISC)
                    .sized(0.2F, 0.2F)
                    .clientTrackingRange(12)
                    .updateInterval(1)
                    .build("web_rope"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityTentacle>> TENTACLE =
            ENTITIES.register("tentacle", () -> EntityType.Builder.<EntityTentacle>of(EntityTentacle::new, MobCategory.MISC)
                    .sized(0.4F, 0.4F)
                    .clientTrackingRange(12)
                    .updateInterval(1)
                    .build("tentacle"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntitySpellDuplicate>> SPELL_DUPLICATE =
            ENTITIES.register("spell_duplicate", () -> EntityType.Builder.<EntitySpellDuplicate>of(EntitySpellDuplicate::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F)
                    .clientTrackingRange(10)
                    .build("spell_duplicate"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityShadowDome>> SHADOW_DOME =
            ENTITIES.register("shadow_dome", () -> EntityType.Builder.<EntityShadowDome>of(EntityShadowDome::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(12)
                    .updateInterval(2)
                    .build("shadow_dome"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityGravityWave>> GRAVITY_WAVE =
            ENTITIES.register("gravity_wave", () -> EntityType.Builder.<EntityGravityWave>of(EntityGravityWave::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .build("gravity_wave"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityCactus>> CACTUS_MINION =
            ENTITIES.register("cactus_minion", () -> EntityType.Builder.<EntityCactus>of(EntityCactus::new, MobCategory.MISC)
                    .sized(0.6F, 0.95F)
                    .clientTrackingRange(8)
                    .build("cactus_minion"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityCreetle>> CREETLE =
            ENTITIES.register("creetle", () -> EntityType.Builder.<EntityCreetle>of(EntityCreetle::new, MobCategory.CREATURE)
                    .sized(0.5F, 0.35F)
                    .clientTrackingRange(8)
                    .build("creetle"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityRottenTomato>> ROTTEN_TOMATO =
            ENTITIES.register("rotten_tomato", () -> EntityType.Builder.<EntityRottenTomato>of(EntityRottenTomato::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("rotten_tomato"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityBatarang>> BATARANG =
            ENTITIES.register("batarang", () -> EntityType.Builder.<EntityBatarang>of(EntityBatarang::new, MobCategory.MISC)
                    .sized(0.35F, 0.2F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("batarang"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityThrowingStar>> THROWING_STAR =
            ENTITIES.register("throwing_star", () -> EntityType.Builder.<EntityThrowingStar>of(EntityThrowingStar::new, MobCategory.MISC)
                    .sized(0.3F, 0.2F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("throwing_star"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntitySmokePellet>> SMOKE_PELLET =
            ENTITIES.register("smoke_pellet", () -> EntityType.Builder.<EntitySmokePellet>of(EntitySmokePellet::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("smoke_pellet"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityFreezeGrenade>> FREEZE_GRENADE =
            ENTITIES.register("freeze_grenade", () -> EntityType.Builder.<EntityFreezeGrenade>of(EntityFreezeGrenade::new, MobCategory.MISC)
                    .sized(0.3F, 0.3F)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("freeze_grenade"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityGrenade>> GRENADE =
            ENTITIES.register("grenade", () -> EntityType.Builder.<EntityGrenade>of(EntityGrenade::new, MobCategory.MISC)
                    .sized(0.3F, 0.3F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("grenade"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityWebProjectile>> WEB_PROJECTILE =
            ENTITIES.register("web_projectile", () -> EntityType.Builder.<EntityWebProjectile>of(EntityWebProjectile::new, MobCategory.MISC)
                    .sized(0.3F, 0.3F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .build("web_projectile"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityIcicle>> ICICLE =
            ENTITIES.register("icicle", () -> EntityType.Builder.<EntityIcicle>of(EntityIcicle::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("icicle"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityCactusSpike>> CACTUS_SPIKE =
            ENTITIES.register("cactus_spike", () -> EntityType.Builder.<EntityCactusSpike>of(EntityCactusSpike::new, MobCategory.MISC)
                    .sized(0.2F, 0.2F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("cactus_spike"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntitySonicWave>> SONIC_WAVE =
            ENTITIES.register("sonic_wave", () -> EntityType.Builder.<EntitySonicWave>of(EntitySonicWave::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .build("sonic_wave"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityEarthquake>> EARTHQUAKE =
            ENTITIES.register("earthquake", () -> EntityType.Builder.<EntityEarthquake>of(EntityEarthquake::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(12)
                    .updateInterval(4)
                    .build("earthquake"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntitySpellWhip>> SPELL_WHIP =
            ENTITIES.register("spell_whip", () -> EntityType.Builder.<EntitySpellWhip>of(EntitySpellWhip::new, MobCategory.MISC)
                    .sized(0.4F, 0.4F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .build("spell_whip"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityEarthCrack>> EARTH_CRACK =
            ENTITIES.register("earth_crack", () -> EntityType.Builder.<EntityEarthCrack>of(EntityEarthCrack::new, MobCategory.MISC)
                    .sized(1.0F, 0.5F)
                    .clientTrackingRange(12)
                    .updateInterval(2)
                    .build("earth_crack"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityIllusionDrone>> ILLUSION_DRONE =
            ENTITIES.register("illusion_drone", () -> EntityType.Builder.<EntityIllusionDrone>of(EntityIllusionDrone::new, MobCategory.MISC)
                    .sized(0.6F, 0.6F)
                    .clientTrackingRange(12)
                    .updateInterval(1)
                    .build("illusion_drone"));

    public static final DeferredHolder<EntityType<?>, EntityType<EntityGrapplingPair>> GRAPPLING_PAIR =
            ENTITIES.register("grappling_pair", () -> EntityType.Builder.<EntityGrapplingPair>of(EntityGrapplingPair::new, MobCategory.MISC)
                    .sized(0.3F, 0.3F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .build("grappling_pair"));

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener(ModEntities::onEntityAttributes);
        modBus.addListener(ModEntities::onRegisterSpawnPlacements);
    }

    private static void onRegisterSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        event.register(
                CREETLE.get(),
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                ModEntities::canCreetleSpawn,
                RegisterSpawnPlacementsEvent.Operation.REPLACE
        );
    }

    private static boolean canCreetleSpawn(EntityType<EntityCreetle> type, ServerLevelAccessor level,
                                           MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        BlockState below = level.getBlockState(pos.below());
        BlockState at = level.getBlockState(pos);
        if (at.blocksMotion() || !level.getFluidState(pos).isEmpty()) {
            return false;
        }
        return below.is(BlockTags.ANIMALS_SPAWNABLE_ON)
                || below.is(BlockTags.DIRT)
                || below.is(Blocks.MUD)
                || below.is(Blocks.CLAY)
                || below.is(ModBlocks.LUNAR_SOIL.get())
                || below.is(ModBlocks.COMPACTED_LUNAR_SOIL.get())
                || below.is(ModBlocks.LUNAR_ROCK.get());
    }

    private static void onEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(IRON_MAN_SENTRY.get(), EntityIronManSentry.createAttributes().build());
        event.put(SPELL_DUPLICATE.get(), EntitySpellDuplicate.createAttributes().build());
        event.put(CACTUS_MINION.get(), EntityCactus.createAttributes().build());
        event.put(CREETLE.get(), EntityCreetle.createAttributes().build());
        event.put(ILLUSION_DRONE.get(), EntityIllusionDrone.createAttributes().build());
    }
}
