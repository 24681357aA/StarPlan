package com.tqls.starplan.generallogistics.blocks.tileentity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import net.neoforged.neoforge.items.IItemHandler;

public class ItemPipeTileEntity extends PipeTileEntity implements IItemHandler {
    public ItemPipeTileEntity(@Nullable BlockPos pos, @Nullable BlockState state) {
        super(null, pos, state);
    }

    public IItemHandler getItemHandler() {
        return this;
    }

    @Override
    public int getSlots() {
        return 0;
    }

    @Override
    public net.minecraft.world.item.@NotNull ItemStack getStackInSlot(int slot) {
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    @Override
    public net.minecraft.world.item.@NotNull ItemStack insertItem(int slot, net.minecraft.world.item.@NotNull ItemStack stack, boolean simulate) {
        return stack;
    }

    @Override
    public net.minecraft.world.item.@NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, net.minecraft.world.item.@NotNull ItemStack stack) {
        return true;
    }
}
