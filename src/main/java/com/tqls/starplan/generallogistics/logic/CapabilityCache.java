package com.tqls.starplan.generallogistics.logic;

import com.tqls.starplan.generallogistics.utils.GasUtils;
import com.tqls.starplan.generallogistics.utils.ModLog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 方块能力缓存：{@code Level → chunkKey → posKey → CapEntry[6 face × 4 type]}。
 *
 * <ul>
 *   <li>NeoForge 五参 {@code level.getCapability(Capabilities.X.BLOCK, pos, state, be, facing)}；</li>
 *   <li>{@link CapEntry} 绑定 {@link BlockEntity} 实例，BE 换了自动重解析（避免拿到失效 handler）；</li>
 *   <li>化学能力走 {@link GasUtils}（Mekanism 反射守卫，无 Mekanism 返回 null 不崩）；</li>
 *   <li>全 {@link ConcurrentHashMap} + 区块粒度失效（{@link #purgeAround} 清本 chunk + 6 邻），
 *       根治旧版 {@code HashMap} 跨线程 / 保存线程读写问题。</li>
 * </ul>
 */
public final class CapabilityCache {
    public static final int TYPE_ITEM = 0;
    public static final int TYPE_FLUID = 1;
    public static final int TYPE_CHEMICAL = 2;
    public static final int TYPE_ENERGY = 3;
    public static final int TYPE_LONG_ENERGY = 4;
    private static final int FACES = 6;
    private static final int TYPES = 5;
    private static final Object NO_CAP = new Object();
    private static final Map<Level, Map<Long, Map<Long, CapEntry[]>>> CACHE = new ConcurrentHashMap<>();

    /**
     * R1 分级日志开关（默认关闭，零生产开销）。
     * <p>
     * 开启后输出解析与缓存的三级状态：
     * <ul>
     *   <li>{@code TRACE}：缓存命中 / 未命中（高频，需限频）；</li>
     *   <li>{@code DEBUG}：解析结果变化（首次解析 / 从空变有 / 从有变空）；</li>
     *   <li>{@code WARN}：解析抛异常（带 pos / face / type / BE 类名上下文）。</li>
     * </ul>
     * 由 {@code StarPlanConfig.DEBUG_FORCE_SELF_BAR}（配置键 {@code debug}）驱动，热重载生效。
     */
    private static volatile boolean verbose = false;

    /**
     * 上次观测到的解析状态（仅 verbose 开启时维护）：
     * {@code pos → (faceIdx * TYPES + type) → 是否存在 handler}。
     * 用于把"每 pass 都打"压成"状态变化才打"。
     */
    private static final Map<Long, Map<Integer, Boolean>> LAST_STATE = new ConcurrentHashMap<>();

    /**
     * R2：能力失效监听器的强引用表（{@code posKey → holder}）。
     * <p>
     * NeoForge 用 {@code WeakReference} 持有监听器，GL 必须自己强引用住，
     * 否则监听器被 GC 回收后失效通知就断了。
     * 与缓存同寿命：{@link #purgeChunk}/{@link #unloadLevel} 时同步移除。
     */
    private static final Map<Long, InvalidationHolder> INVALIDATION_HOLDERS = new ConcurrentHashMap<>();

    /** 由 {@code StarPlanConfig} 热重载时调用；关闭时顺带清空状态表避免残留。 */
    public static void setVerbose(boolean enabled) {
        verbose = enabled;
        if (!enabled) {
            LAST_STATE.clear();
        }
    }

    private static String typeName(int type) {
        return switch (type) {
            case TYPE_ITEM -> "item";
            case TYPE_FLUID -> "fluid";
            case TYPE_CHEMICAL -> "chemical";
            case TYPE_ENERGY -> "energy";
            case TYPE_LONG_ENERGY -> "longEnergy";
            default -> "type" + type;
        };
    }

    /**
     * 缓存命中/未命中的 TRACE 输出，同样做状态变化限频：
     * 只有"命中状态"（present/empty）与上次不同才打，避免每 pass 每槽刷屏。
     */
    private static void traceAccess(BlockPos pos, int slotKey, Direction facing, int type, boolean present, boolean hit) {
        if (!verbose) {
            return;
        }
        Map<Integer, Boolean> perPos = LAST_STATE.computeIfAbsent(pos.asLong(), k -> new ConcurrentHashMap<>());
        Boolean prev = perPos.get(slotKey);
        if (prev != null && prev == present) {
            return; // 状态未变：不打
        }
        ModLog.LOGGER.trace("[GL cap] {} @{} face={} type={} -> {}",
                hit ? "hit" : "miss", pos.toShortString(), facing, typeName(type), present ? "present" : "empty");
    }

    /** 记录一次观测；仅在 verbose 开启且状态发生变化时输出 DEBUG。 */
    private static void observe(BlockPos pos, int slotKey, boolean present, int type, BlockEntity be) {
        if (!verbose) {
            return;
        }
        Map<Integer, Boolean> perPos = LAST_STATE.computeIfAbsent(pos.asLong(), k -> new ConcurrentHashMap<>());
        Boolean prev = perPos.put(slotKey, present);
        if (prev == null || prev != present) {
            ModLog.LOGGER.debug("[GL cap] {} @{} type={} be={} (was {})",
                    present ? "resolved" : "empty",
                    pos.toShortString(),
                    typeName(type),
                    be == null ? "null" : be.getClass().getSimpleName(),
                    prev == null ? "unobserved" : prev ? "present" : "empty");
        }
    }

    private CapabilityCache() {
    }

    public static IItemHandler item(Level level, BlockPos pos, Direction facing) {
        return (IItemHandler) get(level, pos, facing, TYPE_ITEM);
    }

    public static IFluidHandler fluid(Level level, BlockPos pos, Direction facing) {
        return (IFluidHandler) get(level, pos, facing, TYPE_FLUID);
    }

    /** 化学 handler（Mekanism {@code IChemicalHandler}），无 Mekanism / 无该能力时返回 null。 */
    public static Object chemical(Level level, BlockPos pos, Direction facing) {
        return get(level, pos, facing, TYPE_CHEMICAL);
    }

    public static IEnergyStorage energy(Level level, BlockPos pos, Direction facing) {
        return (IEnergyStorage) get(level, pos, facing, TYPE_ENERGY);
    }

    /** GL 自定义长整能量能力（{@link com.tqls.starplan.generallogistics.api.GLLongEnergyHandler}），无则 null。 */
    public static com.tqls.starplan.generallogistics.api.GLLongEnergyHandler longEnergy(Level level, BlockPos pos, Direction facing) {
        return (com.tqls.starplan.generallogistics.api.GLLongEnergyHandler) get(level, pos, facing, TYPE_LONG_ENERGY);
    }

    public static Object get(Level level, BlockPos pos, Direction facing, int type) {
        if (level == null || pos == null) {
            return null;
        }
        // 步骤 4.1（X16 对照锚点）：未加载区块直接返回 null，不同步加载、不解析、不缓存。
        // 旧版 !isLoaded 时仍强 resolve——同步加载区块正是 TPS 尖峰根因之一。
        if (level.isClientSide || !level.isLoaded(pos)) {
            return null;
        }

        Map<Long, Map<Long, CapEntry[]>> dimCache = CACHE.computeIfAbsent(level, k -> new ConcurrentHashMap<>());
        long chunkKey = chunkKey(pos);
        Map<Long, CapEntry[]> chunkCache = dimCache.computeIfAbsent(chunkKey, k -> new ConcurrentHashMap<>());
        // P0-2：数组 7 组（6 方向面 + 1 null 组），null 与 DOWN 不再共槽。
        CapEntry[] faces = chunkCache.computeIfAbsent(pos.asLong(), k -> new CapEntry[(FACES + 1) * TYPES]);

        // P0-2：null（无方向）与 Direction.DOWN（get3DDataValue()==0）原共用槽 0——
        // 挂账补投传 null 会命中 DOWN 面缓存（可能非全容器 handler 或恒 null，
        // 导致挂账永不清+熔断卡死该源）。null 单独占第 7 组（0..5 为方向面）。
        int faceIdx = facing == null ? FACES : facing.get3DDataValue();
        int slot = faceIdx * TYPES + type;
        CapEntry entry = faces[slot];
        BlockEntity be = level.getBlockEntity(pos);
        if (entry != null && entry.be() == be) {
            boolean present = entry.handler() != NO_CAP;
            if (present) {
                traceAccess(pos, slot, facing, type, true, true);
                return entry.handler();
            }
            // R5：NO_CAP 条目——超过重探间隔才允许重解析，避免「首次查询失败永久固化」。
            // 未到间隔直接返回 null（保持缓存收益，不每 pass 重探）。
            long now = level.getGameTime();
            if (now - entry.resolvedAt() < NO_CAP_RETRY_TICKS) {
                traceAccess(pos, slot, facing, type, false, true);
                return null;
            }
            if (verbose) {
                ModLog.LOGGER.trace("[GL cap] retry empty @{} face={} type={} (age {}t)",
                        pos.toShortString(), facing, typeName(type), now - entry.resolvedAt());
            }
        }
        traceAccess(pos, slot, facing, type, false, false);
        Object value = resolve(level, be, facing, type);
        faces[slot] = new CapEntry(be, value == null ? NO_CAP : value, level.getGameTime());
        // R2：首次解析该位置时注册能力失效监听——BE 实例不变但能力变化
        //（Mek 面配置后改 / AE2 网络激活状态切换 / 多方块成形）时精确清掉本位置条目，
        // 避免 stale handler 或 stale NO_CAP 固化到下次 purgeAround。
        ensureInvalidationListener(level, pos);
        observe(pos, slot, value != null, type, be);
        return value;
    }

    /**
     * R2：为某位置注册一次能力失效监听。
     * <p>
     * NeoForge 的 {@code ServerLevel.registerCapabilityListener} 内部用
     * {@link java.lang.ref.WeakReference} 持有监听器（{@code CapabilityListenerHolder.ListenerReference}），
     * 所以必须由 GL 强引用住，否则会被 GC 回收导致监听失效——引用存放在 {@link #INVALIDATION_HOLDERS}。
     * <p>
     * 失效回调只清该位置的缓存条目（{@link #invalidatePos}），不动其他位置。
     */
    private static void ensureInvalidationListener(Level level, BlockPos pos) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return; // 客户端不注册
        }
        long posKey = pos.asLong();
        if (INVALIDATION_HOLDERS.containsKey(posKey)) {
            return; // 已注册
        }
        InvalidationHolder holder = new InvalidationHolder(level, pos);
        if (INVALIDATION_HOLDERS.putIfAbsent(posKey, holder) != null) {
            return; // 竞争失败，已有其他线程注册
        }
        try {
            serverLevel.registerCapabilityListener(pos.immutable(), holder);
        } catch (Throwable e) {
            INVALIDATION_HOLDERS.remove(posKey);
            ModLog.LOGGER.debug("[GL cap] register invalidation listener failed @{}: {}",
                    pos.toShortString(), e.toString());
        }
    }

    /**
     * R2 监听器：失效时清掉该位置在 {@link #CACHE} 中的条目。
     * <p>
     * 返回 {@code true} 表示监听器希望继续接收后续失效通知（NeoForge 语义）。
     */
    private static final class InvalidationHolder
            implements net.neoforged.neoforge.capabilities.ICapabilityInvalidationListener {
        private final Level level;
        private final BlockPos pos;

        InvalidationHolder(Level level, BlockPos pos) {
            this.level = level;
            this.pos = pos;
        }

        @Override
        public boolean onInvalidate() {
            invalidatePos(level, pos);
            return true; // 保持监听（方块可能反复失效/恢复）
        }
    }

    /** 清掉某位置在所有类型/面上的缓存条目（保留 chunk 索引，不清整块）。 */
    private static void invalidatePos(Level level, BlockPos pos) {
        Map<Long, Map<Long, CapEntry[]>> dimCache = CACHE.get(level);
        if (dimCache == null) {
            return;
        }
        Map<Long, CapEntry[]> chunkCache = dimCache.get(chunkKey(pos));
        if (chunkCache == null) {
            return;
        }
        if (chunkCache.remove(pos.asLong()) != null && verbose) {
            ModLog.LOGGER.debug("[GL cap] invalidated @{}", pos.toShortString());
        }
        LAST_STATE.remove(pos.asLong());
    }

    private static Object resolve(Level level, BlockEntity be, Direction facing, int type) {
        if (be == null) {
            return null;
        }
        try {
            BlockPos pos = be.getBlockPos();
            BlockState state = level.getBlockState(pos);
            return switch (type) {
                case TYPE_ITEM -> level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, be, facing);
                case TYPE_FLUID -> level.getCapability(Capabilities.FluidHandler.BLOCK, pos, state, be, facing);
                case TYPE_CHEMICAL -> GasUtils.resolveChemicalHandler(be, facing);
                case TYPE_ENERGY -> level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, state, be, facing);
                case TYPE_LONG_ENERGY -> level.getCapability(com.tqls.starplan.generallogistics.api.GLCapabilities.longEnergy(), pos, state, be, facing);
                default -> null;
            };
        } catch (Throwable e) {
            // R1：解析异常不再静默——带完整上下文打 WARN，便于定位"能力查询抛异常被吞"的场景。
            ModLog.LOGGER.warn("[GL cap] resolve threw @{} face={} type={} be={}: {}",
                    be.getBlockPos().toShortString(), facing, typeName(type),
                    be.getClass().getName(), e.toString());
            return null;
        }
    }

    private static long chunkKey(BlockPos pos) {
        return ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
    }

    public static void purgeChunk(Level level, long chunkPos) {
        if (level == null || level.isClientSide) {
            return;
        }
        Map<Long, Map<Long, CapEntry[]>> dimCache = CACHE.get(level);
        if (dimCache != null) {
            Map<Long, CapEntry[]> removed = dimCache.remove(chunkPos);
            if (removed != null) {
                for (Long posKey : removed.keySet()) {
                    // R1：状态表与缓存同寿命，清缓存时一并清理，避免状态表随运行时长膨胀。
                    LAST_STATE.remove(posKey);
                    // R2：监听器与缓存同寿命——条目没了，监听器也随之释放
                    //（NeoForge 侧是 WeakReference，这里去掉强引用即可被 GC 回收）。
                    INVALIDATION_HOLDERS.remove(posKey);
                }
            }
            if (dimCache.isEmpty()) {
                CACHE.remove(level, dimCache);
            }
        }
    }

    public static void purgeAround(Level level, BlockPos pos) {
        if (level == null || level.isClientSide) {
            return;
        }
        long chunk = chunkKey(pos);
        purgeChunk(level, chunk);
        for (Direction dir : Direction.values()) {
            long neighbor = chunkKey(pos.relative(dir));
            if (neighbor != chunk) {
                purgeChunk(level, neighbor);
            }
        }
    }

    public static void unloadLevel(Level level) {
        Map<Long, Map<Long, CapEntry[]>> removed = CACHE.remove(level);
        if (removed != null) {
            for (Map<Long, CapEntry[]> chunkCache : removed.values()) {
                for (Long posKey : chunkCache.keySet()) {
                    LAST_STATE.remove(posKey);
                    INVALIDATION_HOLDERS.remove(posKey); // R2：监听器强引用同步释放
                }
            }
        }
    }

    /**
     * R5：{@code NO_CAP} 条目的重探间隔（tick）。
     * <p>
     * 背景：{@code NO_CAP} 在 BE 实例不变时会一直命中——若首次查询时能力尚未就绪
     * （Mek 多方块未成形 / AE2 网络未激活 / 机器刚放置），该位置会一直不可传输，
     * 直到下次 {@link #purgeAround}（结构变更）或 R2 的失效通知。
     * <p>
     * 折衷：保留 NO_CAP 缓存（避免每 pass 重探），但超过本间隔后允许重探一次——
     * 兼顾性能与「能力恢复可被发现」。200 tick = 10 秒。
     */
    private static final long NO_CAP_RETRY_TICKS = 200L;

    private record CapEntry(BlockEntity be, Object handler, long resolvedAt) {
    }
}
