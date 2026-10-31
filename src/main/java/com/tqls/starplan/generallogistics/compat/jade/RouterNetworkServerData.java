package com.tqls.starplan.generallogistics.compat.jade;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blockentity.RouterTileEntity;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import mekanism.api.chemical.ChemicalStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.fluids.FluidStack;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IServerDataProvider;

/**
 * Jade 服务端数据（用户需求：路由器像显示"网络中的物品"一样显示网络中的流体和气体，各最多 2 种）。
 *
 * <p>数据源 = 路由器聚合网络（本组 + 同频道无线桥接，见 {@code RouterTileEntity.snapshotNetworkFluids/
 * snapshotNetworkChemicals}）。物品已由 Jade 自带容器组件读 {@code IItemHandler} 显示，故此处只补流体/气体。</p>
 */
public final class RouterNetworkServerData implements IServerDataProvider<BlockAccessor> {
    public static final RouterNetworkServerData INSTANCE = new RouterNetworkServerData();
    private static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "router_network_data");
    private static final int MAX_EACH = 2;

    private RouterNetworkServerData() {
    }

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        if (!(accessor.getBlockEntity() instanceof RouterTileEntity te)) {
            return;
        }
        ListTag fluids = new ListTag();
        for (FluidStack f : te.snapshotNetworkFluids(MAX_EACH)) {
            CompoundTag e = new CompoundTag();
            e.putString("id", BuiltInRegistries.FLUID.getKey(f.getFluid()).toString());
            e.putLong("amount", f.getAmount());
            fluids.add(e);
        }
        ListTag gases = new ListTag();
        // 软依赖 Mekanism：未安装时跳过气体收集（不触碰任何 Mekanism 类型）。
        if (MekanismUtils.isMekanismInstalled()) {
            for (ChemicalStack c : te.snapshotNetworkChemicals(MAX_EACH)) {
                CompoundTag e = new CompoundTag();
                e.putString("id", c.getChemicalHolder().getRegisteredName());
                e.putLong("amount", c.getAmount());
                gases.add(e);
            }
        }
        if (!fluids.isEmpty()) {
            data.put("Fluids", fluids);
        }
        if (!gases.isEmpty()) {
            data.put("Gases", gases);
        }
    }
}
