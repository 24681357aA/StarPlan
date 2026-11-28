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
    /** A4：分批提取批数上限（对齐管道 EXTRACT_BATCH_LIMIT），防第三方 handler 失控。 */
    private static final int EXTRACT_BATCH_LIMIT = 128;
    /** B4：空转休眠阈值与最大退避档（对齐管道 IDLE_THRESHOLD/IDLE_MAX_BACKOFF）。 */
    private static final int IDLE_THRESHOLD = 3;
    private static final int IDLE_MAX_BACKOFF = 10;

    private WirelessManagerTransferHandler() {
    }

    public static boolean runChannel(Level level, BlockPos managerPos, WirelessManagerTileEntity te, int channel, WirelessManagerTileEntity.ChannelConfig cfg, long deadlineNanos) {
        List extracts = cfg.extracts;
        List outputs = cfg.outputs;
        if (!extracts.isEmpty() && !outputs.isEmpty()) {
            WirelessManagerTransferHandler.ChannelPass pass = new WirelessManagerTransferHandler.ChannelPass(level, outputs);
            pass.deadlineNanos = deadlineNanos;
            cfg.passCounter++;
            long t0 = System.nanoTime();
            boolean moved = false;
            moved |= transferItems(pass, extracts, cfg.filters[0], cfg);
            moved |= transferFluids(pass, extracts, cfg.filters[1], cfg);
            if (MekanismUtils.isMekanismInstalled()) {
                moved |= WirelessGasSupport.transferFromChannel(level, extracts, cfg, pass);
            }
            // 诊断（对齐管道 [GL] item pass）：仅在有物品抽取时打，空转静默，避免刷屏。
            if (pass.dbgExtracted > 0L && ModLog.LOGGER.isDebugEnabled()) {
                ModLog.LOGGER.debug("[GL wireless] chan={} item pass: extracted={} inserted={} returned={} parked={} elapsed={}ms moved={}",
                        channel, pass.dbgExtracted, pass.dbgInserted, pass.dbgReturned, pass.dbgParked,
                        String.format("%.2f", (System.nanoTime() - t0) / 1e6), moved);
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
        }
        boolean moved = false;
        int srcCount = extracts.size();
        int startSi = srcCount > 0 ? Math.min(cfg.itemResumeSrcIdx, srcCount - 1) : 0;
        boolean timedOutHere = false;
        for (int si = startSi; si < srcCount; ++si) {
            if (pass.timedOut()) {
                cfg.itemResumeSrcIdx = si;
                cfg.itemResumeSlot = 0;
                timedOutHere = true;
                break;
            }
            WirelessManagerTileEntity.FaceRef src = (WirelessManagerTileEntity.FaceRef) extracts.get(si);
            IItemHandler srcHandler = CapabilityCache.item(pass.level, src.pos, src.side);
            if (srcHandler == null) {
                if (si == cfg.itemResumeSrcIdx) {
                    cfg.itemResumeSrcIdx = si + 1;
                    cfg.itemResumeSlot = 0;
                }
                continue;
            }
            int[] order = pass.order(n, src.pos, cfg.transferMode);
            // P0-1 熔断：该源挂账超阈值 → 本轮只补投不抽取（防抽→退→丢死循环）。
            if (WirelessLedger.itemOverLimit(pass.level.dimension(), src.pos)) {
                WirelessLedger.retryItems(pass.level, pass.level.dimension(), src.pos, -1);
                continue;
            }
            // B5：探测前先补投本源历史挂账（对齐管道前移，避免回源余量挤占本轮容量）。
            WirelessLedger.retryItems(pass.level, pass.level.dimension(), src.pos, -1);
            // 性能：getSlots() 提到循环外（Mek 每次调用都 new ArrayList）。
            int srcSlots = srcHandler.getSlots();
            // B1：断点续跑——若游标正指向本源，从记录的槽起环形跑。
            int startSlot = (si == cfg.itemResumeSrcIdx && srcSlots > 0) ? Math.floorMod(cfg.itemResumeSlot, srcSlots) : 0;
            for (int ii = 0; ii < srcSlots; ++ii) {
                int slot = (startSlot + ii) % srcSlots;
                if (pass.timedOut()) {
                    cfg.itemResumeSrcIdx = si;
                    cfg.itemResumeSlot = slot;
                    timedOutHere = true;
                    break;
                }
                ItemStack stack = srcHandler.getStackInSlot(slot);
                if (!stack.isEmpty() && filter.matchesItem(stack)) {
                    int offset = cfg.transferMode == 0 ? rrOffset(n, cfg) : 0;
                    long[] caps = pass.itemCaps(new ItemKey(stack.getItem(), stack));
                    long totalAccepted = probeAndAcceptItems(pass, stack, caps, n, order, offset, cfg);
                    if (totalAccepted > 0L) {
                        moved |= executeItemTransfer(pass, srcHandler, src, slot, stack, caps, totalAccepted, n, order, offset, cfg);
                    }
                }
            }
            if (timedOutHere) {
                break;
            }
            // 本源已完整跑完：若游标正指向它则推进到下一源。
            if (si == cfg.itemResumeSrcIdx) {
                cfg.itemResumeSrcIdx = si + 1;
                cfg.itemResumeSlot = 0;
            }
        }
        if (!timedOutHere) {
            // 全部源跑完且未超时：游标复位。
            cfg.itemResumeSrcIdx = 0;
            cfg.itemResumeSlot = 0;
        }
        return moved;
    }

    /** 探测各频道目标可收量并按均分+carry 填充 accept（自 transferItems 拆出，逻辑原样）。 */
    private static long probeAndAcceptItems(ChannelPass pass, ItemStack stack, long[] caps, int n, int[] order, int offset, WirelessManagerTileEntity.ChannelConfig cfg) {
        // A1：探针/分配总额用 probeCap，不再被源槽单叠视图(stack.getCount)钳在 64。
        long remaining = (long) PipeTransferHandler.probeCap;
        long totalAccepted = 0L;
        pass.clearAccept(n);
        for (int k = 0; k < n && remaining > 0L; ++k) {
            int di = order[(k + offset) % n];
            // B4：连续空转休眠中的目标跳过（省探测/插入；退避到期自动重试）。
            if (isDestIdleSleeping(cfg, (WirelessManagerTileEntity.FaceRef) pass.dests.get(di))) {
                continue;
            }
            long cap = caps[di];
            if (cap == 0L) {
                IItemHandler handler = pass.itemHandler(di);
                if (handler == null) {
                    continue;
                }
                cap = probeItem(pass, di, handler, stack);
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
        return totalAccepted;
    }

    /** 抽取并按 accept 分发；不足回源、再挂账（自 transferItems 拆出，逻辑原样）。返回是否净移动。 */
    private static boolean executeItemTransfer(ChannelPass pass, IItemHandler srcHandler, WirelessManagerTileEntity.FaceRef src, int slot, ItemStack stack, long[] caps, long totalAccepted, int n, int[] order, int offset, WirelessManagerTileEntity.ChannelConfig cfg) {
            // A2/A3/A4：三级抽取——Mek IInventorySlot 大数(不钳64) > 读改写(大容量槽) > 分批(普通槽)。
            ItemStack extracted = ItemStack.EMPTY;
            long mekExtracted = -1L;
            if (MekanismUtils.isMekanismInstalled()) {
                mekExtracted = com.tqls.starplan.generallogistics.compat.mek.GLMekSlotAdapter
                        .extract(pass.level, src.pos, src.side, stack, totalAccepted, false);
            }
            if (mekExtracted >= 0L) {
                if (mekExtracted > 0L) {
                    extracted = stack.copyWithCount((int) Math.min(mekExtracted, Integer.MAX_VALUE));
                }
            } else {
                ItemStack cur = srcHandler.getStackInSlot(slot);
                int slotLimit = cur.isEmpty() ? 0 : srcHandler.getSlotLimit(slot);
                if (!cur.isEmpty() && slotLimit > cur.getMaxStackSize()
                        && ItemStack.isSameItemSameComponents(cur, stack)
                        && srcHandler instanceof net.neoforged.neoforge.items.IItemHandlerModifiable modifiable) {
                    long take = Math.min(totalAccepted, (long) cur.getCount());
                    if (take > 0L) {
                        modifiable.setStackInSlot(slot, cur.copyWithCount(cur.getCount() - (int) take));
                        extracted = cur.copyWithCount((int) take);
                    }
                } else {
                    long wantTotal = totalAccepted;
                    int batches = 0;
                    while (wantTotal > 0L && batches++ < EXTRACT_BATCH_LIMIT) {
                        ItemStack got = srcHandler.extractItem(slot, (int) Math.min(wantTotal, Integer.MAX_VALUE), false);
                        if (got.isEmpty()) {
                            break;
                        }
                        if (extracted.isEmpty()) {
                            extracted = got;
                        } else {
                            extracted.grow(got.getCount());
                        }
                        wantTotal -= got.getCount();
                    }
                }
            }
            if (!extracted.isEmpty()) {
                pass.dbgExtracted += extracted.getCount();
                // B5：挂账补投已前移到 transferItems 探测前，此处不再补投（避免挤占本轮容量）。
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
                            ItemStack rest = insertInto(pass, di, handler, part, false);
                            long inserted = (long) (part.getCount() - rest.getCount());
                            if (inserted > 0L) {
                                moving.shrink((int) inserted);
                                insertedTotal += inserted;
                                // B3：精确递减（而非全失效），保留剩余容量；漂移由重探校正。
                                caps[di] = Math.max(0L, caps[di] - inserted);
                                updateDestIdle(cfg, (WirelessManagerTileEntity.FaceRef) pass.dests.get(di), true);
                            } else {
                                // B4：目标这次一点没吃下 → 空转计数（达阈值退避）。
                                updateDestIdle(cfg, (WirelessManagerTileEntity.FaceRef) pass.dests.get(di), false);
                            }
                            if (inserted < want) {
                                long reProbe = probeItem(pass, di, handler, stack);
                                caps[di] = reProbe > 0L ? reProbe : -1L;
                            }
                        }
                    }
                }
                // B6：回源前对未竟目标再试一次（accept 已被主分发消费，但目标可能仍有空间；对齐管道 back 循环，
                // 避免"只回源补投"在创造源回填被拒时死锁）。
                for (int k = 0; k < n && !moving.isEmpty(); ++k) {
                    int di2 = order[(k + offset) % n];
                    IItemHandler h2 = pass.itemHandler(di2);
                    if (h2 != null) {
                        ItemStack rest2 = insertInto(pass, di2, h2, moving, false);
                        long inserted2 = (long) (moving.getCount() - rest2.getCount());
                        if (inserted2 > 0L) {
                            moving.shrink((int) inserted2);
                            insertedTotal += inserted2;
                            caps[di2] = Math.max(0L, caps[di2] - inserted2);
                        }
                    }
                }
                pass.dbgInserted += insertedTotal;
                if (!moving.isEmpty()) {
                    // t3/P0-1 守恒闭环：回源被拒的余量挂账，下个 pass 优先补投。
                    // 此前直接 warn 丢弃（货物凭空消失）。
                    // N1：回源大数化（Mek IInventorySlot 大数 > 读改写(容量够则并叠) > 单次 insertItem 兜底）。
                    ItemStack left;
                    long mekBack = -1L;
                    if (MekanismUtils.isMekanismInstalled()) {
                        mekBack = com.tqls.starplan.generallogistics.compat.mek.GLMekSlotAdapter
                                .insert(pass.level, src.pos, src.side, moving, moving.getCount(), false);
                    }
                    if (mekBack >= 0L) {
                        int ins = (int) Math.min(mekBack, moving.getCount());
                        left = ins >= moving.getCount() ? ItemStack.EMPTY : moving.copyWithCount(moving.getCount() - ins);
                    } else {
                        ItemStack cur = srcHandler.getStackInSlot(slot);
                        int slotLimit = cur.isEmpty() ? 0 : srcHandler.getSlotLimit(slot);
                        if (!cur.isEmpty() && slotLimit > cur.getMaxStackSize()
                                && ItemStack.isSameItemSameComponents(cur, moving)
                                && srcHandler instanceof net.neoforged.neoforge.items.IItemHandlerModifiable modifiable
                                && (long) cur.getCount() + moving.getCount() <= (long) slotLimit) {
                            modifiable.setStackInSlot(slot, cur.copyWithCount(cur.getCount() + moving.getCount()));
                            left = ItemStack.EMPTY;
                        } else {
                            // 聚合 handler（如路由器）：写入口只有 slot 0（其 insertItem 忽略 slot、
                            // 每次全下游探测+分配），按槽回源会被 slot!=0 守卫拒绝 → 转挂账。
                            // 2026-11-28 与 RouterItemHandler 的 slot 0 收敛配套。
                            left = (srcHandler instanceof com.tqls.starplan.generallogistics.api.AggregatedItemHandler)
                                    ? srcHandler.insertItem(0, moving, false)
                                    : srcHandler.insertItem(slot, moving, false);
                        }
                    }
                    pass.dbgReturned += (long) (moving.getCount() - left.getCount());
                    pass.dbgParked += left.getCount();
                    if (!left.isEmpty()) {
                        WirelessLedger.parkItem(pass.level.dimension(), src.pos, slot, left);
                    }
                }
                // P1-10：净移动——只有真实插入成功才置 moved（回源/挂账不算），
                // 否则 idleWait 恒被钉在 4t，与 P0-3 叠加形成永久空转。
                if (insertedTotal > 0L) {
            return true;
                }
            }
        return false;
    }

    private static boolean transferFluids(ChannelPass pass, List extracts, PipeFilter filter, WirelessManagerTileEntity.ChannelConfig cfg) {
        int n = pass.activateDestHandlers(1);
        if (n <= 0) {
            return false;
        }
        boolean moved = false;
        int srcCount = extracts.size();
        int startSi = srcCount > 0 ? Math.min(cfg.fluidResumeSrcIdx, srcCount - 1) : 0;
        boolean timedOutHere = false;
        for (int si = startSi; si < srcCount; ++si) {
            if (pass.timedOut()) {
                cfg.fluidResumeSrcIdx = si;
                cfg.fluidResumeTank = 0;
                timedOutHere = true;
                break;
            }
            WirelessManagerTileEntity.FaceRef src = (WirelessManagerTileEntity.FaceRef) extracts.get(si);
            IFluidHandler srcHandler = CapabilityCache.fluid(pass.level, src.pos, src.side);
            if (srcHandler == null) {
                if (si == cfg.fluidResumeSrcIdx) {
                    cfg.fluidResumeSrcIdx = si + 1;
                    cfg.fluidResumeTank = 0;
                }
                continue;
            }
            int[] order = pass.order(n, src.pos, cfg.transferMode);
            // P0-1 熔断：该源挂账超阈值 → 本轮只补投不抽取。
            if (WirelessLedger.fluidOverLimit(pass.level.dimension(), src.pos)) {
                WirelessLedger.retryFluids(pass.level, pass.level.dimension(), src.pos);
                continue;
            }
            // B5：探测前先补投本源历史挂账（对齐管道前移）。
            WirelessLedger.retryFluids(pass.level, pass.level.dimension(), src.pos);
            int tankCount = srcHandler.getTanks();
            // B1：断点续跑——若游标正指向本源，从记录的罐起环形跑。
            int startTank = (si == cfg.fluidResumeSrcIdx && tankCount > 0) ? Math.floorMod(cfg.fluidResumeTank, tankCount) : 0;
            for (int ti = 0; ti < tankCount; ++ti) {
                int tank = (startTank + ti) % tankCount;
                if (pass.timedOut()) {
                    cfg.fluidResumeSrcIdx = si;
                    cfg.fluidResumeTank = tank;
                    timedOutHere = true;
                    break;
                }
                FluidStack stack = srcHandler.getFluidInTank(tank);
                if (!stack.isEmpty() && filter.matchesFluid(stack)) {
                    int offset = cfg.transferMode == 0 ? rrOffset(n, cfg) : 0;
                    long[] caps = pass.fluidCaps(new FluidKey(stack.getFluid(), stack));
                    long totalAccepted = probeAndAcceptFluids(pass, stack, caps, n, order, offset);
                    if (totalAccepted > 0L) {
                        moved |= executeFluidTransfer(pass, srcHandler, src, stack, caps, totalAccepted, n, order, offset);
                    }
                }
            }
            if (timedOutHere) {
                break;
            }
            if (si == cfg.fluidResumeSrcIdx) {
                cfg.fluidResumeSrcIdx = si + 1;
                cfg.fluidResumeTank = 0;
            }
        }
        if (!timedOutHere) {
            cfg.fluidResumeSrcIdx = 0;
            cfg.fluidResumeTank = 0;
        }
        return moved;
    }

    /** 探测各频道流体目标可收量并按均分+carry 填充 accept（自 transferFluids 拆出，逻辑原样）。 */
    private static long probeAndAcceptFluids(ChannelPass pass, FluidStack stack, long[] caps, int n, int[] order, int offset) {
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
        return totalAccepted;
    }

    /** drain 并按 accept 分发；不足回源、再挂账（自 transferFluids 拆出，逻辑原样）。返回是否净移动。 */
    private static boolean executeFluidTransfer(ChannelPass pass, IFluidHandler srcHandler, WirelessManagerTileEntity.FaceRef src, FluidStack stack, long[] caps, long totalAccepted, int n, int[] order, int offset) {
        if (totalAccepted > 0L) {
            // P0-3：必须用「带介质约束」的 drain 重载——无参 drain(int) 由 handler 自行
            // 跨全部 tank 分配，逐 tank 循环里会抽出异种介质（串味/被拒/绕过过滤器）。
            FluidStack drained = srcHandler.drain(
                    stack.copyWithAmount((int) Math.min(totalAccepted, 2147483647L)),
                    IFluidHandler.FluidAction.EXECUTE);
            if (!drained.isEmpty()) {
                // B5：挂账补投已前移到 transferFluids 探测前，此处不再补投。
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
                                // B3：精确递减（而非全失效）。
                                caps[di] = Math.max(0L, (long) caps[di] - filled);
                            }
                            if ((long) filled < want) {
                                long reProbe = probeFluid(handler, stack);
                                caps[di] = reProbe > 0L ? reProbe : -1L;
                            }
                        }
                    }
                }
                // B6：回源前对未竟目标再试一次（对齐管道 back 循环，避免只回源死锁）。
                for (int k = 0; k < n && !moving.isEmpty(); ++k) {
                    int di2 = order[(k + offset) % n];
                    IFluidHandler h2 = pass.fluidHandler(di2);
                    if (h2 != null) {
                        FluidStack rest2 = moving.copy();
                        int filled2 = h2.fill(rest2, IFluidHandler.FluidAction.EXECUTE);
                        if (filled2 > 0) {
                            moving.shrink(filled2);
                            insertedTotal += filled2;
                            caps[di2] = Math.max(0L, (long) caps[di2] - filled2);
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
            return true;
                }
            }
        }
        return false;
    }

    private static long probeItem(ChannelPass pass, int di, IItemHandler handler, ItemStack stack) {
        // 共享化：委托管道侧实现，探针口径统一在 PipeTransferHandler 一处维护（P1-9）。
        // 2026-11-26：补上目标上下文（level/pos/side）——此前传 null 使 PipeTransferHandler.Pass.probeItem
        // 内的 Mek 大数分支（GLMekSlotAdapter.probeCapacity）恒短路回退，无线侧只能跑逐槽盲探测。
        WirelessManagerTileEntity.FaceRef d = (WirelessManagerTileEntity.FaceRef) pass.dests.get(di);
        // A1：探针量恒用 probeCap（管道 probeItem 内部再做 min(probeCap, amount)），不再被源槽单叠视图钳制。
        return PipeTransferHandler.Pass.probeItem(pass.level, d.pos, handler, d.side, stack, pass.cachedSlots(di, handler), PipeTransferHandler.probeCap);
    }

    private static long probeFluid(IFluidHandler handler, FluidStack stack) {
        // 共享化 + T-F1 口径对齐：旧副本仍是 max(源量×8,16000) 封顶（P1-9 只同步了 probeItem、漏了 fluid），
        // 现委托管道侧「恒恒大数」口径——一对一直连高吞吐不再被钳死（行为修复点）。
        return PipeTransferHandler.Pass.probeFluid(handler, stack);
    }

    private static ItemStack insertInto(ChannelPass pass, int di, IItemHandler handler, ItemStack stack, boolean simulate) {
        // 共享化：委托管道侧实现（聚合 handler 特判 + 逐槽遍历同一处维护）；
        // 无线侧无槽缓存，传 handler.getSlots() 与原副本自取等价。
        // 2026-11-26：补上目标上下文（level/pos/side）——此前传 null 使 Mek 大数插入分支（GLMekSlotAdapter.insert）恒短路。
        WirelessManagerTileEntity.FaceRef d = (WirelessManagerTileEntity.FaceRef) pass.dests.get(di);
        return PipeTransferHandler.Pass.insertInto(pass.level, d.pos, handler, d.side, stack, simulate, pass.cachedSlots(di, handler));
    }

    /** B4：该目标当前是否处于空转休眠（应跳过探测/插入；退避到期自动重试）。 */
    private static boolean isDestIdleSleeping(WirelessManagerTileEntity.ChannelConfig cfg, WirelessManagerTileEntity.FaceRef d) {
        Long rp = cfg.destIdleRetryPass.get(d);
        return rp != null && cfg.passCounter < rp;
    }

    /** B4：更新目标空转退避（对齐管道 updateIdle：首次连续3次触发，之后每次失败升档，最高10档，到期自动重试）。 */
    private static void updateDestIdle(WirelessManagerTileEntity.ChannelConfig cfg, WirelessManagerTileEntity.FaceRef d, boolean success) {
        if (success) {
            cfg.destIdleFail.put(d, 0);
            cfg.destIdleLevel.put(d, 0);
            cfg.destIdleRetryPass.put(d, 0L);
            return;
        }
        int fail = cfg.destIdleFail.getOrDefault(d, 0) + 1;
        int level = cfg.destIdleLevel.getOrDefault(d, 0);
        boolean trigger = (level == 0) ? (fail >= IDLE_THRESHOLD) : true;
        if (trigger) {
            level = Math.min(level + 1, IDLE_MAX_BACKOFF);
            cfg.destIdleLevel.put(d, level);
            cfg.destIdleRetryPass.put(d, cfg.passCounter + level);
            cfg.destIdleFail.put(d, 0);
        } else {
            cfg.destIdleFail.put(d, fail);
        }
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
        // 诊断（对齐管道 [GL] item pass）：本 pass 物品搬运统计
        long dbgExtracted, dbgInserted, dbgReturned, dbgParked;
        int[] slotCounts; // B2：单 pass 内目标 getSlots 缓存（Mek 每次 getSlots 都 new ArrayList）
        long deadlineNanos = 0L; // B1：本 pass 时间预算截止（System.nanoTime 口径，0=不限）

        /** B1：本 pass 是否已超时间预算。 */
        boolean timedOut() {
            return this.deadlineNanos > 0L && System.nanoTime() >= this.deadlineNanos;
        }

        ChannelPass(Level level, List dests) {
            this.level = level;
            this.dests = dests;
            int n = dests.size();
            this.accept = new long[n];
            this.active = new int[n];
            this.orderScratch = new int[n];
        }

        /** B2：单 pass 内缓存目标 getSlots（Mek 每次调用都 new ArrayList），避免 probeItem/insertInto 重复取。 */
        int cachedSlots(int di, IItemHandler handler) {
            if (this.slotCounts == null) {
                this.slotCounts = new int[this.dests.size()];
                Arrays.fill(this.slotCounts, -1);
            }
            int c = this.slotCounts[di];
            if (c < 0) {
                c = handler.getSlots();
                this.slotCounts[di] = c;
            }
            return c;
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
