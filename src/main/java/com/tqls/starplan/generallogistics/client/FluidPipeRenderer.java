package com.tqls.starplan.generallogistics.client;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

public class FluidPipeRenderer extends PipeRenderer {
    public FluidPipeRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    protected String modelPath() {
        return "fluid_pipe";
    }
}
