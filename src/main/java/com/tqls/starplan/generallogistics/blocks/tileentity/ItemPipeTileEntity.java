package com.tqls.starplan.generallogistics.blocks.tileentity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 物品管道实体（S1）。{@link #mediaMask()} = {@link #MEDIA_ITEM}（只搬物品）。
 *
 * <p>本身不是容器：实现 {@link IItemHandler} 仅作 0 槽直通，避免外部对管道本体误读；
 * 真实搬运由引擎 {@code PipeTransferHandler} 在相邻容器之间完成。</p>
 */
public class ItemPipeTileEntity extends PipeTileEntity implements IItemHandler {
    public ItemPipeTileEntity(@Nullable BlockPos pos, @Nullable BlockState state) {
        super(null, pos, state);
    }

    @Override
    public int mediaMask() {
        return MEDIA_ITEM;
    }

    @Override
    public int getSlots() {
        return 0;
    }

    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        return stack;
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        return ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return true;
    }
}
