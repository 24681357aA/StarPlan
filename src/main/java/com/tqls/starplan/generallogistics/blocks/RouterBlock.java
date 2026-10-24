package com.tqls.starplan.generallogistics.blocks;

import com.tqls.starplan.generallogistics.blocks.tileentity.RouterTileEntity;
import com.tqls.starplan.generallogistics.utils.GasUtils;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 路由器方块（S5，端点寻址）。三套 6 面属性见 {@link RouterBaseBlock}。
 * GUI/网络包（{@code RouterMenu}/{@code GuiPayloads}）在 P5/P6 挂入；P0b 保留核心：
 * 实体创建 + 机器连接判定。
 */
public class RouterBlock extends RouterBaseBlock {
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RouterTileEntity(null, pos, state);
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

    /** 空手右键 → P5 打开路由器过滤 GUI。P0b 返回 PASS。 */
    public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return InteractionResult.PASS;
    }

    @Override
    public @NotNull BlockState refreshState(LevelAccessor world, BlockPos pos, @Nullable BlockState oldState) {
        return super.refreshState(world, pos, oldState);
    }
}
