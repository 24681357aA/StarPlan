package com.tqls.starplan.generallogistics.compat.jade;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blocks.RouterBaseBlock;
import com.tqls.starplan.generallogistics.blockentity.WirelessConnectorTileEntity;
import com.tqls.starplan.generallogistics.logic.CapabilityCache;
import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import com.tqls.starplan.generallogistics.logic.RouterWirelessStorage;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.IItemHandler;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IServerDataProvider;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Jade 服务端数据（无线连接器，与路由器同步）：收集「频道 + 同频道所有连接器各路由器组的
 * 物品/流体/气体合并清单」写入 NBT。范围 = 同频道跨组合并（与物品一致）。
 * 物品最多 {@link #MAX_ITEMS} 种；流体、气体各最多 {@link #MAX_FLUID_GAS} 种（对齐路由器）。
 * 只展示、不给连接器暴露能力。化学收集与显示均为软依赖 Mekanism（isMekanismInstalled 守卫）。
 */
public final class WirelessConnectorServerData implements IServerDataProvider<BlockAccessor> {
    public static final WirelessConnectorServerData INSTANCE = new WirelessConnectorServerData();
    private static final ResourceLocation UID =
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "wireless_connector_data");
    private static final int MAX_ITEMS = 8;
    private static final int MAX_FLUID_GAS = 2;
    private static final int MACHINE_BUDGET = 64;
    private static final long CACHE_TTL = 20L;
    private static final int CACHE_MAX = 512;
    private static final Map<String, CacheEntry> CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    private record CacheEntry(long stamp, ListTag items, int total, ListTag fluids, ListTag gases) {
    }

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
        if (channel == null || channel.isEmpty()) {
            return;
        }
        if (!(accessor.getLevel() instanceof ServerLevel sl)) {
            return;
        }

        String cacheKey = sl.dimension().location() + "|" + channel;
        long now = sl.getGameTime();
        CacheEntry cached = CACHE.get(cacheKey);
        if (cached != null && now - cached.stamp() < CACHE_TTL) {
            data.put("Items", cached.items().copy());
            data.putInt("TotalKinds", cached.total());
            data.put("Fluids", cached.fluids().copy());
            data.put("Gases", cached.gases().copy());
            return;
        }

        boolean mek = MekanismUtils.isMekanismInstalled();
        Map<String, long[]> itemCounts = new HashMap<>();
        Map<String, long[]> fluidAmounts = new HashMap<>();
        Map<String, FluidStack> fluidProto = new HashMap<>();
        Map<String, long[]> chemAmounts = new HashMap<>();
        Map<String, ChemicalStack> chemProto = new HashMap<>();
        Set<String> seenMachines = new HashSet<>();
        int budget = MACHINE_BUDGET;
        // 始终包含当前连接器自己（即使未被登记进 RouterWirelessStorage）：
        // 否则单连接器（无第2个同频道设备）时 connectorsOn 可能为空 → 相邻路由器的物品取不到。
        java.util.Set<RouterNetwork.DimPos> connectors = new java.util.HashSet<>(RouterWirelessStorage.get(sl).connectorsOn(channel));
        connectors.add(new RouterNetwork.DimPos(sl, accessor.getPosition()));
        outer:
        for (RouterNetwork.DimPos connPos : connectors) {
            Level w = connPos.dim.equals(sl.dimension()) ? sl : sl.getServer().getLevel(connPos.dim);
            if (w == null) {
                continue;
            }
            for (Direction dir : Direction.values()) {
                BlockPos near = connPos.pos.relative(dir);
                if (!(w.getBlockState(near).getBlock() instanceof RouterBaseBlock)) {
                    continue;
                }
                RouterNetwork.CachedGroup group = RouterNetwork.cachedGroup(w, near);
                if (group == null) {
                    continue;
                }
                for (RouterNetwork.Machine m : RouterNetwork.findMachines(w, group.group, null)) {
                    String mk = m.dim.location() + "|" + m.pos.asLong();
                    if (!seenMachines.add(mk)) {
                        continue;
                    }
                    if (budget-- <= 0) {
                        break outer;
                    }
                    // 物品
                    if ((m.caps & RouterNetwork.CAP_ITEM) != 0) {
                        IItemHandler h = CapabilityCache.item(w, m.pos, m.side.getOpposite());
                        if (h != null) {
                            for (int s = 0; s < h.getSlots(); s++) {
                                ItemStack st = h.getStackInSlot(s);
                                if (st.isEmpty()) {
                                    continue;
                                }
                                String id = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
                                itemCounts.computeIfAbsent(id, k -> new long[1])[0] += st.getCount();
                            }
                        }
                    }
                    // 流体
                    if ((m.caps & RouterNetwork.CAP_FLUID) != 0) {
                        var h = CapabilityCache.fluid(w, m.pos, m.side.getOpposite());
                        if (h != null) {
                            for (int t = 0; t < h.getTanks(); t++) {
                                FluidStack f = h.getFluidInTank(t);
                                if (f.isEmpty()) {
                                    continue;
                                }
                                String id = BuiltInRegistries.FLUID.getKey(f.getFluid()).toString();
                                fluidAmounts.computeIfAbsent(id, k -> new long[1])[0] += f.getAmount();
                                fluidProto.putIfAbsent(id, f.copy());
                            }
                        }
                    }
                    // 化学品（软依赖 Mekanism）
                    if (mek && (m.caps & RouterNetwork.CAP_CHEMICAL) != 0) {
                        Object hObj = CapabilityCache.chemical(w, m.pos, m.side.getOpposite());
                        if (hObj instanceof IChemicalHandler h) {
                            for (int t = 0; t < h.getChemicalTanks(); t++) {
                                ChemicalStack c = h.getChemicalInTank(t);
                                if (c.isEmpty()) {
                                    continue;
                                }
                                String id = c.getChemicalHolder().getRegisteredName();
                                if (id == null || id.isEmpty()) {
                                    continue;
                                }
                                chemAmounts.computeIfAbsent(id, k -> new long[1])[0] += c.getAmount();
                                chemProto.putIfAbsent(id, c.copy());
                            }
                        }
                    }
                }
            }
        }

        ListTag items = buildItems(itemCounts);
        ListTag fluids = buildFluids(fluidAmounts, fluidProto);
        ListTag gases = buildChems(chemAmounts, chemProto);
        data.put("Items", items.copy());
        data.putInt("TotalKinds", itemCounts.size());
        data.put("Fluids", fluids.copy());
        data.put("Gases", gases.copy());

        if (CACHE.size() > CACHE_MAX) {
            CACHE.clear();
        }
        CACHE.put(cacheKey, new CacheEntry(now, items, itemCounts.size(), fluids, gases));
    }

    private static ListTag buildItems(Map<String, long[]> counts) {
        List<Map.Entry<String, long[]>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0]));
        int n = Math.min(MAX_ITEMS, sorted.size());
        ListTag out = new ListTag();
        for (int i = 0; i < n; i++) {
            Map.Entry<String, long[]> e = sorted.get(i);
            CompoundTag c = new CompoundTag();
            c.putString("id", e.getKey());
            c.putLong("count", e.getValue()[0]);
            out.add(c);
        }
        return out;
    }

    private static ListTag buildFluids(Map<String, long[]> amounts, Map<String, FluidStack> proto) {
        List<Map.Entry<String, long[]>> sorted = new ArrayList<>(amounts.entrySet());
        sorted.sort((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0]));
        int n = Math.min(MAX_FLUID_GAS, sorted.size());
        ListTag out = new ListTag();
        for (int i = 0; i < n; i++) {
            Map.Entry<String, long[]> e = sorted.get(i);
            FluidStack p = proto.get(e.getKey());
            if (p == null) {
                continue;
            }
            CompoundTag c = new CompoundTag();
            c.putString("id", e.getKey());
            c.putLong("amount", e.getValue()[0]);
            out.add(c);
        }
        return out;
    }

    private static ListTag buildChems(Map<String, long[]> amounts, Map<String, ChemicalStack> proto) {
        List<Map.Entry<String, long[]>> sorted = new ArrayList<>(amounts.entrySet());
        sorted.sort((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0]));
        int n = Math.min(MAX_FLUID_GAS, sorted.size());
        ListTag out = new ListTag();
        for (int i = 0; i < n; i++) {
            Map.Entry<String, long[]> e = sorted.get(i);
            CompoundTag c = new CompoundTag();
            c.putString("id", e.getKey());
            c.putLong("amount", e.getValue()[0]);
            out.add(c);
        }
        return out;
    }
}
