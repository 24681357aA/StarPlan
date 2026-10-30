package com.tqls.starplan.generallogistics.blocks;

import com.tqls.starplan.generallogistics.blocks.tileentity.PipeTileEntity;
import com.tqls.starplan.generallogistics.helpers.Pair;
import com.tqls.starplan.generallogistics.helpers.Triple;
import com.tqls.starplan.generallogistics.logic.PipeTransferHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

public abstract class PipeBlock extends Block implements SimpleWaterloggedBlock, EntityBlock {
    public static final BooleanProperty DOWN = BooleanProperty.create("down");
    public static final BooleanProperty UP = BooleanProperty.create("up");
    public static final BooleanProperty NORTH = BooleanProperty.create("north");
    public static final BooleanProperty SOUTH = BooleanProperty.create("south");
    public static final BooleanProperty WEST = BooleanProperty.create("west");
    public static final BooleanProperty EAST = BooleanProperty.create("east");
    public static final BooleanProperty HAS_DATA = BooleanProperty.create("has_data");
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    public static final VoxelShape SHAPE_NORTH = Block.box(5.0D, 5.0D, 0.0D, 11.0D, 11.0D, 5.0D);
    public static final VoxelShape SHAPE_SOUTH = Block.box(5.0D, 5.0D, 11.0D, 11.0D, 11.0D, 16.0D);
    public static final VoxelShape SHAPE_EAST = Block.box(11.0D, 5.0D, 5.0D, 16.0D, 11.0D, 11.0D);
    public static final VoxelShape SHAPE_WEST = Block.box(0.0D, 5.0D, 5.0D, 5.0D, 11.0D, 11.0D);
    public static final VoxelShape SHAPE_UP = Block.box(5.0D, 11.0D, 5.0D, 11.0D, 16.0D, 11.0D);
    public static final VoxelShape SHAPE_DOWN = Block.box(5.0D, 0.0D, 5.0D, 11.0D, 5.0D, 11.0D);
    public static final VoxelShape SHAPE_CORE = Block.box(5.0D, 5.0D, 5.0D, 11.0D, 11.0D, 11.0D);
    public static final VoxelShape SHAPE_EXTRACT_NORTH = Shapes.or(SHAPE_NORTH, Block.box(4.0D, 4.0D, 0.0D, 12.0D, 12.0D, 2.0D));
    public static final VoxelShape SHAPE_EXTRACT_SOUTH = Shapes.or(SHAPE_SOUTH, Block.box(4.0D, 4.0D, 14.0D, 12.0D, 12.0D, 16.0D));
    public static final VoxelShape SHAPE_EXTRACT_EAST = Shapes.or(SHAPE_EAST, Block.box(14.0D, 4.0D, 4.0D, 16.0D, 12.0D, 12.0D));
    public static final VoxelShape SHAPE_EXTRACT_WEST = Shapes.or(SHAPE_WEST, Block.box(0.0D, 4.0D, 4.0D, 2.0D, 12.0D, 12.0D));
    public static final VoxelShape SHAPE_EXTRACT_UP = Shapes.or(SHAPE_UP, Block.box(4.0D, 14.0D, 4.0D, 12.0D, 16.0D, 12.0D));
    public static final VoxelShape SHAPE_EXTRACT_DOWN = Shapes.or(SHAPE_DOWN, Block.box(4.0D, 0.0D, 4.0D, 12.0D, 2.0D, 12.0D));

    private static final List<Triple<?,?,?>> SHAPES = Arrays.asList(
            new Triple<>(SHAPE_NORTH, NORTH, Direction.NORTH),
            new Triple<>(SHAPE_SOUTH, SOUTH, Direction.SOUTH),
            new Triple<>(SHAPE_WEST, WEST, Direction.WEST),
            new Triple<>(SHAPE_EAST, EAST, Direction.EAST),
            new Triple<>(SHAPE_UP, UP, Direction.UP),
            new Triple<>(SHAPE_DOWN, DOWN, Direction.DOWN)
    );

    private static final List<Pair<?,?>> EXTRACT_SHAPES = Arrays.asList(
            new Pair<>(SHAPE_EXTRACT_NORTH, Direction.NORTH),
            new Pair<>(SHAPE_EXTRACT_SOUTH, Direction.SOUTH),
            new Pair<>(SHAPE_EXTRACT_WEST, Direction.WEST),
            new Pair<>(SHAPE_EXTRACT_EAST, Direction.EAST),
            new Pair<>(SHAPE_EXTRACT_UP, Direction.UP),
            new Pair<>(SHAPE_EXTRACT_DOWN, Direction.DOWN)
    );

    protected PipeBlock() {
        super(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(0.5F).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(UP, false).setValue(DOWN, false)
                .setValue(NORTH, false).setValue(SOUTH, false)
                .setValue(EAST, false).setValue(WEST, false)
                .setValue(HAS_DATA, false).setValue(WATERLOGGED, false));
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, @NotNull BlockState state, @NotNull BlockEntityType<T> type) {
        return level.isClientSide ? null : (lvl, pos, st, be) -> {
            if (be instanceof PipeTileEntity) {
                ((PipeTileEntity) be).serverTick(lvl, pos, st);
            }
        };
    }

    // 步骤 1.5：删除三处死方法（原 use / 侧激活 / 强制侧激活）——
    // 1.21.1 的交互 API 是 useWithoutItem/useItemOn，这三个方法无 @Override、无调用者
    // （旧 onPipeClick 里对"强制侧激活"空壳的调用点已在步骤 1.2 重写中移除）。

    public InteractionResult onWrenchClicked(BlockState state, Level worldIn, BlockPos pos, Player player, InteractionHand handIn, BlockHitResult hit, Direction side) {
        boolean sneak = player.isShiftKeyDown();
        if (side != null) {
            if (worldIn.getBlockState(pos.relative(side)).getBlock() != this) {
                if (!sneak) return InteractionResult.PASS;
                boolean extracting = isExtracting(worldIn, pos, side);
                if (extracting) {
                    setExtracting(worldIn, pos, side, false);
                    setDisconnected(worldIn, pos, side, true);
                } else {
                    setExtracting(worldIn, pos, side, true);
                    setDisconnected(worldIn, pos, side, false);
                }
            } else if (sneak) {
                setDisconnected(worldIn, pos, side, true);
            } else {
                setDisconnected(worldIn, pos, side, !isDisconnected(worldIn, pos, side));
            }
        } else {
            if (!sneak) return InteractionResult.PASS;
            side = hit.getDirection();
            if (worldIn.getBlockState(pos.relative(side)).getBlock() != this) {
                setExtracting(worldIn, pos, side, false);
                if (isAbleToConnect(worldIn, pos, side)) {
                    setDisconnected(worldIn, pos, side, false);
                }
            } else {
                // 步骤 1.6 后 setDisconnected 自身已镜像对侧（原 1.20.1 这里还要额外
                // setDisconnected(pos.relative(side), opposite, false)，现已冗余，去重以免双份刷块）。
                setDisconnected(worldIn, pos, side, false);
            }
        }
        PipeTileEntity.markPipesDirty(worldIn, pos);
        return InteractionResult.SUCCESS;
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

    public boolean isExtracting(LevelAccessor world, BlockPos pos, Direction side) {
        PipeTileEntity pipe = getTileEntity(world, pos);
        return pipe != null && pipe.isExtracting(side);
    }

    public boolean isDisconnected(LevelAccessor world, BlockPos pos, Direction side) {
        PipeTileEntity pipe = getTileEntity(world, pos);
        return pipe != null && pipe.isDisconnected(side);
    }

    public void setHasData(Level world, BlockPos pos, boolean hasData) {
        BlockState blockState = world.getBlockState(pos);
        world.setBlockAndUpdate(pos, blockState.setValue(HAS_DATA, hasData));
        PipeTransferHandler.bumpStructure(world, pos);
    }

    public void setExtracting(Level world, BlockPos pos, Direction side, boolean extracting) {
        PipeTileEntity pipe = getTileEntity(world, pos);
        if (pipe == null) {
            if (extracting) {
                setHasData(world, pos, true);
                pipe = getTileEntity(world, pos);
                if (pipe != null) pipe.setExtracting(side, extracting);
            }
        } else {
            pipe.setExtracting(side, extracting);
            // 步骤 1.3（X4①）：TE 字段变化立即下发客户端 BE 数据（extractingSides 进 getUpdateTag），
            // 不再依赖区块整包/重进存档才可见。
            pipe.syncData();
            if (!pipe.hasReasonToStay()) setHasData(world, pos, false);
        }
        // 步骤 1.3（X4①/X27）：删除旧"取反再取反"双写（3~5 次 setBlockAndUpdate + 双倍邻居刷新）。
        // 抽取面状态的真相源在 TE（extractingSides），连接位属性本身不因开关抽取面而改变
        // （vanilla StateHolder#setValue 值相同直接返回 this，setBlockAndUpdate 会因等值提前返回、
        // 既不刷新也不发 BE 包），因此这里不再写属性，改为 sendBlockUpdated 把位置标脏：
        // 它触发客户端方块刷新 + TE 的 getUpdateTag 数据包下发，客户端 extractingSides 即刻翻转。
        BlockState blockState = world.getBlockState(pos);
        world.sendBlockUpdated(pos, blockState, blockState, Block.UPDATE_CLIENTS);
        PipeTransferHandler.bumpStructure(world, pos);
    }

    public void setDisconnected(Level world, BlockPos pos, Direction side, boolean disconnected) {
        setDisconnectedSingle(world, pos, side, disconnected);
        // 步骤 1.6（X7②）：双侧断开——邻居也是同类管道时，同步置/清对侧断开位，
        // 使 discover() 对该边的双向连接位都断（旧实现只断本侧，邻居那条边仍在，
        // 有环路时"切断"不断网；恢复同理双侧同清，对齐 onWrenchClicked:141 的既有写法）。
        if (world.getBlockState(pos.relative(side)).getBlock() == this) {
            setDisconnectedSingle(world, pos.relative(side), side.getOpposite(), disconnected);
        }
        PipeTransferHandler.bumpStructure(world, pos);
    }

    /** 单侧断开（不镜像对侧）；由 {@link #setDisconnected} 负责双侧语义与结构失效。 */
    private void setDisconnectedSingle(Level world, BlockPos pos, Direction side, boolean disconnected) {
        PipeTileEntity pipe = getTileEntity(world, pos);
        if (pipe == null) {
            if (disconnected) {
                setHasData(world, pos, true);
                pipe = getTileEntity(world, pos);
                if (pipe != null) {
                    pipe.setDisconnected(side, disconnected);
                    world.setBlockAndUpdate(pos, world.getBlockState(pos).setValue(getProperty(side), false));
                }
            }
        } else {
            pipe.setDisconnected(side, disconnected);
            // 步骤 1.3（X4①）：断开面状态同样立即同步客户端（disconnectedSides 进 getUpdateTag）。
            pipe.syncData();
            if (!pipe.hasReasonToStay()) setHasData(world, pos, false);
            world.setBlockAndUpdate(pos, world.getBlockState(pos).setValue(getProperty(side), !disconnected));
        }
        world.sendBlockUpdated(pos, world.getBlockState(pos), world.getBlockState(pos), Block.UPDATE_CLIENTS);
    }

    @Nullable
    public PipeTileEntity getTileEntity(LevelAccessor world, BlockPos pos) {
        BlockEntity te = world.getBlockEntity(pos);
        return te instanceof PipeTileEntity ? (PipeTileEntity) te : null;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return getState(context.getLevel(), context.getClickedPos(), null);
    }

    private BlockState getState(Level world, BlockPos pos, @Nullable BlockState oldState) {
        FluidState fluidState = world.getFluidState(pos);
        boolean hasData = oldState != null && oldState.getBlock() == this && oldState.getValue(HAS_DATA);
        return this.defaultBlockState()
                .setValue(UP, isConnected(world, pos, Direction.UP))
                .setValue(DOWN, isConnected(world, pos, Direction.DOWN))
                .setValue(NORTH, isConnected(world, pos, Direction.NORTH))
                .setValue(SOUTH, isConnected(world, pos, Direction.SOUTH))
                .setValue(EAST, isConnected(world, pos, Direction.EAST))
                .setValue(WEST, isConnected(world, pos, Direction.WEST))
                .setValue(HAS_DATA, hasData)
                .setValue(WATERLOGGED, fluidState.is(FluidTags.WATER) && fluidState.getAmount() == 8);
    }

    public boolean isConnected(LevelAccessor world, BlockPos pos, Direction facing) {
        PipeTileEntity pipe = getTileEntity(world, pos);
        PipeTileEntity other = getTileEntity(world, pos.relative(facing));
        if (!isAbleToConnect(world, pos, facing)) return false;
        boolean canSelfConnect = pipe == null || !pipe.isDisconnected(facing);
        if (!canSelfConnect) return false;
        return other == null || !other.isDisconnected(facing.getOpposite());
    }

    public boolean isAbleToConnect(LevelAccessor world, BlockPos pos, Direction facing) {
        return isPipe(world, pos, facing) || canConnectTo(world, pos, facing);
    }

    public abstract boolean canConnectTo(LevelAccessor var1, BlockPos var2, Direction var3);

    public abstract boolean isPipe(LevelAccessor var1, BlockPos var2, Direction var3);

    @Override
    public @NotNull BlockState updateShape(BlockState stateIn, @NotNull Direction facing, @NotNull BlockState facingState, @NotNull LevelAccessor worldIn, @NotNull BlockPos currentPos, @NotNull BlockPos facingPos) {
        if (stateIn.getValue(WATERLOGGED)) {
            worldIn.scheduleTick(currentPos, Fluids.WATER, Fluids.WATER.getTickDelay(worldIn));
        }
        return super.updateShape(stateIn, facing, facingState, worldIn, currentPos, facingPos);
    }

    @Override
    public void neighborChanged(@NotNull BlockState state, @NotNull Level world, @NotNull BlockPos pos, @NotNull Block block, @NotNull BlockPos pos1, boolean b) {
        super.neighborChanged(state, world, pos, block, pos1, b);
        BlockState newState = getState(world, pos, state);
        boolean changed = !state.getProperties().stream().allMatch(p -> state.getValue(p).equals(newState.getValue(p)));
        if (changed) {
            world.setBlockAndUpdate(pos, newState);
            PipeTileEntity.markPipesDirty(world, pos);
            PipeTransferHandler.bumpStructure(world, pos);
        } else {
            if (block instanceof PipeBlock) {
                PipeTransferHandler.bumpStructure(world, pos);
            }
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(UP, DOWN, NORTH, SOUTH, EAST, WEST, HAS_DATA, WATERLOGGED);
    }

    public VoxelShape getShape(BlockGetter blockReader, BlockPos pos, BlockState state, boolean advanced) {
        PipeTileEntity pipe = null;
        if (advanced && blockReader instanceof LevelAccessor) {
            pipe = getTileEntity((LevelAccessor) blockReader, pos);
        }
        VoxelShape shape = SHAPE_CORE;
        if (state.getValue(UP)) shape = pipe != null && pipe.isExtracting(Direction.UP) ? Shapes.or(shape, SHAPE_EXTRACT_UP) : Shapes.or(shape, SHAPE_UP);
        if (state.getValue(DOWN)) shape = pipe != null && pipe.isExtracting(Direction.DOWN) ? Shapes.or(shape, SHAPE_EXTRACT_DOWN) : Shapes.or(shape, SHAPE_DOWN);
        if (state.getValue(SOUTH)) shape = pipe != null && pipe.isExtracting(Direction.SOUTH) ? Shapes.or(shape, SHAPE_EXTRACT_SOUTH) : Shapes.or(shape, SHAPE_SOUTH);
        if (state.getValue(NORTH)) shape = pipe != null && pipe.isExtracting(Direction.NORTH) ? Shapes.or(shape, SHAPE_EXTRACT_NORTH) : Shapes.or(shape, SHAPE_NORTH);
        if (state.getValue(EAST)) shape = pipe != null && pipe.isExtracting(Direction.EAST) ? Shapes.or(shape, SHAPE_EXTRACT_EAST) : Shapes.or(shape, SHAPE_EAST);
        if (state.getValue(WEST)) shape = pipe != null && pipe.isExtracting(Direction.WEST) ? Shapes.or(shape, SHAPE_EXTRACT_WEST) : Shapes.or(shape, SHAPE_WEST);
        return shape;
    }

    @Override
    public @NotNull VoxelShape getShape(@NotNull BlockState state, @NotNull BlockGetter worldIn, @NotNull BlockPos pos, @NotNull CollisionContext context) {
        if (context instanceof EntityCollisionContext) {
            Entity entity = ((EntityCollisionContext) context).getEntity();
            if (entity instanceof Player player) {
                if (!player.level().isClientSide) {
                    return getShape(worldIn, pos, state, true);
                }
                return getSelectionShape(state, worldIn, pos, player);
            }
        }
        return getShape(worldIn, pos, state, true);
    }

    public VoxelShape getSelectionShape(BlockState state, BlockGetter world, BlockPos pos, Player player) {
        Pair<Direction, VoxelShape> selection = getSelection(state, world, pos, player);
        if (selection.key() == null) return getShape(world, pos, state, true);
        Direction dir = selection.key();
        VoxelShape shape = selection.value();
        return world.getBlockState(pos.relative(dir)).getBlock() == this ? getShape(world, pos, state, true) : shape;
    }

    public Pair<Direction, VoxelShape> getSelection(BlockState state, BlockGetter blockReader, BlockPos pos, Player player) {
        Vec3 start = player.getEyePosition(1.0F);
        Vec3 end = start.add(player.getLookAngle().normalize().scale(getBlockReachDistance(player)));
        Direction direction = null;
        VoxelShape selection = null;
        double shortest = Double.MAX_VALUE;
        double d = checkShape(state, blockReader, pos, start, end, SHAPE_CORE, null);
        if (d < shortest) shortest = d;
        if (!(blockReader instanceof LevelAccessor)) return new Pair<>(direction, selection);
        PipeTileEntity pipe = getTileEntity((LevelAccessor) blockReader, pos);
        for (int i = 0; i < Direction.values().length; i++) {
            Pair<?, ?> extract = EXTRACT_SHAPES.get(i);
            Triple<?, ?, ?> shape = SHAPES.get(i);
            if (pipe != null && pipe.isExtracting((Direction) extract.value())) {
                d = checkShape(state, blockReader, pos, start, end, (VoxelShape) extract.key(), pipe, (Direction) extract.value());
                if (d < shortest) { shortest = d; direction = (Direction) extract.value(); selection = (VoxelShape) extract.key(); }
            } else {
                d = checkShape(state, blockReader, pos, start, end, (VoxelShape) shape.value1(), (BooleanProperty) shape.value2());
                if (d < shortest) { shortest = d; direction = (Direction) shape.value3(); selection = (VoxelShape) shape.value1(); }
            }
        }
        return new Pair<>(direction, selection);
    }

    public float getBlockReachDistance(Player player) {
        return (float) player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.BLOCK_INTERACTION_RANGE);
    }

    private double checkShape(BlockState state, BlockGetter world, BlockPos pos, Vec3 start, Vec3 end, VoxelShape shape, @Nullable BooleanProperty direction) {
        if (direction != null && !state.getValue(direction)) return Double.MAX_VALUE;
        BlockHitResult result = world.clipWithInteractionOverride(start, end, pos, shape, state);
        return result == null ? Double.MAX_VALUE : result.getLocation().distanceTo(start);
    }

    private double checkShape(BlockState state, BlockGetter world, BlockPos pos, Vec3 start, Vec3 end, VoxelShape shape, @Nullable PipeTileEntity pipe, Direction side) {
        if (pipe != null && !pipe.isExtracting(side)) return Double.MAX_VALUE;
        BlockHitResult result = world.clipWithInteractionOverride(start, end, pos, shape, state);
        return result == null ? Double.MAX_VALUE : result.getLocation().distanceTo(start);
    }

    @Override
    public void onRemove(BlockState state, @NotNull Level level, @NotNull BlockPos pos, BlockState newState, boolean isMoving) {
        PipeTransferHandler.bumpStructure(level, pos);
        if (state.is(newState.getBlock())) {
            if (!newState.getValue(HAS_DATA)) level.removeBlockEntity(pos);
        } else {
            super.onRemove(state, level, pos, newState, isMoving);
        }
    }

    @Override
    public void onPlace(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos, @NotNull BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        PipeTransferHandler.bumpStructure(level, pos);
    }

    @Override
    public @NotNull VoxelShape getOcclusionShape(@NotNull BlockState state, @NotNull BlockGetter worldIn, @NotNull BlockPos pos) { return getShape(worldIn, pos, state, false); }

    @Override
    public @NotNull VoxelShape getVisualShape(@NotNull BlockState state, @NotNull BlockGetter reader, @NotNull BlockPos pos, @NotNull CollisionContext context) { return getShape(reader, pos, state, false); }

    @Override
    public @NotNull VoxelShape getCollisionShape(@NotNull BlockState state, @NotNull BlockGetter worldIn, @NotNull BlockPos pos, @NotNull CollisionContext context) { return getShape(worldIn, pos, state, false); }

    @Override
    public @NotNull VoxelShape getBlockSupportShape(@NotNull BlockState state, @NotNull BlockGetter reader, @NotNull BlockPos pos) { return getShape(reader, pos, state, false); }

    @Override
    public @NotNull VoxelShape getInteractionShape(@NotNull BlockState state, @NotNull BlockGetter worldIn, @NotNull BlockPos pos) { return getShape(worldIn, pos, state, false); }

    @Override
    public @NotNull FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    public @NotNull RenderShape getRenderShape(@NotNull BlockState state) { return RenderShape.MODEL; }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(@NotNull BlockPos pos, BlockState state) {
        return state.getValue(HAS_DATA) ? createTileEntity(pos, state) : null;
    }

    abstract BlockEntity createTileEntity(BlockPos var1, BlockState var2);
}
