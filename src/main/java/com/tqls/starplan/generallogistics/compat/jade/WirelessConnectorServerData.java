package com.tqls.starplan.generallogistics.compat.jade;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blockentity.WirelessConnectorTileEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IServerDataProvider;

/**
 * Jade 服务端数据（无线连接器）：仅写出「频道」字段。
 *
 * <p>用户需求（2026-11-05）：无线连接器不再展示网络资源（物品/流体/气体）——资源
 * 展示交给路由器/其它面板。此处只写频道字段，不遍历网络，避免无谓服务端开销。</p>
 */
public final class WirelessConnectorServerData implements IServerDataProvider<BlockAccessor> {
    public static final WirelessConnectorServerData INSTANCE = new WirelessConnectorServerData();
    private static final ResourceLocation UID =
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "wireless_connector_data");

    private WirelessConnectorServerData() {
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        if (!(accessor.getBlockEntity() instanceof WirelessConnectorTileEntity te)) {
            return;
        }
        String channel = te.getChannel();
        data.putString("Channel", channel == null ? "" : channel);
    }
}