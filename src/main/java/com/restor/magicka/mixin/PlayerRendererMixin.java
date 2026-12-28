package com.restor.magicka.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.restor.magicka.compat.NeoForge;
import com.restor.magicka.compat.event.RenderPlayerEvent;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {
    @Inject(
            method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"),
            cancellable = true)
    private void magicka$renderPlayer(
            AbstractClientPlayer player,
            float entityYaw,
            float partialTicks,
            PoseStack poseStack,
            MultiBufferSource buffers,
            int packedLight,
            CallbackInfo ci) {
        if (NeoForge.EVENT_BUS.post(
                        new RenderPlayerEvent.Pre(
                                player, partialTicks, poseStack, buffers, packedLight))
                .isCanceled()) ci.cancel();
    }
}
