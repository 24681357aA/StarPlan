package com.tqls.starplan.generallogistics.blocks;

import com.tqls.starplan.generallogistics.blocks.tileentity.FluidPipeTileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** 流体管道（S2）。连接目标：该面有 {@code IFluidHandler} 能力的方块。 */
public class FluidPipeBlock extends PipeBlock {
    public FluidPipeBlock() {
    }

    @Override
    public boolean canConnectTo(LevelAccessor world, BlockPos pos, Direction facing) {
        BlockEntity te = world.getBlockEntity(pos.relative(facing));
        if (!(world instanceof Level level)) {
            return false;
        }
        try {
            IFluidHandler cap = level.getCapability(Capabilities.FluidHandler.BLOCK,
                    pos.relative(facing), level.getBlockState(pos.relative(facing)), te, facing.getOpposite());
            return cap != null;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean isPipe(LevelAccessor world, BlockPos pos, Direction facing) {
        return world.getBlockState(pos.relative(facing)).getBlock() == this;
    }

    @Override
    public BlockEntity createTileEntity(BlockPos pos, BlockState state) {
        return new FluidPipeTileEntity(pos, state);
    }
}
