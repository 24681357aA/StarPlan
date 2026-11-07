package com.tqls.starplan.generallogistics.compat.jade;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blockentity.RouterEnergyTileEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IServerDataProvider;

/**
 * T-D1b：电力路由器诊断服务端数据。诊断字段（接收端/可用/预算/已分/份额）在
 * 服务端 BE 实例上更新，客户端 BE 是另一个对象——直接读客户端字段恒为 0。
 * 走 Jade 标准 ServerData 通道：服务端收集 → NBT → 客户端 tooltip 显示。
 */
public final class EnergyRouterServerData implements IServerDataProvider<BlockAccessor> {
    public static final EnergyRouterServerData INSTANCE = new EnergyRouterServerData();
    private static final ResourceLocation UID =
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "energy_router_diag");

    private EnergyRouterServerData() {
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        if (!(accessor.getBlockEntity() instanceof RouterEnergyTileEntity rte)) {
            return;
        }
        data.putInt("Handlers", rte.getDiagHandlers());
        data.putInt("Alive", rte.getDiagAlive());
        data.putLong("Budget", rte.getDiagBudgetLong());
        data.putLong("Inserted", rte.getDiagInsertedLong());
        data.putLong("Share", rte.getDiagShareLong());
        // T-R1 角色计数：输出面(SINK) / 输入面(SOURCE+AMBIGUOUS) / 双向容器(BIDIRECTIONAL) 各多少
        data.putInt("Sinks", rte.getDiagSinks());
        data.putInt("Sources", rte.getDiagSources());
        data.putInt("Bidir", rte.getDiagBidir());
        // 长整能量（下游聚合 long，可达 9.22E）：供自研 tooltip 能量条显示（不依赖 Mekanism 渲染）。
        var les = rte.getLongEnergyStorage();
        data.putLong("EnergyStored", les.getEnergyStored());
        data.putLong("EnergyCapacity", les.getMaxEnergyStored());
    }
}
