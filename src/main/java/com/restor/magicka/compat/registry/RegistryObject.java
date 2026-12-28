package com.restor.magicka.compat.registry;

import net.minecraft.resources.ResourceLocation;

import java.util.function.Supplier;

public class RegistryObject<T> implements Supplier<T> {
    private final ResourceLocation id;
    private final Supplier<? extends T> supplier;
    private T value;

    public RegistryObject(ResourceLocation id, Supplier<? extends T> supplier) {
        this.id = id;
        this.supplier = supplier;
    }

    @Override
    public T get() {
        if (value == null) value = supplier.get();
        return value;
    }

    public ResourceLocation getId() {
        return id;
    }
}
