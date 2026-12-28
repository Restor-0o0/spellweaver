package com.restor.magicka.compat.client;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

import java.util.function.Supplier;

public final class ClientHooks {
    public static void addScreenWidget(Screen screen, GuiEventListener listener) {
        if (listener instanceof AbstractWidget widget) {
            screen.addRenderableWidget(widget);
        }
    }

    public static void registerLayer(ModelLayerLocation location, Supplier<LayerDefinition> supplier) {
        net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry.registerModelLayer(
                location, supplier::get);
    }

    public static <T extends Entity> void registerRenderer(
            EntityType<? extends T> type, EntityRendererProvider<T> provider) {
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(type, provider);
    }

    private ClientHooks() {}
}
