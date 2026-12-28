package com.restor.magicka.compat.registry;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

public class DeferredRegister<T> {
    protected final ResourceKey<? extends Registry<T>> registryKey;
    protected final String modid;
    protected final List<DeferredHolder<T, ? extends T>> pending = new ArrayList<>();
    private boolean flushed;

    protected DeferredRegister(ResourceKey<? extends Registry<T>> registryKey, String modid) {
        this.registryKey = registryKey;
        this.modid = modid;
    }

    public static <T> DeferredRegister<T> create(
            ResourceKey<? extends Registry<T>> registryKey, String modid) {
        return new DeferredRegister<>(registryKey, modid);
    }

    public static Blocks createBlocks(String modid) {
        return new Blocks(Registries.BLOCK, modid);
    }

    public static Items createItems(String modid) {
        return new Items(Registries.ITEM, modid);
    }

    public static DataComponents createDataComponents(String modid) {
        return new DataComponents(Registries.DATA_COMPONENT_TYPE, modid);
    }

    public static DataComponents createDataComponents(
            ResourceKey<? extends Registry<DataComponentType<?>>> key, String modid) {
        return new DataComponents(key, modid);
    }

    public <I extends T> DeferredHolder<T, I> register(
            String name, Supplier<? extends I> supplier) {
        Identifier id = Identifier.fromNamespaceAndPath(modid, name);
        ResourceKey<T> key = ResourceKey.create(registryKey, id);
        DeferredHolder<T, I> holder = new DeferredHolder<>(key, id, supplier);
        pending.add(holder);
        return holder;
    }

    public void register(Object bus) {
        flush();
    }

    public java.util.Collection<DeferredHolder<T, ? extends T>> getEntries() {
        return java.util.List.copyOf(pending);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public void flush() {
        if (flushed) return;
        flushed = true;
        Registry registry = BuiltInRegistries.REGISTRY.getValue(registryKey.identifier());
        for (DeferredHolder holder : pending) {
            Registry.register(registry, holder.getId(), holder.get());
        }
    }

    public static final class Blocks extends DeferredRegister<Block> {
        Blocks(ResourceKey<? extends Registry<Block>> key, String modid) {
            super(key, modid);
        }

        @Override
        public <I extends Block> DeferredBlock<I> register(
                String name, Supplier<? extends I> supplier) {
            Identifier id = Identifier.fromNamespaceAndPath(modid, name);
            ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id);
            DeferredBlock<I> holder = new DeferredBlock<>(key, id, supplier);
            pending.add(holder);
            return holder;
        }

        public <I extends Block> DeferredBlock<I> registerBlock(
                String name,
                Function<BlockBehaviour.Properties, ? extends I> factory,
                Supplier<BlockBehaviour.Properties> properties) {
            Identifier id = Identifier.fromNamespaceAndPath(modid, name);
            ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id);
            BlockBehaviour.Properties props = properties.get().setId(key);
            return register(name, () -> factory.apply(props));
        }
    }

    public static final class Items extends DeferredRegister<Item> {
        Items(ResourceKey<? extends Registry<Item>> key, String modid) {
            super(key, modid);
        }

        @Override
        public <I extends Item> DeferredItem<I> register(
                String name, Supplier<? extends I> supplier) {
            Identifier id = Identifier.fromNamespaceAndPath(modid, name);
            ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
            DeferredItem<I> holder = new DeferredItem<>(key, id, supplier);
            pending.add(holder);
            return holder;
        }

        public DeferredItem<Item> registerSimpleItem(String name, Item.Properties properties) {
            return register(name, () -> new Item(properties));
        }

        public DeferredItem<Item> registerSimpleItem(
                String name, UnaryOperator<Item.Properties> properties) {
            Identifier id = Identifier.fromNamespaceAndPath(modid, name);
            ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
            Item.Properties props = properties.apply(new Item.Properties().setId(key));
            return register(name, () -> new Item(props));
        }

        public <I extends Item> DeferredItem<I> registerItem(
                String name,
                Function<Item.Properties, ? extends I> factory,
                Item.Properties properties) {
            return register(name, () -> factory.apply(properties));
        }

        public <I extends Item> DeferredItem<I> registerItem(
                String name,
                Function<Item.Properties, ? extends I> factory,
                UnaryOperator<Item.Properties> properties) {
            Identifier id = Identifier.fromNamespaceAndPath(modid, name);
            ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
            Item.Properties props = properties.apply(new Item.Properties().setId(key));
            return register(name, () -> factory.apply(props));
        }
    }

    public static final class DataComponents extends DeferredRegister<DataComponentType<?>> {
        DataComponents(ResourceKey<? extends Registry<DataComponentType<?>>> key, String modid) {
            super(key, modid);
        }

        public <T> DeferredHolder<DataComponentType<?>, DataComponentType<T>> registerComponentType(
                String name, UnaryOperator<DataComponentType.Builder<T>> builder) {
            Identifier id = Identifier.fromNamespaceAndPath(modid, name);
            ResourceKey<DataComponentType<?>> key =
                    ResourceKey.create(Registries.DATA_COMPONENT_TYPE, id);
            DataComponentType<T> type = builder.apply(DataComponentType.builder()).build();
            DeferredHolder<DataComponentType<?>, DataComponentType<T>> holder =
                    new DeferredHolder<>(key, id, () -> type);
            pending.add(holder);
            return holder;
        }
    }
}
