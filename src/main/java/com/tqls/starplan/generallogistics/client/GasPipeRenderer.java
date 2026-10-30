package com.tqls.starplan.generallogistics.client;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

public class GasPipeRenderer extends PipeRenderer {
    public GasPipeRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    protected String modelPath() {
        return "gas_pipe";
    }
}
