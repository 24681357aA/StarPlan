package com.tqls.starplan.generallogistics.blocks;

import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
    public static final BooleanProperty DOWN = BooleanProperty.create("down");
    public static final BooleanProperty UP = BooleanProperty.create("up");
    public static final BooleanProperty NORTH = BooleanProperty.create("north");
    public static final BooleanProperty SOUTH = BooleanProperty.create("south");
    public static final BooleanProperty WEST = BooleanProperty.create("west");
    public static final BooleanProperty EAST = BooleanProperty.create("east");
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
                .setValue(UP, false).setValue(DOWN, false)
                .setValue(NORTH, false).setValue(SOUTH, false)
                .setValue(EAST, false).setValue(WEST, false)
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

    public BooleanProperty getProperty(Direction side) {
        return switch (side) {
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            case WEST -> WEST;
            case UP -> UP;
            default -> DOWN;
        };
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

    public boolean isConnected(BlockState state, LevelAccessor world, BlockPos pos, Direction side) {
        if (isBlocked(state, side)) return false;
        BlockState neighbor = world.getBlockState(pos.relative(side));
        if (!(neighbor.getBlock() instanceof RouterBaseBlock)) return false;
        return !isBlocked(neighbor, side.getOpposite());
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
                .setValue(UP, isConnected(base, world, pos, Direction.UP))
                .setValue(DOWN, isConnected(base, world, pos, Direction.DOWN))
                .setValue(NORTH, isConnected(base, world, pos, Direction.NORTH))
                .setValue(SOUTH, isConnected(base, world, pos, Direction.SOUTH))
                .setValue(EAST, isConnected(base, world, pos, Direction.EAST))
                .setValue(WEST, isConnected(base, world, pos, Direction.WEST))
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
        BlockState newState = state.setValue(getProperty(facing), isConnected(state, world, pos, facing));
        if (!world.isClientSide()) {
            newState = newState.setValue(getMachineProperty(facing), isMachineConnected(state, world, pos, facing));
        }
        return newState;
    }

    @Override
    public void neighborChanged(@NotNull BlockState state, @NotNull Level world, @NotNull BlockPos pos, @NotNull Block block, @NotNull BlockPos fromPos, boolean isMoving) {
        super.neighborChanged(state, world, pos, block, fromPos, isMoving);
        BlockState newState = getState(world, pos, state);
        if (state != newState) {
            world.setBlockAndUpdate(pos, newState);
            invalidateRouterCache(world, pos);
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
        BlockState base = state.setValue(getBlockedProperty(side), !isBlocked(state, side));
        world.setBlockAndUpdate(pos, base);
        world.setBlockAndUpdate(pos, getState(world, pos, base));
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
        builder.add(UP, DOWN, NORTH, SOUTH, EAST, WEST,
                BLOCKED_UP, BLOCKED_DOWN, BLOCKED_NORTH, BLOCKED_SOUTH, BLOCKED_EAST, BLOCKED_WEST,
                MACHINE_UP, MACHINE_DOWN, MACHINE_NORTH, MACHINE_SOUTH, MACHINE_EAST, MACHINE_WEST,
                WATERLOGGED);
    }

    @Override
    public @NotNull FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }
}
