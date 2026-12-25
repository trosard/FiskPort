package com.fiskmods.heroes.common.item;

import com.fiskmods.heroes.FiskHeroes;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.List;

public class ModArmorMaterials {
    public static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, FiskHeroes.MODID);

    public static final Holder<ArmorMaterial> SUPERHERO = ARMOR_MATERIALS.register("superhero", () ->
            new ArmorMaterial(
                    Util.make(new EnumMap<>(ArmorItem.Type.class), map -> {
                        // Damage reduction is handled dynamically by Hero.Tier & ArmorAttribute.DAMAGE_REDUCTION
                        map.put(ArmorItem.Type.BOOTS, 0);
                        map.put(ArmorItem.Type.LEGGINGS, 0);
                        map.put(ArmorItem.Type.CHESTPLATE, 0);
                        map.put(ArmorItem.Type.HELMET, 0);
                        map.put(ArmorItem.Type.BODY, 0);
                    }),
                    0,
                    SoundEvents.ARMOR_EQUIP_GENERIC,
                    () -> Ingredient.of(ModItems.TUTRIDIUM_GEM.get()),
                    List.of(new ArmorMaterial.Layer(FiskHeroes.id("superhero"))),
                    0.0F,
                    0.0F
            )
    );

    public static void register(IEventBus modBus) {
        ARMOR_MATERIALS.register(modBus);
    }
}
