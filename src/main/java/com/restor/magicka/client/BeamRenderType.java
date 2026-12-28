package com.restor.magicka.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;

final class BeamRenderType {
    private static RenderType beam;

    static void init() {
        beam();
    }

    static RenderType beam() {
        if (beam == null)
            beam =
                    RenderType.create(
                            "magicka_beam",
                            DefaultVertexFormat.POSITION_COLOR,
                            VertexFormat.Mode.QUADS,
                            256,
                            false,
                            true,
                            RenderType.CompositeState.builder()
                                    .setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
                                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                                    .setOutputState(RenderStateShard.WEATHER_TARGET)
                                    .createCompositeState(false));
        return beam;
    }

    private BeamRenderType() {}
}
