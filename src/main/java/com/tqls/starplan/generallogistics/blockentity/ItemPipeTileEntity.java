package com.tqls.starplan.generallogistics.blockentity;

import com.tqls.starplan.generallogistics.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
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
    /**
     * 主构造器：由注册工厂（{@code BlockEntityType.Builder.of(ItemPipeTileEntity::new, …)}）以真实
     * BE type 调用。{@code super(type, …)} 保证 {@link BlockEntityType#isValid(BlockState)} 在
     * {@code BlockEntity} 构造器内通过（旧实现传 null type，首次建实体即 NPE，X1）。
     */
    public ItemPipeTileEntity(@NotNull BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** 兼容旧签名（方块/资源等既有调用点）；委托到真实 BE type。 */
    public ItemPipeTileEntity(@Nullable BlockPos pos, @Nullable BlockState state) {
        this(ModBlockEntities.ITEM_PIPE_BE.get(), pos, state);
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
