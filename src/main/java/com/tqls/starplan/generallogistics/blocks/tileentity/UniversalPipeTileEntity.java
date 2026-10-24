package com.tqls.starplan.generallogistics.blocks.tileentity;

import com.tqls.starplan.generallogistics.logic.PipeFilter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 通用管道实体（S4）。三介质（物/流/气）合一，{@code MEDIA_ITEM|MEDIA_FLUID|MEDIA_CHEMICAL}。
 * 三套独立过滤器 {@code filters[0]=物品 / [1]=流体 / [2]=化学}，引擎按介质经
 * {@link #filterFor} 取用；NBT 在 {@code Filters} 子表持久化。
 */
public class UniversalPipeTileEntity extends PipeTileEntity implements IItemHandler, IFluidHandler {
    private static final int TYPE_ITEM = 0;
    private static final int TYPE_FLUID = 1;
    private static final int TYPE_GAS = 2;

    private final PipeFilter[] filters = new PipeFilter[3];

    public UniversalPipeTileEntity(@Nullable BlockPos pos, @Nullable BlockState state) {
        super(null, pos, state);
        for (int i = 0; i < filters.length; i++) {
            filters[i] = new PipeFilter();
        }
    }

    public PipeFilter getFilter(int type) {
        return filters[type];
    }

    @Override
    public int mediaMask() {
        return MEDIA_ITEM | MEDIA_FLUID | MEDIA_CHEMICAL;
    }

    @Override
    public PipeFilter filterFor(int media) {
        return switch (media) {
            case MEDIA_ITEM -> filters[TYPE_ITEM];
            case MEDIA_FLUID -> filters[TYPE_FLUID];
            case MEDIA_CHEMICAL -> filters[TYPE_GAS];
            default -> getFilter();
        };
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

    @Override
    public int getTanks() {
        return 0;
    }

    @Override
    public @NotNull FluidStack getFluidInTank(int tank) {
        return FluidStack.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        return 0;
    }

    @Override
    public boolean isFluidValid(int tank, @NotNull FluidStack stack) {
        return false;
    }

    @Override
    public int fill(@NotNull FluidStack resource, @NotNull FluidAction action) {
        return 0;
    }

    @Override
    public @NotNull FluidStack drain(@NotNull FluidStack resource, @NotNull FluidAction action) {
        return FluidStack.EMPTY;
    }

    @Override
    public @NotNull FluidStack drain(int maxDrain, @NotNull FluidAction action) {
        return FluidStack.EMPTY;
    }

    @Override
    public void loadAdditional(CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        super.loadAdditional(compound, provider);
        if (compound.contains("Filters", Tag.TAG_COMPOUND)) {
            CompoundTag filtersTag = compound.getCompound("Filters");
            for (int i = 0; i < filters.length; i++) {
                if (filtersTag.contains(String.valueOf(i), Tag.TAG_COMPOUND)) {
                    filters[i].load(filtersTag.getCompound(String.valueOf(i)), provider);
                }
            }
        }
    }

    @Override
    public void saveAdditional(@NotNull CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        super.saveAdditional(compound, provider);
        CompoundTag filtersTag = new CompoundTag();
        for (int i = 0; i < filters.length; i++) {
            filtersTag.put(String.valueOf(i), filters[i].save(new CompoundTag(), provider));
        }
        compound.put("Filters", filtersTag);
    }

    @Nullable
    @Override
    public CompoundTag getConfigNbt() {
        CompoundTag cfg = new CompoundTag();
        filters[TYPE_ITEM].save(cfg, level != null ? level.registryAccess() : null);
        cfg.putInt("TransferMode", transferMode);
        return cfg;
    }
}
