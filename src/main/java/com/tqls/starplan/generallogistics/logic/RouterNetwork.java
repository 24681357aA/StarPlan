package com.tqls.starplan.generallogistics.logic;

import com.tqls.starplan.generallogistics.blocks.PipeBlock;
import com.tqls.starplan.generallogistics.blocks.RouterBaseBlock;
import com.tqls.starplan.generallogistics.utils.GasUtils;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import com.tqls.starplan.generallogistics.utils.ModLog;
import mekanism.api.MekanismAPI;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class RouterNetwork {
    public static final int MAX_GROUP_SIZE = 1024;
    public static final int CAP_ITEM = 1;
    public static final int CAP_FLUID = 2;
    public static final int CAP_CHEMICAL = 4;
    public static final int CAP_ENERGY = 8;
    private static final long GROUP_CACHE_TTL = 20L;
    private static final Map<ResourceKey<Level>, Map<Long, CachedGroup>> GROUP_CACHES = new ConcurrentHashMap<>();
    private static volatile int wirelessVersion = 0;

    private RouterNetwork() {
    }

    public static int wirelessVersion() {
        return wirelessVersion;
    }

    public static void bumpWirelessVersion() {
        ++wirelessVersion;
    }

    public static List<DimPos> findGroup(Level level, BlockPos start) {
        return cachedGroup(level, start).group;
    }

    public static CachedGroup cachedGroup(Level level, BlockPos start) {
        Map<Long, CachedGroup> dimension = GROUP_CACHES.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>());
        CachedGroup cached = dimension.get(start.asLong());
        long time = level.getGameTime();
        int wireless = wirelessVersion();
        if (cached != null && cached.wireless == wireless && time - cached.stamp < GROUP_CACHE_TTL) {
            return cached;
        } else {
            List<DimPos> group = findGroupUncached(level, start);
            List<Long> sameDim = new ArrayList<>();
            for (DimPos dp : group) {
                if (dp.dim.equals(level.dimension())) {
                    sameDim.add(dp.pos.asLong());
                }
            }
            long[] memberKeys = new long[sameDim.size()];
            for (int i = 0; i < memberKeys.length; i++) {
                memberKeys[i] = sameDim.get(i);
            }
            CachedGroup built = new CachedGroup(time, wireless, List.copyOf(group), memberKeys);
            for (long key : memberKeys) {
                dimension.put(key, built);
            }
            return built;
        }
    }

    /** 路由组 BFS 跳过未加载成员的节流 debug（P-3 可观测；TTL 自愈已有，不加重试）。 */
    private static final long SKIP_LOG_INTERVAL_TICKS = 200L;
    private static final java.util.concurrent.ConcurrentHashMap<ResourceKey<Level>, Long> LAST_SKIP_LOG =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static void noteSkipLog(Level world, BlockPos pos) {
        long now = world.getGameTime();
        Long last = LAST_SKIP_LOG.get(world.dimension());
        if (last == null || now - last >= SKIP_LOG_INTERVAL_TICKS) {
            LAST_SKIP_LOG.put(world.dimension(), now);
            ModLog.LOGGER.debug("[GL] router group BFS skipped unloaded member {} — dormant, TTL rebuild will pick it up",
                    pos.toShortString());
        }
    }

    private static List<DimPos> findGroupUncached(Level level, BlockPos start) {
        Map<ResourceKey<Level>, RouterGhostStorage> ghostCache = new HashMap<>();
        List<DimPos> group = new ArrayList<>();
        Set<DimPos> seen = new HashSet<>();
        ArrayDeque<DimPos> queue = new ArrayDeque<>();
        DimPos startPos = new DimPos(level, start);
        seen.add(startPos);
        queue.add(startPos);

        while (!queue.isEmpty() && group.size() < MAX_GROUP_SIZE) {
            DimPos dp = queue.poll();
            group.add(dp);
            Level world = levelFor(level, dp.dim);
            if (world != null) {
                // 步骤 4.6（X25 伴生）→ 问题3（P-3）：组成员位置未加载时跳过扩展（getBlockState
                // 会同步加载区块——跨维路由 BFS 是潜在 TPS 杀手）；位置本身仍保留在组内，
                // 等区块加载后下一轮缓存重建（TTL 20t）自然纳入。跳过可观测（节流 debug）。
                if (!world.isLoaded(dp.pos)) {
                    noteSkipLog(world, dp.pos);
                    continue;
                }
                RouterGhostStorage ghosts = null;
                if (world instanceof ServerLevel) {
                    ghosts = ghostCache.computeIfAbsent(dp.dim, d -> RouterGhostStorage.get(world));
                }
                if (ghosts != null) {
                    BlockState state = world.getBlockState(dp.pos);
                    if (isRouter(world, ghosts, dp.pos, state)) {
                        for (Direction direction : Direction.values()) {
                            if (connectsTo(world, ghosts, dp.pos, state, direction)) {
                                DimPos neighbor = new DimPos(dp.dim, dp.pos.relative(direction));
                                if (seen.add(neighbor)) {
                                    queue.add(neighbor);
                                }
                            }
                        }
                    }
                    // 审计 P1#5：同频道无线连接器并入组（对齐参考版 1.20.1）——
                    // 组员是连接器时，把同频道其它连接器也入队，组 BFS 跨频道传播，
                    // findEnergyMachines/findMachines 天然覆盖远端路由组的机器。
                    if (state.getBlock() instanceof com.tqls.starplan.generallogistics.blocks.WirelessConnectorBlock
                            && world instanceof ServerLevel serverLevel) {
                        String channel = RouterWirelessStorage.get(serverLevel).channelAt(dp);
                        if (channel != null && !channel.isEmpty()) {
                            for (DimPos np : RouterWirelessStorage.get(serverLevel).connectorsOn(channel)) {
                                if (seen.contains(np)) continue;
                                Level nw = levelFor(level, np.dim);
                                if (nw != null && nw.isLoaded(np.pos)
                                        && nw.getBlockState(np.pos).getBlock() instanceof com.tqls.starplan.generallogistics.blocks.WirelessConnectorBlock
                                        && seen.add(np)) {
                                    queue.add(np);
                                }
                            }
                        }
                    }
                }
            }
        }
        return group;
    }

    public static List<Machine> findMachines(Level level, Collection<DimPos> group, @Nullable BlockPos origin) {
        Map<DimPos, Integer> dist = origin == null ? Map.of() : bfsDistances(level, group, origin);
        List<Machine> machines = new ArrayList<>();
        Set<DimPos> seen = new HashSet<>();
        Map<ResourceKey<Level>, RouterGhostStorage> ghostCache = new HashMap<>();

        for (DimPos dp : group) {
            Level world = levelFor(level, dp.dim);
            if (world == null) continue;

            RouterGhostStorage ghosts = null;
            if (world instanceof ServerLevel) {
                ghosts = ghostCache.computeIfAbsent(dp.dim, d -> RouterGhostStorage.get(world));
            }
            if (ghosts == null) continue;

            BlockState state = world.getBlockState(dp.pos);
            RouterGhostStorage.GhostData ghost = ghosts.get(dp.pos);

            for (Direction dir : Direction.values()) {
                if (!isBlockedAt(world, ghosts, dp.pos, state, ghost, dir)) {
                    BlockPos mpos = dp.pos.relative(dir);
                    if (world.isLoaded(mpos)) {
                        BlockState mstate = world.getBlockState(mpos);
                        if (!mstate.isAir() && !(mstate.getBlock() instanceof RouterBaseBlock)
                                && !(mstate.getBlock() instanceof PipeBlock)
                                && !ghosts.has(mpos) && seen.add(new DimPos(dp.dim, mpos))) {
                            BlockEntity be = world.getBlockEntity(mpos);
                            int caps = 0;
                            if (be != null) {
                                caps = capsOf(be, dir.getOpposite());
                            }
                            machines.add(new Machine(dp.dim, dp.pos, dir, mpos, dist.getOrDefault(dp, 0), caps, Machine.EnergyRole.SINK_ONLY));
                        }
                    }
                }
            }
        }
        return machines;
    }

    public static List<Machine> findEnergyMachines(Level level, Collection<DimPos> group, @Nullable BlockPos origin) {
        Map<DimPos, Integer> dist = origin == null ? Map.of() : bfsDistances(level, group, origin);
        List<Machine> machines = new ArrayList<>();
        Set<DimPos> seen = new HashSet<>();
        Map<ResourceKey<Level>, RouterGhostStorage> ghostCache = new HashMap<>();

        for (DimPos dp : group) {
            Level world = levelFor(level, dp.dim);
            if (world == null) continue;

            RouterGhostStorage ghosts = null;
            if (world instanceof ServerLevel) {
                ghosts = ghostCache.computeIfAbsent(dp.dim, d -> RouterGhostStorage.get(world));
            }
            if (ghosts == null) continue;

            BlockState state = world.getBlockState(dp.pos);
            RouterGhostStorage.GhostData ghost = ghosts.get(dp.pos);

            for (Direction dir : Direction.values()) {
                if (!isBlockedAt(world, ghosts, dp.pos, state, ghost, dir)) {
                    BlockPos mpos = dp.pos.relative(dir);
                    if (world.isLoaded(mpos)) {
                        BlockState mstate = world.getBlockState(mpos);
                        if (!mstate.isAir() && !(mstate.getBlock() instanceof RouterBaseBlock) && !(mstate.getBlock() instanceof PipeBlock) && !ghosts.has(mpos) && seen.add(new DimPos(dp.dim, mpos))) {
                            BlockEntity be = world.getBlockEntity(mpos);
                            if (be != null) {
                                Direction facing = dir.getOpposite();
                                try {
                                    IEnergyStorage handler = world.getCapability(
                                            Capabilities.EnergyStorage.BLOCK, mpos,
                                            mstate, be, facing);
                                    if (handler != null && (handler.canReceive() || handler.canExtract())) {
                                        // 优先按 Mekanism 面配置判角色（null = 该面 NONE/禁用，不连、跳过）
                                        Machine.EnergyRole role = classifyEnergy(world, mpos, dir, be, handler);
                                        if (role != null) {
                                            boolean dual = isBidirectionalEnergyFace(dir, be, handler);
                                            machines.add(new Machine(dp.dim, dp.pos, dir, mpos, dist.getOrDefault(dp, 0), CAP_ENERGY, role, dual));
                                        }
                                    }
                                } catch (Throwable e) {
                                    // ignore
                                }
                            }
                        }
                    }
                }
            }
        }
        return machines;
    }

    /**
     * 角色判定（增强版，2026-11-07）：
     * <ul>
     *   <li><b>Mekanism 可配置方块</b>（{@code TileEntityConfigurableMachine}）——读「该连接面的 DataType 配置」
     *       判定（NONE/INPUT/OUTPUT/INPUT_OUTPUT）。面配置是静态的，<b>不受容器空/满影响</b>。</li>
     *   <li>其余方块 —— 沿用 {@link #classifyEnergy(IEnergyStorage)} 的 canReceive/canExtract + SIMULATE 探测。</li>
     * </ul>
     *
     * <p>为什么必须读面配置：Mekanism 的 Forge {@code IEnergyStorage} 把 {@code canReceive()/canExtract()}
     * 硬编码为 {@code true}（ForgeEnergyIntegration），{@code EnergyCubeEnergyContainer} 也用
     * {@code ConstantPredicates.alwaysTrue()}——故只能落到 SIMULATE「探当前能否收」；储罐装满后
     * receive=0、extract&gt;0 会被误判成 SOURCE_ONLY（满罐翻成源 → 路由器不再送电 → 下游聚合归零、自研条消失）。</p>
     *
     * <p>方向映射（容器面视角）：容器该面 {@code INPUT}=能量流入容器 → 路由器送电(SINK)；
     * {@code OUTPUT}=能量流出容器 → 路由器取电(SOURCE)；{@code INPUT_OUTPUT}=双向(AMBIGUOUS)。</p>
     *
     * @return {@code null} 表示该面 NONE/禁用（不连，调用方跳过）；否则为判定出的角色。
     */
    @Nullable
    public static Machine.EnergyRole classifyEnergy(Level world, BlockPos mpos, Direction dir,
                                                    @Nullable BlockEntity be, IEnergyStorage handler) {
        if (be != null && MekanismUtils.isMekanismInstalled()) {
            try {
                if (be instanceof mekanism.common.tile.prefab.TileEntityConfigurableMachine machine) {
                    var info = machine.configComponent.getConfig(mekanism.common.lib.transmitter.TransmissionType.ENERGY);
                    if (info != null) {
                        // 容器侧接触面 = 路由器看它的反向
                        Direction containerFace = dir.getOpposite();
                        var rel = mekanism.api.RelativeSide.fromDirections(machine.getDirection(), containerFace);
                        var dt = info.getDataType(rel);
                        if (dt == null || dt == mekanism.common.tile.component.config.DataType.NONE || !info.isSideEnabled(rel)) {
                            return null; // 该面不连
                        }
                        boolean canOut = dt.canOutput(); // OUTPUT/OUTPUT_1/OUTPUT_2/INPUT_OUTPUT
                        boolean canIn = dt == mekanism.common.tile.component.config.DataType.INPUT
                                || dt == mekanism.common.tile.component.config.DataType.INPUT_1
                                || dt == mekanism.common.tile.component.config.DataType.INPUT_2
                                || dt == mekanism.common.tile.component.config.DataType.INPUT_OUTPUT;
                        if (canIn && canOut) {
                            // 双向面（INPUT_OUTPUT）：供应优先——能抽出电（SIMULATE）→ 供应端，否则接收端
                            long give = handler.extractEnergy(Integer.MAX_VALUE, true);
                            return give > 0 ? Machine.EnergyRole.SOURCE_ONLY : Machine.EnergyRole.SINK_ONLY;
                        }
                        if (canIn) {
                            return Machine.EnergyRole.SINK_ONLY;      // 容器进 → 路由器送电
                        }
                        if (canOut) {
                            return Machine.EnergyRole.SOURCE_ONLY;    // 容器出 → 路由器取电
                        }
                        return null;
                    }
                }
            } catch (Throwable ignored) {
                // 读面配置失败 → 回退原判定
            }
        }
        return classifyEnergy(handler);
    }

    /**
     * 该连接面是否为「双向面」（Mek 面配置 INPUT_OUTPUT，或恒双向 handler）。
     * 双向面无论动态判成供应端还是接收端，容量聚合都计入（{@code Machine.dual}，用户规则：容量读取包括双向面）。
     */
    public static boolean isBidirectionalEnergyFace(Direction dir, @Nullable BlockEntity be, IEnergyStorage handler) {
        if (be != null && MekanismUtils.isMekanismInstalled()) {
            try {
                if (be instanceof mekanism.common.tile.prefab.TileEntityConfigurableMachine machine) {
                    var info = machine.configComponent.getConfig(mekanism.common.lib.transmitter.TransmissionType.ENERGY);
                    if (info != null) {
                        var rel = mekanism.api.RelativeSide.fromDirections(machine.getDirection(), dir.getOpposite());
                        return info.getDataType(rel) == mekanism.common.tile.component.config.DataType.INPUT_OUTPUT;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return handler.canReceive() && handler.canExtract();
    }

    /**
     * T-R1 两级判定（方向角色）：
     * ① 粗筛 canReceive/canExtract —— 纯源/纯负载直接定；
     * ② 双向设备用 SIMULATE 探连接面真实 accept/extract（canReceive 对 Mekanism 恒 true，
     *   但 SIMULATE 返回值按面配置可靠）；仍两可 → 默认输入面（预防 MEK 面配置 bug）。
     */
    public static Machine.EnergyRole classifyEnergy(IEnergyStorage handler) {
        try {
            boolean canRecv = handler.canReceive();
            boolean canGive = handler.canExtract();
            if (canGive && !canRecv) {
                return Machine.EnergyRole.SOURCE_ONLY;   // 纯源 → 路由输入面
            }
            if (canRecv && !canGive) {
                return Machine.EnergyRole.SINK_ONLY;     // 纯负载 → 路由输出面
            }
            // 双向（恒双向 handler，如 Mek 能量层/data_energistics）：供应优先——
            // 有电可抽 → 供应端（可被路由器取电）；抽不出 → 接收端（路由器送电）。平衡器语义。
            long give = handler.extractEnergy(Integer.MAX_VALUE, true);
            return give > 0 ? Machine.EnergyRole.SOURCE_ONLY : Machine.EnergyRole.SINK_ONLY;
        } catch (Throwable e) {
            return Machine.EnergyRole.SINK_ONLY;
        }
    }

    /**
     * P2-10（用户图1/2 卡死根因）：化学品方向角色判定——同 {@link #classifyEnergy} 语义。
     * 创造气体储罐等双向容器若混进"送电名单"（聚合 insert 名单），会把氧白灌回创造罐
     * → 拒收 → 挂账 → 熔断 → 全链停摆。SIMULATE 探接触面：能收不能吐=输出面（送），
     * 能吐不能收=输入面（抽），两可=AMBIGUOUS（默认当输入面抽电，不送）。
     * handler 由 GasUtils 解析（Mekanism 软依赖已在该层守卫）；传 Object 避免类加载绑定。
     */
    public static Machine.EnergyRole classifyChemical(Object handlerObj) {
        if (!(handlerObj instanceof mekanism.api.chemical.IChemicalHandler handler)) {
            return Machine.EnergyRole.AMBIGUOUS;
        }
        try {
            mekanism.api.chemical.ChemicalStack probe = handler.getChemicalInTank(0);
            if (probe == null || probe.isEmpty()) {
                // 空罐无从探类型——用任意注册化学探测（氧必然存在）
                probe = new mekanism.api.chemical.ChemicalStack(
                        MekanismAPI.CHEMICAL_REGISTRY.get(
                                ResourceLocation.parse("mekanism:oxygen")), 1);
            }
            if (probe.isEmpty()) {
                return Machine.EnergyRole.AMBIGUOUS;
            }
            mekanism.api.chemical.ChemicalStack in = probe.copy();
            in.setAmount(Long.MAX_VALUE / 4);
            long recv = in.getAmount() - handler.insertChemical(in, mekanism.api.Action.SIMULATE).getAmount();
            mekanism.api.chemical.ChemicalStack out = handler.extractChemical(Long.MAX_VALUE / 4, mekanism.api.Action.SIMULATE);
            long give = out == null ? 0 : out.getAmount();
            if (give > 0 && recv <= 0) {
                return Machine.EnergyRole.SOURCE_ONLY;   // 只出 → 抽电
            }
            if (recv > 0 && give <= 0) {
                return Machine.EnergyRole.SINK_ONLY;     // 只进 → 送货
            }
            return Machine.EnergyRole.AMBIGUOUS;          // 两可 → 默认当输入（抽）
        } catch (Throwable e) {
            return Machine.EnergyRole.AMBIGUOUS;
        }
    }

    public static void unloadDimension(ResourceKey<Level> dim) {
        GROUP_CACHES.remove(dim);
    }

    public static void invalidateGroupCaches(Level level, BlockPos start) {
        Map<Long, CachedGroup> dimension = GROUP_CACHES.get(level.dimension());
        if (dimension != null && !dimension.isEmpty()) {
            removeGroupAt(dimension, start.asLong());
            for (Direction dir : Direction.values()) {
                removeGroupAt(dimension, start.relative(dir).asLong());
            }
            if (dimension.isEmpty()) {
                GROUP_CACHES.remove(level.dimension(), dimension);
            }
        }
        CapabilityCache.purgeAround(level, start);
    }

    private static void removeGroupAt(Map<Long, CachedGroup> dimension, long key) {
        CachedGroup group = dimension.remove(key);
        if (group != null) {
            for (long member : group.memberKeys) {
                dimension.remove(member, group);
            }
        }
    }

    public static int capsOf(BlockEntity be, Direction facing) {
        if (be == null) return 0;
        int caps = 0;
        try {
            IItemHandler item = null;
            if (be.getLevel() != null) {
                item = be.getLevel().getCapability(
                        Capabilities.ItemHandler.BLOCK, be.getBlockPos(),
                        be.getLevel().getBlockState(be.getBlockPos()), be, facing);
            }
            if (item != null) caps |= CAP_ITEM;
        } catch (Throwable ignored) {
        }
        try {
            IFluidHandler fluid = null;
            if (be.getLevel() != null) {
                fluid = be.getLevel().getCapability(
                        Capabilities.FluidHandler.BLOCK, be.getBlockPos(),
                        be.getLevel().getBlockState(be.getBlockPos()), be, facing);
            }
            if (fluid != null) caps |= CAP_FLUID;
        } catch (Throwable ignored) {
        }
        try {
            if (MekanismUtils.isMekanismInstalled() && GasUtils.hasChemicalCapability(be, facing)) {
                caps |= CAP_CHEMICAL;
            }
        } catch (Throwable ignored) {
        }
        return caps;
    }

    @Nullable
    private static Level levelFor(Level ctx, ResourceKey<Level> dim) {
        if (ctx.dimension().equals(dim)) {
            return ctx;
        } else if (ctx instanceof ServerLevel) {
            return ((ServerLevel) ctx).getServer().getLevel(dim);
        } else {
            return null;
        }
    }

    /**
     * 组成员判定（步骤 3.0a，X8）：物理路由方块与隐藏 ghost 都是合法组成员。
     * 旧实现只认 {@code ghosts.has(pos)} —— 组发现恒 1 元素、机器发现恒空、
     * {@code hideRouter} 永远 hide_denied，ghost 死锁无法自愈。
     */
    private static boolean isRouter(Level level, RouterGhostStorage ghosts, BlockPos pos, BlockState state) {
        return state.getBlock() instanceof RouterBaseBlock || ghosts.has(pos);
    }

    /**
     * 面封锁判定（步骤 3.0a 伴生，对齐 1.20.1 参考实现）：物理路由读 blocked_* 方块属性，
     * ghost 读 hideRouter 快照位；两者任一为真即封锁该面（不连、不发现机器）。
     * 旧实现对 ghost==null 恒 false——物理路由的 blocked 面在组发现里等于没封。
     */
    private static boolean isBlockedAt(Level level, RouterGhostStorage ghosts, BlockPos pos, BlockState state,
            @Nullable RouterGhostStorage.GhostData ghost, Direction dir) {
        if (state.getBlock() instanceof RouterBaseBlock router) {
            return router.isBlocked(state, dir);
        }
        return ghost != null && ghost.isBlocked(dir);
    }

    private static boolean connectsTo(Level level, RouterGhostStorage ghosts, BlockPos pos, BlockState state, Direction dir) {
        RouterGhostStorage.GhostData ghost = ghosts.get(pos);
        if (isBlockedAt(level, ghosts, pos, state, ghost, dir)) return false;
        BlockPos neighbor = pos.relative(dir);
        if (!level.isLoaded(neighbor)) return false;
        BlockState nState = level.getBlockState(neighbor);
        RouterGhostStorage.GhostData nGhost = ghosts.get(neighbor);
        // 对齐 1.20.1：邻居必须是路由方块或 ghost，才构成组内边。
        // 旧实现 `nState.isAir() && nGhost == null` 弱判——物理路由入组后会把
        // 任意非空气方块（箱子/地形/机器）吸进组，BFS 泛滥到 MAX_GROUP_SIZE。
        if (!(nState.getBlock() instanceof RouterBaseBlock) && nGhost == null) return false;
        return !isBlockedAt(level, ghosts, neighbor, nState, nGhost, dir.getOpposite());
    }

    private static Map<DimPos, Integer> bfsDistances(Level level, Collection<DimPos> group, BlockPos origin) {
        Set<DimPos> groupSet = group instanceof Set ? (Set<DimPos>) group : new HashSet<>(group);
        Map<DimPos, Integer> dist = new HashMap<>();
        ArrayDeque<DimPos> queue = new ArrayDeque<>();
        Map<ResourceKey<Level>, RouterGhostStorage> ghostCache = new HashMap<>();
        DimPos originPos = new DimPos(level, origin);
        dist.put(originPos, 0);
        queue.add(originPos);

        while (!queue.isEmpty()) {
            DimPos dp = queue.poll();
            int d = dist.get(dp);
            Level world = levelFor(level, dp.dim);
            if (world == null) continue;

            RouterGhostStorage ghosts = null;
            if (world instanceof ServerLevel) {
                ghosts = ghostCache.computeIfAbsent(dp.dim, k -> RouterGhostStorage.get(world));
            }
            if (ghosts == null) continue;

            BlockState state = world.getBlockState(dp.pos);
            for (Direction direction : Direction.values()) {
                if (connectsTo(world, ghosts, dp.pos, state, direction)) {
                    DimPos neighbor = new DimPos(dp.dim, dp.pos.relative(direction));
                    if (groupSet.contains(neighbor) && !dist.containsKey(neighbor)) {
                        dist.put(neighbor, d + 1);
                        queue.add(neighbor);
                    }
                }
            }
        }
        return dist;
    }

    public static final class CachedGroup {
        final long stamp;
        final int wireless;
        public final List<DimPos> group;
        final long[] memberKeys;

        CachedGroup(long stamp, int wireless, List<DimPos> group, long[] memberKeys) {
            this.stamp = stamp;
            this.wireless = wireless;
            this.group = group;
            this.memberKeys = memberKeys;
        }
    }

    public static final class DimPos {
        public final ResourceKey<Level> dim;
        public final BlockPos pos;
        private final int hash;

        public DimPos(ResourceKey<Level> dim, BlockPos pos) {
            this.dim = dim;
            this.pos = pos.immutable();
            this.hash = 31 * dim.hashCode() + Long.hashCode(this.pos.asLong());
        }

        public DimPos(Level level, BlockPos pos) {
            this(level.dimension(), pos);
        }

        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof DimPos that)) return false;
            return this.dim.equals(that.dim) && this.pos.equals(that.pos);
        }

        public int hashCode() {
            return this.hash;
        }

        public String toString() {
            return this.dim.location() + "@" + this.pos;
        }
    }

    public static final class Machine {
        public final ResourceKey<Level> dim;
        public final BlockPos routerPos;
        public final Direction side;
        public final BlockPos pos;
        public final int distance;
        public final int caps;
        /** T-R1：该接收端的方向角色（电力路由分配依据）。 */
        public final EnergyRole energyRole;
        /** 双向面标记（Mek INPUT_OUTPUT 或恒双向 handler）：无论动态判成供应端还是接收端，容量聚合计入。 */
        public final boolean dual;

        Machine(ResourceKey<Level> dim, BlockPos routerPos, Direction side, BlockPos pos, int distance, int caps, EnergyRole energyRole) {
            this(dim, routerPos, side, pos, distance, caps, energyRole, false);
        }

        Machine(ResourceKey<Level> dim, BlockPos routerPos, Direction side, BlockPos pos, int distance, int caps, EnergyRole energyRole, boolean dual) {
            this.dim = dim;
            this.routerPos = routerPos;
            this.side = side;
            this.pos = pos;
            this.distance = distance;
            this.caps = caps;
            this.energyRole = energyRole;
            this.dual = dual;
        }

        public boolean hasItems() { return (this.caps & CAP_ITEM) != 0; }
        public boolean hasFluids() { return (this.caps & CAP_FLUID) != 0; }
        public boolean hasChemicals() { return (this.caps & CAP_CHEMICAL) != 0; }
        public boolean hasEnergy() { return (this.caps & CAP_ENERGY) != 0; }

        /** 电力设备角色：路由分配依据（T-R1 两级判定）。 */
        public enum EnergyRole {
            /** 纯源（能挤电，收不了）→ 路由输入面，取电。 */
            SOURCE_ONLY,
            /** 纯负载（收电，挤不出）→ 路由输出面，送电。 */
            SINK_ONLY,
            /** 双向（SIMULATE 连接面仍两可）→ 默认当输入面（抽电），预防 MEK 面配置 bug。 */
            AMBIGUOUS
        }
    }
}
