package com.tqls.starplan.generallogistics.blocks;

import com.tqls.starplan.generallogistics.registry.ModBlockEntities;
import com.tqls.starplan.generallogistics.blockentity.RouterEnergyTileEntity;
import com.tqls.starplan.generallogistics.items.WrenchItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class RouterEnergyBlock extends RouterBaseBlock {
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RouterEnergyTileEntity(ModBlockEntities.ENERGY_ROUTER_BE.get(), pos, state);
    }

    @Override
    public boolean isMachineConnected(BlockState state, LevelAccessor world, BlockPos pos, Direction side) {
        if (isBlocked(state, side)) return false;
        BlockPos mpos = pos.relative(side);
        if (world.getBlockState(mpos).getBlock() instanceof RouterBaseBlock) return false;
        BlockEntity be = world.getBlockEntity(mpos);
        if (be == null) return false;
        Direction facing = side.getOpposite();
        try {
            if (world instanceof Level level) {
                IEnergyStorage handler = level.getCapability(Capabilities.EnergyStorage.BLOCK, mpos,
                        level.getBlockState(mpos), be, facing);
                return handler != null && handler.canReceive();
            }
        } catch (Throwable e) {
            return false;
        }
        return false;
    }

    /**
     * 步骤 3.3（X11）：手持管道扳手点面 = 阻断/解封该面（1.20.1 语义平移）。
     * 能量路由器无 GUI（原版无 RouterEnergy 菜单），其余物品 PASS。
     */
    @Override
    protected @NotNull ItemInteractionResult useItemOn(@NotNull ItemStack stack, @NotNull BlockState state, @NotNull Level world, @NotNull BlockPos pos, @NotNull Player player, @NotNull InteractionHand hand, @NotNull BlockHitResult hit) {
        if (WrenchItem.isWrench(stack)) {
            this.toggleBlocked(world, pos, state, hit.getDirection());
            return ItemInteractionResult.sidedSuccess(world.isClientSide());
        }
        return super.useItemOn(stack, state, world, pos, player, hand, hit);
    }
}
