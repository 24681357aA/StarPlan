package com.tqls.starplan.generallogistics.logic;

import com.tqls.starplan.generallogistics.blockentity.WirelessManagerTileEntity;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import com.tqls.starplan.generallogistics.utils.ModLog;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public final class WirelessManagerTransferHandler {
    private static final long CAP_UNKNOWN = 0L;
    private static final long CAP_BLOCKED = -1L;

    private WirelessManagerTransferHandler() {
    }

    public static boolean runChannel(Level level, BlockPos managerPos, WirelessManagerTileEntity te, int channel, WirelessManagerTileEntity.ChannelConfig cfg) {
        List extracts = cfg.extracts;
        List outputs = cfg.outputs;
        if (!extracts.isEmpty() && !outputs.isEmpty()) {
            WirelessManagerTransferHandler.ChannelPass pass = new WirelessManagerTransferHandler.ChannelPass(level, outputs);
            boolean moved = false;
            moved |= transferItems(pass, extracts, cfg.filters[0], cfg);
            moved |= transferFluids(pass, extracts, cfg.filters[1], cfg);
            if (MekanismUtils.isMekanismInstalled()) {
                moved |= WirelessGasSupport.transferFromChannel(level, extracts, cfg, pass);
            }
            return moved;
        } else {
            return false;
        }
    }

    private static boolean transferItems(ChannelPass pass, List extracts, PipeFilter filter, WirelessManagerTileEntity.ChannelConfig cfg) {
        int n = pass.activateDestHandlers(0);
        if (n <= 0) {
            return false;
        } else {
            boolean moved = false;
            Iterator var6 = extracts.iterator();
            while (true) {
                WirelessManagerTileEntity.FaceRef src;
                IItemHandler srcHandler;
                do {
                    if (!var6.hasNext()) {
                        return moved;
                    }
                    src = (WirelessManagerTileEntity.FaceRef) var6.next();
                    srcHandler = CapabilityCache.item(pass.level, src.pos, src.side);
                } while (srcHandler == null);

                int[] order = pass.order(n, src.pos, cfg.transferMode);
                // P0-1 熔断：该源挂账超阈值 → 本轮只补投不抽取（防抽→退→丢死循环）。
                if (WirelessLedger.itemOverLimit(pass.level.dimension(), src.pos)) {
                    WirelessLedger.retryItems(pass.level, pass.level.dimension(), src.pos, -1);
                    continue;
                }
                // 性能：getSlots() 提到循环外（Mek 每次调用都 new ArrayList）。
                int srcSlots = srcHandler.getSlots();
                for (int slot = 0; slot < srcSlots; ++slot) {
                    ItemStack stack = srcHandler.getStackInSlot(slot);
                    if (!stack.isEmpty() && filter.matchesItem(stack)) {
                        int offset = cfg.transferMode == 0 ? rrOffset(n, cfg) : 0;
                        long[] caps = pass.itemCaps(new ItemKey(stack.getItem(), stack));
                        long remaining = (long) stack.getCount();
                        long totalAccepted = 0L;
                        pass.clearAccept(n);
                        for (int k = 0; k < n && remaining > 0L; ++k) {
                            int di = order[(k + offset) % n];
                            long cap = caps[di];
                            if (cap == 0L) {
                                IItemHandler handler = pass.itemHandler(di);
                                if (handler == null) {
                                    continue;
                                }
                                cap = probeItem(handler, stack);
                                caps[di] = cap > 0L ? cap : -1L;
                                if (cap <= 0L) {
                                    continue;
                                }
                            } else if (cap < 0L) {
                                continue;
                            }
                            long share = (remaining + (long) (n - k) - 1L) / (long) (n - k);
                            long offer = Math.min(share, Math.min(remaining, cap));
                            if (offer > 0L) {
                                pass.accept[k] = offer;
                                remaining -= offer;
                                totalAccepted += offer;
                            }
                        }
                        if (totalAccepted > 0L) {
                            ItemStack extracted = srcHandler.extractItem(slot, (int) Math.min(totalAccepted, 2147483647L), false);
                            if (!extracted.isEmpty()) {
                                // t3/P0-1：先补投本源历史挂账（费容量不置 moved），再发本轮货。
                                WirelessLedger.retryItems(pass.level, pass.level.dimension(), src.pos, slot);
                                ItemStack moving = extracted;
                                long insertedTotal = 0L;   // P1-10：净移动计数（仅真实插入，非回灌）
                                for (int k = 0; k < n && !moving.isEmpty(); ++k) {
                                    long want = pass.accept[k];
                                    if (want > 0L) {
                                        pass.accept[k] = 0L;
                                        int di = order[(k + offset) % n];
                                        IItemHandler handler = pass.itemHandler(di);
                                        if (handler != null) {
                                            ItemStack part = moving.copy();
                                            part.setCount((int) Math.min((long) moving.getCount(), want));
                                            ItemStack rest = insertInto(handler, part, false);
                                            long inserted = (long) (part.getCount() - rest.getCount());
                                            if (inserted > 0L) {
                                                moving.shrink((int) inserted);
                                                insertedTotal += inserted;
                                                // T-F2 无线侧同款：缓存失效，下轮重探真实空余。
                                                caps[di] = 0L;
                                            }
                                            if (inserted < want) {
                                                long reProbe = probeItem(handler, stack);
                                                caps[di] = reProbe > 0L ? reProbe : -1L;
                                            }
                                        }
                                    }
                                }
                                if (!moving.isEmpty()) {
                                    // t3/P0-1 守恒闭环：回源被拒的余量挂账，下个 pass 优先补投。
                                    // 此前直接 warn 丢弃（货物凭空消失）。
                                    ItemStack left = srcHandler.insertItem(slot, moving, false);
                                    if (!left.isEmpty()) {
                                        WirelessLedger.parkItem(pass.level.dimension(), src.pos, slot, left);
                                    }
                                }
                                // P1-10：净移动——只有真实插入成功才置 moved（回源/挂账不算），
                                // 否则 idleWait 恒被钉在 4t，与 P0-3 叠加形成永久空转。
                                if (insertedTotal > 0L) {
                                    moved = true;
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private static boolean transferFluids(ChannelPass pass, List extracts, PipeFilter filter, WirelessManagerTileEntity.ChannelConfig cfg) {
        int n = pass.activateDestHandlers(1);
        if (n <= 0) {
            return false;
        } else {
            boolean moved = false;
            Iterator var6 = extracts.iterator();
            while (true) {
                WirelessManagerTileEntity.FaceRef src;
                IFluidHandler srcHandler;
                do {
                    if (!var6.hasNext()) {
                        return moved;
                    }
                    src = (WirelessManagerTileEntity.FaceRef) var6.next();
                    srcHandler = CapabilityCache.fluid(pass.level, src.pos, src.side);
                } while (srcHandler == null);

                int[] order = pass.order(n, src.pos, cfg.transferMode);
                // P0-1 熔断：该源挂账超阈值 → 本轮只补投不抽取。
                if (WirelessLedger.fluidOverLimit(pass.level.dimension(), src.pos)) {
                    WirelessLedger.retryFluids(pass.level, pass.level.dimension(), src.pos);
                    continue;
                }
                for (int tank = 0; tank < srcHandler.getTanks(); ++tank) {
                    FluidStack stack = srcHandler.getFluidInTank(tank);
                    if (!stack.isEmpty() && filter.matchesFluid(stack)) {
                        int offset = cfg.transferMode == 0 ? rrOffset(n, cfg) : 0;
                        long[] caps = pass.fluidCaps(new FluidKey(stack.getFluid(), stack));
                        long remaining = (long) stack.getAmount();
                        long totalAccepted = 0L;
                        pass.clearAccept(n);
                        for (int k = 0; k < n && remaining > 0L; ++k) {
                            int di = order[(k + offset) % n];
                            long cap = caps[di];
                            if (cap == 0L) {
                                IFluidHandler handler = pass.fluidHandler(di);
                                if (handler == null) {
                                    continue;
                                }
                                cap = probeFluid(handler, stack);
                                caps[di] = cap > 0L ? cap : -1L;
                                if (cap <= 0L) {
                                    continue;
                                }
                            } else if (cap < 0L) {
                                continue;
                            }
                            long share = (remaining + (long) (n - k) - 1L) / (long) (n - k);
                            long offer = Math.min(share, Math.min(remaining, cap));
                            if (offer > 0L) {
                                pass.accept[k] = offer;
                                remaining -= offer;
                                totalAccepted += offer;
                            }
                        }
                        if (totalAccepted > 0L) {
                            // P0-3：必须用「带介质约束」的 drain 重载——无参 drain(int) 由 handler 自行
                            // 跨全部 tank 分配，逐 tank 循环里会抽出异种介质（串味/被拒/绕过过滤器）。
                            FluidStack drained = srcHandler.drain(
                                    stack.copyWithAmount((int) Math.min(totalAccepted, 2147483647L)),
                                    IFluidHandler.FluidAction.EXECUTE);
                            if (!drained.isEmpty()) {
                                // t3/P0-1：先补投本源历史挂账，再发本轮货。
                                WirelessLedger.retryFluids(pass.level, pass.level.dimension(), src.pos);
                                FluidStack moving = drained;
                                long insertedTotal = 0L;   // P1-10：净移动计数（仅真实填充，非回灌）
                                for (int k = 0; k < n && !moving.isEmpty(); ++k) {
                                    long want = pass.accept[k];
                                    if (want > 0L) {
                                        pass.accept[k] = 0L;
                                        int di = order[(k + offset) % n];
                                        IFluidHandler handler = pass.fluidHandler(di);
                                        if (handler != null) {
                                            FluidStack part = moving.copy();
                                            part.setAmount((int) Math.min((long) moving.getAmount(), want));
                                            int filled = handler.fill(part, IFluidHandler.FluidAction.EXECUTE);
                                            if (filled > 0) {
                                                moving.shrink(filled);
                                                insertedTotal += filled;
                                                // T-F2 无线侧同款：缓存失效，下轮重探真实空余。
                                                caps[di] = 0L;
                                            }
                                            if ((long) filled < want) {
                                                long reProbe = probeFluid(handler, stack);
                                                caps[di] = reProbe > 0L ? reProbe : -1L;
                                            }
                                        }
                                    }
                                }
                                if (!moving.isEmpty()) {
                                    // t3/P0-1 守恒闭环：回源被拒的余量挂账（此前 warn 后丢弃）。
                                    int refilled = srcHandler.fill(moving, IFluidHandler.FluidAction.EXECUTE);
                                    if (refilled > 0) {
                                        moving.shrink(refilled);
                                    }
                                    if (!moving.isEmpty()) {
                                        WirelessLedger.parkFluid(pass.level.dimension(), src.pos, moving);
                                    }
                                }
                                // P1-10：净移动——仅真实填充成功才置 moved。
                                if (insertedTotal > 0L) {
                                    moved = true;
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private static long probeItem(IItemHandler handler, ItemStack stack) {
        // P1-9：与主管道口径对齐——min(源量, probeCap)，不再用已废弃的放大式 max(源量×8, 1024)。
        long probe = Math.min((long) stack.getCount(), PipeTransferHandler.probeCapValue());
        if (probe <= 0L) return 0L;
        ItemStack full = stack.copy();
        full.setCount((int) probe);
        ItemStack rest = insertInto(handler, full, true);
        return probe - (long) rest.getCount();
    }

    private static long probeFluid(IFluidHandler handler, FluidStack stack) {
        int probe = (int) Math.min(2147483647L, Math.max((long) stack.getAmount() * 8L, 16000L));
        FluidStack copy = stack.copy();
        copy.setAmount(probe);
        return (long) handler.fill(copy, IFluidHandler.FluidAction.SIMULATE);
    }

    private static ItemStack insertInto(IItemHandler handler, ItemStack stack, boolean simulate) {
        // P1-9：聚合 handler（路由器）slot 参数无意义、每次 insertItem 内部遍历全部下游，
        // 按 slot 遍历会重复执行 N 次（SIMULATE 累计失真，实测 in=1024/totalCap=192 误判成能收 1024）。
        if (handler instanceof com.tqls.starplan.generallogistics.api.AggregatedItemHandler) {
            return handler.insertItem(0, stack.copy(), simulate);
        }
        ItemStack s = stack.copy();
        // 性能：getSlots() 提到循环外（Mek 每次调用都 new ArrayList）。
        int slots = handler.getSlots();
        for (int slot = 0; slot < slots && !s.isEmpty(); ++slot) {
            s = handler.insertItem(slot, s, simulate);
        }
        return s;
    }

    static int rrOffset(int size, WirelessManagerTileEntity.ChannelConfig cfg) {
        if (size <= 1) {
            return 0;
        } else {
            int rotation = cfg.rr++ % size;
            return (size - rotation) % size;
        }
    }

    static final class ChannelPass {
        static final int KIND_ITEM = 0;
        static final int KIND_FLUID = 1;
        static final int KIND_CHEM = 2;
        final Level level;
        final List dests;
        final long[] accept;
        final int[] active;
        private final int[] orderScratch;
        private Object[] itemHandlers;
        private Object[] fluidHandlers;
        private Object[] chemHandlers;
        private final Map itemCapMap = new HashMap();
        private final Map fluidCapMap = new HashMap();
        private final Map chemCapMap = new HashMap();
        private static final Object NO_HANDLER = new Object();

        ChannelPass(Level level, List dests) {
            this.level = level;
            this.dests = dests;
            int n = dests.size();
            this.accept = new long[n];
            this.active = new int[n];
            this.orderScratch = new int[n];
        }

        int activateDestHandlers(int kind) {
            int n = 0;
            for (int di = 0; di < this.dests.size(); ++di) {
                Object handler = kind == 0 ? this.itemHandler(di) : (kind == 1 ? this.fluidHandler(di) : this.chemHandler(di));
                if (handler != null) {
                    this.active[n++] = di;
                }
            }
            return n;
        }

        IItemHandler itemHandler(int di) {
            if (this.itemHandlers == null) {
                this.itemHandlers = new Object[this.dests.size()];
            }
            Object h = this.itemHandlers[di];
            if (h == null) {
                WirelessManagerTileEntity.FaceRef d = (WirelessManagerTileEntity.FaceRef) this.dests.get(di);
                IItemHandler real = CapabilityCache.item(this.level, d.pos, d.side);
                h = real == null ? NO_HANDLER : real;
                this.itemHandlers[di] = h;
            }
            return h == NO_HANDLER ? null : (IItemHandler) h;
        }

        IFluidHandler fluidHandler(int di) {
            if (this.fluidHandlers == null) {
                this.fluidHandlers = new Object[this.dests.size()];
            }
            Object h = this.fluidHandlers[di];
            if (h == null) {
                WirelessManagerTileEntity.FaceRef d = (WirelessManagerTileEntity.FaceRef) this.dests.get(di);
                IFluidHandler real = CapabilityCache.fluid(this.level, d.pos, d.side);
                h = real == null ? NO_HANDLER : real;
                this.fluidHandlers[di] = h;
            }
            return h == NO_HANDLER ? null : (IFluidHandler) h;
        }

        Object chemHandler(int di) {
            if (this.chemHandlers == null) {
                this.chemHandlers = new Object[this.dests.size()];
            }
            Object h = this.chemHandlers[di];
            if (h == null) {
                WirelessManagerTileEntity.FaceRef d = (WirelessManagerTileEntity.FaceRef) this.dests.get(di);
                Object real = CapabilityCache.chemical(this.level, d.pos, d.side);
                h = real == null ? NO_HANDLER : real;
                this.chemHandlers[di] = h;
            }
            return h == NO_HANDLER ? null : h;
        }

        long[] itemCaps(ItemKey key) {
            return (long[]) this.itemCapMap.computeIfAbsent(key, k -> new long[this.dests.size()]);
        }

        long[] fluidCaps(FluidKey key) {
            return (long[]) this.fluidCapMap.computeIfAbsent(key, k -> new long[this.dests.size()]);
        }

        long[] chemCaps(Object key) {
            return (long[]) this.chemCapMap.computeIfAbsent(key, k -> new long[this.dests.size()]);
        }

        void clearAccept(int n) {
            Arrays.fill(this.accept, 0, n, 0L);
        }

        int[] order(int n, BlockPos srcPos, int mode) {
            if (mode == 0) {
                return this.active;
            } else {
                int[] order = this.orderScratch;
                System.arraycopy(this.active, 0, order, 0, n);
                boolean nearest = mode == 1;
                for (int i = 1; i < n; ++i) {
                    int key = order[i];
                    long keyDist = distSq(((WirelessManagerTileEntity.FaceRef) this.dests.get(key)).pos, srcPos);
                    int j;
                    for (j = i - 1; j >= 0; --j) {
                        long dj = distSq(((WirelessManagerTileEntity.FaceRef) this.dests.get(order[j])).pos, srcPos);
                        boolean before = nearest ? keyDist < dj : keyDist > dj;
                        if (!before) {
                            break;
                        }
                        order[j + 1] = order[j];
                    }
                    order[j + 1] = key;
                }
                return order;
            }
        }

        private static long distSq(BlockPos a, BlockPos b) {
            long dx = (long) (a.getX() - b.getX());
            long dy = (long) (a.getY() - b.getY());
            long dz = (long) (a.getZ() - b.getZ());
            return dx * dx + dy * dy + dz * dz;
        }
    }

    static final class ItemKey {
        final Item item;
        final ItemStack stack;

        ItemKey(Item item, ItemStack stack) {
            this.item = item;
            this.stack = stack;
        }

        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof ItemKey)) return false;
            ItemKey other = (ItemKey) o;
            return this.item == other.item && java.util.Objects.equals(this.stack, other.stack);
        }

        public int hashCode() {
            return 31 * this.item.hashCode() + (this.stack == null ? 0 : this.stack.hashCode());
        }
    }

    static final class FluidKey {
        final Fluid fluid;
        final FluidStack stack;

        FluidKey(Fluid fluid, FluidStack stack) {
            this.fluid = fluid;
            this.stack = stack;
        }

        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof FluidKey)) return false;
            FluidKey other = (FluidKey) o;
            return this.fluid == other.fluid && java.util.Objects.equals(this.stack, other.stack);
        }

        public int hashCode() {
            return 31 * this.fluid.hashCode() + (this.stack == null ? 0 : this.stack.hashCode());
        }
    }
}
