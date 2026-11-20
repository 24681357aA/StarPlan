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
        } else {
            boolean moved = false;
            Iterator var6 = extracts.iterator();
            while (true) {
                WirelessManagerTileEntity.FaceRef src;
                Object srcObj;
                do {
                    if (!var6.hasNext()) {
                        return moved;
                    }
                    src = (WirelessManagerTileEntity.FaceRef) var6.next();
                    srcObj = CapabilityCache.chemical(level, src.pos, src.side);
                } while (!(srcObj instanceof IChemicalHandler));

                IChemicalHandler srcHandler = (IChemicalHandler) srcObj;
                int[] order = pass.order(n, src.pos, cfg.transferMode);
                // P0-1 熔断：该源挂账超阈值 → 本轮只补投不抽取。
                if (WirelessLedger.chemicalOverLimit(level.dimension(), src.pos)) {
                    WirelessLedger.retryChemicals(level, level.dimension(), src.pos);
                    continue;
                }
                // P1-8：罐数改用 getChemicalTanks()，不再硬编码 4（否则第 5 罐起永久搬不动）。
                int chemTankCount = srcHandler.getChemicalTanks();
                for (int tank = 0; tank < chemTankCount; ++tank) {
                    ChemicalStack stack = srcHandler.getChemicalInTank(tank);
                    if (!stack.isEmpty() && cfg.filters[2].matchesChemical(stack)) {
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
                                if (!(handlerObj instanceof IChemicalHandler)) {
                                    continue;
                                }
                                IChemicalHandler handler = (IChemicalHandler) handlerObj;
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
                        if (totalAccepted > 0L) {
                            // P0-3：用「带介质约束」的 extractChemical(ChemicalStack, Action) 重载——
                            // 无参 extractChemical(long) 由 handler 自行跨全部 tank 分配，逐 tank 循环里会串味。
                            ChemicalStack drained = srcHandler.extractChemical(stack.copyWithAmount(totalAccepted), Action.EXECUTE);
                            if (!drained.isEmpty()) {
                                // t3/P0-1：先补投本源历史挂账，再发本轮货。
                                WirelessLedger.retryChemicals(level, level.dimension(), src.pos);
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
                                                // T-F2 无线侧同款：缓存失效，下轮重探真实空余。
                                                caps[di] = 0L;
                                            }
                                            if (inserted < want) {
                                                long reProbe = probeGas(handler, stack);
                                                caps[di] = reProbe > 0L ? reProbe : -1L;
                                            }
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
                                        // t3/P0-1 守恒闭环：extractChemical 已扣离源，回源被拒的余量
                                        // 挂账待补投（此前 warn 谎称 "left in source"，实际已销毁）。
                                        WirelessLedger.parkChemical(level.dimension(), src.pos, back);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private static long probeGas(IChemicalHandler handler, ChemicalStack stack) {
        // T-F1 无线侧同款：探测请求量恒为大数，移除 源量×8/64000 钳制（cap 语义=目标真实空余）。
        ChemicalStack full = stack.copy();
        full.setAmount(Long.MAX_VALUE / 4);
        ChemicalStack left = handler.insertChemical(full, Action.SIMULATE);
        return full.getAmount() - left.getAmount();
    }
}
