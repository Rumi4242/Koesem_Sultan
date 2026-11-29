package com.koesemsultan.entity;

import com.koesemsultan.KoesemMod;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
    public static final EntityType<KoesemEntity> KOESEM_SULTAN = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            KoesemMod.id("koesem_sultan"),
            EntityType.Builder.of(KoesemEntity::new, MobCategory.CREATURE)
                    .sized(0.6f, 1.8f)
                    .clientTrackingRange(10)
                    .build("koesem_sultan"));

    private ModEntities() {}

    public static void init() {
        FabricDefaultAttributeRegistry.register(KOESEM_SULTAN, KoesemEntity.createAttributes());
    }
}
