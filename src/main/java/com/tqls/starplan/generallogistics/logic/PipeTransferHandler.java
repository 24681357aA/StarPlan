package com.tqls.starplan.generallogistics.logic;

import com.tqls.starplan.StarPlanConfig;
import com.tqls.starplan.generallogistics.blocks.PipeBlock;
import com.tqls.starplan.generallogistics.blockentity.PipeTileEntity;
import com.tqls.starplan.generallogistics.utils.ModLog;
import mekanism.api.Action;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 管道传输引擎（P0b-2，L2 根治点）。
 *
 * <p>BFS 网络发现（{@link #discover}），{@code NETWORK_CACHE} 分层缓存（同网所有成员共享一个
 * {@link CachedNetwork}，结构变更{@link #bumpStructure} 主动失效），忙勤闲懒指数退避
 * （{@code idleWait} 4→0），容量探测 + 多目标公平分配 + 先抽后发、失败回源（保证不凭空产/销）。
 *
 * <p><b>介质无关</b>：靠 {@link PipeTileEntity#mediaMask()} 分支（不 instanceof 具体管道类）。
 * P0b-2 实现物品 / 流体通道；化学（Mekanism）通道在S3 补入 {@link #Pass#transferSource}。/p>
 */
public final class PipeTransferHandler {
    public static final int TRANSFER_ROUND_ROBIN = 0;
    public static final int TRANSFER_NEAREST = 1;
    public static final int TRANSFER_FARTHEST = 2;

     /** 步骤 4.3（X18）→ 问题4（P-4/决策 B）：每 pass 源数上限（volatile 快照，热重载）。*/
    private static volatile int passSources = 8;
    /**
     * 每 pass 时间预算（纳秒）：4ms = 单 tick（20ms）的 8%。
     * <p>
     * 替代原{@code pipePassBudget}（数量预算）。为什么换？
     * A+C 改造 + 聚合 handler 修复后，单次搬运量已由「目标真实空位」决定，
     * 数量预算的「防探测失真」作用消失，只剩「防 TPS 尖峰」——时间才是正确度量。
     * <p>
     * 4ms 取值依据：56 台工厂实测单 pass 耗时约 2ms，留 2 倍余量；
     * 巨型网络触顶后自动顺延下一 pass（不丢数据，只降吞吐）。
     */
    private static final long PASS_TIME_BUDGET_NS = 4_000_000L;
    /** 缓存双向对抽开关（volatile 快照，与 passSources 同批 applyEngineConfig 刷新）。*/
    private static volatile boolean bidirectionalFlag = true;
    /**
     * 探针量上限（volatile 快照，热重载）——决定单 pass 最大搬运量。
     * <p>
     * 吞吐 = min(probeCap, 源供给, 目标空位) / pass 间隔。默认 1024（保守），
     * 4096=推荐（配合间隔 2t → 2048/t）；16384=激进（配合间隔 1t）。
     * 玩家可在 config/starplan-common.toml 的{@code pipeProbeCap} 调整。
     */
    public static volatile int probeCap = 1024;
    /** P1-9：供同包无线侧复用同一探针口径 {@code min(源量, probeCap)}，避免两侧口径分裂。*/
    static int probeCapValue() { return probeCap; }
    /**
     * pass 间隔（tick，volatile 快照，热重载）——吞吐与它成反比。
     * <p>
     * 默认 4（200ms，保守）；2=推荐（100ms）；1=激进（50ms）。
     * 玩家可在 config/starplan-common.toml 的{@code pipeActiveInterval} 调整。
     */
    private static volatile int activeInterval = 4;
    /**
     * P0-2 后续：管道诊断日志总闸（volatile 快照，热重载）。
     * 语义：{@code debug && pipeDiagLog} 同时为 true 时才输出 [GL diag] 诊断日志。
     * RouterTileEntity 的传输诊断日志也读这个字段（public，同包外引用）。
     */
    public static volatile boolean diagLogOn = false;

    private static final long CAP_BLOCKED = -1L;
    private static final Map<Level, Map<Long, CachedNetwork>> NETWORK_CACHE = new ConcurrentHashMap<>();

    // ---- t3 守恒修复：回源失败挂账（跨 pass 暂存）----
    //
     // 背景：transferItems/transferFluids/transferChemical 的抽取→插入→回源"链路中，
    // 回源 insertItem/fill/insertChemical 的返回余量被直接丢弃——源容器塞不下时物品/流体/
    // 化学品凭空消失（物品侧 :598-599/:683/:768 断言属实）。修复后余量先补投未竟目标，
    // 再回源（消费返回值），源也塞不下则按源容器位置挂账，下个 pass 优先重投，绝不静默丢弃。
    //
    // 挂账 key 用 ResourceKey<Level> 而非 Level 强引用（避免维度卸载同 Map 阻碍 GC）；
    // 源容器被拆除后账目自然滞留（pos 复用时会被新容器消费），量级为单个 ItemStack，可接受。
    private record PendingItemKey(ResourceKey<Level> dim, BlockPos pos, int slot, Item item) {
    }

    private record PendingFluidKey(ResourceKey<Level> dim, BlockPos pos, Fluid fluid) {
    }

    private record PendingChemicalKey(ResourceKey<Level> dim, BlockPos pos, Chemical chemical) {
    }

    private static final Map<ResourceKey<Level>, Map<PendingItemKey, ItemStack>> PENDING_ITEM_RETURNS = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<PendingFluidKey, FluidStack>> PENDING_FLUID_RETURNS = new ConcurrentHashMap<>();

    /** 该源容器当前物品挂账总量（熔断判定用）。*/
    private static long parkedItemTotal(ResourceKey<Level> dim, BlockPos srcPos) {
        Map<PendingItemKey, ItemStack> ledger = PENDING_ITEM_RETURNS.get(dim);
        if (ledger == null || ledger.isEmpty()) {
            return 0L;
        }
        long total = 0L;
        for (Map.Entry<PendingItemKey, ItemStack> e : ledger.entrySet()) {
            if (e.getKey().pos().equals(srcPos) && e.getValue() != null) {
                total += e.getValue().getCount();
            }
        }
        return total;
    }

    /** 该源容器当前流体挂账总量（熔断判定用）。*/
    private static long parkedFluidTotal(ResourceKey<Level> dim, BlockPos srcPos) {
        Map<PendingFluidKey, FluidStack> ledger = PENDING_FLUID_RETURNS.get(dim);
        if (ledger == null || ledger.isEmpty()) {
            return 0L;
        }
        long total = 0L;
        for (Map.Entry<PendingFluidKey, FluidStack> e : ledger.entrySet()) {
            if (e.getKey().pos().equals(srcPos) && e.getValue() != null) {
                total += e.getValue().getAmount();
            }
        }
        return total;
    }
    private static final Map<ResourceKey<Level>, Map<PendingChemicalKey, ChemicalStack>> PENDING_CHEMICAL_RETURNS = new ConcurrentHashMap<>();
    /** 运行日志 2026-11-04：单源容器挂账熔断阈值——超过则暂停抽取，等补投消化。*/
    private static final long PARKED_CIRCUIT_BREAKER = 1_000_000L;
    // F3b：熔断分级阈值——>1M 灌入减半 / >2M 灌 1/4 / >4M 全停（原一刀切行为降为最高档）。
    private static final long PARK_BREAKER_L2 = 2_000_000L;
    /** 分批提取批数上限：Mek Bin 单次提取被 IItemHandler 规范钳在一叠（64），
     *  循环凑满 totalAccepted 需要的批数 ≈ totalCap/64；上限 512 覆盖 32k 空位场景，
     *  防第三方 handler 恒返非空死循环。*/
    private static final int EXTRACT_BATCH_LIMIT = 128;
    private static final long PARK_BREAKER_L3 = 4_000_000L;

    /** 该源容器当前挂账总量（熔断判定用）。*/
    private static long parkedChemicalTotal(ResourceKey<Level> dim, BlockPos srcPos) {
        Map<PendingChemicalKey, ChemicalStack> ledger = PENDING_CHEMICAL_RETURNS.get(dim);
        if (ledger == null || ledger.isEmpty()) {
            return 0L;
        }
        long total = 0L;
        for (Map.Entry<PendingChemicalKey, ChemicalStack> e : ledger.entrySet()) {
            if (e.getKey().pos().equals(srcPos) && e.getValue() != null) {
                total += e.getValue().getAmount();
            }
        }
        return total;
    }

    // ---- 问题3（P-3 / 决策 A）：跨 chunk 断边重试登记簿 ----
    //
    // discover BFS 对未加载邻居跳过 →边不进缓存图，区块回来后图不失效 →断边永不自愈。
    // 修复：跳过时登记 rootPos →区块加载事件（ChunkEvent.Load）消费登记触台bumpStructure
    // →网络缓存失效重建 →断边自愈。跳过本身可观测（节流：debug，200t/维度）。
    private static final Map<ResourceKey<Level>, Map<Long, Set<Long>>> PENDING_RELOAD = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Long> LAST_SKIP_LOG = new ConcurrentHashMap<>();
    private static final long SKIP_LOG_INTERVAL_TICKS = 200L;

    /** BFS 碰到未加载邻居：登记受影响网络 rootPos 等区块回来重探 + 节流 debug 可观测。*/
    private static void noteUnloadedBoundary(Level level, BlockPos rootPos, BlockPos unloaded) {
        PENDING_RELOAD.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(ChunkPos.asLong(unloaded.getX() >> 4, unloaded.getZ() >> 4), k -> ConcurrentHashMap.newKeySet())
                .add(rootPos.asLong());
        long now = level.getGameTime();
        Long last = LAST_SKIP_LOG.get(level.dimension());
        if (last == null || now - last >= SKIP_LOG_INTERVAL_TICKS) {
            LAST_SKIP_LOG.put(level.dimension(), now);
            ModLog.LOGGER.debug("[GL] network at {} skipped unloaded boundary {} --edges dormant, retry armed on chunk load",
                    rootPos.toShortString(), unloaded.toShortString());
        }
    }

    /** 区块加载事件消费式取走该区块的全部挂起网络 root；空返回 null（事件侧 O(1) 早退）。*/
    @Nullable
    public static Set<Long> consumePendingForChunk(ResourceKey<Level> dim, long chunkKey) {
        Map<Long, Set<Long>> perDim = PENDING_RELOAD.get(dim);
        if (perDim == null || perDim.isEmpty()) {
            return null;
        }
        Set<Long> roots = perDim.remove(chunkKey);
        if (roots != null && roots.isEmpty()) {
            roots = null;
        }
        if (perDim.isEmpty()) {
            PENDING_RELOAD.remove(dim, perDim);
        }
        return roots;
    }

    /** 网络主动失效/重建时撤销该 rootPos 的全部挂起登记（防幽灵 bump 重建已被拆除的网络）。*/
    private static void clearPendingForRoot(LevelAccessor world, BlockPos rootPos) {
        if (!(world instanceof Level level)) {
            return;
        }
        Map<Long, Set<Long>> perDim = PENDING_RELOAD.get(level.dimension());
        if (perDim == null || perDim.isEmpty()) {
            return;
        }
        long root = rootPos.asLong();
        for (Set<Long> roots : perDim.values()) {
            roots.remove(root);
        }
    }

    /** 问题4（P-4 / 决策 B）：COMMON 配置快照应用（COMMON spec 在mod loading 期已加载完成）。*/
    public static void applyEngineConfig() {
        passSources = StarPlanConfig.PIPE_PASS_SOURCES.get();
        // 吞吐调参（2026-11-15，借鉴 Pipez 升级系统）：探针量与 pass 间隔可配。
        probeCap = StarPlanConfig.PIPE_PROBE_CAP.get();
        activeInterval = StarPlanConfig.PIPE_ACTIVE_INTERVAL.get();
        // 时间预算改造：pipePassBudget（数量预算）已删除，改为硬编码 PASS_TIME_BUDGET_NS。
        bidirectionalFlag = StarPlanConfig.PIPE_BIDIRECTIONAL.get();
        // P0-2 后续：诊断日志总闸 = debug 总开先&& 管道诊断独立开关（pipeDiagLog）。
        diagLogOn = StarPlanConfig.DEBUG_FORCE_SELF_BAR.get() && StarPlanConfig.PIPE_DIAG_LOG.get();
        // R1：解析缓存分级日志随 debug 开关热切换（关闭时清空状态表）。
        CapabilityCache.setVerbose(StarPlanConfig.DEBUG_FORCE_SELF_BAR.get());
    }

    /** 抽取面目标集合是否含其它抽取面（true=旧玩法双向对抽，false=strict 只出不进）。*/
    static boolean bidirectional() {
        return bidirectionalFlag;
    }

    private PipeTransferHandler() {
    }

    // ---- 公共接口（方块 / 实体调用）----

    /** 结构变更：失效该位置所在网络 + 清能力缓存。*/
    public static void bumpStructure(LevelAccessor world, BlockPos pos) {
        if (!(world instanceof Level level) || level.isClientSide) {
            return;
        }
        pruneConnGuard(level.dimension(), pos);
        // P-3：主动失效即清该 root 的挂起重试登记（防幽灵 bump 重建已拆网络）。
        clearPendingForRoot(world, pos);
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
        // t3 守恒修复：维度卸载时丢弃该维度挂账（记录 warn——这些余量已无容器可回）。
        // 挂账仅存在于"抽取后回源失败"的异常窗口，量级为单组物品/单罐介质。
        ResourceKey<Level> dim = level.dimension();
        // P1-2：维度卸载时按维度清理熔断表（原表键无维度，卸载后条目永久残留）。
        CONN_COOLDOWN.keySet().removeIf(k -> k.dim().equals(dim));
        Map<PendingItemKey, ItemStack> items = PENDING_ITEM_RETURNS.remove(dim);
        if (items != null && !items.isEmpty()) {
            ModLog.LOGGER.warn("[GL] {} item ledger entries dropped on dimension unload {}",
                    items.size(), dim.location());
        }
        Map<PendingFluidKey, FluidStack> fluids = PENDING_FLUID_RETURNS.remove(dim);
        if (fluids != null && !fluids.isEmpty()) {
            ModLog.LOGGER.warn("[GL] {} fluid ledger entries dropped on dimension unload {}",
                    fluids.size(), dim.location());
        }
        Map<PendingChemicalKey, ChemicalStack> chemicals = PENDING_CHEMICAL_RETURNS.remove(dim);
        if (chemicals != null && !chemicals.isEmpty()) {
            ModLog.LOGGER.warn("[GL] {} chemical ledger entries dropped on dimension unload {}",
                    chemicals.size(), dim.location());
        }
    }

    /** 每 tick 由 {@link PipeTileEntity#serverTick} 驱动。*/
    /** 审计 P1#8：配置变更后立即跑一轮——把该管所属网络的 nextRun 归零，
     * 下一 tick tickNetwork 即执行（此前延迟 4~40 tick 退避才生效）。*/
    public static void forceNetworkRun(@Nullable Level level, @Nullable BlockPos pos) {
        if (level == null || pos == null || level.isClientSide) {
            return;
        }
        CachedNetwork net = cachedNetwork(level, pos);
        if (net != null) {
            net.nextRun = 0L;
            net.idleWait = 4;
        }
    }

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

    /**
     * 步骤 4.2（X17）：单 conn 熔断黑名单（第三方容器抛异常时跳过该连接），
     * 不拖垮整个网络 pass；成功一次即解禁——容器恢复后自动回归）。
     * key = containerPos.asLong() ^ side 3D 数据值。
     */
    /**
     * 单 conn 熔断窗口（gameTime）：熔断后 60 tick 内不再重试该连接（含能力探测），
     * 避免每tick 对坏容器做try/catch 风暴；到期自动重探（无需显式解禁路径）。
     * （P3 清理：原 CONN_BLACKLIST 死集合已删——只 add 从不 contains 查询，行为全由 COOLDOWN 决定。）
     */
    // P1-2：熔断表键必须含维度——原键仅「坐标+面」，跨维度同坐标会互相误熔断 60t，
    // 且维度卸载无清理路径（无界增长）。改为 record 键并按维度在 unloadLevel 清理。
    private record ConnKey(ResourceKey<Level> dim, long pos, int face) {}
    private static final Map<ConnKey, Long> CONN_COOLDOWN = new ConcurrentHashMap<>();
    private static final long CONN_COOLDOWN_TICKS = 60L;

    private static boolean connTripped(Level level, Connection c) {
        ConnKey key = new ConnKey(level.dimension(), c.containerPos().asLong(), c.side().get3DDataValue());
        Long until = CONN_COOLDOWN.get(key);
        if (until != null) {
            if (level.getGameTime() < until) {
                return true;
            }
            CONN_COOLDOWN.remove(key);
        }
        return false;
    }

    private static void tripConn(Level level, Connection c) {
        CONN_COOLDOWN.put(new ConnKey(level.dimension(), c.containerPos().asLong(), c.side().get3DDataValue()),
                level.getGameTime() + CONN_COOLDOWN_TICKS);
        ModLog.LOGGER.debug("[GL] conn {} {} tripped -- isolated for {} ticks",
                c.containerPos(), c.side(), CONN_COOLDOWN_TICKS);
    }

    /** 结构变更（bumpStructure）时清理已消失位置的熔断记录，防长期运行累积。*/
    private static void pruneConnGuard(ResourceKey<Level> dim, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            ConnKey key = new ConnKey(dim, pos.relative(dir).asLong(), dir.get3DDataValue());
            CONN_COOLDOWN.remove(key);
        }
    }

    /** P0-3：目标容量缓存（itemCapMap 等）的TTL——每 40t 全量失效一次，校正机器自身消耗导致的漂移。*/
    private static final long ITEM_CAP_TTL_TICKS = 40;
    /** P0-4：非饱和/BLOCKED 缓存的短 TTL——机器消耗腾出空位后 200ms 内重探感知，消除断料窗口。*/
    private static final long ITEM_CAP_SHORT_TTL_TICKS = 4;

    private static boolean runNetworkPass(Level level, BlockPos rootPos, CachedNetwork net) {
        NetworkGraph graph = net.graph;
        // 空转休眠（2026-11-15）：pass 计数（退避按 pass 计，不按 tick）。
        net.passCounter++;
        Pass pass = new Pass(level, net);
        // 槽级续跑游标（槽位饥饿修复）：把上一 pass 的断点交给 Pass，本 pass 结束后写回。
        pass.slotCursor = net.nextSlot;
        // P-4 →时间预算改造：数量预算（pipePassBudget）已移除，改为硬编码时间预算。
        // 语义：每 pass 最多跑 PASS_TIME_BUDGET_NS（4ms），超时则剩余源顺延下一 pass。
        // 为什么用时间而非数量：A+C+聚合 handler 修复后，单次搬运量已由「目标真实空位」决定，
        // 数量预算失去防失真作用，只剩「防 TPS 尖峰」一个用途——时间维度才是正确度量。
        final long deadline = System.nanoTime() + PASS_TIME_BUDGET_NS;
        // P0-3：caps 缓存 TTL 失效（三资源统一）——跨 pass 保留 + EXECUTE 增量修正下，
        // 仅机器自身 tick 消耗导致的漂移需要周期性校正（40t 一次，均摊可忽略）。
        long capNow = level.getGameTime();
        if (capNow - net.itemCapStamp >= ITEM_CAP_TTL_TICKS) {
            net.itemCapMap.clear();
            net.itemCapStamp = capNow;
        }
        if (capNow - net.fluidCapStamp >= ITEM_CAP_TTL_TICKS) {
            net.fluidCapMap.clear();
            net.fluidCapStamp = capNow;
        }
        if (capNow - net.chemCapStamp >= ITEM_CAP_TTL_TICKS) {
            net.chemCapMap.clear();
            net.chemCapStamp = capNow;
        }
        // 每 pass 源数上限（保留）：保证多源轮转公平性，与时间预算正交。
        final int budgetSources = passSources;
        int startedAt = Math.floorMod(net.rrResume, Math.max(1, graph.sources.length));
        boolean moved = false;
        int ran = 0;
        // N-1 修复（2026-11-28）：续跑游标不能再用「起点 + 已处理数」。
        // 轻源优先把源循环拆成两轮（round0 只跑轻源、round1 只跑物品源），i 在两轮里都从 0 重扫，
        // 被 continue 跳过的源不计入 ran —— 于是 (startedAt + ran) 与「实际最后处理的源」脱钩。
        // 例：len=10 类型 L L I L L I I L I L、budget=8，round0 处理 {0,1,3,4,7,9}(ran=6)、
        // round1 处理 {2,5}(ran=8) → 写回 rrResume=8，但实际最后处理的是 pi=5，
        // 索引 6 从未被处理却也被永久跳过 → 源饥饿。
        // 正解：直接记录本 pass 实际处理的最后一个源 lastPi，写回 (lastPi+1)%len。
        int lastPi = -1;
        // 轻源优先（2026-11-21）：两遍循环——第一遍跑流体/化学源（单 tank 快探测，各 <0.5ms），
        // 第二遍跑物品源（聚合探测重，单源常吃满 4ms）。单循环时 item 源每 pass 占满预算 →
        // 源循环每 pass 只推进 1 源 → 轻源轮到周期被拖到 8-12 秒（256 PRC 实测 drained=62464
        // 每 8s 恒定重复）→ 供给缺口 6-10 倍。轻源先跑后每 pass 必轮到；item 源由时间预算自然钳制
        // （见下方 N-2：整 pass 4ms 硬上限，不按源重置），跑不完由 slotCursor 断点顺延。
        for (int round = 0; round < 2 && ran < budgetSources; round++) {
            for (int i = 0; i < graph.sources.length && ran < budgetSources; i++) {
                if (System.nanoTime() > deadline) {
                    round = 2; // 时间预算耗尽：剩余源顺延下一 pass（rrResume 游标继续）。
                    break;
                }
                int pi = (startedAt + i) % graph.sources.length;
                SourcePlan plan = graph.sources[pi];
                // 步骤 4.2（X17）：异常隔离——每个源独立 try/catch(Throwable 非 Error)，
                // 单源抛异常 trip 熔断后继续下一源；Error（OOM/StackOverflow）照常抛出。
                try {
                    BlockPos at = graph.nodes.get(plan.nodeIdx());
                    if (!level.isLoaded(at)) {
                        continue;
                    }
                    BlockEntity be = level.getBlockEntity(at);
                    if (be instanceof PipeTileEntity srcTe) {
                        int m = srcTe.mediaMask();
                        boolean itemOnly = (m & PipeTileEntity.MEDIA_ITEM) != 0
                                && (m & (PipeTileEntity.MEDIA_FLUID | PipeTileEntity.MEDIA_CHEMICAL)) == 0;
                        if (round == 0 && itemOnly) {
                            continue; // 第一轮只跑轻源（流体/化学/混合源）
                        }
                        if (round == 1 && !itemOnly) {
                            continue; // 第二轮只跑物品独占源
                        }
                        if (!connTripped(level, plan.conn())) {
                            // N-2 修复（2026-11-28）：此处原本每源重置 pass.deadline（itemOnly 钳 60%），
                            // 但外层闸门（:446 `System.nanoTime() > deadline`，局部 final）用的是
                            // 「整 pass 4ms 上限」——两个变量互不相通，导致首源吃满后后续源全被截断，
                            // 每源重置形同虚设。4ms 必须保持整 pass 硬上限（8 源 × 4ms = 32ms/tick 会卡死），
                            // 故删除重置；pass.deadline 由构造器（:885）与 transferSource 内的分段推进
                            // （:1059/:1064/:1069）设置，timedOut() 仍读它。
                            moved |= pass.transferSource(srcTe, plan);
                        }
                        ran++;
                        lastPi = pi;   // N-1：记录实际处理的最后一个源，供游标写回
                    }
                } catch (VirtualMachineError | LinkageError err) {
                    throw err;
                } catch (Throwable t) {
                    tripConn(level, plan.conn());
                    ModLog.LOGGER.warn("[GL] transfer pass isolated a failing connection at {} {}",
                            plan.conn().containerPos(), plan.conn().side(), t);
                }
            }
        }
        // 续跑游标：时间预算/源数预算截断时下一 pass 从断点继续（对齐 rr 轮转语义）。
        // N-1 修复（2026-11-28）：用「实际处理的最后一个源 + 1」而非「起点 + 已处理数」——
        // 后者在两轮循环下会跳空未处理的源（详见 lastPi 声明处注释）。
        int srcLen = Math.max(1, graph.sources.length);
        net.rrResume = lastPi >= 0 ? (lastPi + 1) % srcLen : startedAt;
        // 槽级续跑游标（槽位饥饿修复）：记录本 pass 停在哪个槽，下一 pass 从那里继续。
        net.nextSlot = pass.slotCursor;
        // 步骤 4.3（X18）：moved 改净变化判定——extract 失败回源时（insertItem 回灌），
        // "extracted 非空"不代表净移动；Pass 记录 netMoved（插入成功且非回灌）才推进空闲退避。
        moved |= pass.netMoved;
        // 时间预算改造：超时也视为「繁忙」（不进入空闲退避），避免把大网络误判为无负载。
        boolean timedOut = System.nanoTime() > deadline;
        // 吞吐调参（2026-11-15）：忙碌间隔改为可配置的 activeInterval（默认 4t，1t=激进）。
        // 空转退避仍保留（10t 上限），避免无负载网络空转浪费 CPU。
        net.idleWait = (moved || timedOut) ? activeInterval : Math.min(40, net.idleWait + 8);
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
                 // 步骤 4.1（X16）→ 问题3（P-3/决策 A）：未加载区块严禁探测——getBlockState/
                // getBlockEntity 会同步加载，大管网跨 chunk 边界每 tick 同步加载是 TPS 尖峰根因。
                // 未加载邻居不入图不建 conn；登记到重试簿，等区块加载事件触发自愈 bump。
                if (!level.isLoaded(next)) {
                    noteUnloadedBoundary(level, rootPos, next);
                    continue;
                }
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
            // 问题4（P-4/决策 B）：目标集合是否排除 extract==true 连接改为配置开先
            // pipeBidirectional——true=旧玩法双向对抽（A鈫擝 互倒，v1.0.3 行为）；
            // false=strict 单向（X24「只出不进」，防对抽倒腾）。容器位置去重两档通用。
            int[] base = new int[connCount];
            int baseCount = 0;
            for (int cj = 0; cj < connCount; cj++) {
                if (cj != ci) {
                    Connection d = conns.get(cj);
                    if ((bidirectional() || !d.extract) && !d.containerPos.equals(c.containerPos)) {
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

    /**
     * P0-3：容量缓存 key（从 Pass 内部提升到外层）——CachedNetwork 与 Pass 都要引用。
     * ItemKey 手写 equals/hashCode（组件 patch 用 Objects.equals 比较，保证同物品同组件命中）。
     */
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

    private static final class CachedNetwork {
        final NetworkGraph graph;
        final long[] memberKeys;
        long nextRun;
        int idleWait = 4;
        /** 步骤 4.3：pass 预算续跑游标（下一 pass 起始源下标）。*/
        int rrResume;
        /**
          * 槽级续跑游标：下一 pass 从「源容器的第几个槽」开始遍历。
         * <p>
          * 背景（2026-11-13 槽位饥饿修复）：抽取侧 src 可能是聚合 handler（路由器），
          * {@code getSlots()}=下游机器数，257 台时=257 槽），而时间预算的 break 在槽循环内。
          * 若每次 pass 都从 slot 0 开始，4ms 只够处理前几个槽，
         * <b>后面的槽永远轮不分→那些机器的产物永久堆秒/b>。
         * <p>
         * 此游标记录断点，让下一 pass 从断点继续，环形覆盖所有槽。
          * 与源级 {@link #rrResume} 同构。
         */
        int nextSlot;
        /**
          * P0-3：目标容量探测缓存（跨 pass 保留）——按物品 key 缓存各目标 handler 的可收量。
         * <p>
          * 背景（2026-11-14 分段计时归因）：供应 pass 的 probe 段 ≈7.3ms = 256 台×27 槽的
          * 6912 次跨 mod SIMULATE 调用。此前 caps 缓存在 Pass 实例上（每 pass 新建 →每 pass
          * 全量重探）。迁移到网络级后跨 pass 复用，probe 段仅 TTL 到期时发生一次。
         * <p>
          * 失效策略：①EXECUTE 实际插入后按 inserted 增量扣减（占用容量同步反映）；
          * ②TTL 40t 全量失效一次（机器自身 tick 消耗 GL 无法感知，漂移只会偏小 →少抽，不超发）；
         * 鈶@code ICapabilityInvalidationListener}（CapabilityCache 层）覆盖方块能力变化。
         */
        final Map<ItemKey, long[]> itemCapMap = new HashMap<>();
         /** P0-4：caps[ci] 的探测写入时间（与 itemCapMap 平行同 key）——非饱和小值的短 TTL 失效判定用。*/
        final Map<ItemKey, long[]> itemCapProbeTick = new HashMap<>();
         // P1-1：哨兵必须是 0 而非 Long.MIN_VALUE——判定式为 capNow - stamp >= TTL，
        // Long.MIN_VALUE 会让 capNow - stamp 溢出成负数→40t 周期校正永不触发。
         // gameTime 从 0 单调递增，取 0 则首个 pass 必然触发清空，且无溢出风险。
        long itemCapStamp = 0L;
        final Map<FluidKey, long[]> fluidCapMap = new HashMap<>();
        long fluidCapStamp = 0L;
        final Map<ChemicalKey, long[]> chemCapMap = new HashMap<>();
        long chemCapStamp = 0L;
        // F5：熔断降级状态标记（仅用于「进入/解除」各打一行日志，避免每 pass 刷屏）。
        boolean fluidBreakerActive = false;
        boolean chemBreakerActive = false;

        // ═══════════════════════════════════════════════════════════════
        // 空转休眠（2026-11-15）：按【pass】计数的线性退避。
        //
        // 为什么用 pass 而非 tick：pass 间隔 4~40t 不均（idleWait 递增），
        // 同样「40t」在不同状态下实际休眠的 pass 数差 5 倍 →tick 计时不可控。
        // pass 是该层自己的执行节拍，用它计时才精确。
        //
        // 规则：连续 3 次失败 →进档 1（休眠 1 pass）；休眠后仍失败 →档 +1，
        //      封顶 10 档（10 pass）；任意一次成功 →完全重置。
        //
        // 为什么不加时间上限：需同时达成「pass 间隔 40t」和「退避10 档」，
        // 两者同时成立意味着整个网络长时间无运输需求——此时延迟无害。
        // ═══════════════════════════════════════════════════════════════
        /** 连续失败次数（按 conn ci）。*/
        final int[] idleFailCount;
        /** 当前退避档（0=正常，最大 IDLE_MAX_BACKOFF）。*/
        final int[] idleLevel;
        /** 休眠到第几个 pass。*/
        final long[] idleRetryPass;
        /** 全局 pass 计数（每 pass 起点 ++）。*/
        long passCounter;

        CachedNetwork(NetworkGraph graph) {
            this.graph = graph;
            this.memberKeys = graph.memberKeys;
            int n = graph.conns.size();
            this.idleFailCount = new int[n];
            this.idleLevel = new int[n];
            this.idleRetryPass = new long[n];
        }
    }

     /** 首次进入休眠的连续失败阈值。*/
    private static final int IDLE_THRESHOLD = 3;
     /** 最大退避档（最多休眠的 pass 数）。*/
    private static final int IDLE_MAX_BACKOFF = 10;

    /** 该连接当前是否处于休眠中（应跳过）。*/
    private static boolean isIdleSleeping(CachedNetwork net, int ci) {
        return ci >= 0 && ci < net.idleLevel.length && net.passCounter < net.idleRetryPass[ci];
    }

     /** 更新某连接的空转休眠状态。*/
    private static void updateIdle(CachedNetwork net, int ci, boolean success) {
        if (ci < 0 || ci >= net.idleLevel.length) {
            return;
        }
        if (success) {
            net.idleFailCount[ci] = 0;                 // 成功 →完全重置
            net.idleLevel[ci] = 0;
            net.idleRetryPass[ci] = 0L;
            return;
        }
        net.idleFailCount[ci]++;
        boolean trigger = (net.idleLevel[ci] == 0)
                 ? (net.idleFailCount[ci] >= IDLE_THRESHOLD)   // 首次：连续 3 次
                 : true;                                       // 已在退避：失败即升档
        if (trigger) {
            net.idleLevel[ci] = Math.min(net.idleLevel[ci] + 1, IDLE_MAX_BACKOFF);
            net.idleRetryPass[ci] = net.passCounter + net.idleLevel[ci];
            net.idleFailCount[ci] = 0;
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
        /** 步骤 4.3（X18）：净移动标志——仅"插入成功"才置位（extract 失败回源不算）。*/
        boolean netMoved;
        /**
         * 时间预算改造：本 pass 的截止时刻（{@link System#nanoTime()} 基准）。
         * <p>
         * 替代原{@code itemBudget}（数量预算）。各 transferXxx 的槽/tank 循环开头检查，
         * {@code System.nanoTime() > deadline} 即跳出，剩余部分顺延下一 pass。
         * 不再需要「流体 mB/1000、化学按消耗量折算」这类单位换算。
         */
        // 三资源分预算（2026-11-21）：transferSource 按实际启用的资源数均分总预算，
        // 每段开始前推进本字段为该段截止时刻——不再是单一 final 值。
        long deadline;
        /** 本 pass 起始时刻（用于统计耗时 elapsed）。*/
        final long startedAt;
        // t3 守恒修复：pass 级对账计数（extracted = inserted + returned + parked + 账目净变化），
         // transferXxx 结束时打一条 debug，供实测定位"物品去哪了"。
        long statItemExtracted;
        long statItemInserted;
        long statItemReturned;
        long statItemParked;
         // 分段计时（P0 归因）：probe=SIMULATE 探测 / extract=EXECUTE 抽源 / insert=EXECUTE 塞目标。
         // pass 汇总日志按 debug 级输出三段占比，定位「抽源 vs 塞目标」哪段占大头。
        long probeNanos;
        long extractNanos;
        long insertNanos;
         // P0-3 补全：srcScan=源槽循环的 getStackInSlot+filter 扫描（过载 ME 接口第三方成本），
        // parked=挂账补投耗时。补全后 pass 全部耗时都有归属。
        long srcScanNanos;
        long parkedNanos;
        long statFluidDrained;
        long statFluidInserted;
        long statFluidReturned;
        long statFluidParked;
        long statChemExtracted;
        long statChemInserted;
        long statChemReturned;
        long statChemParked;
        private Object[] itemHandlers;
        private Object[] fluidHandlers;
        private Object[] chemHandlers;
        private final CachedNetwork net;
        private final Map<ItemKey, long[]> itemCapMap;
        private final Map<ItemKey, long[]> itemCapProbeTick;
        private final Map<FluidKey, long[]> fluidCapMap;
        private final Map<ChemicalKey, long[]> chemCapMap;
        private static final Object NO_HANDLER = new Object();

        Pass(Level level, CachedNetwork net) {
            this.level = level;
            this.net = net;
            this.graph = net.graph;
             // P0-3：caps 缓存迁移到网络级（net 持有，跨 pass 复用）——
            // Pass 保留引用别名，写入与 TTL 失效都直接作用于 net 的map。
            this.itemCapMap = net.itemCapMap;
            this.itemCapProbeTick = net.itemCapProbeTick;
            this.fluidCapMap = net.fluidCapMap;
            this.chemCapMap = net.chemCapMap;
            int n = graph.conns.size();
            this.accept = new long[n];
            this.active = new int[n];
             // 时间预算改造：pass 级 deadline（各 transferXxx 的循环开头检查）。
            this.startedAt = System.nanoTime();
            this.deadline = this.startedAt + PASS_TIME_BUDGET_NS;
        }

        /**
         * 目标 handler 槽数缓存（按 connection index）。
         * <p>
          * 性能动机（2026-11-13 实测）：单源耗时 4~6ms，其中大头是
         * {@code insertInto} 每次调用都执行 {@code handler.getSlots()}——
          * Mek 的{@code IMekanismInventory.getSlots()} <b>每次调用都 new ArrayList + addAll</b>。
          * 单源 27 槽 × 69 目标 × 2 次（探测+执行）= 3726 次重建。
         * <p>
          * 缓存后每 pass 每目标只取一次（69 次），降级 98%。
         * <p>
         * 安全性：pass 生命周期仅数毫秒，Mek 机器槽数在此期间不变
         *（多方块成形/碎裂不会在毫秒内反复）；与 {@code caps[ci]=0} 失效机制
         * 已保证「插入后重探」，槽数变化最坏情况是本次插入少塞，下一 pass 自然修正。
         */
        private int[] handlerSlots;
        private boolean[] handlerSlotsKnown;

         /** 取目标 handler 的槽数（pass 内缓存，首次调用时读取）。*/
        int cachedSlots(int ci, IItemHandler h) {
            if (handlerSlots == null) {
                int n = graph.conns.size();
                handlerSlots = new int[n];
                handlerSlotsKnown = new boolean[n];
            }
            if (!handlerSlotsKnown[ci]) {
                handlerSlots[ci] = h.getSlots();
                handlerSlotsKnown[ci] = true;
            }
            return handlerSlots[ci];
        }

         /** 槽数缓存失效（目标 handler 换了实例时调用，如能力失效后重解析）。*/
        void invalidateSlots(int ci) {
            if (handlerSlotsKnown != null) {
                handlerSlotsKnown[ci] = false;
            }
        }

        /**
          * 槽级续跑游标：下一 pass 应从「源容器的第几个槽」开始遍历。
         * <p>
          * 槽位饥饿修复（2026-11-13）：抽取侧 src 可能是聚合 handler（路由器），
          * {@code getSlots()}=下游机器数），时间预算的 break 在槽循环内。
          * 若每次 pass 都从 slot 0 开始，4ms 只够处理前几个槽，后面的槽永远轮不到
          * →那些机器的产物永久堆积。此游标让下一 pass 从断点继续，环形覆盖全部槽。
         */
        int slotCursor;

        /** 本 pass 已耗时（毫秒，保留 1 位小数），供日志观察是否触顶。*/
        double elapsedMs() {
            return (System.nanoTime() - startedAt) / 1_000_000.0;
        }

        /** 时间预算是否已耗尽（各 transferXxx 的槽/tank 循环开头调用）。*/
        boolean timedOut() {
            return System.nanoTime() > deadline;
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

        /** 目标容器访问面（Mek 大数接口 getInventorySlots(side) 用）。2026-11-23。 */
        Direction itemSide(int ci) {
            return graph.conns.get(ci).side().getOpposite();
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

        /** P0-4：caps 的探测写入时间戳（与 itemCaps 同key 同尺寸，探测写入时同步更新）。*/
        long[] itemCapTicks(ItemKey key) {
            return itemCapProbeTick.computeIfAbsent(key, k -> new long[graph.conns.size()]);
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
            // 时间预算改造：预算耗尽则本源顺延（返回 false，不加入 idleWait 判定）。
            if (timedOut()) {
                return false;
            }
            int mask = srcTe.mediaMask();
            int mode = srcTe.getTransferMode();
            int[] dests = plan.destsFor(mode);
            // 三资源分预算（2026-11-21）：先解析三资源源 handler（CapabilityCache O(1) 查找），
            // 按实际可用数均分 pass 总预算，各段独立截止——重资源（物品的聚合探测）超时
            // 不再连坐流体/化学。256 台 PRC 实测：item 独占 4ms 后 fluid/chem 有产出 pass
            // 从 121/分钟骤降到 5/分钟（timedOut 空跑饿死）。段截止取绝对时刻：
            // 前段提前完成省下的时间自动归后段；前段吃满则后段仍有保底窗口。
            IItemHandler itemSrc = null;
            IFluidHandler fluidSrc = null;
            IChemicalHandler chemSrc = null;
            int activeMedias = 0;
            if ((mask & PipeTileEntity.MEDIA_ITEM) != 0) {
                itemSrc = CapabilityCache.item(level, plan.conn().containerPos(), plan.conn().side().getOpposite());
                if (itemSrc != null) {
                    activeMedias++;
                }
            }
            if ((mask & PipeTileEntity.MEDIA_FLUID) != 0) {
                fluidSrc = CapabilityCache.fluid(level, plan.conn().containerPos(), plan.conn().side().getOpposite());
                if (fluidSrc != null) {
                    activeMedias++;
                }
            }
            if ((mask & PipeTileEntity.MEDIA_CHEMICAL) != 0) {
                Object srcObj = CapabilityCache.chemical(level, plan.conn().containerPos(), plan.conn().side().getOpposite());
                if (srcObj instanceof IChemicalHandler h) {
                    chemSrc = h;
                    activeMedias++;
                }
            }
            if (activeMedias <= 0) {
                return false;
            }
            long seg = PASS_TIME_BUDGET_NS / activeMedias;
            boolean moved = false;
            int segIdx = 0;
            if (itemSrc != null) {
                segIdx++;
                this.deadline = this.startedAt + seg * segIdx;
                moved |= transferItems(itemSrc, plan.conn().containerPos(), srcTe.filterFor(PipeTileEntity.MEDIA_ITEM), mode, dests, plan.conn().side().getOpposite(), srcTe);
            }
            if (fluidSrc != null) {
                segIdx++;
                this.deadline = this.startedAt + seg * segIdx;
                moved |= transferFluids(fluidSrc, plan.conn().containerPos(), srcTe.filterFor(PipeTileEntity.MEDIA_FLUID), mode, dests, srcTe);
            }
            if (chemSrc != null) {
                segIdx++;
                this.deadline = this.startedAt + seg * segIdx;
                moved |= transferChemical(chemSrc, plan.conn().containerPos(), srcTe.filterFor(PipeTileEntity.MEDIA_CHEMICAL), mode, dests, srcTe);
            }
            return moved;
        }

        boolean transferItems(IItemHandler src, BlockPos srcContainerPos, PipeFilter filter, int mode, int[] dests, Direction srcSide, PipeTileEntity srcTe) {
            // 运行日志熔断：挂账超阈值的源暂停抽取，等补投消化（同化学）。
            if (parkedItemTotal(level.dimension(), srcContainerPos) > PARKED_CIRCUIT_BREAKER) {
                parkedItemRetry(level, level.dimension(), srcContainerPos, -1);
                return false;
            }
            // 按需拉取时序：pass 开头先补投历史挂账——使 SIMULATE 探测反映清账后的真实容量。
            // caps 探测缓存已迁移到网络级（net.itemCapMap，跨 pass 复用），
            // TTL 失效统一在 runNetworkPass 处理——本处不再每源清空，消除「每 pass 全量重探 256 台」。
            // P0-3 补全：补投耗时计入 parked 段（无归属缺口候选之一）。
            long parkedT0 = System.nanoTime();
            parkedItemRetry(level, level.dimension(), srcContainerPos, -1);
            parkedNanos += System.nanoTime() - parkedT0;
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
            ResourceKey<Level> dim = level.dimension();
            // 性能：源容器槽数取一次（Mek 的 getSlots() 每次调用都 new ArrayList）。
            // 源侧只读不写（抽取在槽循环内按需执行），槽数在 pass 内稳定。
            int srcSlots = src.getSlots();
            // 槽位饥饿修复：环形遍原+ 断点续跑。
            // 若 srcSlots 变化（如路由器下游机器增减），对游标取模保证合法。
            int startSlot = srcSlots > 0 ? Math.floorMod(slotCursor, srcSlots) : 0;
            for (int i = 0; i < srcSlots; i++) {
                int slot = (startSlot + i) % srcSlots;
                if (timedOut()) {
                    // 时间预算耗尽：记录断点，下一 pass 从这里继续（而不是回分slot 0）。
                    slotCursor = slot;
                    break;
                }
                // P0-3 补全：源槽扫描计时——getStackInSlot 走第三方 handler（过载 ME 接口的
                // PatternSlotHolder 每次 new ArrayList）。scanT0 必须在getStackInSlot 之前。
                long scanT0 = System.nanoTime();
                ItemStack stack = src.getStackInSlot(slot);
                boolean matched = !stack.isEmpty() && filter.matchesItem(stack);
                srcScanNanos += System.nanoTime() - scanT0;
                if (matched) {
                    int offset = mode == TRANSFER_ROUND_ROBIN ? rrOffset(n, srcTe) : 0;
                    ItemKey itemKey = new ItemKey(stack.getItem(), stack.getComponentsPatch());
                    long[] caps = itemCaps(itemKey);
                    long[] capTicks = itemCapTicks(itemKey);
                    long tickNow = level.getGameTime();
                    // 2026-11-21：源侧去「源槽存量」钳制——Mek Bin 类容器对外是「单叠视图」
                    // （getStackInSlot 返回 min(柜内总量, 64)），创造柜 21.4 亿存量读数只有 62-63，
                    // 按 stack.getCount() 钳探针/请求量会把供给永久锁在一叠（实测 98.9% 的 pass
                    // 只抽 36.8-62 个；探针=满额的 1.1% pass 单 pass 抽 12288 满额）。
                    // 探针恒用配置上限 probeCap；普通源不受伤——extractItem(amount) 由源自行钳制，
                    // 实际返回多少就分发多少（executeItemTransfer 按实际量走）。
                    long probeNow = probeCap;
                    long totalAccepted = probeAndAccept(stack, caps, capTicks, tickNow, probeNow, n, offset);
                    if (totalAccepted > 0L) {
                        moved |= executeItemTransfer(src, srcContainerPos, slot, dim, stack, caps, totalAccepted, n, offset, srcSide);
                    }
                }
            }
            // 槽位饥饿修复：若本 pass 完整跑完（未超时 break），游标推进一格——
            // 下一 pass 从下一个槽开始，避免每次都从同一位置起扫（轮转公平性）。
            if (!timedOut() && srcSlots > 0) {
                slotCursor = (startSlot + 1) % srcSlots;
            }
            if (statItemExtracted > 0 && ModLog.LOGGER.isDebugEnabled()) {
                ModLog.LOGGER.debug("[GL] item pass @{}: extracted={} inserted={} returned={} parked={} elapsed={}ms"
                                + " [probe={} extract={} insert={} srcScan={} park={} ms]",
                        srcContainerPos.toShortString(), statItemExtracted, statItemInserted,
                        statItemReturned, statItemParked, String.format("%.2f", elapsedMs()),
                        String.format("%.2f", probeNanos / 1e6), String.format("%.2f", extractNanos / 1e6),
                        String.format("%.2f", insertNanos / 1e6), String.format("%.2f", srcScanNanos / 1e6),
                        String.format("%.2f", parkedNanos / 1e6));
            }
            return moved;
        }

         /** 探测各目标真实可收量并按均分+carry 填充 accept（自 transferItems 拆出，逻辑原样）。返回 totalAccepted。*/
        private long probeAndAccept(ItemStack stack, long[] caps, long[] capTicks, long tickNow, long probeNow, int n, int offset) {
                        long remaining = probeNow;
                        long totalAccepted = 0L;
                        clearAccept(n);

                        for (int k = 0; k < n && remaining > 0; k++) {
                            int ci = active[(k + offset) % n];
                            long cap = caps[ci];
                             // 空转休眠（2026-11-15）：该目标连续多次搬不进东西 →暂时跳过（省探测调用）。
                            if (isIdleSleeping(net, ci)) {
                                continue;
                            }
                             // P0-4：非饱和短 TTL——caps 只感知塞入占用（EXECUTE 递减），不感知机器
                             // 加工消耗腾出的空位，缓存值单调递减。缓存值 < 本次探针量（非饱和或已
                             // 递减）或 BLOCKED 时，4t（200ms）即失效重探，空位恢复后快速感知；
                             // 饱和值（caps==探针，空位充足）仍走 itemCapMap 的 40t 长缓存。
                            if (cap != 0L && (cap < 0L || cap < probeNow)
                                    && tickNow - capTicks[ci] >= ITEM_CAP_SHORT_TTL_TICKS) {
                                caps[ci] = 0L;
                                cap = 0L;
                            }
                            if (cap == 0L) {
                                IItemHandler handler = itemHandler(ci);
                                if (handler == null) {
                                    continue;
                                }
                                 // P2（2026-11-15 架构修正）：移除双值自适应——路由器 SIMULATE
                                 // 已改为 O(1) 容量缓存，探针量大小不再影响成本，无需猜测。
                                long probeT0 = System.nanoTime();
                                cap = probeItem(level, graph.conns.get(ci).containerPos(), handler, itemSide(ci), stack, cachedSlots(ci, handler), probeNow);
                                probeNanos += System.nanoTime() - probeT0;
                                caps[ci] = cap > 0L ? cap : CAP_BLOCKED;
                                capTicks[ci] = tickNow;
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

                        // [临时诊断] 打印探测 cap 与分配结果（时间预算改造后不再本budget 截断）。
                        // 总闸：debug && pipeDiagLog 同时开启才输出（diagLogOn，applyEngineConfig 刷新）。
                        if (diagLogOn && ModLog.LOGGER.isDebugEnabled()) {
                            StringBuilder sb = new StringBuilder();
                            for (int k = 0; k < n; k++) {
                                if (k > 0) sb.append(',');
                                sb.append(caps[active[(k + offset) % n]]);
                            }
                            ModLog.LOGGER.debug("[GL diag] probe caps=[{}] accepted={} elapsed={}ms srcCount={}",
                                    sb, totalAccepted, String.format("%.2f", elapsedMs()), stack.getCount());
                        }
            return totalAccepted;
        }

        /** 抽取并按 accept 分发；不足回源、再挂账（自 transferItems 拆出，逻辑原样）。返回本槽是否净移动。*/
        private boolean executeItemTransfer(IItemHandler src, BlockPos srcContainerPos, int slot, ResourceKey<Level> dim, ItemStack stack, long[] caps, long totalAccepted, int n, int offset, Direction srcSide) {
                        // 2026-11-21：分批提取——Mek Bin 类容器在 IItemHandler 层面单次提取被钳在一叠
                        // （BasicInventorySlot.extractItem:184 currentAmount=min(存量, maxStackSize)，
                        // IItemHandler 规范要求返回 stack ≤ maxStackSize），创造柜 21.4 亿存量每次
                        // extractItem 只吐 64。改为循环提取凑满 totalAccepted：普通源第二轮即空自然退出
                        // （extractItem 返回空），Bin 类源循环凑满；批数上限防第三方 handler 失控。
                        // 与能量跨体系换算的分批注入同构（循环终止三重：拒收/给不满/批数上限）。
                        long extractT0 = System.nanoTime();
                        ItemStack extracted = ItemStack.EMPTY;
                        long mekExtracted = -1L;
                        if (com.tqls.starplan.generallogistics.utils.MekanismUtils.isMekanismInstalled()) {
                            // 2026-11-23：Mek 源走 IInventorySlot 大数抽取（shrinkStack 不钳 64），一次可抽大数，
                            // 免去分批循环；返回 <0 表示非 Mek，回退下方通用分批。
                            mekExtracted = com.tqls.starplan.generallogistics.compat.mek.GLMekSlotAdapter
                                    .extract(level, srcContainerPos, srcSide, stack, totalAccepted, false);
                        }
                        if (mekExtracted >= 0L) {
                            if (mekExtracted > 0L) {
                                extracted = stack.copyWithCount((int) Math.min(mekExtracted, Integer.MAX_VALUE));
                            }
                        } else {
                            // 2026-11-25：优先「读-改-写」大数抽取——对槽容量 > 单叠(getMaxStackSize) 的容器
                            // （如 Sophisticated Storage 精妙/限定木桶，getSlotLimit 可 >64）用 IItemHandler 的
                            // getStackInSlot/setStackInSlot 直接读写全量，绕过 extractItem 的 maxStackSize 钳制。
                            // 普通箱子 getSlotLimit==maxStackSize(64)，仍走下方分批；Mek 走上方 IInventorySlot 分支。
                            ItemStack cur = src.getStackInSlot(slot);
                            int slotLimit = cur.isEmpty() ? 0 : src.getSlotLimit(slot);
                            if (!cur.isEmpty() && slotLimit > cur.getMaxStackSize()
                                    && ItemStack.isSameItemSameComponents(cur, stack)
                                    && src instanceof net.neoforged.neoforge.items.IItemHandlerModifiable modifiable) {
                                long take = Math.min(totalAccepted, (long) cur.getCount());
                                if (take > 0L) {
                                    modifiable.setStackInSlot(slot, cur.copyWithCount(cur.getCount() - (int) take));
                                    extracted = cur.copyWithCount((int) take);
                                }
                            } else {
                                long wantTotal = totalAccepted;
                                int batches = 0;
                                while (wantTotal > 0L && batches++ < EXTRACT_BATCH_LIMIT) {
                                    ItemStack got = src.extractItem(slot, (int) Math.min(wantTotal, Integer.MAX_VALUE), false);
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
                        extractNanos += System.nanoTime() - extractT0;
                        if (!extracted.isEmpty()) {
                            statItemExtracted += extracted.getCount();
                            // 历史挂账补投已前移至 pass 开头（探测前清容量），此处不再补投——
                            // 消除「探测后挤占 →EXECUTE 差量 →残余挂账」的时序循环。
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
                                        long insertT0 = System.nanoTime();
                                        ItemStack rest = insertInto(level, graph.conns.get(ci).containerPos(), handler, itemSide(ci), part, false, cachedSlots(ci, handler));
                                        insertNanos += System.nanoTime() - insertT0;
                                        int inserted = part.getCount() - rest.getCount();
                                        if (inserted > 0) {
                                            moving.shrink(inserted);
                                            statItemInserted += inserted;
                                             netMoved = true; // 步骤 4.3：仅净插入计移动
                                            // P0-3：EXECUTE 增量修正（替以T-F2 全失效）——实际插入占用容量，
                                             // caps 同步扣减保持跨 pass 精确；机器自身消耗的漂移由 TTL 校正
                                            //（方向安全：漂移只会偏小 →少抽，不超发）。
                                            // 探针口径已统一（probeCap、探閽堚墹源量），递减不再本
                                            // 历史「几何递减」的口径混乱。
                                            caps[ci] = Math.max(0L, caps[ci] - inserted);
                                        }
                                    if (inserted < want) {
                                             // 真实重探（插入不足= 目标容量估计偏大）：用满额探针量
                                             // 拿到真实值。P2：双值自适应已移除（路由器 O(1) 缓存）。
                                            long reProbe = probeItem(level, graph.conns.get(ci).containerPos(), handler, itemSide(ci), stack, cachedSlots(ci, handler), probeCap);
                                            caps[ci] = reProbe > 0 ? reProbe : CAP_BLOCKED;
                                        }
                                     // 空转休眠（2026-11-15）：本次塞入结果决定该目标退避状态。
                                    updateIdle(net, ci, inserted > 0);
                                    }
                                }
                            }
                            if (!moving.isEmpty()) {
                                 // t3 守恒修复（原缺陷 :598-599）：回源返回余量被直接丢弃。
                                // 现在：先尝试补投未竟目标（accept 已消费的目标不再重试），
                                 // 再回源（消费返回值 shrink）；源也塞不下则按源容器挂账，
                                 // 下个 pass 补投，绝不静默消失。
                                ItemStack back = moving;
                                for (int k = 0; k < n && !back.isEmpty(); k++) {
                                    int ci = active[(k + offset) % n];
                                    IItemHandler handler = itemHandler(ci);
                                    if (handler != null) {
                                        long insertT0b = System.nanoTime();
                                        ItemStack rest = insertInto(level, graph.conns.get(ci).containerPos(), handler, itemSide(ci), back, false, cachedSlots(ci, handler));
                                        insertNanos += System.nanoTime() - insertT0b;
                                        int inserted = back.getCount() - rest.getCount();
                                        if (inserted > 0) {
                                            back = rest;
                                            statItemInserted += inserted;
                                            netMoved = true;
                                        }
                                    }
                                }
                                if (!back.isEmpty()) {
                                    // 聚合 handler（如路由器）写入口只有 slot 0：其 insertItem 忽略 slot、
                                    // 每次做全下游探测+分配，按源槽 slot 回源会被 slot!=0 的守卫拒绝（转挂账）。
                                    // 2026-11-28 与 RouterItemHandler 的 slot 0 收敛配套。
                                    ItemStack left = (src instanceof com.tqls.starplan.generallogistics.api.AggregatedItemHandler)
                                            ? src.insertItem(0, back, false)
                                            : src.insertItem(slot, back, false);
                                    int returned = back.getCount() - left.getCount();
                                    if (returned > 0) {
                                        statItemReturned += returned;
                                        if (ModLog.LOGGER.isDebugEnabled()) {
                                            ModLog.LOGGER.debug("[GL] item return-to-source at {} slot {}: {}x {}",
                                                    srcContainerPos.toShortString(), slot, returned,
                                                    BuiltInRegistries.ITEM.getKey(back.getItem()));
                                        }
                                    }
                                    if (!left.isEmpty()) {
                                        // 真正的最后一道防线：余量挂账，下个 pass 优先补投
                                        ItemStack merged = PENDING_ITEM_RETURNS
                                                .computeIfAbsent(dim, k -> new HashMap<>())
                                                .merge(new PendingItemKey(dim, srcContainerPos.immutable(), slot, left.getItem()),
                                                        left.copy(), (a, b) -> {
                                                            a.grow(b.getCount());
                                                            return a;
                                                        });
                                        statItemParked += left.getCount();
                                        ModLog.LOGGER.warn("[GL] item conservation: return-to-source FULL at {} slot {} --parked {}x {} for retry ({} in ledger)",
                                                srcContainerPos.toShortString(), slot, left.getCount(),
                                                BuiltInRegistries.ITEM.getKey(left.getItem()), merged.getCount());
                                    }
                                }
                            }
            return true;
                        }
            return false;
        }

        boolean transferFluids(IFluidHandler src, BlockPos srcContainerPos, PipeFilter filter, int mode, int[] dests, PipeTileEntity srcTe) {
            // 运行日志熔断：挂账超阈值的源暂停抽取，等补投消化（同化学）。
            // F3b+F5（2026-11-21）：熔断逐级化——按挂账余量分级降灌，替代一刀切全停。
            // 余量回落自动回退；进入/解除各打一行日志（net 级标记防刷屏）。
            // 前提：F1 修好补投（先转投目标机器）后熔断才有自愈通道，逐级化才安全。
            long parkedTotalNow = parkedFluidTotal(level.dimension(), srcContainerPos);
            int breakerLevel = parkedTotalNow > PARK_BREAKER_L3 ? 3
                    : parkedTotalNow > PARK_BREAKER_L2 ? 2
                    : parkedTotalNow > PARKED_CIRCUIT_BREAKER ? 1 : 0;
            if (breakerLevel >= 3) {
                parkedFluidRetry(level, level.dimension(), srcContainerPos, dests);
                return false;
            }
            if (breakerLevel > 0 && !net.fluidBreakerActive) {
                net.fluidBreakerActive = true;
                ModLog.LOGGER.warn("[GL] fluid breaker L{} at {}: parked {} mB — throughput clamped (F3b)",
                        breakerLevel, srcContainerPos.toShortString(), parkedTotalNow);
            } else if (breakerLevel == 0 && net.fluidBreakerActive) {
                net.fluidBreakerActive = false;
                ModLog.LOGGER.info("[GL] fluid breaker cleared at {}: parked {} mB — throughput restored (F3b)",
                        srcContainerPos.toShortString(), parkedTotalNow);
            }
            parkedFluidRetry(level, level.dimension(), srcContainerPos, dests);
            // 按需拉取时序（同物品路径）：pass 开头先补投历史挂账——使 SIMULATE 探测反映清账后的真实容量。
            // caps 探测缓存已迁移到网络级（net.fluidCapMap），TTL 失效统一在runNetworkPass 处理。
            parkedFluidRetry(level, level.dimension(), srcContainerPos, dests);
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
            ResourceKey<Level> dim = level.dimension();
             // 槽位饥饿修复：流体 tank 同样环形遍历 + 断点续跑（与物品共用 slotCursor）。
            int tankCount = src.getTanks();
            int startTank = tankCount > 0 ? Math.floorMod(slotCursor, tankCount) : 0;
            for (int ti = 0; ti < tankCount; ti++) {
                int tank = (startTank + ti) % tankCount;
                if (timedOut()) {
                    slotCursor = tank; // 记录断点
                    break;
                }
                FluidStack stack = src.getFluidInTank(tank);
                if (!stack.isEmpty() && filter.matchesFluid(stack)) {
                    int offset = mode == TRANSFER_ROUND_ROBIN ? rrOffset(n, srcTe) : 0;
                    FluidKey fKey = new FluidKey(stack.getFluid());
                    long[] caps = fluidCaps(fKey);
                    long totalAccepted = probeAndAcceptFluid(stack, caps, breakerLevel, n, offset);
                    if (totalAccepted > 0L) {
                        moved |= executeFluidTransfer(src, srcContainerPos, dim, stack, caps, totalAccepted, n, offset);
                    }
                }
            }
            if (statFluidDrained > 0 && ModLog.LOGGER.isDebugEnabled()) {
                ModLog.LOGGER.debug("[GL] fluid pass @{}: drained={} inserted={} returned={} parked={} elapsed={}ms",
                        srcContainerPos.toShortString(), statFluidDrained, statFluidInserted,
                        statFluidReturned, statFluidParked, String.format("%.2f", elapsedMs()));
            }
            return moved;
        }

        /** 探测各流体目标可收量并按均分+carry 填充 accept（自 transferFluids 拆出，逻辑原样）。*/
        private long probeAndAcceptFluid(FluidStack stack, long[] caps, int clampShift, int n, int offset) {
                        long remaining = clampShift > 0 ? stack.getAmount() >> clampShift : stack.getAmount();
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
                            // 无上限语义（2026-11-21 终版）：offer=min(share, remaining, cap)。
                            // 「探测即上限」=空位就是待补量；overshoot 由挂账转投 + F3b 逐级熔断兜底，
                            // 无需节奏钳制（F2 双速曾把供给锁死在需求的 2%，已撤除）。
                            long offer = Math.min(share, Math.min(remaining, cap));
                            if (offer > 0L) {
                                accept[k] = offer;
                                remaining -= offer;
                                totalAccepted += offer;
                            }
                        }
            return totalAccepted;
        }

        /** drain 并按 accept 分发；不足回源、再挂账（自 transferFluids 拆出，逻辑原样）。返回是否净移动。*/
        private boolean executeFluidTransfer(IFluidHandler src, BlockPos srcContainerPos, ResourceKey<Level> dim, FluidStack stack, long[] caps, long totalAccepted, int n, int offset) {
                        // P0-3：用「带介质约束」的 drain(FluidStack, Action) 重载——无台drain(int)
                         // 由 handler 自行跨全部 tank 分配，否则 tank 循环里会抽出异种流体（串味被拒/绕过过滤器）。
                        FluidStack drained = src.drain(stack.copyWithAmount((int) Math.min(totalAccepted, Integer.MAX_VALUE)), IFluidHandler.FluidAction.EXECUTE);
                        if (!drained.isEmpty()) {
                            statFluidDrained += drained.getAmount();
                            // 历史挂账补投已前移至 pass 开头（探测前清容量），此处不再补投——
                            // 消除「探测后挤占 →EXECUTE 差量 →残余挂账」的时序循环。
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
                                            statFluidInserted += filled;
                                             netMoved = true; // 步骤 4.3：仅净插入计移动
                                             // P0-3：EXECUTE 增量修正（替代 T-F2 全失效）——fill 占用容量同步扣减，
                                             // 机器自身消耗的漂移由 TTL 校正（方向安全：偏小少抽，不超发）。
                                            caps[ci] = Math.max(0L, caps[ci] - filled);
                                        }
                                        if (filled < want) {
                                            // F5：挂账前兆 diag——caps 与实际 filled 的差值直接可见。
                                            if (diagLogOn && ModLog.LOGGER.isDebugEnabled()) {
                                                ModLog.LOGGER.debug("[GL diag] fluid underfill @{} conn#{} want={} filled={} caps={}",
                                                        srcContainerPos.toShortString(), ci, want, filled, caps[ci]);
                                            }
                                            long reProbe = probeFluid(handler, stack);
                                            caps[ci] = reProbe > 0 ? reProbe : CAP_BLOCKED;
                                        }
                                    }
                                }
                            }
                            if (!moving.isEmpty()) {
                                 // t3 守恒修复（原缺陷 :682-684）：回源 fill 返回的实际回填量被丢弃。
                                 // 现在：先补投未竟目标，再回源（消费返回值 shrink），
                                 // 源也塞不下则按源容器挂账，下个 pass 补投，绝不静默消失。
                                FluidStack back = moving;
                                for (int k = 0; k < n && !back.isEmpty(); k++) {
                                    int ci = active[(k + offset) % n];
                                    IFluidHandler handler = fluidHandler(ci);
                                    if (handler != null) {
                                        int filled = handler.fill(back, IFluidHandler.FluidAction.EXECUTE);
                                        if (filled > 0) {
                                            back.shrink(filled);
                                            statFluidInserted += filled;
                                            netMoved = true;
                                        }
                                    }
                                }
                                if (!back.isEmpty()) {
                                    int refilled = src.fill(back, IFluidHandler.FluidAction.EXECUTE);
                                    if (refilled > 0) {
                                        statFluidReturned += refilled;
                                        if (ModLog.LOGGER.isDebugEnabled()) {
                                            ModLog.LOGGER.debug("[GL] fluid return-to-source at {}: {} mB {}",
                                                    srcContainerPos.toShortString(), refilled,
                                                    BuiltInRegistries.FLUID.getKey(back.getFluid()));
                                        }
                                        back.shrink(refilled);
                                    }
                                    if (!back.isEmpty()) {
                                        // 真正的最后一道防线：余量挂账，下个 pass 优先补投
                                        FluidStack merged = PENDING_FLUID_RETURNS
                                                .computeIfAbsent(dim, k -> new HashMap<>())
                                                .merge(new PendingFluidKey(dim, srcContainerPos.immutable(), back.getFluid()),
                                                        back.copy(), (a, b) -> {
                                                            a.grow(b.getAmount());
                                                            return a;
                                                        });
                                        statFluidParked += back.getAmount();
                                        ModLog.LOGGER.warn("[GL] fluid conservation: return-to-source FULL at {} --parked {} mB {} for retry ({} mB in ledger)",
                                                srcContainerPos.toShortString(), back.getAmount(),
                                                BuiltInRegistries.FLUID.getKey(back.getFluid()), merged.getAmount());
                                    }
                                }
                            }
            return true;
            }
            return false;
        }

        boolean transferChemical(IChemicalHandler src, BlockPos srcContainerPos, PipeFilter filter, int mode, int[] dests, PipeTileEntity srcTe) {
             // 运行日志发现（2026-11-04）：下游无处可去时，每 tick "抽→醒退→挂账"空转，
             // 挂账台账越滚越大（实测 33M+ 氧滞留且持续增长）。熔断：该源容器挂账
            // 超过 1M 时跳过本轮抽取——台账有机会被补投消化，源头不再制造新挂账。
            // F3b+F5：熔断逐级化，同 transferFluids（化学挂账率 67%，死锁同源）。
            long parkedTotalNow = parkedChemicalTotal(level.dimension(), srcContainerPos);
            int breakerLevel = parkedTotalNow > PARK_BREAKER_L3 ? 3
                    : parkedTotalNow > PARK_BREAKER_L2 ? 2
                    : parkedTotalNow > PARKED_CIRCUIT_BREAKER ? 1 : 0;
            if (breakerLevel >= 3) {
                parkedChemicalRetry(level, level.dimension(), srcContainerPos, dests);
                return false;
            }
            if (breakerLevel > 0 && !net.chemBreakerActive) {
                net.chemBreakerActive = true;
                ModLog.LOGGER.warn("[GL] chemical breaker L{} at {}: parked {} mB — throughput clamped (F3b)",
                        breakerLevel, srcContainerPos.toShortString(), parkedTotalNow);
            } else if (breakerLevel == 0 && net.chemBreakerActive) {
                net.chemBreakerActive = false;
                ModLog.LOGGER.info("[GL] chemical breaker cleared at {}: parked {} mB — throughput restored (F3b)",
                        srcContainerPos.toShortString(), parkedTotalNow);
            }
            parkedChemicalRetry(level, level.dimension(), srcContainerPos, dests);
            // 按需拉取时序（同物品路径）：pass 开头先补投历史挂账——使 SIMULATE 探测反映清账后的真实容量。
            // caps 探测缓存已迁移到网络级（net.chemCapMap），TTL 失效统一在runNetworkPass 处理。
            parkedChemicalRetry(level, level.dimension(), srcContainerPos, dests);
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
            ResourceKey<Level> dim = level.dimension();
             // 槽位饥饿修复：气体 tank 同样环形遍历 + 断点续跑（与物品共用 slotCursor）。
            int chemTankCount = src.getChemicalTanks();
            int startChemTank = chemTankCount > 0 ? Math.floorMod(slotCursor, chemTankCount) : 0;
            for (int ti = 0; ti < chemTankCount; ti++) {
                int tank = (startChemTank + ti) % chemTankCount;
                if (timedOut()) {
                    slotCursor = tank; // 记录断点
                    break;
                }
                ChemicalStack stack = src.getChemicalInTank(tank);
                if (!stack.isEmpty() && filter.matchesChemical(stack)) {
                    int offset = mode == TRANSFER_ROUND_ROBIN ? rrOffset(n, srcTe) : 0;
                    ChemicalKey cKey = new ChemicalKey(stack.getChemical());
                    long[] caps = chemCaps(cKey);
                    long totalAccepted = probeAndAcceptChemical(stack, caps, breakerLevel, n, offset);
                    if (totalAccepted > 0L) {
                        moved |= executeChemicalTransfer(src, srcContainerPos, dim, stack, caps, totalAccepted, n, offset);
                    }
                }
            }
            if (statChemExtracted > 0 && ModLog.LOGGER.isDebugEnabled()) {
                ModLog.LOGGER.debug("[GL] chemical pass @{}: extracted={} inserted={} returned={} parked={} elapsed={}ms",
                        srcContainerPos.toShortString(), statChemExtracted, statChemInserted,
                        statChemReturned, statChemParked, String.format("%.2f", elapsedMs()));
            }
            return moved;
        }

        /** 探测各化学目标可收量并按均分+carry 填充 accept（自 transferChemical 拆出，逻辑原样）。*/
        private long probeAndAcceptChemical(ChemicalStack stack, long[] caps, int clampShift, int n, int offset) {
                        long remaining = clampShift > 0 ? stack.getAmount() >> clampShift : stack.getAmount();
                        long totalAccepted = 0L;
                        clearAccept(n);

                        for (int k = 0; k < n && remaining > 0L; k++) {
                            int ci = active[(k + offset) % n];
                            // F3a 退避已停用（同流体侧：聚合目标退避=全停）。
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
                            // 无上限语义，同流体侧（F2 双速撤除，探测即上限）。
                            long offer = Math.min(share, Math.min(remaining, cap));
                            if (offer > 0L) {
                                accept[k] = offer;
                                remaining -= offer;
                                totalAccepted += offer;
                            }
                        }
            return totalAccepted;
        }

        /** extractChemical 并按 accept 分发；不足回源、再挂账（自 transferChemical 拆出，逻辑原样）。返回是否净移动。*/
        private boolean executeChemicalTransfer(IChemicalHandler src, BlockPos srcContainerPos, ResourceKey<Level> dim, ChemicalStack stack, long[] caps, long totalAccepted, int n, int offset) {
                        ChemicalStack drained = src.extractChemical(stack.copyWithAmount(totalAccepted), Action.EXECUTE);
                        if (!drained.isEmpty()) {
                            statChemExtracted += drained.getAmount();
                            // 历史挂账补投已前移至 pass 开头（探测前清容量），此处不再补投——
                            // 消除「探测后挤占 →EXECUTE 差量 →残余挂账」的时序循环。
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
                                            statChemInserted += inserted;
                                             netMoved = true; // 步骤 4.3：仅净插入计移动
                                            // P0-3：EXECUTE 增量修正（替以T-F2 全失效）——插入占用容量同步扣减，
                                             // 机器自身消耗的漂移由 TTL 校正（方向安全：偏小少抽，不超发）。
                                            caps[ci] = Math.max(0L, caps[ci] - inserted);
                                        }
                                        if (inserted < want) {
                                            // F5：挂账前兆 diag——caps 与实际 filled 的差值直接可见。
                                            if (diagLogOn && ModLog.LOGGER.isDebugEnabled()) {
                                                ModLog.LOGGER.debug("[GL diag] chemical underfill @{} conn#{} want={} filled={} caps={}",
                                                        srcContainerPos.toShortString(), ci, want, inserted, caps[ci]);
                                            }
                                            long reProbe = probeGas(handler, stack);
                                            caps[ci] = reProbe > 0 ? reProbe : CAP_BLOCKED;
                                        }
                                    }
                                }
                            }
                            if (!moving.isEmpty()) {
                                // t3 守恒修复（原缺陷 :767-769）：回源 insertChemical 返回的
                                 // 余量被直接丢弃。现在：先补投未竟目标，再回源（消费返回值 shrink），
                                 // 源也塞不下则按源容器挂账，下个 pass 补投，绝不静默消失。
                                ChemicalStack back = moving;
                                for (int k = 0; k < n && !back.isEmpty(); k++) {
                                    int ci = active[(k + offset) % n];
                                    IChemicalHandler handler = chemHandler(ci);
                                    if (handler != null) {
                                        ChemicalStack left = handler.insertChemical(back, Action.EXECUTE);
                                        long inserted = back.getAmount() - left.getAmount();
                                        if (inserted > 0L) {
                                            back = left;
                                            statChemInserted += inserted;
                                            netMoved = true;
                                        }
                                    }
                                }
                                if (!back.isEmpty()) {
                                    ChemicalStack left = src.insertChemical(back, Action.EXECUTE);
                                    long returned = back.getAmount() - left.getAmount();
                                    if (returned > 0L) {
                                        statChemReturned += returned;
                                        if (ModLog.LOGGER.isDebugEnabled()) {
                                            ModLog.LOGGER.debug("[GL] chemical return-to-source at {}: {} of {}",
                                                    srcContainerPos.toShortString(), returned,
                                                    back.getChemical().getTranslationKey());
                                        }
                                        back = left;
                                    }
                                    if (!back.isEmpty()) {
                                        // 真正的最后一道防线：余量挂账，下个 pass 优先补投
                                        ChemicalStack merged = PENDING_CHEMICAL_RETURNS
                                                .computeIfAbsent(dim, k -> new HashMap<>())
                                                .merge(new PendingChemicalKey(dim, srcContainerPos.immutable(), back.getChemical()),
                                                        back.copy(), (a, b) -> {
                                                            a.grow(b.getAmount());
                                                            return a;
                                                        });
                                        statChemParked += back.getAmount();
                                        ModLog.LOGGER.warn("[GL] chemical conservation: return-to-source FULL at {} --parked {} of {} for retry ({} in ledger)",
                                                srcContainerPos.toShortString(), back.getAmount(),
                                                back.getChemical().getTranslationKey(), merged.getAmount());
                                    }
                                }
                            }
            return true;
                        }
            return false;
        }

        static long probeGas(IChemicalHandler handler, ChemicalStack stack) {
            // T-F1：探测请求量恒为大数（不做源量×8 / 64000 下限钳制）——钳制值曾把
            // 一对一高吞吐场景的 offer 钉死；cap 的语义就是「目标此刻的真实空余」，
             // 由 SIMULATE 返回值决定，与请求量无关（请求量只影响溢出截断）。
            ChemicalStack full = stack.copy();
            full.setAmount(Long.MAX_VALUE / 4);
            ChemicalStack left = handler.insertChemical(full, Action.SIMULATE);
            return full.getAmount() - left.getAmount();
        }

        /**
         * 探测目标可收量（SIMULATE）。
         * <p>
         * 探针重= min(源槽存量, 本轮剩余预算)：探针的目的只是「判断目标能收多少」，
         * 塞超过「本轮最多可能搬运量」的数量没有任何信息增量。
         * <p>
         * 旧实现用 {@code max(源量×8, 1024)} 放大探针，实测（56 台工厂）出现
         * {@code extracted=8192 inserted=192 returned=8000}——97% 的搬运与遍历是白做，
          * 且每次 SIMULATE 都要遍历目标全槽（Mek 的 getSlots() 每次都重建 ArrayList）。
         *
          * @param budgetLimit 本轮剩余物品预算（<=0 时按 1 处理，避免探针为 0 被误判 BLOCKED）
         */
        /**
          * C 改造：探测用固定上限，与 {@code pipePassBudget} 完全解耦。
         * <p>
          * 旧实现探针 = {@code min(源量, budget)}——budget 调大探针就变大，budget 调小探针就变小，
          * 导致「探测准确性受配置影响」。而 budget 的语义应该只是「每 pass 最多搬多少」（防尖峰），
         * 不应参与容量探测。
         * <p>
          * 实测依据：{@code insertInto} 的遍历次数= {@code handler.getSlots()}（槽数），
          * 与 {@code stack.getCount()} 无关——探针大不会增加遍历次数，只增加单次栈内计算
          * （Mek 的 BasicInventorySlot.insertItem 是 min(count, needed)，O(1)）。
          * 所以探针放大是安全的，真正的成本来自「探测失真→抽了又退」的真实搬运。
         * <p>
          * 2026-11-15：改为可配置（{@code pipeProbeCap}，字段 {@link PipeTransferHandler#probeCap}）——
         * 探针量决定单 pass 搬运上限，是吞吐旋钮而非纯性能参数。
         */

        /**
         * 探测目标可收量（SIMULATE）。
         * <p>
         * 探针重= {@code min(源槽存量, probeCap)}，与 budget 无关。
          * 返回值为目标真实可收量，供上层按容量分配；budget 只在执行层截断。
         *
         * @param budgetLimit 保留参数（调用方语义兼容），不影响探针量
         */
        /**
         * 探测目标可收量（SIMULATE）。
         * <p>
         * 探针重= {@code min(源槽存量, probeCap)}，与 budget 无关。
         *
          * @param slots 目标 handler 的槽数（由 {@link Pass#cachedSlots} 缓存，避免重复 getSlots）
         */
        static long probeItem(Level level, BlockPos destPos, IItemHandler handler, Direction destSide, ItemStack stack, int slots, long probeAmount) {
            // 2026-11-21：探针不再受 stack.getCount() 钳制——探针恒 = min(probeCap, probeAmount)。
            long probe = Math.min(probeCap, probeAmount);
            if (probe <= 0L) {
                return 0L;
            }
            // 2026-11-23：Mek 目标走 IInventorySlot 大数探测（getLimit 上限，不钳 64），一次测出真实容量。
            if (com.tqls.starplan.generallogistics.utils.MekanismUtils.isMekanismInstalled()) {
                long mek = com.tqls.starplan.generallogistics.compat.mek.GLMekSlotAdapter
                        .probeCapacity(level, destPos, destSide, stack, probe);
                if (mek >= 0L) {
                    return mek;
                }
            }
            ItemStack full = stack.copy();
            full.setCount((int) probe);
            ItemStack rest = insertInto(level, destPos, handler, destSide, full, true, slots);
            return probe - rest.getCount();
        }

        static long probeFluid(IFluidHandler handler, FluidStack stack) {
             // T-F1：同气体——探测请求量恒为大数（Integer.MAX_VALUE），移除 源量×8/16000 封顶，
             // 一对一直连本可整桶吞吐（16 桶钳制曾把 offer 钉死在 16B/轮）。
            FluidStack copy = stack.copy();
            copy.setAmount(Integer.MAX_VALUE);
            return handler.fill(copy, IFluidHandler.FluidAction.SIMULATE);
        }

        /**
         * 逐槽插入（聚同handler 只调一次）。
         *
         * @param slots 目标槽数（由 {@link Pass#cachedSlots} 缓存传入）。
          *              性能动机：Mek 的{@code getSlots()} 每次调用都 new ArrayList + addAll，
          *              单源 27 槽 × 69 目标 × 2 次 = 3726 次重建；缓存后每 pass 每目标只取一次。
         */
        static ItemStack insertInto(Level level, BlockPos destPos, IItemHandler handler, Direction destSide, ItemStack stack, boolean simulate, int slots) {
            // 2026-11-23：Mek 目标走 IInventorySlot 大数插入（getLimit 上限，不钳 64）。
            // 与 probeItem 的 Mek 大数探测成对，避免「探测大数 / 插入 64」白搬。
            if (com.tqls.starplan.generallogistics.utils.MekanismUtils.isMekanismInstalled()) {
                long mekIns = com.tqls.starplan.generallogistics.compat.mek.GLMekSlotAdapter
                        .insert(level, destPos, destSide, stack, stack.getCount(), simulate);
                if (mekIns >= 0L) {
                    int remain = stack.getCount() - (int) Math.min(mekIns, stack.getCount());
                    return remain <= 0 ? ItemStack.EMPTY : stack.copyWithCount(remain);
                }
            }
            ItemStack s = stack.copy();
             // 聚合 handler（如 RouterItemHandler）：insertItem 忽略 slot、每次都对全部下游机器
             // 做完整探测+分配。若按 IItemHandler 惯例遍历 slot，会对同一目标重复执行 N 次
             // （SIMULATE 不改状态→每次都探到同样容量→累计"塞满"→探测值失真为探针量）。
            // 诊断实证：in=1024 totalCap=192 时，6 次调用后 remaining=0，probeItem 误判能收 1024。
            if (handler instanceof com.tqls.starplan.generallogistics.api.AggregatedItemHandler) {
                return handler.insertItem(0, s, simulate);
            }
            for (int slot = 0; slot < slots && !s.isEmpty(); slot++) {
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

        // ---- t3 守恒修复：挂账余量补投（按源容器坐标消费 PENDING_*_RETURNS）----

        /**
         * 抽取前优先消化本源容器的挂账物品余量（按 slot 升序逐条回灌）：
          * 与"先抽后发"语义对齐，挂账清空后本轮照常搬运。挂账消耗不算入
          * {@code netMoved}（对账为"归还"，非净搬运），也不扣本轮 itemBudget。
         */
        private void parkedItemRetry(Level lvl, ResourceKey<Level> dim, BlockPos srcContainerPos, int slot) {
            Map<PendingItemKey, ItemStack> ledger = PENDING_ITEM_RETURNS.get(dim);
            if (ledger == null || ledger.isEmpty()) {
                return;
            }
            List<PendingItemKey> keys = new ArrayList<>();
            for (PendingItemKey key : ledger.keySet()) {
                if (key.pos().equals(srcContainerPos)) {
                    keys.add(key);
                }
            }
            if (keys.isEmpty()) {
                return;
            }
            keys.sort(Comparator.comparingInt(PendingItemKey::slot));
            IItemHandler dst = CapabilityCache.item(lvl, srcContainerPos, null);
            if (dst == null) {
                return;
            }
            for (PendingItemKey key : keys) {
                ItemStack parked = ledger.get(key);
                if (parked == null || parked.isEmpty()) {
                    continue;
                }
                // 补投频率低（仅挂账存在时），槽数直接现取即可，不过 pass 缓存。
                ItemStack left = insertInto(lvl, srcContainerPos, dst, null, parked, false, dst.getSlots());
                int settled = parked.getCount() - left.getCount();
                if (settled > 0) {
                    statItemParked -= settled;
                    if (ModLog.LOGGER.isDebugEnabled()) {
                        ModLog.LOGGER.debug("[GL] item ledger retry at {} slot {}: settled {}x {}",
                                srcContainerPos.toShortString(), key.slot(), settled,
                                BuiltInRegistries.ITEM.getKey(parked.getItem()));
                    }
                }
                if (left.isEmpty()) {
                    ledger.remove(key, parked);
                } else if (settled > 0) {
                    ledger.put(key, left);
                }
            }
        }

        /** 流体挂账余量补投（同 {@link #parkedItemRetry} 语义，按源容器整批消化）。*/
        private void parkedFluidRetry(Level lvl, ResourceKey<Level> dim, BlockPos srcContainerPos, int[] dests) {
            Map<PendingFluidKey, FluidStack> ledger = PENDING_FLUID_RETURNS.get(dim);
            if (ledger == null || ledger.isEmpty()) {
                return;
            }
            // key 快照后再消费，避免迭以entrySet 期间 remove（HashMap 结构性修改CME）。
            List<PendingFluidKey> keys = new ArrayList<>();
            for (PendingFluidKey key : ledger.keySet()) {
                if (key.pos().equals(srcContainerPos)) {
                    keys.add(key);
                }
            }
            if (keys.isEmpty()) {
                return;
            }
            // F1（2026-11-21）：补投目标改为「先转投目标机器、源罐兜底」。
            // 死锁实证（256 台 PRC，38 分钟）：源=Mek 创造罐 fill 恒拒收回填 → 只回源补投
            // settled 恒 0 → 挂账余量永超熔断阈值 → 永久断流（机器罐空也无用，补投不看目标）。
            if (dests != null) {
                for (PendingFluidKey key : keys) {
                    FluidStack parked = ledger.get(key);
                    if (parked == null || parked.isEmpty()) {
                        continue;
                    }
                    for (int di : dests) {
                        if (parked.isEmpty()) {
                            break;
                        }
                        IFluidHandler h = fluidHandler(di);
                        if (h == null) {
                            continue;
                        }
                        int filled = h.fill(parked, IFluidHandler.FluidAction.EXECUTE);
                        if (filled > 0) {
                            statFluidParked -= filled;
                            parked.shrink(filled);
                            if (ModLog.LOGGER.isDebugEnabled()) {
                                ModLog.LOGGER.debug("[GL] fluid ledger retry at {}: redirected {} mB to conn#{} {}",
                                        srcContainerPos.toShortString(), filled, di,
                                        BuiltInRegistries.FLUID.getKey(parked.getFluid()));
                            }
                        }
                    }
                }
            }
            IFluidHandler dst = CapabilityCache.fluid(lvl, srcContainerPos, null);
            if (dst == null) {
                return;
            }
            for (PendingFluidKey key : keys) {
                FluidStack parked = ledger.get(key);
                if (parked == null || parked.isEmpty()) {
                    ledger.remove(key);
                    continue;
                }
                int filled = dst.fill(parked, IFluidHandler.FluidAction.EXECUTE);
                if (filled > 0) {
                    statFluidParked -= filled;
                    parked.shrink(filled);
                    if (ModLog.LOGGER.isDebugEnabled()) {
                        ModLog.LOGGER.debug("[GL] fluid ledger retry at {}: settled {} mB {}",
                                srcContainerPos.toShortString(), filled,
                                BuiltInRegistries.FLUID.getKey(parked.getFluid()));
                    }
                }
                if (parked.isEmpty()) {
                    ledger.remove(key, parked);
                }
            }
        }

        /** 化学品挂账余量补投（同{@link #parkedItemRetry} 语义，按源容器整批消化）。*/
        private void parkedChemicalRetry(Level lvl, ResourceKey<Level> dim, BlockPos srcContainerPos, int[] dests) {
            Map<PendingChemicalKey, ChemicalStack> ledger = PENDING_CHEMICAL_RETURNS.get(dim);
            if (ledger == null || ledger.isEmpty()) {
                return;
            }
            // key 快照后再消费，避免迭以entrySet 期间 remove（HashMap 结构性修改CME）。
            List<PendingChemicalKey> keys = new ArrayList<>();
            for (PendingChemicalKey key : ledger.keySet()) {
                if (key.pos().equals(srcContainerPos)) {
                    keys.add(key);
                }
            }
            if (keys.isEmpty()) {
                return;
            }
            // F1：同 parkedFluidRetry——先转投目标机器，源罐兜底（化学挂账率 67%，死锁同源）。
            if (dests != null) {
                for (PendingChemicalKey key : keys) {
                    ChemicalStack parked = ledger.get(key);
                    if (parked == null || parked.isEmpty()) {
                        continue;
                    }
                    for (int di : dests) {
                        if (parked.isEmpty()) {
                            break;
                        }
                        Object hObj = chemHandler(di);
                        if (!(hObj instanceof IChemicalHandler h)) {
                            continue;
                        }
                        ChemicalStack left = h.insertChemical(parked, Action.EXECUTE);
                        long settled = parked.getAmount() - left.getAmount();
                        if (settled > 0L) {
                            statChemParked -= settled;
                            parked.setAmount(left.getAmount());
                            if (ModLog.LOGGER.isDebugEnabled()) {
                                ModLog.LOGGER.debug("[GL] chemical ledger retry at {}: redirected {} of {} to conn#{}",
                                        srcContainerPos.toShortString(), settled, parked.getAmount(), di);
                            }
                        }
                    }
                }
            }
            Object dstObj = CapabilityCache.chemical(lvl, srcContainerPos, null);
            if (!(dstObj instanceof IChemicalHandler dst)) {
                return;
            }
            for (PendingChemicalKey key : keys) {
                ChemicalStack parked = ledger.get(key);
                if (parked == null || parked.isEmpty()) {
                    ledger.remove(key);
                    continue;
                }
                ChemicalStack left = dst.insertChemical(parked, Action.EXECUTE);
                long settled = parked.getAmount() - left.getAmount();
                if (settled > 0L) {
                    statChemParked -= settled;
                    if (ModLog.LOGGER.isDebugEnabled()) {
                        ModLog.LOGGER.debug("[GL] chemical ledger retry at {}: settled {} of {}",
                                srcContainerPos.toShortString(), settled,
                                parked.getChemical().getTranslationKey());
                    }
                }
                if (left.isEmpty()) {
                    ledger.remove(key, parked);
                } else if (settled > 0L) {
                    ledger.put(key, left);
                }
            }
        }
    }
}
