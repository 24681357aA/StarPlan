package com.tqls.starplan.generallogistics.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 无线连接器实体（S7）。频道跨区块/存档持久化（步骤 3.4/X10：此前无任何 NBT，
 * 频道随区块卸载丢失）。
 */
public class WirelessConnectorTileEntity extends PipeTileEntity {
    private String channel = "";

    /** 主构造器：由注册工厂以真实 BE type 调用（步骤 3.2，X1 同机理潜伏项闭合）。 */
    public WirelessConnectorTileEntity(@NotNull BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** 兼容旧签名（资源/工具等既有调用点）；委托真实 BE type。 */
    public WirelessConnectorTileEntity(@Nullable BlockPos pos, @Nullable BlockState state) {
        this(com.tqls.starplan.generallogistics.registry.ModBlockEntities.WIRELESS_CONNECTOR_BE.get(), pos, state);
    }

    public String getChannel() { return channel; }
    public String getChannelRaw() { return channel; }
    public void setChannel(String channel) { this.channel = channel == null ? "" : channel; }

    @Override
    public void loadAdditional(CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        super.loadAdditional(compound, provider);
        this.channel = compound.getString("Channel");
    }

    @Override
    public void saveAdditional(@NotNull CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        super.saveAdditional(compound, provider);
        compound.putString("Channel", this.channel);
    }
}
