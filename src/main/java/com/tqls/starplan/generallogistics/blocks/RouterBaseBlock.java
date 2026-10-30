package com.tqls.starplan.generallogistics.blocks;

import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public abstract class RouterBaseBlock extends Block implements SimpleWaterloggedBlock, EntityBlock {
    // 步骤 3.1（C 方案）：删除 6 个零消费者 conns 布尔（UP/DOWN/NORTH/SOUTH/WEST/EAST）。
    // 逻辑侧 RouterNetwork 不读连接位（connectsTo 走 BFS 实时探测）；渲染侧 4 个
    // blockstate JSON 只有 blocked_* / machine_* part。每方块状态从 2^19 降至 2^13=8192，
    // 3 个继承方块合计 24,576。1.0.3 发布后本方块态 schema 冻结（§4.3.6）。
    public static final BooleanProperty BLOCKED_DOWN = BooleanProperty.create("blocked_down");
    public static final BooleanProperty BLOCKED_UP = BooleanProperty.create("blocked_up");
    public static final BooleanProperty BLOCKED_NORTH = BooleanProperty.create("blocked_north");
    public static final BooleanProperty BLOCKED_SOUTH = BooleanProperty.create("blocked_south");
    public static final BooleanProperty BLOCKED_WEST = BooleanProperty.create("blocked_west");
    public static final BooleanProperty BLOCKED_EAST = BooleanProperty.create("blocked_east");
    public static final BooleanProperty MACHINE_DOWN = BooleanProperty.create("machine_down");
    public static final BooleanProperty MACHINE_UP = BooleanProperty.create("machine_up");
    public static final BooleanProperty MACHINE_NORTH = BooleanProperty.create("machine_north");
    public static final BooleanProperty MACHINE_SOUTH = BooleanProperty.create("machine_south");
    public static final BooleanProperty MACHINE_WEST = BooleanProperty.create("machine_west");
    public static final BooleanProperty MACHINE_EAST = BooleanProperty.create("machine_east");
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    protected RouterBaseBlock() {
        super(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(0.5F).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(BLOCKED_UP, false).setValue(BLOCKED_DOWN, false)
                .setValue(BLOCKED_NORTH, false).setValue(BLOCKED_SOUTH, false)
                .setValue(BLOCKED_EAST, false).setValue(BLOCKED_WEST, false)
                .setValue(MACHINE_UP, false).setValue(MACHINE_DOWN, false)
                .setValue(MACHINE_NORTH, false).setValue(MACHINE_SOUTH, false)
                .setValue(MACHINE_EAST, false).setValue(MACHINE_WEST, false)
                .setValue(WATERLOGGED, false));
    }

    public abstract boolean isMachineConnected(BlockState state, LevelAccessor world, BlockPos pos, Direction side);

    @Nullable
    public abstract BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state);

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(@NotNull Level level, @NotNull BlockState state, @NotNull BlockEntityType<T> type) {
        return null;
    }

    public BooleanProperty getBlockedProperty(Direction side) {
        return switch (side) {
            case NORTH -> BLOCKED_NORTH;
            case SOUTH -> BLOCKED_SOUTH;
            case EAST -> BLOCKED_EAST;
            case WEST -> BLOCKED_WEST;
            case UP -> BLOCKED_UP;
            default -> BLOCKED_DOWN;
        };
    }

    public BooleanProperty getMachineProperty(Direction side) {
        return switch (side) {
            case NORTH -> MACHINE_NORTH;
            case SOUTH -> MACHINE_SOUTH;
            case EAST -> MACHINE_EAST;
            case WEST -> MACHINE_WEST;
            case UP -> MACHINE_UP;
            default -> MACHINE_DOWN;
        };
    }

    public boolean isBlocked(BlockState state, Direction side) {
        return state.getValue(getBlockedProperty(side));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return refreshState(context.getLevel(), context.getClickedPos(), null);
    }

    public BlockState refreshState(LevelAccessor world, BlockPos pos, @Nullable BlockState oldState) {
        return getState(world, pos, oldState);
    }

    private BlockState getState(LevelAccessor world, BlockPos pos, @Nullable BlockState oldState) {
        boolean blockedUp = false, blockedDown = false, blockedNorth = false, blockedSouth = false, blockedEast = false, blockedWest = false;
        if (oldState != null && oldState.getBlock() instanceof RouterBaseBlock) {
            blockedUp = oldState.getValue(BLOCKED_UP);
            blockedDown = oldState.getValue(BLOCKED_DOWN);
            blockedNorth = oldState.getValue(BLOCKED_NORTH);
            blockedSouth = oldState.getValue(BLOCKED_SOUTH);
            blockedEast = oldState.getValue(BLOCKED_EAST);
            blockedWest = oldState.getValue(BLOCKED_WEST);
        }
        FluidState fluidState = world.getFluidState(pos);
        boolean serverSide = !world.isClientSide();
        BlockState base = this.defaultBlockState()
                .setValue(BLOCKED_UP, blockedUp).setValue(BLOCKED_DOWN, blockedDown)
                .setValue(BLOCKED_NORTH, blockedNorth).setValue(BLOCKED_SOUTH, blockedSouth)
                .setValue(BLOCKED_EAST, blockedEast).setValue(BLOCKED_WEST, blockedWest)
                .setValue(WATERLOGGED, fluidState.is(FluidTags.WATER) && fluidState.getAmount() == 8);
        return base
                .setValue(MACHINE_UP, serverSide ? isMachineConnected(base, world, pos, Direction.UP) : keepMachine(oldState, MACHINE_UP))
                .setValue(MACHINE_DOWN, serverSide ? isMachineConnected(base, world, pos, Direction.DOWN) : keepMachine(oldState, MACHINE_DOWN))
                .setValue(MACHINE_NORTH, serverSide ? isMachineConnected(base, world, pos, Direction.NORTH) : keepMachine(oldState, MACHINE_NORTH))
                .setValue(MACHINE_SOUTH, serverSide ? isMachineConnected(base, world, pos, Direction.SOUTH) : keepMachine(oldState, MACHINE_SOUTH))
                .setValue(MACHINE_EAST, serverSide ? isMachineConnected(base, world, pos, Direction.EAST) : keepMachine(oldState, MACHINE_EAST))
                .setValue(MACHINE_WEST, serverSide ? isMachineConnected(base, world, pos, Direction.WEST) : keepMachine(oldState, MACHINE_WEST));
    }

    @Override
    public @NotNull BlockState updateShape(BlockState state, @NotNull Direction facing, @NotNull BlockState facingState, @NotNull LevelAccessor world, @NotNull BlockPos pos, @NotNull BlockPos facingPos) {
        if (state.getValue(WATERLOGGED)) {
            world.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(world));
        }
        // 步骤 3.1：conns 位已删——连接边由 RouterNetwork BFS 实时判定，不再落方块属性。
        if (!world.isClientSide()) {
            BlockState newState = state.setValue(getMachineProperty(facing), isMachineConnected(state, world, pos, facing));
            return newState;
        }
        return state;
    }

    @Override
    public void neighborChanged(@NotNull BlockState state, @NotNull Level world, @NotNull BlockPos pos, @NotNull Block block, @NotNull BlockPos fromPos, boolean isMoving) {
        super.neighborChanged(state, world, pos, block, fromPos, isMoving);
        // 步骤 4.7（X19）：machine 位刷新合并到 tick 末——旧版每个邻居更新都立即
        // 全态重算 + setBlockAndUpdate（一次爆炸/机器摆放触发 N 次重算 + N 次客户端同步）。
        // 改为 scheduleTick(1) + hasScheduledTick 去重：同一 tick 内 N 次更新合并成
        // tick 末 1 次重算。machine_* 位仅供客户端渲染模型，1 tick 延迟无功能影响
        // （RouterNetwork 机器发现走实时 BFS，不读这些位）。
        if (!world.isClientSide && !world.getBlockTicks().hasScheduledTick(pos, this)) {
            world.scheduleTick(pos, this, 1);
        }
    }

    /** 步骤 4.7（X19）：tick 末合并重算 machine 位（单次 setBlockAndUpdate）。 */
    @Override
    protected void tick(@NotNull BlockState state, @NotNull ServerLevel level, @NotNull BlockPos pos, @NotNull net.minecraft.util.RandomSource random) {
        BlockState newState = getState(level, pos, state);
        if (newState != state) {
            level.setBlockAndUpdate(pos, newState);
            invalidateRouterCache(level, pos);
        }
    }

    @Override
    public void onPlace(@NotNull BlockState state, @NotNull Level world, @NotNull BlockPos pos, @NotNull BlockState oldState, boolean isMoving) {
        super.onPlace(state, world, pos, oldState, isMoving);
        invalidateRouterCache(world, pos);
    }

    @Override
    public void onRemove(@NotNull BlockState state, @NotNull Level world, @NotNull BlockPos pos, @NotNull BlockState newState, boolean isMoving) {
        super.onRemove(state, world, pos, newState, isMoving);
        if (!state.is(newState.getBlock())) {
            invalidateRouterCache(world, pos);
        }
    }

    protected void toggleBlocked(Level world, BlockPos pos, BlockState state, Direction side) {
        // 步骤 4.7（X19，双写合一）：旧版两次 setBlockAndUpdate（先 blocked 位、
        // 再整态重算）——同一 tick 两次客户端同步 + 两次邻居形状更新。合一为一次：
        // 先在内存里算好最终态（保留旧 blocked 位再翻转），单次落盘。
        BlockState flipped = state.setValue(getBlockedProperty(side), !isBlocked(state, side));
        BlockState finalState = getState(world, pos, flipped);
        if (finalState != state) {
            world.setBlockAndUpdate(pos, finalState);
        }
        BlockPos neighbor = pos.relative(side);
        BlockState neighborState = world.getBlockState(neighbor);
        if (neighborState.getBlock() instanceof RouterBaseBlock) {
            world.setBlockAndUpdate(neighbor, getState(world, neighbor, neighborState));
        }
        invalidateRouterCache(world, pos);
    }

    private void invalidateRouterCache(Level world, BlockPos pos) {
        RouterNetwork.invalidateGroupCaches(world, pos);
    }

    protected static boolean keepMachine(@Nullable BlockState oldState, BooleanProperty property) {
        return oldState != null && oldState.getBlock() instanceof RouterBaseBlock && oldState.getValue(property);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BLOCKED_UP, BLOCKED_DOWN, BLOCKED_NORTH, BLOCKED_SOUTH, BLOCKED_EAST, BLOCKED_WEST,
                MACHINE_UP, MACHINE_DOWN, MACHINE_NORTH, MACHINE_SOUTH, MACHINE_EAST, MACHINE_WEST,
                WATERLOGGED);
    }

    @Override
    public @NotNull FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }
}
