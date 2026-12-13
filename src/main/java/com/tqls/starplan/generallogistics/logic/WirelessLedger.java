package com.tqls.starplan.generallogistics.logic;

import com.tqls.starplan.generallogistics.utils.ModLog;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 无线管理器传输的挂账台账（P0-1，与主管道 PipeTransferHandler 的 PENDING_*_RETURNS 同语义）：
 * 抽取已扣、目标未吃下、回源再被拒时，余量记入台账，下一 pass 优先补投回源容器——
 * 三介质守恒闭环。此前无线侧此场景直接 warn 后丢弃（货物凭空消失）。
 */
public final class WirelessLedger {
    private static final long CIRCUIT_BREAKER = 1_000_000L;

    private record ItemKey(ResourceKey<Level> dim, BlockPos pos, int slot, net.minecraft.world.item.Item item) {
    }

    private record FluidKey(ResourceKey<Level> dim, BlockPos pos, net.minecraft.world.level.material.Fluid fluid) {
    }

    private record ChemKey(ResourceKey<Level> dim, BlockPos pos, Object chemicalHolder) {
    }

    // P1-11：按维度分层——overLimit 位于「每源每槽每 pass」热路径，扁平表会全表遍历；
    // 分层后只扫本维度子表，且维度卸载可整表移除。
    private static final Map<ResourceKey<Level>, Map<ItemKey, ItemStack>> ITEMS = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<FluidKey, FluidStack>> FLUIDS = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<ChemKey, Object>> CHEMICALS = new ConcurrentHashMap<>(); // value: mekanism ChemicalStack
    /** 单维度台账条目软上限：超出仅告警，不淘汰（淘汰会破坏守恒语义——挂账即已扣离源）。 */
    private static final int SOFT_ENTRY_LIMIT = 10_000;

    private static void warnIfOverSoftLimit(String kind, ResourceKey<Level> dim, int size) {
        if (size == SOFT_ENTRY_LIMIT) {
            ModLog.LOGGER.warn("[GL wireless] {} ledger entries in {} reached soft limit {} (no eviction—conservation preserved)",
                    kind, dim.location(), SOFT_ENTRY_LIMIT);
        }
    }

    private WirelessLedger() {
    }

    // ---- 物品 ----

    static boolean itemOverLimit(ResourceKey<Level> dim, BlockPos pos) {
        Map<ItemKey, ItemStack> sub = ITEMS.get(dim);
        if (sub == null) {
            return false;
        }
        long total = 0L;
        for (Map.Entry<ItemKey, ItemStack> e : sub.entrySet()) {
            if (e.getKey().pos().equals(pos) && e.getValue() != null) {
                total += e.getValue().getCount();
            }
        }
        return total > CIRCUIT_BREAKER;
    }

    static void parkItem(ResourceKey<Level> dim, BlockPos pos, int slot, ItemStack left) {
        if (left.isEmpty()) {
            return;
        }
        Map<ItemKey, ItemStack> sub = ITEMS.computeIfAbsent(dim, k -> new ConcurrentHashMap<>());
        ItemStack merged = sub.merge(new ItemKey(dim, pos.immutable(), slot, left.getItem()), left.copy(), (a, b) -> {
            a.grow(b.getCount());
            return a;
        });
        warnIfOverSoftLimit("item", dim, sub.size());
        ModLogBridge.warn("item", pos, left.getCount(), merged.getCount());
    }

    static void retryItems(Level lvl, ResourceKey<Level> dim, BlockPos pos, int slot) {
        Map<ItemKey, ItemStack> sub = ITEMS.get(dim);
        if (sub == null) {
            return;
        }
        List<ItemKey> keys = new ArrayList<>();
        for (ItemKey key : sub.keySet()) {
            if (key.pos().equals(pos) && (slot < 0 || key.slot() == slot)) {
                keys.add(key);
            }
        }
        if (keys.isEmpty()) {
            return;
        }
        keys.sort(Comparator.comparingInt(ItemKey::slot));
        IItemHandler dst = CapabilityCache.item(lvl, pos, null);
        if (dst == null) {
            return;
        }
        for (ItemKey key : keys) {
            ItemStack parked = sub.get(key);
            if (parked == null || parked.isEmpty()) {
                sub.remove(key);
                continue;
            }
            ItemStack rest = insertIntoAll(lvl, pos, dst, parked);
            int settled = parked.getCount() - rest.getCount();
            if (rest.isEmpty()) {
                sub.remove(key, parked);
            } else if (settled > 0) {
                sub.put(key, rest);
            }
        }
    }

    private static ItemStack insertIntoAll(Level lvl, BlockPos pos, IItemHandler dst, ItemStack stack) {
        ItemStack rest = stack.copy();
        // N2：挂账补投大数化——Mek 容器走 IInventorySlot 大数插入（不钳 64），否则大数挂账永远补不进、会堆到熔断。
        if (com.tqls.starplan.generallogistics.utils.MekanismUtils.isMekanismInstalled()) {
            long mek = com.tqls.starplan.generallogistics.compat.mek.GLMekSlotAdapter
                    .insert(lvl, pos, null, rest, rest.getCount(), false);
            if (mek >= 0L) {
                int ins = (int) Math.min(mek, rest.getCount());
                return ins >= rest.getCount() ? ItemStack.EMPTY : rest.copyWithCount(rest.getCount() - ins);
            }
        }
        // 聚合 handler（如路由器）：写入口只有 slot 0（其 insertItem 忽略 slot、每次全下游探测+分配），
        // 按槽遍历会被 slot!=0 守卫拒绝。2026-11-28 与 RouterItemHandler 的 slot 0 收敛配套。
        if (dst instanceof com.tqls.starplan.generallogistics.api.AggregatedItemHandler) {
            return dst.insertItem(0, rest, false);
        }
        // 性能：getSlots() 提到循环外（Mek 每次调用都 new ArrayList）。
        int slots = dst.getSlots();
        for (int slot = 0; slot < slots && !rest.isEmpty(); slot++) {
            rest = dst.insertItem(slot, rest, false);
        }
        return rest;
    }

    // ---- 流体 ----

    static boolean fluidOverLimit(ResourceKey<Level> dim, BlockPos pos) {
        Map<FluidKey, FluidStack> sub = FLUIDS.get(dim);
        if (sub == null) {
            return false;
        }
        long total = 0L;
        for (Map.Entry<FluidKey, FluidStack> e : sub.entrySet()) {
            if (e.getKey().pos().equals(pos) && e.getValue() != null) {
                total += e.getValue().getAmount();
            }
        }
        return total > CIRCUIT_BREAKER;
    }

    static void parkFluid(ResourceKey<Level> dim, BlockPos pos, FluidStack left) {
        if (left.isEmpty()) {
            return;
        }
        Map<FluidKey, FluidStack> sub = FLUIDS.computeIfAbsent(dim, k -> new ConcurrentHashMap<>());
        FluidStack merged = sub.merge(new FluidKey(dim, pos.immutable(), left.getFluid()), left.copy(), (a, b) -> {
            a.grow(b.getAmount());
            return a;
        });
        warnIfOverSoftLimit("fluid", dim, sub.size());
        ModLogBridge.warn("fluid", pos, left.getAmount(), merged.getAmount());
    }

    static void retryFluids(Level lvl, ResourceKey<Level> dim, BlockPos pos) {
        Map<FluidKey, FluidStack> sub = FLUIDS.get(dim);
        if (sub == null) {
            return;
        }
        List<FluidKey> keys = new ArrayList<>();
        for (FluidKey key : sub.keySet()) {
            if (key.pos().equals(pos)) {
                keys.add(key);
            }
        }
        if (keys.isEmpty()) {
            return;
        }
        IFluidHandler dst = CapabilityCache.fluid(lvl, pos, null);
        if (dst == null) {
            return;
        }
        for (FluidKey key : keys) {
            FluidStack parked = sub.get(key);
            if (parked == null || parked.isEmpty()) {
                sub.remove(key);
                continue;
            }
            int filled = dst.fill(parked, IFluidHandler.FluidAction.EXECUTE);
            if (filled >= parked.getAmount()) {
                sub.remove(key, parked);
            } else if (filled > 0) {
                FluidStack rest = parked.copy();
                rest.shrink(filled);
                sub.put(key, rest);
            }
        }
    }

    // ---- 化学品 ----
    // 软依赖 Mekanism：Object 承载 mekanism.api.chemical.ChemicalStack，仅在
    // MekanismUtils.isMekanismInstalled() 守卫内调用；方法体不 import 任何 Mekanism 类型。

    static boolean chemicalOverLimit(ResourceKey<Level> dim, BlockPos pos) {
        Map<ChemKey, Object> sub = CHEMICALS.get(dim);
        if (sub == null) {
            return false;
        }
        long total = 0L;
        for (Map.Entry<ChemKey, Object> e : sub.entrySet()) {
            if (e.getKey().pos().equals(pos) && e.getValue() != null) {
                total += ChemicalOps.amount(e.getValue());
            }
        }
        return total > CIRCUIT_BREAKER;
    }

    static void parkChemical(ResourceKey<Level> dim, BlockPos pos, Object leftStack) {
        if (ChemicalOps.isEmpty(leftStack)) {
            return;
        }
        Object holder = ChemicalOps.holder(leftStack);
        long amount = ChemicalOps.amount(leftStack);
        ChemKey key = new ChemKey(dim, pos.immutable(), holder);
        Map<ChemKey, Object> sub = CHEMICALS.computeIfAbsent(dim, k -> new ConcurrentHashMap<>());
        Object merged = sub.merge(key, ChemicalOps.copyAmount(leftStack, amount),
                (a, b) -> ChemicalOps.copyAmount(a, ChemicalOps.amount(a) + ChemicalOps.amount(b)));
        warnIfOverSoftLimit("chemical", dim, sub.size());
        ModLogBridge.warn("chemical", pos, amount, ChemicalOps.amount(merged));
    }

    static void retryChemicals(Level lvl, ResourceKey<Level> dim, BlockPos pos) {
        Map<ChemKey, Object> sub = CHEMICALS.get(dim);
        if (sub == null) {
            return;
        }
        List<ChemKey> keys = new ArrayList<>();
        for (ChemKey key : sub.keySet()) {
            if (key.pos().equals(pos)) {
                keys.add(key);
            }
        }
        if (keys.isEmpty()) {
            return;
        }
        Object dstObj = CapabilityCache.chemical(lvl, pos, null);
        if (!(dstObj instanceof mekanism.api.chemical.IChemicalHandler dst)) {
            return;
        }
        for (ChemKey key : keys) {
            Object parked = sub.get(key);
            if (ChemicalOps.isEmpty(parked)) {
                sub.remove(key);
                continue;
            }
            mekanism.api.chemical.ChemicalStack toInsert = (mekanism.api.chemical.ChemicalStack) parked;
            mekanism.api.chemical.ChemicalStack left = dst.insertChemical(toInsert, mekanism.api.Action.EXECUTE);
            long settled = toInsert.getAmount() - left.getAmount();
            if (left.isEmpty()) {
                sub.remove(key, parked);
            } else if (settled > 0L) {
                sub.put(key, left);
            }
        }
    }

    /** 维度卸载时整体丢弃并告警（与主管道同策略；台账非持久化数据）。 */
    public static void unloadDimension(ResourceKey<Level> dim) {
        Map<ItemKey, ItemStack> i = ITEMS.remove(dim);
        Map<FluidKey, FluidStack> f = FLUIDS.remove(dim);
        Map<ChemKey, Object> c = CHEMICALS.remove(dim);
        int dropped = (i == null ? 0 : i.size()) + (f == null ? 0 : f.size()) + (c == null ? 0 : c.size());
        if (dropped > 0) {
            ModLog.LOGGER.warn("[GL wireless] {} ledger entries dropped on dimension unload {}", dropped, dim.location());
        }
    }

    /** 日志桥：warn 文本不再谎称 "left in source"——挂账即已扣离源。 */
    private static final class ModLogBridge {
        static void warn(String kind, BlockPos pos, long parked, long inLedger) {
            ModLog.LOGGER.warn("[GL wireless] {} conservation: return-to-source FULL at {} — parked {} for retry ({} in ledger)",
                    kind, pos.toShortString(), parked, inLedger);
        }
    }

    /**
     * 化学栈反射桥（P0-1c）：避免 WirelessLedger 类加载即绑定 Mekanism 类型。
     * 仅在 isMekanismInstalled() 守卫后的调用路径使用。
     */
    private static final class ChemicalOps {
        static boolean isEmpty(Object stack) {
            return stack == null || MekStackShim.isEmpty(stack);
        }

        static Object holder(Object stack) {
            return MekStackShim.holder(stack);
        }

        static long amount(Object stack) {
            return stack == null ? 0L : MekStackShim.amount(stack);
        }

        static Object copyAmount(Object stack, long amount) {
            return MekStackShim.copyAmount(stack, amount);
        }

        static Object asStack(Object stack) {
            return stack;
        }
    }

    /** Mekanism ChemicalStack 的窄接口 shim（同 GLMekElement 的软依赖策略）。 */
    private static final class MekStackShim {
        static boolean isEmpty(Object stack) {
            return ((mekanism.api.chemical.ChemicalStack) stack).isEmpty();
        }

        static Object holder(Object stack) {
            return ((mekanism.api.chemical.ChemicalStack) stack).getChemicalHolder();
        }

        static long amount(Object stack) {
            return ((mekanism.api.chemical.ChemicalStack) stack).getAmount();
        }

        static Object copyAmount(Object stack, long amount) {
            mekanism.api.chemical.ChemicalStack copy = ((mekanism.api.chemical.ChemicalStack) stack).copy();
            copy.setAmount(amount);
            return copy;
        }
    }
}
