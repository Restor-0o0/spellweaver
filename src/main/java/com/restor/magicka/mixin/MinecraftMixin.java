package com.restor.magicka.mixin;

import com.restor.magicka.compat.NeoForge;
import com.restor.magicka.compat.event.InputEvent;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void magicka$attack(CallbackInfoReturnable<Boolean> cir) {
        if (NeoForge.EVENT_BUS.post(new InputEvent.InteractionKeyMappingTriggered(true, false))
                .isCanceled()) cir.setReturnValue(false);
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void magicka$useItem(CallbackInfo ci) {
        if (NeoForge.EVENT_BUS.post(new InputEvent.InteractionKeyMappingTriggered(false, true))
                .isCanceled()) ci.cancel();
    }
}
