package com.tqls.starplan.generallogistics.logic;

import com.tqls.starplan.generallogistics.blocks.PipeBlock;
import com.tqls.starplan.generallogistics.blocks.tileentity.PipeTileEntity;
import mekanism.api.Action;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 管道传输引擎（P0b-2，L2 根治点）。
 *
 * <p>BFS 网络发现（{@link #discover}）+ {@code NETWORK_CACHE} 分层缓存（同网所有成员共享一个
 * {@link CachedNetwork}，结构变更 {@link #bumpStructure} 主动失效）+ 忙勤闲懒指数退避
 * （{@code idleWait} 4↔40）+ 容量探测 + 多目标公平分配 + 先抽后发、失败回源（保证不凭空产/销）。
 *
 * <p><b>介质无关</b>：靠 {@link PipeTileEntity#mediaMask()} 分支（不 instanceof 具体管道类）。
 * P0b-2 实现物品 / 流体通道；化学（Mekanism）通道在 S3 补入 {@link #Pass#transferSource}。</p>
 */
public final class PipeTransferHandler {
    public static final int TRANSFER_ROUND_ROBIN = 0;
    public static final int TRANSFER_NEAREST = 1;
    public static final int TRANSFER_FARTHEST = 2;

    private static final long CAP_BLOCKED = -1L;
    private static final Map<Level, Map<Long, CachedNetwork>> NETWORK_CACHE = new ConcurrentHashMap<>();

    private PipeTransferHandler() {
    }

    // ---- 公共接口（方块 / 实体调用）----

    /** 结构变更：失效该位置所在网络 + 清能力缓存。 */
    public static void bumpStructure(LevelAccessor world, BlockPos pos) {
        if (!(world instanceof Level level) || level.isClientSide) {
            return;
        }
        Map<Long, CachedNetwork> dimension = NETWORK_CACHE.get(level);
        if (dimension != null && !dimension.isEmpty()) {
            removeNetwork(dimension, pos);
            for (Direction dir : Direction.values()) {
                removeNetwork(dimension, pos.relative(dir));
            }
            if (dimension.isEmpty()) {
                NETWORK_CACHE.remove(level, dimension);
            }
        }
        CapabilityCache.purgeAround(level, pos);
    }

    public static void unloadLevel(Level level) {
        NETWORK_CACHE.remove(level);
        CapabilityCache.unloadLevel(level);
    }

    /** 每 tick 由 {@link PipeTileEntity#serverTick} 驱动。 */
    public static void tickNetwork(PipeTileEntity pipe, Level level, BlockPos pos) {
        if (!pipe.isExtracting()) {
            return;
        }
        long time = level.getGameTime();
        CachedNetwork net = cachedNetwork(level, pos);
        if (net != null && time >= net.nextRun) {
            runNetworkPass(level, pos, net);
        }
    }

    // ---- 缓存 ----

    private static CachedNetwork cachedNetwork(Level level, BlockPos rootPos) {
        Map<Long, CachedNetwork> dimension = NETWORK_CACHE.get(level);
        if (dimension != null) {
            CachedNetwork cached = dimension.get(rootPos.asLong());
            if (cached != null) {
                return cached;
            }
        }
        NetworkGraph graph = discover(level, rootPos);
        if (graph == null) {
            return null;
        }
        if (dimension == null) {
            dimension = NETWORK_CACHE.computeIfAbsent(level, k -> new ConcurrentHashMap<>());
        }
        CachedNetwork entry = new CachedNetwork(graph);
        for (long key : graph.memberKeys) {
            dimension.put(key, entry);
        }
        return entry;
    }

    private static void removeNetwork(Map<Long, CachedNetwork> dimension, BlockPos pos) {
        CachedNetwork network = dimension.get(pos.asLong());
        if (network == null) {
            return;
        }
        dimension.remove(pos.asLong(), network);
        for (long member : network.memberKeys) {
            dimension.remove(member, network);
        }
    }

    // ---- 网络发现（BFS）----

    private static boolean runNetworkPass(Level level, BlockPos rootPos, CachedNetwork net) {
        NetworkGraph graph = net.graph;
        Pass pass = new Pass(level, graph);
        boolean moved = false;
        for (SourcePlan plan : graph.sources) {
            BlockEntity be = level.getBlockEntity(graph.nodes.get(plan.nodeIdx));
            if (be instanceof PipeTileEntity srcTe) {
                moved |= pass.transferSource(srcTe, plan);
            }
        }
        net.idleWait = moved ? 4 : Math.min(40, net.idleWait + 8);
        net.nextRun = level.getGameTime() + net.idleWait;
        return moved;
    }

    private static NetworkGraph discover(Level level, BlockPos rootPos) {
        BlockState rootState = level.getBlockState(rootPos);
        Block rootBlock = rootState.getBlock();
        if (!(rootBlock instanceof PipeBlock)) {
            return null;
        }

        List<BlockPos> nodes = new ArrayList<>();
        Map<BlockPos, Integer> index = new HashMap<>();
        List<List<Integer>> adj = new ArrayList<>();
        List<Connection> conns = new ArrayList<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();

        nodes.add(rootPos);
        index.put(rootPos, 0);
        adj.add(new ArrayList<>());
        queue.add(rootPos);

        while (true) {
            if (queue.isEmpty()) {
                SourcePlan[] sources = buildSources(nodes, adj, conns);
                long[] memberKeys = new long[nodes.size()];
                for (int i = 0; i < nodes.size(); i++) {
                    memberKeys[i] = nodes.get(i).asLong();
                }
                return new NetworkGraph(nodes, conns, sources, memberKeys);
            }

            BlockPos pos = queue.poll();
            int idx = index.get(pos);
            BlockState state = level.getBlockState(pos);
            Block block = state.getBlock();
            if (block.getClass() != rootBlock.getClass()) {
                continue;
            }

            PipeBlock pipe = (PipeBlock) block;
            BlockEntity nodeBe = level.getBlockEntity(pos);

            for (Direction dir : Direction.values()) {
                if (!state.getValue(pipe.getProperty(dir))) {
                    continue;
                }
                BlockPos next = pos.relative(dir);
                BlockState nextState = level.getBlockState(next);
                if (nextState.getBlock().getClass() == block.getClass()) {
                    int nextIdx;
                    if (!index.containsKey(next)) {
                        nextIdx = nodes.size();
                        index.put(next, nextIdx);
                        nodes.add(next);
                        adj.add(new ArrayList<>());
                        queue.add(next);
                    } else {
                        nextIdx = index.get(next);
                    }
                    if (idx < nextIdx) {
                        adj.get(idx).add(nextIdx);
                        adj.get(nextIdx).add(idx);
                    }
                } else {
                    boolean extracting = nodeBe instanceof PipeTileEntity te && te.isExtracting(dir);
                    conns.add(new Connection(idx, dir, next, extracting));
                }
            }
        }
    }

    private static SourcePlan[] buildSources(List<BlockPos> nodes, List<List<Integer>> adj, List<Connection> conns) {
        int connCount = conns.size();
        List<SourcePlan> sources = new ArrayList<>();
        for (int ci = 0; ci < connCount; ci++) {
            Connection c = conns.get(ci);
            if (!c.extract) {
                continue;
            }
            // 候选目标：其它抽取源连接中，容器位置不同的
            int[] base = new int[connCount];
            int baseCount = 0;
            for (int cj = 0; cj < connCount; cj++) {
                if (cj != ci) {
                    Connection d = conns.get(cj);
                    if (!d.containerPos.equals(c.containerPos)) {
                        base[baseCount++] = cj;
                    }
                }
            }
            int[] rr = Arrays.copyOf(base, baseCount);
            int[] dist = bfsDistances(adj, c.nodeIdx);
            int[] nearest = new int[baseCount];
            int[] farthest = new int[baseCount];
            int reachable = 0;
            for (int i = 0; i < baseCount; i++) {
                int nextIdx = base[i];
                if (dist[conns.get(nextIdx).nodeIdx] >= 0) {
                    nearest[reachable] = nextIdx;
                    farthest[reachable] = nextIdx;
                    reachable++;
                }
            }
            sortByDist(nearest, reachable, conns, dist, true);
            sortByDist(farthest, reachable, conns, dist, false);
            int[] nearestArr = Arrays.copyOf(nearest, reachable);
            int[] farthestArr = Arrays.copyOf(farthest, reachable);
            sources.add(new SourcePlan(c.nodeIdx, c, rr, nearestArr, farthestArr));
        }
        return sources.toArray(new SourcePlan[0]);
    }

    private static int[] bfsDistances(List<List<Integer>> adj, int start) {
        int n = adj.size();
        int[] dist = new int[n];
        Arrays.fill(dist, -1);
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        dist[start] = 0;
        queue.add(start);
        while (!queue.isEmpty()) {
            int u = queue.poll();
            for (int v : adj.get(u)) {
                if (dist[v] < 0) {
                    dist[v] = dist[u] + 1;
                    queue.add(v);
                }
            }
        }
        return dist;
    }

    private static void sortByDist(int[] arr, int len, List<Connection> conns, int[] dist, boolean ascending) {
        if (len > 1) {
            Integer[] boxed = new Integer[len];
            for (int i = 0; i < len; i++) {
                boxed[i] = arr[i];
            }
            Comparator<Integer> cmp = Comparator.comparingInt(ix -> dist[conns.get(ix).nodeIdx]);
            if (!ascending) {
                cmp = cmp.reversed();
            }
            Arrays.sort(boxed, cmp);
            for (int i = 0; i < len; i++) {
                arr[i] = boxed[i];
            }
        }
    }

    // ---- 图 / 计划 / 缓存对象 ----

    private static final class CachedNetwork {
        final NetworkGraph graph;
        final long[] memberKeys;
        long nextRun;
        int idleWait = 4;

        CachedNetwork(NetworkGraph graph) {
            this.graph = graph;
            this.memberKeys = graph.memberKeys;
        }
    }

    private record NetworkGraph(List<BlockPos> nodes, List<Connection> conns, SourcePlan[] sources, long[] memberKeys) {
    }

    record Connection(int nodeIdx, Direction side, BlockPos containerPos, boolean extract) {
    }

    record SourcePlan(int nodeIdx, Connection conn, int[] rr, int[] nearest, int[] farthest) {
        int[] destsFor(int mode) {
            return switch (mode) {
                case TRANSFER_NEAREST -> nearest;
                case TRANSFER_FARTHEST -> farthest;
                default -> rr;
            };
        }
    }

    // ---- 每轮传输 Pass ----

    static final class Pass {
        final Level level;
        final NetworkGraph graph;
        final long[] accept;
        final int[] active;
        private Object[] itemHandlers;
        private Object[] fluidHandlers;
        private Object[] chemHandlers;
        private final Map<ItemKey, long[]> itemCapMap = new HashMap<>();
        private final Map<FluidKey, long[]> fluidCapMap = new HashMap<>();
        private final Map<ChemicalKey, long[]> chemCapMap = new HashMap<>();
        private static final Object NO_HANDLER = new Object();

        Pass(Level level, NetworkGraph graph) {
            this.level = level;
            this.graph = graph;
            int n = graph.conns.size();
            this.accept = new long[n];
            this.active = new int[n];
        }

        IItemHandler itemHandler(int ci) {
            if (itemHandlers == null) {
                itemHandlers = new Object[graph.conns.size()];
            }
            Object h = itemHandlers[ci];
            if (h == null) {
                Connection c = graph.conns.get(ci);
                IItemHandler real = CapabilityCache.item(level, c.containerPos(), c.side().getOpposite());
                h = real == null ? NO_HANDLER : real;
                itemHandlers[ci] = h;
            }
            return h == NO_HANDLER ? null : (IItemHandler) h;
        }

        IFluidHandler fluidHandler(int ci) {
            if (fluidHandlers == null) {
                fluidHandlers = new Object[graph.conns.size()];
            }
            Object h = fluidHandlers[ci];
            if (h == null) {
                Connection c = graph.conns.get(ci);
                IFluidHandler real = CapabilityCache.fluid(level, c.containerPos(), c.side().getOpposite());
                h = real == null ? NO_HANDLER : real;
                fluidHandlers[ci] = h;
            }
            return h == NO_HANDLER ? null : (IFluidHandler) h;
        }

        long[] itemCaps(ItemKey key) {
            return itemCapMap.computeIfAbsent(key, k -> new long[graph.conns.size()]);
        }

        long[] fluidCaps(FluidKey key) {
            return fluidCapMap.computeIfAbsent(key, k -> new long[graph.conns.size()]);
        }

        IChemicalHandler chemHandler(int ci) {
            if (chemHandlers == null) {
                chemHandlers = new Object[graph.conns.size()];
            }
            Object h = chemHandlers[ci];
            if (h == null) {
                Connection c = graph.conns.get(ci);
                Object real = CapabilityCache.chemical(level, c.containerPos(), c.side().getOpposite());
                IChemicalHandler typed = real instanceof IChemicalHandler ? (IChemicalHandler) real : null;
                h = typed == null ? NO_HANDLER : typed;
                chemHandlers[ci] = h;
            }
            return h == NO_HANDLER ? null : (IChemicalHandler) h;
        }

        long[] chemCaps(ChemicalKey key) {
            return chemCapMap.computeIfAbsent(key, k -> new long[graph.conns.size()]);
        }

        void clearAccept(int n) {
            Arrays.fill(accept, 0, n, 0L);
        }

        boolean transferSource(PipeTileEntity srcTe, SourcePlan plan) {
            int mask = srcTe.mediaMask();
            int mode = srcTe.getTransferMode();
            int[] dests = plan.destsFor(mode);
            boolean moved = false;
            if ((mask & PipeTileEntity.MEDIA_ITEM) != 0) {
                IItemHandler src = CapabilityCache.item(level, plan.conn().containerPos(), plan.conn().side().getOpposite());
                if (src != null) {
                    moved |= transferItems(src, srcTe.filterFor(PipeTileEntity.MEDIA_ITEM), mode, dests, srcTe);
                }
            }
            if ((mask & PipeTileEntity.MEDIA_FLUID) != 0) {
                IFluidHandler src = CapabilityCache.fluid(level, plan.conn().containerPos(), plan.conn().side().getOpposite());
                if (src != null) {
                    moved |= transferFluids(src, srcTe.filterFor(PipeTileEntity.MEDIA_FLUID), mode, dests, srcTe);
                }
            }
            if ((mask & PipeTileEntity.MEDIA_CHEMICAL) != 0) {
                Object srcObj = CapabilityCache.chemical(level, plan.conn().containerPos(), plan.conn().side().getOpposite());
                if (srcObj instanceof IChemicalHandler src) {
                    moved |= transferChemical(src, srcTe.filterFor(PipeTileEntity.MEDIA_CHEMICAL), mode, dests, srcTe);
                }
            }
            return moved;
        }

        boolean transferItems(IItemHandler src, PipeFilter filter, int mode, int[] dests, PipeTileEntity srcTe) {
            int n = 0;
            for (int di : dests) {
                if (itemHandler(di) != null) {
                    active[n++] = di;
                }
            }
            if (n <= 0) {
                return false;
            }
            boolean moved = false;
            for (int slot = 0; slot < src.getSlots(); slot++) {
                ItemStack stack = src.getStackInSlot(slot);
                if (!stack.isEmpty() && filter.matchesItem(stack)) {
                    int offset = mode == TRANSFER_ROUND_ROBIN ? rrOffset(n, srcTe) : 0;
                    long[] caps = itemCaps(new ItemKey(stack.getItem(), stack.getComponentsPatch()));
                    long remaining = stack.getCount();
                    long totalAccepted = 0L;
                    clearAccept(n);

                    for (int k = 0; k < n && remaining > 0; k++) {
                        int ci = active[(k + offset) % n];
                        long cap = caps[ci];
                        if (cap == 0L) {
                            IItemHandler handler = itemHandler(ci);
                            if (handler == null) {
                                continue;
                            }
                            cap = probeItem(handler, stack);
                            caps[ci] = cap > 0L ? cap : CAP_BLOCKED;
                            if (cap <= 0L) {
                                continue;
                            }
                        } else if (cap < 0L) {
                            continue;
                        }
                        long share = (remaining + (n - k) - 1L) / (n - k);
                        long offer = Math.min(share, Math.min(remaining, cap));
                        if (offer > 0L) {
                            accept[k] = offer;
                            remaining -= offer;
                            totalAccepted += offer;
                        }
                    }

                    if (totalAccepted > 0L) {
                        ItemStack extracted = src.extractItem(slot, (int) Math.min(totalAccepted, Integer.MAX_VALUE), false);
                        if (!extracted.isEmpty()) {
                            ItemStack moving = extracted;
                            for (int k = 0; k < n && !moving.isEmpty(); k++) {
                                long want = accept[k];
                                if (want > 0L) {
                                    accept[k] = 0L;
                                    int ci = active[(k + offset) % n];
                                    IItemHandler handler = itemHandler(ci);
                                    if (handler != null) {
                                        ItemStack part = moving.copy();
                                        part.setCount((int) Math.min(moving.getCount(), want));
                                        ItemStack rest = insertInto(handler, part, false);
                                        int inserted = part.getCount() - rest.getCount();
                                        if (inserted > 0) {
                                            moving.shrink(inserted);
                                            long reProbe = caps[ci];
                                            caps[ci] = reProbe > 0 ? reProbe - inserted : reProbe;
                                        }
                                        if (inserted < want) {
                                            long reProbe = probeItem(handler, stack);
                                            caps[ci] = reProbe > 0 ? reProbe : CAP_BLOCKED;
                                        }
                                    }
                                }
                            }
                            if (!moving.isEmpty()) {
                                src.insertItem(slot, moving, false);
                            }
                            moved = true;
                        }
                    }
                }
            }
            return moved;
        }

        boolean transferFluids(IFluidHandler src, PipeFilter filter, int mode, int[] dests, PipeTileEntity srcTe) {
            int n = 0;
            for (int di : dests) {
                if (fluidHandler(di) != null) {
                    active[n++] = di;
                }
            }
            if (n <= 0) {
                return false;
            }
            boolean moved = false;
            for (int tank = 0; tank < src.getTanks(); tank++) {
                FluidStack stack = src.getFluidInTank(tank);
                if (!stack.isEmpty() && filter.matchesFluid(stack)) {
                    int offset = mode == TRANSFER_ROUND_ROBIN ? rrOffset(n, srcTe) : 0;
                    long[] caps = fluidCaps(new FluidKey(stack.getFluid()));
                    long remaining = stack.getAmount();
                    long totalAccepted = 0L;
                    clearAccept(n);

                    for (int k = 0; k < n && remaining > 0; k++) {
                        int ci = active[(k + offset) % n];
                        long cap = caps[ci];
                        if (cap == 0L) {
                            IFluidHandler handler = fluidHandler(ci);
                            if (handler == null) {
                                continue;
                            }
                            cap = probeFluid(handler, stack);
                            caps[ci] = cap > 0L ? cap : CAP_BLOCKED;
                            if (cap <= 0L) {
                                continue;
                            }
                        } else if (cap < 0L) {
                            continue;
                        }
                        long share = (remaining + (n - k) - 1L) / (n - k);
                        long offer = Math.min(share, Math.min(remaining, cap));
                        if (offer > 0L) {
                            accept[k] = offer;
                            remaining -= offer;
                            totalAccepted += offer;
                        }
                    }

                    if (totalAccepted > 0L) {
                        FluidStack drained = src.drain((int) Math.min(totalAccepted, Integer.MAX_VALUE), IFluidHandler.FluidAction.EXECUTE);
                        if (!drained.isEmpty()) {
                            FluidStack moving = drained;
                            for (int k = 0; k < n && !moving.isEmpty(); k++) {
                                long want = accept[k];
                                if (want > 0L) {
                                    accept[k] = 0L;
                                    int ci = active[(k + offset) % n];
                                    IFluidHandler handler = fluidHandler(ci);
                                    if (handler != null) {
                                        FluidStack part = moving.copy();
                                        part.setAmount((int) Math.min(moving.getAmount(), want));
                                        int filled = handler.fill(part, IFluidHandler.FluidAction.EXECUTE);
                                        if (filled > 0) {
                                            moving.shrink(filled);
                                            long reProbe = caps[ci];
                                            caps[ci] = reProbe > 0 ? reProbe - filled : reProbe;
                                        }
                                        if (filled < want) {
                                            long reProbe = probeFluid(handler, stack);
                                            caps[ci] = reProbe > 0 ? reProbe : CAP_BLOCKED;
                                        }
                                    }
                                }
                            }
                            if (!moving.isEmpty()) {
                                src.fill(moving, IFluidHandler.FluidAction.EXECUTE);
                            }
                            moved = true;
                        }
                    }
                }
            }
            return moved;
        }

        boolean transferChemical(IChemicalHandler src, PipeFilter filter, int mode, int[] dests, PipeTileEntity srcTe) {
            int n = 0;
            for (int di : dests) {
                if (chemHandler(di) != null) {
                    active[n++] = di;
                }
            }
            if (n <= 0) {
                return false;
            }
            boolean moved = false;
            for (int tank = 0; tank < src.getChemicalTanks(); tank++) {
                ChemicalStack stack = src.getChemicalInTank(tank);
                if (!stack.isEmpty() && filter.matchesChemical(stack)) {
                    int offset = mode == TRANSFER_ROUND_ROBIN ? rrOffset(n, srcTe) : 0;
                    long[] caps = chemCaps(new ChemicalKey(stack.getChemical()));
                    long remaining = stack.getAmount();
                    long totalAccepted = 0L;
                    clearAccept(n);

                    for (int k = 0; k < n && remaining > 0L; k++) {
                        int ci = active[(k + offset) % n];
                        long cap = caps[ci];
                        if (cap == 0L) {
                            IChemicalHandler handler = chemHandler(ci);
                            if (handler == null) {
                                continue;
                            }
                            cap = probeGas(handler, stack);
                            caps[ci] = cap > 0L ? cap : CAP_BLOCKED;
                            if (cap <= 0L) {
                                continue;
                            }
                        } else if (cap < 0L) {
                            continue;
                        }
                        long share = (remaining + (long) (n - k) - 1L) / (n - k);
                        long offer = Math.min(share, Math.min(remaining, cap));
                        if (offer > 0L) {
                            accept[k] = offer;
                            remaining -= offer;
                            totalAccepted += offer;
                        }
                    }

                    if (totalAccepted > 0L) {
                        ChemicalStack drained = src.extractChemical(totalAccepted, Action.EXECUTE);
                        if (!drained.isEmpty()) {
                            ChemicalStack moving = drained;
                            for (int k = 0; k < n && !moving.isEmpty(); k++) {
                                long want = accept[k];
                                if (want > 0L) {
                                    accept[k] = 0L;
                                    int ci = active[(k + offset) % n];
                                    IChemicalHandler handler = chemHandler(ci);
                                    if (handler != null) {
                                        ChemicalStack part = moving.copy();
                                        part.setAmount(Math.min(moving.getAmount(), want));
                                        ChemicalStack left = handler.insertChemical(part, Action.EXECUTE);
                                        long inserted = part.getAmount() - left.getAmount();
                                        if (inserted > 0L) {
                                            moving.shrink(inserted);
                                            long reProbe = caps[ci];
                                            caps[ci] = reProbe > 0 ? reProbe - inserted : reProbe;
                                        }
                                        if (inserted < want) {
                                            long reProbe = probeGas(handler, stack);
                                            caps[ci] = reProbe > 0 ? reProbe : CAP_BLOCKED;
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

        private static long probeGas(IChemicalHandler handler, ChemicalStack stack) {
            long probe = stack.getAmount() > (Long.MAX_VALUE / 2)
                    ? Long.MAX_VALUE : Math.max(stack.getAmount() * 8L, 64000L);
            ChemicalStack full = stack.copy();
            full.setAmount(probe);
            ChemicalStack left = handler.insertChemical(full, Action.SIMULATE);
            return probe - left.getAmount();
        }

        private static long probeItem(IItemHandler handler, ItemStack stack) {
            long probe = Math.min(Integer.MAX_VALUE, Math.max((long) stack.getCount() * 8L, 1024L));
            ItemStack full = stack.copy();
            full.setCount((int) probe);
            ItemStack rest = insertInto(handler, full, true);
            return probe - rest.getCount();
        }

        private static long probeFluid(IFluidHandler handler, FluidStack stack) {
            int probe = (int) Math.min(Integer.MAX_VALUE, Math.max((long) stack.getAmount() * 8L, 16000L));
            FluidStack copy = stack.copy();
            copy.setAmount(probe);
            return handler.fill(copy, IFluidHandler.FluidAction.SIMULATE);
        }

        private static ItemStack insertInto(IItemHandler handler, ItemStack stack, boolean simulate) {
            ItemStack s = stack.copy();
            for (int slot = 0; slot < handler.getSlots() && !s.isEmpty(); slot++) {
                s = handler.insertItem(slot, s, simulate);
            }
            return s;
        }

        static int rrOffset(int size, PipeTileEntity srcTe) {
            if (size <= 1) {
                return 0;
            }
            int rotation = srcTe.getAndIncrementRr() % size;
            return (size - rotation) % size;
        }

        record ItemKey(Item item, Object patch) {
            @Override
            public boolean equals(Object o) {
                if (this == o) {
                    return true;
                }
                if (!(o instanceof ItemKey other)) {
                    return false;
                }
                return item == other.item && java.util.Objects.equals(patch, other.patch);
            }

            @Override
            public int hashCode() {
                return 31 * item.hashCode() + java.util.Objects.hashCode(patch);
            }
        }

        record FluidKey(Fluid fluid) {
        }

        record ChemicalKey(Chemical chemical) {
        }
    }
}
