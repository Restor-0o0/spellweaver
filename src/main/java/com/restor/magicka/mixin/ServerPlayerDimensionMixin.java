package com.restor.magicka.mixin;

import com.restor.magicka.compat.NeoForge;
import com.restor.magicka.compat.event.PlayerEvent;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerDimensionMixin {
    @Inject(method = "setServerLevel", at = @At("TAIL"))
    private void magicka$changedDimension(ServerLevel level, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(
                new PlayerEvent.PlayerChangedDimensionEvent((ServerPlayer) (Object) this));
    }
}
