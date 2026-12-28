package com.restor.magicka.compat.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.InputWithModifiers;

public class ModifierKeyMapping extends KeyMapping {
    public enum Modifier {
        NONE,
        SHIFT,
        ALT,
        CTRL
    }

    private final Modifier modifier;

    public ModifierKeyMapping(
            String name, Modifier modifier, InputConstants.Type type, int code, Category category) {
        super(name, type, code, category);
        this.modifier = modifier;
    }

    public Modifier modifier() {
        return modifier;
    }

    public boolean modifierActive(InputWithModifiers input) {
        return switch (modifier) {
            case NONE -> true;
            case SHIFT -> input.hasShiftDown();
            case ALT -> input.hasAltDown();
            case CTRL -> input.hasControlDown();
        };
    }
}
