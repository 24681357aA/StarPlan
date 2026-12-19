package com.tqls.starplan.ae2ltoverlimit.block;

import com.tqls.starplan.ae2ltoverlimit.registry.ModBlocks;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.PushReaction;

/**
 * 超限水晶母岩 —— 复刻 AE2LT 的 BuddingOverloadCrystalBlock 生长/退化逻辑：
 * randomTick 1/5 概率尝试生长（随机 6 方向：空气/满水→小型芽→中型芽→大型芽→簇）；
 * 每次成功生长后 1/12 概率退化：无瑕不衰，有瑕→开裂→损坏→超限水晶块。
 */
public class OverlimitBuddingCrystalBlock extends Block {
    public static final int GROWTH_CHANCE = 5;
    public static final int DECAY_CHANCE = 12;
    private static final Direction[] DIRECTIONS = Direction.values();

    public OverlimitBuddingCrystalBlock(Properties properties) {
        super(properties);
    }

    @Override
    public PushReaction getPistonPushReaction(BlockState state) {
        return PushReaction.DESTROY;
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource randomSource) {
        if (randomSource.nextInt(GROWTH_CHANCE) != 0) {
            return;
        }

        Direction direction = Util.getRandom(DIRECTIONS, randomSource);
        BlockPos targetPos = pos.relative(direction);
        BlockState targetState = level.getBlockState(targetPos);
        Block newCluster = null;
        if (canClusterGrowAtState(targetState)) {
            newCluster = ModBlocks.SMALL_OVERLIMIT_CRYSTAL_BUD.get();
        } else if (targetState.is(ModBlocks.SMALL_OVERLIMIT_CRYSTAL_BUD.get())
                && targetState.getValue(BlockStateProperties.FACING) == direction) {
            newCluster = ModBlocks.MEDIUM_OVERLIMIT_CRYSTAL_BUD.get();
        } else if (targetState.is(ModBlocks.MEDIUM_OVERLIMIT_CRYSTAL_BUD.get())
                && targetState.getValue(BlockStateProperties.FACING) == direction) {
            newCluster = ModBlocks.LARGE_OVERLIMIT_CRYSTAL_BUD.get();
        } else if (targetState.is(ModBlocks.LARGE_OVERLIMIT_CRYSTAL_BUD.get())
                && targetState.getValue(BlockStateProperties.FACING) == direction) {
            newCluster = ModBlocks.OVERLIMIT_CRYSTAL_CLUSTER.get();
        }

        if (newCluster == null) {
            return;
        }

        BlockState newClusterState = newCluster.defaultBlockState()
                .setValue(BlockStateProperties.FACING, direction)
                .setValue(BlockStateProperties.WATERLOGGED, targetState.getFluidState().getType() == Fluids.WATER);
        level.setBlockAndUpdate(targetPos, newClusterState);

        // 无瑕母岩永不退化
        if (this == ModBlocks.FLAWLESS_BUDDING_OVERLIMIT_CRYSTAL.get() || randomSource.nextInt(DECAY_CHANCE) != 0) {
            return;
        }
        Block newBlock;
        if (this == ModBlocks.FLAWED_BUDDING_OVERLIMIT_CRYSTAL.get()) {
            newBlock = ModBlocks.CRACKED_BUDDING_OVERLIMIT_CRYSTAL.get();
        } else if (this == ModBlocks.CRACKED_BUDDING_OVERLIMIT_CRYSTAL.get()) {
            newBlock = ModBlocks.DAMAGED_BUDDING_OVERLIMIT_CRYSTAL.get();
        } else if (this == ModBlocks.DAMAGED_BUDDING_OVERLIMIT_CRYSTAL.get()) {
            newBlock = ModBlocks.OVERLIMIT_CRYSTAL_BLOCK.get();
        } else {
            throw new IllegalStateException("Unexpected block: " + this);
        }
        level.setBlockAndUpdate(pos, newBlock.defaultBlockState());
    }

    public static boolean canClusterGrowAtState(BlockState state) {
        return state.isAir() || state.is(Blocks.WATER) && state.getFluidState().getAmount() == 8;
    }
}
