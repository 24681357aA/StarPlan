package com.tqls.starplan.generallogistics.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import org.jetbrains.annotations.NotNull;

public abstract class PipeRenderer implements BlockEntityRenderer<com.tqls.starplan.generallogistics.blocks.tileentity.PipeTileEntity> {

    @Override
    public void render(com.tqls.starplan.generallogistics.blocks.tileentity.@NotNull PipeTileEntity tileEntity, float partialTick, @NotNull PoseStack poseStack, @NotNull MultiBufferSource buffer, int light, int overlay) {
        // TODO: Implement actual rendering logic
    }
}
