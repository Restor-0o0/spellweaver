package com.restor.magicka.compat.event;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

public class RegisterGuiLayersEvent extends Event {
    public interface Layer {
        void render(GuiGraphicsExtractor graphics, DeltaTracker timer);
    }

    public void registerAboveAll(Identifier id, Layer layer) {
        HudElementRegistry.addLast(id, (graphics, timer) -> layer.render(graphics, timer));
    }
}
