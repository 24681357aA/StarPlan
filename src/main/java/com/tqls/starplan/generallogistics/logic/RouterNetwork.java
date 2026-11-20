package com.tqls.starplan.generallogistics.logic;

import com.tqls.starplan.generallogistics.blocks.PipeBlock;
import com.tqls.starplan.generallogistics.blocks.RouterBaseBlock;
import com.tqls.starplan.generallogistics.blocks.WirelessConnectorBlock;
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
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

public final class RouterNetwork {
    public static final int MAX_GROUP_SIZE = 1024;
    public static final int CAP_ITEM = 1;
    public static final int CAP_FLUID = 2;
    public static final int CAP_CHEMICAL = 4;
    public static final int CAP_ENERGY = 8;
    /**
     * 组缓存兜底 TTL（tick）。
     *
     * <p>
     * P3-1（2026-11-15）：从 20 放宽到 200。原因——事件驱动失效已补齐
     * （{@code BlockEvents} 监听 Break / Place / NeighborNotify → {@code invalidateGroupCaches}），
     * 组拓扑变化会**立刻**失效，无需再靠 20t 的短 TTL 频繁兜底重建。
     * 200t（10 秒）仅作「漏网事件」的最后保险，避免无谓的全量 BFS + mergeWithCap。
     */
    private static final long GROUP_CACHE_TTL = 200L;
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
                    if (state.getBlock() instanceof WirelessConnectorBlock
                            && world instanceof ServerLevel serverLevel) {
                        String channel = RouterWirelessStorage.get(serverLevel).channelAt(dp);
                        if (channel != null && !channel.isEmpty()) {
                            for (DimPos np : RouterWirelessStorage.get(serverLevel).connectorsOn(channel)) {
                                if (seen.contains(np)) continue;
                                Level nw = levelFor(level, np.dim);
                                if (nw != null && nw.isLoaded(np.pos)
                                        && nw.getBlockState(np.pos).getBlock() instanceof WirelessConnectorBlock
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
            // P1-4：组内成员可能位于未加载区块（findGroupUncached 刻意保留其位置），
            // 无 isLoaded 守卫会在组缓存每 200t 重建时触发同步区块加载 → 跨维/远距离组 TPS 尖峰。
            if (!world.isLoaded(dp.pos)) continue;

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
            // P1-4：组内成员可能位于未加载区块（findGroupUncached 刻意保留其位置），
            // 无 isLoaded 守卫会在组缓存每 200t 重建时触发同步区块加载 → 跨维/远距离组 TPS 尖峰。
            if (!world.isLoaded(dp.pos)) continue;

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
                                            machines.add(new Machine(dp.dim, dp.pos, dir, mpos, dist.getOrDefault(dp, 0), CAP_ENERGY, role));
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
                        if (dt == mekanism.common.tile.component.config.DataType.NONE || !info.isSideEnabled(rel)) {
                            return null; // 该面不连
                        }
                        boolean canOut = dt.canOutput(); // OUTPUT/OUTPUT_1/OUTPUT_2/INPUT_OUTPUT
                        boolean canIn = dt == mekanism.common.tile.component.config.DataType.INPUT
                                || dt == mekanism.common.tile.component.config.DataType.INPUT_1
                                || dt == mekanism.common.tile.component.config.DataType.INPUT_2
                                || dt == mekanism.common.tile.component.config.DataType.INPUT_OUTPUT;
                        if (canIn && canOut) {
                            return Machine.EnergyRole.BIDIRECTIONAL;  // 双向面：双名单，送货/提取均排最后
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
                // 非配置型 Mek 方块（感应矩阵端口/multiblock 端口等）：Forge 层 canR/canE 恒双向
                // 看不到输入/输出模式——下探 strict 层 SIMULATE 读真实模式过滤
                // （ProxiedEnergyContainerHolder：output 端口拒插、input 端口拒抽），按真实行为分类。
                Direction face = dir.getOpposite();
                long probeJ = Long.MAX_VALUE / 4;
                long recv = GasUtils.insertStrictEnergy(be, face, probeJ, true);
                long give = GasUtils.extractStrictEnergy(be, face, probeJ, true);
                if (recv < 0 || give < 0) {
                    return classifyEnergy(handler);   // strict 不可用 → 回退 Forge 层判定
                }
                if (give > 0 && recv > 0) {
                    return Machine.EnergyRole.BIDIRECTIONAL;  // 真双向：双名单
                }
                if (recv > 0) {
                    return Machine.EnergyRole.SINK_ONLY;      // 只进（输入模式端口）→ 精确接收端
                }
                if (give > 0) {
                    return Machine.EnergyRole.SOURCE_ONLY;    // 只出（输出模式端口）→ 精确供应端
                }
                // 双零（满罐输入面/空罐输出面）→ 默认当接收端（送不进无害退回）
                return Machine.EnergyRole.SINK_ONLY;
            } catch (Throwable ignored) {
                // 读面配置失败 → 回退原判定
            }
        }
        return classifyEnergy(handler);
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
            // 双向（恒双向 handler，如 Mek 能量层/data_energistics）：双名单——
            // 供应侧被动收它的推电（照常接纳）；接收/提取名单里排最后（缓冲语义，真负载/真源优先）。
            return Machine.EnergyRole.BIDIRECTIONAL;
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
                // 空罐无从探类型——用任意注册化学探测（氧必然存在）。
                // ChemicalStack(Chemical,long) 已废弃 → 官方迁移：wrapAsHolder 包成 Holder<Chemical>（同 Mek CrT 集成写法）。
                probe = new mekanism.api.chemical.ChemicalStack(
                        MekanismAPI.CHEMICAL_REGISTRY.wrapAsHolder(
                                MekanismAPI.CHEMICAL_REGISTRY.get(
                                        ResourceLocation.parse("mekanism:oxygen"))), 1);
            }
            if (probe.isEmpty()) {
                return Machine.EnergyRole.AMBIGUOUS;
            }
            mekanism.api.chemical.ChemicalStack in = probe.copy();
            in.setAmount(Long.MAX_VALUE / 4);
            long recv = in.getAmount() - handler.insertChemical(in, mekanism.api.Action.SIMULATE).getAmount();
            mekanism.api.chemical.ChemicalStack out = handler.extractChemical(Long.MAX_VALUE / 4, mekanism.api.Action.SIMULATE);
            long give = out.getAmount();
            if (give > 0 && recv > 0) {
                return Machine.EnergyRole.BIDIRECTIONAL;  // 双向：双名单，送货/提取均排最后
            }
            if (give > 0) {
                return Machine.EnergyRole.SOURCE_ONLY;    // 只出 → 提取
            }
            if (recv > 0) {
                return Machine.EnergyRole.SINK_ONLY;      // 只进 → 送货
            }
            return Machine.EnergyRole.AMBIGUOUS;          // 双零（满罐输入面/空输出面）→ 默认当输入（抽）
        } catch (Throwable e) {
            return Machine.EnergyRole.AMBIGUOUS;
        }
    }

    /**
     * 提取遍历顺序：真源(SOURCE_ONLY)优先，双向容器(BIDIRECTIONAL)最后——
     * 先抽真正的供应源，缓冲罐只在别处无货时才被抽（用户规则：双向容器优先级最低）。
     * 能量用 {@code m.energyRole}；流体/化学品/物品由调用方传现场分类函数（各 classify）。
     */
    public static List<Machine> extractOrder(List<Machine> list) {
        return extractOrder(list, m -> m.energyRole);
    }

    public static List<Machine> extractOrder(List<Machine> list, Function<Machine, Machine.EnergyRole> classifier) {
        Map<Machine, Machine.EnergyRole> roles = new IdentityHashMap<>(list.size() * 2);
        for (Machine m : list) {
            roles.put(m, classifier.apply(m));
        }
        java.util.List<Machine> out = new ArrayList<>(list.size());
        for (Machine m : list) {
            if (roles.get(m) == Machine.EnergyRole.SOURCE_ONLY) out.add(m);
        }
        for (Machine m : list) {
            Machine.EnergyRole r = roles.get(m);
            if (r != Machine.EnergyRole.SOURCE_ONLY && r != Machine.EnergyRole.BIDIRECTIONAL) out.add(m);
        }
        for (Machine m : list) {
            if (roles.get(m) == Machine.EnergyRole.BIDIRECTIONAL) out.add(m);
        }
        return out;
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

        Machine(ResourceKey<Level> dim, BlockPos routerPos, Direction side, BlockPos pos, int distance, int caps, EnergyRole energyRole) {
            this.dim = dim;
            this.routerPos = routerPos;
            this.side = side;
            this.pos = pos;
            this.distance = distance;
            this.caps = caps;
            this.energyRole = energyRole;
        }

        public boolean hasItems() { return (this.caps & CAP_ITEM) != 0; }
        public boolean hasFluids() { return (this.caps & CAP_FLUID) != 0; }
        public boolean hasChemicals() { return (this.caps & CAP_CHEMICAL) != 0; }
        public boolean hasEnergy() { return (this.caps & CAP_ENERGY) != 0; }

        /** 能量/资源设备角色：路由分配依据（T-R1 三层判定）。 */
        public enum EnergyRole {
            /** 纯源（能挤电，收不了）→ 路由输入面，取电。 */
            SOURCE_ONLY,
            /** 纯负载（收电，挤不出）→ 路由输出面，送电。 */
            SINK_ONLY,
            /** 双向面/恒双向容器：同时进供应与接收两表单；接收排真负载之后（最后充电）、提取排真源之后（最后被抽）。 */
            BIDIRECTIONAL,
            /** 两可（SIMULATE 双零/异常）→ 默认当输入面（抽），预防 MEK 面配置误判。 */
            AMBIGUOUS
        }
    }
}
