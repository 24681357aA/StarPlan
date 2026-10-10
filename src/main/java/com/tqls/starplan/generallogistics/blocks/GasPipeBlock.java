package com.tqls.starplan.generallogistics.blocks;

import com.tqls.starplan.generallogistics.blocks.tileentity.GasPipeTileEntity;
import com.tqls.starplan.generallogistics.utils.GasUtils;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class GasPipeBlock extends PipeBlock {
    protected GasPipeBlock() {
    }

    @Override
    public boolean canConnectTo(LevelAccessor world, BlockPos pos, Direction facing) {
        if (!MekanismUtils.isMekanismInstalled()) return false;
        BlockEntity te = world.getBlockEntity(pos.relative(facing));
        return te != null && GasUtils.hasChemicalCapability(te, facing.getOpposite());
    }

    @Override
    public boolean isPipe(LevelAccessor world, BlockPos pos, Direction facing) {
        return world.getBlockState(pos.relative(facing)).getBlock() == this;
    }

    @Override
    BlockEntity createTileEntity(BlockPos pos, BlockState state) {
        return MekanismUtils.isMekanismInstalled() ? new GasPipeTileEntity(pos, state) : null;
    }
}
