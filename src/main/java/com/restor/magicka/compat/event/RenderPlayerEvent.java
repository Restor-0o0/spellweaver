package com.restor.magicka.compat.event;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

public class RenderPlayerEvent extends Event {
    private final AvatarRenderState renderState;
    private final float partialTick;
    private final PoseStack poseStack;
    private final SubmitNodeCollector submitNodeCollector;

    public RenderPlayerEvent(
            AvatarRenderState renderState,
            float partialTick,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector) {
        this.renderState = renderState;
        this.partialTick = partialTick;
        this.poseStack = poseStack;
        this.submitNodeCollector = submitNodeCollector;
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

    public static class Pre extends RenderPlayerEvent {
        public Pre(
                AvatarRenderState renderState,
                float partialTick,
                PoseStack poseStack,
                SubmitNodeCollector submitNodeCollector) {
            super(renderState, partialTick, poseStack, submitNodeCollector);
        }
    }
}
