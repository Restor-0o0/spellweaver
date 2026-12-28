package com.restor.magicka.compat.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;

public class ModifierKeyMapping extends KeyMapping {
    public enum Modifier {
        NONE,
        SHIFT,
        ALT,
        CTRL
    }

    private final Modifier modifier;

    public ModifierKeyMapping(
            String name, Modifier modifier, InputConstants.Type type, int code, String category) {
        super(name, type, code, category);
        this.modifier = modifier;
    }

    public boolean modifierActive() {
        return switch (modifier) {
            case NONE -> true;
            case SHIFT -> Screen.hasShiftDown();
            case ALT -> Screen.hasAltDown();
            case CTRL -> Screen.hasControlDown();
        };
    }
}
