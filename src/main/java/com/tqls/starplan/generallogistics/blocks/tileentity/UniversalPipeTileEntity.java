package com.tqls.starplan.generallogistics.blocks.tileentity;

import com.tqls.starplan.generallogistics.logic.PipeFilter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

public class UniversalPipeTileEntity extends PipeTileEntity implements IItemHandler, IFluidHandler {
    public static final int TYPE_ITEM = 0;
    public static final int TYPE_FLUID = 1;
    public static final int TYPE_GAS = 2;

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

    public IItemHandler getItemHandler() {
        return this;
    }

    public IFluidHandler getFluidHandler() {
        return this;
    }

    @Override
    public int getSlots() { return 0; }
    @Override
    public int getTanks() { return 0; }
    @Override
    public @NotNull FluidStack getFluidInTank(int tank) { return FluidStack.EMPTY; }
    @Override
    public int getTankCapacity(int tank) { return 0; }
    @Override
    public boolean isFluidValid(int tank, @NotNull FluidStack stack) { return false; }
    @Override
    public int fill(@NotNull FluidStack resource, @NotNull FluidAction action) { return 0; }
    @Override
    public @NotNull FluidStack drain(@NotNull FluidStack resource, @NotNull FluidAction action) { return FluidStack.EMPTY; }
    @Override
    public @NotNull FluidStack drain(int maxDrain, @NotNull FluidAction action) { return FluidStack.EMPTY; }
    @Override
    public net.minecraft.world.item.@NotNull ItemStack getStackInSlot(int slot) { return net.minecraft.world.item.ItemStack.EMPTY; }
    @Override
    public net.minecraft.world.item.@NotNull ItemStack insertItem(int slot, net.minecraft.world.item.@NotNull ItemStack stack, boolean simulate) { return stack; }
    @Override
    public net.minecraft.world.item.@NotNull ItemStack extractItem(int slot, int amount, boolean simulate) { return net.minecraft.world.item.ItemStack.EMPTY; }
    @Override
    public int getSlotLimit(int slot) { return 64; }
    @Override
    public boolean isItemValid(int slot, net.minecraft.world.item.@NotNull ItemStack stack) { return true; }

    @Override
    public void loadAdditional(CompoundTag compound, HolderLookup.Provider provider) {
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
    public void saveAdditional(CompoundTag compound, HolderLookup.Provider provider) {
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
        filters[0].save(cfg, level != null ? level.registryAccess() : null);
        cfg.putInt("TransferMode", transferMode);
        return cfg;
    }
}
