package com.tqls.starplan.generallogistics.logic;

import com.tqls.starplan.generallogistics.blocks.tileentity.PipeTileEntity;
import mekanism.api.Action;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import java.util.Arrays;

public final class GasPipeSupport {
    private GasPipeSupport() {
    }

    public static boolean transferFromSource(Level level, BlockPos srcPos, Direction facing, PipeFilter filter, int mode, int[] dests, PipeTileEntity srcTe, TransferPass pass) {
        Object srcObj = CapabilityCache.chemical(level, srcPos, facing);
        if (srcObj instanceof IChemicalHandler) {
            IChemicalHandler src = (IChemicalHandler) srcObj;
            return transferGases(src, filter, mode, dests, srcTe, pass);
        } else {
            return false;
        }
    }

    private static boolean transferGases(IChemicalHandler src, PipeFilter filter, int mode, int[] dests, PipeTileEntity srcTe, TransferPass pass) {
        int n = 0;
        for (int i = 0; i < dests.length; ++i) {
            if (pass.chemHandler(dests[i]) != null) {
                pass.active[n++] = dests[i];
            }
        }
        if (n <= 0) {
            return false;
        } else {
            boolean moved = false;
            for (int tank = 0; tank < 4; ++tank) {
                ChemicalStack stack = src.getChemicalInTank(tank);
                if (!stack.isEmpty() && filter.matchesChemical(stack)) {
                    int offset = 0;
                    long[] caps = pass.chemCaps(new ChemKey(stack.getChemical()));
                    long remaining = stack.getAmount();
                    long totalAccepted = 0L;
                    Arrays.fill(pass.accept, 0, n, 0L);
                    for (int k = 0; k < n && remaining > 0L; ++k) {
                        int ci = pass.active[(k + offset) % n];
                        long cap = caps[ci];
                        if (cap == 0L) {
                            Object handlerObj = pass.chemHandler(ci);
                            if (!(handlerObj instanceof IChemicalHandler)) {
                                continue;
                            }
                            IChemicalHandler handler = (IChemicalHandler) handlerObj;
                            cap = probeGas(handler, stack);
                            caps[ci] = cap > 0L ? cap : -1L;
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
                        ChemicalStack drained = src.extractChemical(totalAccepted, Action.EXECUTE);
                        if (!drained.isEmpty()) {
                            ChemicalStack moving = drained;
                            for (int k = 0; k < n && !moving.isEmpty(); ++k) {
                                long want = pass.accept[k];
                                if (want > 0L) {
                                    pass.accept[k] = 0L;
                                    int ci = pass.active[(k + offset) % n];
                                    Object handlerObj = pass.chemHandler(ci);
                                    if (handlerObj instanceof IChemicalHandler) {
                                        IChemicalHandler handler = (IChemicalHandler) handlerObj;
                                        ChemicalStack part = moving.copy();
                                        part.setAmount(Math.min(moving.getAmount(), want));
                                        ChemicalStack left = handler.insertChemical(part, Action.EXECUTE);
                                        long inserted = part.getAmount() - left.getAmount();
                                        if (inserted > 0L) {
                                            moving.shrink(inserted);
                                        }
                                    }
                                }
                            }
                            if (!moving.isEmpty()) {
                                src.insertChemical(moving, Action.EXECUTE);
                            }
                            moved = true;
                        }
                    }
                }
            }
            return moved;
        }
    }

    private static long probeGas(IChemicalHandler handler, ChemicalStack stack) {
        long probe = stack.getAmount() > 1152921504606846975L ? Long.MAX_VALUE : Math.max(stack.getAmount() * 8L, 64000L);
        ChemicalStack full = stack.copy();
        full.setAmount(probe);
        ChemicalStack left = handler.insertChemical(full, Action.SIMULATE);
        return probe - left.getAmount();
    }

    public static final class TransferPass {
        final Level level;
        final int[] active;
        final long[] accept;
        private Object[] chemHandlers;
        private static final Object NO_HANDLER = new Object();

        TransferPass(Level level, int size) {
            this.level = level;
            this.active = new int[size];
            this.accept = new long[size];
        }

        Object chemHandler(int di) {
            return null;
        }

        long[] chemCaps(Object key) {
            return new long[1];
        }

        void clearAccept(int n) {
            Arrays.fill(accept, 0, n, 0L);
        }
    }

    private static final class ChemKey {
        final Object type;
        ChemKey(Object type) { this.type = type; }
        public boolean equals(Object o) {
            if (o instanceof ChemKey) {
                return ((ChemKey) o).type == this.type;
            }
            return false;
        }
        public int hashCode() {
            return System.identityHashCode(this.type);
        }
    }
}
