package com.restor.magicka.compat.event;

import net.minecraft.resources.Identifier;

public class RegisterGuiLayersEvent extends Event {
    public interface Layer {
        void render(net.minecraft.client.gui.GuiGraphicsExtractor graphics, net.minecraft.client.DeltaTracker timer);
    }

    public void registerAboveAll(Identifier id, Layer layer) {
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
                id, (graphics, tickCounter) -> layer.render(graphics, tickCounter));
    }
}
