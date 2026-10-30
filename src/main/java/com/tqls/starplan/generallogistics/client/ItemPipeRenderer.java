package com.tqls.starplan.generallogistics.client;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

public class ItemPipeRenderer extends PipeRenderer {
    public ItemPipeRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    protected String modelPath() {
        return "item_pipe";
    }
}
