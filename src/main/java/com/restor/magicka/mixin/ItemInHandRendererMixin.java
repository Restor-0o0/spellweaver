package com.restor.magicka.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.restor.magicka.compat.NeoForge;
import com.restor.magicka.compat.event.RenderHandEvent;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void magicka$renderHands(
            float partialTicks,
            PoseStack poseStack,
            MultiBufferSource.BufferSource buffer,
            LocalPlayer player,
            int combinedLight,
            CallbackInfo ci) {
        if (NeoForge.EVENT_BUS.post(new RenderHandEvent()).isCanceled()) ci.cancel();
    }
}
