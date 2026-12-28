package com.restor.magicka.compat.event;

import net.minecraft.resources.ResourceLocation;

public class RegisterGuiLayersEvent extends Event {
    public interface Layer {
        void render(net.minecraft.client.gui.GuiGraphics graphics, net.minecraft.client.DeltaTracker timer);
    }

    public void registerAboveAll(ResourceLocation id, Layer layer) {
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register(
                (graphics, tickCounter) -> layer.render(graphics, tickCounter));
    }
}
