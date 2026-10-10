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

public final class CapabilityCache {
    public static final int TYPE_ITEM = 0;
    public static final int TYPE_FLUID = 1;
    public static final int TYPE_CHEMICAL = 2;
    public static final int TYPE_ENERGY = 3;
    private static final int FACES = 6;
    private static final int TYPES = 4;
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

    public static Object chemical(Level level, BlockPos pos, Direction facing) {
        return get(level, pos, facing, TYPE_CHEMICAL);
    }

    public static IEnergyStorage energy(Level level, BlockPos pos, Direction facing) {
        return (IEnergyStorage) get(level, pos, facing, TYPE_ENERGY);
    }

    public static Object get(Level level, BlockPos pos, Direction facing, int type) {
        if (level == null || pos == null) return null;
        if (level.isClientSide || !level.isLoaded(pos)) return resolve(level, level.getBlockEntity(pos), facing, type);

        Map<Long, Map<Long, CapEntry[]>> dimensionCache = CACHE.computeIfAbsent(level, k -> new ConcurrentHashMap<>());
        long chunkKey = chunkKey(pos);
        Map<Long, CapEntry[]> chunkCache = dimensionCache.computeIfAbsent(chunkKey, k -> new ConcurrentHashMap<>());
        long posKey = pos.asLong();
        CapEntry[] faces = chunkCache.computeIfAbsent(posKey, k -> new CapEntry[FACES * TYPES]);

        int slot = (facing == null ? 0 : facing.get3DDataValue()) * TYPES + type;
        CapEntry entry = faces[slot];
        BlockEntity be = level.getBlockEntity(pos);
        if (entry != null && entry.be == be) {
            return entry.handler == NO_CAP ? null : entry.handler;
        } else {
            Object value = resolve(level, be, facing, type);
            faces[slot] = new CapEntry(be, value == null ? NO_CAP : value);
            return value;
        }
    }

    private static Object resolve(Level level, BlockEntity be, Direction facing, int type) {
        if (be == null) return null;
        try {
            BlockPos pos = be.getBlockPos();
            BlockState state = level.getBlockState(pos);
            return switch (type) {
                case TYPE_ITEM -> level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, be, facing);
                case TYPE_FLUID -> level.getCapability(Capabilities.FluidHandler.BLOCK, pos, state, be, facing);
                case TYPE_CHEMICAL -> GasUtils.resolveChemicalHandler(be, facing);
                case TYPE_ENERGY -> level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, state, be, facing);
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
        if (level == null || level.isClientSide) return;
        Map<Long, Map<Long, CapEntry[]>> dimensionCache = CACHE.get(level);
        if (dimensionCache != null) {
            dimensionCache.remove(chunkPos);
            if (dimensionCache.isEmpty()) {
                CACHE.remove(level, dimensionCache);
            }
        }
    }

    public static void purgeAround(Level level, BlockPos pos) {
        if (level == null || level.isClientSide) return;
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
