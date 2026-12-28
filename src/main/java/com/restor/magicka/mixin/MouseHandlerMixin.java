package com.restor.magicka.mixin;

import com.restor.magicka.compat.NeoForge;
import com.restor.magicka.compat.event.InputEvent;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
    private void magicka$mouse(long window, int button, int action, int modifiers, CallbackInfo ci) {
        if (NeoForge.EVENT_BUS.post(new InputEvent.MouseButton.Pre(button, action)).isCanceled())
            ci.cancel();
    }
}
