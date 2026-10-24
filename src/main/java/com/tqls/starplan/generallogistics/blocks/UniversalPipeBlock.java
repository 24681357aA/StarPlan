package com.tqls.starplan.generallogistics.blocks;

import com.tqls.starplan.generallogistics.blocks.tileentity.UniversalPipeTileEntity;
import com.tqls.starplan.generallogistics.utils.GasUtils;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/** 通用管道（S4）。连接目标：该面有 物品 / 流体 / 化学 任一带介质能力的方块。 */
public class UniversalPipeBlock extends PipeBlock {
    public UniversalPipeBlock() {
    }

    @Override
    public boolean canConnectTo(LevelAccessor world, BlockPos pos, Direction facing) {
        BlockEntity te = world.getBlockEntity(pos.relative(facing));
        if (te == null) {
            return false;
        }
        Direction opposite = facing.getOpposite();
        if (world instanceof Level level) {
            try {
                IItemHandler itemCap = level.getCapability(Capabilities.ItemHandler.BLOCK,
                        pos.relative(facing), level.getBlockState(pos.relative(facing)), te, opposite);
                if (itemCap != null) {
                    return true;
                }
            } catch (Exception ignored) {
            }
            try {
                IFluidHandler fluidCap = level.getCapability(Capabilities.FluidHandler.BLOCK,
                        pos.relative(facing), level.getBlockState(pos.relative(facing)), te, opposite);
                if (fluidCap != null) {
                    return true;
                }
            } catch (Exception ignored) {
            }
        }
        return MekanismUtils.isMekanismInstalled() && GasUtils.hasChemicalCapability(te, opposite);
    }

    @Override
    public boolean isPipe(LevelAccessor world, BlockPos pos, Direction facing) {
        return world.getBlockState(pos.relative(facing)).getBlock() == this;
    }

    @Override
    public BlockEntity createTileEntity(BlockPos pos, BlockState state) {
        return new UniversalPipeTileEntity(pos, state);
    }
}
