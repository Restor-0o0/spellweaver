package com.restor.magicka.compat.event;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.player.Player;

public class RenderPlayerEvent extends Event {
    private final Player entity;
    private final AvatarRenderState renderState;
    private final float partialTick;
    private final PoseStack poseStack;
    private final SubmitNodeCollector submitNodeCollector;
    private final CameraRenderState cameraRenderState;

    public RenderPlayerEvent(
            Player entity,
            AvatarRenderState renderState,
            float partialTick,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            CameraRenderState cameraRenderState) {
        this.entity = entity;
        this.renderState = renderState;
        this.partialTick = partialTick;
        this.poseStack = poseStack;
        this.submitNodeCollector = submitNodeCollector;
        this.cameraRenderState = cameraRenderState;
    }

    public Player getEntity() {
        return entity;
    }

    public AvatarRenderState getRenderState() {
        return renderState;
    }

    public float getPartialTick() {
        return partialTick;
    }

    public PoseStack getPoseStack() {
        return poseStack;
    }

    public SubmitNodeCollector getSubmitNodeCollector() {
        return submitNodeCollector;
    }

    public CameraRenderState getCameraRenderState() {
        return cameraRenderState;
    }

    public static class Pre<T extends AvatarRenderState> extends RenderPlayerEvent {
        private final T state;

        public Pre(
                Player entity,
                T renderState,
                float partialTick,
                PoseStack poseStack,
                SubmitNodeCollector submitNodeCollector,
                CameraRenderState cameraRenderState) {
            super(entity, renderState, partialTick, poseStack, submitNodeCollector, cameraRenderState);
            this.state = renderState;
        }

        @Override
        public T getRenderState() {
            return state;
        }
    }
}
