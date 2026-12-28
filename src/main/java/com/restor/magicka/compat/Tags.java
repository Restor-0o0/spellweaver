package com.restor.magicka.compat;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;

public final class Tags {
    public static final class EntityTypes {
        public static final TagKey<EntityType<?>> BOSSES =
                TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath("c", "bosses"));

        private EntityTypes() {}
    }

    private Tags() {}
}
