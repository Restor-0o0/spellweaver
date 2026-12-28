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
    private final ResourceKey<R> key;
    private final Identifier id;
    private final Supplier<? extends T> supplier;
    private T value;

    @SuppressWarnings("unchecked")
    public DeferredHolder(ResourceKey<R> key, Identifier id, Supplier<? extends T> supplier) {
        super(Holder.Reference.Type.STAND_ALONE, new HolderOwner<T>() {}, (ResourceKey<T>) key, null);
        this.key = key;
        this.id = id;
        this.supplier = supplier;
    }

    @Override
    public T get() {
        if (value == null) value = supplier.get();
        return value;
    }

    public Identifier getId() {
        return id;
    }

    public ResourceKey<R> getKey() {
        return key;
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
        return key.identifier().equals(resourceKey.identifier());
    }

    @Override
    public boolean is(Predicate<ResourceKey<T>> predicate) {
        return predicate.test(key());
    }

    @SuppressWarnings("unchecked")
    @Override
    public ResourceKey<T> key() {
        return (ResourceKey<T>) key;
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
