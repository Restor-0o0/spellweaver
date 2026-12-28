package com.restor.magicka.mixin;

import com.restor.magicka.compat.NeoForge;
import com.restor.magicka.compat.event.MovementInputUpdateEvent;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(
            method = "aiStep",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Lnet/minecraft/client/player/ClientInput;tick()V",
                            shift = At.Shift.AFTER))
    private void magicka$movementInput(CallbackInfo ci) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        NeoForge.EVENT_BUS.post(new MovementInputUpdateEvent(self, self.input));
    }
}
