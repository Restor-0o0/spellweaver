package com.restor.magicka.compat.event;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.EntityType;

import java.util.function.Supplier;

public class EntityRenderersEvent extends Event {
    public static class RegisterLayerDefinitions extends EntityRenderersEvent {
        public void registerLayerDefinition(
                ModelLayerLocation location, Supplier<LayerDefinition> supplier) {
            com.restor.magicka.compat.client.ClientHooks.registerLayer(location, supplier);
        }
    }

    public static class RegisterRenderers extends EntityRenderersEvent {
        public <T extends net.minecraft.world.entity.Entity> void registerEntityRenderer(
                EntityType<? extends T> type, EntityRendererProvider<T> provider) {
            com.restor.magicka.compat.client.ClientHooks.registerRenderer(type, provider);
        }
    }
}
