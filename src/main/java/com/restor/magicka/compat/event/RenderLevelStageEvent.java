package com.restor.magicka.compat.event;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;

public class RenderLevelStageEvent extends Event {
    public enum Stage {
        AFTER_TRANSLUCENT_BLOCKS,
        AFTER_PARTICLES
    }

    private final Stage stage;
    private final PoseStack poseStack;
    private final Camera camera;
    private final float partialTick;

    public RenderLevelStageEvent(Stage stage, PoseStack poseStack, Camera camera, float partialTick) {
        this.stage = stage;
        this.poseStack = poseStack;
        this.camera = camera;
        this.partialTick = partialTick;
    }

    public Stage getStage() {
        return stage;
    }

    public PoseStack getPoseStack() {
        return poseStack;
    }

    public Camera getCamera() {
        return camera;
    }

    public float getPartialTick() {
        return partialTick;
    }
}
