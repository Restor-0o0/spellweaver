package com.restor.magicka.compat.registry;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Supplier;

public class RegistryObject<T> implements Supplier<T> {
    private final ResourceKey<T> key;
    private final ResourceLocation id;
    private final Supplier<? extends T> supplier;
    private T value;

    public RegistryObject(ResourceKey<T> key, ResourceLocation id, Supplier<? extends T> supplier) {
        this.key = key;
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

    public ResourceKey<T> getKey() {
        return key;
    }

    public boolean isPresent() {
        return true;
    }

    void bind(T value) {
        this.value = value;
    }
}
