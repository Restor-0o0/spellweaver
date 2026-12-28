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
            String name, Modifier modifier, InputConstants.Type type, int code, Category category) {
        super(name, type, code, category);
        this.modifier = modifier;
    }

    public boolean modifierActive() {
        var window = Minecraft.getInstance().getWindow();
        return switch (modifier) {
            case NONE -> true;
            case SHIFT ->
                    InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_SHIFT)
                            || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_SHIFT);
            case ALT ->
                    InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_ALT)
                            || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_ALT);
            case CTRL ->
                    InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_CONTROL)
                            || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_CONTROL);
        };
    }
}
