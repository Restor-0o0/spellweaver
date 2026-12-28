package com.restor.magicka.compat.registry;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

import java.util.function.Supplier;

public class DeferredBlock<T extends Block> extends DeferredHolder<Block, T> {
    public DeferredBlock(ResourceKey<Block> key, Identifier id, Supplier<? extends T> supplier) {
        super(key, id, supplier);
    }
}
