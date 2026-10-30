package com.tqls.starplan.generallogistics.client;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

public class UniversalPipeRenderer extends PipeRenderer {
    public UniversalPipeRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    protected String modelPath() {
        return "universal_pipe";
    }
}
