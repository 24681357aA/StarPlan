package com.tqls.starplan.generallogistics.blocks;

import com.tqls.starplan.generallogistics.blocks.tileentity.ItemPipeTileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/** 物品管道（S1）。连接目标：该面有 {@code IItemHandler} 能力的方块。 */
public class ItemPipeBlock extends PipeBlock {
    public ItemPipeBlock() {
    }

    @Override
    public boolean canConnectTo(LevelAccessor world, BlockPos pos, Direction facing) {
        BlockEntity te = world.getBlockEntity(pos.relative(facing));
        if (!(world instanceof Level level)) {
            return false;
        }
        try {
            IItemHandler cap = level.getCapability(Capabilities.ItemHandler.BLOCK,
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
        return new ItemPipeTileEntity(pos, state);
    }
}
