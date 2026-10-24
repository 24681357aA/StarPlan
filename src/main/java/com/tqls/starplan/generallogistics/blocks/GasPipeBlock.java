package com.tqls.starplan.generallogistics.blocks;

import com.tqls.starplan.generallogistics.blocks.tileentity.GasPipeTileEntity;
import com.tqls.starplan.generallogistics.utils.GasUtils;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 气体管道（S3，Mekanism）。连接目标：该面有 Mekanism 化学能力的方块。无 Mekanism 时不连接、不建实体。 */
public class GasPipeBlock extends PipeBlock {
    public GasPipeBlock() {
    }

    @Override
    public boolean canConnectTo(LevelAccessor world, BlockPos pos, Direction facing) {
        if (!MekanismUtils.isMekanismInstalled()) {
            return false;
        }
        BlockEntity te = world.getBlockEntity(pos.relative(facing));
        return te != null && GasUtils.hasChemicalCapability(te, facing.getOpposite());
    }

    @Override
    public boolean isPipe(LevelAccessor world, BlockPos pos, Direction facing) {
        return world.getBlockState(pos.relative(facing)).getBlock() == this;
    }

    @Override
    public BlockEntity createTileEntity(BlockPos pos, BlockState state) {
        return MekanismUtils.isMekanismInstalled() ? new GasPipeTileEntity(pos, state) : null;
    }
}
