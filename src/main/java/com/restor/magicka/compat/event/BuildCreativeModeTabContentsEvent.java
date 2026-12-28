package com.restor.magicka.compat.event;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

import java.util.function.Supplier;

public class BuildCreativeModeTabContentsEvent extends Event {
    private final CreativeModeTab tab;
    private final java.util.function.Consumer<ItemStack> output;

    public BuildCreativeModeTabContentsEvent(CreativeModeTab tab, java.util.function.Consumer<ItemStack> output) {
        this.tab = tab;
        this.output = output;
    }

    public CreativeModeTab getTab() {
        return tab;
    }

    public void accept(ItemStack stack) {
        output.accept(stack);
    }

    public void accept(Supplier<? extends net.minecraft.world.item.Item> item) {
        output.accept(new ItemStack(item.get()));
    }
}
