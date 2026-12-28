package com.restor.magicka.compat;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;

public final class Tags {
    public static final class Items {
        public static final TagKey<Item> ARMORS_HELMETS =
                TagKey.create(Registries.ITEM, new ResourceLocation("forge", "armors/helmets"));
        public static final TagKey<Item> ARMORS_CHESTPLATES =
                TagKey.create(Registries.ITEM, new ResourceLocation("forge", "armors/chestplates"));
        public static final TagKey<Item> ARMORS_LEGGINGS =
                TagKey.create(Registries.ITEM, new ResourceLocation("forge", "armors/leggings"));
        public static final TagKey<Item> ARMORS_BOOTS =
                TagKey.create(Registries.ITEM, new ResourceLocation("forge", "armors/boots"));
        public static final TagKey<Item> TOOLS_TRIDENTS =
                TagKey.create(Registries.ITEM, new ResourceLocation("forge", "tools/tridents"));
        public static final TagKey<Item> TOOLS_BOWS =
                TagKey.create(Registries.ITEM, new ResourceLocation("forge", "tools/bows"));
        public static final TagKey<Item> TOOLS_CROSSBOWS =
                TagKey.create(Registries.ITEM, new ResourceLocation("forge", "tools/crossbows"));

        private Items() {}
    }

    public static final class EntityTypes {
        public static final TagKey<EntityType<?>> BOSSES =
                TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("forge", "bosses"));

        private EntityTypes() {}
    }

    private Tags() {}
}
