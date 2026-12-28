package com.restor.magicka.compat.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public class ModifierKeyMapping extends KeyMapping {
    public enum Modifier {
        NONE,
        SHIFT,
        ALT,
        CTRL
    }

    private final Modifier modifier;

    public ModifierKeyMapping(
            String name, Modifier modifier, InputConstants.Type type, int code, KeyMapping.Category category) {
        super(name, type, code, category);
        this.modifier = modifier;
    }

    private static boolean down(int key) {
        var mc = Minecraft.getInstance();
        return mc.getWindow() != null && InputConstants.isKeyDown(mc.getWindow(), key);
    }

    public boolean modifierActive() {
        return switch (modifier) {
            case NONE -> true;
            case SHIFT -> down(GLFW.GLFW_KEY_LEFT_SHIFT) || down(GLFW.GLFW_KEY_RIGHT_SHIFT);
            case ALT -> down(GLFW.GLFW_KEY_LEFT_ALT) || down(GLFW.GLFW_KEY_RIGHT_ALT);
            case CTRL -> down(GLFW.GLFW_KEY_LEFT_CONTROL) || down(GLFW.GLFW_KEY_RIGHT_CONTROL);
        };
    }
}
