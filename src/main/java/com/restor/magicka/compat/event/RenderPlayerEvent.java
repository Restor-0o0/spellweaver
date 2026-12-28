package com.restor.magicka.compat.event;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.player.Player;

public class RenderPlayerEvent extends Event {
    private final Player entity;
    private final float partialTick;
    private final PoseStack poseStack;
    private final SubmitNodeCollector submitNodeCollector;
    private final CameraRenderState camera;

    public RenderPlayerEvent(
            Player entity,
            float partialTick,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            CameraRenderState camera) {
        this.entity = entity;
        this.partialTick = partialTick;
        this.poseStack = poseStack;
        this.submitNodeCollector = submitNodeCollector;
        this.camera = camera;
    }

    public Player getEntity() {
        return entity;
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

    public CameraRenderState getCamera() {
        return camera;
    }

    public static class Pre<T extends AvatarRenderState> extends RenderPlayerEvent {
        private final T renderState;

        public Pre(
                T renderState,
                Player entity,
                float partialTick,
                PoseStack poseStack,
                SubmitNodeCollector submitNodeCollector,
                CameraRenderState camera) {
            super(entity, partialTick, poseStack, submitNodeCollector, camera);
            this.renderState = renderState;
        }

        public T getRenderState() {
            return renderState;
        }
    }
}
