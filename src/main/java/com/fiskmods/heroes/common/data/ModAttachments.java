package com.fiskmods.heroes.common.data;

import com.fiskmods.heroes.FiskHeroes;
import com.fiskmods.heroes.common.fabricator.FabricatorPlayerData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

public class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, FiskHeroes.MODID);

    public static final Supplier<AttachmentType<HeroEntityData>> HERO_DATA = ATTACHMENT_TYPES.register(
            "hero_data",
            () -> AttachmentType.serializable(HeroEntityData::new).copyOnDeath().build()
    );

    public static final Supplier<AttachmentType<FabricatorPlayerData>> FABRICATOR_DATA = ATTACHMENT_TYPES.register(
            "fabricator_data",
            () -> AttachmentType.serializable(FabricatorPlayerData::new).copyOnDeath().build()
    );

    public static void register(IEventBus modBus) {
        ATTACHMENT_TYPES.register(modBus);
    }
}
