package com.fiskmods.heroes.common.entity;

import com.fiskmods.heroes.FiskHeroes;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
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

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener(ModEntities::onEntityAttributes);
    }

    private static void onEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(IRON_MAN_SENTRY.get(), EntityIronManSentry.createAttributes().build());
    }
}
