package com.restor.magicka.compat.registry;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

public class DeferredRegister<T> {
    protected final ResourceKey<? extends Registry<T>> registryKey;
    protected final String modid;
    protected final List<RegistryObject<? extends T>> pending = new ArrayList<>();
    private boolean flushed;

    protected DeferredRegister(ResourceKey<? extends Registry<T>> registryKey, String modid) {
        this.registryKey = registryKey;
        this.modid = modid;
    }

    public static <T> DeferredRegister<T> create(
            ResourceKey<? extends Registry<T>> registryKey, String modid) {
        return new DeferredRegister<>(registryKey, modid);
    }

    public <I extends T> RegistryObject<I> register(String name, Supplier<? extends I> supplier) {
        ResourceLocation id = new ResourceLocation(modid, name);
        RegistryObject<I> holder = new RegistryObject<>(id, supplier);
        pending.add(holder);
        return holder;
    }

    public void register(Object bus) {
        flush();
    }

    @SuppressWarnings("unchecked")
    public Collection<RegistryObject<? extends T>> getEntries() {
        return List.copyOf(pending);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public void flush() {
        if (flushed) return;
        flushed = true;
        Registry registry = (Registry) Registry.REGISTRY.get(registryKey.location());
        for (RegistryObject holder : pending) {
            Registry.register(registry, holder.getId(), holder.get());
        }
    }
}
