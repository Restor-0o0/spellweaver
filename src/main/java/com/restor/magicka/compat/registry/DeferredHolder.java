package com.restor.magicka.compat.registry;

import com.mojang.datafixers.util.Either;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;

import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

public class DeferredHolder<R, T extends R> extends Holder.Reference<T> implements Supplier<T> {
    private static final HolderOwner<Object> OWNER = new HolderOwner<>() {
        @Override
        public boolean canSerialize(HolderOwner<Object> owner) {
            return true;
        }
    };

    private final ResourceKey<R> registryKey;
    private final Identifier id;
    private final Supplier<? extends T> supplier;
    private T cached;

    @SuppressWarnings("unchecked")
    public DeferredHolder(ResourceKey<R> key, Identifier id, Supplier<? extends T> supplier) {
        super(Holder.Reference.Type.STAND_ALONE, (HolderOwner<T>) OWNER, (ResourceKey<T>) (ResourceKey<?>) key, null);
        this.registryKey = key;
        this.id = id;
        this.supplier = supplier;
    }

    @Override
    public T get() {
        if (cached == null) cached = supplier.get();
        return cached;
    }

    public Identifier getId() {
        return id;
    }

    public ResourceKey<R> getKey() {
        return registryKey;
    }

    @Override
    public T value() {
        return get();
    }

    @Override
    public boolean isBound() {
        return true;
    }

    @Override
    public boolean areComponentsBound() {
        return true;
    }

    @Override
    public boolean is(Identifier location) {
        return id.equals(location);
    }

    @Override
    public boolean is(ResourceKey<T> resourceKey) {
        return registryKey.identifier().equals(resourceKey.identifier());
    }

    @Override
    public boolean is(Predicate<ResourceKey<T>> predicate) {
        return predicate.test(key());
    }

    @Override
    public boolean is(TagKey<T> tag) {
        return false;
    }

    @Override
    public boolean is(Holder<T> holder) {
        return holder.value() == get();
    }

    @Override
    public Stream<TagKey<T>> tags() {
        return Stream.empty();
    }

    @Override
    public DataComponentMap components() {
        return DataComponentMap.EMPTY;
    }

    @Override
    public Either<ResourceKey<T>, T> unwrap() {
        return Either.right(get());
    }

    @Override
    public Optional<ResourceKey<T>> unwrapKey() {
        return Optional.of(key());
    }

    @Override
    public Holder.Kind kind() {
        return Holder.Kind.REFERENCE;
    }

    @Override
    public boolean canSerializeIn(HolderOwner<T> owner) {
        return true;
    }
}
