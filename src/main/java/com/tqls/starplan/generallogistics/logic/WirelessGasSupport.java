package com.tqls.starplan.generallogistics.logic;

import com.tqls.starplan.generallogistics.blocks.tileentity.WirelessManagerTileEntity;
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
                for (int tank = 0; tank < 4; ++tank) {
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
                            ChemicalStack drained = srcHandler.extractChemical(totalAccepted, Action.EXECUTE);
                            if (!drained.isEmpty()) {
                                // t3 守恒修复（G1，原缺陷 :69-74）：抽取后 drained 只置 moved
                                // 从未插入任何目标——无线化学通道抽取即销毁。现在对齐
                                // PipeTransferHandler.transferChemical 的完整插入链：
                                // 逐目标按配额插入 → 余量回源（消费返回值）→ 仍塞不下 warn
                                //（余量留在源内，下个 pass 的 getChemicalInTank 重新可见）。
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
                                                long reProbe = caps[di];
                                                caps[di] = reProbe > 0L ? reProbe - inserted : reProbe;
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
                                        ModLog.LOGGER.warn("[GL wireless] chemical conservation: return-to-source FULL — {} of {} left in source {} tank {}",
                                                back.getAmount(), stack.getChemical(), src.pos.toShortString(), tank);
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
        long probe = stack.getAmount() > 1152921504606846975L ? Long.MAX_VALUE : Math.max(stack.getAmount() * 8L, 64000L);
        ChemicalStack full = stack.copy();
        full.setAmount(probe);
        ChemicalStack left = handler.insertChemical(full, Action.SIMULATE);
        return probe - left.getAmount();
    }
}
