package com.restor.magicka.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

final class BeamRenderType {
    private static RenderType beam;

    static void init(){
        if(beam!=null)return;
        var globals=RenderPipeline.builder().withBindGroupLayout(BindGroupLayouts.GLOBALS).buildSnippet();
        var matricesFog=RenderPipeline.builder(globals)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.FOG)
                .buildSnippet();
        var pipeline=RenderPipeline.builder(matricesFog)
                .withLocation("pipeline/magicka_beam")
                .withVertexShader("core/rendertype_lightning")
                .withFragmentShader("core/rendertype_lightning")
                .withVertexBinding(0,DefaultVertexFormat.POSITION_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withDepthStencilState(new DepthStencilState(RenderPipelines.LIGHTNING.getDepthStencilState().depthTest(),false))
                .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
                .build();
        RenderPipelines.register(pipeline);
        beam=RenderType.create("magicka_beam",RenderSetup.builder(pipeline)
                .setOitPipelines(RenderPipelines.OIT_LIGHTNING)
                .sortOnUpload()
                .createRenderSetup());
    }

    static RenderType beam(){
        if(beam==null)init();
        return beam;
    }

    private BeamRenderType(){}
}
