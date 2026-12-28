package com.restor.magicka.mixin;

import com.restor.magicka.compat.NeoForge;
import com.restor.magicka.compat.event.InputEvent;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void magicka$mouse(long handle, MouseButtonInfo buttonInfo, int action, CallbackInfo ci) {
        if (NeoForge.EVENT_BUS.post(new InputEvent.MouseButton.Pre(buttonInfo, action)).isCanceled())
            ci.cancel();
    }
}
