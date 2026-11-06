package com.tqls.starplan.generallogistics.logic;

import com.tqls.starplan.generallogistics.utils.GasUtils;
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
            return entry.handler() == NO_CAP ? null : entry.handler();
        }
        Object value = resolve(level, be, facing, type);
        faces[slot] = new CapEntry(be, value == null ? NO_CAP : value);
        return value;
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
            dimCache.remove(chunkPos);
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
        CACHE.remove(level);
    }

    private record CapEntry(BlockEntity be, Object handler) {
    }
}
