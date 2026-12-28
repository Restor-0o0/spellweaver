package com.restor.magicka.compat.event;

import net.minecraft.resources.ResourceLocation;

public class RegisterGuiLayersEvent extends Event {
    public interface Layer {
        void render(net.minecraft.client.gui.GuiGraphics graphics);
    }

    public void registerAboveAll(ResourceLocation id, Layer layer) {
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register(
                (graphics, tickDelta) -> layer.render(graphics));
    }

    public void registerAboveAll(String id, Layer layer) {
        registerAboveAll(
                new ResourceLocation(com.restor.magicka.Magicka.ID, id), layer);
    }
}
