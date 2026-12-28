package com.fiskmods.heroes.common.component;

import com.fiskmods.heroes.FiskHeroes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

public class ModDataComponents {
    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, FiskHeroes.MODID);

    public record SuitDriveComponent(List<String> suits, int selectedIndex) {
        public static final Codec<SuitDriveComponent> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.listOf().fieldOf("suits").forGetter(SuitDriveComponent::suits),
                Codec.INT.optionalFieldOf("selected_index", 0).forGetter(SuitDriveComponent::selectedIndex)
        ).apply(instance, SuitDriveComponent::new));

        public static final StreamCodec<ByteBuf, SuitDriveComponent> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), SuitDriveComponent::suits,
                ByteBufCodecs.VAR_INT, SuitDriveComponent::selectedIndex,
                SuitDriveComponent::new
        );
    }

    public record HeroSuitComponent(String heroType, int upgrades, boolean needsUnlock, int tachyonCharge) {
        public static final Codec<HeroSuitComponent> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("hero_type").forGetter(HeroSuitComponent::heroType),
                Codec.INT.optionalFieldOf("upgrades", 0).forGetter(HeroSuitComponent::upgrades),
                Codec.BOOL.optionalFieldOf("needs_unlock", false).forGetter(HeroSuitComponent::needsUnlock),
                Codec.INT.optionalFieldOf("tachyon_charge", 0).forGetter(HeroSuitComponent::tachyonCharge)
        ).apply(instance, HeroSuitComponent::new));

        public static final StreamCodec<ByteBuf, HeroSuitComponent> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, HeroSuitComponent::heroType,
                ByteBufCodecs.VAR_INT, HeroSuitComponent::upgrades,
                ByteBufCodecs.BOOL, HeroSuitComponent::needsUnlock,
                ByteBufCodecs.VAR_INT, HeroSuitComponent::tachyonCharge,
                HeroSuitComponent::new
        );

        public HeroSuitComponent withHeroType(String newHeroType) {
            return new HeroSuitComponent(newHeroType, upgrades, needsUnlock, tachyonCharge);
        }

        public HeroSuitComponent withUpgrades(int newUpgrades) {
            return new HeroSuitComponent(heroType, newUpgrades, needsUnlock, tachyonCharge);
        }

        public HeroSuitComponent withNeedsUnlock(boolean newNeedsUnlock) {
            return new HeroSuitComponent(heroType, upgrades, newNeedsUnlock, tachyonCharge);
        }

        public HeroSuitComponent withTachyonCharge(int newCharge) {
            return new HeroSuitComponent(heroType, upgrades, needsUnlock, newCharge);
        }
    }

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<HeroSuitComponent>> HERO_SUIT =
            DATA_COMPONENTS.registerComponentType("hero_suit", builder -> builder
                    .persistent(HeroSuitComponent.CODEC)
                    .networkSynchronized(HeroSuitComponent.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> ENERGY_CHARGE =
            DATA_COMPONENTS.registerComponentType("energy_charge", builder -> builder
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> STORED_HERO =
            DATA_COMPONENTS.registerComponentType("stored_hero", builder -> builder
                    .persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SuitDriveComponent>> SUIT_DRIVE =
            DATA_COMPONENTS.registerComponentType("suit_drive", builder -> builder
                    .persistent(SuitDriveComponent.CODEC)
                    .networkSynchronized(SuitDriveComponent.STREAM_CODEC));

    public record BulletData(int tip, int casing, int propellant) {
        public static final Codec<BulletData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.optionalFieldOf("tip", 0).forGetter(BulletData::tip),
                Codec.INT.optionalFieldOf("casing", 0).forGetter(BulletData::casing),
                Codec.INT.optionalFieldOf("propellant", 0).forGetter(BulletData::propellant)
        ).apply(instance, BulletData::new));

        public static final StreamCodec<ByteBuf, BulletData> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, BulletData::tip,
                ByteBufCodecs.VAR_INT, BulletData::casing,
                ByteBufCodecs.VAR_INT, BulletData::propellant,
                BulletData::new
        );
    }

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> ARROW_MODE =
            DATA_COMPONENTS.registerComponentType("arrow_mode", builder -> builder
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> VARIANT =
            DATA_COMPONENTS.registerComponentType("variant", builder -> builder
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> DUAL_WIELD =
            DATA_COMPONENTS.registerComponentType("dual_wield", builder -> builder
                    .persistent(Codec.BOOL)
                    .networkSynchronized(ByteBufCodecs.BOOL));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> ELECTROMAGNETIC =
            DATA_COMPONENTS.registerComponentType("electromagnetic", builder -> builder
                    .persistent(Codec.BOOL)
                    .networkSynchronized(ByteBufCodecs.BOOL));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BulletData>> BULLET_DATA =
            DATA_COMPONENTS.registerComponentType("bullet_data", builder -> builder
                    .persistent(BulletData.CODEC)
                    .networkSynchronized(BulletData.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> GUN_AMMO =
            DATA_COMPONENTS.registerComponentType("gun_ammo", builder -> builder
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> BURST_REMAINING =
            DATA_COMPONENTS.registerComponentType("burst_remaining", builder -> builder
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> BURST_DELAY =
            DATA_COMPONENTS.registerComponentType("burst_delay", builder -> builder
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    public static void register(IEventBus modBus) {
        DATA_COMPONENTS.register(modBus);
    }
}
