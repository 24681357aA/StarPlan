package com.tqls.starplan.generallogistics.blocks.tileentity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class WirelessConnectorTileEntity extends PipeTileEntity {
    private String channel = "";

    public WirelessConnectorTileEntity(@Nullable BlockPos pos, @Nullable BlockState state) {
        super(null, pos, state);
    }

    public String getChannel() { return channel; }
    public String getChannelRaw() { return channel; }
    public void setChannel(String channel) { this.channel = channel; }
}