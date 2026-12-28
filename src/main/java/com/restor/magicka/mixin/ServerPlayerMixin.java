package com.restor.magicka.mixin;

import com.restor.magicka.compat.NeoForge;
import com.restor.magicka.compat.event.TickEvent;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void magicka$tickPre(CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(
                new TickEvent.PlayerTickEvent((ServerPlayer) (Object) this, TickEvent.Phase.START));
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void magicka$tickPost(CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(
                new TickEvent.PlayerTickEvent((ServerPlayer) (Object) this, TickEvent.Phase.END));
    }
}
