package com.restor.magicka.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.restor.magicka.compat.NeoForge;
import com.restor.magicka.compat.event.RenderPlayerEvent;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class PlayerRendererMixin {
    @Inject(
            method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("HEAD"),
            cancellable = true)
    private void magicka$renderPlayer(
            LivingEntityRenderState renderState,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState camera,
            CallbackInfo ci) {
        if (!(renderState instanceof AvatarRenderState avatar)) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (!(mc.level.getEntity(avatar.id) instanceof Player player)) return;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        if (NeoForge.EVENT_BUS.post(
                        new RenderPlayerEvent.Pre(
                                avatar, player, partial, poseStack, collector, camera))
                .isCanceled()) ci.cancel();
    }
}
