package com.restor.magicka.compat.event;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;

import java.util.function.BiConsumer;

public class EntityAttributeCreationEvent extends Event {
    private final BiConsumer<EntityType<? extends LivingEntity>, AttributeSupplier> registrar;

    public EntityAttributeCreationEvent(
            BiConsumer<EntityType<? extends LivingEntity>, AttributeSupplier> registrar) {
        this.registrar = registrar;
    }

    public void put(EntityType<? extends LivingEntity> type, AttributeSupplier supplier) {
        registrar.accept(type, supplier);
    }
}
