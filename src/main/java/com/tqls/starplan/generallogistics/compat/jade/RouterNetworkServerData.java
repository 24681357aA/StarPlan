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
        if (!fluids.isEmpty()) {
            data.put("Fluids", fluids);
        }
        // 气体显示统一交给 Mekanism 自带 Jade 集成：它读 RouterChemicalHandler 的按「化学种类」
        // 聚合单罐视图（getChemicalTanks=种类数），每种化学只显示 1 条聚合值。此处不再重复写 Gases，
        // 否则同一气体会有两份渲染（自家一份 + Mekanism 一份）。流体仍由本 provider 提供。
    }
}
