package com.restor.magicka.compat.registry;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import java.util.function.Supplier;

public class DeferredItem<T extends Item> extends DeferredHolder<Item, T> {
    public DeferredItem(ResourceKey<Item> key, ResourceLocation id, Supplier<? extends T> supplier) {
        super(key, id, supplier);
    }
}
