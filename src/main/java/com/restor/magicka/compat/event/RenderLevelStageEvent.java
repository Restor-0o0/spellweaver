package com.restor.magicka.compat.event;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.DeltaTracker;

public class RenderLevelStageEvent extends Event {
    public enum Stage {
        AFTER_TRANSLUCENT_BLOCKS,
        AFTER_PARTICLES
    }

    private final Stage stage;
    private final PoseStack poseStack;
    private final Camera camera;
    private final DeltaTracker partialTick;

    public RenderLevelStageEvent(Stage stage, PoseStack poseStack, Camera camera, DeltaTracker partialTick) {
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

    public DeltaTracker getPartialTick() {
        return partialTick;
    }
}
