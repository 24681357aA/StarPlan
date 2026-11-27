package com.tqls.starplan.generallogistics.logic;

import com.tqls.starplan.generallogistics.blockentity.WirelessManagerTileEntity;
import com.tqls.starplan.generallogistics.utils.ModLog;
import mekanism.api.Action;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.world.level.Level;

import java.util.Iterator;
import java.util.List;

public final class WirelessGasSupport {
    private WirelessGasSupport() {
    }

    public static boolean transferFromChannel(Level level, List extracts, WirelessManagerTileEntity.ChannelConfig cfg, WirelessManagerTransferHandler.ChannelPass pass) {
        int n = pass.activateDestHandlers(2);
        if (n <= 0) {
            return false;
        }
        boolean moved = false;
        int srcCount = extracts.size();
        int startSi = srcCount > 0 ? Math.min(cfg.chemResumeSrcIdx, srcCount - 1) : 0;
        boolean timedOutHere = false;
        for (int si = startSi; si < srcCount; ++si) {
            if (pass.timedOut()) {
                cfg.chemResumeSrcIdx = si;
                cfg.chemResumeTank = 0;
                timedOutHere = true;
                break;
            }
            WirelessManagerTileEntity.FaceRef src = (WirelessManagerTileEntity.FaceRef) extracts.get(si);
            Object srcObj = CapabilityCache.chemical(level, src.pos, src.side);
            if (!(srcObj instanceof IChemicalHandler srcHandler)) {
                if (si == cfg.chemResumeSrcIdx) {
                    cfg.chemResumeSrcIdx = si + 1;
                    cfg.chemResumeTank = 0;
                }
                continue;
            }
            int[] order = pass.order(n, src.pos, cfg.transferMode);
            // P0-1 熔断：该源挂账超阈值 → 本轮只补投不抽取。
            if (WirelessLedger.chemicalOverLimit(level.dimension(), src.pos)) {
                WirelessLedger.retryChemicals(level, level.dimension(), src.pos);
                continue;
            }
            // B5：探测前先补投本源历史挂账（对齐管道前移）。
            WirelessLedger.retryChemicals(level, level.dimension(), src.pos);
            int chemTankCount = srcHandler.getChemicalTanks();
            // B1：断点续跑——若游标正指向本源，从记录的罐起环形跑。
            int startTank = (si == cfg.chemResumeSrcIdx && chemTankCount > 0) ? Math.floorMod(cfg.chemResumeTank, chemTankCount) : 0;
            for (int ti = 0; ti < chemTankCount; ++ti) {
                int tank = (startTank + ti) % chemTankCount;
                if (pass.timedOut()) {
                    cfg.chemResumeSrcIdx = si;
                    cfg.chemResumeTank = tank;
                    timedOutHere = true;
                    break;
                }
                ChemicalStack stack = srcHandler.getChemicalInTank(tank);
                if (stack.isEmpty() || !cfg.filters[2].matchesChemical(stack)) {
                    continue;
                }
                int offset = cfg.transferMode == 0 ? WirelessManagerTransferHandler.rrOffset(n, cfg) : 0;
                long[] caps = pass.chemCaps(stack.getChemical());
                long remaining = stack.getAmount();
                long totalAccepted = 0L;
                pass.clearAccept(n);
                for (int k = 0; k < n && remaining > 0L; ++k) {
                    int di = order[(k + offset) % n];
                    long cap = caps[di];
                    if (cap == 0L) {
                        Object handlerObj = pass.chemHandler(di);
                        if (!(handlerObj instanceof IChemicalHandler handler)) {
                            continue;
                        }
                        cap = probeGas(handler, stack);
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
                if (totalAccepted <= 0L) {
                    continue;
                }
                // P0-3：用「带介质约束」的 extractChemical(ChemicalStack, Action) 重载，避免逐 tank 循环串味。
                ChemicalStack drained = srcHandler.extractChemical(stack.copyWithAmount(totalAccepted), Action.EXECUTE);
                if (drained.isEmpty()) {
                    continue;
                }
                ChemicalStack moving = drained;
                long insertedTotal = 0L;
                for (int k = 0; k < n && !moving.isEmpty(); ++k) {
                    long want = pass.accept[k];
                    if (want > 0L) {
                        pass.accept[k] = 0L;
                        int di = order[(k + offset) % n];
                        Object handlerObj = pass.chemHandler(di);
                        if (handlerObj instanceof IChemicalHandler handler) {
                            ChemicalStack part = moving.copy();
                            part.setAmount(Math.min(moving.getAmount(), want));
                            ChemicalStack left = handler.insertChemical(part, Action.EXECUTE);
                            long inserted = part.getAmount() - left.getAmount();
                            if (inserted > 0L) {
                                moving.shrink(inserted);
                                insertedTotal += inserted;
                                // B3：精确递减（而非全失效）。
                                caps[di] = Math.max(0L, caps[di] - inserted);
                            }
                            if (inserted < want) {
                                long reProbe = probeGas(handler, stack);
                                caps[di] = reProbe > 0L ? reProbe : -1L;
                            }
                        }
                    }
                }
                // B6：回源前对未竟目标再试一次（对齐管道 back 循环）。
                for (int k = 0; k < n && !moving.isEmpty(); ++k) {
                    int di2 = order[(k + offset) % n];
                    Object h2obj = pass.chemHandler(di2);
                    if (h2obj instanceof IChemicalHandler h2) {
                        ChemicalStack rest2 = moving.copy();
                        ChemicalStack l2 = h2.insertChemical(rest2, Action.EXECUTE);
                        long ins2 = rest2.getAmount() - l2.getAmount();
                        if (ins2 > 0L) {
                            moving.shrink(ins2);
                            insertedTotal += ins2;
                            caps[di2] = Math.max(0L, caps[di2] - ins2);
                        }
                    }
                }
                if (insertedTotal > 0L) {
                    moved = true;
                }
                if (!moving.isEmpty()) {
                    ChemicalStack back = srcHandler.insertChemical(moving, Action.EXECUTE);
                    long returned = moving.getAmount() - back.getAmount();
                    if (returned > 0L) {
                        ModLog.LOGGER.debug("[GL wireless] chemical return-to-source at {} tank {}: {} of {}",
                                src.pos.toShortString(), tank, returned, stack.getChemical());
                    }
                    if (!back.isEmpty()) {
                        WirelessLedger.parkChemical(level.dimension(), src.pos, back);
                    }
                }
            }
            if (timedOutHere) {
                break;
            }
            if (si == cfg.chemResumeSrcIdx) {
                cfg.chemResumeSrcIdx = si + 1;
                cfg.chemResumeTank = 0;
            }
        }
        if (!timedOutHere) {
            cfg.chemResumeSrcIdx = 0;
            cfg.chemResumeTank = 0;
        }
        return moved;
    }

    private static long probeGas(IChemicalHandler handler, ChemicalStack stack) {
        // 共享化：委托管道侧实现（T-F1 口径两处本已一致，收拢到一处维护防漂移）。
        return PipeTransferHandler.Pass.probeGas(handler, stack);
    }
}
