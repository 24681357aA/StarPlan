package com.tqls.starplan.generallogistics.blocks;

import com.tqls.starplan.generallogistics.blocks.tileentity.WirelessConnectorTileEntity;
import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import com.tqls.starplan.generallogistics.logic.RouterWirelessStorage;
import com.tqls.starplan.generallogistics.utils.GasUtils;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.Nullable;

/**
 * 无线连接器方块（S7，Q1 保留跨区）。把本方块按 {@code channel} 拉进同一组
 * （可跨维度）。GUI 在 P5 挂入；P0b 保留核心：实体创建 + 机器判定 + 频道 onPlace/onRemove。
 */
public class WirelessConnectorBlock extends RouterBaseBlock {
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WirelessConnectorTileEntity(pos, state);
    }

    @Override
    public boolean isMachineConnected(BlockState state, LevelAccessor world, BlockPos pos, Direction side) {
        if (isBlocked(state, side)) {
            return false;
        }
        BlockPos mpos = pos.relative(side);
        if (world.getBlockState(mpos).getBlock() instanceof RouterBaseBlock) {
            return false;
        }
        BlockEntity be = world.getBlockEntity(mpos);
        if (be == null) {
            return false;
        }
        Direction facing = side.getOpposite();
        try {
            if (world instanceof Level level) {
                BlockState mState = level.getBlockState(mpos);
                if (level.getCapability(Capabilities.ItemHandler.BLOCK, mpos, mState, be, facing) != null) {
                    return true;
                }
                if (level.getCapability(Capabilities.FluidHandler.BLOCK, mpos, mState, be, facing) != null) {
                    return true;
                }
            }
            return MekanismUtils.isMekanismInstalled() && GasUtils.hasChemicalCapability(be, facing);
        } catch (Throwable e) {
            return false;
        }
    }

    /** 右键 → P5 打开无线频道配置 GUI。P0b 返回 PASS。 */
    public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return InteractionResult.PASS;
    }

    @Override
    public void onPlace(BlockState state, Level world, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, world, pos, oldState, isMoving);
        if (!world.isClientSide && world instanceof ServerLevel serverLevel) {
            BlockEntity be = world.getBlockEntity(pos);
            WirelessConnectorTileEntity te = be instanceof WirelessConnectorTileEntity ? (WirelessConnectorTileEntity) be : null;
            RouterWirelessStorage.get(serverLevel).setChannel(new RouterNetwork.DimPos(serverLevel, pos), te == null ? null : te.getChannel());
        }
    }

    @Override
    public void onRemove(BlockState state, Level world, BlockPos pos, BlockState newState, boolean isMoving) {
        super.onRemove(state, world, pos, newState, isMoving);
        if (!state.is(newState.getBlock()) && !world.isClientSide && world instanceof ServerLevel serverLevel) {
            RouterWirelessStorage.get(serverLevel).remove(new RouterNetwork.DimPos(serverLevel, pos));
        }
    }
}
