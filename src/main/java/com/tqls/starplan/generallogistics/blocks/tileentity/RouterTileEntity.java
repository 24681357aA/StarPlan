package com.tqls.starplan.generallogistics.blocks.tileentity;

import com.tqls.starplan.generallogistics.logic.CapabilityCache;
import com.tqls.starplan.generallogistics.logic.PipeFilter;
import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import mekanism.api.Action;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class RouterTileEntity extends BlockEntity {
    public static final int TYPE_ITEM = 0;
    public static final int TYPE_FLUID = 1;
    public static final int TYPE_GAS = 2;

    private final PipeFilter[] inputFilters = new PipeFilter[3];
    private final PipeFilter[] outputFilters = new PipeFilter[3];
    private int inputTransferMode = 0;
    private int outputTransferMode = 0;
    private RouterNetwork.CachedGroup lastGroup = null;
    private List<RouterNetwork.Machine> machines = List.of();
    private int structVersion = 0;

    private final IItemHandler itemHandler = new RouterItemHandler();
    private final IFluidHandler fluidHandler = new RouterFluidHandler();
    private final IChemicalHandler chemicalHandler = new RouterChemicalHandler();

    public RouterTileEntity(@Nullable BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        for (int i = 0; i < 3; i++) {
            inputFilters[i] = new PipeFilter();
            outputFilters[i] = new PipeFilter();
        }
    }

    public PipeFilter getInputFilter(int type) { return inputFilters[type]; }
    public PipeFilter getOutputFilter(int type) { return outputFilters[type]; }
    public int getInputTransferMode() { return inputTransferMode; }
    public int getOutputTransferMode() { return outputTransferMode; }

    public IItemHandler getItemHandler() { return itemHandler; }
    public IFluidHandler getFluidHandler() { return fluidHandler; }
    public IChemicalHandler getChemicalHandler() { return chemicalHandler; }

    @Nullable
    public CompoundTag getConfigNbt() {
        CompoundTag cfg = new CompoundTag();
        cfg.putInt("InputMode", inputTransferMode);
        cfg.putInt("OutputMode", outputTransferMode);
        return cfg;
    }

    public void applyConfig(CompoundTag cfg) {
        if (cfg != null) {
            inputTransferMode = cfg.getInt("InputMode");
            outputTransferMode = cfg.getInt("OutputMode");
            structVersion++;
            setChanged();
        }
    }

    private void refreshIfNeeded() {
        if (level == null) return;
        RouterNetwork.CachedGroup cached = RouterNetwork.cachedGroup(level, getBlockPos());
        if (cached != lastGroup) {
            lastGroup = cached;
            machines = RouterNetwork.findMachines(level, cached.group, getBlockPos());
        }
    }

    public void invalidateGroup() { lastGroup = null; }

    public void load(CompoundTag tag) {
        loadAdditional(tag, level != null ? level.registryAccess() : null);
    }

    @Override
    public void loadAdditional(CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        inputTransferMode = compound.getInt("InputMode");
        outputTransferMode = compound.getInt("OutputMode");
        if (compound.contains("Input", Tag.TAG_COMPOUND)) {
            CompoundTag tag = compound.getCompound("Input");
            for (int i = 0; i < 3; i++) {
                if (tag.contains(String.valueOf(i), Tag.TAG_COMPOUND)) {
                    inputFilters[i].load(tag.getCompound(String.valueOf(i)), provider);
                }
            }
        }
        if (compound.contains("Output", Tag.TAG_COMPOUND)) {
            CompoundTag tag = compound.getCompound("Output");
            for (int i = 0; i < 3; i++) {
                if (tag.contains(String.valueOf(i), Tag.TAG_COMPOUND)) {
                    outputFilters[i].load(tag.getCompound(String.valueOf(i)), provider);
                }
            }
        }
    }

    @Override
    public void saveAdditional(CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        compound.putInt("InputMode", inputTransferMode);
        compound.putInt("OutputMode", outputTransferMode);
        CompoundTag inputTag = new CompoundTag();
        for (int i = 0; i < 3; i++) inputTag.put(String.valueOf(i), inputFilters[i].save(new CompoundTag(), provider));
        CompoundTag outputTag = new CompoundTag();
        for (int i = 0; i < 3; i++) outputTag.put(String.valueOf(i), outputFilters[i].save(new CompoundTag(), provider));
        compound.put("Input", inputTag);
        compound.put("Output", outputTag);
    }

    @Override
    public @NotNull CompoundTag getUpdateTag(HolderLookup.@NotNull Provider provider) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, provider);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // ---- Inner Handler Classes ----

    private final class RouterItemHandler implements IItemHandler {
        @Override
        public int getSlots() { return machines.size(); }
        @Override
        public net.minecraft.world.item.@NotNull ItemStack getStackInSlot(int slot) { return net.minecraft.world.item.ItemStack.EMPTY; }
        @Override
        public net.minecraft.world.item.@NotNull ItemStack insertItem(int slot, net.minecraft.world.item.ItemStack stack, boolean simulate) {
            if (stack.isEmpty()) return stack;
            if (!inputFilters[0].matchesItem(stack)) return stack;
            refreshIfNeeded();
            List<RouterNetwork.Machine> list = new ArrayList<>();
            for (RouterNetwork.Machine m : machines) {
                if ((m.caps & RouterNetwork.CAP_ITEM) != 0) list.add(m);
            }
            if (list.isEmpty()) return stack;
            if (inputTransferMode == 0) {
                net.minecraft.world.item.ItemStack s = stack.copy();
                for (RouterNetwork.Machine m : list) {
                    Level w = machineLevel(m);
                    if (w != null) {
                        IItemHandler h = CapabilityCache.item(w, m.pos, m.side.getOpposite());
                        if (h != null) s = h.insertItem(0, s, simulate);
                    }
                }
                return s;
            }
            return stack;
        }
        @Override
        public net.minecraft.world.item.@NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return net.minecraft.world.item.ItemStack.EMPTY;
        }
        @Override
        public int getSlotLimit(int slot) { return 64; }
        @Override
        public boolean isItemValid(int slot, net.minecraft.world.item.@NotNull ItemStack stack) { return true; }
    }

    private final class RouterFluidHandler implements IFluidHandler {
        @Override
        public int getTanks() { return machines.size(); }
        @Override
        public @NotNull FluidStack getFluidInTank(int tank) { return FluidStack.EMPTY; }
        @Override
        public int getTankCapacity(int tank) { return 0; }
        @Override
        public boolean isFluidValid(int tank, @NotNull FluidStack stack) { return true; }
        @Override
        public int fill(FluidStack resource, @NotNull FluidAction action) {
            if (resource.isEmpty()) return 0;
            if (!inputFilters[1].matchesFluid(resource)) return 0;
            refreshIfNeeded();
            List<RouterNetwork.Machine> list = new ArrayList<>();
            for (RouterNetwork.Machine m : machines) {
                if ((m.caps & RouterNetwork.CAP_FLUID) != 0) list.add(m);
            }
            int total = 0;
            FluidStack remaining = resource.copy();
            for (RouterNetwork.Machine m : list) {
                Level w = machineLevel(m);
                if (w != null) {
                    IFluidHandler h = CapabilityCache.fluid(w, m.pos, m.side.getOpposite());
                    if (h != null) {
                        int filled = h.fill(remaining, action);
                        total += filled;
                        remaining.shrink(filled);
                        if (remaining.isEmpty()) break;
                    }
                }
            }
            return total;
        }
        @Override
        public @NotNull FluidStack drain(@NotNull FluidStack resource, @NotNull FluidAction action) { return FluidStack.EMPTY; }
        @Override
        public @NotNull FluidStack drain(int maxDrain, @NotNull FluidAction action) { return FluidStack.EMPTY; }
    }

    private final class RouterChemicalHandler implements IChemicalHandler {
        @Override
        public int getChemicalTanks() { return machines.size(); }
        @Override
        public @NotNull ChemicalStack getChemicalInTank(int tank) { return ChemicalStack.EMPTY; }
        @Override
        public void setChemicalInTank(int tank, @NotNull ChemicalStack stack) { }
        @Override
        public long getChemicalTankCapacity(int tank) { return 0; }
        @Override
        public boolean isValid(int tank, @NotNull ChemicalStack stack) { return true; }
        @Override
        public @NotNull ChemicalStack insertChemical(int tank, @NotNull ChemicalStack stack, @NotNull Action action) { return stack; }
        @Override
        public @NotNull ChemicalStack extractChemical(int tank, long amount, @NotNull Action action) { return ChemicalStack.EMPTY; }
        @Override
        public @NotNull ChemicalStack insertChemical(ChemicalStack stack, @NotNull Action action) {
            if (stack.isEmpty()) return ChemicalStack.EMPTY;
            if (!inputFilters[2].matchesChemical(stack)) return stack;
            return ChemicalStack.EMPTY;
        }
        @Override
        public @NotNull ChemicalStack extractChemical(long amount, @NotNull Action action) { return ChemicalStack.EMPTY; }
        @Override
        public @NotNull ChemicalStack extractChemical(@NotNull ChemicalStack stack, @NotNull Action action) { return ChemicalStack.EMPTY; }
    }

    @Nullable
    private Level machineLevel(RouterNetwork.Machine m) {
        if (level == null) return null;
        if (m.dim.equals(level.dimension())) return level;
        if (level instanceof ServerLevel) {
            ServerLevel other = ((ServerLevel) level).getServer().getLevel(m.dim);
            return other != null && other.isLoaded(m.pos) ? other : null;
        }
        return null;
    }

    // ---- Ghost Storage Methods ----

    public CompoundTag saveWithFullMetadata() {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, level != null ? level.registryAccess() : null);
        return tag;
    }

    public void syncData() {
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_ALL);
        }
    }
}
