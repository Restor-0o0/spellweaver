package com.restor.magicka.client;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

final class BeamRenderType {
    private static RenderType beam;

    static void init(){
        if(beam!=null)return;
        var pipeline=RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                .withLocation("pipeline/magicka_beam")
                .withVertexShader("core/rendertype_lightning")
                .withFragmentShader("core/rendertype_lightning")
                .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
                .withVertexBinding(0,DefaultVertexFormat.POSITION_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withDepthStencilState(new DepthStencilState(RenderPipelines.LIGHTNING.getDepthStencilState().depthTest(),false))
                .build();
        RenderPipelines.register(pipeline);
        beam=RenderType.create("magicka_beam",RenderSetup.builder(pipeline)
                .setOutputTarget(OutputTarget.WEATHER_TARGET)
                .sortOnUpload()
                .createRenderSetup());
    }

    static RenderType beam(){
        if(beam==null)init();
        return beam;
    }

    private BeamRenderType(){}
}
